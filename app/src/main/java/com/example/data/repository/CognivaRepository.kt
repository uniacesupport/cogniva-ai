package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.local.dao.CognivaDao
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.ClarificationEventEntity
import com.example.data.local.entity.DialogueTurnEntity
import com.example.data.local.entity.HintEventEntity
import com.example.data.local.entity.KnowledgeComponentEntity
import com.example.data.local.entity.LearningAttemptEntity
import com.example.data.local.entity.ProblemStepEntity
import com.example.data.local.entity.TutoringSessionEntity
import com.example.data.remote.FirestoreSyncRepository
import com.example.data.remote.RemoteUserProfile
import com.example.domain.ai.AttachmentExtractionResult
import com.example.domain.ai.ClarificationResponse
import com.example.domain.ai.CognivaAiGateway
import com.example.domain.ai.DrillEvaluationResult
import com.example.domain.ai.DrillQuestion
import com.example.domain.ai.DrillType
import com.example.domain.ai.RegeneratedStepResult
import com.example.domain.ai.SimilarProblemResult
import com.example.domain.ai.StepChoicesResult
import com.example.domain.ai.StepDisputeResult
import com.example.domain.ai.SynthesizedKnowledgeResult
import com.example.domain.ai.CognivaCourse
import com.example.domain.ai.CourseCurriculumSkill
import com.example.domain.ai.CourseCurriculumUnit
import com.example.domain.ai.ExampleGenerationIntent
import com.example.domain.ai.LessonPracticeEvaluation
import com.example.domain.ai.LessonPracticeFormat
import com.example.domain.ai.LessonPracticeQuestion
import com.example.domain.engine.LessonAdaptiveSupport
import com.example.domain.engine.TutoringFlowSupport
import com.example.domain.model.AdaptiveRecommendation
import com.example.domain.model.AssistanceType
import com.example.domain.model.AttachmentInfo
import com.example.domain.model.ConceptMasterySummary
import com.example.domain.model.DialogueMessageType
import com.example.domain.model.DialogueRole
import com.example.domain.model.Discipline
import com.example.domain.model.HintLevel
import com.example.domain.model.PracticeQuizQuestion
import com.example.domain.model.PracticeQuizQuestionResult
import com.example.domain.model.QuizConfiguration
import com.example.domain.model.QuizDifficultyLevel
import com.example.domain.model.QuizEvaluationResult
import com.example.domain.model.QuizQuestionAnswer
import com.example.domain.model.QuizQuestionFormat
import com.example.domain.model.QuizScopeContext
import com.example.domain.model.ResponseClassification
import com.example.domain.model.SessionState
import com.example.domain.model.TutoringMode
import com.example.domain.model.VerificationStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

import com.example.data.remote.LearningCloudSyncRepository
import com.example.domain.model.ErrorCategory
import com.example.domain.model.StruggleProfileEngine
import com.example.domain.model.StruggleSource
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

private const val REPO_TAG = "CognivaRepository"

