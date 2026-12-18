package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.remote.LearningCloudSyncRepository
import com.example.domain.ai.CognivaCourse
import com.example.domain.engine.LessonCheckpointAttemptState
import com.example.domain.engine.ReviewQuality
import com.example.domain.engine.SpacedRepetitionEngine
import com.example.domain.engine.SpacedRepetitionItem
import com.example.domain.model.ConceptStruggleProfile
import com.example.domain.model.ErrorCategory
import com.example.domain.model.StruggleEvent
import com.example.domain.model.StruggleProfileEngine
import com.example.domain.model.StruggleSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

private const val ADAPTIVE_REPO_TAG = "AdaptiveLearningRepo"
private const val STRUGGLE_FILE_NAME = "cogniva_struggle_events.json"
private const val SPACED_REP_FILE_NAME = "cogniva_spaced_rep.json"

/**
 * Offline-first repository combining the unified student struggle profile and SM-2 adaptive
 * spaced repetition scheduling, backed by background Firestore synchronization under
 * `/users/{uid}/struggleEvents` and `/users/{uid}/spacedRepetition`.
 */
class AdaptiveLearningRepository(
    private val context: Context,
    private val cloudSync: LearningCloudSyncRepository,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO)
) {
    private val mutex = Mutex()
    private val struggleFile: File by lazy { File(context.filesDir, STRUGGLE_FILE_NAME) }
    private val spacedRepFile: File by lazy { File(context.filesDir, SPACED_REP_FILE_NAME) }

    private val _struggleEvents = MutableStateFlow<List<StruggleEvent>>(emptyList())
    val struggleEvents: StateFlow<List<StruggleEvent>> = _struggleEvents.asStateFlow()

    private val _spacedRepetitionItems = MutableStateFlow<List<SpacedRepetitionItem>>(emptyList())
    val spacedRepetitionItems: StateFlow<List<SpacedRepetitionItem>> = _spacedRepetitionItems.asStateFlow()

    init {
        scope.launch {
            loadLocalCaches()
        }
    }

    private suspend fun loadLocalCaches() = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                if (struggleFile.exists()) {
                    val raw = struggleFile.readText()
                    if (raw.isNotBlank()) {
                        _struggleEvents.value = parseStruggleEvents(raw)
                    }
                }
            } catch (e: Exception) {
                Log.w(ADAPTIVE_REPO_TAG, "Could not load local struggle events", e)
            }
            try {
                if (spacedRepFile.exists()) {
                    val raw = spacedRepFile.readText()
                    if (raw.isNotBlank()) {
                        _spacedRepetitionItems.value = parseSpacedRepItems(raw)
                    }
                }
            } catch (e: Exception) {
                Log.w(ADAPTIVE_REPO_TAG, "Could not load local spaced repetition cache", e)
            }
        }
    }

    suspend fun clearLocalCaches() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (struggleFile.exists()) struggleFile.delete()
            if (spacedRepFile.exists()) spacedRepFile.delete()
            _struggleEvents.value = emptyList()
            _spacedRepetitionItems.value = emptyList()
        }
    }

    suspend fun recordStruggleEvent(
        userId: String,
        courseId: String? = null,
        skillId: String? = null,
        conceptName: String,
        discipline: String,
        topic: String,
        source: StruggleSource,
        isCorrect: Boolean,
        wasIndependent: Boolean,
        errorCategory: ErrorCategory,
        misconceptionDetail: String? = null,
        correctApproachExplanation: String? = null,
        formulaNote: String? = null
    ) {
        val cleanConcept = conceptName.trim().ifBlank { topic.ifBlank { "General Concept" } }
        val conceptKey = StruggleProfileEngine.canonicalConceptKey(cleanConcept, discipline)
        val effectiveCategory = if (isCorrect && wasIndependent) ErrorCategory.NONE else errorCategory
        val now = System.currentTimeMillis()
        val event = StruggleEvent(
            id = "se_${now}_${UUID.randomUUID().toString().take(8)}",
            userId = userId,
            courseId = courseId,
            skillId = skillId,
            conceptKey = conceptKey,
            conceptName = cleanConcept,
            discipline = discipline,
            topic = topic.ifBlank { cleanConcept },
            source = source,
            isCorrect = isCorrect,
            wasIndependent = wasIndependent,
            errorCategory = effectiveCategory,
            misconceptionDetail = misconceptionDetail?.trim()?.takeIf { it.isNotBlank() },
            timestamp = now
        )
        var syncedMistakeCard: SpacedRepetitionItem? = null
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val updated = (listOf(event) + _struggleEvents.value).take(600)
                _struggleEvents.value = updated
                writeStruggleEventsLocked(updated)

                if (!isCorrect && effectiveCategory != ErrorCategory.NONE) {
                    val conceptErrorCount = updated.count { it.conceptKey == conceptKey && !it.isCorrect }
                    val cardId = SpacedRepetitionEngine.itemIdForConceptMistake(conceptKey)
                    val srList = _spacedRepetitionItems.value.toMutableList()
                    val existingIdx = srList.indexOfFirst { it.id == cardId }
                    val existingItem = if (existingIdx >= 0) srList[existingIdx] else null
                    val mistakeCard = SpacedRepetitionEngine.buildOrUpdateMistakeCard(
                        existingItem = existingItem,
                        userId = userId,
                        courseId = courseId,
                        skillId = skillId,
                        conceptKey = conceptKey,
                        conceptName = cleanConcept,
                        discipline = discipline,
                        topic = topic,
                        errorCategory = effectiveCategory,
                        misconceptionDetail = misconceptionDetail,
                        correctApproachExplanation = correctApproachExplanation,
                        formulaNote = formulaNote,
                        conceptErrorCount = conceptErrorCount,
                        nowMillis = now
                    )
                    if (mistakeCard != null) {
                        if (existingIdx >= 0) {
                            srList[existingIdx] = mistakeCard
                        } else {
                            srList.add(0, mistakeCard)
                        }
                        _spacedRepetitionItems.value = srList
                        writeSpacedRepItemsLocked(srList)
                        syncedMistakeCard = mistakeCard
                    }
                }
            }
        }
        scope.launch {
            cloudSync.recordStruggleEvent(event)
            syncedMistakeCard?.let { cloudSync.upsertSpacedRepetitionItem(it) }
        }
    }

    suspend fun syncCoursesToSpacedRepetition(courses: List<CognivaCourse>, userId: String) {
        val addedOrChanged = mutableListOf<SpacedRepetitionItem>()
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val existingById = _spacedRepetitionItems.value.associateBy { it.id }
                val synced = SpacedRepetitionEngine.syncItemsFromCourses(
                    courses = courses,
                    existingById = existingById,
                    userId = userId
                )
                synced.forEach { item ->
                    if (!existingById.containsKey(item.id)) {
                        addedOrChanged += item
                    }
                }
                if (addedOrChanged.isNotEmpty()) {
                    _spacedRepetitionItems.value = synced
                    writeSpacedRepItemsLocked(synced)
                }
            }
        }
        if (addedOrChanged.isNotEmpty()) {
            scope.launch {
                addedOrChanged.take(25).forEach { cloudSync.upsertSpacedRepetitionItem(it) }
            }
        }
    }

    suspend fun gradeSpacedRepetitionItem(
        itemId: String,
        quality: ReviewQuality,
        profiles: List<ConceptStruggleProfile>
    ): SpacedRepetitionItem? {
        val updatedItem = withContext(Dispatchers.IO) {
            mutex.withLock {
                val list = _spacedRepetitionItems.value.toMutableList()
                val idx = list.indexOfFirst { it.id == itemId }
                if (idx < 0) return@withLock null
                val current = list[idx]
                val profile = profiles.firstOrNull { it.conceptKey == current.conceptKey }
                val next = SpacedRepetitionEngine.scheduleNextReview(
                    current = current,
                    quality = quality,
                    struggleProfile = profile
                )
                list[idx] = next
                _spacedRepetitionItems.value = list
                writeSpacedRepItemsLocked(list)
                next
            }
        } ?: return null

        scope.launch {
            cloudSync.upsertSpacedRepetitionItem(updatedItem)
        }
        return updatedItem
    }

    suspend fun editSpacedRepetitionItem(
        itemId: String,
        frontPrompt: String,
        backAnswer: String,
        hint: String
    ): SpacedRepetitionItem? {
        val cleanFront = frontPrompt.trim()
        val cleanBack = backAnswer.trim()
        if (cleanFront.isBlank() || cleanBack.isBlank()) return null

        val updatedItem = withContext(Dispatchers.IO) {
            mutex.withLock {
                val list = _spacedRepetitionItems.value.toMutableList()
                val idx = list.indexOfFirst { it.id == itemId }
                if (idx < 0) return@withLock null
                val next = list[idx].copy(
                    frontPrompt = cleanFront.take(2000),
                    backAnswer = cleanBack.take(4000),
                    hint = hint.trim().take(1000),
                    editedByStudent = true,
                    updatedAtMillis = System.currentTimeMillis()
                )
                list[idx] = next
                _spacedRepetitionItems.value = list
                writeSpacedRepItemsLocked(list)
                next
            }
        } ?: return null

        scope.launch {
            cloudSync.upsertSpacedRepetitionItem(updatedItem)
        }
        return updatedItem
    }

    suspend fun dismissSpacedRepetitionItem(itemId: String): SpacedRepetitionItem? {
        val updatedItem = withContext(Dispatchers.IO) {
            mutex.withLock {
                val list = _spacedRepetitionItems.value.toMutableList()
                val idx = list.indexOfFirst { it.id == itemId }
                if (idx < 0) return@withLock null
                val next = list[idx].copy(
                    isDismissed = true,
                    updatedAtMillis = System.currentTimeMillis()
                )
                list[idx] = next
                _spacedRepetitionItems.value = list
                writeSpacedRepItemsLocked(list)
                next
            }
        } ?: return null

        scope.launch {
            cloudSync.upsertSpacedRepetitionItem(updatedItem)
        }
        return updatedItem
    }

    suspend fun mergeRemoteStruggleEvents(remote: List<StruggleEvent>) {
        if (remote.isEmpty()) return
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val byId = _struggleEvents.value.associateBy { it.id }.toMutableMap()
                remote.forEach { ev -> byId.putIfAbsent(ev.id, ev) }
                val merged = byId.values.sortedByDescending { it.timestamp }.take(600)
                _struggleEvents.value = merged
                writeStruggleEventsLocked(merged)
            }
        }
    }

    suspend fun mergeRemoteSpacedRepetition(remote: List<SpacedRepetitionItem>) {
        if (remote.isEmpty()) return
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val byId = _spacedRepetitionItems.value.associateBy { it.id }.toMutableMap()
                remote.forEach { r ->
                    val local = byId[r.id]
                    if (local == null || r.updatedAtMillis > local.updatedAtMillis) {
                        byId[r.id] = r
                    }
                }
                val merged = byId.values.toList()
                _spacedRepetitionItems.value = merged
                writeSpacedRepItemsLocked(merged)
            }
        }
    }

    fun mergeCheckpointMaps(
        local: Map<String, Map<String, LessonCheckpointAttemptState>>,
        remote: Map<String, Map<String, LessonCheckpointAttemptState>>
    ): Map<String, Map<String, LessonCheckpointAttemptState>> {
        if (remote.isEmpty()) return local
        val result = local.toMutableMap()
        remote.forEach { (skillId, remoteQuestions) ->
            val localQuestions = result[skillId].orEmpty().toMutableMap()
            remoteQuestions.forEach { (qId, remoteState) ->
                val localState = localQuestions[qId]
                val shouldTakeRemote = when {
                    localState == null -> true
                    remoteState.evaluation != null && localState.evaluation == null -> true
                    remoteState.evaluation?.isCorrect == true && localState.evaluation?.isCorrect != true -> true
                    else -> false
                }
                if (shouldTakeRemote) {
                    localQuestions[qId] = remoteState
                }
            }
            result[skillId] = localQuestions
        }
        return result
    }

    private fun writeStruggleEventsLocked(events: List<StruggleEvent>) {
        try {
            val arr = JSONArray()
            events.forEach { ev ->
                arr.put(
                    JSONObject().apply {
                        put("id", ev.id)
                        put("userId", ev.userId)
                        put("courseId", ev.courseId ?: JSONObject.NULL)
                        put("skillId", ev.skillId ?: JSONObject.NULL)
                        put("conceptKey", ev.conceptKey)
                        put("conceptName", ev.conceptName)
                        put("discipline", ev.discipline)
                        put("topic", ev.topic)
                        put("source", ev.source.name)
                        put("isCorrect", ev.isCorrect)
                        put("wasIndependent", ev.wasIndependent)
                        put("errorCategory", ev.errorCategory.name)
                        put("misconceptionDetail", ev.misconceptionDetail ?: JSONObject.NULL)
                        put("timestamp", ev.timestamp)
                    }
                )
            }
            struggleFile.writeText(arr.toString())
        } catch (e: Exception) {
            Log.w(ADAPTIVE_REPO_TAG, "Failed writing struggle cache", e)
        }
    }

    private fun parseStruggleEvents(raw: String): List<StruggleEvent> {
        val arr = JSONArray(raw)
        val list = mutableListOf<StruggleEvent>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val cKey = o.optString("conceptKey", "").takeIf { it.isNotBlank() } ?: continue
            val cName = o.optString("conceptName", "").takeIf { it.isNotBlank() } ?: continue
            list += StruggleEvent(
                id = o.optString("id", "se_$i"),
                userId = o.optString("userId", ""),
                courseId = if (o.isNull("courseId")) null else o.optString("courseId", "").takeIf { it.isNotBlank() },
                skillId = if (o.isNull("skillId")) null else o.optString("skillId", "").takeIf { it.isNotBlank() },
                conceptKey = cKey,
                conceptName = cName,
                discipline = o.optString("discipline", "Mathematics"),
                topic = o.optString("topic", cName),
                source = StruggleSource.fromName(o.optString("source", "")),
                isCorrect = o.optBoolean("isCorrect", false),
                wasIndependent = o.optBoolean("wasIndependent", false),
                errorCategory = ErrorCategory.fromNameOrNull(o.optString("errorCategory")) ?: ErrorCategory.KNOWLEDGE_GAP,
                misconceptionDetail = if (o.isNull("misconceptionDetail")) null else o.optString("misconceptionDetail", "").takeIf { it.isNotBlank() },
                timestamp = o.optLong("timestamp", System.currentTimeMillis())
            )
        }
        return list
    }

    private fun writeSpacedRepItemsLocked(items: List<SpacedRepetitionItem>) {
        try {
            val arr = JSONArray()
            items.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("userId", item.userId)
                        put("courseId", item.courseId ?: JSONObject.NULL)
                        put("unitId", item.unitId ?: JSONObject.NULL)
                        put("skillId", item.skillId ?: JSONObject.NULL)
                        put("cardId", item.cardId ?: JSONObject.NULL)
                        put("conceptKey", item.conceptKey)
                        put("conceptName", item.conceptName)
                        put("discipline", item.discipline)
                        put("frontPrompt", item.frontPrompt)
                        put("backAnswer", item.backAnswer)
                        put("hint", item.hint)
                        put("formulaNote", item.formulaNote ?: JSONObject.NULL)
                        put("easeFactor", item.easeFactor)
                        put("intervalDays", item.intervalDays)
                        put("repetitions", item.repetitions)
                        put("lastQuality", item.lastQuality)
                        put("nextReviewAtMillis", item.nextReviewAtMillis)
                        put("lastReviewedAtMillis", item.lastReviewedAtMillis)
                        put("updatedAtMillis", item.updatedAtMillis)
                        put("isAutoGenerated", item.isAutoGenerated)
                        put("errorCategory", item.errorCategory ?: JSONObject.NULL)
                        put("misconceptionSummary", item.misconceptionSummary ?: JSONObject.NULL)
                        put("isDismissed", item.isDismissed)
                        put("editedByStudent", item.editedByStudent)
                    }
                )
            }
            spacedRepFile.writeText(arr.toString())
        } catch (e: Exception) {
            Log.w(ADAPTIVE_REPO_TAG, "Failed writing spaced repetition cache", e)
        }
    }

    private fun parseSpacedRepItems(raw: String): List<SpacedRepetitionItem> {
        val arr = JSONArray(raw)
        val list = mutableListOf<SpacedRepetitionItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val front = o.optString("frontPrompt", "").takeIf { it.isNotBlank() } ?: continue
            val back = o.optString("backAnswer", "").takeIf { it.isNotBlank() } ?: continue
            list += SpacedRepetitionItem(
                id = o.optString("id", "sr_$i"),
                userId = o.optString("userId", ""),
                courseId = if (o.isNull("courseId")) null else o.optString("courseId", "").takeIf { it.isNotBlank() },
                unitId = if (o.isNull("unitId")) null else o.optString("unitId", "").takeIf { it.isNotBlank() },
                skillId = if (o.isNull("skillId")) null else o.optString("skillId", "").takeIf { it.isNotBlank() },
                cardId = if (o.isNull("cardId")) null else o.optString("cardId", "").takeIf { it.isNotBlank() },
                conceptKey = o.optString("conceptKey", ""),
                conceptName = o.optString("conceptName", ""),
                discipline = o.optString("discipline", "Mathematics"),
                frontPrompt = front,
                backAnswer = back,
                hint = o.optString("hint", ""),
                formulaNote = if (o.isNull("formulaNote")) null else o.optString("formulaNote", "").takeIf { it.isNotBlank() },
                easeFactor = o.optDouble("easeFactor", 2.5),
                intervalDays = o.optInt("intervalDays", 0),
                repetitions = o.optInt("repetitions", 0),
                lastQuality = o.optInt("lastQuality", 0),
                nextReviewAtMillis = o.optLong("nextReviewAtMillis", System.currentTimeMillis()),
                lastReviewedAtMillis = o.optLong("lastReviewedAtMillis", 0L),
                updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis()),
                isAutoGenerated = o.optBoolean("isAutoGenerated", false),
                errorCategory = if (o.isNull("errorCategory")) null else o.optString("errorCategory", "").takeIf { it.isNotBlank() },
                misconceptionSummary = if (o.isNull("misconceptionSummary")) null else o.optString("misconceptionSummary", "").takeIf { it.isNotBlank() },
                isDismissed = o.optBoolean("isDismissed", false),
                editedByStudent = o.optBoolean("editedByStudent", false)
            )
        }
        return list
    }
}
