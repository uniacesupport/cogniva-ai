package com.example.data.remote

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.data.local.entity.DialogueTurnEntity
import com.example.data.local.entity.KnowledgeComponentEntity
import com.example.data.local.entity.LearningAttemptEntity
import com.example.data.local.entity.TutoringSessionEntity
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class RemoteTutoringSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val rawInputText: String = "",
    val confirmedProblemText: String = "",
    val givenSummary: String = "",
    val requiredSummary: String = "",
    val missingInfoNotes: String = "",
    val discipline: String = "Mathematics",
    val university: String? = null,
    val faculty: String? = null,
    val course: String? = null,
    val topic: String = "",
    val subtopic: String = "",
    val activeKnowledgeComponentId: String? = null,
    val sessionState: String = "WAITING_FOR_STUDENT",
    val pausedFromState: String? = null,
    val pausedStepIndex: Long? = null,
    val currentStepIndex: Long = 0L,
    val totalSteps: Long = 0L,
    val extractionStatus: String = "VERIFIED",
    val aiCapabilityStatus: String = "VERIFIED",
    val independentCompleted: Boolean = false,
    val hintsUsedCount: Long = 0L,
    val clarificationCount: Long = 0L,
    val tutoringMode: String = "GUIDED_SOCRATIC",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RemoteLearningAttempt(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sessionId: String = "",
    val knowledgeComponentId: String = "",
    val conceptName: String = "",
    val discipline: String = "",
    val topic: String = "",
    val eligibleIndependent: Boolean = false,
    val correct: Boolean = false,
    val usedHint: Boolean = false,
    val maxHintLevel: Long = 0L,
    val clarificationRequested: Boolean = false,
    val assistanceType: String = "NONE",
    val misconceptionTag: String? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RemoteCustomKnowledge(
    @DocumentId val id: String = "",
    val userId: String = "",
    val university: String? = null,
    val faculty: String? = null,
    val course: String = "",
    val discipline: String = "",
    val topic: String = "",
    val conceptName: String = "",
    val definition: String = "",
    val formula: String = "",
    val applicableConditions: String = "",
    val sourceReference: String = "",
    val verificationStatus: String = "UNVERIFIED",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RemoteUserProfile(
    val userId: String = "",
    val displayName: String = "",
    val university: String? = null,
    val faculty: String? = null,
    val isAdmin: Boolean = false,
    val onboardingCompleted: Boolean? = null,
    val preferredFacultyIds: List<String> = emptyList(),
    val preferredStartAction: String? = null,
    val isNewlyCreated: Boolean = false
)

class FirestoreSyncRepository(
    private val db: FirebaseFirestore
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    suspend fun refreshAdminClaim(forceRefresh: Boolean = true): Boolean {
        return try {
            val user = auth.currentUser ?: return false
            val tokenResult = user.getIdToken(forceRefresh).await()
            tokenResult.claims["admin"] == true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    suspend fun ensureUserProfile(displayName: String?): Result<RemoteUserProfile> {
        var path = "users"
        return try {
            val uid = requireUserId()
            // Admin privileges come exclusively from Firebase Auth custom claims, never Firestore user doc fields.
            val isAdmin = refreshAdminClaim(forceRefresh = true)
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            val snap = docRef.get().await()
            val safeName = displayName?.takeIf { it.isNotBlank() }?.take(120) ?: "Cogniva Scholar"
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "onboardingCompleted" to false,
                        "preferredFacultyIds" to emptyList<String>(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(
                    RemoteUserProfile(
                        userId = uid,
                        displayName = safeName,
                        university = null,
                        faculty = null,
                        isAdmin = isAdmin,
                        onboardingCompleted = false,
                        preferredFacultyIds = emptyList(),
                        preferredStartAction = null,
                        isNewlyCreated = true
                    )
                )
            } else {
                val existingName = snap.getString("displayName")?.takeIf { it.isNotBlank() } ?: safeName
                val existingUni = snap.getString("university")?.takeIf { it.isNotBlank() }
                val existingFac = snap.getString("faculty")?.takeIf { it.isNotBlank() }
                val onboardingCompleted = snap.getBoolean("onboardingCompleted")
                val preferredFacultyIds = (snap.get("preferredFacultyIds") as? List<*>)
                    ?.mapNotNull { it as? String }
                    ?.filter { it.isNotBlank() }
                    ?: emptyList()
                val preferredStartAction = snap.getString("preferredStartAction")?.takeIf { it.isNotBlank() }
                docRef.update(
                    mapOf(
                        "displayName" to existingName.take(120),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(
                    RemoteUserProfile(
                        userId = uid,
                        displayName = existingName,
                        university = existingUni,
                        faculty = existingFac,
                        isAdmin = isAdmin,
                        onboardingCompleted = onboardingCompleted,
                        preferredFacultyIds = preferredFacultyIds,
                        preferredStartAction = preferredStartAction,
                        isNewlyCreated = false
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserAcademicProfile(
        displayName: String,
        university: String?,
        faculty: String?
    ): Result<RemoteUserProfile> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            val cleanName = displayName.trim().takeIf { it.isNotBlank() }?.take(120)
                ?: auth.currentUser?.displayName?.takeIf { it.isNotBlank() }?.take(120)
                ?: "Cogniva Scholar"
            val cleanUni = university?.trim()?.takeIf { it.isNotBlank() }?.take(160)
            val cleanFac = faculty?.trim()?.takeIf { it.isNotBlank() }?.take(160)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanUni != null) payload["university"] = cleanUni
                if (cleanFac != null) payload["faculty"] = cleanFac
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "displayName" to cleanName,
                        "university" to cleanUni,
                        "faculty" to cleanFac,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            val isAdmin = refreshAdminClaim(forceRefresh = false)
            Result.success(
                RemoteUserProfile(
                    userId = uid,
                    displayName = cleanName,
                    university = cleanUni,
                    faculty = cleanFac,
                    isAdmin = isAdmin
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveOnboardingPreferences(
        displayName: String,
        preferredFacultyIds: List<String>,
        preferredStartAction: String
    ): Result<RemoteUserProfile> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            val cleanFacultyIds = preferredFacultyIds
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .take(20)
            val safeName = displayName.trim().takeIf { it.isNotBlank() }?.take(120)
                ?: auth.currentUser?.displayName?.takeIf { it.isNotBlank() }?.take(120)
                ?: "Cogniva Scholar"
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "onboardingCompleted" to true,
                        "preferredFacultyIds" to cleanFacultyIds,
                        "preferredStartAction" to preferredStartAction,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "onboardingCompleted" to true,
                        "preferredFacultyIds" to cleanFacultyIds,
                        "preferredStartAction" to preferredStartAction,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            val isAdmin = refreshAdminClaim(forceRefresh = false)
            Result.success(
                RemoteUserProfile(
                    userId = uid,
                    displayName = snap.getString("displayName")?.takeIf { it.isNotBlank() } ?: safeName,
                    university = snap.getString("university")?.takeIf { it.isNotBlank() },
                    faculty = snap.getString("faculty")?.takeIf { it.isNotBlank() },
                    isAdmin = isAdmin,
                    onboardingCompleted = true,
                    preferredFacultyIds = cleanFacultyIds,
                    preferredStartAction = preferredStartAction,
                    isNewlyCreated = false
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeSessions(userId: String): Flow<List<RemoteTutoringSession>> = flow {
        if (userId.isBlank()) return@flow
        val path = "users/$userId/sessions"
        emitAll(
            db.collection("users").document(userId).collection("sessions")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        RemoteTutoringSession::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertSession(session: TutoringSessionEntity, isNew: Boolean = false): Result<Unit> {
        var path = "users/unknown/sessions/${session.id}"
        return try {
            val uid = requireUserId()
            require(session.id.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) { "Invalid session ID" }
            val docRef = db.collection("users").document(uid).collection("sessions").document(session.id)
            path = docRef.path

            fun buildCreateMap() = mapOf(
                "userId" to uid,
                "title" to session.title.take(240).ifBlank { "Study Session" },
                "rawInputText" to session.rawInputText.take(8000),
                "confirmedProblemText" to session.confirmedProblemText.take(8000),
                "givenSummary" to session.givenSummary.take(2000),
                "requiredSummary" to session.requiredSummary.take(2000),
                "missingInfoNotes" to session.missingInfoNotes.take(2000),
                "discipline" to session.discipline.take(80),
                "university" to session.university?.take(160),
                "faculty" to session.faculty?.take(160),
                "course" to session.course?.take(120),
                "topic" to session.topic.take(160).ifBlank { "General" },
                "subtopic" to session.subtopic.take(160),
                "activeKnowledgeComponentId" to session.activeKnowledgeComponentId?.take(128),
                "sessionState" to session.sessionState,
                "pausedFromState" to session.pausedFromState,
                "pausedStepIndex" to session.pausedStepIndex,
                "currentStepIndex" to session.currentStepIndex.coerceIn(0, 50),
                "totalSteps" to session.totalSteps.coerceIn(0, 50),
                "extractionStatus" to session.extractionStatus,
                "aiCapabilityStatus" to session.aiCapabilityStatus,
                "independentCompleted" to session.independentCompleted,
                "hintsUsedCount" to session.hintsUsedCount.coerceIn(0, 200),
                "clarificationCount" to session.clarificationCount.coerceIn(0, 200),
                "tutoringMode" to session.tutoringMode,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            if (isNew) {
                docRef.set(buildCreateMap()).await()
            } else {
                val updateMap = mapOf(
                    "title" to session.title.take(240).ifBlank { "Study Session" },
                    "rawInputText" to session.rawInputText.take(8000),
                    "confirmedProblemText" to session.confirmedProblemText.take(8000),
                    "givenSummary" to session.givenSummary.take(2000),
                    "requiredSummary" to session.requiredSummary.take(2000),
                    "missingInfoNotes" to session.missingInfoNotes.take(2000),
                    "discipline" to session.discipline.take(80),
                    "topic" to session.topic.take(160).ifBlank { "General" },
                    "subtopic" to session.subtopic.take(160),
                    "activeKnowledgeComponentId" to session.activeKnowledgeComponentId?.take(128),
                    "sessionState" to session.sessionState,
                    "pausedFromState" to session.pausedFromState,
                    "pausedStepIndex" to session.pausedStepIndex,
                    "currentStepIndex" to session.currentStepIndex.coerceIn(0, 50),
                    "totalSteps" to session.totalSteps.coerceIn(0, 50),
                    "extractionStatus" to session.extractionStatus,
                    "aiCapabilityStatus" to session.aiCapabilityStatus,
                    "independentCompleted" to session.independentCompleted,
                    "hintsUsedCount" to session.hintsUsedCount.coerceIn(0, 200),
                    "clarificationCount" to session.clarificationCount.coerceIn(0, 200),
                    "tutoringMode" to session.tutoringMode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                try {
                    docRef.update(updateMap).await()
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                        docRef.set(buildCreateMap()).await()
                    } else {
                        throw e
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

    suspend fun deleteRemoteSession(sessionId: String): Result<Unit> {
        var path = "users/unknown/sessions/$sessionId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("sessions").document(sessionId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun recordDialogueTurn(turnId: String, turn: DialogueTurnEntity): Result<Unit> {
        var path = "users/unknown/sessions/${turn.sessionId}/dialogue/$turnId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("sessions").document(turn.sessionId)
                .collection("dialogue").document(turnId)
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "sessionId" to turn.sessionId,
                "role" to turn.role,
                "messageType" to turn.messageType.take(64),
                "content" to turn.content.take(16000).ifBlank { "(empty)" },
                "classification" to turn.classification?.take(64),
                "stepIndex" to turn.stepIndex?.coerceIn(0, 50),
                "knowledgeComponentId" to turn.knowledgeComponentId?.take(128),
                "verificationStatus" to turn.verificationStatus,
                "sampleGuidance" to turn.isSampleGuidance,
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

    suspend fun recordLearningAttempt(attemptId: String, attempt: LearningAttemptEntity): Result<Unit> {
        var path = "users/unknown/attempts/$attemptId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("attempts").document(attemptId)
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "sessionId" to attempt.sessionId,
                "knowledgeComponentId" to attempt.knowledgeComponentId.take(128),
                "conceptName" to attempt.conceptName.take(160),
                "discipline" to attempt.discipline.take(80),
                "topic" to attempt.topic.take(160),
                "eligibleIndependent" to attempt.isEligibleIndependent,
                "correct" to attempt.isCorrect,
                "usedHint" to attempt.usedHint,
                "maxHintLevel" to attempt.maxHintLevel.coerceIn(0, 5),
                "clarificationRequested" to attempt.clarificationRequested,
                "assistanceType" to attempt.assistanceType,
                "misconceptionTag" to attempt.misconceptionTag?.take(300),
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

    suspend fun saveCustomKnowledge(kc: KnowledgeComponentEntity): Result<Unit> {
        var path = "users/unknown/customKnowledge/${kc.id}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("customKnowledge").document(kc.id)
            path = docRef.path
            val safeStatus = if (kc.verificationStatus == "PENDING_REVIEW") "PENDING_REVIEW" else "UNVERIFIED"
            val payload = mapOf(
                "userId" to uid,
                "university" to kc.university?.take(160),
                "faculty" to kc.faculty?.take(160),
                "course" to kc.course.take(120).ifBlank { "General Study" },
                "discipline" to kc.discipline.take(80),
                "topic" to kc.topic.take(160).ifBlank { "General" },
                "conceptName" to kc.conceptName.take(160),
                "definition" to kc.definition.take(4000),
                "formula" to kc.formula.take(1000),
                "applicableConditions" to kc.applicableConditions.take(2000),
                "sourceReference" to kc.sourceReference.take(500),
                "verificationStatus" to safeStatus,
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

    suspend fun deleteCustomKnowledge(kcId: String): Result<Unit> {
        var path = "users/unknown/customKnowledge/$kcId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("customKnowledge").document(kcId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
