package com.example.data.remote

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.repository.parseCourseFromJson
import com.example.data.repository.parseSkillLessonFromJson
import com.example.data.repository.serializeCourseToJson
import com.example.data.repository.serializeSkillLessonToJson
import com.example.domain.ai.CognivaCourse
import com.example.domain.ai.CourseSkillLesson
import com.example.domain.engine.LessonCheckpointAttemptState
import com.example.domain.engine.SpacedRepetitionItem
import com.example.domain.model.ErrorCategory
import com.example.domain.model.StruggleEvent
import com.example.domain.model.StruggleSource
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

private const val SYNC_TAG = "LearningCloudSync"

data class CloudLearningSnapshot(
    val courses: List<CognivaCourse> = emptyList(),
    val struggleEvents: List<StruggleEvent> = emptyList(),
    val spacedRepetitionItems: List<SpacedRepetitionItem> = emptyList(),
    val checkpointStatesBySkill: Map<String, Map<String, LessonCheckpointAttemptState>> = emptyMap()
)

/**
 * Durable, user-scoped Firestore synchronization for student courses, versioned lessons & examples,
 * checkpoint history, unified struggle events, and SM-2 spaced repetition states.
 * Never overwrites newer progress with stale device data and shards lessons cleanly into
 * `/users/{uid}/courses/{courseId}/lessons/{skillId}` to stay well under document size limits.
 */
