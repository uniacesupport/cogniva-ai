package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.local.AcademicKnowledgeSeed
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
import com.example.domain.ai.CognivaAiGateway
import com.example.domain.ai.StepChoicesResult
import com.example.domain.model.AdaptiveRecommendation
import com.example.domain.model.AttachmentInfo
import com.example.domain.model.ConceptMasterySummary
import com.example.domain.model.DialogueMessageType
import com.example.domain.model.DialogueRole
import com.example.domain.model.Discipline
import com.example.domain.model.HintLevel
import com.example.domain.model.ResponseClassification
import com.example.domain.model.SessionState
import com.example.domain.model.VerificationStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

private const val REPO_TAG = "CognivaRepository"

class CognivaRepository(
    private val dao: CognivaDao,
    val aiGateway: CognivaAiGateway,
    private val firestoreSync: FirestoreSyncRepository? = null
) {
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncChannel = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    init {
        if (firestoreSync != null) {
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
        if (firestoreSync == null) return
        syncChannel.trySend(block)
    }

    suspend fun clearUserScopedLocalCache() {
        dao.clearAllSessions()
        dao.clearCustomKnowledge()
    }

    suspend fun syncRemoteStateOnSignIn(displayName: String?): Result<Unit> {
        val sync = firestoreSync ?: return Result.success(Unit)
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
        return result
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

    suspend fun ensureSeededKnowledgeBase() {
        if (dao.countKnowledgeComponents() == 0) {
            dao.insertKnowledgeComponents(AcademicKnowledgeSeed.verifiedComponents())
            dao.insertAuditLog(
                AuditLogEntity(
                    category = "KNOWLEDGE_BASE",
                    eventName = "Initial Verified Seed Loaded",
                    verificationStatus = VerificationStatus.VERIFIED.name,
                    detail = "Loaded ${AcademicKnowledgeSeed.verifiedComponents().size} textbook-referenced university Knowledge Components."
                )
            )
        }
    }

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

    suspend fun createSessionFromInput(
        context: Context? = null,
        problemText: String,
        attachment: AttachmentInfo?,
        selectedDiscipline: Discipline?,
        university: String?,
        faculty: String?,
        course: String?
    ): TutoringSessionEntity {
        ensureSeededKnowledgeBase()

        val extractionResult = attachment?.let { aiGateway.extractAttachment(context, it) }
        val effectiveText = problemText.trim()
            .ifBlank { extractionResult?.extractedText?.trim().orEmpty() }
        val matchedKc = if (effectiveText.isNotBlank()) {
            findBestKnowledgeMatch(effectiveText, selectedDiscipline)
        } else null

        val sessionId = "sess_${UUID.randomUUID().toString().take(10)}"
        val now = System.currentTimeMillis()

        val requiresConfirmation = effectiveText.isBlank() || attachment != null
        val initialState = if (requiresConfirmation) {
            SessionState.INPUT_VALIDATION
        } else {
            SessionState.PROBLEM_CONFIRMED
        }

        val plan = if (!requiresConfirmation && effectiveText.isNotBlank()) {
            aiGateway.buildGuidedProblemPlan(effectiveText, selectedDiscipline, matchedKc)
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
            extractionStatus = extractionResult?.status?.name ?: VerificationStatus.VERIFIED.name,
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
            insertStep1TutorPrompt(remoteSessionToCreate, plan)
        }

        dao.insertAuditLog(
            AuditLogEntity(
                category = "SESSION_LIFECYCLE",
                eventName = "Session Created ($initialState)",
                verificationStatus = remoteSessionToCreate.aiCapabilityStatus,
                detail = "Session $sessionId initialized. Attachment=${attachment != null}, OCR=${remoteSessionToCreate.extractionStatus}."
            )
        )

        return remoteSessionToCreate
    }

    suspend fun confirmProblemStatement(
        sessionId: String,
        confirmedText: String,
        discipline: Discipline
    ) {
        val existing = dao.getSessionById(sessionId) ?: return
        val cleanText = confirmedText.trim()
        if (cleanText.isEmpty()) return

        val matchedKc = findBestKnowledgeMatch(cleanText, discipline)
        val plan = aiGateway.buildGuidedProblemPlan(cleanText, discipline, matchedKc)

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

        insertStep1TutorPrompt(transitioned, plan)
    }

    private suspend fun persistPlanStepsAndTransitionSession(
        session: TutoringSessionEntity,
        plan: com.example.domain.ai.GuidedProblemPlan
    ): TutoringSessionEntity {
        val stepEntities = plan.steps.map { bp ->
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
                knowledgeComponentId = bp.knowledgeComponentId,
                verificationStatus = bp.verificationStatus.name
            )
        }
        dao.insertSteps(stepEntities)

        val transitioned = session.copy(
            sessionState = SessionState.WAITING_FOR_STUDENT.name,
            currentStepIndex = 0,
            totalSteps = stepEntities.size,
            updatedAt = System.currentTimeMillis()
        )
        dao.updateSession(transitioned)
        return transitioned
    }

    private suspend fun insertStep1TutorPrompt(
        session: TutoringSessionEntity,
        plan: com.example.domain.ai.GuidedProblemPlan
    ) {
        val firstStep = dao.getStepsForSession(session.id).firstOrNull()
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
        }
    }

    suspend fun submitStudentResponse(sessionId: String, responseText: String) {
        val session = dao.getSessionById(sessionId) ?: return
        val trimmed = responseText.trim()
        if (trimmed.isEmpty()) return

        // Detect natural-language "Why did we do that?" questions automatically!
        val lower = trimmed.lowercase(Locale.ROOT)
        val isClarificationQuestion = listOf(
            "why did we", "why do we", "where did", "why is the",
            "why use", "explain why", "don't understand why", "why did you"
        ).any { lower.contains(it) }

        if (isClarificationQuestion &&
            session.sessionState != SessionState.CLARIFICATION_REQUESTED.name &&
            session.sessionState != SessionState.INDEPENDENT_CHECK.name &&
            session.sessionState != SessionState.SESSION_COMPLETED.name
        ) {
            requestClarification(sessionId, trimmed)
            return
        }

        // If currently resolving a "Why did we do that?" comprehension check:
        if (session.sessionState == SessionState.CLARIFICATION_REQUESTED.name) {
            handleClarificationComprehensionResponse(session, trimmed)
            return
        }

        // If currently in Stage 6 Independent Check:
        if (session.sessionState == SessionState.INDEPENDENT_CHECK.name) {
            handleIndependentCheckResponse(session, trimmed)
            return
        }

        val steps = dao.getStepsForSession(sessionId)
        val currentStep = steps.getOrNull(session.currentStepIndex) ?: return

        val recentDialogue = dao.getDialogueForSession(sessionId)
            .filter { it.role != DialogueRole.SYSTEM_NOTICE.name }
            .takeLast(6)
            .map { "${it.role}: ${it.content}" }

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

        val matchedKc = currentStep.knowledgeComponentId?.let { dao.getKnowledgeComponentById(it) }
        val eval = aiGateway.evaluateStudentReasoning(
            step = currentStep,
            studentResponse = trimmed,
            problemText = session.confirmedProblemText.ifBlank { session.rawInputText },
            matchedKnowledge = matchedKc,
            recentDialogue = recentDialogue
        )

        // Record genuine LearningAttemptEntity if it was a meaningful attempt
        if (eval.classification != ResponseClassification.NO_MEANINGFUL_ATTEMPT &&
            eval.classification != ResponseClassification.UNCLEAR
        ) {
            val usedHint = currentStep.hintsUsedForStep > 0
            insertAndSyncLearningAttempt(
                LearningAttemptEntity(
                    sessionId = sessionId,
                    knowledgeComponentId = currentStep.knowledgeComponentId ?: "kc_general",
                    conceptName = matchedKc?.conceptName ?: session.topic,
                    discipline = session.discipline,
                    topic = session.topic,
                    isEligibleIndependent = !usedHint,
                    isCorrect = eval.classification == ResponseClassification.CORRECT,
                    usedHint = usedHint,
                    maxHintLevel = currentStep.hintsUsedForStep,
                    clarificationRequested = false,
                    misconceptionTag = eval.diagnosedMisconception
                )
            )
        }

        if (eval.shouldAdvanceStep) {
            val completedStep = currentStep.copy(
                completed = true,
                completedIndependently = currentStep.hintsUsedForStep == 0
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
                insertAndSyncDialogueTurn(
                    DialogueTurnEntity(
                        sessionId = sessionId,
                        role = DialogueRole.TUTOR.name,
                        messageType = DialogueMessageType.EVALUATION_FEEDBACK.name,
                        content = eval.feedbackText,
                        classification = eval.classification.name,
                        stepIndex = currentStep.stepIndex,
                        knowledgeComponentId = currentStep.knowledgeComponentId,
                        verificationStatus = eval.verificationStatus.name,
                        isSampleGuidance = eval.isSampleGuidance
                    )
                )
            } else {
                // Transition to Stage 6: Context-driven Independent Verification
                val updated = session.copy(
                    sessionState = SessionState.INDEPENDENT_CHECK.name,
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
                        content = "${eval.feedbackText}\n\n" +
                            "Stage 6 · Independent Verification:\n" +
                            promptResult.promptText,
                        classification = eval.classification.name,
                        stepIndex = currentStep.stepIndex,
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
            val nextState = if (eval.classification == ResponseClassification.INCORRECT) {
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
                    classification = eval.classification.name,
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
        responseText: String
    ) {
        insertAndSyncDialogueTurn(
            DialogueTurnEntity(
                sessionId = session.id,
                role = DialogueRole.STUDENT.name,
                messageType = DialogueMessageType.STUDENT_ATTEMPT.name,
                content = responseText,
                classification = null,
                stepIndex = session.pausedStepIndex ?: session.currentStepIndex,
                knowledgeComponentId = session.activeKnowledgeComponentId,
                verificationStatus = VerificationStatus.VERIFIED.name,
                isSampleGuidance = false
            )
        )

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
        responseText: String
    ) {
        val lastVerificationQuestion = dao.getDialogueForSession(session.id)
            .lastOrNull {
                it.role == DialogueRole.TUTOR.name &&
                    it.messageType == DialogueMessageType.INDEPENDENT_VERIFICATION.name
            }?.content.orEmpty()

        insertAndSyncDialogueTurn(
            DialogueTurnEntity(
                sessionId = session.id,
                role = DialogueRole.STUDENT.name,
                messageType = DialogueMessageType.STUDENT_ATTEMPT.name,
                content = responseText,
                classification = null,
                stepIndex = session.currentStepIndex,
                knowledgeComponentId = session.activeKnowledgeComponentId,
                verificationStatus = VerificationStatus.VERIFIED.name,
                isSampleGuidance = false
            )
        )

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
                    stepIndex = session.currentStepIndex,
                    knowledgeComponentId = session.activeKnowledgeComponentId,
                    verificationStatus = checkEval.verificationStatus.name,
                    isSampleGuidance = checkEval.isSampleGuidance
                )
            )
            return
        }

        val allIndependent = steps.all { it.hintsUsedForStep == 0 } && session.hintsUsedCount == 0

        val updatedSession = session.copy(
            sessionState = SessionState.SESSION_COMPLETED.name,
            independentCompleted = allIndependent,
            updatedAt = System.currentTimeMillis()
        )
        dao.updateSession(updatedSession)
        syncSessionRemote(updatedSession)

        insertAndSyncLearningAttempt(
            LearningAttemptEntity(
                sessionId = session.id,
                knowledgeComponentId = session.activeKnowledgeComponentId ?: "kc_general",
                conceptName = kc?.conceptName ?: session.topic,
                discipline = session.discipline,
                topic = session.topic,
                isEligibleIndependent = allIndependent,
                isCorrect = true,
                usedHint = !allIndependent,
                maxHintLevel = if (allIndependent) 0 else 1,
                clarificationRequested = session.clarificationCount > 0,
                misconceptionTag = null
            )
        )

        val completionLabel = if (allIndependent) {
            "Completed Independently (Zero Hints Used)"
        } else {
            "Completed with Guided Hints (${session.hintsUsedCount} hint(s) recorded as Assisted Performance)"
        }

        insertAndSyncDialogueTurn(
            DialogueTurnEntity(
                sessionId = session.id,
                role = DialogueRole.TUTOR.name,
                messageType = DialogueMessageType.INDEPENDENT_VERIFICATION.name,
                content = "${checkEval.feedbackText}\n\nSession Complete · $completionLabel",
                classification = ResponseClassification.CORRECT.name,
                stepIndex = session.currentStepIndex,
                knowledgeComponentId = session.activeKnowledgeComponentId,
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

        dao.updateStep(currentStep.copy(hintsUsedForStep = nextLevelNum))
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

        return aiGateway.generateStepChoices(
            problemText = session.confirmedProblemText.ifBlank { session.rawInputText },
            currentStep = currentStep,
            matchedKnowledge = matchedKc,
            recentDialogue = recentDialogue
        )
    }

    suspend fun revealCurrentStep(sessionId: String) {
        val session = dao.getSessionById(sessionId) ?: return
        if (session.sessionState == SessionState.SESSION_COMPLETED.name ||
            session.sessionState == SessionState.INPUT_VALIDATION.name ||
            session.sessionState == SessionState.INDEPENDENT_CHECK.name
        ) return

        val steps = dao.getStepsForSession(sessionId)
        val currentStep = steps.getOrNull(session.currentStepIndex) ?: return
        val matchedKc = currentStep.knowledgeComponentId?.let { dao.getKnowledgeComponentById(it) }

        dao.updateStep(
            currentStep.copy(
                completed = true,
                completedIndependently = false,
                hintsUsedForStep = 5
            )
        )

        dao.insertHintEvent(
            HintEventEntity(
                sessionId = sessionId,
                stepIndex = currentStep.stepIndex,
                hintLevel = HintLevel.FULL_EXPLANATION.level,
                hintText = currentStep.fullExplanation,
                knowledgeComponentId = currentStep.knowledgeComponentId
            )
        )

        insertAndSyncLearningAttempt(
            LearningAttemptEntity(
                sessionId = sessionId,
                knowledgeComponentId = currentStep.knowledgeComponentId ?: "kc_general",
                conceptName = matchedKc?.conceptName ?: session.topic,
                discipline = session.discipline,
                topic = session.topic,
                isEligibleIndependent = false,
                isCorrect = false,
                usedHint = true,
                maxHintLevel = HintLevel.FULL_EXPLANATION.level,
                clarificationRequested = false,
                misconceptionTag = "Step revealed"
            )
        )

        insertAndSyncDialogueTurn(
            DialogueTurnEntity(
                sessionId = sessionId,
                role = DialogueRole.TUTOR.name,
                messageType = DialogueMessageType.HINT.name,
                content = "Step ${currentStep.stepIndex + 1} Revealed · ${currentStep.title}\n${currentStep.fullExplanation}",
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
                    content = "Stage 6 · Independent Verification:\n${promptResult.promptText}",
                    classification = null,
                    stepIndex = currentStep.stepIndex,
                    knowledgeComponentId = currentStep.knowledgeComponentId,
                    verificationStatus = promptResult.verificationStatus.name,
                    isSampleGuidance = promptResult.isSampleGuidance
                )
            )
        }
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
            val independent = group.filter { it.isEligibleIndependent }
            val assisted = group.filter { !it.isEligibleIndependent }
            ConceptMasterySummary(
                knowledgeComponentId = kcId,
                conceptName = kc?.conceptName ?: group.first().conceptName,
                discipline = kc?.discipline ?: group.first().discipline,
                topic = kc?.topic ?: group.first().topic,
                eligibleIndependentAttempts = independent.size,
                independentlyCorrect = independent.count { it.isCorrect },
                assistedAttempts = assisted.size,
                assistedCorrect = assisted.count { it.isCorrect },
                clarificationRequests = group.count { it.clarificationRequested },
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
}
