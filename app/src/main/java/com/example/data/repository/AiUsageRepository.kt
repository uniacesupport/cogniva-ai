package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.domain.ai.AiBudgetConfig
import com.example.domain.ai.AiProviderType
import com.example.domain.ai.AiQuotaCheckResult
import com.example.domain.ai.AiTaskType
import com.example.domain.ai.AiTokenUsage
import com.example.domain.ai.DailyAiUsageSummary
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlin.math.max

private const val USAGE_TAG = "AiUsageRepository"

/**
 * Tracks real, measured AI token & request usage per authenticated user in Firestore under
 * `/users/{uid}/aiUsageDaily/{yyyy-MM-dd}` and `/users/{uid}/aiUsageLogs/{logId}`, and enforces
 * admin-configured daily budgets without any simulated numbers.
 */
class AiUsageRepository(
    private val db: FirebaseFirestore
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth
    private var dailyRegistration: ListenerRegistration? = null

    private val _todayUsage = MutableStateFlow(DailyAiUsageSummary(dateKey = todayUtcKey()))
    val todayUsage: StateFlow<DailyAiUsageSummary> = _todayUsage.asStateFlow()

    fun startObserving(userId: String) {
        stopObserving()
        val uid = auth.currentUser?.uid ?: return
        if (uid != userId) return
        val dateKey = todayUtcKey()
        val docRef = db.collection("users").document(uid)
            .collection("aiUsageDaily").document(dateKey)

        dailyRegistration = docRef.addSnapshotListener { snap, err ->
            if (err != null) {
                handleFirestoreError(err, OperationType.GET, docRef.path)
                return@addSnapshotListener
            }
            if (snap == null || !snap.exists()) {
                _todayUsage.value = DailyAiUsageSummary(dateKey = dateKey)
                return@addSnapshotListener
            }
            val data = snap.data ?: emptyMap()
            _todayUsage.value = parseDailySummary(dateKey, data)
        }
    }

    fun stopObserving() {
        dailyRegistration?.remove()
        dailyRegistration = null
    }

    fun checkQuota(budget: AiBudgetConfig): AiQuotaCheckResult {
        val current = _todayUsage.value
        val activeDateKey = todayUtcKey()
        val effective = if (current.dateKey == activeDateKey) current else DailyAiUsageSummary(dateKey = activeDateKey)

        val tokenFrac = if (budget.dailyTokenLimit > 0L) {
            effective.totalTokens.toFloat() / budget.dailyTokenLimit.toFloat()
        } else 0f
        val reqFrac = if (budget.dailyRequestLimit > 0) {
            effective.totalRequests.toFloat() / budget.dailyRequestLimit.toFloat()
        } else 0f
        val maxFrac = max(tokenFrac, reqFrac).coerceAtLeast(0f)

        val tokenExceeded = budget.dailyTokenLimit > 0L && effective.totalTokens >= budget.dailyTokenLimit
        val reqExceeded = budget.dailyRequestLimit > 0 && effective.totalRequests >= budget.dailyRequestLimit

        if (budget.enforceHardCap && (tokenExceeded || reqExceeded)) {
            return AiQuotaCheckResult(
                allowed = false,
                isNearAlertThreshold = true,
                usageFraction = maxFrac,
                reason = "Cogniva AI daily study budget has been reached for today. Your saved lessons and offline materials remain available."
            )
        }

        val threshold = (budget.alertThresholdPercent.coerceIn(10, 100) / 100f)
        val nearThreshold = (budget.dailyTokenLimit > 0L || budget.dailyRequestLimit > 0) && maxFrac >= threshold
        return AiQuotaCheckResult(
            allowed = true,
            isNearAlertThreshold = nearThreshold,
            usageFraction = maxFrac,
            reason = if (nearThreshold) {
                "Cogniva AI usage is at ${(maxFrac * 100).toInt()}% of today's configured budget."
            } else null
        )
    }

    suspend fun recordUsage(
        provider: AiProviderType,
        modelId: String,
        taskType: AiTaskType,
        usage: AiTokenUsage,
        latencyMs: Long,
        success: Boolean
    ) {
        val dateKey = todayUtcKey()
        // Update in-memory snapshot immediately so budget checks see every request right away
        val cur = _todayUsage.value.let {
            if (it.dateKey == dateKey) it else DailyAiUsageSummary(dateKey = dateKey)
        }
        val safePrompt = usage.promptTokens.coerceAtLeast(0).toLong()
        val safeCompletion = usage.completionTokens.coerceAtLeast(0).toLong()
        val safeTotal = usage.totalTokens.coerceAtLeast((safePrompt + safeCompletion).toInt()).toLong()

        val updatedTokensByProvider = cur.tokensByProvider.toMutableMap().apply {
            this[provider.id] = (this[provider.id] ?: 0L) + safeTotal
        }
        val updatedReqByProvider = cur.requestsByProvider.toMutableMap().apply {
            this[provider.id] = (this[provider.id] ?: 0L) + 1L
        }
        val updatedTokensByTask = cur.tokensByTask.toMutableMap().apply {
            this[taskType.id] = (this[taskType.id] ?: 0L) + safeTotal
        }
        _todayUsage.value = cur.copy(
            totalRequests = cur.totalRequests + 1L,
            totalPromptTokens = cur.totalPromptTokens + safePrompt,
            totalCompletionTokens = cur.totalCompletionTokens + safeCompletion,
            totalTokens = cur.totalTokens + safeTotal,
            tokensByProvider = updatedTokensByProvider,
            requestsByProvider = updatedReqByProvider,
            tokensByTask = updatedTokensByTask,
            updatedAtMillis = System.currentTimeMillis()
        )

        val uid = auth.currentUser?.uid ?: return
        val dailyRef = db.collection("users").document(uid)
            .collection("aiUsageDaily").document(dateKey)
        try {
            val dailyUpdate = mapOf(
                "userId" to uid,
                "dateKey" to dateKey,
                "totalRequests" to FieldValue.increment(1L),
                "totalPromptTokens" to FieldValue.increment(safePrompt),
                "totalCompletionTokens" to FieldValue.increment(safeCompletion),
                "totalTokens" to FieldValue.increment(safeTotal),
                "tokensByProvider.${provider.id}" to FieldValue.increment(safeTotal),
                "requestsByProvider.${provider.id}" to FieldValue.increment(1L),
                "tokensByTask.${taskType.id}" to FieldValue.increment(safeTotal),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            dailyRef.set(dailyUpdate, SetOptions.merge()).await()

            val logId = "log_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"
            val logRef = db.collection("users").document(uid)
                .collection("aiUsageLogs").document(logId)
            val logPayload = mapOf(
                "userId" to uid,
                "dateKey" to dateKey,
                "provider" to provider.id,
                "modelId" to modelId.take(120),
                "taskType" to taskType.id,
                "promptTokens" to safePrompt,
                "completionTokens" to safeCompletion,
                "totalTokens" to safeTotal,
                "latencyMs" to latencyMs.coerceAtLeast(0L),
                "success" to success,
                "createdAt" to FieldValue.serverTimestamp()
            )
            logRef.set(logPayload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(USAGE_TAG, "Failed to persist AI telemetry to Firestore", e)
            handleFirestoreError(e, OperationType.WRITE, dailyRef.path)
        }
    }

    private fun parseDailySummary(dateKey: String, data: Map<String, Any?>): DailyAiUsageSummary {
        @Suppress("UNCHECKED_CAST")
        val rawTokProv = data["tokensByProvider"] as? Map<String, Any?> ?: emptyMap()
        @Suppress("UNCHECKED_CAST")
        val rawReqProv = data["requestsByProvider"] as? Map<String, Any?> ?: emptyMap()
        @Suppress("UNCHECKED_CAST")
        val rawTokTask = data["tokensByTask"] as? Map<String, Any?> ?: emptyMap()

        val updatedAt = when (val ts = data["updatedAt"]) {
            is Timestamp -> ts.toDate().time
            is Number -> ts.toLong()
            else -> null
        }

        return DailyAiUsageSummary(
            dateKey = dateKey,
            totalRequests = (data["totalRequests"] as? Number)?.toLong() ?: 0L,
            totalPromptTokens = (data["totalPromptTokens"] as? Number)?.toLong() ?: 0L,
            totalCompletionTokens = (data["totalCompletionTokens"] as? Number)?.toLong() ?: 0L,
            totalTokens = (data["totalTokens"] as? Number)?.toLong() ?: 0L,
            tokensByProvider = rawTokProv.mapValues { (_, v) -> (v as? Number)?.toLong() ?: 0L },
            requestsByProvider = rawReqProv.mapValues { (_, v) -> (v as? Number)?.toLong() ?: 0L },
            tokensByTask = rawTokTask.mapValues { (_, v) -> (v as? Number)?.toLong() ?: 0L },
            updatedAtMillis = updatedAt
        )
    }

    companion object {
        fun todayUtcKey(): String {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            return fmt.format(Date())
        }
    }
}
