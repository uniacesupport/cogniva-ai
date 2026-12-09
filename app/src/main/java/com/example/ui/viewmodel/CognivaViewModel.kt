package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.local.CognivaDatabase
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.ClarificationEventEntity
import com.example.data.local.entity.DialogueTurnEntity
import com.example.data.local.entity.HintEventEntity
import com.example.data.local.entity.KnowledgeComponentEntity
import com.example.data.local.entity.LearningAttemptEntity
import com.example.data.local.entity.ProblemStepEntity
import com.example.data.local.entity.TutoringSessionEntity
import com.example.data.remote.FirestoreSyncRepository
import com.example.data.repository.CognivaRepository
import com.example.domain.ai.FirebaseAiGateway
import com.example.domain.ai.StepChoicesResult
import com.example.domain.engine.DocumentAttachmentProcessor
import com.example.domain.model.AdaptiveRecommendation
import com.example.domain.model.AttachmentInfo
import com.example.domain.model.ConceptMasterySummary
import com.example.domain.model.Discipline
import com.example.domain.model.VerificationStatus
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class CognivaViewModel(
    val currentUserId: String,
    val userDisplayName: String?,
    private val repository: CognivaRepository,
    private val clearLocalUserCacheOnStart: Boolean = false
) : ViewModel() {

    val aiAvailable: Boolean = repository.aiGateway.liveAiAvailable
    val aiStatus: VerificationStatus = repository.aiGateway.capabilityStatus
    val aiCapabilityNotice: String = repository.aiGateway.capabilityNotice

    val knowledgeComponents: StateFlow<List<KnowledgeComponentEntity>> =
        repository.observeKnowledgeComponents()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sessions: StateFlow<List<TutoringSessionEntity>> =
        repository.observeSessions()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val learningAttempts: StateFlow<List<LearningAttemptEntity>> =
        repository.observeLearningAttempts()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val auditLogs: StateFlow<List<AuditLogEntity>> =
        repository.observeAuditLogs()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val conceptMastery: StateFlow<List<ConceptMasterySummary>> =
        combine(learningAttempts, knowledgeComponents) { attempts, kcs ->
            repository.computeConceptMastery(attempts, kcs)
        }.flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val adaptiveRecommendations: StateFlow<List<AdaptiveRecommendation>> =
        combine(conceptMastery, sessions, knowledgeComponents) { mastery, sess, kcs ->
            repository.generateAdaptiveRecommendations(mastery, sess, kcs)
        }.flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeSessionId = MutableStateFlow<String?>(null)
    val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    val activeSession: StateFlow<TutoringSessionEntity?> =
        _activeSessionId.flatMapLatest { id ->
            if (id == null) flowOf(null) else repository.observeSession(id)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activeSteps: StateFlow<List<ProblemStepEntity>> =
        _activeSessionId.flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeStepsForSession(id)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeDialogue: StateFlow<List<DialogueTurnEntity>> =
        _activeSessionId.flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeDialogueForSession(id)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeHints: StateFlow<List<HintEventEntity>> =
        _activeSessionId.flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeHintsForSession(id)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeClarifications: StateFlow<List<ClarificationEventEntity>> =
        _activeSessionId.flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeClarificationsForSession(id)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _pendingAttachment = MutableStateFlow<AttachmentInfo?>(null)
    val pendingAttachment: StateFlow<AttachmentInfo?> = _pendingAttachment.asStateFlow()

    private val _pendingPdfPreview = MutableStateFlow<Bitmap?>(null)
    val pendingPdfPreview: StateFlow<Bitmap?> = _pendingPdfPreview.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    private val _activeStepChoices = MutableStateFlow<StepChoicesResult?>(null)
    val activeStepChoices: StateFlow<StepChoicesResult?> = _activeStepChoices.asStateFlow()

    private val _isGeneratingChoices = MutableStateFlow(false)
    val isGeneratingChoices: StateFlow<Boolean> = _isGeneratingChoices.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            if (clearLocalUserCacheOnStart) {
                repository.clearUserScopedLocalCache()
            }
            repository.ensureSeededKnowledgeBase()
            repository.syncRemoteStateOnSignIn(userDisplayName).onFailure { err ->
                _statusMessage.value = "Cloud profile sync notice: ${err.localizedMessage ?: "offline"}"
            }
        }
    }

    fun selectAttachmentUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _isProcessing.value = true
            val result = DocumentAttachmentProcessor.inspectAttachment(context, uri)
            result.onSuccess { info ->
                _pendingAttachment.value = info
                _pendingPdfPreview.value = if (info.isPdf) {
                    DocumentAttachmentProcessor.renderPdfFirstPagePreview(context, uri)
                } else {
                    null
                }
            }.onFailure { err ->
                _statusMessage.value = "Could not inspect attached file: ${err.localizedMessage ?: "Unknown error"}"
            }
            _isProcessing.value = false
        }
    }

    fun clearAttachment() {
        _pendingAttachment.value = null
        _pendingPdfPreview.value = null
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun openSession(sessionId: String) {
        _activeStepChoices.value = null
        _activeSessionId.value = sessionId
    }

    fun startNewSession(
        context: Context,
        problemText: String,
        selectedDiscipline: Discipline?,
        university: String?,
        faculty: String?,
        course: String?,
        onCreated: (String) -> Unit
    ) {
        val attachment = _pendingAttachment.value
        if (problemText.isBlank() && attachment == null) {
            _statusMessage.value = "Please enter a problem statement or attach a photo / PDF first."
            return
        }
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                val session = repository.createSessionFromInput(
                    context = context.applicationContext,
                    problemText = problemText,
                    attachment = attachment,
                    selectedDiscipline = selectedDiscipline,
                    university = university,
                    faculty = faculty,
                    course = course
                )
                _pendingAttachment.value = null
                _pendingPdfPreview.value = null
                _activeSessionId.value = session.id
                onCreated(session.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusMessage.value = "Could not start session: ${e.localizedMessage ?: "Unknown error"}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun confirmProblemStatement(sessionId: String, confirmedText: String, discipline: Discipline) {
        if (confirmedText.isBlank()) {
            _statusMessage.value = "Please transcribe or enter the problem statement before confirming."
            return
        }
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                repository.confirmProblemStatement(sessionId, confirmedText, discipline)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusMessage.value = "Problem setup failed: ${e.localizedMessage ?: "Unknown error"}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun submitStudentResponse(sessionId: String, responseText: String) {
        if (responseText.isBlank()) return
        _activeStepChoices.value = null
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                repository.submitStudentResponse(sessionId, responseText)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusMessage.value = "Evaluation failed: ${e.localizedMessage ?: "Unknown error"}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun toggleOrLoadStepChoices(sessionId: String) {
        val stepIndex = activeSession.value?.currentStepIndex
        val existing = _activeStepChoices.value
        if (existing != null && existing.stepIndex == stepIndex) {
            _activeStepChoices.value = null
            return
        }
        viewModelScope.launch {
            _isGeneratingChoices.value = true
            try {
                val res = repository.generateChoicesForCurrentStep(sessionId)
                if (res != null) {
                    if (res.options.isEmpty()) {
                        _statusMessage.value = res.promptCaption
                    } else {
                        _activeStepChoices.value = res
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusMessage.value = "Could not load choices: ${e.localizedMessage ?: "Unknown error"}"
            } finally {
                _isGeneratingChoices.value = false
            }
        }
    }

    fun submitChoiceResponse(sessionId: String, choiceLabel: String) {
        _activeStepChoices.value = null
        submitStudentResponse(sessionId, choiceLabel)
    }

    fun revealCurrentStep(sessionId: String) {
        _activeStepChoices.value = null
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                repository.revealCurrentStep(sessionId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusMessage.value = "Could not reveal step: ${e.localizedMessage ?: "Unknown error"}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun requestWhyClarification(sessionId: String, customQuestion: String) {
        _activeStepChoices.value = null
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                repository.requestClarification(sessionId, customQuestion)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusMessage.value = "Clarification failed: ${e.localizedMessage ?: "Unknown error"}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun requestNextHint(sessionId: String) {
        _activeStepChoices.value = null
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                repository.requestNextHint(sessionId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusMessage.value = "Could not load hint: ${e.localizedMessage ?: "Unknown error"}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            if (_activeSessionId.value == sessionId) {
                _activeSessionId.value = null
            }
            repository.deleteSession(sessionId)
        }
    }

    fun addCustomKnowledgeEntry(
        university: String?,
        faculty: String?,
        course: String,
        discipline: Discipline,
        topic: String,
        conceptName: String,
        definition: String,
        formula: String,
        applicableConditions: String,
        sourceReference: String
    ) {
        if (conceptName.isBlank() || definition.isBlank()) {
            _statusMessage.value = "Concept name and definition are required."
            return
        }
        viewModelScope.launch {
            repository.addCustomKnowledgeComponent(
                university = university,
                faculty = faculty,
                course = course,
                discipline = discipline,
                topic = topic,
                conceptName = conceptName,
                definition = definition,
                formula = formula,
                applicableConditions = applicableConditions,
                sourceReference = sourceReference
            )
            _statusMessage.value = "Saved '$conceptName' as UNVERIFIED custom entry."
        }
    }

    companion object {
        fun createFactory(
            context: Context,
            userId: String,
            displayName: String?
        ): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            return viewModelFactory {
                initializer {
                    val localDb = CognivaDatabase.getInstance(appContext)
                    val firestore = FirebaseFirestore.getInstance(
                        appContext.getString(R.string.firestore_database_id)
                    )
                    val repository = CognivaRepository(
                        dao = localDb.cognivaDao(),
                        aiGateway = FirebaseAiGateway(),
                        firestoreSync = FirestoreSyncRepository(firestore)
                    )
                    val prefs = appContext.getSharedPreferences("cogniva_account_scope", Context.MODE_PRIVATE)
                    val previousUid = prefs.getString("active_uid", null)
                    val switchedAccount = previousUid != null && previousUid != userId
                    prefs.edit().putString("active_uid", userId).apply()
                    CognivaViewModel(
                        currentUserId = userId,
                        userDisplayName = displayName,
                        repository = repository,
                        clearLocalUserCacheOnStart = switchedAccount
                    )
                }
            }
        }
    }
}
