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
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.RevisionFrequency
import com.example.data.remote.FirestoreSyncRepository
import com.example.data.remote.LearningCloudSyncRepository
import com.example.data.repository.AdaptiveLearningRepository
import com.example.data.repository.AiEngineConfigRepository
import com.example.data.repository.AiUsageRepository
import com.example.data.repository.CognivaRepository
import com.example.data.repository.CourseCatalogRepository
import com.example.data.repository.CourseRepository
import com.example.domain.ai.AiEngineConfig
import com.example.domain.ai.AiProviderModelScanner
import com.example.domain.ai.AiProviderType
import com.example.domain.ai.AiQuotaCheckResult
import com.example.domain.ai.CognivaBrandSanitizer
import com.example.domain.ai.CognivaCourse
import com.example.domain.ai.ConnectionTestResult
import com.example.domain.ai.CourseCurriculumSkill
import com.example.domain.ai.CourseCurriculumUnit
import com.example.domain.ai.CourseFlashcard
import com.example.domain.ai.CourseOutlinePlan
import com.example.domain.ai.CourseUnitScope
import com.example.domain.ai.CurriculumCoverageMode
import com.example.domain.ai.CurriculumDepth
import com.example.domain.ai.DailyAiUsageSummary
import com.example.domain.ai.DrillEvaluationResult
import com.example.domain.ai.DrillQuestion
import com.example.domain.ai.DrillType
import com.example.domain.ai.ExampleGenerationIntent
import com.example.domain.ai.FirebaseAiGateway
import com.example.domain.ai.FlashcardRecallStatus
import com.example.domain.ai.LessonChatMessage
import com.example.domain.ai.LessonPracticeQuestion
import com.example.domain.ai.ProviderScanState
import com.example.domain.ai.ScratchWorkCheckResult
import com.example.domain.ai.ScratchWorkVerdict
import com.example.domain.ai.StepChoicesResult
import com.example.domain.engine.DailyFocusSummary
import com.example.domain.engine.DailyStudyGoalEngine
import com.example.domain.engine.DailyStudyGoalState
import com.example.domain.engine.DocumentAttachmentProcessor
import com.example.domain.engine.LessonAdaptiveSupport
import com.example.domain.engine.LessonCheckpointAttemptState
import com.example.domain.engine.ReviewQuality
import com.example.domain.engine.SpacedRepetitionEngine
import com.example.domain.engine.SpacedRepetitionItem
import com.example.domain.engine.TutoringFlowSupport
import com.example.domain.model.AdaptiveRecommendation
import com.example.domain.model.AttachmentInfo
import com.example.domain.model.CatalogCourse
import com.example.domain.model.CatalogDepartment
import com.example.domain.model.CatalogFaculty
import com.example.domain.model.CatalogSearchEngine
import com.example.domain.model.ConceptMasterySummary
import com.example.domain.model.ConceptStruggleProfile
import com.example.domain.model.CourseAnalyticsOverview
import com.example.domain.model.CurriculumVersion
import com.example.domain.model.Discipline
import com.example.domain.model.ErrorCategory
import com.example.domain.model.OnboardingResolver
import com.example.domain.model.OnboardingStartAction
import com.example.domain.model.SessionState
import com.example.domain.model.StruggleProfileEngine
import com.example.domain.model.StruggleSource
import com.example.domain.model.TutoringMode
import com.example.domain.model.VerificationStatus
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

sealed interface DrillFlowState {
    data object Idle : DrillFlowState

    data class Loading(
        val title: String,
        val drillType: DrillType
    ) : DrillFlowState

    data class Active(
        val question: DrillQuestion,
        val selectedOptionId: String? = null,
        val studentExplanation: String = "",
        val isEvaluating: Boolean = false,
        val evaluationResult: DrillEvaluationResult? = null,
        val drillsCompletedCount: Int = 0
    ) : DrillFlowState
}

sealed interface PhotoCaptureFlowState {
    data object Idle : PhotoCaptureFlowState

    data class EditingPhoto(
        val sourceUri: Uri,
        val displayName: String
    ) : PhotoCaptureFlowState

    data class Analyzing(
        val croppedUri: Uri,
        val sourceUri: Uri,
        val displayName: String
    ) : PhotoCaptureFlowState

    data class ReviewingOcr(
        val croppedUri: Uri,
        val sourceUri: Uri,
        val displayName: String,
        val extractedText: String,
        val detectedDiscipline: Discipline,
        val extractionStatus: VerificationStatus,
        val ambiguityNote: String,
        val detectedAttemptText: String = ""
    ) : PhotoCaptureFlowState

    data class Error(
        val croppedUri: Uri,
        val sourceUri: Uri,
        val displayName: String,
        val message: String
    ) : PhotoCaptureFlowState
}

data class PendingTutorSessionState(
    val title: String,
    val subtitle: String? = null,
    val errorMessage: String? = null,
    val returnRoute: String? = null,
    val restoresOverlay: Boolean = false
)

data class UserProfileState(
    val displayName: String = "",
    val university: String = "",
    val faculty: String = "",
    val isAdmin: Boolean = false,
    val isSyncing: Boolean = false,
    val isProfileLoaded: Boolean = false,
    val onboardingCompleted: Boolean? = null,
    val preferredFacultyIds: List<String> = emptyList(),
    val preferredStartAction: OnboardingStartAction = OnboardingStartAction.SOLVE_PROBLEM,
    val lastSyncedAt: Long? = null,
    val syncError: String? = null
)

sealed class CourseGenerationFlowState {
    object Idle : CourseGenerationFlowState()
    object DirectoryBrowser : CourseGenerationFlowState()
    object AdminStudio : CourseGenerationFlowState()
    data class PromptInput(
        val initialInput: String = "",
        val attachment: AttachmentInfo? = null,
        val depth: CurriculumDepth = CurriculumDepth.BALANCED,
        val unitScope: CourseUnitScope = CourseUnitScope.AUTO,
        val errorMessage: String? = null
    ) : CourseGenerationFlowState()
    data class Generating(
        val promptSnippet: String,
        val depth: CurriculumDepth,
        val unitScope: CourseUnitScope = CourseUnitScope.AUTO,
        val hasAttachment: Boolean = false,
        val isRefining: Boolean = false
    ) : CourseGenerationFlowState()
    data class ReviewOutline(
        val plan: CourseOutlinePlan,
        val originalPrompt: String,
        val attachment: AttachmentInfo?,
        val currentDepth: CurriculumDepth,
        val currentUnitScope: CourseUnitScope = CourseUnitScope.AUTO,
        val refinementText: String = "",
        val isRefiningInProgress: Boolean = false,
        val errorMessage: String? = null
    ) : CourseGenerationFlowState()
    data class FiringUpCourse(
        val courseTitle: String,
        val totalSkills: Int
    ) : CourseGenerationFlowState()
    data class CourseDetail(
        val course: CognivaCourse
    ) : CourseGenerationFlowState()
    data class LessonReader(
        val course: CognivaCourse,
        val unitIndex: Int,
        val skillIndex: Int,
        val isLoadingLesson: Boolean = false,
        val errorMessage: String? = null
    ) : CourseGenerationFlowState() {
        val currentUnit: CourseCurriculumUnit?
            get() = course.units.getOrNull(unitIndex)
        val currentSkill: CourseCurriculumSkill?
            get() = currentUnit?.skills?.getOrNull(skillIndex)
    }
    data class FlashcardReview(
        val course: CognivaCourse,
        val unitIndex: Int,
        val queueCardIds: List<String> = emptyList(),
        val currentQueueIndex: Int = 0,
        val isFlipped: Boolean = false,
        val isHintVisible: Boolean = false,
        val gotItCardIds: Set<String> = emptySet(),
        val missedCardIds: Set<String> = emptySet(),
        val isSessionComplete: Boolean = false,
        val isLoadingDeck: Boolean = false,
        val errorMessage: String? = null,
        val reviewingMissedOnly: Boolean = false
    ) : CourseGenerationFlowState() {
        val currentUnit: CourseCurriculumUnit?
            get() = course.units.getOrNull(unitIndex)
        val currentCard: CourseFlashcard?
            get() {
                val unit = currentUnit ?: return null
                val targetId = queueCardIds.getOrNull(currentQueueIndex) ?: return null
                return unit.flashcards.firstOrNull { it.id == targetId }
            }
        val masteredInUnitCount: Int
            get() = currentUnit?.flashcards?.count { it.recallStatus == FlashcardRecallStatus.MASTERED } ?: 0
        val weakestMissedSkillName: String?
            get() {
                val unit = currentUnit ?: return null
                val missedCards = unit.flashcards.filter {
                    it.id in missedCardIds || it.recallStatus == FlashcardRecallStatus.NEEDS_REVIEW
                }
                return missedCards
                    .groupingBy { it.skillName }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.key
                    ?: missedCards.firstOrNull()?.skillName
            }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class CognivaViewModel(
    val currentUserId: String,
    val userDisplayName: String?,
    private val repository: CognivaRepository,
    private val courseRepository: CourseRepository,
    private val catalogRepository: CourseCatalogRepository,
    private val appPreferences: AppPreferences? = null,
    private val clearLocalUserCacheOnStart: Boolean = false,
    private val aiEngineConfigRepo: AiEngineConfigRepository? = null,
    private val learningCloudSync: LearningCloudSyncRepository? = null,
    private val adaptiveLearningRepo: AdaptiveLearningRepository? = null,
    private val aiUsageRepo: AiUsageRepository? = null
) : ViewModel() {

    val aiEngineConfig: StateFlow<AiEngineConfig> =
        aiEngineConfigRepo?.config ?: MutableStateFlow(AiEngineConfig())

    val aiEngineSyncError: StateFlow<String?> =
        aiEngineConfigRepo?.syncError ?: MutableStateFlow(null)

    val isAiEngineConfigLoaded: StateFlow<Boolean> =
        aiEngineConfigRepo?.isLoaded ?: MutableStateFlow(true)

    val dailyAiUsage: StateFlow<DailyAiUsageSummary> =
        aiUsageRepo?.todayUsage ?: MutableStateFlow(DailyAiUsageSummary())

    val aiQuotaStatus: StateFlow<AiQuotaCheckResult> =
        combine(dailyAiUsage, aiEngineConfig) { _, cfg ->
            aiUsageRepo?.checkQuota(cfg.budgetConfig) ?: AiQuotaCheckResult()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AiQuotaCheckResult())

    private val _providerScanStates = MutableStateFlow<Map<AiProviderType, ProviderScanState>>(emptyMap())
    val providerScanStates: StateFlow<Map<AiProviderType, ProviderScanState>> =
        _providerScanStates.asStateFlow()

    private val _connectionTestStates = MutableStateFlow<Map<AiProviderType, ConnectionTestResult>>(emptyMap())
    val connectionTestStates: StateFlow<Map<AiProviderType, ConnectionTestResult>> =
        _connectionTestStates.asStateFlow()

    private val _isSavingAiEngineConfig = MutableStateFlow(false)
    val isSavingAiEngineConfig: StateFlow<Boolean> = _isSavingAiEngineConfig.asStateFlow()

    private val _aiEngineSaveStatus = MutableStateFlow<String?>(null)
    val aiEngineSaveStatus: StateFlow<String?> = _aiEngineSaveStatus.asStateFlow()

    private val _aiEngineSaveIsError = MutableStateFlow(false)
    val aiEngineSaveIsError: StateFlow<Boolean> = _aiEngineSaveIsError.asStateFlow()

    val aiAvailable: Boolean
        get() = repository.aiGateway.liveAiAvailable

    val aiStatus: VerificationStatus
        get() = repository.aiGateway.capabilityStatus

    val aiCapabilityNotice: String
        get() = repository.aiGateway.capabilityNotice

    val courses: StateFlow<List<CognivaCourse>> = repository.observeCourses()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val catalogFaculties: StateFlow<List<CatalogFaculty>> = catalogRepository.faculties
    val catalogDepartments: StateFlow<List<CatalogDepartment>> = catalogRepository.departments
    val catalogCourses: StateFlow<List<CatalogCourse>> = catalogRepository.courses
    val catalogAnalytics: StateFlow<Map<String, CourseAnalyticsOverview>> = catalogRepository.analyticsByCourse
    val isCatalogLoading: StateFlow<Boolean> = catalogRepository.isLoading
    val catalogError: StateFlow<String?> = catalogRepository.catalogError

    private val _isEnrollingInCourse = MutableStateFlow(false)
    val isEnrollingInCourse: StateFlow<Boolean> = _isEnrollingInCourse.asStateFlow()

    private val _courseFlowState = MutableStateFlow<CourseGenerationFlowState>(CourseGenerationFlowState.Idle)
    val courseFlowState: StateFlow<CourseGenerationFlowState> = _courseFlowState.asStateFlow()

    private val _directoryInitialFacultyId = MutableStateFlow<String?>(null)
    val directoryInitialFacultyId: StateFlow<String?> = _directoryInitialFacultyId.asStateFlow()

    private val _showOnboarding = MutableStateFlow(false)
    val showOnboarding: StateFlow<Boolean> = _showOnboarding.asStateFlow()

    private val _isCustomizingInterests = MutableStateFlow(false)
    val isCustomizingInterests: StateFlow<Boolean> = _isCustomizingInterests.asStateFlow()

    private val _isSavingOnboarding = MutableStateFlow(false)
    val isSavingOnboarding: StateFlow<Boolean> = _isSavingOnboarding.asStateFlow()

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

    val practiceQuizController: PracticeQuizController by lazy {
        PracticeQuizController(
            repository = repository,
            coroutineScope = viewModelScope,
            onMarkSkillMastered = { courseId, skillId ->
                setCourseSkillMastery(courseId, skillId, isMastered = true)
            }
        )
    }

    val practiceQuizState: StateFlow<PracticeQuizFlowState>
        get() = practiceQuizController.state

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

    val struggleProfiles: StateFlow<List<ConceptStruggleProfile>> =
        combine(
            adaptiveLearningRepo?.struggleEvents ?: MutableStateFlow(emptyList()),
            learningAttempts
        ) { events, attempts ->
            StruggleProfileEngine.buildProfiles(events, attempts)
        }.flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val spacedRepetitionItems: StateFlow<List<SpacedRepetitionItem>> =
        adaptiveLearningRepo?.spacedRepetitionItems ?: MutableStateFlow(emptyList())

    val dueSpacedRepetitionItems: StateFlow<List<SpacedRepetitionItem>> =
        combine(spacedRepetitionItems, struggleProfiles) { items, profiles ->
            SpacedRepetitionEngine.buildDueQueue(items, profiles)
        }.flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dailyReviewGoal: StateFlow<Int> =
        (appPreferences?.dailyReviewGoal ?: flowOf(5))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 5)

    val revisionFrequency: StateFlow<RevisionFrequency> =
        (appPreferences?.revisionFrequency ?: flowOf(RevisionFrequency.DAILY))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RevisionFrequency.DAILY)