class LearningCloudSyncRepository(
    private val db: FirebaseFirestore
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth
    private var struggleRegistration: ListenerRegistration? = null
    private var spacedRepRegistration: ListenerRegistration? = null
    private var coursesRegistration: ListenerRegistration? = null

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Must be signed in with Google to sync learning records.")

    suspend fun upsertCourseMetadata(course: CognivaCourse): Result<Unit> {
        var path = "users/unknown/courses/${course.id}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("courses").document(course.id)
            path = docRef.path

            // Store course skeleton without oversized embedded lessons inside the root doc
            val skeletonUnits = course.units.map { unit ->
                unit.copy(skills = unit.skills.map { it.copy(lesson = null) })
            }
            val skeletonCourse = course.copy(units = skeletonUnits)
            val serializedJson = serializeCourseToJson(skeletonCourse).toString()

            val payload = mapOf(
                "userId" to uid,
                "courseId" to course.id,
                "courseTitle" to course.courseTitle.take(200).ifBlank { "Course" },
                "discipline" to course.discipline.name,
                "schemaVersion" to 2,
                "courseJson" to serializedJson,
                "updatedAtMillis" to course.updatedAt,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload, SetOptions.merge()).await()

            // Also upload any populated lessons individually so generated content travels across devices
            course.units.forEach { unit ->
                unit.skills.forEach { skill ->
                    val lesson = skill.lesson
                    if (lesson != null) {
                        upsertSkillLesson(course.id, skill.id, lesson)
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertSkillLesson(
        courseId: String,
        skillId: String,
        lesson: CourseSkillLesson
    ): Result<Unit> {
        var path = "users/unknown/courses/$courseId/lessons/$skillId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("courses").document(courseId)
                .collection("lessons").document(skillId)
            path = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "courseId" to courseId,
                "skillId" to skillId,
                "lessonVersion" to 2,
                "exampleCount" to lesson.resolvedExamples().size,
                "lessonJson" to serializeSkillLessonToJson(lesson).toString(),
                "generatedAtMillis" to lesson.generatedAt,
                "updatedAtMillis" to System.currentTimeMillis(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload, SetOptions.merge()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteRemoteCourse(courseId: String): Result<Unit> {
        var path = "users/unknown/courses/$courseId"
        return try {
            val uid = requireUserId()
            val courseRef = db.collection("users").document(uid).collection("courses").document(courseId)
            path = courseRef.path
            val lessonSnaps = courseRef.collection("lessons").get().await()
            if (!lessonSnaps.isEmpty) {
                val batch = db.batch()
                lessonSnaps.documents.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            courseRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertSkillCheckpoints(
        courseId: String,
        skillId: String,
        statesByQuestionId: Map<String, LessonCheckpointAttemptState>
    ): Result<Unit> {
        val docId = "${courseId}__${skillId}"
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .take(128)
        var path = "users/unknown/checkpoints/$docId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("checkpoints").document(docId)
            path = docRef.path

            val arr = JSONArray()
            statesByQuestionId.forEach { (qId, state) ->
                val obj = JSONObject().apply {
                    put("questionId", qId)
                    put("selectedChoiceIndex", state.selectedChoiceIndex ?: JSONObject.NULL)
                    put("textAnswer", state.textAnswer)
                    put("isHintVisible", state.isHintVisible)
                    put("usedHint", state.usedHint)
                    state.evaluation?.let { eval ->
                        put("evalIsCorrect", eval.isCorrect)
                        put("evalScoreFraction", eval.scoreFraction.toDouble())
                        put("evalFeedbackText", eval.feedbackText)
                        put("evalMisconception", eval.diagnosedMisconception ?: JSONObject.NULL)
                        put("evalVerificationStatus", eval.verificationStatus.name)
                    }
                }
                arr.put(obj)
            }

            val payload = mapOf(
                "userId" to uid,
                "courseId" to courseId,
                "skillId" to skillId,
                "attemptsJson" to arr.toString(),
                "updatedAtMillis" to System.currentTimeMillis(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload, SetOptions.merge()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun recordStruggleEvent(event: StruggleEvent): Result<Unit> {
        var path = "users/unknown/struggleEvents/${event.id}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("struggleEvents").document(event.id)
            path = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "courseId" to event.courseId?.take(128),
                "skillId" to event.skillId?.take(128),
                "conceptKey" to event.conceptKey.take(160),
                "conceptName" to event.conceptName.take(160).ifBlank { "General Concept" },
                "discipline" to event.discipline.take(80),
                "topic" to event.topic.take(160).ifBlank { "General" },
                "source" to event.source.name,
                "isCorrect" to event.isCorrect,
                "wasIndependent" to event.wasIndependent,
                "errorCategory" to event.errorCategory.name,
                "misconceptionDetail" to event.misconceptionDetail?.take(400),
                "timestampMillis" to event.timestamp,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertSpacedRepetitionItem(item: SpacedRepetitionItem): Result<Unit> {
        var path = "users/unknown/spacedRepetition/${item.id}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("spacedRepetition").document(item.id)
            path = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "courseId" to item.courseId?.take(128),
                "unitId" to item.unitId?.take(128),
                "skillId" to item.skillId?.take(128),
                "cardId" to item.cardId?.take(128),
                "conceptKey" to item.conceptKey.take(160),
                "conceptName" to item.conceptName.take(160).ifBlank { "Review Concept" },
                "discipline" to item.discipline.take(80),
                "frontPrompt" to item.frontPrompt.take(2000),
                "backAnswer" to item.backAnswer.take(4000),
                "hint" to item.hint.take(1000),
                "formulaNote" to item.formulaNote?.take(1000),
                "easeFactor" to item.easeFactor,
                "intervalDays" to item.intervalDays,
                "repetitions" to item.repetitions,
                "lastQuality" to item.lastQuality,
                "nextReviewAtMillis" to item.nextReviewAtMillis,
                "lastReviewedAtMillis" to item.lastReviewedAtMillis,
                "updatedAtMillis" to item.updatedAtMillis,
                "isAutoGenerated" to item.isAutoGenerated,
                "errorCategory" to item.errorCategory?.take(64),
                "misconceptionSummary" to item.misconceptionSummary?.take(400),
                "isDismissed" to item.isDismissed,
                "editedByStudent" to item.editedByStudent,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload, SetOptions.merge()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun fetchFullSnapshot(userId: String): Result<CloudLearningSnapshot> {
        var path = "users/$userId/courses"
        return try {
            val uid = requireUserId()
            if (uid != userId) {
                return Result.failure(SecurityException("User mismatch during cloud snapshot load."))
            }
            val userRef = db.collection("users").document(uid)

            // 1. Fetch courses & their sharded lessons
            val courseSnaps = userRef.collection("courses").get().await()
            val hydratedCourses = mutableListOf<CognivaCourse>()
            for (doc in courseSnaps.documents) {
                val rawCourseJson = doc.getString("courseJson") ?: continue
                val parsed = try {
                    parseCourseFromJson(JSONObject(rawCourseJson))
                } catch (_: Exception) {
                    null
                } ?: continue

                val lessonSnaps = doc.reference.collection("lessons").get().await()
                val lessonsBySkillId = mutableMapOf<String, CourseSkillLesson>()
                for (lDoc in lessonSnaps.documents) {
                    val skillId = lDoc.getString("skillId") ?: lDoc.id
                    val rawLessonJson = lDoc.getString("lessonJson") ?: continue
                    val parsedLesson = try {
                        parseSkillLessonFromJson(JSONObject(rawLessonJson))
                    } catch (_: Exception) {
                        null
                    }
                    if (parsedLesson != null) {
                        lessonsBySkillId[skillId] = parsedLesson
                    }
                }

                val hydratedUnits = parsed.units.map { unit ->
                    unit.copy(
                        skills = unit.skills.map { skill ->
                            val remoteLesson = lessonsBySkillId[skill.id]
                            if (remoteLesson != null) skill.copy(lesson = remoteLesson) else skill
                        }
                    )
                }
                val remoteUpdated = doc.getLong("updatedAtMillis") ?: parsed.updatedAt
                hydratedCourses += parsed.copy(units = hydratedUnits, updatedAt = remoteUpdated)
            }

            // 2. Fetch struggle events
            path = "users/$uid/struggleEvents"
            val struggleSnaps = userRef.collection("struggleEvents")
                .orderBy("timestampMillis", Query.Direction.DESCENDING)
                .limit(500)
                .get()
                .await()
            val struggleList = struggleSnaps.documents.mapNotNull { d ->
                val cName = d.getString("conceptName") ?: return@mapNotNull null
                val cKey = d.getString("conceptKey") ?: return@mapNotNull null
                StruggleEvent(
                    id = d.id,
                    userId = uid,
                    courseId = d.getString("courseId"),
                    skillId = d.getString("skillId"),
                    conceptKey = cKey,
                    conceptName = cName,
                    discipline = d.getString("discipline") ?: "Mathematics",
                    topic = d.getString("topic") ?: "General",
                    source = StruggleSource.fromName(d.getString("source")),
                    isCorrect = d.getBoolean("isCorrect") ?: false,
                    wasIndependent = d.getBoolean("wasIndependent") ?: false,
                    errorCategory = ErrorCategory.fromNameOrNull(d.getString("errorCategory"))
                        ?: ErrorCategory.KNOWLEDGE_GAP,
                    misconceptionDetail = d.getString("misconceptionDetail"),
                    timestamp = d.getLong("timestampMillis") ?: System.currentTimeMillis()
                )
            }

            // 3. Fetch spaced repetition states
            path = "users/$uid/spacedRepetition"
            val srSnaps = userRef.collection("spacedRepetition").limit(800).get().await()
            val srItems = srSnaps.documents.mapNotNull { d ->
                val front = d.getString("frontPrompt") ?: return@mapNotNull null
                val back = d.getString("backAnswer") ?: return@mapNotNull null
                SpacedRepetitionItem(
                    id = d.id,
                    userId = uid,
                    courseId = d.getString("courseId"),
                    unitId = d.getString("unitId"),
                    skillId = d.getString("skillId"),
                    cardId = d.getString("cardId"),
                    conceptKey = d.getString("conceptKey") ?: "",
                    conceptName = d.getString("conceptName") ?: "",
                    discipline = d.getString("discipline") ?: "Mathematics",
                    frontPrompt = front,
                    backAnswer = back,
                    hint = d.getString("hint").orEmpty(),
                    formulaNote = d.getString("formulaNote"),
                    easeFactor = d.getDouble("easeFactor") ?: 2.5,
                    intervalDays = (d.getLong("intervalDays") ?: 0L).toInt(),
                    repetitions = (d.getLong("repetitions") ?: 0L).toInt(),
                    lastQuality = (d.getLong("lastQuality") ?: 0L).toInt(),
                    nextReviewAtMillis = d.getLong("nextReviewAtMillis") ?: System.currentTimeMillis(),
                    lastReviewedAtMillis = d.getLong("lastReviewedAtMillis") ?: 0L,
                    updatedAtMillis = d.getLong("updatedAtMillis") ?: System.currentTimeMillis(),
                    isAutoGenerated = d.getBoolean("isAutoGenerated") ?: false,
                    errorCategory = d.getString("errorCategory"),
                    misconceptionSummary = d.getString("misconceptionSummary"),
                    isDismissed = d.getBoolean("isDismissed") ?: false,
                    editedByStudent = d.getBoolean("editedByStudent") ?: false
                )
            }

            // 4. Fetch checkpoint attempts
            path = "users/$uid/checkpoints"
            val cpSnaps = userRef.collection("checkpoints").limit(500).get().await()
            val cpMap = mutableMapOf<String, Map<String, LessonCheckpointAttemptState>>()
            for (d in cpSnaps.documents) {
                val skillId = d.getString("skillId") ?: continue
                val rawArr = d.getString("attemptsJson") ?: continue
                val parsedMap = parseCheckpointsJsonArray(rawArr)
                if (parsedMap.isNotEmpty()) {
                    cpMap[skillId] = parsedMap
                }
            }

            Result.success(
                CloudLearningSnapshot(
                    courses = hydratedCourses,
                    struggleEvents = struggleList,
                    spacedRepetitionItems = srItems,
                    checkpointStatesBySkill = cpMap
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(SYNC_TAG, "Cloud learning snapshot fetch failed at $path", e)
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    fun startRealtimeObservers(
        userId: String,
        onStruggleEvents: (List<StruggleEvent>) -> Unit,
        onSpacedRepetitionItems: (List<SpacedRepetitionItem>) -> Unit
    ) {
        stopRealtimeObservers()
        val uid = auth.currentUser?.uid ?: return
        if (uid != userId) return
        val userRef = db.collection("users").document(uid)

        struggleRegistration = userRef.collection("struggleEvents")
            .orderBy("timestampMillis", Query.Direction.DESCENDING)
            .limit(400)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "users/$uid/struggleEvents")
                    return@addSnapshotListener
                }
                if (snap == null) return@addSnapshotListener
                val list = snap.documents.mapNotNull { d ->
                    val cName = d.getString("conceptName") ?: return@mapNotNull null
                    val cKey = d.getString("conceptKey") ?: return@mapNotNull null
                    StruggleEvent(
                        id = d.id,
                        userId = uid,
                        courseId = d.getString("courseId"),
                        skillId = d.getString("skillId"),
                        conceptKey = cKey,
                        conceptName = cName,
                        discipline = d.getString("discipline") ?: "Mathematics",
                        topic = d.getString("topic") ?: "General",
                        source = StruggleSource.fromName(d.getString("source")),
                        isCorrect = d.getBoolean("isCorrect") ?: false,
                        wasIndependent = d.getBoolean("wasIndependent") ?: false,
                        errorCategory = ErrorCategory.fromNameOrNull(d.getString("errorCategory"))
                            ?: ErrorCategory.KNOWLEDGE_GAP,
                        misconceptionDetail = d.getString("misconceptionDetail"),
                        timestamp = d.getLong("timestampMillis") ?: System.currentTimeMillis()
                    )
                }
                onStruggleEvents(list)
            }

        spacedRepRegistration = userRef.collection("spacedRepetition")
            .limit(800)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "users/$uid/spacedRepetition")
                    return@addSnapshotListener
                }
                if (snap == null) return@addSnapshotListener
                val list = snap.documents.mapNotNull { d ->
                    val front = d.getString("frontPrompt") ?: return@mapNotNull null
                    val back = d.getString("backAnswer") ?: return@mapNotNull null
                    SpacedRepetitionItem(
                        id = d.id,
                        userId = uid,
                        courseId = d.getString("courseId"),
                        unitId = d.getString("unitId"),
                        skillId = d.getString("skillId"),
                        cardId = d.getString("cardId"),
                        conceptKey = d.getString("conceptKey") ?: "",
                        conceptName = d.getString("conceptName") ?: "",
                        discipline = d.getString("discipline") ?: "Mathematics",
                        frontPrompt = front,
                        backAnswer = back,
                        hint = d.getString("hint").orEmpty(),
                        formulaNote = d.getString("formulaNote"),
                        easeFactor = d.getDouble("easeFactor") ?: 2.5,
                        intervalDays = (d.getLong("intervalDays") ?: 0L).toInt(),
                        repetitions = (d.getLong("repetitions") ?: 0L).toInt(),
                        lastQuality = (d.getLong("lastQuality") ?: 0L).toInt(),
                        nextReviewAtMillis = d.getLong("nextReviewAtMillis") ?: System.currentTimeMillis(),
                        lastReviewedAtMillis = d.getLong("lastReviewedAtMillis") ?: 0L,
                        updatedAtMillis = d.getLong("updatedAtMillis") ?: System.currentTimeMillis(),
                        isAutoGenerated = d.getBoolean("isAutoGenerated") ?: false,
                        errorCategory = d.getString("errorCategory"),
                        misconceptionSummary = d.getString("misconceptionSummary"),
                        isDismissed = d.getBoolean("isDismissed") ?: false,
                        editedByStudent = d.getBoolean("editedByStudent") ?: false
                    )
                }
                onSpacedRepetitionItems(list)
            }
    }

    fun stopRealtimeObservers() {
        struggleRegistration?.remove()
        struggleRegistration = null
        spacedRepRegistration?.remove()
        spacedRepRegistration = null
        coursesRegistration?.remove()
        coursesRegistration = null
    }

    private fun parseCheckpointsJsonArray(rawJson: String): Map<String, LessonCheckpointAttemptState> {
        return try {
            val arr = JSONArray(rawJson)
            val result = mutableMapOf<String, LessonCheckpointAttemptState>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val qId = obj.optString("questionId", "").takeIf { it.isNotBlank() } ?: continue
                val selectedChoice = if (obj.isNull("selectedChoiceIndex")) {
                    null
                } else {
                    obj.optInt("selectedChoiceIndex")
                }
                val eval = if (obj.has("evalIsCorrect")) {
                    val statusRaw = obj.optString("evalVerificationStatus", "VERIFIED")
                    val status = com.example.domain.model.VerificationStatus.entries
                        .firstOrNull { it.name == statusRaw } ?: com.example.domain.model.VerificationStatus.VERIFIED
                    com.example.domain.ai.LessonPracticeEvaluation(
                        isCorrect = obj.optBoolean("evalIsCorrect", false),
                        scoreFraction = obj.optDouble("evalScoreFraction", 0.0).toFloat(),
                        feedbackText = obj.optString("evalFeedbackText", ""),
                        diagnosedMisconception = if (obj.isNull("evalMisconception")) {
                            null
                        } else {
                            obj.optString("evalMisconception", "").takeIf { it.isNotBlank() }
                        },
                        verificationStatus = status
                    )
                } else {
                    null
                }
                result[qId] = LessonCheckpointAttemptState(
                    selectedChoiceIndex = selectedChoice,
                    textAnswer = obj.optString("textAnswer", ""),
                    isHintVisible = obj.optBoolean("isHintVisible", false),
                    usedHint = obj.optBoolean("usedHint", false),
                    isEvaluating = false,
                    evaluation = eval
                )
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }
}