class CognivaRepository(
    private val dao: CognivaDao,
    val aiGateway: CognivaAiGateway,
    private val firestoreSync: FirestoreSyncRepository? = null,
    val courseRepository: CourseRepository? = null,
    val learningCloudSync: LearningCloudSyncRepository? = null,
    val adaptiveLearningRepo: AdaptiveLearningRepository? = null
) {
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncChannel = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    init {
        if (firestoreSync != null || learningCloudSync != null) {
            syncScope.launch {
                for (task in syncChannel) {
                    try {
                        task()
                    } catch (e: Exception) {
                        Log.w(REPO_TAG, "Background cloud sync task error", e)
                    }
                }
            }
        }
    }

    private fun enqueueSync(block: suspend () -> Unit) {
        if (firestoreSync == null && learningCloudSync == null) return
        syncChannel.trySend(block)
    }

    private fun activeUserId(): String =
        Firebase.auth.currentUser?.uid ?: "local"

    private suspend fun recordUnifiedStruggle(
        courseId: String? = null,
        skillId: String? = null,
        conceptName: String,
        discipline: String,
        topic: String,
        source: StruggleSource,
        isCorrect: Boolean,
        wasIndependent: Boolean,
        rawCategory: String? = null,
        misconception: String? = null,
        methodCorrect: Boolean? = null,
        calculationCorrect: Boolean? = null,
        unitCorrect: Boolean? = null,
        missingInformation: String? = null,
        usedHintOrClarification: Boolean = false,
        correctApproachExplanation: String? = null,
        formulaNote: String? = null
    ) {
        val adaptive = adaptiveLearningRepo ?: return
        val category = if (isCorrect && wasIndependent) {
            ErrorCategory.NONE
        } else {
            ErrorCategory.classify(
                rawCategory = rawCategory,
                misconception = misconception,
                methodCorrect = methodCorrect,
                calculationCorrect = calculationCorrect,
                unitCorrect = unitCorrect,
                missingInformation = missingInformation,
                usedHintOrClarification = usedHintOrClarification
            )
        }
        adaptive.recordStruggleEvent(
            userId = activeUserId(),
            courseId = courseId,
            skillId = skillId,
            conceptName = conceptName,
            discipline = discipline,
            topic = topic,
            source = source,
            isCorrect = isCorrect,
            wasIndependent = wasIndependent,
            errorCategory = category,
            misconceptionDetail = misconception ?: missingInformation?.takeIf { it.isNotBlank() },
            correctApproachExplanation = correctApproachExplanation,
            formulaNote = formulaNote
        )
    }

    suspend fun clearUserScopedLocalCache() {
        dao.clearAllSessions()
        dao.clearAllKnowledge()
        courseRepository?.clearLocalCourses()
        adaptiveLearningRepo?.clearLocalCaches()
    }

    suspend fun syncRemoteStateOnSignIn(displayName: String?): Result<RemoteUserProfile?> {
        val sync = firestoreSync ?: return Result.success(null)
        val result = sync.ensureUserProfile(displayName)
        result.onFailure { err ->
            Log.e(REPO_TAG, "Cloud user profile sync failed", err)
            dao.insertAuditLog(
                AuditLogEntity(
                    category = "CLOUD_SYNC",
                    eventName = "User Profile Sync Failed",
                    verificationStatus = VerificationStatus.FAILED.name,
                    detail = err.localizedMessage ?: "Firestore user profile sync error"
                )
            )
        }
        return result.map { it }
    }

    suspend fun updateUserAcademicProfile(
        displayName: String,
        university: String?,
        faculty: String?
    ): Result<RemoteUserProfile?> {
        val sync = firestoreSync ?: return Result.success(
            RemoteUserProfile(
                userId = "local",
                displayName = displayName,
                university = university?.trim()?.takeIf { it.isNotBlank() },
                faculty = faculty?.trim()?.takeIf { it.isNotBlank() }
            )
        )
        val result = sync.updateUserAcademicProfile(displayName, university, faculty)
        result.onSuccess {
            dao.insertAuditLog(
                AuditLogEntity(
                    category = "CLOUD_SYNC",
                    eventName = "User Profile Updated",
                    verificationStatus = VerificationStatus.VERIFIED.name,
                    detail = "Updated academic profile in cloud sync."
                )
            )
        }.onFailure { err ->
            dao.insertAuditLog(
                AuditLogEntity(
                    category = "CLOUD_SYNC",
                    eventName = "User Profile Update Failed",
                    verificationStatus = VerificationStatus.FAILED.name,
                    detail = err.localizedMessage ?: "Firestore user profile update error"
                )
            )
        }
        return result.map { it }
    }

    suspend fun saveOnboardingPreferences(
        displayName: String,
        preferredFacultyIds: List<String>,
        preferredStartAction: String
    ): Result<RemoteUserProfile?> {
        val cleanIds = preferredFacultyIds.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(20)
        val sync = firestoreSync ?: return Result.success(
            RemoteUserProfile(
                userId = "local",
                displayName = displayName,
                onboardingCompleted = true,
                preferredFacultyIds = cleanIds,
                preferredStartAction = preferredStartAction
            )
        )
        val result = sync.saveOnboardingPreferences(displayName, cleanIds, preferredStartAction)
        result.onFailure { err ->
            dao.insertAuditLog(
                AuditLogEntity(
                    category = "CLOUD_SYNC",
                    eventName = "Onboarding Save Failed",
                    verificationStatus = VerificationStatus.FAILED.name,
                    detail = err.localizedMessage ?: "Could not save onboarding preferences"
                )
            )
        }
        return result.map { it }
    }

    private fun syncSessionRemote(session: TutoringSessionEntity, isNew: Boolean = false) {
        val sync = firestoreSync ?: return
        enqueueSync {
            sync.upsertSession(session, isNew = isNew).onFailure { err ->
                Log.w(REPO_TAG, "Failed to sync session ${session.id} to Firestore", err)
                dao.insertAuditLog(
                    AuditLogEntity(
                        category = "CLOUD_SYNC",
                        eventName = "Session Sync Failed",
                        verificationStatus = VerificationStatus.FAILED.name,
                        detail = "Session ${session.id}: ${err.localizedMessage ?: "Firestore error"}"
                    )
                )
            }
        }
    }

    private suspend fun insertAndSyncDialogueTurn(turn: DialogueTurnEntity): Long {
        if (turn.verificationStatus == VerificationStatus.FAILED.name || turn.verificationStatus == VerificationStatus.UNAVAILABLE.name) {
            dao.deleteFailedDialogueTurnsForSession(turn.sessionId)
        }
        val rowId = dao.insertDialogueTurn(turn)
        val sync = firestoreSync
        if (sync != null) {
            enqueueSync {
                sync.recordDialogueTurn("${turn.sessionId}_turn_$rowId", turn)
                    .onFailure { err ->
                        Log.w(REPO_TAG, "Failed to sync dialogue turn $rowId to Firestore", err)
                    }
            }
        }
        return rowId
    }

    private suspend fun insertAndSyncLearningAttempt(attempt: LearningAttemptEntity): Long {
        val rowId = dao.insertLearningAttempt(attempt)
        val sync = firestoreSync
        if (sync != null) {
            enqueueSync {
                sync.recordLearningAttempt("${attempt.sessionId}_attempt_$rowId", attempt)
                    .onFailure { err ->
                        Log.w(REPO_TAG, "Failed to sync learning attempt $rowId to Firestore", err)
                    }
            }
        }
        return rowId
    }

    fun observeKnowledgeComponents(): Flow<List<KnowledgeComponentEntity>> =
        dao.observeKnowledgeComponents()

    fun observeSessions(): Flow<List<TutoringSessionEntity>> =
        dao.observeSessions()

    fun observeSession(sessionId: String): Flow<TutoringSessionEntity?> =
        dao.observeSession(sessionId)

    fun observeStepsForSession(sessionId: String): Flow<List<ProblemStepEntity>> =
        dao.observeStepsForSession(sessionId)

    fun observeDialogueForSession(sessionId: String): Flow<List<DialogueTurnEntity>> =
        dao.observeDialogueForSession(sessionId)

    fun observeHintsForSession(sessionId: String): Flow<List<HintEventEntity>> =
        dao.observeHintsForSession(sessionId)

    fun observeClarificationsForSession(sessionId: String): Flow<List<ClarificationEventEntity>> =
        dao.observeClarificationsForSession(sessionId)

    fun observeLearningAttempts(): Flow<List<LearningAttemptEntity>> =
        dao.observeLearningAttempts()

    fun observeAuditLogs(): Flow<List<AuditLogEntity>> =
        dao.observeAuditLogs()

    suspend fun analyzeAttachmentForConfirmation(
        context: Context,
        attachment: AttachmentInfo
    ): AttachmentExtractionResult = aiGateway.extractAttachment(context.applicationContext, attachment)

    suspend fun findBestKnowledgeMatch(
        queryText: String,
        disciplineFilter: Discipline? = null
    ): KnowledgeComponentEntity? {
        val all = dao.getAllKnowledgeComponents()
        val lower = queryText.lowercase(Locale.ROOT)
        val candidates = if (disciplineFilter != null) {
            val filtered = all.filter { it.discipline.equals(disciplineFilter.label, ignoreCase = true) }
            filtered.ifEmpty { all }
        } else {
            all
        }

        var bestScore = 0
        var bestKc: KnowledgeComponentEntity? = null
        for (kc in candidates) {
            val keywords = kc.keywords.split(",").map { it.trim().lowercase(Locale.ROOT) }
            var score = 0
            for (kw in keywords) {
                if (kw.isNotBlank() && lower.contains(kw)) score += 3
            }
            if (lower.contains(kc.conceptName.lowercase(Locale.ROOT))) score += 5
            if (lower.contains(kc.topic.lowercase(Locale.ROOT))) score += 2
            if (score > bestScore) {
                bestScore = score
                bestKc = kc
            }
        }
        return if (bestScore > 0) bestKc else null
    }

    suspend fun addCustomKnowledgeComponent(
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
    ): KnowledgeComponentEntity {
        val entity = KnowledgeComponentEntity(
            id = "kc_custom_${UUID.randomUUID().toString().take(8)}",
            university = university?.takeIf { it.isNotBlank() },
            faculty = faculty?.takeIf { it.isNotBlank() },
            department = null,
            academicLevel = "Custom Course Entry",
            course = course.ifBlank { "General Study" },
            discipline = discipline.label,
            topic = topic.ifBlank { "General Topic" },
            subtopic = "Student / Lecturer Note",
            conceptName = conceptName,
            definition = definition,
            conceptualExplanation = definition,
            prerequisites = "Refer to course syllabus",
            scientificPrinciples = definition,
            formula = formula.ifBlank { "N/A" },
            symbolDefinitions = "Defined in source material",
            applicableConditions = applicableConditions.ifBlank { "Verify against official lecturer notes" },
            derivation = "Not independently verified by Cogniva editorial board.",
            problemSolvingTechniques = "Apply the stated definition and check course boundary conditions.",
            workedExample = "Add worked examples from your official lecture notes.",
            commonMisconceptions = "Pending faculty review.",
            typicalErrors = "Pending faculty review.",
            socraticQuestions = "Why does $conceptName apply under your course's assumptions?",
            comprehensionCheckQuestion = "State one condition required for $conceptName to hold.",
            comprehensionCheckKeyConcept = conceptName.lowercase(Locale.ROOT),
            relatedComponentIds = "",
            sourceReference = sourceReference.ifBlank { "Student-uploaded / Custom Entry (Unverified)" },
            provenanceType = "STUDENT_UPLOADED",
            verificationStatus = VerificationStatus.UNVERIFIED.name,
            version = "1.0-custom",
            keywords = "$conceptName,$topic,${discipline.label}".lowercase(Locale.ROOT)
        )
        dao.insertKnowledgeComponent(entity)
        firestoreSync?.let { sync ->
            enqueueSync {
                sync.saveCustomKnowledge(entity).onFailure { err ->
                    Log.w(REPO_TAG, "Failed to sync custom knowledge ${entity.id} to Firestore", err)
                }
            }
        }
        dao.insertAuditLog(
            AuditLogEntity(
                category = "KNOWLEDGE_GOVERNANCE",
                eventName = "Custom Knowledge Entry Added",
                verificationStatus = VerificationStatus.UNVERIFIED.name,
                detail = "Added '${entity.conceptName}' from student/course input marked UNVERIFIED."
            )
        )
        return entity
    }

    suspend fun extractAndSaveKnowledgeFromNotes(
        context: Context?,
        noteText: String,
        imageUriString: String?,
        selectedDiscipline: Discipline?,
        university: String?,
        faculty: String?,
        course: String,
        sourceReference: String
    ): Result<KnowledgeComponentEntity> {
        val label = sourceReference.ifBlank { "Student Lecture Note" }
        val result = aiGateway.extractKnowledgeFromNotes(
            context = context?.applicationContext,
            noteText = noteText,
            imageUriString = imageUriString,
            selectedDiscipline = selectedDiscipline,
            sourceLabel = label
        )
        if (!result.success) {
            return Result.failure(IllegalStateException(result.errorMessage ?: "Could not extract concept from note."))
        }
        val entity = persistSynthesizedKnowledge(
            result = result,
            provenanceType = "EXTRACTED_FROM_NOTE",
            university = university,
            faculty = faculty,
            course = course.ifBlank { "${result.discipline.label} Notes" },
            sourceReference = label
        )
        return Result.success(entity)
    }

    private suspend fun persistSynthesizedKnowledge(
        result: SynthesizedKnowledgeResult,
        provenanceType: String,
        university: String? = null,
        faculty: String? = null,
        course: String = "${result.discipline.label} Study",
        sourceReference: String = "Synthesized from study session"
    ): KnowledgeComponentEntity {
        val entity = KnowledgeComponentEntity(
            id = "kc_dyn_${UUID.randomUUID().toString().take(8)}",
            university = university?.takeIf { it.isNotBlank() },
            faculty = faculty?.takeIf { it.isNotBlank() },
            department = null,
            academicLevel = "Personal Study Base",
            course = course.ifBlank { "${result.discipline.label} Study" },
            discipline = result.discipline.label,
            topic = result.topic.ifBlank { "General" },
            subtopic = result.subtopic.ifBlank { "Core Concept" },
            conceptName = result.conceptName,
            definition = result.definition,
            conceptualExplanation = result.conceptualExplanation.ifBlank { result.definition },
            prerequisites = result.prerequisites.ifBlank { "Course fundamentals" },
            scientificPrinciples = result.conceptualExplanation.ifBlank { result.definition },
            formula = result.formula.ifBlank { "N/A" },
            symbolDefinitions = result.symbolDefinitions.ifBlank { "See problem context" },
            applicableConditions = result.applicableConditions.ifBlank { "Verify against course notes" },
            derivation = result.conceptualExplanation.ifBlank { result.definition },
            problemSolvingTechniques = result.problemSolvingTechniques.ifBlank { "Apply definition systematically." },
            workedExample = result.workedExample.ifBlank { "Practiced in Cogniva guided study." },
            commonMisconceptions = result.commonMisconceptions.ifBlank { "Double-check assumptions before substituting values." },
            typicalErrors = result.commonMisconceptions.ifBlank { "Check conditions first." },
            socraticQuestions = result.socraticQuestion.ifBlank { "How does ${result.conceptName} apply here?" },
            comprehensionCheckQuestion = result.comprehensionQuestion.ifBlank { "Explain when ${result.conceptName} applies." },
            comprehensionCheckKeyConcept = result.comprehensionKeyConcept.ifBlank { result.conceptName.lowercase(Locale.ROOT) },
            relatedComponentIds = "",
            sourceReference = sourceReference,
            provenanceType = provenanceType,
            verificationStatus = VerificationStatus.PENDING_REVIEW.name,
            version = "1.0-dynamic",
            keywords = result.keywords.ifBlank { "${result.conceptName},${result.topic}".lowercase(Locale.ROOT) }
        )
        dao.insertKnowledgeComponent(entity)
        firestoreSync?.let { sync ->
            enqueueSync {
                sync.saveCustomKnowledge(entity).onFailure { err ->
                    Log.w(REPO_TAG, "Failed to sync dynamic knowledge ${entity.id} to Firestore", err)
                }
            }
        }
        dao.insertAuditLog(
            AuditLogEntity(
                category = "KNOWLEDGE_BASE",
                eventName = "Dynamic Concept Saved",
                verificationStatus = VerificationStatus.VERIFIED.name,
                detail = "Saved '${entity.conceptName}' ($provenanceType) to user Knowledge Base."
            )
        )
        return entity
    }

    suspend fun deleteKnowledgeComponent(id: String) {
        dao.deleteKnowledgeComponent(id)
        firestoreSync?.let { sync ->
            enqueueSync {
                sync.deleteCustomKnowledge(id).onFailure { err ->
                    Log.w(REPO_TAG, "Failed to delete remote knowledge $id", err)
                }
            }
        }
    }

    suspend fun createSessionFromInput(
        context: Context? = null,
        problemText: String,
        attachment: AttachmentInfo?,
        selectedDiscipline: Discipline?,
        university: String?,
        faculty: String?,
        course: String?,
        preConfirmedAttachmentText: Boolean = false,
        preExtractedStatus: VerificationStatus? = null,
        studentAttemptText: String? = null,
        isCheckMyWork: Boolean = false
    ): TutoringSessionEntity {
        val extractionResult = if (preConfirmedAttachmentText || attachment == null) {
            null
        } else {
            aiGateway.extractAttachment(context, attachment)
        }
        val effectiveText = problemText.trim()
            .ifBlank { extractionResult?.extractedText?.trim().orEmpty() }
        val effectiveAttempt = studentAttemptText?.trim().orEmpty()
            .ifBlank { extractionResult?.detectedStudentAttempt?.trim().orEmpty() }
        val checkWorkActive = isCheckMyWork
        val matchedKc = if (effectiveText.isNotBlank()) {
            findBestKnowledgeMatch(effectiveText, selectedDiscipline)
        } else null

        val sessionId = "sess_${UUID.randomUUID().toString().take(10)}"
        val now = System.currentTimeMillis()

        val requiresConfirmation = effectiveText.isBlank() || (attachment != null && !preConfirmedAttachmentText)
        val initialState = if (requiresConfirmation) {
            SessionState.INPUT_VALIDATION
        } else {
            SessionState.PROBLEM_CONFIRMED
        }

        val plan = if (!requiresConfirmation && effectiveText.isNotBlank()) {
            if (checkWorkActive) {
                aiGateway.buildCheckWorkPlan(
                    problemText = effectiveText,
                    studentAttemptText = effectiveAttempt,
                    selectedDiscipline = selectedDiscipline,
                    matchedKnowledge = matchedKc
                )
            } else {
                aiGateway.buildGuidedProblemPlan(effectiveText, selectedDiscipline, matchedKc)
            }
        } else null

        val resolvedStatus = plan?.aiStatus?.name ?: aiGateway.capabilityStatus.name

        val session = TutoringSessionEntity(
            id = sessionId,
            title = plan?.title ?: attachment?.displayName ?: "New Problem Session",
            rawInputText = effectiveText,
            confirmedProblemText = if (requiresConfirmation) "" else effectiveText,
            givenSummary = plan?.givenSummary ?: "Awaiting problem confirmation.",
            requiredSummary = plan?.requiredSummary ?: "Awaiting problem confirmation.",
            missingInfoNotes = extractionResult?.detectedMissingOrAmbiguous
                ?: plan?.missingInfoNotes
                ?: "Please confirm the exact problem text.",
            attachmentUri = attachment?.uriString,
            attachmentFileName = attachment?.displayName,
            attachmentMimeType = attachment?.mimeType,
            attachmentPageCount = attachment?.pageCount ?: 0,
            discipline = plan?.detectedDiscipline?.label ?: selectedDiscipline?.label ?: Discipline.MATHEMATICS.label,
            university = university?.takeIf { it.isNotBlank() },
            faculty = faculty?.takeIf { it.isNotBlank() },
            course = course?.takeIf { it.isNotBlank() },
            topic = plan?.detectedTopic ?: "Pending Classification",
            subtopic = plan?.detectedSubtopic ?: "Pending Classification",
            activeKnowledgeComponentId = plan?.primaryKnowledgeComponentId ?: matchedKc?.id,
            sessionState = initialState.name,
            pausedFromState = null,
            pausedStepIndex = null,
            currentStepIndex = 0,
            totalSteps = plan?.steps?.size ?: 0,
            extractionStatus = preExtractedStatus?.name
                ?: extractionResult?.status?.name
                ?: VerificationStatus.VERIFIED.name,
            aiCapabilityStatus = resolvedStatus,
            independentCompleted = false,
            hintsUsedCount = 0,
            clarificationCount = 0,
            createdAt = now,
            updatedAt = now
        )

        dao.insertSession(session)
        var remoteSessionToCreate = session

        if (!requiresConfirmation && plan != null) {
            remoteSessionToCreate = persistPlanStepsAndTransitionSession(session, plan)
        }
        // Create the remote session document first in FIFO queue before dialogue turns arrive
        syncSessionRemote(remoteSessionToCreate, isNew = true)

        // Log AI capability notice transparently
        insertAndSyncDialogueTurn(
            DialogueTurnEntity(
                sessionId = sessionId,
                role = DialogueRole.SYSTEM_NOTICE.name,
                messageType = DialogueMessageType.SYSTEM_CAPABILITY_NOTICE.name,
                content = aiGateway.capabilityNotice,
                classification = null,
                stepIndex = null,
                knowledgeComponentId = null,
                verificationStatus = aiGateway.capabilityStatus.name,
                isSampleGuidance = false
            )
        )

        if (extractionResult != null) {
            insertAndSyncDialogueTurn(
                DialogueTurnEntity(
                    sessionId = sessionId,
                    role = DialogueRole.SYSTEM_NOTICE.name,
                    messageType = DialogueMessageType.SYSTEM_CAPABILITY_NOTICE.name,
                    content = extractionResult.message,
                    classification = null,
                    stepIndex = null,
                    knowledgeComponentId = null,
                    verificationStatus = extractionResult.status.name,
                    isSampleGuidance = false
                )
            )
        }

        if (effectiveText.isNotBlank()) {
            insertAndSyncDialogueTurn(
                DialogueTurnEntity(
                    sessionId = sessionId,
                    role = DialogueRole.STUDENT.name,
                    messageType = DialogueMessageType.PROBLEM_SUBMISSION.name,
                    content = effectiveText,
                    classification = null,
                    stepIndex = null,
                    knowledgeComponentId = null,
                    verificationStatus = VerificationStatus.VERIFIED.name,
                    isSampleGuidance = false
                )
            )
        }

        if (!requiresConfirmation && plan != null) {
            insertInitialPlanDialogue(
                session = remoteSessionToCreate,
                plan = plan,
                studentAttemptText = effectiveAttempt,
                matchedKc = matchedKc
            )
        }

        dao.insertAuditLog(
            AuditLogEntity(
                category = "SESSION_LIFECYCLE",
                eventName = if (checkWorkActive) "Check-Work Session Created ($initialState)" else "Session Created ($initialState)",
                verificationStatus = remoteSessionToCreate.aiCapabilityStatus,
                detail = "Session $sessionId initialized. Attachment=${attachment != null}, OCR=${remoteSessionToCreate.extractionStatus}, CheckWork=$checkWorkActive."
            )
        )

        return remoteSessionToCreate
    }

    suspend fun confirmProblemStatement(
        sessionId: String,
        confirmedText: String,
        discipline: Discipline,
        studentAttemptText: String? = null,
        isCheckMyWork: Boolean = false
    ) {
        val existing = dao.getSessionById(sessionId) ?: return
        if (existing.sessionState == SessionState.SESSION_COMPLETED.name) return
        val cleanText = confirmedText.trim()
        if (cleanText.isEmpty()) return

        val matchedKc = findBestKnowledgeMatch(cleanText, discipline)
        val cleanAttempt = studentAttemptText?.trim().orEmpty()
        val plan = if (isCheckMyWork) {
            aiGateway.buildCheckWorkPlan(cleanText, cleanAttempt, discipline, matchedKc)
        } else {
            aiGateway.buildGuidedProblemPlan(cleanText, discipline, matchedKc)
        }

        val updated = existing.copy(
            title = plan.title,
            confirmedProblemText = cleanText,
            rawInputText = existing.rawInputText.ifBlank { cleanText },
            givenSummary = plan.givenSummary,
            requiredSummary = plan.requiredSummary,
            missingInfoNotes = plan.missingInfoNotes,
            discipline = plan.detectedDiscipline.label,
            topic = plan.detectedTopic,
            subtopic = plan.detectedSubtopic,
            activeKnowledgeComponentId = plan.primaryKnowledgeComponentId,
            sessionState = SessionState.PROBLEM_CONFIRMED.name,
            aiCapabilityStatus = plan.aiStatus.name,
            totalSteps = plan.steps.size,
            currentStepIndex = 0,
            updatedAt = System.currentTimeMillis()
        )
        val transitioned = persistPlanStepsAndTransitionSession(updated, plan)
        syncSessionRemote(transitioned, isNew = false)

        insertAndSyncDialogueTurn(
            DialogueTurnEntity(
                sessionId = sessionId,
                role = DialogueRole.STUDENT.name,
                messageType = DialogueMessageType.PROBLEM_SUBMISSION.name,
                content = "Confirmed problem statement:\n$cleanText",
                classification = null,
                stepIndex = null,
                knowledgeComponentId = null,
                verificationStatus = VerificationStatus.VERIFIED.name,
                isSampleGuidance = false
            )
        )

        insertInitialPlanDialogue(
            session = transitioned,
            plan = plan,
            studentAttemptText = cleanAttempt,
            matchedKc = matchedKc
        )
    }

    suspend fun retrySessionPlan(sessionId: String) {
        val existing = dao.getSessionById(sessionId) ?: return
        if (existing.sessionState == SessionState.SESSION_COMPLETED.name) return
        val problemText = existing.confirmedProblemText.ifBlank { existing.rawInputText }.trim()
        if (problemText.isEmpty()) return

        val discipline = Discipline.entries.firstOrNull {
            it.label.equals(existing.discipline, ignoreCase = true)
        }
        val matchedKc = existing.activeKnowledgeComponentId?.let { dao.getKnowledgeComponentById(it) }
            ?: findBestKnowledgeMatch(problemText, discipline)

        val priorDialogue = dao.getDialogueForSession(sessionId)
        val attemptTurn = priorDialogue.firstOrNull {
            it.role == DialogueRole.STUDENT.name &&
                it.content.startsWith("Submitted attempt:")
        }
        val cleanAttempt = attemptTurn?.content
            ?.removePrefix("Submitted attempt:")
            ?.trim()
            .orEmpty()
        val isCheckWork = cleanAttempt.isNotEmpty() ||
            existing.title.contains("Work Check", ignoreCase = true)

        val plan = if (isCheckWork) {
            aiGateway.buildCheckWorkPlan(problemText, cleanAttempt, discipline, matchedKc)
        } else {
            aiGateway.buildGuidedProblemPlan(problemText, discipline, matchedKc)
        }

        dao.deleteStepsForSession(sessionId)
        dao.deleteFailedDialogueTurnsForSession(sessionId)

        val updated = existing.copy(
            title = plan.title,
            confirmedProblemText = problemText,
            givenSummary = plan.givenSummary,
            requiredSummary = plan.requiredSummary,
            missingInfoNotes = plan.missingInfoNotes,
            discipline = plan.detectedDiscipline.label,
            topic = plan.detectedTopic,
            subtopic = plan.detectedSubtopic,
            activeKnowledgeComponentId = plan.primaryKnowledgeComponentId ?: matchedKc?.id,
            sessionState = SessionState.PROBLEM_CONFIRMED.name,
            aiCapabilityStatus = plan.aiStatus.name,
            totalSteps = plan.steps.size,
            currentStepIndex = 0,
            updatedAt = System.currentTimeMillis()
        )
        val transitioned = persistPlanStepsAndTransitionSession(updated, plan)
        syncSessionRemote(transitioned, isNew = false)

        insertInitialPlanDialogue(
            session = transitioned,
            plan = plan,
            studentAttemptText = if (attemptTurn == null) cleanAttempt else "",
            matchedKc = matchedKc
        )
    }

    private suspend fun persistPlanStepsAndTransitionSession(
        session: TutoringSessionEntity,
        plan: com.example.domain.ai.GuidedProblemPlan
    ): TutoringSessionEntity {
        val preDone = if (plan.isCheckWorkMode && plan.aiStatus != VerificationStatus.FAILED) {
            plan.preCompletedStepCount.coerceIn(0, plan.steps.size)
        } else 0

        val stepEntities = plan.steps.map { bp ->
            val validatedFromWork = bp.stepIndex < preDone
            ProblemStepEntity(
                id = "${session.id}_step_${bp.stepIndex}",
                sessionId = session.id,
                stepIndex = bp.stepIndex,
                title = bp.title,
                promptQuestion = bp.promptQuestion,
                expectedKeywords = bp.expectedKeywords,
                expectedPrinciple = bp.expectedPrinciple,
                operationSummary = bp.operationSummary,
                hintLevel1 = bp.hintLevel1,
                hintLevel2 = bp.hintLevel2,
                hintLevel3 = bp.hintLevel3,
                hintLevel4 = bp.hintLevel4,
                fullExplanation = bp.fullExplanation,
                completed = validatedFromWork,
                completedIndependently = validatedFromWork,
                knowledgeComponentId = bp.knowledgeComponentId,
                verificationStatus = bp.verificationStatus.name,
                stepRole = bp.stepRole,
                objective = bp.objective,
                validityRationale = bp.validityRationale,
                prerequisiteStepIndices = bp.prerequisiteStepIndices,
                requiredOutputSummary = bp.requiredOutputSummary,
                keyFormulaLatex = bp.keyFormulaLatex
            )
        }
        dao.insertSteps(stepEntities)

        val allPreDone = preDone >= stepEntities.size && stepEntities.isNotEmpty()
        val nextActiveIdx = if (stepEntities.isEmpty()) 0 else preDone.coerceIn(0, stepEntities.lastIndex)
        val nextState = if (allPreDone) {
            SessionState.INDEPENDENT_CHECK
        } else {
            SessionState.WAITING_FOR_STUDENT
        }

        val transitioned = session.copy(
            sessionState = nextState.name,
            currentStepIndex = nextActiveIdx,
            totalSteps = stepEntities.size,
            updatedAt = System.currentTimeMillis()
        )
        dao.updateSession(transitioned)
        return transitioned
    }

    private suspend fun insertInitialPlanDialogue(
        session: TutoringSessionEntity,
        plan: com.example.domain.ai.GuidedProblemPlan,
        studentAttemptText: String,
        matchedKc: KnowledgeComponentEntity?
    ) {
        val steps = dao.getStepsForSession(session.id)
        val firstStep = steps.firstOrNull()
        if (firstStep != null && plan.aiStatus == VerificationStatus.FAILED) {
            insertAndSyncDialogueTurn(
                DialogueTurnEntity(
                    sessionId = session.id,
                    role = DialogueRole.TUTOR.name,
                    messageType = DialogueMessageType.SOCRATIC_PROMPT.name,
                    content = firstStep.promptQuestion,
                    classification = null,
                    stepIndex = 0,
                    knowledgeComponentId = firstStep.knowledgeComponentId,
                    verificationStatus = firstStep.verificationStatus,
                    isSampleGuidance = plan.isIllustrativeGuidance
                )
            )
            return
        }

        if (!plan.isCheckWorkMode) return

        val allPreDone = session.sessionState == SessionState.INDEPENDENT_CHECK.name
        val targetStepIndex = if (allPreDone) null else session.currentStepIndex
        val activeStep = steps.getOrNull(session.currentStepIndex)

        if (studentAttemptText.isNotBlank()) {
            insertAndSyncDialogueTurn(
                DialogueTurnEntity(
                    sessionId = session.id,
                    role = DialogueRole.STUDENT.name,
                    messageType = if (allPreDone) {
                        DialogueMessageType.INDEPENDENT_VERIFICATION.name
                    } else {
                        DialogueMessageType.STUDENT_ATTEMPT.name
                    },
                    content = "Submitted attempt:\n$studentAttemptText",
                    classification = null,
                    stepIndex = targetStepIndex,
                    knowledgeComponentId = activeStep?.knowledgeComponentId,
                    verificationStatus = VerificationStatus.VERIFIED.name,
                    isSampleGuidance = false
                )
            )
        }

        val diagnosticBody = plan.workDiagnosticSummary.orEmpty()
        if (allPreDone) {
            if (diagnosticBody.isNotBlank()) {
                insertAndSyncDialogueTurn(
                    DialogueTurnEntity(
                        sessionId = session.id,
                        role = DialogueRole.TUTOR.name,
                        messageType = DialogueMessageType.EVALUATION_FEEDBACK.name,
                        content = diagnosticBody,
                        classification = ResponseClassification.CORRECT.name,
                        stepIndex = targetStepIndex,
                        knowledgeComponentId = activeStep?.knowledgeComponentId,
                        verificationStatus = plan.aiStatus.name,
                        isSampleGuidance = plan.isIllustrativeGuidance
                    )
                )
            }
            val promptResult = aiGateway.generateIndependentVerificationPrompt(
                problemText = session.confirmedProblemText.ifBlank { session.rawInputText },
                completedSteps = steps,
                matchedKnowledge = matchedKc
            )
            insertAndSyncDialogueTurn(
                DialogueTurnEntity(
                    sessionId = session.id,
                    role = DialogueRole.TUTOR.name,
                    messageType = DialogueMessageType.INDEPENDENT_VERIFICATION.name,
                    content = promptResult.promptText,
                    classification = ResponseClassification.CORRECT.name,
                    stepIndex = null,
                    knowledgeComponentId = activeStep?.knowledgeComponentId,
                    verificationStatus = if (promptResult.verificationStatus == VerificationStatus.FAILED) {
                        VerificationStatus.FAILED.name
                    } else {
                        plan.aiStatus.name
                    },
                    isSampleGuidance = plan.isIllustrativeGuidance || promptResult.isSampleGuidance
                )
            )
        } else if (diagnosticBody.isNotBlank()) {
            val creditedPrefix = if (plan.preCompletedStepCount > 0) {
                "Validated Steps 1–${plan.preCompletedStepCount} from your working.\n\n"
            } else {
                ""
            }
            insertAndSyncDialogueTurn(
                DialogueTurnEntity(
                    sessionId = session.id,
                    role = DialogueRole.TUTOR.name,
                    messageType = DialogueMessageType.EVALUATION_FEEDBACK.name,
                    content = creditedPrefix + diagnosticBody,
                    classification = if (plan.diagnosedMisconception != null) {
                        ResponseClassification.INCORRECT.name
                    } else {
                        ResponseClassification.PARTIALLY_CORRECT.name
                    },
                    stepIndex = targetStepIndex,
                    knowledgeComponentId = activeStep?.knowledgeComponentId,
                    verificationStatus = plan.aiStatus.name,
                    isSampleGuidance = plan.isIllustrativeGuidance
                )
            )
        }

        if (!plan.diagnosedMisconception.isNullOrBlank()) {
            insertAndSyncLearningAttempt(
                LearningAttemptEntity(
                    sessionId = session.id,
                    knowledgeComponentId = activeStep?.knowledgeComponentId ?: matchedKc?.id ?: "kc_general",
                    conceptName = matchedKc?.conceptName ?: session.topic,
                    discipline = session.discipline,
                    topic = session.topic,
                    isEligibleIndependent = true,
                    isCorrect = false,
                    usedHint = false,
                    maxHintLevel = 0,
                    clarificationRequested = false,
                    misconceptionTag = plan.diagnosedMisconception
                )
            )
            recordUnifiedStruggle(
                conceptName = matchedKc?.conceptName ?: session.topic,
                discipline = session.discipline,
                topic = session.topic,
                source = StruggleSource.SOCRATIC_TUTORING,
                isCorrect = false,
                wasIndependent = true,
                misconception = plan.diagnosedMisconception,
                correctApproachExplanation = plan.steps.firstOrNull()?.promptQuestion,
                formulaNote = matchedKc?.formula
            )
        }
    }

    suspend fun submitStudentResponse(
        sessionId: String,
        responseText: String,
        isRetry: Boolean = false,
        fromChoiceSelection: Boolean = false
    ) {
        val session = dao.getSessionById(sessionId) ?: return
        if (session.sessionState == SessionState.SESSION_COMPLETED.name) return
        val trimmed = responseText.trim()
        if (trimmed.isEmpty()) return
        dao.deleteFailedDialogueTurnsForSession(sessionId)

        // Detect natural-language "Why did we do that?" questions automatically!
        val lower = trimmed.lowercase(Locale.ROOT)
        val isClarificationQuestion = listOf(
            "why did we", "why do we", "where did", "why is the",
            "why use", "explain why", "don't understand why", "why did you"
        ).any { lower.contains(it) }

        if (!isRetry && isClarificationQuestion &&
            session.sessionState != SessionState.CLARIFICATION_REQUESTED.name &&
            session.sessionState != SessionState.INDEPENDENT_CHECK.name &&
            session.sessionState != SessionState.SESSION_COMPLETED.name
        ) {
            requestClarification(sessionId, trimmed)
            return
        }

        // If currently resolving a "Why did we do that?" comprehension check:
        if (session.sessionState == SessionState.CLARIFICATION_REQUESTED.name) {
            handleClarificationComprehensionResponse(session, trimmed, isRetry = isRetry)
            return
        }

        // If currently in Stage 6 Independent Check:
        if (session.sessionState == SessionState.INDEPENDENT_CHECK.name) {
            handleIndependentCheckResponse(session, trimmed, isRetry = isRetry)
            return
        }

        val steps = dao.getStepsForSession(sessionId)
        val currentStep = steps.getOrNull(session.currentStepIndex) ?: return

        val existingDialogue = dao.getDialogueForSession(sessionId)
            .filter { it.role != DialogueRole.SYSTEM_NOTICE.name }
        val alreadyHasPreservedTurn = isRetry && existingDialogue.lastOrNull()?.let { last ->
            last.role == DialogueRole.STUDENT.name &&
                last.stepIndex == currentStep.stepIndex &&
                last.content.trim() == trimmed
        } == true

        val recentDialogue = (if (alreadyHasPreservedTurn) existingDialogue.dropLast(1) else existingDialogue)
            .takeLast(6)
            .map { "${it.role}: ${it.content}" }

        if (!alreadyHasPreservedTurn) {
            insertAndSyncDialogueTurn(
                DialogueTurnEntity(
                    sessionId = sessionId,
                    role = DialogueRole.STUDENT.name,
                    messageType = DialogueMessageType.STUDENT_ATTEMPT.name,
                    content = trimmed,
                    classification = null,
                    stepIndex = currentStep.stepIndex,
                    knowledgeComponentId = currentStep.knowledgeComponentId,
                    verificationStatus = VerificationStatus.VERIFIED.name,
                    isSampleGuidance = false
                )
            )
        }

        val matchedKc = currentStep.knowledgeComponentId?.let { dao.getKnowledgeComponentById(it) }
        val unsatisfiedPrerequisites = TutoringFlowSupport.resolveUnsatisfiedPrerequisites(currentStep, steps)
        val eval = aiGateway.evaluateStudentReasoning(
            step = currentStep,
            studentResponse = trimmed,
            problemText = session.confirmedProblemText.ifBlank { session.rawInputText },
            matchedKnowledge = matchedKc,
            recentDialogue = recentDialogue,
            unsatisfiedPrerequisites = unsatisfiedPrerequisites
        )

        val progression = TutoringFlowSupport.reconcileEvaluationProgression(eval)
        if (progression.reconciliationNote != null) {
            Log.w(REPO_TAG, "Progression safeguard triggered for $sessionId step ${currentStep.stepIndex}: ${progression.reconciliationNote}")
            dao.insertAuditLog(
                AuditLogEntity(
                    category = "PROGRESSION_SAFEGUARD",
                    eventName = "Evaluation Progression Reconciled",
                    verificationStatus = eval.verificationStatus.name,
                    detail = progression.reconciliationNote
                )
            )
        }

        val existingStepAssistance = AssistanceType.fromStored(currentStep.assistanceType)
        val stepAssistance = TutoringFlowSupport.resolveAttemptAssistanceType(
            hintsUsedForStep = currentStep.hintsUsedForStep,
            existingStepAssistance = existingStepAssistance,
            usedChoiceScaffold = fromChoiceSelection
        )
        val updatedStepForAssistance = if (stepAssistance != existingStepAssistance) {
            currentStep.copy(assistanceType = stepAssistance.name).also { dao.updateStep(it) }
        } else {
            currentStep
        }

        // Record genuine LearningAttemptEntity if it was a meaningful attempt
        if (progression.classification != ResponseClassification.NO_MEANINGFUL_ATTEMPT &&
            progression.classification != ResponseClassification.UNCLEAR
        ) {
            val isIndependent = stepAssistance == AssistanceType.NONE
            val usedHint = updatedStepForAssistance.hintsUsedForStep > 0 ||
                stepAssistance == AssistanceType.HINT ||
                stepAssistance == AssistanceType.REVEALED
            val usedClarification = stepAssistance == AssistanceType.CLARIFICATION
            val isCorrectOutcome = progression.classification == ResponseClassification.CORRECT
            val resolvedConcept = matchedKc?.conceptName ?: session.topic
            insertAndSyncLearningAttempt(
                LearningAttemptEntity(
                    sessionId = sessionId,
                    knowledgeComponentId = updatedStepForAssistance.knowledgeComponentId ?: "kc_general",
                    conceptName = resolvedConcept,
                    discipline = session.discipline,
                    topic = session.topic,
                    isEligibleIndependent = isIndependent,
                    isCorrect = isCorrectOutcome,
                    usedHint = usedHint,
                    maxHintLevel = updatedStepForAssistance.hintsUsedForStep,
                    clarificationRequested = usedClarification,
                    misconceptionTag = eval.diagnosedMisconception,
                    assistanceType = stepAssistance.name
                )
            )
            recordUnifiedStruggle(
                conceptName = resolvedConcept,
                discipline = session.discipline,
                topic = session.topic,
                source = StruggleSource.SOCRATIC_TUTORING,
                isCorrect = isCorrectOutcome,
                wasIndependent = isIndependent,
                misconception = eval.diagnosedMisconception,
                methodCorrect = eval.methodCorrect,
                calculationCorrect = eval.calculationCorrect,
                unitCorrect = eval.unitCorrect,
                missingInformation = eval.missingInformation,
                usedHintOrClarification = usedHint || usedClarification,
                correctApproachExplanation = eval.feedbackText,
                formulaNote = matchedKc?.formula
            )
        }

        if (progression.shouldAdvanceStep) {
            val completedStep = updatedStepForAssistance.copy(
                completed = true,
                completedIndependently = stepAssistance == AssistanceType.NONE,
                assistanceType = stepAssistance.name
            )
            dao.updateStep(completedStep)

            val nextIndex = currentStep.stepIndex + 1
            val nextStep = steps.getOrNull(nextIndex)

            if (nextStep != null) {
                val updated = session.copy(
                    currentStepIndex = nextIndex,
                    sessionState = SessionState.WAITING_FOR_STUDENT.name,
                    updatedAt = System.currentTimeMillis()
                )
                dao.updateSession(updated)
                syncSessionRemote(updated)
                val cleanFeedback = TutoringFlowSupport.stripTrailingQuestionWhenAdvancing(eval.feedbackText)
                insertAndSyncDialogueTurn(
                    DialogueTurnEntity(
                        sessionId = sessionId,
                        role = DialogueRole.TUTOR.name,
                        messageType = DialogueMessageType.EVALUATION_FEEDBACK.name,
                        content = cleanFeedback,
                        classification = progression.classification.name,
                        stepIndex = currentStep.stepIndex,
                        knowledgeComponentId = currentStep.knowledgeComponentId,
                        verificationStatus = eval.verificationStatus.name,
                        isSampleGuidance = eval.isSampleGuidance
                    )
                )
            } else {
                // Record the final step's own evaluation inside that step card
                val cleanFeedback = TutoringFlowSupport.stripTrailingQuestionWhenAdvancing(eval.feedbackText)
                if (cleanFeedback.isNotBlank()) {
                    insertAndSyncDialogueTurn(
                        DialogueTurnEntity(
                            sessionId = sessionId,
                            role = DialogueRole.TUTOR.name,
                            messageType = DialogueMessageType.EVALUATION_FEEDBACK.name,
                            content = cleanFeedback,
                            classification = progression.classification.name,
                            stepIndex = currentStep.stepIndex,
                            knowledgeComponentId = currentStep.knowledgeComponentId,
                            verificationStatus = eval.verificationStatus.name,
                            isSampleGuidance = eval.isSampleGuidance
                        )
                    )
                }
                // Transition to context-driven Final Verification
                val updated = session.copy(
                    sessionState = SessionState.INDEPENDENT_CHECK.name,
                    updatedAt = System.currentTimeMillis()
                )
                dao.updateSession(updated)
                syncSessionRemote(updated)
                val updatedSteps = steps.map { if (it.id == completedStep.id) completedStep else it }
                val promptResult = aiGateway.generateIndependentVerificationPrompt(
                    problemText = session.confirmedProblemText.ifBlank { session.rawInputText },
                    completedSteps = updatedSteps,
                    matchedKnowledge = matchedKc
                )
                insertAndSyncDialogueTurn(
                    DialogueTurnEntity(
                        sessionId = sessionId,
                        role = DialogueRole.TUTOR.name,
                        messageType = DialogueMessageType.INDEPENDENT_VERIFICATION.name,
                        content = promptResult.promptText,
                        classification = progression.classification.name,
                        stepIndex = null,
                        knowledgeComponentId = currentStep.knowledgeComponentId,
                        verificationStatus = if (promptResult.verificationStatus == VerificationStatus.FAILED) {
                            VerificationStatus.FAILED.name
                        } else {
                            eval.verificationStatus.name
                        },
                        isSampleGuidance = eval.isSampleGuidance || promptResult.isSampleGuidance
                    )
                )
            }
        } else {
            val nextState = if (progression.classification == ResponseClassification.INCORRECT) {
                SessionState.ERROR_DIAGNOSIS
            } else {
                SessionState.WAITING_FOR_STUDENT
            }
            val updated = session.copy(
                sessionState = nextState.name,
                updatedAt = System.currentTimeMillis()
            )
            dao.updateSession(updated)
            syncSessionRemote(updated)
            insertAndSyncDialogueTurn(
                DialogueTurnEntity(
                    sessionId = sessionId,
                    role = DialogueRole.TUTOR.name,
                    messageType = DialogueMessageType.EVALUATION_FEEDBACK.name,
                    content = eval.feedbackText,
                    classification = progression.classification.name,
                    stepIndex = currentStep.stepIndex,
                    knowledgeComponentId = currentStep.knowledgeComponentId,
                    verificationStatus = eval.verificationStatus.name,
                    isSampleGuidance = eval.isSampleGuidance
                )
            )
        }
    }

    suspend fun requestClarification(sessionId: String, questionText: String) {
        val session = dao.getSessionById(sessionId) ?: return
        if (session.sessionState == SessionState.SESSION_COMPLETED.name) return
        val steps = dao.getStepsForSession(sessionId)
        val pausedStep = steps.getOrNull(session.currentStepIndex) ?: return

        val question = questionText.trim().ifBlank {
            "Why did we perform this operation (${pausedStep.operationSummary})?"
        }

        insertAndSyncDialogueTurn(
            DialogueTurnEntity(
                sessionId = sessionId,
                role = DialogueRole.STUDENT.name,
                messageType = DialogueMessageType.CLARIFICATION_QUESTION.name,
                content = question,
                classification = null,
                stepIndex = pausedStep.stepIndex,
                knowledgeComponentId = pausedStep.knowledgeComponentId,
                verificationStatus = VerificationStatus.VERIFIED.name,
                isSampleGuidance = false
            )
        )

        val kc = pausedStep.knowledgeComponentId?.let { dao.getKnowledgeComponentById(it) }
            ?: findBestKnowledgeMatch(question)

        val clarification = aiGateway.generateClarification(question, pausedStep, kc)

        dao.insertClarificationEvent(
            ClarificationEventEntity(
                sessionId = sessionId,
                pausedStepIndex = pausedStep.stepIndex,
                studentQuestion = question,
                knowledgeComponentId = clarification.knowledgeComponentId,
                explanationText = clarification.explanationText,
                comprehensionQuestion = clarification.comprehensionQuestion
            )
        )

        val updatedStepAssistance = AssistanceType.highest(
            AssistanceType.fromStored(pausedStep.assistanceType),
            AssistanceType.CLARIFICATION
        )
        dao.updateStep(pausedStep.copy(assistanceType = updatedStepAssistance.name))

        val updatedSession = session.copy(
            pausedFromState = session.sessionState,
            pausedStepIndex = pausedStep.stepIndex,
            sessionState = SessionState.CLARIFICATION_REQUESTED.name,
            clarificationCount = session.clarificationCount + 1,
            updatedAt = System.currentTimeMillis()
        )
        dao.updateSession(updatedSession)
        syncSessionRemote(updatedSession)

        insertAndSyncDialogueTurn(
            DialogueTurnEntity(
                sessionId = sessionId,
                role = DialogueRole.TUTOR.name,
                messageType = DialogueMessageType.CLARIFICATION_EXPLANATION.name,
                content = "${clarification.explanationText}\n\n" +
                    "Let's check your understanding before returning to Step ${pausedStep.stepIndex + 1}:\n" +
                    clarification.comprehensionQuestion,
                classification = null,
                stepIndex = pausedStep.stepIndex,
                knowledgeComponentId = clarification.knowledgeComponentId,
                verificationStatus = clarification.verificationStatus.name,
                isSampleGuidance = clarification.isSampleGuidance
            )
        )

        dao.insertAuditLog(
            AuditLogEntity(
                category = "CLARIFICATION",
                eventName = "Why Did We Do That? Triggered",
                verificationStatus = clarification.verificationStatus.name,
                detail = "Paused step ${pausedStep.stepIndex + 1} in $sessionId; KC=${clarification.knowledgeComponentId ?: "none"}."
            )
        )
    }

    private suspend fun handleClarificationComprehensionResponse(
        session: TutoringSessionEntity,
        responseText: String,
        isRetry: Boolean = false
    ) {
        val targetStepIndex = session.pausedStepIndex ?: session.currentStepIndex
        val lastNonNotice = dao.getDialogueForSession(session.id)
            .lastOrNull { it.role != DialogueRole.SYSTEM_NOTICE.name }
        val alreadyPreserved = isRetry && lastNonNotice?.let {
            it.role == DialogueRole.STUDENT.name &&
                it.stepIndex == targetStepIndex &&
                it.content.trim() == responseText
        } == true

        if (!alreadyPreserved) {
            insertAndSyncDialogueTurn(
                DialogueTurnEntity(
                    sessionId = session.id,
                    role = DialogueRole.STUDENT.name,
                    messageType = DialogueMessageType.STUDENT_ATTEMPT.name,
                    content = responseText,
                    classification = null,
                    stepIndex = targetStepIndex,
                    knowledgeComponentId = session.activeKnowledgeComponentId,
                    verificationStatus = VerificationStatus.VERIFIED.name,
                    isSampleGuidance = false
                )
            )
        }

        val openClarification = dao.getOpenClarification(session.id)
        val kc = openClarification?.knowledgeComponentId?.let { dao.getKnowledgeComponentById(it) }
        val resumedStepIdx = session.pausedStepIndex ?: session.currentStepIndex
        val steps = dao.getStepsForSession(session.id)
        val resumedStep = steps.getOrNull(resumedStepIdx)

        val checkEval = aiGateway.evaluateClarificationCheck(
            studentQuestion = openClarification?.studentQuestion.orEmpty(),
            explanationGiven = openClarification?.explanationText.orEmpty(),
            comprehensionQuestion = openClarification?.comprehensionQuestion.orEmpty(),
            studentAnswer = responseText,
            pausedStep = resumedStep,
            matchedKnowledge = kc
        )

        if (checkEval.verificationStatus == VerificationStatus.FAILED) {
            insertAndSyncDialogueTurn(
                DialogueTurnEntity(
                    sessionId = session.id,
                    role = DialogueRole.TUTOR.name,
                    messageType = DialogueMessageType.CLARIFICATION_EXPLANATION.name,
                    content = checkEval.feedbackText,
                    classification = ResponseClassification.UNCLEAR.name,
                    stepIndex = resumedStepIdx,
                    knowledgeComponentId = resumedStep?.knowledgeComponentId,
                    verificationStatus = VerificationStatus.FAILED.name,
                    isSampleGuidance = false
                )
            )
            return
        }

        if (openClarification != null) {
            dao.updateClarificationEvent(
                openClarification.copy(
                    comprehensionPassed = checkEval.passed,
                    resolved = true
                )
            )
        }

        val updatedSession = session.copy(
            sessionState = SessionState.WAITING_FOR_STUDENT.name,
            pausedFromState = null,
            pausedStepIndex = null,
            currentStepIndex = resumedStepIdx,
            updatedAt = System.currentTimeMillis()
        )
        dao.updateSession(updatedSession)
        syncSessionRemote(updatedSession)

        val resumeMsg = buildString {
            append(checkEval.feedbackText)
            if (resumedStep != null) {
                append("\n\nReturning to Step ${resumedStepIdx + 1} (${resumedStep.title}):\n")
                append(resumedStep.promptQuestion)
            }
        }

        insertAndSyncDialogueTurn(
            DialogueTurnEntity(
                sessionId = session.id,
                role = DialogueRole.TUTOR.name,
                messageType = DialogueMessageType.SOCRATIC_PROMPT.name,
                content = resumeMsg,
                classification = if (checkEval.passed) ResponseClassification.CORRECT.name else ResponseClassification.PARTIALLY_CORRECT.name,
                stepIndex = resumedStepIdx,
                knowledgeComponentId = resumedStep?.knowledgeComponentId,
                verificationStatus = checkEval.verificationStatus.name,
                isSampleGuidance = checkEval.isSampleGuidance
            )
        )
    }

    private suspend fun handleIndependentCheckResponse(
        session: TutoringSessionEntity,
        responseText: String,
        isRetry: Boolean = false
    ) {
        val allTurns = dao.getDialogueForSession(session.id)
        val lastVerificationQuestion = allTurns
            .lastOrNull {
                it.role == DialogueRole.TUTOR.name &&
                    it.messageType == DialogueMessageType.INDEPENDENT_VERIFICATION.name
            }?.content.orEmpty()

        val lastNonNotice = allTurns.lastOrNull { it.role != DialogueRole.SYSTEM_NOTICE.name }
        val alreadyPreserved = isRetry && lastNonNotice?.let {
            it.role == DialogueRole.STUDENT.name &&
                it.messageType == DialogueMessageType.INDEPENDENT_VERIFICATION.name &&
                it.content.trim() == responseText
        } == true

        if (!alreadyPreserved) {
            insertAndSyncDialogueTurn(
                DialogueTurnEntity(
                    sessionId = session.id,
                    role = DialogueRole.STUDENT.name,
                    messageType = DialogueMessageType.INDEPENDENT_VERIFICATION.name,
                    content = responseText,
                    classification = null,
                    stepIndex = null,
                    knowledgeComponentId = session.activeKnowledgeComponentId,
                    verificationStatus = VerificationStatus.VERIFIED.name,
                    isSampleGuidance = false
                )
            )
        }

        val steps = dao.getStepsForSession(session.id)
        val kc = session.activeKnowledgeComponentId?.let { dao.getKnowledgeComponentById(it) }
        val checkEval = aiGateway.evaluateIndependentExplanation(
            problemText = session.confirmedProblemText.ifBlank { session.rawInputText },
            verificationQuestion = lastVerificationQuestion,
            studentExplanation = responseText,
            steps = steps,
            matchedKnowledge = kc
        )

        if (!checkEval.passed) {
            insertAndSyncDialogueTurn(
                DialogueTurnEntity(
                    sessionId = session.id,
                    role = DialogueRole.TUTOR.name,
                    messageType = DialogueMessageType.INDEPENDENT_VERIFICATION.name,
                    content = checkEval.feedbackText,
                    classification = ResponseClassification.PARTIALLY_CORRECT.name,
                    stepIndex = null,
                    knowledgeComponentId = session.activeKnowledgeComponentId,
                    verificationStatus = checkEval.verificationStatus.name,
                    isSampleGuidance = checkEval.isSampleGuidance
                )
            )
            return
        }

        val dominantAssistance = TutoringFlowSupport.dominantSessionAssistanceType(steps, session)
        val allIndependent = dominantAssistance == AssistanceType.NONE

        val updatedSession = session.copy(
            sessionState = SessionState.SESSION_COMPLETED.name,
            independentCompleted = allIndependent,
            updatedAt = System.currentTimeMillis()
        )
        dao.updateSession(updatedSession)
        syncSessionRemote(updatedSession)

        // Automatically mark matching enrolled course skill as Mastered upon successful completion
        val repo = courseRepository
        if (repo != null && !session.course.isNullOrBlank()) {
            val enrolledCourses = repo.getAllCourses()
            val matchingCourse = enrolledCourses.firstOrNull {
                it.courseTitle.equals(session.course, ignoreCase = true) || it.id == session.course
            }
            if (matchingCourse != null) {
                val candidateText = "${session.title} ${session.confirmedProblemText} ${session.rawInputText} ${session.topic}"
                val matchingSkill = TutoringFlowSupport.findMatchingCourseSkill(matchingCourse, candidateText)
                    ?: (kc?.let { TutoringFlowSupport.findMatchingCourseSkill(matchingCourse, it.conceptName) })
                if (matchingSkill != null && matchingSkill.id !in matchingCourse.masteredSkillIds) {
                    repo.setSkillMastered(matchingCourse.id, matchingSkill.id, isMastered = true)
                }
            }
        }

        // Dynamically distill a study note into Knowledge Base if live AI is active and no near-match exists
        var resolvedKcId = session.activeKnowledgeComponentId
        var resolvedConceptName = kc?.conceptName ?: session.topic
        if (aiGateway.liveAiAvailable && kc == null) {
            val disc = Discipline.entries.firstOrNull {
                it.label.equals(session.discipline, ignoreCase = true)
            } ?: Discipline.MATHEMATICS
            val synthesized = aiGateway.extractKnowledgeFromSession(
                problemText = session.confirmedProblemText.ifBlank { session.rawInputText },
                discipline = disc,
                topic = session.topic,
                steps = steps
            )
            if (synthesized.success) {
                val savedKc = persistSynthesizedKnowledge(
                    result = synthesized,
                    provenanceType = "LEARNED_IN_SESSION",
                    university = session.university,
                    faculty = session.faculty,
                    course = session.course ?: "${disc.label} Guided Study",
                    sourceReference = "Distilled from session: ${session.title}"
                )
                resolvedKcId = savedKc.id
                resolvedConceptName = savedKc.conceptName
                val linkedSession = updatedSession.copy(activeKnowledgeComponentId = savedKc.id)
                dao.updateSession(linkedSession)
                syncSessionRemote(linkedSession)
            }
        }

        val maxStepHintLevel = steps.maxOfOrNull { it.hintsUsedForStep } ?: 0
        insertAndSyncLearningAttempt(
            LearningAttemptEntity(
                sessionId = session.id,
                knowledgeComponentId = resolvedKcId ?: "kc_general",
                conceptName = resolvedConceptName,
                discipline = session.discipline,
                topic = session.topic,
                isEligibleIndependent = allIndependent,
                isCorrect = true,
                usedHint = dominantAssistance == AssistanceType.HINT || dominantAssistance == AssistanceType.REVEALED,
                maxHintLevel = maxStepHintLevel,
                clarificationRequested = session.clarificationCount > 0 || dominantAssistance == AssistanceType.CLARIFICATION,
                misconceptionTag = null,
                assistanceType = dominantAssistance.name
            )
        )
        recordUnifiedStruggle(
            conceptName = resolvedConceptName,
            discipline = session.discipline,
            topic = session.topic,
            source = StruggleSource.SOCRATIC_TUTORING,
            isCorrect = true,
            wasIndependent = allIndependent,
            usedHintOrClarification = !allIndependent
        )

        val completionLabel = if (allIndependent) {
            "Completed Independently"
        } else {
            "Completed with Guided Support (${dominantAssistance.label})"
        }

        insertAndSyncDialogueTurn(
            DialogueTurnEntity(
                sessionId = session.id,
                role = DialogueRole.TUTOR.name,
                messageType = DialogueMessageType.INDEPENDENT_VERIFICATION.name,
                content = "${checkEval.feedbackText}\n\nSession Complete · $completionLabel",
                classification = ResponseClassification.CORRECT.name,
                stepIndex = null,
                knowledgeComponentId = resolvedKcId,
                verificationStatus = checkEval.verificationStatus.name,
                isSampleGuidance = checkEval.isSampleGuidance
            )
        )
    }

    suspend fun requestNextHint(sessionId: String) {
        val session = dao.getSessionById(sessionId) ?: return
        if (session.sessionState == SessionState.SESSION_COMPLETED.name ||
            session.sessionState == SessionState.INPUT_VALIDATION.name
        ) return

        val steps = dao.getStepsForSession(sessionId)
        val currentStep = steps.getOrNull(session.currentStepIndex) ?: return

        val nextLevelNum = (currentStep.hintsUsedForStep + 1).coerceAtMost(5)
        val hintLevel = HintLevel.entries.first { it.level == nextLevelNum }

        val hintText = when (hintLevel) {
            HintLevel.LEVEL_1_CONCEPT -> currentStep.hintLevel1
            HintLevel.LEVEL_2_PRINCIPLE -> currentStep.hintLevel2
            HintLevel.LEVEL_3_APPLICATION -> currentStep.hintLevel3
            HintLevel.LEVEL_4_OPERATION -> currentStep.hintLevel4
            HintLevel.FULL_EXPLANATION -> currentStep.fullExplanation
        }

        val updatedStepAssistance = AssistanceType.highest(
            AssistanceType.fromStored(currentStep.assistanceType),
            if (nextLevelNum >= 5) AssistanceType.REVEALED else AssistanceType.HINT
        )
        dao.updateStep(
            currentStep.copy(
                hintsUsedForStep = nextLevelNum,
                assistanceType = updatedStepAssistance.name
            )
        )
        val updatedSession = session.copy(
            sessionState = SessionState.HINT_PROVIDED.name,
            hintsUsedCount = session.hintsUsedCount + 1,
            updatedAt = System.currentTimeMillis()
        )
        dao.updateSession(updatedSession)
        syncSessionRemote(updatedSession)

        dao.insertHintEvent(
            HintEventEntity(
                sessionId = sessionId,
                stepIndex = currentStep.stepIndex,
                hintLevel = hintLevel.level,
                hintText = hintText,
                knowledgeComponentId = currentStep.knowledgeComponentId
            )
        )

        insertAndSyncDialogueTurn(
            DialogueTurnEntity(
                sessionId = sessionId,
                role = DialogueRole.TUTOR.name,
                messageType = DialogueMessageType.HINT.name,
                content = "${hintLevel.label}\n$hintText\n\n" +
                    "(Note: Hint usage is tracked separately so assisted steps are never counted as independent mastery.)",
                classification = null,
                stepIndex = currentStep.stepIndex,
                knowledgeComponentId = currentStep.knowledgeComponentId,
                verificationStatus = currentStep.verificationStatus,
                isSampleGuidance = false
            )
        )
    }

    suspend fun generateChoicesForCurrentStep(sessionId: String): StepChoicesResult? {
        val session = dao.getSessionById(sessionId) ?: return null
        if (session.sessionState == SessionState.SESSION_COMPLETED.name ||
            session.sessionState == SessionState.INPUT_VALIDATION.name ||
            session.sessionState == SessionState.INDEPENDENT_CHECK.name
        ) return null

        val steps = dao.getStepsForSession(sessionId)
        val currentStep = steps.getOrNull(session.currentStepIndex) ?: return null
        val matchedKc = currentStep.knowledgeComponentId?.let { dao.getKnowledgeComponentById(it) }
        val recentDialogue = dao.getDialogueForSession(sessionId)
            .filter { it.role != DialogueRole.SYSTEM_NOTICE.name }
            .takeLast(4)
            .map { "${it.role}: ${it.content}" }

        val choices = aiGateway.generateStepChoices(
            problemText = session.confirmedProblemText.ifBlank { session.rawInputText },
            currentStep = currentStep,
            matchedKnowledge = matchedKc,
            recentDialogue = recentDialogue
        )
        if (choices.options.isNotEmpty()) {
            val updatedAssistance = AssistanceType.highest(
                AssistanceType.fromStored(currentStep.assistanceType),
                AssistanceType.CHOICE_SCAFFOLD
            )
            if (updatedAssistance.name != currentStep.assistanceType) {
                dao.updateStep(currentStep.copy(assistanceType = updatedAssistance.name))
            }
        }
        return choices
    }

    suspend fun setTutoringMode(sessionId: String, mode: TutoringMode) {
        val session = dao.getSessionById(sessionId) ?: return
        if (!TutoringFlowSupport.canSwitchTutoringMode(session)) return
        if (session.tutoringMode == mode.name) return
        val updated = session.copy(
            tutoringMode = mode.name,
            updatedAt = System.currentTimeMillis()
        )
        dao.updateSession(updated)
        if (mode == TutoringMode.WORKED_SOLUTION) {
            val steps = dao.getStepsForSession(sessionId)
            val activeStep = steps.getOrNull(session.currentStepIndex)
            if (activeStep != null && !activeStep.completed) {
                val upgradedAssistance = AssistanceType.highest(
                    AssistanceType.fromStored(activeStep.assistanceType),
                    AssistanceType.REVEALED
                )
                if (upgradedAssistance.name != activeStep.assistanceType || activeStep.completedIndependently) {
                    dao.updateStep(
                        activeStep.copy(
                            assistanceType = upgradedAssistance.name,
                            completedIndependently = false
                        )
                    )
                }
            }
        }
        syncSessionRemote(updated)
        dao.insertAuditLog(
            AuditLogEntity(
                category = "TUTORING_MODE",
                eventName = "Tutoring Mode Changed",
                verificationStatus = VerificationStatus.VERIFIED.name,
                detail = "Session $sessionId switched to ${mode.label}."
            )
        )
    }

    suspend fun revealCurrentStep(sessionId: String) {
        performAssistedStepReveal(sessionId = sessionId, misconceptionTag = "Step revealed")
    }

    suspend fun revealNextWorkedStep(sessionId: String) {
        performAssistedStepReveal(sessionId = sessionId, misconceptionTag = "Worked step revealed")
    }

    private suspend fun performAssistedStepReveal(sessionId: String, misconceptionTag: String) {
        val session = dao.getSessionById(sessionId) ?: return
        if (session.sessionState == SessionState.SESSION_COMPLETED.name ||
            session.sessionState == SessionState.INPUT_VALIDATION.name ||
            session.sessionState == SessionState.INDEPENDENT_CHECK.name
        ) return

        val steps = dao.getStepsForSession(sessionId)
        val currentStep = steps.getOrNull(session.currentStepIndex) ?: return
        val matchedKc = currentStep.knowledgeComponentId?.let { dao.getKnowledgeComponentById(it) }
        val formattedReveal = TutoringFlowSupport.formatRevealedStepContent(currentStep)

        dao.updateStep(
            currentStep.copy(
                completed = true,
                completedIndependently = false,
                hintsUsedForStep = 5,
                assistanceType = AssistanceType.REVEALED.name
            )
        )

        dao.insertHintEvent(
            HintEventEntity(
                sessionId = sessionId,
                stepIndex = currentStep.stepIndex,
                hintLevel = HintLevel.FULL_EXPLANATION.level,
                hintText = formattedReveal,
                knowledgeComponentId = currentStep.knowledgeComponentId
            )
        )

        val resolvedRevealConcept = matchedKc?.conceptName ?: session.topic
        insertAndSyncLearningAttempt(
            LearningAttemptEntity(
                sessionId = sessionId,
                knowledgeComponentId = currentStep.knowledgeComponentId ?: "kc_general",
                conceptName = resolvedRevealConcept,
                discipline = session.discipline,
                topic = session.topic,
                isEligibleIndependent = false,
                isCorrect = false,
                usedHint = true,
                maxHintLevel = HintLevel.FULL_EXPLANATION.level,
                clarificationRequested = false,
                misconceptionTag = misconceptionTag,
                assistanceType = AssistanceType.REVEALED.name
            )
        )
        recordUnifiedStruggle(
            conceptName = resolvedRevealConcept,
            discipline = session.discipline,
            topic = session.topic,
            source = StruggleSource.SOCRATIC_TUTORING,
            isCorrect = false,
            wasIndependent = false,
            misconception = misconceptionTag,
            usedHintOrClarification = true,
            correctApproachExplanation = formattedReveal,
            formulaNote = matchedKc?.formula
        )

        insertAndSyncDialogueTurn(
            DialogueTurnEntity(
                sessionId = sessionId,
                role = DialogueRole.TUTOR.name,
                messageType = DialogueMessageType.HINT.name,
                content = formattedReveal,
                classification = null,
                stepIndex = currentStep.stepIndex,
                knowledgeComponentId = currentStep.knowledgeComponentId,
                verificationStatus = currentStep.verificationStatus,
                isSampleGuidance = false
            )
        )

        val nextIndex = currentStep.stepIndex + 1
        val nextStep = steps.getOrNull(nextIndex)
        if (nextStep != null) {
            val updated = session.copy(
                currentStepIndex = nextIndex,
                sessionState = SessionState.WAITING_FOR_STUDENT.name,
                hintsUsedCount = session.hintsUsedCount + 1,
                pausedFromState = null,
                pausedStepIndex = null,
                updatedAt = System.currentTimeMillis()
            )
            dao.updateSession(updated)
            syncSessionRemote(updated)
        } else {
            val updated = session.copy(
                sessionState = SessionState.INDEPENDENT_CHECK.name,
                hintsUsedCount = session.hintsUsedCount + 1,
                pausedFromState = null,
                pausedStepIndex = null,
                updatedAt = System.currentTimeMillis()
            )
            dao.updateSession(updated)
            syncSessionRemote(updated)

            val promptResult = aiGateway.generateIndependentVerificationPrompt(
                problemText = session.confirmedProblemText.ifBlank { session.rawInputText },
                completedSteps = steps,
                matchedKnowledge = matchedKc
            )
            insertAndSyncDialogueTurn(
                DialogueTurnEntity(
                    sessionId = sessionId,
                    role = DialogueRole.TUTOR.name,
                    messageType = DialogueMessageType.INDEPENDENT_VERIFICATION.name,
                    content = promptResult.promptText,
                    classification = null,
                    stepIndex = null,
                    knowledgeComponentId = currentStep.knowledgeComponentId,
                    verificationStatus = promptResult.verificationStatus.name,
                    isSampleGuidance = promptResult.isSampleGuidance
                )
            )
        }
    }

    /**
     * Requests a focused, read-only clarification scoped to a specific step without mutating
     * historical session state, progress, or mastery — safe even inside completed session review.
     */
    suspend fun clarifyStepReadOnly(
        sessionId: String,
        stepIndex: Int,
        question: String
    ): ClarificationResponse {
        val steps = dao.getStepsForSession(sessionId)
        val targetStep = steps.firstOrNull { it.stepIndex == stepIndex }
            ?: return ClarificationResponse(
                explanationText = "Step not found for this session.",
                comprehensionQuestion = "",
                knowledgeComponentId = null,
                sourceReference = null,
                verificationStatus = VerificationStatus.FAILED,
                isSampleGuidance = false
            )
        val matchedKc = targetStep.knowledgeComponentId?.let { dao.getKnowledgeComponentById(it) }
        val promptQuestion = question.trim().ifBlank {
            "Explain Step ${targetStep.stepIndex + 1} (${targetStep.title}) more clearly with simple intuition."
        }
        return aiGateway.generateClarification(
            studentQuestion = promptQuestion,
            currentStep = targetStep,
            matchedKnowledge = matchedKc
        )
    }

    /**
     * Independently audits a disputed step on an active (non-completed) session. If a genuine
     * error is verified, updates that step and refreshes its revealed card cleanly.
     */
    suspend fun disputeStep(
        sessionId: String,
        stepIndex: Int,
        studentConcern: String
    ): StepDisputeResult {
        val session = dao.getSessionById(sessionId)
            ?: return StepDisputeResult(
                errorFound = false,
                verdictTitle = "Session Not Found",
                explanationText = "Could not load this tutoring session.",
                verificationStatus = VerificationStatus.FAILED,
                errorMessage = "Session not found."
            )
        if (session.sessionState == SessionState.SESSION_COMPLETED.name) {
            return StepDisputeResult(
                errorFound = false,
                verdictTitle = "Read-Only Review Mode",
                explanationText = "Completed sessions cannot be modified. Open a new problem or use Clarify step for a read-only explanation.",
                verificationStatus = VerificationStatus.UNAVAILABLE,
                errorMessage = "Completed session is read-only."
            )
        }
        val steps = dao.getStepsForSession(sessionId)
        val targetStep = steps.firstOrNull { it.stepIndex == stepIndex }
            ?: return StepDisputeResult(
                errorFound = false,
                verdictTitle = "Step Not Found",
                explanationText = "Could not locate Step ${stepIndex + 1}.",
                verificationStatus = VerificationStatus.FAILED,
                errorMessage = "Step not found."
            )
        val priorSteps = steps.filter { it.stepIndex < stepIndex }
        val matchedKc = targetStep.knowledgeComponentId?.let { dao.getKnowledgeComponentById(it) }
        val problemText = session.confirmedProblemText.ifBlank { session.rawInputText }

        val result = aiGateway.disputeOrCheckStep(
            problemText = problemText,
            step = targetStep,
            priorSteps = priorSteps,
            studentConcern = studentConcern.trim().ifBlank { "Please double-check the math, formula, sign, and units in this step." },
            matchedKnowledge = matchedKc
        )

        if (result.verificationStatus == VerificationStatus.VERIFIED && result.errorFound) {
            val updatedStep = targetStep.copy(
                fullExplanation = result.correctedExplanation.ifBlank { targetStep.fullExplanation },
                keyFormulaLatex = result.correctedFormulaLatex.ifBlank { targetStep.keyFormulaLatex },
                requiredOutputSummary = result.correctedOutputSummary.ifBlank { targetStep.requiredOutputSummary },
                verificationStatus = VerificationStatus.VERIFIED.name
            )
            dao.updateStep(updatedStep)

            val turns = dao.getDialogueForSession(sessionId)
            val existingReveal = turns.lastOrNull {
                it.stepIndex == stepIndex &&
                    it.messageType == DialogueMessageType.HINT.name &&
                    it.content.contains("Revealed ·")
            }
            if (existingReveal != null) {
                dao.deleteDialogueTurnById(existingReveal.id)
                insertAndSyncDialogueTurn(
                    DialogueTurnEntity(
                        sessionId = sessionId,
                        role = DialogueRole.TUTOR.name,
                        messageType = DialogueMessageType.HINT.name,
                        content = TutoringFlowSupport.formatRevealedStepContent(updatedStep),
                        classification = null,
                        stepIndex = stepIndex,
                        knowledgeComponentId = updatedStep.knowledgeComponentId,
                        verificationStatus = VerificationStatus.VERIFIED.name,
                        isSampleGuidance = false
                    )
                )
            }

            val updatedSession = session.copy(updatedAt = System.currentTimeMillis())
            dao.updateSession(updatedSession)
            syncSessionRemote(updatedSession)
        }
        return result
    }

    /**
     * Regenerates a single step's explanation and LaTeX formula on an active (non-completed) session
     * while leaving all other roadmap steps untouched.
     */
    suspend fun regenerateStep(
        sessionId: String,
        stepIndex: Int
    ): RegeneratedStepResult {
        val session = dao.getSessionById(sessionId)
            ?: return RegeneratedStepResult(
                success = false,
                verificationStatus = VerificationStatus.FAILED,
                errorMessage = "Session not found."
            )
        if (session.sessionState == SessionState.SESSION_COMPLETED.name) {
            return RegeneratedStepResult(
                success = false,
                verificationStatus = VerificationStatus.UNAVAILABLE,
                errorMessage = "Completed sessions are read-only and cannot be regenerated."
            )
        }
        val steps = dao.getStepsForSession(sessionId)
        val targetStep = steps.firstOrNull { it.stepIndex == stepIndex }
            ?: return RegeneratedStepResult(
                success = false,
                verificationStatus = VerificationStatus.FAILED,
                errorMessage = "Step not found."
            )
        val priorSteps = steps.filter { it.stepIndex < stepIndex }
        val matchedKc = targetStep.knowledgeComponentId?.let { dao.getKnowledgeComponentById(it) }
        val problemText = session.confirmedProblemText.ifBlank { session.rawInputText }

        val regen = aiGateway.regenerateStep(
            problemText = problemText,
            step = targetStep,
            priorSteps = priorSteps,
            matchedKnowledge = matchedKc
        )
        if (!regen.success) return regen

        val updatedStep = targetStep.copy(
            fullExplanation = regen.fullExplanation,
            validityRationale = regen.validityRationale.ifBlank { targetStep.validityRationale },
            keyFormulaLatex = regen.keyFormulaLatex,
            requiredOutputSummary = regen.requiredOutputSummary.ifBlank { targetStep.requiredOutputSummary },
            verificationStatus = regen.verificationStatus.name
        )
        dao.updateStep(updatedStep)

        val turns = dao.getDialogueForSession(sessionId)
        val existingReveal = turns.lastOrNull {
            it.stepIndex == stepIndex &&
                it.messageType == DialogueMessageType.HINT.name &&
                it.content.contains("Revealed ·")
        }
        if (existingReveal != null) {
            dao.deleteDialogueTurnById(existingReveal.id)
            insertAndSyncDialogueTurn(
                DialogueTurnEntity(
                    sessionId = sessionId,
                    role = DialogueRole.TUTOR.name,
                    messageType = DialogueMessageType.HINT.name,
                    content = TutoringFlowSupport.formatRevealedStepContent(updatedStep),
                    classification = null,
                    stepIndex = stepIndex,
                    knowledgeComponentId = updatedStep.knowledgeComponentId,
                    verificationStatus = regen.verificationStatus.name,
                    isSampleGuidance = false
                )
            )
        }

        val updatedSession = session.copy(updatedAt = System.currentTimeMillis())
        dao.updateSession(updatedSession)
        syncSessionRemote(updatedSession)
        return regen
    }

    suspend fun generateSimilarProblemForSession(
        sessionId: String,
        increaseChallenge: Boolean = false
    ): SimilarProblemResult {
        val session = dao.getSessionById(sessionId) ?: return SimilarProblemResult(
            success = false,
            status = VerificationStatus.FAILED,
            errorMessage = "Session not found."
        )
        val steps = dao.getStepsForSession(sessionId)
        val kc = session.activeKnowledgeComponentId?.let { dao.getKnowledgeComponentById(it) }
        val disc = Discipline.entries.firstOrNull {
            it.label.equals(session.discipline, ignoreCase = true)
        } ?: Discipline.MATHEMATICS

        return aiGateway.generateSimilarPracticeProblem(
            previousProblemText = session.confirmedProblemText.ifBlank { session.rawInputText },
            discipline = disc,
            conceptName = kc?.conceptName ?: session.topic,
            steps = steps,
            increaseChallenge = increaseChallenge
        )
    }

    suspend fun generateSimilarProblemForConcept(
        kc: KnowledgeComponentEntity,
        increaseChallenge: Boolean = false
    ): SimilarProblemResult {
        val disc = Discipline.entries.firstOrNull {
            it.label.equals(kc.discipline, ignoreCase = true)
        } ?: Discipline.MATHEMATICS
        return aiGateway.generateSimilarPracticeProblem(
            previousProblemText = kc.workedExample.ifBlank { kc.definition },
            discipline = disc,
            conceptName = kc.conceptName,
            steps = emptyList(),
            increaseChallenge = increaseChallenge
        )
    }

    suspend fun deleteSession(sessionId: String) {
        dao.deleteSession(sessionId)
        firestoreSync?.let { sync ->
            enqueueSync {
                sync.deleteRemoteSession(sessionId).onFailure { err ->
                    Log.w(REPO_TAG, "Failed to delete remote session $sessionId", err)
                }
            }
        }
    }

    fun computeConceptMastery(
        attempts: List<LearningAttemptEntity>,
        kcs: List<KnowledgeComponentEntity>
    ): List<ConceptMasterySummary> {
        if (attempts.isEmpty()) return emptyList()
        val kcById = kcs.associateBy { it.id }
        return attempts.groupBy { it.knowledgeComponentId }.map { (kcId, group) ->
            val kc = kcById[kcId]
            val independent = group.filter {
                it.isEligibleIndependent && AssistanceType.fromStored(it.assistanceType) == AssistanceType.NONE
            }
            val assisted = group.filter {
                !it.isEligibleIndependent || AssistanceType.fromStored(it.assistanceType) != AssistanceType.NONE
            }
            ConceptMasterySummary(
                knowledgeComponentId = kcId,
                conceptName = kc?.conceptName ?: group.first().conceptName,
                discipline = kc?.discipline ?: group.first().discipline,
                topic = kc?.topic ?: group.first().topic,
                eligibleIndependentAttempts = independent.size,
                independentlyCorrect = independent.count { it.isCorrect },
                assistedAttempts = assisted.size,
                assistedCorrect = assisted.count { it.isCorrect },
                clarificationRequests = group.count {
                    it.clarificationRequested || AssistanceType.fromStored(it.assistanceType) == AssistanceType.CLARIFICATION
                },
                hintsRequested = group.sumOf { it.maxHintLevel }
            )
        }.sortedByDescending { it.eligibleIndependentAttempts + it.assistedAttempts }
    }

    fun generateAdaptiveRecommendations(
        mastery: List<ConceptMasterySummary>,
        sessions: List<TutoringSessionEntity>,
        kcs: List<KnowledgeComponentEntity>
    ): List<AdaptiveRecommendation> {
        if (mastery.isEmpty() && sessions.isEmpty()) {
            return emptyList()
        }
        val recs = mutableListOf<AdaptiveRecommendation>()

        val struggling = mastery.filter {
            (it.independentSuccessRate ?: 100.0) < 65.0 || it.assistedAttempts > it.independentlyCorrect
        }
        for (item in struggling.take(2)) {
            val kc = kcs.firstOrNull { it.id == item.knowledgeComponentId }
            recs.add(
                AdaptiveRecommendation(
                    title = "Reinforce ${item.conceptName}",
                    rationale = "Evidence: ${item.independentlyCorrect}/${item.eligibleIndependentAttempts} independent vs ${item.assistedAttempts} assisted attempt(s). " +
                        if (kc != null) "Review prerequisite: ${kc.prerequisites}." else "Revisit core definition before timed problems.",
                    knowledgeComponentId = item.knowledgeComponentId,
                    recommendedPrompt = kc?.workedExample?.let { "Practice variation based on: ${kc.conceptName}" }
                        ?: "Start a guided session on ${item.conceptName}",
                    priorityLabel = "Revision Recommended",
                    verificationStatus = if (kc != null) VerificationStatus.VERIFIED else VerificationStatus.UNVERIFIED
                )
            )
        }

        val strong = mastery.filter {
            it.eligibleIndependentAttempts >= 1 && (it.independentSuccessRate ?: 0.0) >= 80.0
        }
        for (item in strong.take(1)) {
            val kc = kcs.firstOrNull { it.id == item.knowledgeComponentId }
            val relatedId = kc?.relatedComponentIds?.split(",")?.firstOrNull()?.trim()
            val relatedKc = kcs.firstOrNull { it.id == relatedId }
            if (relatedKc != null) {
                recs.add(
                    AdaptiveRecommendation(
                        title = "Transfer to ${relatedKc.conceptName}",
                        rationale = "You demonstrated ${item.independentlyCorrect}/${item.eligibleIndependentAttempts} independent mastery on ${item.conceptName}. Ready to advance to related topic.",
                        knowledgeComponentId = relatedKc.id,
                        recommendedPrompt = relatedKc.socraticQuestions,
                        priorityLabel = "Next Level Transfer",
                        verificationStatus = VerificationStatus.VERIFIED
                    )
                )
            }
        }

        val pausedSession = sessions.firstOrNull { it.sessionState != SessionState.SESSION_COMPLETED.name }
        if (pausedSession != null) {
            recs.add(
                AdaptiveRecommendation(
                    title = "Resume: ${pausedSession.title}",
                    rationale = "Active session paused at state ${pausedSession.sessionState} (Step ${pausedSession.currentStepIndex + 1}).",
                    knowledgeComponentId = pausedSession.activeKnowledgeComponentId,
                    recommendedPrompt = pausedSession.confirmedProblemText.ifBlank { pausedSession.rawInputText },
                    priorityLabel = "In-Progress Session",
                    verificationStatus = VerificationStatus.VERIFIED
                )
            )
        }

        return recs
    }

    suspend fun generateDrill(
        drillType: DrillType,
        targetMisconception: String? = null,
        knowledgeComponentId: String? = null,
        discipline: Discipline? = null
    ): DrillQuestion {
        val allKcs = dao.getAllKnowledgeComponents()
        val matchedKc = if (knowledgeComponentId != null) {
            allKcs.firstOrNull { it.id == knowledgeComponentId }
        } else {
            null
        }
        val resolvedDiscipline = discipline
            ?: matchedKc?.discipline?.let { discLabel ->
                Discipline.entries.firstOrNull { it.label.equals(discLabel, ignoreCase = true) }
            }
            ?: Discipline.MATHEMATICS

        val recentAttempts = dao.getAllLearningAttempts()
        val recentMistakes = recentAttempts
            .filter { !it.isCorrect && !it.misconceptionTag.isNullOrBlank() }
            .mapNotNull { it.misconceptionTag }
            .distinct()
            .take(5)

        val targetMis = targetMisconception
            ?: recentAttempts.lastOrNull { !it.isCorrect && !it.misconceptionTag.isNullOrBlank() }?.misconceptionTag
            ?: matchedKc?.commonMisconceptions

        return aiGateway.generateDrillQuestion(
            drillType = drillType,
            targetMisconception = targetMis,
            matchedKnowledge = matchedKc,
            discipline = resolvedDiscipline,
            recentMistakes = recentMistakes
        )
    }

    suspend fun evaluateDrill(
        drill: DrillQuestion,
        studentResponse: String,
        selectedOptionId: String?
    ): DrillEvaluationResult {
        val matchedKc = drill.knowledgeComponentId?.let { id ->
            dao.getAllKnowledgeComponents().firstOrNull { it.id == id }
        }
        return aiGateway.evaluateDrillAnswer(
            drill = drill,
            studentResponse = studentResponse,
            selectedOptionId = selectedOptionId,
            matchedKnowledge = matchedKc
        )
    }

    suspend fun recordDrillAttempt(
        drill: DrillQuestion,
        studentResponse: String,
        selectedOptionId: String?,
        evaluation: DrillEvaluationResult
    ): Long {
        val sessionId = "session_drill_${System.currentTimeMillis()}_${(1000..9999).random()}"
        val session = TutoringSessionEntity(
            id = sessionId,
            title = "Drill · ${drill.title.take(120)}",
            rawInputText = drill.scenarioSnippet.ifBlank { drill.questionPrompt },
            confirmedProblemText = drill.questionPrompt,
            givenSummary = drill.scenarioSnippet,
            requiredSummary = drill.underlyingPrinciple,
            missingInfoNotes = "",
            attachmentUri = null,
            attachmentFileName = null,
            attachmentMimeType = null,
            attachmentPageCount = 0,
            discipline = drill.discipline.label,
            university = null,
            faculty = null,
            course = null,
            topic = drill.conceptName,
            subtopic = drill.drillType.label,
            activeKnowledgeComponentId = drill.knowledgeComponentId,
            sessionState = SessionState.SESSION_COMPLETED.name,
            pausedFromState = null,
            pausedStepIndex = null,
            currentStepIndex = 1,
            totalSteps = 1,
            extractionStatus = drill.verificationStatus.name,
            aiCapabilityStatus = evaluation.verificationStatus.name,
            independentCompleted = evaluation.isCorrect,
            hintsUsedCount = 0,
            clarificationCount = 0,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        dao.insertSession(session)
        val sync = firestoreSync
        if (sync != null) {
            enqueueSync {
                sync.upsertSession(session, isNew = true)
            }
        }

        // Automatically mark course skill as Mastered when a linked Recall Drill is answered correctly
        if (evaluation.isCorrect && drill.knowledgeComponentId != null && courseRepository != null) {
            val kc = dao.getKnowledgeComponentById(drill.knowledgeComponentId)
            if (kc != null) {
                val enrolledCourses = courseRepository.getAllCourses()
                val matchingCourse = enrolledCourses.firstOrNull {
                    it.courseTitle.equals(kc.course, ignoreCase = true) ||
                        (kc.sourceReference.startsWith("Generated Course: ", ignoreCase = true) &&
                            kc.sourceReference.contains(it.courseTitle, ignoreCase = true))
                }
                if (matchingCourse != null) {
                    val matchingSkill = TutoringFlowSupport.findMatchingCourseSkill(matchingCourse, kc.conceptName)
                    if (matchingSkill != null && matchingSkill.id !in matchingCourse.masteredSkillIds) {
                        val updatedCourse = courseRepository.setSkillMastered(matchingCourse.id, matchingSkill.id, isMastered = true)
                        if (updatedCourse != null && learningCloudSync != null) {
                            enqueueSync { learningCloudSync.upsertCourseMetadata(updatedCourse) }
                        }
                    }
                }
            }
        }

        val chosenLabel = drill.options.firstOrNull { it.id == selectedOptionId }?.label ?: ""
        val studentTurnContent = listOfNotNull(chosenLabel.takeIf { it.isNotBlank() }, studentResponse.takeIf { it.isNotBlank() })
            .joinToString("\nReasoning: ")
        val studentTurn = DialogueTurnEntity(
            sessionId = sessionId,
            role = DialogueRole.STUDENT.name,
            messageType = DialogueMessageType.STUDENT_ATTEMPT.name,
            content = studentTurnContent.ifBlank { "Drill response submitted." },
            classification = if (evaluation.isCorrect) "CORRECT" else "INCORRECT",
            stepIndex = 0,
            knowledgeComponentId = drill.knowledgeComponentId,
            verificationStatus = evaluation.verificationStatus.name,
            isSampleGuidance = false
        )
        insertAndSyncDialogueTurn(studentTurn)

        val tutorTurn = DialogueTurnEntity(
            sessionId = sessionId,
            role = DialogueRole.TUTOR.name,
            messageType = DialogueMessageType.EVALUATION_FEEDBACK.name,
            content = evaluation.feedbackText,
            classification = if (evaluation.isCorrect) "CORRECT" else "INCORRECT",
            stepIndex = 0,
            knowledgeComponentId = drill.knowledgeComponentId,
            verificationStatus = evaluation.verificationStatus.name,
            isSampleGuidance = false
        )
        insertAndSyncDialogueTurn(tutorTurn)

        val drillMisconception = if (!evaluation.isCorrect) evaluation.diagnosedMisconception ?: drill.targetedMisconception else null
        val attempt = LearningAttemptEntity(
            sessionId = sessionId,
            knowledgeComponentId = drill.knowledgeComponentId ?: "kc_drill_${drill.discipline.name.lowercase(Locale.ROOT)}",
            conceptName = drill.conceptName,
            discipline = drill.discipline.label,
            topic = drill.conceptName,
            isEligibleIndependent = true,
            isCorrect = evaluation.isCorrect,
            usedHint = false,
            maxHintLevel = 0,
            clarificationRequested = false,
            misconceptionTag = drillMisconception,
            timestamp = System.currentTimeMillis()
        )
        val attemptRowId = insertAndSyncLearningAttempt(attempt)
        recordUnifiedStruggle(
            conceptName = drill.conceptName,
            discipline = drill.discipline.label,
            topic = drill.conceptName,
            source = StruggleSource.PRACTICE_DRILL,
            isCorrect = evaluation.isCorrect,
            wasIndependent = true,
            misconception = drillMisconception,
            correctApproachExplanation = evaluation.feedbackText,
            formulaNote = evaluation.underlyingPrinciple
        )

        val log = AuditLogEntity(
            category = "ACTIVE_DRILL",
            eventName = if (evaluation.isCorrect) "Drill Solved Independently" else "Misconception Flagged in Drill",
            verificationStatus = evaluation.verificationStatus.name,
            detail = "${drill.drillType.label} on ${drill.conceptName}: ${if (evaluation.isCorrect) "Correct" else "Misconception diagnosed"}"
        )
        dao.insertAuditLog(log)

        return attemptRowId
    }

    suspend fun generatePracticeQuizQuestion(
        scope: QuizScopeContext,
        config: QuizConfiguration,
        questionIndex: Int,
        format: QuizQuestionFormat,
        difficulty: QuizDifficultyLevel,
        previousPrompts: List<String> = emptyList()
    ): PracticeQuizQuestionResult {
        val recentMistakes = dao.getAllLearningAttempts()
            .filter {
                !it.isCorrect && !it.misconceptionTag.isNullOrBlank() &&
                    (scope.knowledgeComponentIds.isEmpty() ||
                        it.knowledgeComponentId in scope.knowledgeComponentIds ||
                        scope.conceptNames.any { name -> name.equals(it.conceptName, ignoreCase = true) })
            }
            .mapNotNull { it.misconceptionTag }
            .distinct()
            .take(5)
        return aiGateway.generatePracticeQuizQuestion(
            scope = scope,
            config = config,
            questionIndex = questionIndex,
            format = format,
            difficulty = difficulty,
            previousPrompts = previousPrompts,
            recentMistakes = recentMistakes
        )
    }

    suspend fun evaluatePracticeQuizAnswer(
        question: PracticeQuizQuestion,
        answer: QuizQuestionAnswer,
        scope: QuizScopeContext
    ): QuizEvaluationResult {
        return aiGateway.evaluatePracticeQuizAnswer(question, answer, scope)
    }

    suspend fun recordPracticeQuizAttempt(
        scope: QuizScopeContext,
        quizSessionId: String,
        question: PracticeQuizQuestion,
        answer: QuizQuestionAnswer,
        evaluation: QuizEvaluationResult,
        mode: com.example.domain.model.QuizMode
    ): Long {
        // LearningAttemptEntity has a strict ForeignKey to tutoring_sessions(id).
        // Create the parent quiz session once per quizSessionId so all question attempts attach cleanly.
        if (dao.getSessionById(quizSessionId) == null) {
            val now = System.currentTimeMillis()
            val quizSession = TutoringSessionEntity(
                id = quizSessionId,
                title = "Quiz · ${scope.title.take(120)}",
                rawInputText = scope.subtitle.ifBlank { scope.title },
                confirmedProblemText = scope.title,
                givenSummary = scope.subtitle,
                requiredSummary = question.rubricPrinciple.ifBlank { scope.title },
                missingInfoNotes = "",
                attachmentUri = null,
                attachmentFileName = null,
                attachmentMimeType = null,
                attachmentPageCount = 0,
                discipline = scope.discipline.label,
                university = null,
                faculty = null,
                course = scope.title.takeIf {
                    scope.scopeType == com.example.domain.model.QuizScopeType.LESSON ||
                        scope.scopeType == com.example.domain.model.QuizScopeType.UNIT
                },
                topic = question.conceptName.ifBlank { scope.title },
                subtopic = mode.label,
                activeKnowledgeComponentId = question.knowledgeComponentId ?: scope.knowledgeComponentIds.firstOrNull(),
                sessionState = SessionState.SESSION_COMPLETED.name,
                pausedFromState = null,
                pausedStepIndex = null,
                currentStepIndex = 1,
                totalSteps = 1,
                extractionStatus = VerificationStatus.VERIFIED.name,
                aiCapabilityStatus = evaluation.verificationStatus.name,
                independentCompleted = evaluation.isCorrect && !answer.hintUsed,
                hintsUsedCount = if (answer.hintUsed) 1 else 0,
                clarificationCount = 0,
                createdAt = now,
                updatedAt = now
            )
            dao.insertSession(quizSession)
            val sync = firestoreSync
            if (sync != null) {
                enqueueSync {
                    sync.upsertSession(quizSession, isNew = true)
                }
            }
        }

        val kcId = question.knowledgeComponentId
            ?: scope.knowledgeComponentIds.firstOrNull()
            ?: "kc_quiz_${scope.discipline.name.lowercase(Locale.ROOT)}_${scope.title.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").take(28)}"
        val quizMisconception = if (!evaluation.isCorrect) {
            evaluation.diagnosedMisconception ?: question.targetedMisconception
        } else null
        val attempt = LearningAttemptEntity(
            sessionId = quizSessionId,
            knowledgeComponentId = kcId,
            conceptName = question.conceptName.ifBlank { scope.title },
            discipline = scope.discipline.label,
            topic = scope.title,
            isEligibleIndependent = !answer.hintUsed,
            isCorrect = evaluation.isCorrect,
            usedHint = answer.hintUsed,
            maxHintLevel = if (answer.hintUsed) 1 else 0,
            clarificationRequested = false,
            misconceptionTag = quizMisconception,
            timestamp = System.currentTimeMillis(),
            assistanceType = if (answer.hintUsed) AssistanceType.HINT.name else AssistanceType.NONE.name
        )
        val rowId = insertAndSyncLearningAttempt(attempt)
        recordUnifiedStruggle(
            courseId = scope.courseId,
            skillId = scope.skillId,
            conceptName = question.conceptName.ifBlank { scope.title },
            discipline = scope.discipline.label,
            topic = scope.title,
            source = if (mode == com.example.domain.model.QuizMode.EXAM) {
                StruggleSource.EXAM_MODE
            } else {
                StruggleSource.PRACTICE_QUIZ
            },
            isCorrect = evaluation.isCorrect,
            wasIndependent = !answer.hintUsed,
            misconception = quizMisconception,
            usedHintOrClarification = answer.hintUsed,
            correctApproachExplanation = evaluation.feedbackText,
            formulaNote = evaluation.underlyingPrinciple.ifBlank { question.rubricPrinciple }
        )
        dao.insertAuditLog(
            AuditLogEntity(
                category = "PRACTICE_QUIZ",
                eventName = if (evaluation.isCorrect) "Quiz Question Correct" else "Quiz Question Missed",
                verificationStatus = evaluation.verificationStatus.name,
                detail = "${mode.label} (${question.difficulty.label}) · ${question.conceptName}: score=${(evaluation.scoreFraction * 100).toInt()}%, hint=${answer.hintUsed}"
            )
        )
        return rowId
    }

    fun observeCourses(): Flow<List<CognivaCourse>> =
        courseRepository?.courses ?: kotlinx.coroutines.flow.emptyFlow()

    suspend fun createCourseAndPopulateKnowledgeComponents(course: CognivaCourse): CognivaCourse {
        val updatedUnits = mutableListOf<CourseCurriculumUnit>()
        var insertedKcCount = 0

        for (unit in course.units) {
            val updatedSkills = mutableListOf<CourseCurriculumSkill>()
            for (skill in unit.skills) {
                if (skill.isSelected) {
                    val kcId = "kc_crs_${UUID.randomUUID().toString().take(8)}"
                    val entity = KnowledgeComponentEntity(
                        id = kcId,
                        university = null,
                        faculty = null,
                        department = null,
                        academicLevel = "Course Curriculum",
                        course = course.courseTitle,
                        discipline = course.discipline.label,
                        topic = "${course.courseTitle} · Unit ${unit.unitNumber}: ${unit.title}",
                        subtopic = unit.title,
                        conceptName = skill.name,
                        definition = skill.description.ifBlank { skill.name },
                        conceptualExplanation = buildString {
                            append(skill.description.ifBlank { skill.name })
                            skill.formulaSnippet?.takeIf { it.isNotBlank() && it != "N/A" }?.let { f ->
                                append("\n\nFormula / Principle:\n")
                                append(f)
                            }
                        },
                        prerequisites = "Part of ${course.courseTitle} (Unit ${unit.unitNumber}: ${unit.title})",
                        scientificPrinciples = skill.description.ifBlank { skill.name },
                        formula = skill.formulaSnippet ?: "N/A",
                        symbolDefinitions = "Refer to ${course.courseTitle} syllabus",
                        applicableConditions = "Applicable across ${course.courseTitle} coursework",
                        derivation = "Synthesized from structured curriculum standards.",
                        problemSolvingTechniques = "Break down problem into unit steps: ${skill.name}",
                        workedExample = "Practice applying ${skill.name} in Cogniva active problem solving.",
                        commonMisconceptions = "Confusing ${skill.name} with related unit concepts.",
                        typicalErrors = "Skipping prerequisite review in Unit ${unit.unitNumber}.",
                        socraticQuestions = "How does ${skill.name} apply in ${unit.title}?",
                        comprehensionCheckQuestion = "In your own words, describe the main application of ${skill.name}.",
                        comprehensionCheckKeyConcept = skill.name.lowercase(Locale.ROOT),
                        relatedComponentIds = "",
                        sourceReference = "Generated Course: ${course.courseTitle}",
                        provenanceType = "COURSE_CURRICULUM",
                        verificationStatus = VerificationStatus.VERIFIED.name,
                        version = "1.0-curriculum",
                        keywords = "${skill.name},${unit.title},${course.courseTitle},${course.discipline.label}".lowercase(Locale.ROOT)
                    )
                    dao.insertKnowledgeComponent(entity)
                    val sync = firestoreSync
                    if (sync != null) {
                        enqueueSync {
                            sync.saveCustomKnowledge(entity).onFailure { err ->
                                Log.w(REPO_TAG, "Failed to sync course KC ${entity.id} to Firestore", err)
                            }
                        }
                    }
                    insertedKcCount++
                    updatedSkills.add(skill)
                } else {
                    updatedSkills.add(skill)
                }
            }
            updatedUnits.add(unit.copy(skills = updatedSkills))
        }

        val finalizedCourse = course.copy(
            units = updatedUnits,
            updatedAt = System.currentTimeMillis()
        )

        courseRepository?.saveCourse(finalizedCourse)
        if (learningCloudSync != null) {
            enqueueSync {
                learningCloudSync.upsertCourseMetadata(finalizedCourse)
            }
        }

        dao.insertAuditLog(
            AuditLogEntity(
                category = "COURSE_CURRICULUM",
                eventName = "Course Fired Up & Saved",
                verificationStatus = VerificationStatus.VERIFIED.name,
                detail = "Created course '${finalizedCourse.courseTitle}' (${finalizedCourse.units.size} units, $insertedKcCount skills) into Knowledge Base."
            )
        )

        return finalizedCourse
    }

    suspend fun deleteCourse(courseId: String) {
        courseRepository?.deleteCourse(courseId)
        if (learningCloudSync != null) {
            enqueueSync {
                learningCloudSync.deleteRemoteCourse(courseId)
            }
        }
        dao.insertAuditLog(
            AuditLogEntity(
                category = "COURSE_CURRICULUM",
                eventName = "Course Deleted",
                verificationStatus = VerificationStatus.VERIFIED.name,
                detail = "Deleted course $courseId from user library."
            )
        )
    }

    suspend fun toggleCourseSkillMastered(courseId: String, skillId: String): CognivaCourse? {
        val updated = courseRepository?.toggleSkillMastered(courseId, skillId) ?: return null
        if (learningCloudSync != null) {
            enqueueSync {
                learningCloudSync.upsertCourseMetadata(updated)
            }
        }
        return updated
    }

    suspend fun setCourseSkillMastered(courseId: String, skillId: String, isMastered: Boolean = true): CognivaCourse? {
        val updated = courseRepository?.setSkillMastered(courseId, skillId, isMastered) ?: return null
        if (learningCloudSync != null) {
            enqueueSync {
                learningCloudSync.upsertCourseMetadata(updated)
            }
        }
        return updated
    }

    suspend fun generateOrLoadCourseSkillLesson(
        courseId: String,
        unitId: String,
        skillId: String,
        forceRegenerate: Boolean = false
    ): Result<CognivaCourse> {
        val repo = courseRepository
            ?: return Result.failure(IllegalStateException("Course storage unavailable."))
        val course = repo.getCourseById(courseId)
            ?: return Result.failure(IllegalStateException("Course not found."))
        val unit = course.units.firstOrNull { it.id == unitId }
            ?: return Result.failure(IllegalStateException("Course unit not found."))
        val skill = unit.skills.firstOrNull { it.id == skillId }
            ?: return Result.failure(IllegalStateException("Course skill not found."))

        if (!forceRegenerate && skill.lesson != null) {
            return Result.success(course)
        }

        val lessonResult = aiGateway.generateCourseSkillLesson(
            courseTitle = course.courseTitle,
            unitTitle = "Unit ${unit.unitNumber}: ${unit.title}",
            skillName = skill.name,
            skillDescription = skill.description,
            formulaSnippet = skill.formulaSnippet,
            discipline = course.discipline,
            sourceContext = course.sourceText
        )

        val lesson = lessonResult.getOrElse { err ->
            return Result.failure(err)
        }

        val updatedCourse = repo.saveSkillLesson(
            courseId = course.id,
            skillId = skill.id,
            lesson = lesson
        ) ?: return Result.failure(IllegalStateException("Failed to persist generated lesson locally."))

        if (learningCloudSync != null) {
            enqueueSync {
                learningCloudSync.upsertSkillLesson(course.id, skill.id, lesson)
                learningCloudSync.upsertCourseMetadata(updatedCourse)
            }
        }

        // Enrich matching Knowledge Base entry so Topic Details also show the comprehensive lesson material
        val existingKc = dao.getAllKnowledgeComponents().firstOrNull { kc ->
            kc.provenanceType == "COURSE_CURRICULUM" &&
                kc.course.equals(course.courseTitle, ignoreCase = true) &&
                kc.conceptName.equals(skill.name, ignoreCase = true)
        }
        if (existingKc != null) {
            val primaryEx = lesson.resolvedExamples().firstOrNull()
            val exText = if (primaryEx != null) {
                "${primaryEx.contextOrPrompt}\n\n${primaryEx.solutionSummary}".trim()
            } else {
                "${lesson.workedExampleProblem}\n\n${lesson.workedExampleSolution}".trim()
            }
            val firstQuestionPrompt = lesson.resolvedPracticeQuestions().firstOrNull()?.prompt
                ?: lesson.quickCheckQuestion
            val enrichedKc = existingKc.copy(
                definition = lesson.summaryOverview.ifBlank { existingKc.definition },
                conceptualExplanation = lesson.coreExplanation,
                symbolDefinitions = lesson.keyFormulasAndUnits.ifBlank { existingKc.symbolDefinitions },
                applicableConditions = lesson.applicableConditions.ifBlank { existingKc.applicableConditions },
                workedExample = exText.ifBlank { existingKc.workedExample },
                commonMisconceptions = lesson.commonPitfalls.ifBlank { existingKc.commonMisconceptions },
                comprehensionCheckQuestion = firstQuestionPrompt.ifBlank { existingKc.comprehensionCheckQuestion }
            )
            dao.insertKnowledgeComponent(enrichedKc)
        }

        dao.insertAuditLog(
            AuditLogEntity(
                category = "COURSE_CURRICULUM",
                eventName = if (forceRegenerate) "Course Lesson Regenerated" else "Course Lesson Generated",
                verificationStatus = VerificationStatus.VERIFIED.name,
                detail = "Generated and cached comprehensive lesson for '${skill.name}' in '${course.courseTitle}'."
            )
        )

        return Result.success(updatedCourse)
    }

    suspend fun getRecentMisconceptionsForCourseSkill(
        course: CognivaCourse,
        skillName: String
    ): List<String> {
        val attempts = dao.getAllLearningAttempts()
            .filter { !it.isCorrect && !it.misconceptionTag.isNullOrBlank() }
        val skillMatched = attempts
            .filter { it.conceptName.equals(skillName, ignoreCase = true) }
            .sortedByDescending { it.timestamp }
            .mapNotNull { it.misconceptionTag?.trim()?.takeIf(String::isNotEmpty) }
        val courseOrDisciplineMatched = attempts
            .filter {
                it.topic.contains(course.courseTitle, ignoreCase = true) ||
                    it.discipline.equals(course.discipline.label, ignoreCase = true)
            }
            .sortedByDescending { it.timestamp }
            .mapNotNull { it.misconceptionTag?.trim()?.takeIf(String::isNotEmpty) }

        val unifiedEvents = adaptiveLearningRepo?.struggleEvents?.value.orEmpty()
        val unifiedProfiles = if (unifiedEvents.isNotEmpty()) {
            StruggleProfileEngine.buildProfiles(unifiedEvents, dao.getAllLearningAttempts())
        } else {
            emptyList()
        }
        val unifiedContext = StruggleProfileEngine.buildTargetedMisconceptionContext(
            profiles = unifiedProfiles,
            topicOrSkill = skillName
        )

        return (unifiedContext + skillMatched + courseOrDisciplineMatched).distinct().take(6)
    }

    suspend fun generateAdditionalLessonExample(
        courseId: String,
        unitId: String,
        skillId: String,
        intent: ExampleGenerationIntent,
        failedCheckpointPrompts: List<String> = emptyList()
    ): Result<CognivaCourse> {
        val repo = courseRepository
            ?: return Result.failure(IllegalStateException("Course storage unavailable."))
        val course = repo.getCourseById(courseId)
            ?: return Result.failure(IllegalStateException("Course not found."))
        val unit = course.units.firstOrNull { it.id == unitId }
            ?: return Result.failure(IllegalStateException("Course unit not found."))
        val skill = unit.skills.firstOrNull { it.id == skillId }
            ?: return Result.failure(IllegalStateException("Course skill not found."))
        val lesson = skill.lesson
            ?: return Result.failure(IllegalStateException("Generate or open the lesson before adding extra examples."))

        val existing = lesson.resolvedExamples()
        if (existing.size >= LessonAdaptiveSupport.MAX_EXAMPLES_PER_SKILL) {
            return Result.failure(
                IllegalStateException("Maximum of ${LessonAdaptiveSupport.MAX_EXAMPLES_PER_SKILL} examples reached for this lesson.")
            )
        }

        val recentMisconceptions = getRecentMisconceptionsForCourseSkill(course, skill.name)
        val generated = aiGateway.generateLessonExample(
            courseTitle = course.courseTitle,
            unitTitle = "Unit ${unit.unitNumber}: ${unit.title}",
            skillName = skill.name,
            skillDescription = skill.description,
            discipline = course.discipline,
            lessonSummary = lesson.whyItMatters.ifBlank { lesson.summaryOverview },
            intent = intent,
            existingExamples = existing,
            recentMisconceptions = recentMisconceptions,
            failedCheckpointPrompts = failedCheckpointPrompts
        ).getOrElse { err ->
            return Result.failure(err)
        }

        val updatedCourse = repo.appendSkillLessonExample(
            courseId = course.id,
            skillId = skill.id,
            example = generated,
            maxExamples = LessonAdaptiveSupport.MAX_EXAMPLES_PER_SKILL
        ) ?: return Result.failure(IllegalStateException("Failed to persist generated example locally."))

        val updatedLesson = updatedCourse.units
            .firstOrNull { it.id == unit.id }
            ?.skills?.firstOrNull { it.id == skill.id }
            ?.lesson
        if (updatedLesson != null && learningCloudSync != null) {
            enqueueSync {
                learningCloudSync.upsertSkillLesson(course.id, skill.id, updatedLesson)
                learningCloudSync.upsertCourseMetadata(updatedCourse)
            }
        }

        dao.insertAuditLog(
            AuditLogEntity(
                category = "COURSE_CURRICULUM",
                eventName = "Dynamic Example Added (${intent.label})",
                verificationStatus = VerificationStatus.VERIFIED.name,
                detail = "Added '${generated.title}' (${generated.exampleType.name}) to '${skill.name}'."
            )
        )

        return Result.success(updatedCourse)
    }

    suspend fun submitLessonPracticeCheckpoint(
        course: CognivaCourse,
        unit: CourseCurriculumUnit,
        skill: CourseCurriculumSkill,
        question: LessonPracticeQuestion,
        selectedChoiceIndex: Int?,
        rawAnswer: String,
        usedHint: Boolean
    ): LessonPracticeEvaluation {
        val evaluation = when {
            question.choices.isNotEmpty() -> {
                val chosen = selectedChoiceIndex ?: -1
                val isCorrect = chosen == question.correctChoiceIndex
                LessonPracticeEvaluation(
                    isCorrect = isCorrect,
                    scoreFraction = if (isCorrect) 1f else 0f,
                    feedbackText = question.explanation.ifBlank {
                        if (isCorrect) "Correct — well reasoned!" else "Review the lesson concept and try again."
                    },
                    diagnosedMisconception = if (!isCorrect) question.targetedMisconception else null,
                    verificationStatus = VerificationStatus.VERIFIED
                )
            }
            question.format == LessonPracticeFormat.NUMERIC_INPUT && question.acceptedNumericValue != null -> {
                LessonAdaptiveSupport.evaluateNumericPracticeAnswer(
                    rawInput = rawAnswer,
                    acceptedValue = question.acceptedNumericValue,
                    toleranceFraction = question.numericToleranceFraction,
                    expectedUnit = question.expectedUnit,
                    explanation = question.explanation
                ) ?: aiGateway.evaluateLessonPracticeAnswer(
                    courseTitle = course.courseTitle,
                    skillName = skill.name,
                    discipline = course.discipline,
                    question = question,
                    studentAnswer = rawAnswer
                )
            }
            else -> {
                aiGateway.evaluateLessonPracticeAnswer(
                    courseTitle = course.courseTitle,
                    skillName = skill.name,
                    discipline = course.discipline,
                    question = question,
                    studentAnswer = rawAnswer
                )
            }
        }

        if (evaluation.verificationStatus != VerificationStatus.FAILED &&
            evaluation.verificationStatus != VerificationStatus.UNAVAILABLE
        ) {
            val cpSessionId = "lesson_cp_${course.id}_${skill.id}"
            if (dao.getSessionById(cpSessionId) == null) {
                val now = System.currentTimeMillis()
                val session = TutoringSessionEntity(
                    id = cpSessionId,
                    title = "Lesson · ${skill.name.take(120)}",
                    rawInputText = skill.description.ifBlank { skill.name },
                    confirmedProblemText = skill.name,
                    givenSummary = "${course.courseTitle} · Unit ${unit.unitNumber}",
                    requiredSummary = question.prompt.take(160),
                    missingInfoNotes = "",
                    attachmentUri = null,
                    attachmentFileName = null,
                    attachmentMimeType = null,
                    attachmentPageCount = 0,
                    discipline = course.discipline.label,
                    university = null,
                    faculty = null,
                    course = course.courseTitle,
                    topic = skill.name,
                    subtopic = unit.title,
                    activeKnowledgeComponentId = null,
                    sessionState = SessionState.SESSION_COMPLETED.name,
                    pausedFromState = null,
                    pausedStepIndex = null,
                    currentStepIndex = 1,
                    totalSteps = 1,
                    extractionStatus = VerificationStatus.VERIFIED.name,
                    aiCapabilityStatus = evaluation.verificationStatus.name,
                    independentCompleted = evaluation.isCorrect && !usedHint,
                    hintsUsedCount = if (usedHint) 1 else 0,
                    clarificationCount = 0,
                    createdAt = now,
                    updatedAt = now
                )
                dao.insertSession(session)
            }

            val matchingKcId = dao.getAllKnowledgeComponents().firstOrNull { kc ->
                kc.provenanceType == "COURSE_CURRICULUM" &&
                    kc.course.equals(course.courseTitle, ignoreCase = true) &&
                    kc.conceptName.equals(skill.name, ignoreCase = true)
            }?.id ?: "kc_lesson_${course.id}_${skill.id}"

            val cpMisconception = if (!evaluation.isCorrect) {
                evaluation.diagnosedMisconception ?: question.targetedMisconception
            } else null

            insertAndSyncLearningAttempt(
                LearningAttemptEntity(
                    sessionId = cpSessionId,
                    knowledgeComponentId = matchingKcId,
                    conceptName = skill.name,
                    discipline = course.discipline.label,
                    topic = "${course.courseTitle} · ${unit.title}",
                    isEligibleIndependent = !usedHint,
                    isCorrect = evaluation.isCorrect,
                    usedHint = usedHint,
                    maxHintLevel = if (usedHint) 1 else 0,
                    clarificationRequested = false,
                    misconceptionTag = cpMisconception,
                    timestamp = System.currentTimeMillis(),
                    assistanceType = if (usedHint) AssistanceType.HINT.name else AssistanceType.NONE.name
                )
            )
            recordUnifiedStruggle(
                courseId = course.id,
                skillId = skill.id,
                conceptName = skill.name,
                discipline = course.discipline.label,
                topic = "${course.courseTitle} · ${unit.title}",
                source = StruggleSource.COURSE_CHECKPOINT,
                isCorrect = evaluation.isCorrect,
                wasIndependent = !usedHint,
                misconception = cpMisconception,
                usedHintOrClarification = usedHint,
                correctApproachExplanation = evaluation.feedbackText,
                formulaNote = question.explanation.ifBlank { skill.formulaSnippet }
            )
            dao.insertAuditLog(
                AuditLogEntity(
                    category = "COURSE_LESSON_CHECKPOINT",
                    eventName = if (evaluation.isCorrect) "Lesson Checkpoint Passed" else "Lesson Checkpoint Missed",
                    verificationStatus = evaluation.verificationStatus.name,
                    detail = "${skill.name} (${question.format.label}) · score=${(evaluation.scoreFraction * 100).toInt()}%, hint=$usedHint"
                )
            )
        }

        return evaluation
    }

    suspend fun generateOrLoadUnitFlashcards(
        courseId: String,
        unitId: String,
        forceRegenerate: Boolean = false
    ): Result<CognivaCourse> {
        val repo = courseRepository
            ?: return Result.failure(IllegalStateException("Course storage unavailable."))
        val course = repo.getCourseById(courseId)
            ?: return Result.failure(IllegalStateException("Course not found."))
        val unit = course.units.firstOrNull { it.id == unitId }
            ?: return Result.failure(IllegalStateException("Course unit not found."))

        if (!forceRegenerate && unit.flashcards.isNotEmpty()) {
            return Result.success(course)
        }

        val generatedResult = aiGateway.generateUnitFlashcards(
            courseTitle = course.courseTitle,
            unitNumber = unit.unitNumber,
            unitTitle = unit.title,
            skills = unit.skills,
            discipline = course.discipline,
            sourceContext = course.sourceText
        )

        val flashcards = generatedResult.getOrElse { err ->
            return Result.failure(err)
        }

        val updatedCourse = repo.saveUnitFlashcards(
            courseId = course.id,
            unitId = unit.id,
            flashcards = flashcards
        ) ?: return Result.failure(IllegalStateException("Failed to persist generated flashcards locally."))

        if (learningCloudSync != null) {
            enqueueSync { learningCloudSync.upsertCourseMetadata(updatedCourse) }
        }
        adaptiveLearningRepo?.syncCoursesToSpacedRepetition(listOf(updatedCourse), activeUserId())

        dao.insertAuditLog(
            AuditLogEntity(
                category = "COURSE_CURRICULUM",
                eventName = if (forceRegenerate) "Unit Flashcards Regenerated" else "Unit Flashcards Generated",
                verificationStatus = VerificationStatus.VERIFIED.name,
                detail = "Generated and cached ${flashcards.size} active-recall flashcards for Unit ${unit.unitNumber}: '${unit.title}'."
            )
        )

        return Result.success(updatedCourse)
    }

    suspend fun updateUnitFlashcardStatus(
        courseId: String,
        unitId: String,
        cardId: String,
        status: com.example.domain.ai.FlashcardRecallStatus
    ): CognivaCourse? {
        val updated = courseRepository?.updateFlashcardStatus(
            courseId = courseId,
            unitId = unitId,
            cardId = cardId,
            status = status
        ) ?: return null

        if (learningCloudSync != null) {
            enqueueSync { learningCloudSync.upsertCourseMetadata(updated) }
        }
        val unit = updated.units.firstOrNull { it.id == unitId }
        val card = unit?.flashcards?.firstOrNull { it.id == cardId }
        if (unit != null && card != null) {
            val matchingSkill = unit.skills.firstOrNull { it.name.equals(card.skillName, ignoreCase = true) }
            val isMastered = status == com.example.domain.ai.FlashcardRecallStatus.MASTERED
            recordUnifiedStruggle(
                courseId = updated.id,
                skillId = matchingSkill?.id,
                conceptName = card.skillName.ifBlank { unit.title },
                discipline = updated.discipline.label,
                topic = "${updated.courseTitle} · ${unit.title}",
                source = StruggleSource.FLASHCARD_RECALL,
                isCorrect = isMastered,
                wasIndependent = true,
                misconception = if (!isMastered) "Flashcard recall gap (${card.cardType})" else null
            )
        }
        return updated
    }
}