    val reminderEnabled: StateFlow<Boolean> =
        (appPreferences?.reminderEnabled ?: flowOf(false))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val reminderHour: StateFlow<Int> =
        (appPreferences?.reminderHour ?: flowOf(19))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 19)

    val reminderMinute: StateFlow<Int> =
        (appPreferences?.reminderMinute ?: flowOf(0))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val bookmarkedLessonKeys: StateFlow<Set<String>> =
        (appPreferences?.bookmarkedLessonKeys ?: flowOf(emptySet()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val dailyFocusSummary: StateFlow<DailyFocusSummary> =
        combine(spacedRepetitionItems, struggleProfiles, dailyReviewGoal) { items, profiles, goal ->
            SpacedRepetitionEngine.computeDailyFocusSummary(
                items = items,
                profiles = profiles,
                dailyGoal = goal
            )
        }.flowOn(Dispatchers.Default)
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                DailyFocusSummary(
                    dueCount = 0,
                    activeCardCount = 0,
                    autoMistakeCardCount = 0,
                    reviewedTodayCount = 0,
                    dailyGoal = 5,
                    retentionPercent = null,
                    estimatedMinutes = 0,
                    topWeakProfiles = emptyList()
                )
            )

    val dailyStudyGoalState: StateFlow<DailyStudyGoalState> =
        combine(
            adaptiveLearningRepo?.struggleEvents ?: MutableStateFlow(emptyList()),
            learningAttempts,
            spacedRepetitionItems,
            dailyReviewGoal
        ) { events, attempts, srItems, goal ->
            val timestamps = buildList<Long> {
                events.forEach { if (it.timestamp > 0L) add(it.timestamp) }
                attempts.forEach { if (it.timestamp > 0L) add(it.timestamp) }
                srItems.forEach { if (it.lastReviewedAtMillis > 0L) add(it.lastReviewedAtMillis) }
            }
            DailyStudyGoalEngine.compute(
                eventTimestampsMillis = timestamps,
                dailyGoal = goal
            )
        }.flowOn(Dispatchers.Default)
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                DailyStudyGoalState()
            )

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

    private val _photoCaptureState = MutableStateFlow<PhotoCaptureFlowState>(PhotoCaptureFlowState.Idle)
    val photoCaptureState: StateFlow<PhotoCaptureFlowState> = _photoCaptureState.asStateFlow()

    private val _isExtractingKnowledge = MutableStateFlow(false)
    val isExtractingKnowledge: StateFlow<Boolean> = _isExtractingKnowledge.asStateFlow()

    private val _isGeneratingSimilar = MutableStateFlow(false)
    val isGeneratingSimilar: StateFlow<Boolean> = _isGeneratingSimilar.asStateFlow()

    private val _isCheckingScratchWork = MutableStateFlow(false)
    val isCheckingScratchWork: StateFlow<Boolean> = _isCheckingScratchWork.asStateFlow()

    private val _scratchWorkResult = MutableStateFlow<ScratchWorkCheckResult?>(null)
    val scratchWorkResult: StateFlow<ScratchWorkCheckResult?> = _scratchWorkResult.asStateFlow()

    private val _scratchWorkPhotoUri = MutableStateFlow<String?>(null)
    val scratchWorkPhotoUri: StateFlow<String?> = _scratchWorkPhotoUri.asStateFlow()

    private val _drillState = MutableStateFlow<DrillFlowState>(DrillFlowState.Idle)
    val drillState: StateFlow<DrillFlowState> = _drillState.asStateFlow()

    private val _userProfile = MutableStateFlow(
        UserProfileState(
            displayName = userDisplayName?.takeIf { it.isNotBlank() } ?: "Cogniva Scholar",
            isSyncing = true
        )
    )
    val userProfile: StateFlow<UserProfileState> = _userProfile.asStateFlow()

    private val _pendingTutorSession = MutableStateFlow<PendingTutorSessionState?>(null)
    val pendingTutorSession: StateFlow<PendingTutorSessionState?> = _pendingTutorSession.asStateFlow()

    private var photoAnalysisJob: Job? = null
    private var sessionLaunchJob: Job? = null
    private var sessionLaunchToken: Long = 0L
    private var returnOverlayOnPracticeCancel: CourseGenerationFlowState? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            if (clearLocalUserCacheOnStart) {
                repository.clearUserScopedLocalCache()
            }
            val localDone = appPreferences?.isOnboardingCompletedLocally(currentUserId) ?: false
            repository.syncRemoteStateOnSignIn(userDisplayName).onSuccess { remote ->
                val resolvedAdmin = remote?.isAdmin ?: false
                if (remote != null) {
                    val shouldShow = OnboardingResolver.shouldShowOnboarding(
                        isNewlyCreated = remote.isNewlyCreated,
                        remoteOnboardingCompleted = remote.onboardingCompleted,
                        localOnboardingCompleted = localDone
                    )
                    if (remote.onboardingCompleted == true && !localDone) {
                        appPreferences?.setOnboardingCompletedLocally(currentUserId, true)
                    }
                    _userProfile.value = _userProfile.value.copy(
                        displayName = remote.displayName.ifBlank { _userProfile.value.displayName },
                        university = remote.university.orEmpty(),
                        faculty = remote.faculty.orEmpty(),
                        isAdmin = resolvedAdmin,
                        isSyncing = false,
                        isProfileLoaded = true,
                        onboardingCompleted = remote.onboardingCompleted,
                        preferredFacultyIds = remote.preferredFacultyIds,
                        preferredStartAction = OnboardingStartAction.fromRaw(remote.preferredStartAction),
                        lastSyncedAt = System.currentTimeMillis(),
                        syncError = null
                    )
                    _showOnboarding.value = shouldShow
                } else {
                    _userProfile.value = _userProfile.value.copy(
                        isAdmin = false,
                        isSyncing = false,
                        isProfileLoaded = true
                    )
                }
                catalogRepository.startObserving(currentUserId, isAdmin = resolvedAdmin)
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "offline"
                _userProfile.value = _userProfile.value.copy(
                    isAdmin = false,
                    isSyncing = false,
                    isProfileLoaded = true,
                    syncError = msg
                )
                catalogRepository.startObserving(currentUserId, isAdmin = false)
                _statusMessage.value = "Cloud profile sync notice: $msg"
            }

            // Hydrate durable learning records (courses, sharded lessons, checkpoints, struggle events, SM-2)
            learningCloudSync?.fetchFullSnapshot(currentUserId)?.onSuccess { snapshot ->
                courseRepository.mergeRemoteCourses(snapshot.courses)
                adaptiveLearningRepo?.mergeRemoteStruggleEvents(snapshot.struggleEvents)
                adaptiveLearningRepo?.mergeRemoteSpacedRepetition(snapshot.spacedRepetitionItems)
                if (snapshot.checkpointStatesBySkill.isNotEmpty() && adaptiveLearningRepo != null) {
                    _checkpointStatesBySkill.value = adaptiveLearningRepo.mergeCheckpointMaps(
                        local = _checkpointStatesBySkill.value,
                        remote = snapshot.checkpointStatesBySkill
                    )
                }
            }
            learningCloudSync?.startRealtimeObservers(
                userId = currentUserId,
                onStruggleEvents = { events ->
                    viewModelScope.launch(Dispatchers.IO) {
                        adaptiveLearningRepo?.mergeRemoteStruggleEvents(events)
                    }
                },
                onSpacedRepetitionItems = { items ->
                    viewModelScope.launch(Dispatchers.IO) {
                        adaptiveLearningRepo?.mergeRemoteSpacedRepetition(items)
                    }
                }
            )
            aiUsageRepo?.startObserving(currentUserId)
        }

        viewModelScope.launch(Dispatchers.IO) {
            courses.collectLatest { list ->
                adaptiveLearningRepo?.syncCoursesToSpacedRepetition(list, currentUserId)
            }
        }
    }

    override fun onCleared() {
        catalogRepository.stopObserving()
        aiEngineConfigRepo?.stopObserving()
        learningCloudSync?.stopRealtimeObservers()
        aiUsageRepo?.stopObserving()
        super.onCleared()
    }

    fun updateAcademicProfile(
        displayName: String,
        university: String,
        faculty: String,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            _userProfile.value = _userProfile.value.copy(isSyncing = true, syncError = null)
            repository.updateUserAcademicProfile(displayName, university, faculty)
                .onSuccess { remote ->
                    _userProfile.value = _userProfile.value.copy(
                        displayName = remote?.displayName ?: displayName.trim(),
                        university = remote?.university ?: university.trim(),
                        faculty = remote?.faculty ?: faculty.trim(),
                        isSyncing = false,
                        lastSyncedAt = System.currentTimeMillis(),
                        syncError = null
                    )
                    _statusMessage.value = "Academic profile saved."
                    onComplete(true)
                }
                .onFailure { err ->
                    val msg = err.localizedMessage ?: "Could not save profile"
                    _userProfile.value = _userProfile.value.copy(isSyncing = false, syncError = msg)
                    _statusMessage.value = msg
                    onComplete(false)
                }
        }
    }

    fun refreshCloudProfile() {
        viewModelScope.launch(Dispatchers.IO) {
            _userProfile.value = _userProfile.value.copy(isSyncing = true, syncError = null)
            repository.syncRemoteStateOnSignIn(_userProfile.value.displayName.ifBlank { userDisplayName })
                .onSuccess { remote ->
                    val resolvedAdmin = remote?.isAdmin ?: false
                    if (remote != null) {
                        _userProfile.value = _userProfile.value.copy(
                            displayName = remote.displayName.ifBlank { _userProfile.value.displayName },
                            university = remote.university.orEmpty(),
                            faculty = remote.faculty.orEmpty(),
                            isAdmin = resolvedAdmin,
                            isSyncing = false,
                            isProfileLoaded = true,
                            onboardingCompleted = remote.onboardingCompleted,
                            preferredFacultyIds = remote.preferredFacultyIds,
                            preferredStartAction = OnboardingStartAction.fromRaw(remote.preferredStartAction),
                            lastSyncedAt = System.currentTimeMillis(),
                            syncError = null
                        )
                    } else {
                        _userProfile.value = _userProfile.value.copy(
                            isAdmin = false,
                            isSyncing = false,
                            isProfileLoaded = true
                        )
                    }
                    catalogRepository.startObserving(currentUserId, isAdmin = resolvedAdmin)
                    _statusMessage.value = "Cloud profile synced."
                }
                .onFailure { err ->
                    val msg = err.localizedMessage ?: "Cloud sync unavailable"
                    _userProfile.value = _userProfile.value.copy(isSyncing = false, syncError = msg)
                    _statusMessage.value = msg
                }
        }
    }

    fun clearTemporaryCache(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            val cacheDir = java.io.File(context.cacheDir, "captured_problems")
            var deletedCount = 0
            if (cacheDir.exists()) {
                cacheDir.listFiles()?.forEach { file ->
                    if (file.delete()) deletedCount++
                }
            }
            _statusMessage.value = if (deletedCount > 0) {
                "Cleared $deletedCount cached image(s)."
            } else {
                "Temporary image cache is already clean."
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

    fun openPhotoEditor(context: Context, uri: Uri) {
        viewModelScope.launch {
            val info = DocumentAttachmentProcessor.inspectAttachment(context, uri).getOrNull()
            val displayName = info?.displayName ?: "Captured Problem"
            _photoCaptureState.value = PhotoCaptureFlowState.EditingPhoto(
                sourceUri = uri,
                displayName = displayName
            )
        }
    }

    fun submitCroppedPhotoForAnalysis(
        context: Context,
        croppedUri: Uri,
        sourceUri: Uri,
        displayName: String
    ) {
        photoAnalysisJob?.cancel()
        _photoCaptureState.value = PhotoCaptureFlowState.Analyzing(
            croppedUri = croppedUri,
            sourceUri = sourceUri,
            displayName = displayName
        )
        photoAnalysisJob = viewModelScope.launch {
            try {
                val inspected = DocumentAttachmentProcessor.inspectAttachment(context, croppedUri)
                    .getOrElse {
                        AttachmentInfo(
                            uriString = croppedUri.toString(),
                            displayName = displayName,
                            mimeType = "image/jpeg",
                            sizeBytes = 0L,
                            isPdf = false,
                            pageCount = 1
                        )
                    }
                val result = repository.analyzeAttachmentForConfirmation(context, inspected)
                val extracted = result.extractedText?.trim().orEmpty()
                if (result.status == VerificationStatus.FAILED || result.status == VerificationStatus.UNAVAILABLE) {
                    if (extracted.isNotBlank()) {
                        _photoCaptureState.value = PhotoCaptureFlowState.ReviewingOcr(
                            croppedUri = croppedUri,
                            sourceUri = sourceUri,
                            displayName = displayName,
                            extractedText = extracted,
                            detectedDiscipline = result.detectedDiscipline ?: Discipline.MATHEMATICS,
                            extractionStatus = result.status,
                            ambiguityNote = result.detectedMissingOrAmbiguous,
                            detectedAttemptText = result.detectedStudentAttempt.orEmpty()
                        )
                    } else {
                        _photoCaptureState.value = PhotoCaptureFlowState.Error(
                            croppedUri = croppedUri,
                            sourceUri = sourceUri,
                            displayName = displayName,
                            message = result.message
                        )
                    }
                } else {
                    _photoCaptureState.value = PhotoCaptureFlowState.ReviewingOcr(
                        croppedUri = croppedUri,
                        sourceUri = sourceUri,
                        displayName = displayName,
                        extractedText = extracted,
                        detectedDiscipline = result.detectedDiscipline ?: Discipline.MATHEMATICS,
                        extractionStatus = result.status,
                        ambiguityNote = result.detectedMissingOrAmbiguous,
                        detectedAttemptText = result.detectedStudentAttempt.orEmpty()
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _photoCaptureState.value = PhotoCaptureFlowState.Error(
                    croppedUri = croppedUri,
                    sourceUri = sourceUri,
                    displayName = displayName,
                    message = e.localizedMessage ?: "Failed to analyze photo."
                )
            }
        }
    }

    fun reopenCropFromReview() {
        when (val current = _photoCaptureState.value) {
            is PhotoCaptureFlowState.ReviewingOcr -> {
                _photoCaptureState.value = PhotoCaptureFlowState.EditingPhoto(
                    sourceUri = current.sourceUri,
                    displayName = current.displayName
                )
            }
            is PhotoCaptureFlowState.Error -> {
                _photoCaptureState.value = PhotoCaptureFlowState.EditingPhoto(
                    sourceUri = current.sourceUri,
                    displayName = current.displayName
                )
            }
            else -> Unit
        }
    }

    fun retryPhotoAnalysis(context: Context) {
        when (val current = _photoCaptureState.value) {
            is PhotoCaptureFlowState.Error -> {
                submitCroppedPhotoForAnalysis(
                    context = context,
                    croppedUri = current.croppedUri,
                    sourceUri = current.sourceUri,
                    displayName = current.displayName
                )
            }
            else -> Unit
        }
    }

    fun switchCaptureToManualReview() {
        val current = _photoCaptureState.value
        val (cropped, source, name) = when (current) {
            is PhotoCaptureFlowState.Error -> Triple(current.croppedUri, current.sourceUri, current.displayName)
            is PhotoCaptureFlowState.Analyzing -> {
                photoAnalysisJob?.cancel()
                Triple(current.croppedUri, current.sourceUri, current.displayName)
            }
            else -> return
        }
        _photoCaptureState.value = PhotoCaptureFlowState.ReviewingOcr(
            croppedUri = cropped,
            sourceUri = source,
            displayName = name,
            extractedText = "",
            detectedDiscipline = Discipline.MATHEMATICS,
            extractionStatus = VerificationStatus.UNAVAILABLE,
            ambiguityNote = "Type or edit the problem statement before confirming."
        )
    }

    fun cancelPhotoCaptureFlow() {
        photoAnalysisJob?.cancel()
        photoAnalysisJob = null
        _photoCaptureState.value = PhotoCaptureFlowState.Idle
    }

    fun confirmAnalyzedProblemAndStart(
        context: Context,
        confirmedText: String,
        discipline: Discipline,
        croppedUri: Uri,
        displayName: String,
        extractionStatus: VerificationStatus,
        university: String?,
        faculty: String?,
        course: String?,
        studentAttemptText: String? = null,
        isCheckMyWork: Boolean = false,
        onCreated: (String) -> Unit
    ) {
        val cleanText = confirmedText.trim()
        if (cleanText.isEmpty()) {
            _statusMessage.value = "Please enter or edit the problem text before confirming."
            return
        }
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                val attachment = DocumentAttachmentProcessor.inspectAttachment(context, croppedUri)
                    .getOrNull()
                    ?: AttachmentInfo(
                        uriString = croppedUri.toString(),
                        displayName = displayName,
                        mimeType = "image/jpeg",
                        sizeBytes = 0L,
                        isPdf = false,
                        pageCount = 1
                    )
                val session = repository.createSessionFromInput(
                    context = context.applicationContext,
                    problemText = cleanText,
                    attachment = attachment,
                    selectedDiscipline = discipline,
                    university = university,
                    faculty = faculty,
                    course = course,
                    preConfirmedAttachmentText = true,
                    preExtractedStatus = extractionStatus,
                    studentAttemptText = studentAttemptText,
                    isCheckMyWork = isCheckMyWork
                )
                _photoCaptureState.value = PhotoCaptureFlowState.Idle
                _activeStepChoices.value = null
                _activeSessionId.value = session.id
                onCreated(session.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusMessage.value = "Could not start tutoring session: ${e.localizedMessage ?: "Unknown error"}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun openSession(sessionId: String) {
        dismissPendingTutorSession(restoreOverlay = false)
        _activeStepChoices.value = null
        _activeSessionId.value = sessionId
    }

    /**
     * Opens a completed historical session in explicit read-only review mode,
     * ensuring no mutations or progress overwrites can occur.
     */
    fun reviewSession(sessionId: String) {
        openSession(sessionId)
    }

    fun isSessionCompleted(sessionId: String): Boolean {
        val current = activeSession.value
        return current != null && current.id == sessionId &&
            current.sessionState == SessionState.SESSION_COMPLETED.name
    }

    /**
     * Exits the currently displayed tutoring session back to the Tutor hub without
     * deleting, resetting, or modifying any persisted session state or history.
     */
    fun closeActiveSession() {
        dismissPendingTutorSession(restoreOverlay = false)
        _activeStepChoices.value = null
        _activeSessionId.value = null
    }

    fun dismissPendingTutorSession(restoreOverlay: Boolean = true): PendingTutorSessionState? {
        val previous = _pendingTutorSession.value
        val savedOverlay = returnOverlayOnPracticeCancel
        sessionLaunchToken += 1L
        sessionLaunchJob?.cancel()
        sessionLaunchJob = null
        _pendingTutorSession.value = null
        returnOverlayOnPracticeCancel = null
        _isProcessing.value = false
        _isGeneratingSimilar.value = false
        if (restoreOverlay && savedOverlay != null) {
            _courseFlowState.value = savedOverlay
        }
        return previous
    }

    private fun resolveLaunchTitle(
        launchLabel: String?,
        fallbackText: String,
        attachmentName: String? = null
    ): String {
        val explicit = launchLabel?.trim()?.takeIf { it.isNotEmpty() }
        if (explicit != null) return explicit
        val firstLine = fallbackText.trim().lineSequence().firstOrNull()?.trim().orEmpty()
        return when {
            firstLine.isNotEmpty() -> firstLine.take(96)
            !attachmentName.isNullOrBlank() -> attachmentName
            else -> "Practice Session"
        }
    }

    fun startNewSession(
        context: Context,
        problemText: String,
        selectedDiscipline: Discipline?,
        university: String?,
        faculty: String?,
        course: String?,
        studentAttemptText: String? = null,
        isCheckMyWork: Boolean = false,
        launchLabel: String? = null,
        launchSubtitle: String? = null,
        returnRoute: String? = null,
        returnToOverlayOnFailure: CourseGenerationFlowState? = null,
        onStarted: (() -> Unit)? = null,
        onCreated: (String) -> Unit
    ) {
        val attachment = _pendingAttachment.value
        if (problemText.isBlank() && attachment == null) {
            _statusMessage.value = "Please enter a problem statement or attach a photo / PDF first."
            return
        }
        if (attachment == null && !isCheckMyWork) {
            val existingInProgress = TutoringFlowSupport.findMatchingInProgressSession(
                sessions = sessions.value,
                problemText = problemText,
                course = course
            )
            if (existingInProgress != null) {
                dismissPendingTutorSession(restoreOverlay = false)
                _activeStepChoices.value = null
                _activeSessionId.value = existingInProgress.id
                _statusMessage.value = "Resumed your in-progress session."
                onStarted?.invoke()
                onCreated(existingInProgress.id)
                return
            }
        }
        sessionLaunchJob?.cancel()
        val token = ++sessionLaunchToken
        returnOverlayOnPracticeCancel = returnToOverlayOnFailure
        val resolvedTitle = resolveLaunchTitle(launchLabel, problemText, attachment?.displayName)
        val resolvedSubtitle = launchSubtitle?.trim()?.takeIf { it.isNotEmpty() }
            ?: course?.trim()?.takeIf { it.isNotEmpty() }
        _pendingTutorSession.value = PendingTutorSessionState(
            title = resolvedTitle,
            subtitle = resolvedSubtitle,
            returnRoute = returnRoute,
            restoresOverlay = returnToOverlayOnFailure != null
        )
        _isProcessing.value = true
        onStarted?.invoke()

        sessionLaunchJob = viewModelScope.launch {
            try {
                val session = repository.createSessionFromInput(
                    context = context.applicationContext,
                    problemText = problemText,
                    attachment = attachment,
                    selectedDiscipline = selectedDiscipline,
                    university = university,
                    faculty = faculty,
                    course = course,
                    studentAttemptText = studentAttemptText,
                    isCheckMyWork = isCheckMyWork
                )
                if (token != sessionLaunchToken) return@launch
                _pendingAttachment.value = null
                _pendingPdfPreview.value = null
                _activeStepChoices.value = null
                returnOverlayOnPracticeCancel = null
                _activeSessionId.value = session.id
                awaitActiveSessionEmission(session.id)
                if (token != sessionLaunchToken) return@launch
                _pendingTutorSession.value = null
                onCreated(session.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (token != sessionLaunchToken) return@launch
                val message = "Could not start session: ${e.localizedMessage ?: "Unknown error"}"
                _pendingTutorSession.value = _pendingTutorSession.value?.copy(errorMessage = message)
                    ?: PendingTutorSessionState(
                        title = resolvedTitle,
                        subtitle = resolvedSubtitle,
                        errorMessage = message,
                        returnRoute = returnRoute,
                        restoresOverlay = returnToOverlayOnFailure != null
                    )
            } finally {
                if (token == sessionLaunchToken) {
                    sessionLaunchJob = null
                    _isProcessing.value = false
                }
            }
        }
    }

    fun launchSimilarProblemFromSession(
        context: Context,
        sessionId: String,
        increaseChallenge: Boolean,
        university: String?,
        faculty: String?,
        launchLabel: String? = null,
        launchSubtitle: String? = null,
        returnRoute: String? = null,
        onStarted: (() -> Unit)? = null,
        onCreated: (String) -> Unit
    ) {
        sessionLaunchJob?.cancel()
        val token = ++sessionLaunchToken
        returnOverlayOnPracticeCancel = null
        val resolvedTitle = launchLabel?.trim()?.takeIf { it.isNotEmpty() }
            ?: if (increaseChallenge) "Challenge Practice Problem" else "Similar Practice Problem"
        val resolvedSubtitle = launchSubtitle?.trim()?.takeIf { it.isNotEmpty() }
        _pendingTutorSession.value = PendingTutorSessionState(
            title = resolvedTitle,
            subtitle = resolvedSubtitle,
            returnRoute = returnRoute,
            restoresOverlay = false
        )
        _isGeneratingSimilar.value = true
        onStarted?.invoke()

        sessionLaunchJob = viewModelScope.launch {
            try {
                val sim = repository.generateSimilarProblemForSession(
                    sessionId = sessionId,
                    increaseChallenge = increaseChallenge
                )
                if (token != sessionLaunchToken) return@launch
                if (!sim.success || sim.problemText.isBlank()) {
                    val message = sim.errorMessage ?: "Could not generate similar practice problem."
                    _pendingTutorSession.value = _pendingTutorSession.value?.copy(errorMessage = message)
                    return@launch
                }
                val session = repository.createSessionFromInput(
                    context = context.applicationContext,
                    problemText = sim.problemText,
                    attachment = null,
                    selectedDiscipline = sim.discipline,
                    university = university,
                    faculty = faculty,
                    course = null
                )
                if (token != sessionLaunchToken) return@launch
                _activeStepChoices.value = null
                _activeSessionId.value = session.id
                awaitActiveSessionEmission(session.id)
                if (token != sessionLaunchToken) return@launch
                _pendingTutorSession.value = null
                if (sim.focusNote.isNotBlank()) {
                    _statusMessage.value = sim.focusNote
                }
                onCreated(session.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (token != sessionLaunchToken) return@launch
                val message = "Could not create similar problem: ${e.localizedMessage ?: "Unknown error"}"
                _pendingTutorSession.value = _pendingTutorSession.value?.copy(errorMessage = message)
            } finally {
                if (token == sessionLaunchToken) {
                    sessionLaunchJob = null
                    _isGeneratingSimilar.value = false
                }
            }
        }
    }

    fun launchSimilarProblemFromConcept(
        context: Context,
        kc: KnowledgeComponentEntity,
        increaseChallenge: Boolean = false,
        university: String?,
        faculty: String?,
        launchLabel: String? = null,
        launchSubtitle: String? = null,
        returnRoute: String? = null,
        onStarted: (() -> Unit)? = null,
        onCreated: (String) -> Unit
    ) {
        sessionLaunchJob?.cancel()
        val token = ++sessionLaunchToken
        returnOverlayOnPracticeCancel = null
        val resolvedTitle = launchLabel?.trim()?.takeIf { it.isNotEmpty() }
            ?: kc.conceptName
        val resolvedSubtitle = launchSubtitle?.trim()?.takeIf { it.isNotEmpty() }
            ?: kc.course?.trim()?.takeIf { it.isNotEmpty() }
            ?: "Transfer Practice"
        _pendingTutorSession.value = PendingTutorSessionState(
            title = resolvedTitle,
            subtitle = resolvedSubtitle,
            returnRoute = returnRoute,
            restoresOverlay = false
        )
        _isGeneratingSimilar.value = true
        onStarted?.invoke()

        sessionLaunchJob = viewModelScope.launch {
            try {
                val sim = repository.generateSimilarProblemForConcept(
                    kc = kc,
                    increaseChallenge = increaseChallenge
                )
                if (token != sessionLaunchToken) return@launch
                if (!sim.success || sim.problemText.isBlank()) {
                    val message = sim.errorMessage ?: "Could not generate transfer practice problem."
                    _pendingTutorSession.value = _pendingTutorSession.value?.copy(errorMessage = message)
                    return@launch
                }
                val session = repository.createSessionFromInput(
                    context = context.applicationContext,
                    problemText = sim.problemText,
                    attachment = null,
                    selectedDiscipline = sim.discipline,
                    university = university,
                    faculty = faculty,
                    course = kc.course
                )
                if (token != sessionLaunchToken) return@launch
                _activeStepChoices.value = null
                _activeSessionId.value = session.id
                awaitActiveSessionEmission(session.id)
                if (token != sessionLaunchToken) return@launch
                _pendingTutorSession.value = null
                if (sim.focusNote.isNotBlank()) {
                    _statusMessage.value = sim.focusNote
                }
                onCreated(session.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (token != sessionLaunchToken) return@launch
                val message = "Could not generate transfer problem: ${e.localizedMessage ?: "Unknown error"}"
                _pendingTutorSession.value = _pendingTutorSession.value?.copy(errorMessage = message)
            } finally {
                if (token == sessionLaunchToken) {
                    sessionLaunchJob = null
                    _isGeneratingSimilar.value = false
                }
            }
        }
    }

    private suspend fun awaitActiveSessionEmission(sessionId: String) {
        withTimeoutOrNull(600L) {
            activeSession.first { it?.id == sessionId }
        }
    }

    fun confirmProblemStatement(sessionId: String, confirmedText: String, discipline: Discipline) {
        if (isSessionCompleted(sessionId)) {
            _statusMessage.value = "Completed session is read-only and preserved in your history."
            return
        }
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
        if (isSessionCompleted(sessionId)) {
            _statusMessage.value = "Completed session is read-only and preserved in your history."
            return
        }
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

    fun retryStudentResponse(sessionId: String, responseText: String) {
        if (isSessionCompleted(sessionId)) {
            _statusMessage.value = "Completed session is read-only and preserved in your history."
            return
        }
        if (responseText.isBlank() || _isProcessing.value) return
        _activeStepChoices.value = null
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                repository.submitStudentResponse(sessionId, responseText, isRetry = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusMessage.value = "Retry failed: ${e.localizedMessage ?: "Unknown error"}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun retrySessionPlan(sessionId: String) {
        if (isSessionCompleted(sessionId)) {
            _statusMessage.value = "Completed session is read-only and preserved in your history."
            return
        }
        if (_isProcessing.value) return
        _activeStepChoices.value = null
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                repository.retrySessionPlan(sessionId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusMessage.value = "Retry planning failed: ${e.localizedMessage ?: "Unknown error"}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun toggleOrLoadStepChoices(sessionId: String) {
        if (isSessionCompleted(sessionId)) return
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
        if (isSessionCompleted(sessionId)) {
            _statusMessage.value = "Completed session is read-only and preserved in your history."
            return
        }
        if (choiceLabel.isBlank()) return
        _activeStepChoices.value = null
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                repository.submitStudentResponse(
                    sessionId = sessionId,
                    responseText = choiceLabel,
                    fromChoiceSelection = true
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusMessage.value = "Evaluation failed: ${e.localizedMessage ?: "Unknown error"}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun revealCurrentStep(sessionId: String) {
        if (isSessionCompleted(sessionId)) return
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

    fun setTutoringMode(sessionId: String, mode: TutoringMode) {
        if (isSessionCompleted(sessionId)) return
        _activeStepChoices.value = null
        viewModelScope.launch {
            try {
                repository.setTutoringMode(sessionId, mode)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusMessage.value = "Could not switch tutoring mode: ${e.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    fun revealNextWorkedStep(sessionId: String) {
        if (isSessionCompleted(sessionId)) return
        _activeStepChoices.value = null
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                repository.revealNextWorkedStep(sessionId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusMessage.value = "Could not show next worked step: ${e.localizedMessage ?: "Unknown error"}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun requestWhyClarification(sessionId: String, customQuestion: String) {
        if (isSessionCompleted(sessionId)) return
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

    suspend fun clarifyStepReadOnly(
        sessionId: String,
        stepIndex: Int,
        question: String
    ): com.example.domain.ai.ClarificationResponse =
        repository.clarifyStepReadOnly(sessionId, stepIndex, question)

    suspend fun disputeStep(
        sessionId: String,
        stepIndex: Int,
        concern: String
    ): com.example.domain.ai.StepDisputeResult {
        if (isSessionCompleted(sessionId)) {
            return com.example.domain.ai.StepDisputeResult(
                errorFound = false,
                verdictTitle = "Read-Only Review Mode",
                explanationText = "Completed sessions cannot be modified.",
                verificationStatus = com.example.domain.model.VerificationStatus.UNAVAILABLE,
                errorMessage = "Read-only session."
            )
        }
        return repository.disputeStep(sessionId, stepIndex, concern)
    }

    suspend fun regenerateStep(
        sessionId: String,
        stepIndex: Int
    ): com.example.domain.ai.RegeneratedStepResult {
        if (isSessionCompleted(sessionId)) {
            return com.example.domain.ai.RegeneratedStepResult(
                success = false,
                verificationStatus = com.example.domain.model.VerificationStatus.UNAVAILABLE,
                errorMessage = "Completed sessions are read-only."
            )
        }
        return repository.regenerateStep(sessionId, stepIndex)
    }

    fun requestNextHint(sessionId: String) {
        if (isSessionCompleted(sessionId)) return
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
            _statusMessage.value = "Saved '$conceptName' to your Knowledge Base."
        }
    }

    fun extractKnowledgeFromNotes(
        context: Context,
        noteText: String,
        imageUriString: String?,
        discipline: Discipline?,
        university: String?,
        faculty: String?,
        course: String,
        sourceReference: String,
        onComplete: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            _isExtractingKnowledge.value = true
            try {
                val result = repository.extractAndSaveKnowledgeFromNotes(
                    context = context.applicationContext,
                    noteText = noteText,
                    imageUriString = imageUriString,
                    selectedDiscipline = discipline,
                    university = university,
                    faculty = faculty,
                    course = course,
                    sourceReference = sourceReference
                )
                result.onSuccess { saved ->
                    _statusMessage.value = "Extracted '${saved.conceptName}' to Knowledge Base."
                    onComplete(true)
                }.onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Could not extract concept."
                    onComplete(false)
                }
            } finally {
                _isExtractingKnowledge.value = false
            }
        }
    }

    fun deleteKnowledgeComponent(id: String) {
        viewModelScope.launch {
            repository.deleteKnowledgeComponent(id)
            _statusMessage.value = "Removed concept from Knowledge Base."
        }
    }

    fun startDrill(
        drillType: DrillType,
        targetMisconception: String? = null,
        knowledgeComponentId: String? = null,
        discipline: Discipline? = null
    ) {
        viewModelScope.launch {
            val title = if (!targetMisconception.isNullOrBlank()) {
                "Targeting: $targetMisconception"
            } else {
                drillType.label
            }
            _drillState.value = DrillFlowState.Loading(title, drillType)
            val question = repository.generateDrill(
                drillType = drillType,
                targetMisconception = targetMisconception,
                knowledgeComponentId = knowledgeComponentId,
                discipline = discipline
            )
            _drillState.value = DrillFlowState.Active(question = question)
        }
    }

    fun selectDrillOption(optionId: String) {
        val curr = _drillState.value as? DrillFlowState.Active ?: return
        if (curr.isEvaluating) return
        _drillState.value = curr.copy(selectedOptionId = optionId)
    }

    fun updateDrillExplanation(text: String) {
        val curr = _drillState.value as? DrillFlowState.Active ?: return
        if (curr.isEvaluating) return
        _drillState.value = curr.copy(studentExplanation = text)
    }

    fun submitDrillAnswer() {
        val curr = _drillState.value as? DrillFlowState.Active ?: return
        if (curr.isEvaluating || (curr.selectedOptionId == null && curr.studentExplanation.isBlank())) return
        viewModelScope.launch {
            _drillState.value = curr.copy(isEvaluating = true)
            val result = repository.evaluateDrill(
                drill = curr.question,
                studentResponse = curr.studentExplanation,
                selectedOptionId = curr.selectedOptionId
            )
            if (curr.question.success) {
                repository.recordDrillAttempt(
                    drill = curr.question,
                    studentResponse = curr.studentExplanation,
                    selectedOptionId = curr.selectedOptionId,
                    evaluation = result
                )
            }
            _drillState.value = curr.copy(
                isEvaluating = false,
                evaluationResult = result,
                drillsCompletedCount = curr.drillsCompletedCount + 1
            )
        }
    }

    fun nextDrillQuestion() {
        val curr = _drillState.value as? DrillFlowState.Active ?: return
        val count = curr.drillsCompletedCount
        viewModelScope.launch {
            val title = curr.question.drillType.label
            _drillState.value = DrillFlowState.Loading(title, curr.question.drillType)
            val question = repository.generateDrill(
                drillType = curr.question.drillType,
                targetMisconception = null,
                knowledgeComponentId = curr.question.knowledgeComponentId,
                discipline = curr.question.discipline
            )
            _drillState.value = DrillFlowState.Active(
                question = question,
                drillsCompletedCount = count
            )
        }
    }

    fun dismissDrill() {
        _drillState.value = DrillFlowState.Idle
    }

    private fun currentLoggedMisconceptions(): List<String> =
        learningAttempts.value
            .filter { !it.isCorrect && !it.misconceptionTag.isNullOrBlank() }
            .mapNotNull { it.misconceptionTag?.trim() }
            .distinct()

    fun openLessonPracticeQuiz(
        course: com.example.domain.ai.CognivaCourse,
        unitIndex: Int,
        skillIndex: Int
    ) {
        val unit = course.units.getOrNull(unitIndex) ?: return
        val skill = unit.skills.getOrNull(skillIndex) ?: return
        practiceQuizController.openLessonQuiz(
            course = course,
            unit = unit,
            skill = skill,
            knowledgeComponents = knowledgeComponents.value,
            conceptMastery = conceptMastery.value,
            loggedMistakes = currentLoggedMisconceptions()
        )
    }

    fun openUnitPracticeQuiz(
        course: com.example.domain.ai.CognivaCourse,
        unitIndex: Int
    ) {
        val unit = course.units.getOrNull(unitIndex) ?: return
        practiceQuizController.openUnitQuiz(
            course = course,
            unit = unit,
            knowledgeComponents = knowledgeComponents.value,
            conceptMastery = conceptMastery.value,
            loggedMistakes = currentLoggedMisconceptions()
        )
    }

    fun openMasteryPracticeQuiz() {
        practiceQuizController.openMasteryFocusQuiz(
            conceptMastery = conceptMastery.value,
            knowledgeComponents = knowledgeComponents.value,
            loggedMistakes = currentLoggedMisconceptions()
        )
    }

    fun openTimedExamPracticeQuiz() {
        practiceQuizController.openMasteryFocusQuiz(
            conceptMastery = conceptMastery.value,
            knowledgeComponents = knowledgeComponents.value,
            loggedMistakes = currentLoggedMisconceptions(),
            initialMode = com.example.domain.model.QuizMode.EXAM
        )
    }

    fun openOnboardingCustomizer() {
        _isCustomizingInterests.value = true
        _showOnboarding.value = true
    }

    fun skipOnboarding(onDone: () -> Unit = {}) {
        val wasCustomizing = _isCustomizingInterests.value
        _showOnboarding.value = false
        _isCustomizingInterests.value = false
        if (!wasCustomizing) {
            viewModelScope.launch(Dispatchers.IO) {
                appPreferences?.setOnboardingCompletedLocally(currentUserId, true)
                repository.saveOnboardingPreferences(
                    displayName = _userProfile.value.displayName.ifBlank { userDisplayName.orEmpty() },
                    preferredFacultyIds = _userProfile.value.preferredFacultyIds,
                    preferredStartAction = OnboardingStartAction.SOLVE_PROBLEM.name
                )
            }
            _userProfile.value = _userProfile.value.copy(onboardingCompleted = true)
            onDone()
        }
    }

    fun completeOnboarding(
        selectedFacultyIds: List<String>,
        startAction: OnboardingStartAction,
        onRouted: (OnboardingStartAction, List<String>, Boolean) -> Unit
    ) {
        val wasCustomizing = _isCustomizingInterests.value
        val cleanIds = selectedFacultyIds.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(20)
        viewModelScope.launch {
            _isSavingOnboarding.value = true
            appPreferences?.setOnboardingCompletedLocally(currentUserId, true)
            val result = repository.saveOnboardingPreferences(
                displayName = _userProfile.value.displayName.ifBlank { userDisplayName.orEmpty() },
                preferredFacultyIds = cleanIds,
                preferredStartAction = startAction.name
            )
            result.onSuccess {
                _userProfile.value = _userProfile.value.copy(
                    onboardingCompleted = true,
                    preferredFacultyIds = cleanIds,
                    preferredStartAction = startAction,
                    lastSyncedAt = System.currentTimeMillis(),
                    syncError = null
                )
            }.onFailure { err ->
                _userProfile.value = _userProfile.value.copy(
                    onboardingCompleted = true,
                    preferredFacultyIds = cleanIds,
                    preferredStartAction = startAction
                )
                _statusMessage.value = "Saved on this device; cloud sync will retry later (${err.localizedMessage ?: "offline"})."
            }
            _isSavingOnboarding.value = false
            _showOnboarding.value = false
            _isCustomizingInterests.value = false
            onRouted(startAction, cleanIds, wasCustomizing)
        }
    }

    fun openCourseDirectory(initialFacultyId: String? = null) {
        _directoryInitialFacultyId.value = initialFacultyId
        _courseFlowState.value = CourseGenerationFlowState.DirectoryBrowser
    }

    fun openAdminStudio() {
        if (!_userProfile.value.isAdmin) {
            _statusMessage.value = "Admin Studio requires server-verified administrator access."
            return
        }
        _courseFlowState.value = CourseGenerationFlowState.AdminStudio
    }

    suspend fun loadPublishedVersionPreview(courseId: String, versionId: String): Result<CurriculumVersion> =
        catalogRepository.loadCurriculumVersion(courseId, versionId)

    fun enrollInCatalogCourse(course: CatalogCourse, onResult: (Result<CognivaCourse>) -> Unit) {
        viewModelScope.launch {
            _isEnrollingInCourse.value = true
            val res = catalogRepository.enrollInCourse(currentUserId, course, courseRepository)
            _isEnrollingInCourse.value = false
            res.onSuccess { enrolled ->
                viewModelScope.launch(Dispatchers.IO) {
                    learningCloudSync?.upsertCourseMetadata(enrolled)
                }
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Enrollment failed."
            }
            onResult(res)
        }
    }

    fun updateEnrolledCourse(
        enrolledCourse: CognivaCourse,
        catalogCourse: CatalogCourse,
        onResult: (Result<CognivaCourse>) -> Unit
    ) {
        viewModelScope.launch {
            _isEnrollingInCourse.value = true
            val res = catalogRepository.updateEnrolledCourseToLatestVersion(
                userId = currentUserId,
                enrolledCourse = enrolledCourse,
                catalogCourse = catalogCourse,
                courseRepository = courseRepository
            )
            _isEnrollingInCourse.value = false
            res.onSuccess { updated ->
                viewModelScope.launch(Dispatchers.IO) {
                    learningCloudSync?.upsertCourseMetadata(updated)
                }
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Could not update course curriculum."
            }
            onResult(res)
        }
    }

    private fun requireAdminResult(): Result<Unit> =
        if (_userProfile.value.isAdmin) {
            Result.success(Unit)
        } else {
            Result.failure(SecurityException("Administrator custom claim required."))
        }

    suspend fun adminSaveFaculty(faculty: CatalogFaculty, isNew: Boolean): Result<Unit> {
        requireAdminResult().getOrElse { return Result.failure(it) }
        return catalogRepository.saveFaculty(faculty, isNew)
    }

    suspend fun adminArchiveFaculty(facultyId: String, archived: Boolean): Result<Unit> {
        requireAdminResult().getOrElse { return Result.failure(it) }
        return catalogRepository.archiveFaculty(facultyId, archived)
    }

    suspend fun adminSaveDepartment(department: CatalogDepartment, isNew: Boolean): Result<Unit> {
        requireAdminResult().getOrElse { return Result.failure(it) }
        return catalogRepository.saveDepartment(department, isNew)
    }

    suspend fun adminArchiveDepartment(departmentId: String, archived: Boolean): Result<Unit> {
        requireAdminResult().getOrElse { return Result.failure(it) }
        return catalogRepository.archiveDepartment(departmentId, archived)
    }

    suspend fun adminSaveCourse(course: CatalogCourse, isNew: Boolean): Result<Unit> {
        requireAdminResult().getOrElse { return Result.failure(it) }
        return catalogRepository.saveCourse(course, isNew)
    }

    suspend fun adminArchiveCourse(courseId: String, archived: Boolean): Result<Unit> {
        requireAdminResult().getOrElse { return Result.failure(it) }
        return catalogRepository.archiveCourse(courseId, archived)
    }

    suspend fun adminSetCoursePublished(course: CatalogCourse, publish: Boolean): Result<Unit> {
        requireAdminResult().getOrElse { return Result.failure(it) }
        return catalogRepository.setCoursePublished(course, publish)
    }

    suspend fun adminLoadCurriculumVersions(courseId: String): Result<List<CurriculumVersion>> {
        requireAdminResult().getOrElse { return Result.failure(it) }
        return catalogRepository.loadCurriculumVersions(courseId, includeDrafts = true)
    }

    private var lastChosenCourseDepth: CurriculumDepth = CurriculumDepth.BALANCED
    private var lastChosenUnitScope: CourseUnitScope = CourseUnitScope.AUTO

    suspend fun adminGenerateDraftCurriculum(
        course: CatalogCourse,
        depth: CurriculumDepth,
        unitScope: CourseUnitScope,
        existingOutlineContext: String? = null
    ): CourseOutlinePlan {
        val facultyName = catalogFaculties.value.firstOrNull { it.id == course.facultyId }?.name.orEmpty()
        val prompt = buildString {
            append("Course: ${course.title}")
            if (!course.courseCode.isNullOrBlank()) append(" (${course.courseCode})")
            append("\nLevel: ${course.academicLevel}")
            if (facultyName.isNotBlank()) append("\nCategory: $facultyName")
            if (course.description.isNotBlank()) append("\nDescription: ${course.description}")
            if (course.prerequisites.isNotEmpty()) append("\nPrerequisites: ${course.prerequisites.joinToString(", ")}")
            if (course.learningObjectives.isNotEmpty()) append("\nObjectives:\n- ${course.learningObjectives.joinToString("\n- ")}")
            if (course.coreTopics.isNotEmpty()) append("\nCore Topics: ${course.coreTopics.joinToString(", ")}")
        }
        val preserveExisting = !existingOutlineContext.isNullOrBlank() &&
            (course.coreTopics.isNotEmpty() || unitScope == CourseUnitScope.AUTO)
        val refinementNote = if (!existingOutlineContext.isNullOrBlank()) {
            if (preserveExisting) {
                "Adjust subtopic detail per unit to ${depth.label} depth (${depth.shortHint}). Use numbered syllabus subtopic titles (e.g. 1.1 Definition of force and applied mechanics) — never bare verbs like 'Define'. Keep ALL existing modules and order intact — do not drop or merge topics."
            } else {
                "Regenerate draft curriculum at ${depth.label} depth (${depth.shortHint}) and ${unitScope.label} unit scope (${unitScope.shortHint}) with concrete numbered syllabus subtopic titles."
            }
        } else null
        return repository.aiGateway.generateCourseCurriculum(
            context = null,
            sourceText = prompt,
            attachmentInfo = null,
            depth = depth,
            unitScope = unitScope,
            refinementInstructions = refinementNote,
            selectedDiscipline = CatalogSearchEngine.mapFacultyToDiscipline(course.facultyId, facultyName),
            currentOutlineContext = if (preserveExisting) existingOutlineContext else null
        )
    }

    suspend fun adminSaveDraftCurriculum(
        courseId: String,
        versionId: String?,
        versionNumber: Int,
        modules: List<CourseCurriculumUnit>,
        generatedBy: String
    ): Result<CurriculumVersion> {
        requireAdminResult().getOrElse { return Result.failure(it) }
        return catalogRepository.saveDraftCurriculumVersion(courseId, versionId, versionNumber, modules, generatedBy)
    }

    suspend fun adminPublishCurriculum(
        courseId: String,
        existingDraftVersionId: String?,
        versionNumber: Int,
        modules: List<CourseCurriculumUnit>,
        generatedBy: String
    ): Result<CurriculumVersion> {
        requireAdminResult().getOrElse { return Result.failure(it) }
        return catalogRepository.publishCurriculumVersion(courseId, existingDraftVersionId, versionNumber, modules, generatedBy)
    }

    suspend fun adminRefreshCourseAnalytics(courseId: String): Result<CourseAnalyticsOverview?> {
        requireAdminResult().getOrElse { return Result.failure(it) }
        return catalogRepository.refreshCourseAnalytics(courseId)
    }

    fun scanProviderModels(provider: AiProviderType) {
        if (!_userProfile.value.isAdmin) return
        viewModelScope.launch {
            val existing = _providerScanStates.value[provider] ?: ProviderScanState()
            _providerScanStates.value = _providerScanStates.value + (
                provider to existing.copy(isScanning = true, errorMessage = null)
                )
            AiProviderModelScanner.scanModels(provider)
                .onSuccess { scanResult ->
                    _providerScanStates.value = _providerScanStates.value + (
                        provider to ProviderScanState(
                            isScanning = false,
                            models = scanResult.models,
                            lastScannedAtMillis = System.currentTimeMillis(),
                            errorMessage = null,
                            capabilityNote = scanResult.capabilityNote
                        )
                        )
                }
                .onFailure { err ->
                    _providerScanStates.value = _providerScanStates.value + (
                        provider to existing.copy(
                            isScanning = false,
                            errorMessage = err.localizedMessage ?: "Failed to scan ${provider.displayName} models."
                        )
                        )
                }
        }
    }

    fun testModelConnection(provider: AiProviderType, modelId: String) {
        if (!_userProfile.value.isAdmin) return
        viewModelScope.launch {
            val result = AiProviderModelScanner.testModelConnection(provider, modelId)
            _connectionTestStates.value = _connectionTestStates.value + (provider to result)
        }
    }

    fun saveAiEngineConfig(
        newConfig: AiEngineConfig,
        onComplete: ((Boolean, String?) -> Unit)? = null
    ) {
        if (!_userProfile.value.isAdmin) {
            val msg = "Administrator custom claim required."
            _aiEngineSaveStatus.value = msg
            _aiEngineSaveIsError.value = true
            onComplete?.invoke(false, msg)
            return
        }
        val repo = aiEngineConfigRepo ?: run {
            val msg = "AI configuration repository is unavailable."
            _aiEngineSaveStatus.value = msg
            _aiEngineSaveIsError.value = true
            onComplete?.invoke(false, msg)
            return
        }
        viewModelScope.launch {
            _isSavingAiEngineConfig.value = true
            _aiEngineSaveStatus.value = null
            _aiEngineSaveIsError.value = false
            repo.saveConfig(newConfig)
                .onSuccess {
                    val activeSel = newConfig.activeSelection()
                    val msg = "Saved AI configuration to database. Active: ${newConfig.activeProvider.displayName} (${activeSel.primaryModel})."
                    _aiEngineSaveStatus.value = msg
                    _aiEngineSaveIsError.value = false
                    onComplete?.invoke(true, msg)
                }
                .onFailure { err ->
                    val msg = err.localizedMessage ?: "Failed to update AI engine configuration."
                    _aiEngineSaveStatus.value = msg
                    _aiEngineSaveIsError.value = true
                    onComplete?.invoke(false, msg)
                }
            _isSavingAiEngineConfig.value = false
        }
    }

    fun clearAiEngineSaveStatus() {
        _aiEngineSaveStatus.value = null
        _aiEngineSaveIsError.value = false
    }

    fun openCreateCourse(prefillInput: String = "", attachment: AttachmentInfo? = null) {
        _courseFlowState.value = CourseGenerationFlowState.PromptInput(
            initialInput = prefillInput,
            attachment = attachment ?: _pendingAttachment.value,
            depth = lastChosenCourseDepth,
            unitScope = lastChosenUnitScope
        )
    }

    fun closeCourseFlow() {
        lessonLoadJob?.cancel()
        flashcardLoadJob?.cancel()
        _courseFlowState.value = CourseGenerationFlowState.Idle
    }

    fun submitCoursePrompt(
        context: Context,
        promptText: String,
        attachment: AttachmentInfo? = null,
        depth: CurriculumDepth = lastChosenCourseDepth,
        unitScope: CourseUnitScope = lastChosenUnitScope
    ) {
        lastChosenCourseDepth = depth
        lastChosenUnitScope = unitScope
        val trimmed = promptText.trim()
        val effectiveAttachment = attachment ?: (_courseFlowState.value as? CourseGenerationFlowState.PromptInput)?.attachment
        if (trimmed.isEmpty() && effectiveAttachment == null) {
            _courseFlowState.value = CourseGenerationFlowState.PromptInput(
                initialInput = promptText,
                attachment = effectiveAttachment,
                depth = depth,
                unitScope = unitScope,
                errorMessage = "Please enter a course topic, paste a syllabus, or attach course material."
            )
            return
        }

        _courseFlowState.value = CourseGenerationFlowState.Generating(
            promptSnippet = if (trimmed.isNotEmpty()) trimmed.take(80) else (effectiveAttachment?.displayName ?: "Course Material"),
            depth = depth,
            unitScope = unitScope,
            hasAttachment = effectiveAttachment != null,
            isRefining = false
        )

        viewModelScope.launch {
            val plan = repository.aiGateway.generateCourseCurriculum(
                context = context,
                sourceText = trimmed,
                attachmentInfo = effectiveAttachment,
                depth = depth,
                unitScope = unitScope,
                refinementInstructions = null,
                selectedDiscipline = null
            )
            if (plan.aiStatus == VerificationStatus.VERIFIED && plan.units.isNotEmpty()) {
                _courseFlowState.value = CourseGenerationFlowState.ReviewOutline(
                    plan = plan,
                    originalPrompt = trimmed,
                    attachment = effectiveAttachment,
                    currentDepth = depth,
                    currentUnitScope = unitScope
                )
            } else {
                _courseFlowState.value = CourseGenerationFlowState.PromptInput(
                    initialInput = trimmed,
                    attachment = effectiveAttachment,
                    depth = depth,
                    unitScope = unitScope,
                    errorMessage = plan.errorMessage ?: "Failed to generate course outline. Please check your connection and try again."
                )
            }
        }
    }

    fun changeCourseSize(
        context: Context,
        newDepth: CurriculumDepth,
        newUnitScope: CourseUnitScope
    ) {
        val current = _courseFlowState.value as? CourseGenerationFlowState.ReviewOutline ?: return
        val depthChanged = current.currentDepth != newDepth
        val scopeChanged = current.currentUnitScope != newUnitScope &&
            current.plan.coverageMode == CurriculumCoverageMode.AUTO_SCOPED
        if ((!depthChanged && !scopeChanged) || current.isRefiningInProgress) return

        val previousDepth = current.currentDepth
        val previousScope = current.currentUnitScope
        val preserveExistingUnits = current.plan.coverageMode == CurriculumCoverageMode.PRESERVED_OUTLINE || !scopeChanged
        val outlineSummary = if (preserveExistingUnits) buildOutlineContextSummary(current.plan) else null
        val adjustmentNote = if (preserveExistingUnits) {
            "Adjust skill detail per unit to ${newDepth.label} depth (${newDepth.shortHint}). Keep ALL existing units and their order intact — do not drop or merge any topics."
        } else {
            "Re-scope the syllabus to ${newUnitScope.label} (${newUnitScope.shortHint}) at ${newDepth.label} depth (${newDepth.shortHint})."
        }

        lastChosenCourseDepth = newDepth
        lastChosenUnitScope = newUnitScope
        _courseFlowState.value = current.copy(
            isRefiningInProgress = true,
            errorMessage = null
        )

        viewModelScope.launch {
            val plan = repository.aiGateway.generateCourseCurriculum(
                context = context,
                sourceText = current.originalPrompt,
                attachmentInfo = current.attachment,
                depth = newDepth,
                unitScope = newUnitScope,
                refinementInstructions = adjustmentNote,
                selectedDiscipline = current.plan.detectedDiscipline,
                currentOutlineContext = outlineSummary
            )
            val latest = _courseFlowState.value as? CourseGenerationFlowState.ReviewOutline ?: return@launch
            if (plan.aiStatus == VerificationStatus.VERIFIED && plan.units.isNotEmpty()) {
                _courseFlowState.value = latest.copy(
                    plan = plan,
                    currentDepth = newDepth,
                    currentUnitScope = newUnitScope,
                    isRefiningInProgress = false,
                    errorMessage = null
                )
            } else {
                _courseFlowState.value = latest.copy(
                    currentDepth = previousDepth,
                    currentUnitScope = previousScope,
                    isRefiningInProgress = false,
                    errorMessage = plan.errorMessage ?: "Could not adjust course size."
                )
            }
        }
    }

    fun changeCourseDepth(context: Context, newDepth: CurriculumDepth) {
        val current = _courseFlowState.value as? CourseGenerationFlowState.ReviewOutline ?: return
        changeCourseSize(context, newDepth, current.currentUnitScope)
    }

    fun toggleCurriculumSkill(unitIndex: Int, skillIndex: Int) {
        val current = _courseFlowState.value as? CourseGenerationFlowState.ReviewOutline ?: return
        val currentPlan = current.plan
        val updatedUnits = currentPlan.units.mapIndexed { uIdx, unit ->
            if (uIdx == unitIndex) {
                val updatedSkills = unit.skills.mapIndexed { sIdx, skill ->
                    if (sIdx == skillIndex) {
                        skill.copy(isSelected = !skill.isSelected)
                    } else skill
                }
                unit.copy(skills = updatedSkills)
            } else unit
        }
        _courseFlowState.value = current.copy(plan = currentPlan.copy(units = updatedUnits))
    }

    fun toggleCurriculumUnit(unitIndex: Int) {
        val current = _courseFlowState.value as? CourseGenerationFlowState.ReviewOutline ?: return
        val currentPlan = current.plan
        val targetUnit = currentPlan.units.getOrNull(unitIndex) ?: return
        val shouldSelectAll = targetUnit.skills.any { !it.isSelected }
        val updatedUnits = currentPlan.units.mapIndexed { uIdx, unit ->
            if (uIdx == unitIndex) {
                unit.copy(skills = unit.skills.map { it.copy(isSelected = shouldSelectAll) })
            } else unit
        }
        _courseFlowState.value = current.copy(plan = currentPlan.copy(units = updatedUnits))
    }

    fun renameCurriculumUnit(unitIndex: Int, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return
        val current = _courseFlowState.value as? CourseGenerationFlowState.ReviewOutline ?: return
        val currentPlan = current.plan
        val updatedUnits = currentPlan.units.mapIndexed { uIdx, unit ->
            if (uIdx == unitIndex) unit.copy(title = trimmed) else unit
        }
        _courseFlowState.value = current.copy(plan = currentPlan.copy(units = updatedUnits))
    }

    fun renameCourseTitle(newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return
        val current = _courseFlowState.value as? CourseGenerationFlowState.ReviewOutline ?: return
        _courseFlowState.value = current.copy(plan = current.plan.copy(courseTitle = trimmed))
    }

    fun moveCurriculumUnit(unitIndex: Int, direction: Int) {
        val current = _courseFlowState.value as? CourseGenerationFlowState.ReviewOutline ?: return
        val units = current.plan.units.toMutableList()
        val targetIndex = unitIndex + direction
        if (unitIndex !in units.indices || targetIndex !in units.indices) return
        val moved = units.removeAt(unitIndex)
        units.add(targetIndex, moved)
        val renumbered = units.mapIndexed { index, unit -> unit.copy(unitNumber = index + 1) }
        _courseFlowState.value = current.copy(plan = current.plan.copy(units = renumbered))
    }

    private fun buildOutlineContextSummary(plan: CourseOutlinePlan): String = buildString {
        append("Course Title: ${plan.courseTitle}\n")
        plan.units.forEachIndexed { idx, unit ->
            append("${idx + 1}. ${unit.title} [${unit.skills.size} skills]\n")
        }
    }

    fun refineCourseOutline(context: Context, refinementInstruction: String) {
        val current = _courseFlowState.value as? CourseGenerationFlowState.ReviewOutline ?: return
        val trimmed = refinementInstruction.trim()
        if (trimmed.isEmpty() || current.isRefiningInProgress) return

        val outlineSummary = buildOutlineContextSummary(current.plan)
        _courseFlowState.value = current.copy(
            isRefiningInProgress = true,
            errorMessage = null
        )

        viewModelScope.launch {
            val plan = repository.aiGateway.generateCourseCurriculum(
                context = context,
                sourceText = current.originalPrompt,
                attachmentInfo = current.attachment,
                depth = current.currentDepth,
                unitScope = current.currentUnitScope,
                refinementInstructions = trimmed,
                selectedDiscipline = current.plan.detectedDiscipline,
                currentOutlineContext = outlineSummary
            )
            val latest = _courseFlowState.value as? CourseGenerationFlowState.ReviewOutline ?: return@launch
            if (plan.aiStatus == VerificationStatus.VERIFIED && plan.units.isNotEmpty()) {
                _courseFlowState.value = latest.copy(
                    plan = plan,
                    refinementText = "",
                    isRefiningInProgress = false,
                    errorMessage = null
                )
            } else {
                _courseFlowState.value = latest.copy(
                    isRefiningInProgress = false,
                    errorMessage = plan.errorMessage ?: "Could not refine course outline."
                )
            }
        }
    }

    fun finalizeAndSaveCourse() {
        val current = _courseFlowState.value as? CourseGenerationFlowState.ReviewOutline ?: return
        val plan = current.plan
        val activeUnits = plan.units
            .mapNotNull { unit ->
                val selectedSkills = unit.skills.filter { it.isSelected }
                if (selectedSkills.isEmpty()) null else unit.copy(skills = selectedSkills)
            }
            .mapIndexed { index, unit -> unit.copy(unitNumber = index + 1) }

        if (activeUnits.isEmpty()) {
            _courseFlowState.value = current.copy(errorMessage = "Select at least one skill before creating this course.")
            return
        }

        val totalActiveSkills = activeUnits.sumOf { it.skills.size }

        _courseFlowState.value = CourseGenerationFlowState.FiringUpCourse(
            courseTitle = plan.courseTitle,
            totalSkills = totalActiveSkills
        )

        viewModelScope.launch {
            val course = CognivaCourse(
                id = "crs_${java.util.UUID.randomUUID().toString().take(10)}",
                courseTitle = plan.courseTitle,
                discipline = plan.detectedDiscipline,
                sourceText = current.originalPrompt,
                units = activeUnits
            )
            val savedCourse = repository.createCourseAndPopulateKnowledgeComponents(course)
            _courseFlowState.value = CourseGenerationFlowState.CourseDetail(savedCourse)
        }
    }

    private var lessonLoadJob: kotlinx.coroutines.Job? = null
    private var lessonChatJob: kotlinx.coroutines.Job? = null
    private var exampleGenJob: kotlinx.coroutines.Job? = null

    private val _lessonChatMessagesBySkill = MutableStateFlow<Map<String, List<LessonChatMessage>>>(emptyMap())
    val lessonChatMessagesBySkill: StateFlow<Map<String, List<LessonChatMessage>>> = _lessonChatMessagesBySkill.asStateFlow()

    private val _isLessonChatStreaming = MutableStateFlow(false)
    val isLessonChatStreaming: StateFlow<Boolean> = _isLessonChatStreaming.asStateFlow()

    private val _lessonChatError = MutableStateFlow<String?>(null)
    val lessonChatError: StateFlow<String?> = _lessonChatError.asStateFlow()

    private val _checkpointStatesBySkill =
        MutableStateFlow<Map<String, Map<String, LessonCheckpointAttemptState>>>(emptyMap())
    val checkpointStatesBySkill: StateFlow<Map<String, Map<String, LessonCheckpointAttemptState>>> =
        _checkpointStatesBySkill.asStateFlow()

    private val _activeExampleIntentBySkill =
        MutableStateFlow<Map<String, ExampleGenerationIntent?>>(emptyMap())
    val activeExampleIntentBySkill: StateFlow<Map<String, ExampleGenerationIntent?>> =
        _activeExampleIntentBySkill.asStateFlow()

    private val _exampleErrorBySkill = MutableStateFlow<Map<String, String?>>(emptyMap())
    val exampleErrorBySkill: StateFlow<Map<String, String?>> = _exampleErrorBySkill.asStateFlow()

    private val _lessonMisconceptionsBySkill = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val lessonMisconceptionsBySkill: StateFlow<Map<String, List<String>>> = _lessonMisconceptionsBySkill.asStateFlow()

    fun openCourseDetail(course: CognivaCourse) {
        lessonLoadJob?.cancel()
        stopLessonChatStreaming()
        _courseFlowState.value = CourseGenerationFlowState.CourseDetail(course)
    }

    fun openContinueLearningLesson(course: CognivaCourse) {
        for (uIdx in course.units.indices) {
            val skills = course.units[uIdx].skills
            val targetIdx = skills.indexOfFirst { it.id !in course.masteredSkillIds }
            if (targetIdx >= 0) {
                openCourseSkillLesson(course, uIdx, targetIdx)
                return
            }
        }
        if (course.units.isNotEmpty() && course.units[0].skills.isNotEmpty()) {
            openCourseSkillLesson(course, 0, 0)
        }
    }

    fun openCourseSkillLesson(
        course: CognivaCourse,
        unitIndex: Int,
        skillIndex: Int,
        forceRegenerate: Boolean = false
    ) {
        val unit = course.units.getOrNull(unitIndex) ?: return
        val skill = unit.skills.getOrNull(skillIndex) ?: return

        viewModelScope.launch {
            val recent = repository.getRecentMisconceptionsForCourseSkill(course, skill.name)
            _lessonMisconceptionsBySkill.value = _lessonMisconceptionsBySkill.value + (skill.id to recent)
        }

        if (!forceRegenerate && skill.lesson != null) {
            lessonLoadJob?.cancel()
            _courseFlowState.value = CourseGenerationFlowState.LessonReader(
                course = course,
                unitIndex = unitIndex,
                skillIndex = skillIndex,
                isLoadingLesson = false,
                errorMessage = null
            )
            return
        }

        lessonLoadJob?.cancel()
        _courseFlowState.value = CourseGenerationFlowState.LessonReader(
            course = course,
            unitIndex = unitIndex,
            skillIndex = skillIndex,
            isLoadingLesson = true,
            errorMessage = null
        )

        lessonLoadJob = viewModelScope.launch {
            val result = repository.generateOrLoadCourseSkillLesson(
                courseId = course.id,
                unitId = unit.id,
                skillId = skill.id,
                forceRegenerate = forceRegenerate
            )
            val current = _courseFlowState.value as? CourseGenerationFlowState.LessonReader ?: return@launch
            if (current.course.id != course.id ||
                current.unitIndex != unitIndex ||
                current.skillIndex != skillIndex
            ) {
                return@launch
            }
            result.onSuccess { updatedCourse ->
                _courseFlowState.value = current.copy(
                    course = updatedCourse,
                    isLoadingLesson = false,
                    errorMessage = null
                )
            }.onFailure { err ->
                _courseFlowState.value = current.copy(
                    isLoadingLesson = false,
                    errorMessage = err.localizedMessage ?: "Could not load comprehensive lesson."
                )
            }
        }
    }

    fun retryOrRegenerateCourseSkillLesson(forceRegenerate: Boolean = false) {
        val current = _courseFlowState.value as? CourseGenerationFlowState.LessonReader ?: return
        openCourseSkillLesson(
            course = current.course,
            unitIndex = current.unitIndex,
            skillIndex = current.skillIndex,
            forceRegenerate = forceRegenerate
        )
    }

    fun navigateLessonSkill(delta: Int) {
        val current = _courseFlowState.value as? CourseGenerationFlowState.LessonReader ?: return
        val flattened = buildList {
            current.course.units.forEachIndexed { uIdx, unit ->
                unit.skills.forEachIndexed { sIdx, _ ->
                    add(uIdx to sIdx)
                }
            }
        }
        val curFlatIdx = flattened.indexOf(current.unitIndex to current.skillIndex)
        if (curFlatIdx == -1) return
        val nextPair = flattened.getOrNull(curFlatIdx + delta) ?: return
        openCourseSkillLesson(current.course, nextPair.first, nextPair.second)
    }

    private var flashcardLoadJob: Job? = null

    fun openUnitFlashcards(
        course: CognivaCourse,
        unitIndex: Int,
        forceRegenerate: Boolean = false,
        missedOnly: Boolean = false
    ) {
        val unit = course.units.getOrNull(unitIndex) ?: return

        if (!forceRegenerate && unit.flashcards.isNotEmpty()) {
            flashcardLoadJob?.cancel()
            val queue = buildFlashcardQueue(unit.flashcards, missedOnly = missedOnly, shuffled = false)
            _courseFlowState.value = CourseGenerationFlowState.FlashcardReview(
                course = course,
                unitIndex = unitIndex,
                queueCardIds = queue,
                currentQueueIndex = 0,
                isFlipped = false,
                isHintVisible = false,
                isSessionComplete = queue.isEmpty(),
                isLoadingDeck = false,
                errorMessage = null,
                reviewingMissedOnly = missedOnly
            )
            return
        }

        flashcardLoadJob?.cancel()
        _courseFlowState.value = CourseGenerationFlowState.FlashcardReview(
            course = course,
            unitIndex = unitIndex,
            isLoadingDeck = true,
            errorMessage = null,
            reviewingMissedOnly = false
        )

        flashcardLoadJob = viewModelScope.launch {
            val result = repository.generateOrLoadUnitFlashcards(
                courseId = course.id,
                unitId = unit.id,
                forceRegenerate = forceRegenerate
            )
            val current = _courseFlowState.value as? CourseGenerationFlowState.FlashcardReview ?: return@launch
            if (current.course.id != course.id || current.unitIndex != unitIndex) {
                return@launch
            }
            result.onSuccess { updatedCourse ->
                val updatedCards = updatedCourse.units.getOrNull(unitIndex)?.flashcards.orEmpty()
                val queue = buildFlashcardQueue(updatedCards, missedOnly = false, shuffled = false)
                _courseFlowState.value = CourseGenerationFlowState.FlashcardReview(
                    course = updatedCourse,
                    unitIndex = unitIndex,
                    queueCardIds = queue,
                    currentQueueIndex = 0,
                    isFlipped = false,
                    isHintVisible = false,
                    isSessionComplete = queue.isEmpty(),
                    isLoadingDeck = false,
                    errorMessage = null,
                    reviewingMissedOnly = false
                )
            }.onFailure { err ->
                _courseFlowState.value = current.copy(
                    isLoadingDeck = false,
                    errorMessage = err.localizedMessage ?: "Could not generate module flashcards."
                )
            }
        }
    }

    private fun buildFlashcardQueue(
        cards: List<CourseFlashcard>,
        missedOnly: Boolean,
        shuffled: Boolean
    ): List<String> {
        val base = if (missedOnly) {
            val needingReview = cards.filter { it.recallStatus != FlashcardRecallStatus.MASTERED }
            needingReview.ifEmpty { cards }
        } else {
            cards
        }
        val ids = base.map { it.id }
        return if (shuffled) ids.shuffled() else ids
    }

    fun flipFlashcard() {
        val current = _courseFlowState.value as? CourseGenerationFlowState.FlashcardReview ?: return
        if (current.isLoadingDeck || current.isSessionComplete || current.currentCard == null) return
        _courseFlowState.value = current.copy(isFlipped = !current.isFlipped)
    }

    fun toggleFlashcardHint() {
        val current = _courseFlowState.value as? CourseGenerationFlowState.FlashcardReview ?: return
        if (current.isLoadingDeck || current.isSessionComplete || current.currentCard == null) return
        _courseFlowState.value = current.copy(isHintVisible = !current.isHintVisible)
    }

    fun gradeFlashcard(gotIt: Boolean) {
        val current = _courseFlowState.value as? CourseGenerationFlowState.FlashcardReview ?: return
        val unit = current.currentUnit ?: return
        val card = current.currentCard ?: return

        val nextStatus = if (gotIt) FlashcardRecallStatus.MASTERED else FlashcardRecallStatus.NEEDS_REVIEW
        val updatedQueue = current.queueCardIds.toMutableList()
        if (!gotIt && updatedQueue.count { it == card.id } < 2) {
            val insertAt = (current.currentQueueIndex + 3).coerceAtMost(updatedQueue.size)
            updatedQueue.add(insertAt, card.id)
        }

        val nextQueueIndex = current.currentQueueIndex + 1
        val completed = nextQueueIndex >= updatedQueue.size
        val nextGotIt = if (gotIt) current.gotItCardIds + card.id else current.gotItCardIds
        val nextMissed = if (!gotIt) current.missedCardIds + card.id else current.missedCardIds

        // Optimistically update in-state card recallStatus immediately for snappy UX
        val optimisticUnits = current.course.units.mapIndexed { uIdx, u ->
            if (uIdx == current.unitIndex) {
                u.copy(
                    flashcards = u.flashcards.map { fc ->
                        if (fc.id == card.id) fc.copy(recallStatus = nextStatus) else fc
                    }
                )
            } else u
        }
        val optimisticCourse = current.course.copy(units = optimisticUnits)

        _courseFlowState.value = current.copy(
            course = optimisticCourse,
            queueCardIds = updatedQueue,
            currentQueueIndex = nextQueueIndex,
            isFlipped = false,
            isHintVisible = false,
            gotItCardIds = nextGotIt,
            missedCardIds = nextMissed,
            isSessionComplete = completed
        )

        viewModelScope.launch {
            val persisted = repository.updateUnitFlashcardStatus(
                courseId = current.course.id,
                unitId = unit.id,
                cardId = card.id,
                status = nextStatus
            )
            val srId = SpacedRepetitionEngine.itemIdForFlashcard(current.course.id, unit.id, card.id)
            adaptiveLearningRepo?.gradeSpacedRepetitionItem(
                itemId = srId,
                quality = ReviewQuality.fromGotIt(gotIt),
                profiles = struggleProfiles.value
            )
            if (persisted != null) {
                val latest = _courseFlowState.value as? CourseGenerationFlowState.FlashcardReview
                if (latest != null && latest.course.id == persisted.id && latest.unitIndex == current.unitIndex) {
                    _courseFlowState.value = latest.copy(course = persisted)
                }
            }
        }
    }

    fun gradeSpacedRepetitionItem(itemId: String, quality: ReviewQuality) {
        viewModelScope.launch(Dispatchers.IO) {
            val updated = adaptiveLearningRepo?.gradeSpacedRepetitionItem(
                itemId = itemId,
                quality = quality,
                profiles = struggleProfiles.value
            ) ?: return@launch

            val cId = updated.courseId
            val uId = updated.unitId
            val cardId = updated.cardId
            if (!cId.isNullOrBlank() && !uId.isNullOrBlank() && !cardId.isNullOrBlank()) {
                val nextStatus = when (quality) {
                    ReviewQuality.AGAIN, ReviewQuality.HARD -> FlashcardRecallStatus.NEEDS_REVIEW
                    ReviewQuality.GOOD, ReviewQuality.EASY -> FlashcardRecallStatus.MASTERED
                }
                repository.updateUnitFlashcardStatus(cId, uId, cardId, nextStatus)
            } else {
                val isCorrect = quality == ReviewQuality.GOOD || quality == ReviewQuality.EASY
                adaptiveLearningRepo.recordStruggleEvent(
                    userId = currentUserId,
                    courseId = updated.courseId,
                    skillId = updated.skillId,
                    conceptName = updated.conceptName,
                    discipline = updated.discipline,
                    topic = updated.conceptName,
                    source = StruggleSource.FLASHCARD_RECALL,
                    isCorrect = isCorrect,
                    wasIndependent = isCorrect,
                    errorCategory = if (isCorrect) ErrorCategory.NONE else ErrorCategory.KNOWLEDGE_GAP,
                    misconceptionDetail = if (!isCorrect) "Daily review rated ${quality.label}" else null
                )
            }
        }
    }

    fun setDailyReviewGoal(goal: Int) {
        viewModelScope.launch {
            appPreferences?.setDailyReviewGoal(goal)
        }
    }

    fun setRevisionFrequency(frequency: RevisionFrequency) {
        viewModelScope.launch {
            appPreferences?.setRevisionFrequency(frequency)
        }
    }

    fun editSpacedRepetitionItem(
        itemId: String,
        frontPrompt: String,
        backAnswer: String,
        hint: String
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            adaptiveLearningRepo?.editSpacedRepetitionItem(itemId, frontPrompt, backAnswer, hint)
        }
    }

    fun dismissSpacedRepetitionItem(itemId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            adaptiveLearningRepo?.dismissSpacedRepetitionItem(itemId)
        }
    }

    fun clearScratchWorkResult() {
        _scratchWorkResult.value = null
        _scratchWorkPhotoUri.value = null
    }

    fun setStudyReminder(enabled: Boolean, hour: Int, minute: Int) {
        viewModelScope.launch {
            appPreferences?.setReminderSettings(enabled, hour, minute)
        }
    }

    fun toggleLessonBookmark(courseId: String, unitId: String, skillId: String) {
        viewModelScope.launch {
            appPreferences?.toggleLessonBookmark("$courseId::$unitId::$skillId")
        }
    }

    fun gradeTutoringScratchWork(
        context: Context,
        sessionId: String,
        imageUriString: String
    ) {
        val session = activeSession.value?.takeIf { it.id == sessionId } ?: return
        val currentStep = activeSteps.value.getOrNull(session.currentStepIndex)
        val disc = Discipline.entries.firstOrNull {
            it.label.equals(session.discipline, ignoreCase = true) ||
                it.name.equals(session.discipline, ignoreCase = true)
        } ?: Discipline.MATHEMATICS

        viewModelScope.launch {
            _isCheckingScratchWork.value = true
            _scratchWorkPhotoUri.value = imageUriString
            _scratchWorkResult.value = null
            try {
                val result = repository.aiGateway.gradeScratchWorkPhoto(
                    context = context,
                    imageUriString = imageUriString,
                    problemText = session.confirmedProblemText.ifBlank { session.rawInputText },
                    currentStepText = currentStep?.let {
                        "Step ${it.stepIndex + 1}: ${it.title}\nObjective: ${it.objective}\nPrompt: ${it.promptQuestion}"
                    } ?: "General problem progress check",
                    discipline = disc
                )
                _scratchWorkResult.value = result
                if (result.success && result.verdict != ScratchWorkVerdict.ILLEGIBLE) {
                    val isCorrect = result.verdict == ScratchWorkVerdict.CORRECT
                    val mappedCategory = when (result.errorCategory) {
                        "SIGN_ERROR", "UNIT_ERROR" -> ErrorCategory.CARELESS_MISTAKE
                        "ALGEBRA_ERROR", "ARITHMETIC_ERROR" -> ErrorCategory.CALCULATION_ERROR
                        "CONCEPTUAL_ERROR" -> ErrorCategory.CONCEPTUAL_MISUNDERSTANDING
                        else -> if (isCorrect) ErrorCategory.NONE else ErrorCategory.KNOWLEDGE_GAP
                    }
                    adaptiveLearningRepo?.recordStruggleEvent(
                        userId = currentUserId,
                        courseId = null,
                        skillId = null,
                        conceptName = currentStep?.title?.ifBlank { session.topic } ?: session.topic,
                        discipline = session.discipline,
                        topic = session.topic,
                        source = StruggleSource.SOCRATIC_TUTORING,
                        isCorrect = isCorrect,
                        wasIndependent = isCorrect,
                        errorCategory = mappedCategory,
                        misconceptionDetail = result.firstErrorStep.takeIf { !isCorrect && it.isNotBlank() }
                    )
                }
            } finally {
                _isCheckingScratchWork.value = false
            }
        }
    }

    fun openTargetedMistakeQuiz(profile: ConceptStruggleProfile) {
        practiceQuizController.openTargetedMistakeQuiz(
            profile = profile,
            knowledgeComponents = knowledgeComponents.value,
            courses = courses.value,
            conceptMastery = conceptMastery.value
        )
    }

    fun openQuickDailyRevisionQuiz() {
        practiceQuizController.openQuickDailyRevisionQuiz(
            struggleProfiles = struggleProfiles.value,
            knowledgeComponents = knowledgeComponents.value,
            courses = courses.value,
            conceptMastery = conceptMastery.value
        )
    }

    fun practiceStruggleConcept(profile: ConceptStruggleProfile) {
        openTargetedMistakeQuiz(profile)
    }

    fun shuffleFlashcardDeck() {
        val current = _courseFlowState.value as? CourseGenerationFlowState.FlashcardReview ?: return
        val cards = current.currentUnit?.flashcards.orEmpty()
        if (cards.isEmpty()) return
        val shuffledQueue = buildFlashcardQueue(cards, missedOnly = current.reviewingMissedOnly, shuffled = true)
        _courseFlowState.value = current.copy(
            queueCardIds = shuffledQueue,
            currentQueueIndex = 0,
            isFlipped = false,
            isHintVisible = false,
            gotItCardIds = emptySet(),
            missedCardIds = emptySet(),
            isSessionComplete = false
        )
    }

    fun restartFlashcardDeck(missedOnly: Boolean, shuffled: Boolean = false) {
        val current = _courseFlowState.value as? CourseGenerationFlowState.FlashcardReview ?: return
        val cards = current.currentUnit?.flashcards.orEmpty()
        if (cards.isEmpty()) return
        val queue = if (missedOnly) {
            val sessionMissedIds = current.missedCardIds
            val filtered = cards.filter {
                it.id in sessionMissedIds || it.recallStatus == FlashcardRecallStatus.NEEDS_REVIEW
            }.ifEmpty { cards }
            filtered.map { it.id }.let { if (shuffled) it.shuffled() else it }
        } else {
            buildFlashcardQueue(cards, missedOnly = false, shuffled = shuffled)
        }
        _courseFlowState.value = current.copy(
            queueCardIds = queue,
            currentQueueIndex = 0,
            isFlipped = false,
            isHintVisible = false,
            gotItCardIds = emptySet(),
            missedCardIds = emptySet(),
            isSessionComplete = false,
            reviewingMissedOnly = missedOnly
        )
    }

    fun retryOrRegenerateUnitFlashcards(forceRegenerate: Boolean = false) {
        val current = _courseFlowState.value as? CourseGenerationFlowState.FlashcardReview ?: return
        openUnitFlashcards(
            course = current.course,
            unitIndex = current.unitIndex,
            forceRegenerate = forceRegenerate,
            missedOnly = false
        )
    }

    fun backFromFlashcardReview() {
        flashcardLoadJob?.cancel()
        val current = _courseFlowState.value as? CourseGenerationFlowState.FlashcardReview ?: return
        _courseFlowState.value = CourseGenerationFlowState.CourseDetail(current.course)
    }

    fun backFromLessonReader() {
        lessonLoadJob?.cancel()
        stopLessonChatStreaming()
        val current = _courseFlowState.value as? CourseGenerationFlowState.LessonReader ?: return
        _courseFlowState.value = CourseGenerationFlowState.CourseDetail(current.course)
    }

    fun sendLessonChatMessage(rawMessage: String) {
        val trimmed = rawMessage.trim()
        if (trimmed.isEmpty() || _isLessonChatStreaming.value) return
        val current = _courseFlowState.value as? CourseGenerationFlowState.LessonReader ?: return
        val unit = current.currentUnit ?: return
        val skill = current.currentSkill ?: return
        val lesson = skill.lesson ?: return

        val skillId = skill.id
        val priorMessages = _lessonChatMessagesBySkill.value[skillId].orEmpty()
        val userMsg = LessonChatMessage(role = "user", text = trimmed)
        val assistantMsgId = java.util.UUID.randomUUID().toString()
        val placeholderAssistant = LessonChatMessage(
            id = assistantMsgId,
            role = "model",
            text = "",
            isStreaming = true
        )

        _lessonChatError.value = null
        _isLessonChatStreaming.value = true
        _lessonChatMessagesBySkill.value = _lessonChatMessagesBySkill.value + (
            skillId to (priorMessages + userMsg + placeholderAssistant)
        )

        lessonChatJob?.cancel()
        lessonChatJob = viewModelScope.launch {
            val acc = StringBuilder()
            try {
                val misconceptions = _lessonMisconceptionsBySkill.value[skillId].orEmpty()
                repository.aiGateway.streamLessonChatReply(
                    courseTitle = current.course.courseTitle,
                    unitTitle = "Unit ${unit.unitNumber}: ${unit.title}",
                    skillName = skill.name,
                    discipline = current.course.discipline,
                    lesson = lesson,
                    history = priorMessages,
                    userMessage = trimmed,
                    activeMisconceptions = misconceptions
                ).collect { delta ->
                    acc.append(delta)
                    val updatedList = _lessonChatMessagesBySkill.value[skillId].orEmpty().map { item ->
                        if (item.id == assistantMsgId) {
                            item.copy(text = acc.toString(), isStreaming = true, isError = false)
                        } else item
                    }
                    _lessonChatMessagesBySkill.value = _lessonChatMessagesBySkill.value + (skillId to updatedList)
                }

                val finishedList = _lessonChatMessagesBySkill.value[skillId].orEmpty().map { item ->
                    if (item.id == assistantMsgId) {
                        item.copy(text = acc.toString(), isStreaming = false, isError = false)
                    } else item
                }
                _lessonChatMessagesBySkill.value = _lessonChatMessagesBySkill.value + (skillId to finishedList)
            } catch (e: CancellationException) {
                val stoppedList = _lessonChatMessagesBySkill.value[skillId].orEmpty().mapNotNull { item ->
                    if (item.id == assistantMsgId) {
                        if (item.text.isBlank()) null else item.copy(isStreaming = false)
                    } else item
                }
                _lessonChatMessagesBySkill.value = _lessonChatMessagesBySkill.value + (skillId to stoppedList)
                throw e
            } catch (e: Exception) {
                val errMsg = CognivaBrandSanitizer.sanitizeErrorOrStatus(
                    e.localizedMessage,
                    "Unable to reach Cogniva AI tutor."
                )
                val failedList = _lessonChatMessagesBySkill.value[skillId].orEmpty().map { item ->
                    if (item.id == assistantMsgId) {
                        item.copy(text = errMsg, isStreaming = false, isError = true)
                    } else item
                }
                _lessonChatMessagesBySkill.value = _lessonChatMessagesBySkill.value + (skillId to failedList)
                _lessonChatError.value = null
            } finally {
                _isLessonChatStreaming.value = false
            }
        }
    }

    fun stopLessonChatStreaming() {
        lessonChatJob?.cancel()
        lessonChatJob = null
        _isLessonChatStreaming.value = false
    }

    fun retryLastLessonChatMessage() {
        val current = _courseFlowState.value as? CourseGenerationFlowState.LessonReader ?: return
        val skillId = current.currentSkill?.id ?: return
        val list = _lessonChatMessagesBySkill.value[skillId].orEmpty()
        val lastUserIdx = list.indexOfLast { it.role == "user" }
        if (lastUserIdx < 0) return
        val lastUserText = list[lastUserIdx].text
        _lessonChatMessagesBySkill.value = _lessonChatMessagesBySkill.value + (skillId to list.take(lastUserIdx))
        sendLessonChatMessage(lastUserText)
    }

    fun clearLessonChat(skillId: String) {
        stopLessonChatStreaming()
        _lessonChatError.value = null
        _lessonChatMessagesBySkill.value = _lessonChatMessagesBySkill.value - skillId
    }

    fun generateAdditionalLessonExample(intent: ExampleGenerationIntent) {
        val current = _courseFlowState.value as? CourseGenerationFlowState.LessonReader ?: return
        val unit = current.currentUnit ?: return
        val skill = current.currentSkill ?: return
        val lesson = skill.lesson ?: return
        val skillId = skill.id
        if (_activeExampleIntentBySkill.value[skillId] != null) return

        val cpStates = _checkpointStatesBySkill.value[skillId].orEmpty()
        val failedPrompts = lesson.resolvedPracticeQuestions()
            .filter { q -> cpStates[q.id]?.evaluation?.isCorrect == false }
            .map { it.prompt }

        _exampleErrorBySkill.value = _exampleErrorBySkill.value - skillId
        _activeExampleIntentBySkill.value = _activeExampleIntentBySkill.value + (skillId to intent)

        exampleGenJob?.cancel()
        exampleGenJob = viewModelScope.launch {
            val result = repository.generateAdditionalLessonExample(
                courseId = current.course.id,
                unitId = unit.id,
                skillId = skillId,
                intent = intent,
                failedCheckpointPrompts = failedPrompts
            )
            _activeExampleIntentBySkill.value = _activeExampleIntentBySkill.value - skillId
            result.onSuccess { updatedCourse ->
                val latestState = _courseFlowState.value
                if (latestState is CourseGenerationFlowState.LessonReader && latestState.course.id == updatedCourse.id) {
                    _courseFlowState.value = latestState.copy(course = updatedCourse)
                }
            }.onFailure { err ->
                _exampleErrorBySkill.value = _exampleErrorBySkill.value + (
                    skillId to (err.localizedMessage ?: "Couldn't generate another example. Please try again.")
                )
            }
        }
    }

    fun clearExampleGenerationError(skillId: String) {
        _exampleErrorBySkill.value = _exampleErrorBySkill.value - skillId
    }

    fun selectCheckpointChoice(skillId: String, questionId: String, choiceIndex: Int) {
        val skillMap = _checkpointStatesBySkill.value[skillId].orEmpty()
        val prev = skillMap[questionId] ?: LessonCheckpointAttemptState()
        if (prev.evaluation != null || prev.isEvaluating) return
        _checkpointStatesBySkill.value = _checkpointStatesBySkill.value + (
            skillId to (skillMap + (questionId to prev.copy(selectedChoiceIndex = choiceIndex)))
        )
    }

    fun updateCheckpointText(skillId: String, questionId: String, text: String) {
        val skillMap = _checkpointStatesBySkill.value[skillId].orEmpty()
        val prev = skillMap[questionId] ?: LessonCheckpointAttemptState()
        if (prev.evaluation != null || prev.isEvaluating) return
        _checkpointStatesBySkill.value = _checkpointStatesBySkill.value + (
            skillId to (skillMap + (questionId to prev.copy(textAnswer = text)))
        )
    }

    fun toggleCheckpointHint(skillId: String, questionId: String) {
        val skillMap = _checkpointStatesBySkill.value[skillId].orEmpty()
        val prev = skillMap[questionId] ?: LessonCheckpointAttemptState()
        val nextVisible = !prev.isHintVisible
        _checkpointStatesBySkill.value = _checkpointStatesBySkill.value + (
            skillId to (
                skillMap + (
                    questionId to prev.copy(
                        isHintVisible = nextVisible,
                        usedHint = prev.usedHint || nextVisible
                    )
                )
            )
        )
    }

    fun resetCheckpointAttempt(skillId: String, questionId: String) {
        val skillMap = _checkpointStatesBySkill.value[skillId].orEmpty()
        val prev = skillMap[questionId] ?: return
        _checkpointStatesBySkill.value = _checkpointStatesBySkill.value + (
            skillId to (
                skillMap + (
                    questionId to prev.copy(
                        selectedChoiceIndex = null,
                        textAnswer = "",
                        isHintVisible = false,
                        isEvaluating = false,
                        evaluation = null
                    )
                )
            )
        )
    }

    fun submitCheckpointAttempt(question: LessonPracticeQuestion) {
        val current = _courseFlowState.value as? CourseGenerationFlowState.LessonReader ?: return
        val unit = current.currentUnit ?: return
        val skill = current.currentSkill ?: return
        val lesson = skill.lesson ?: return
        val skillId = skill.id
        val prev = _checkpointStatesBySkill.value[skillId].orEmpty()[question.id] ?: LessonCheckpointAttemptState()
        if (prev.isEvaluating) return

        val evaluatingState = prev.copy(isEvaluating = true)
        _checkpointStatesBySkill.value = _checkpointStatesBySkill.value + (
            skillId to (_checkpointStatesBySkill.value[skillId].orEmpty() + (question.id to evaluatingState))
        )

        viewModelScope.launch {
            val evaluation = repository.submitLessonPracticeCheckpoint(
                course = current.course,
                unit = unit,
                skill = skill,
                question = question,
                selectedChoiceIndex = prev.selectedChoiceIndex,
                rawAnswer = prev.textAnswer,
                usedHint = prev.usedHint
            )
            val latestMap = _checkpointStatesBySkill.value[skillId].orEmpty()
            val updatedMap = latestMap + (
                question.id to evaluatingState.copy(isEvaluating = false, evaluation = evaluation)
            )
            _checkpointStatesBySkill.value = _checkpointStatesBySkill.value + (skillId to updatedMap)

            viewModelScope.launch(Dispatchers.IO) {
                learningCloudSync?.upsertSkillCheckpoints(
                    courseId = current.course.id,
                    skillId = skillId,
                    statesByQuestionId = updatedMap
                )
            }

            if (!evaluation.isCorrect) {
                val tag = evaluation.diagnosedMisconception ?: question.targetedMisconception
                if (!tag.isNullOrBlank()) {
                    val existingTags = _lessonMisconceptionsBySkill.value[skillId].orEmpty()
                    _lessonMisconceptionsBySkill.value = _lessonMisconceptionsBySkill.value + (
                        skillId to (listOf(tag) + existingTags).distinct().take(5)
                    )
                }
            }

            val allIndependent = LessonAdaptiveSupport.areAllCheckpointsPassedIndependently(
                questions = lesson.resolvedPracticeQuestions(),
                statesByQuestionId = updatedMap
            )
            if (allIndependent && skill.id !in current.course.masteredSkillIds) {
                setCourseSkillMastery(current.course.id, skill.id, isMastered = true)
            }
        }
    }

    fun toggleCourseSkillMastery(courseId: String, skillId: String) {
        viewModelScope.launch {
            val updated = repository.toggleCourseSkillMastered(courseId, skillId)
            val current = _courseFlowState.value
            if (updated != null) {
                when (current) {
                    is CourseGenerationFlowState.CourseDetail -> if (current.course.id == courseId) {
                        _courseFlowState.value = CourseGenerationFlowState.CourseDetail(updated)
                    }
                    is CourseGenerationFlowState.LessonReader -> if (current.course.id == courseId) {
                        _courseFlowState.value = current.copy(course = updated)
                    }
                    is CourseGenerationFlowState.FlashcardReview -> if (current.course.id == courseId) {
                        _courseFlowState.value = current.copy(course = updated)
                    }
                    else -> Unit
                }
            }
        }
    }

    fun setCourseSkillMastery(courseId: String, skillId: String, isMastered: Boolean = true) {
        viewModelScope.launch {
            val updated = repository.setCourseSkillMastered(courseId, skillId, isMastered)
            val current = _courseFlowState.value
            if (updated != null) {
                when (current) {
                    is CourseGenerationFlowState.CourseDetail -> if (current.course.id == courseId) {
                        _courseFlowState.value = CourseGenerationFlowState.CourseDetail(updated)
                    }
                    is CourseGenerationFlowState.LessonReader -> if (current.course.id == courseId) {
                        _courseFlowState.value = current.copy(course = updated)
                    }
                    is CourseGenerationFlowState.FlashcardReview -> if (current.course.id == courseId) {
                        _courseFlowState.value = current.copy(course = updated)
                    }
                    else -> Unit
                }
            }
        }
    }

    fun deleteCourse(courseId: String) {
        lessonLoadJob?.cancel()
        flashcardLoadJob?.cancel()
        viewModelScope.launch {
            repository.deleteCourse(courseId)
            val current = _courseFlowState.value
            val matchingCourse = when (current) {
                is CourseGenerationFlowState.CourseDetail -> current.course.id == courseId
                is CourseGenerationFlowState.LessonReader -> current.course.id == courseId
                is CourseGenerationFlowState.FlashcardReview -> current.course.id == courseId
                else -> false
            }
            if (matchingCourse) {
                _courseFlowState.value = CourseGenerationFlowState.Idle
            }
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
                    val courseRepo = CourseRepository(appContext)
                    val catalogRepo = CourseCatalogRepository(firestore)
                    val aiEngineConfigRepo = AiEngineConfigRepository(firestore)
                    aiEngineConfigRepo.startObserving(userId)
                    val learningCloudSync = LearningCloudSyncRepository(firestore)
                    val adaptiveLearningRepo = AdaptiveLearningRepository(appContext, learningCloudSync)
                    val aiUsageRepo = AiUsageRepository(firestore)
                    val aiGateway = FirebaseAiGateway(
                        configFlow = aiEngineConfigRepo.config,
                        usageChecker = {
                            aiUsageRepo.checkQuota(aiEngineConfigRepo.config.value.budgetConfig)
                        },
                        usageRecorder = { provider, modelId, taskType, usage, latencyMs, success ->
                            aiUsageRepo.recordUsage(provider, modelId, taskType, usage, latencyMs, success)
                        }
                    )
                    val repository = CognivaRepository(
                        dao = localDb.cognivaDao(),
                        aiGateway = aiGateway,
                        firestoreSync = FirestoreSyncRepository(firestore),
                        courseRepository = courseRepo,
                        learningCloudSync = learningCloudSync,
                        adaptiveLearningRepo = adaptiveLearningRepo
                    )
                    val prefs = appContext.getSharedPreferences("cogniva_account_scope", Context.MODE_PRIVATE)
                    val previousUid = prefs.getString("active_uid", null)
                    val switchedAccount = previousUid != null && previousUid != userId
                    prefs.edit().putString("active_uid", userId).apply()
                    CognivaViewModel(
                        currentUserId = userId,
                        userDisplayName = displayName,
                        repository = repository,
                        courseRepository = courseRepo,
                        catalogRepository = catalogRepo,
                        appPreferences = AppPreferences(appContext),
                        clearLocalUserCacheOnStart = switchedAccount,
                        aiEngineConfigRepo = aiEngineConfigRepo,
                        learningCloudSync = learningCloudSync,
                        adaptiveLearningRepo = adaptiveLearningRepo,
                        aiUsageRepo = aiUsageRepo
                    )
                }
            }
        }
    }
}
