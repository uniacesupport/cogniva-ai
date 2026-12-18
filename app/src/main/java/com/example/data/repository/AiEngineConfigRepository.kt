package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.domain.ai.AiEngineConfig
import com.example.domain.ai.AiProviderCredentials
import com.example.domain.ai.AiProviderType
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

/**
 * Observes and updates the global runtime AI engine configuration at `/appConfig/aiProvider`.
 * All authenticated students receive live provider/model updates without app restarts; writes
 * are strictly gated to verified admins (`request.auth.token.admin == true`) in `firestore.rules`.
 */
class AiEngineConfigRepository(
    private val db: FirebaseFirestore
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private val _config = MutableStateFlow(AiEngineConfig())
    val config: StateFlow<AiEngineConfig> = _config.asStateFlow()

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    private val _isLoaded = MutableStateFlow(false)
    val isLoaded: StateFlow<Boolean> = _isLoaded.asStateFlow()

    private var registration: ListenerRegistration? = null
    private var activeUserId: String? = null

    fun startObserving(userId: String) {
        if (userId.isBlank()) return
        if (activeUserId == userId && registration != null) return
        stopObserving()
        activeUserId = userId
        _syncError.value = null
        _isLoaded.value = false

        registration = db.collection(COLLECTION_APP_CONFIG)
            .document(DOC_AI_PROVIDER)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.GET, CONFIG_PATH)
                    _syncError.value = error.localizedMessage ?: "Failed to load AI engine configuration."
                    _isLoaded.value = true
                    return@addSnapshotListener
                }
                if (snapshot != null && snapshot.exists()) {
                    _config.value = AiEngineConfig.fromFirestoreMap(snapshot.data)
                } else {
                    _config.value = AiEngineConfig()
                }
                _syncError.value = null
                _isLoaded.value = true
            }
    }

    fun stopObserving() {
        registration?.remove()
        registration = null
        activeUserId = null
        _isLoaded.value = false
    }

    suspend fun saveConfig(newConfig: AiEngineConfig): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Must be signed in as an admin to update AI settings."))

        val validationError = newConfig.validateForSave(
            isProviderCredentialReady = AiProviderCredentials::isConfigured,
            secretEnvName = AiProviderCredentials::secretEnvName
        )
        if (validationError != null) {
            return Result.failure(IllegalStateException(validationError))
        }

        val payload = newConfig.toFirestoreMap(updatedByUid = uid) +
            ("updatedAt" to FieldValue.serverTimestamp())

        return try {
            db.collection(COLLECTION_APP_CONFIG)
                .document(DOC_AI_PROVIDER)
                .set(payload)
                .await()
            _config.value = newConfig.copy(
                updatedBy = uid,
                updatedAtMillis = System.currentTimeMillis()
            )
            _syncError.value = null
            _isLoaded.value = true
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, CONFIG_PATH)
            Result.failure(e)
        }
    }

    companion object {
        const val COLLECTION_APP_CONFIG = "appConfig"
        const val DOC_AI_PROVIDER = "aiProvider"
        const val CONFIG_PATH = "$COLLECTION_APP_CONFIG/$DOC_AI_PROVIDER"
    }
}
