package com.example.ui.viewmodel

import com.example.data.local.entity.KnowledgeComponentEntity
import com.example.data.repository.CognivaRepository
import com.example.domain.ai.CognivaCourse
import com.example.domain.ai.CourseCurriculumSkill
import com.example.domain.ai.CourseCurriculumUnit
import com.example.domain.model.AdaptiveQuizEngine
import com.example.domain.model.ConceptMasterySummary
import com.example.domain.model.ConceptStruggleProfile
import com.example.domain.model.Discipline
import com.example.domain.model.PracticeQuizQuestion
import com.example.domain.model.QuizConfiguration
import com.example.domain.model.QuizDifficultyLevel
import com.example.domain.model.QuizEvaluationResult
import com.example.domain.model.QuizMode
import com.example.domain.model.QuizQuestionAnswer
import com.example.domain.model.QuizQuestionFormat
import com.example.domain.model.QuizQuestionTypePreference
import com.example.domain.model.QuizScopeContext
import com.example.domain.model.QuizScopeType
import com.example.domain.model.QuizSessionSummary
import com.example.domain.model.VerificationStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface PracticeQuizFlowState {
    data object Idle : PracticeQuizFlowState

    data class Setup(
        val scope: QuizScopeContext,
        val config: QuizConfiguration,
        val recommendedMode: QuizMode
    ) : PracticeQuizFlowState

    data class Active(
        val sessionId: String,
        val scope: QuizScopeContext,
        val config: QuizConfiguration,
        val questions: List<PracticeQuizQuestion>,
        val currentIndex: Int,
        val answers: Map<String, QuizQuestionAnswer>,
        val evaluations: Map<String, QuizEvaluationResult>,
        val currentDifficulty: QuizDifficultyLevel,
        val lastDifficultyDelta: Int = 0,
        val isGeneratingNext: Boolean = false,
        val isEvaluating: Boolean = false,
        val isSubmittingExam: Boolean = false,
        val errorMessage: String? = null,
        val elapsedSeconds: Int = 0,
        val remainingExamSeconds: Int = 0,
        val hintRevealedIds: Set<String> = emptySet()
    ) : PracticeQuizFlowState {
        val currentQuestion: PracticeQuizQuestion?
            get() = questions.getOrNull(currentIndex)
    }

    data class Summary(
        val scope: QuizScopeContext,
        val config: QuizConfiguration,
        val questions: List<PracticeQuizQuestion>,
        val answers: Map<String, QuizQuestionAnswer>,
        val evaluations: Map<String, QuizEvaluationResult>,
        val summary: QuizSessionSummary,
        val masteryMarked: Boolean = false
    ) : PracticeQuizFlowState
}

class PracticeQuizController(
    private val repository: CognivaRepository,
    private val coroutineScope: CoroutineScope,
    private val onMarkSkillMastered: (courseId: String, skillId: String) -> Unit
) {
    private val _state = MutableStateFlow<PracticeQuizFlowState>(PracticeQuizFlowState.Idle)
    val state: StateFlow<PracticeQuizFlowState> = _state.asStateFlow()

    private var timerJob: Job? = null
    private var generationJob: Job? = null
    private var prefetchJob: Job? = null
    private var prefetchedQuestion: PracticeQuizQuestion? = null

    fun openLessonQuiz(
        course: CognivaCourse,
        unit: CourseCurriculumUnit,
        skill: CourseCurriculumSkill,
        knowledgeComponents: List<KnowledgeComponentEntity>,
        conceptMastery: List<ConceptMasterySummary>,
        loggedMistakes: List<String>
    ) {
        val matchingKc = knowledgeComponents.firstOrNull {
            it.conceptName.equals(skill.name, ignoreCase = true) ||
                it.conceptName.contains(skill.name, ignoreCase = true) ||
                skill.name.contains(it.conceptName, ignoreCase = true)
        }
        val matchingSummaries = conceptMastery.filter { summary ->
            (matchingKc != null && summary.knowledgeComponentId == matchingKc.id) ||
                summary.conceptName.equals(skill.name, ignoreCase = true)
        }
        val relevantMistakes = loggedMistakes.filter { mistake ->
            mistake.contains(skill.name, ignoreCase = true) ||
                (matchingKc != null && mistake.contains(matchingKc.topic, ignoreCase = true))
        }
        val snapshot = AdaptiveQuizEngine.buildMasterySnapshot(
            summaries = matchingSummaries,
            loggedMisconceptions = relevantMistakes,
            isCourseSkillMastered = skill.id in course.masteredSkillIds
        )
        val digest = AdaptiveQuizEngine.buildLessonContentDigest(
            skillName = skill.name,
            skillDescription = skill.description,
            lesson = skill.lesson
        )
        val scope = QuizScopeContext(
            scopeType = QuizScopeType.LESSON,
            title = skill.name,
            subtitle = "UNIT ${unit.unitNumber}: ${unit.title}",
            discipline = course.discipline,
            courseId = course.id,
            unitId = unit.id,
            skillId = skill.id,
            knowledgeComponentIds = listOfNotNull(matchingKc?.id),
            conceptNames = listOf(skill.name),
            contentDigest = digest,
            masterySnapshot = snapshot
        )
        showSetup(scope)
    }

    fun openUnitQuiz(
        course: CognivaCourse,
        unit: CourseCurriculumUnit,
        knowledgeComponents: List<KnowledgeComponentEntity>,
        conceptMastery: List<ConceptMasterySummary>,
        loggedMistakes: List<String>
    ) {
        val skillNames = unit.skills.map { it.name }
        val matchingKcs = knowledgeComponents.filter { kc ->
            skillNames.any { name ->
                kc.conceptName.equals(name, ignoreCase = true) ||
                    kc.conceptName.contains(name, ignoreCase = true)
            }
        }
        val matchingIds = matchingKcs.map { it.id }.toSet()
        val matchingSummaries = conceptMastery.filter { summary ->
            summary.knowledgeComponentId in matchingIds ||
                skillNames.any { it.equals(summary.conceptName, ignoreCase = true) }
        }
        val allUnitSkillsMastered = unit.skills.isNotEmpty() &&
            unit.skills.all { it.id in course.masteredSkillIds }
        val snapshot = AdaptiveQuizEngine.buildMasterySnapshot(
            summaries = matchingSummaries,
            loggedMisconceptions = loggedMistakes,
            isCourseSkillMastered = allUnitSkillsMastered
        )
        val scope = QuizScopeContext(
            scopeType = QuizScopeType.UNIT,
            title = "Unit ${unit.unitNumber}: ${unit.title}",
            subtitle = course.courseTitle,
            discipline = course.discipline,
            courseId = course.id,
            unitId = unit.id,
            knowledgeComponentIds = matchingKcs.map { it.id },
            conceptNames = skillNames,
            contentDigest = AdaptiveQuizEngine.buildUnitContentDigest(unit),
            masterySnapshot = snapshot
        )
        showSetup(scope)
    }

    fun openMasteryFocusQuiz(
        conceptMastery: List<ConceptMasterySummary>,
        knowledgeComponents: List<KnowledgeComponentEntity>,
        loggedMistakes: List<String>,
        fallbackDiscipline: Discipline = Discipline.MATHEMATICS,
        initialMode: QuizMode? = null
    ) {
        val prioritized = conceptMastery
            .sortedBy { it.independentSuccessRate ?: 0.0 }
            .take(5)
        val targetKcs = if (prioritized.isNotEmpty()) {
            prioritized.mapNotNull { sum -> knowledgeComponents.firstOrNull { it.id == sum.knowledgeComponentId } }
        } else {
            knowledgeComponents.take(5)
        }
        val conceptNames = prioritized.map { it.conceptName }
            .ifEmpty { targetKcs.map { it.conceptName } }
            .ifEmpty { listOf("Core ${fallbackDiscipline.label}") }
        val resolvedDiscipline = targetKcs.firstOrNull()?.discipline?.let { label ->
            Discipline.entries.firstOrNull { it.label.equals(label, ignoreCase = true) }
        } ?: fallbackDiscipline
        val digest = buildString {
            if (targetKcs.isNotEmpty()) {
                targetKcs.forEach { kc ->
                    appendLine("- ${kc.conceptName}: ${kc.definition.ifBlank { kc.conceptualExplanation }.take(280)}")
                    if (kc.formula.isNotBlank() && kc.formula != "N/A") {
                        appendLine("  Formula: ${kc.formula}")
                    }
                    if (kc.commonMisconceptions.isNotBlank()) {
                        appendLine("  Pitfalls: ${kc.commonMisconceptions.take(180)}")
                    }
                }
            } else {
                appendLine("Diagnostic focus across ${resolvedDiscipline.label} fundamentals.")
            }
        }.trim().take(3600)
        val snapshot = AdaptiveQuizEngine.buildMasterySnapshot(
            summaries = prioritized,
            loggedMisconceptions = loggedMistakes,
            isCourseSkillMastered = false
        )
        val scope = QuizScopeContext(
            scopeType = QuizScopeType.MASTERY_FOCUS,
            title = if (prioritized.isNotEmpty()) "Weakest Areas Review" else "${resolvedDiscipline.label} Diagnostic",
            subtitle = if (conceptNames.size > 1) "${conceptNames.size} tracked concepts" else conceptNames.first(),
            discipline = resolvedDiscipline,
            knowledgeComponentIds = targetKcs.map { it.id },
            conceptNames = conceptNames,
            contentDigest = digest,
            masterySnapshot = snapshot
        )
        showSetup(scope, initialMode = initialMode)
    }

    fun openTargetedMistakeQuiz(
        profile: ConceptStruggleProfile,
        knowledgeComponents: List<KnowledgeComponentEntity>,
        courses: List<CognivaCourse>,
        conceptMastery: List<ConceptMasterySummary>
    ) {
        val resolvedDiscipline = Discipline.entries.firstOrNull {
            it.label.equals(profile.discipline, ignoreCase = true)
        } ?: Discipline.MATHEMATICS
        val matchedKcs = knowledgeComponents.filter {
            it.conceptName.equals(profile.conceptName, ignoreCase = true) ||
                it.conceptName.contains(profile.conceptName, ignoreCase = true) ||
                profile.conceptName.contains(it.conceptName, ignoreCase = true)
        }
        val matchedSummaries = conceptMastery.filter {
            it.conceptName.equals(profile.conceptName, ignoreCase = true) ||
                matchedKcs.any { kc -> kc.id == it.knowledgeComponentId }
        }
        var matchedCourseId: String? = null
        var matchedUnitId: String? = null
        var matchedSkillId: String? = null
        var lessonDigest = ""
        loop@ for (course in courses) {
            for (unit in course.units) {
                val skill = unit.skills.firstOrNull {
                    it.name.equals(profile.conceptName, ignoreCase = true) ||
                        it.name.contains(profile.conceptName, ignoreCase = true)
                }
                if (skill != null) {
                    matchedCourseId = course.id
                    matchedUnitId = unit.id
                    matchedSkillId = skill.id
                    lessonDigest = AdaptiveQuizEngine.buildLessonContentDigest(
                        skillName = skill.name,
                        skillDescription = skill.description,
                        lesson = skill.lesson
                    )
                    break@loop
                }
            }
        }
        val kcDigest = buildString {
            if (lessonDigest.isNotBlank()) appendLine(lessonDigest)
            matchedKcs.take(3).forEach { kc ->
                appendLine("- ${kc.conceptName}: ${kc.definition.ifBlank { kc.conceptualExplanation }.take(280)}")
                if (kc.formula.isNotBlank() && kc.formula != "N/A") appendLine("  Formula: ${kc.formula}")
                if (kc.commonMisconceptions.isNotBlank()) appendLine("  Pitfalls: ${kc.commonMisconceptions.take(200)}")
            }
            if (profile.topMisconceptions.isNotEmpty()) {
                appendLine("Student's observed misconceptions to eliminate:")
                profile.topMisconceptions.forEach { appendLine("* $it") }
            }
        }.trim().take(3600).ifBlank {
            "Targeted mistake revision for ${profile.conceptName} (${profile.dominantErrorCategory.label})."
        }
        val snapshot = AdaptiveQuizEngine.buildMasterySnapshot(
            summaries = matchedSummaries,
            loggedMisconceptions = profile.topMisconceptions,
            isCourseSkillMastered = false
        )
        val scope = QuizScopeContext(
            scopeType = QuizScopeType.MISTAKE_REVISION,
            title = "Mistake Revision · ${profile.conceptName}",
            subtitle = "${profile.dominantErrorCategory.label} · ${profile.errorCount} mistake${if (profile.errorCount == 1) "" else "s"} logged",
            discipline = resolvedDiscipline,
            courseId = matchedCourseId,
            unitId = matchedUnitId,
            skillId = matchedSkillId,
            knowledgeComponentIds = matchedKcs.map { it.id },
            conceptNames = listOf(profile.conceptName),
            contentDigest = kcDigest,
            masterySnapshot = snapshot,
            targetedErrorCategory = profile.dominantErrorCategory.label,
            targetedMisconceptions = profile.topMisconceptions
        )
        showSetup(scope)
    }

    fun openQuickDailyRevisionQuiz(
        struggleProfiles: List<ConceptStruggleProfile>,
        knowledgeComponents: List<KnowledgeComponentEntity>,
        courses: List<CognivaCourse>,
        conceptMastery: List<ConceptMasterySummary>,
        fallbackDiscipline: Discipline = Discipline.MATHEMATICS
    ) {
        val weakProfiles = struggleProfiles.filter { it.needsAttention }.take(3)
        if (weakProfiles.size == 1) {
            openTargetedMistakeQuiz(weakProfiles.first(), knowledgeComponents, courses, conceptMastery)
            return
        }
        if (weakProfiles.isEmpty()) {
            openMasteryFocusQuiz(
                conceptMastery = conceptMastery,
                knowledgeComponents = knowledgeComponents,
                loggedMistakes = emptyList(),
                fallbackDiscipline = fallbackDiscipline
            )
            return
        }
        val conceptNames = weakProfiles.map { it.conceptName }
        val misconceptions = weakProfiles.flatMap { it.topMisconceptions }.distinct().take(6)
        val matchedKcs = knowledgeComponents.filter { kc ->
            conceptNames.any { name -> kc.conceptName.equals(name, ignoreCase = true) || kc.conceptName.contains(name, ignoreCase = true) }
        }
        val matchedSummaries = conceptMastery.filter { s ->
            conceptNames.any { it.equals(s.conceptName, ignoreCase = true) } || matchedKcs.any { it.id == s.knowledgeComponentId }
        }
        val resolvedDiscipline = Discipline.entries.firstOrNull {
            it.label.equals(weakProfiles.first().discipline, ignoreCase = true)
        } ?: fallbackDiscipline
        val digest = buildString {
            weakProfiles.forEach { wp ->
                appendLine("- ${wp.conceptName} (${wp.dominantErrorCategory.label}, ${wp.errorCount} errors)")
                wp.topMisconceptions.take(2).forEach { m -> appendLine("  Misconception: $m") }
            }
            matchedKcs.take(4).forEach { kc ->
                appendLine("Reference · ${kc.conceptName}: ${kc.definition.ifBlank { kc.conceptualExplanation }.take(220)}")
                if (kc.formula.isNotBlank() && kc.formula != "N/A") appendLine("  Formula: ${kc.formula}")
            }
        }.trim().take(3600)
        val snapshot = AdaptiveQuizEngine.buildMasterySnapshot(
            summaries = matchedSummaries,
            loggedMisconceptions = misconceptions,
            isCourseSkillMastered = false
        )
        val scope = QuizScopeContext(
            scopeType = QuizScopeType.MISTAKE_REVISION,
            title = "Daily Mistake Revision",
            subtitle = conceptNames.joinToString(" · "),
            discipline = resolvedDiscipline,
            knowledgeComponentIds = matchedKcs.map { it.id },
            conceptNames = conceptNames,
            contentDigest = digest,
            masterySnapshot = snapshot,
            targetedErrorCategory = weakProfiles.first().dominantErrorCategory.label,
            targetedMisconceptions = misconceptions
        )
        showSetup(scope)
    }

    private fun showSetup(scope: QuizScopeContext, initialMode: QuizMode? = null) {
        cancelJobs()
        val recommended = AdaptiveQuizEngine.computeRecommendedMode(scope.masterySnapshot)
        val chosenMode = initialMode ?: recommended
        val defaultCount = if (chosenMode == QuizMode.EXAM) 5 else AdaptiveQuizEngine.computeDefaultQuestionCount(scope.scopeType)
        val initialDiff = AdaptiveQuizEngine.computeInitialDifficulty(scope.masterySnapshot)
        val defaultType = QuizQuestionTypePreference.MIXED
        val config = QuizConfiguration(
            mode = chosenMode,
            questionCount = defaultCount,
            questionType = defaultType,
            examTimerSeconds = AdaptiveQuizEngine.computeExamTimerSeconds(defaultCount, defaultType, initialDiff)
        )
        _state.value = PracticeQuizFlowState.Setup(
            scope = scope,
            config = config,
            recommendedMode = recommended
        )
    }

    fun updateMode(mode: QuizMode) {
        val setup = _state.value as? PracticeQuizFlowState.Setup ?: return
        val diff = AdaptiveQuizEngine.computeInitialDifficulty(setup.scope.masterySnapshot)
        _state.value = setup.copy(
            config = setup.config.copy(
                mode = mode,
                examTimerSeconds = AdaptiveQuizEngine.computeExamTimerSeconds(
                    setup.config.questionCount,
                    setup.config.questionType,
                    diff
                )
            )
        )
    }

    fun updateQuestionCount(count: Int) {
        val setup = _state.value as? PracticeQuizFlowState.Setup ?: return
        val diff = AdaptiveQuizEngine.computeInitialDifficulty(setup.scope.masterySnapshot)
        _state.value = setup.copy(
            config = setup.config.copy(
                questionCount = count,
                examTimerSeconds = AdaptiveQuizEngine.computeExamTimerSeconds(
                    count,
                    setup.config.questionType,
                    diff
                )
            )
        )
    }

    fun updateQuestionType(type: QuizQuestionTypePreference) {
        val setup = _state.value as? PracticeQuizFlowState.Setup ?: return
        val diff = AdaptiveQuizEngine.computeInitialDifficulty(setup.scope.masterySnapshot)
        _state.value = setup.copy(
            config = setup.config.copy(
                questionType = type,
                examTimerSeconds = AdaptiveQuizEngine.computeExamTimerSeconds(
                    setup.config.questionCount,
                    type,
                    diff
                )
            )
        )
    }

    fun startQuiz() {
        val setup = _state.value as? PracticeQuizFlowState.Setup ?: return
        launchSession(setup.scope, setup.config)
    }

    fun retakeQuiz() {
        val summary = _state.value as? PracticeQuizFlowState.Summary ?: return
        showSetup(summary.scope)
    }

    private fun launchSession(scope: QuizScopeContext, config: QuizConfiguration) {
        cancelJobs()
        val sessionId = "quiz_sess_${System.currentTimeMillis()}"
        val initialDiff = AdaptiveQuizEngine.computeInitialDifficulty(scope.masterySnapshot)
        _state.value = PracticeQuizFlowState.Active(
            sessionId = sessionId,
            scope = scope,
            config = config,
            questions = emptyList(),
            currentIndex = 0,
            answers = emptyMap(),
            evaluations = emptyMap(),
            currentDifficulty = initialDiff,
            isGeneratingNext = true,
            remainingExamSeconds = config.examTimerSeconds
        )
        startTimer()
        generateQuestionAt(index = 0, difficulty = initialDiff)
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = coroutineScope.launch {
            while (true) {
                delay(1000L)
                val curr = _state.value as? PracticeQuizFlowState.Active ?: break
                if (curr.isSubmittingExam) continue
                val nextElapsed = curr.elapsedSeconds + 1
                val nextRemaining = if (curr.config.mode == QuizMode.EXAM) {
                    (curr.remainingExamSeconds - 1).coerceAtLeast(0)
                } else {
                    curr.remainingExamSeconds
                }
                _state.value = curr.copy(
                    elapsedSeconds = nextElapsed,
                    remainingExamSeconds = nextRemaining
                )
                if (curr.config.mode == QuizMode.EXAM && nextRemaining == 0 && curr.questions.isNotEmpty()) {
                    submitExam()
                    break
                }
            }
        }
    }

    private fun generateQuestionAt(index: Int, difficulty: QuizDifficultyLevel) {
        val active = _state.value as? PracticeQuizFlowState.Active ?: return
        // Reuse prefetched question if it matches index & mode is non-adaptive
        val cached = prefetchedQuestion
        if (cached != null && cached.index == index && active.config.mode != QuizMode.ADAPTIVE) {
            prefetchedQuestion = null
            val updated = active.copy(
                questions = active.questions + cached,
                currentIndex = index,
                isGeneratingNext = false,
                errorMessage = null
            )
            _state.value = updated
            if (index + 1 < active.config.questionCount) {
                prefetchNextQuestion(index + 1, updated.currentDifficulty)
            }
            return
        }

        generationJob?.cancel()
        generationJob = coroutineScope.launch {
            val currentState = _state.value as? PracticeQuizFlowState.Active ?: return@launch
            _state.value = currentState.copy(isGeneratingNext = true, errorMessage = null)
            try {
                val format = AdaptiveQuizEngine.resolveQuestionFormat(
                    preference = currentState.config.questionType,
                    questionIndex = index,
                    difficulty = difficulty
                )
                val result = repository.generatePracticeQuizQuestion(
                    scope = currentState.scope,
                    config = currentState.config,
                    questionIndex = index,
                    format = format,
                    difficulty = difficulty,
                    previousPrompts = currentState.questions.map { it.prompt }
                )
                val latest = _state.value as? PracticeQuizFlowState.Active ?: return@launch
                if (result.success && result.question != null) {
                    val updatedList = latest.questions.toMutableList()
                    if (index < updatedList.size) {
                        updatedList[index] = result.question
                    } else {
                        updatedList.add(result.question)
                    }
                    _state.value = latest.copy(
                        questions = updatedList,
                        currentIndex = index,
                        isGeneratingNext = false,
                        errorMessage = null
                    )
                    if (latest.config.mode != QuizMode.ADAPTIVE && index + 1 < latest.config.questionCount) {
                        prefetchNextQuestion(index + 1, latest.currentDifficulty)
                    }
                } else {
                    _state.value = latest.copy(
                        isGeneratingNext = false,
                        errorMessage = result.errorMessage ?: "Unable to generate this question right now."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val latest = _state.value as? PracticeQuizFlowState.Active ?: return@launch
                _state.value = latest.copy(
                    isGeneratingNext = false,
                    errorMessage = e.localizedMessage ?: "Generation failed. Please retry."
                )
            }
        }
    }

    private fun prefetchNextQuestion(nextIndex: Int, difficulty: QuizDifficultyLevel) {
        prefetchJob?.cancel()
        prefetchJob = coroutineScope.launch {
            val latest = _state.value as? PracticeQuizFlowState.Active ?: return@launch
            if (latest.config.mode == QuizMode.ADAPTIVE) return@launch
            try {
                val format = AdaptiveQuizEngine.resolveQuestionFormat(
                    preference = latest.config.questionType,
                    questionIndex = nextIndex,
                    difficulty = difficulty
                )
                val result = repository.generatePracticeQuizQuestion(
                    scope = latest.scope,
                    config = latest.config,
                    questionIndex = nextIndex,
                    format = format,
                    difficulty = difficulty,
                    previousPrompts = latest.questions.map { it.prompt }
                )
                if (result.success && result.question != null) {
                    prefetchedQuestion = result.question
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Silent prefetch failure; foreground generation will retry & surface real error if needed
            }
        }
    }

    fun retryCurrentGeneration() {
        val curr = _state.value as? PracticeQuizFlowState.Active ?: return
        val currentQ = curr.currentQuestion
        val currentAns = currentQ?.let { curr.answers[it.id] }
        when {
            curr.config.mode == QuizMode.EXAM && curr.questions.size >= curr.config.questionCount -> {
                submitExam()
            }
            curr.config.mode != QuizMode.EXAM &&
                currentQ != null &&
                currentAns?.hasResponse == true &&
                !curr.evaluations.containsKey(currentQ.id) -> {
                submitCurrentAnswer()
            }
            else -> {
                val targetIdx = if (curr.questions.size <= curr.currentIndex) curr.questions.size else curr.currentIndex
                generateQuestionAt(targetIdx, curr.currentDifficulty)
            }
        }
    }

    fun selectOption(optionId: String) {
        val curr = _state.value as? PracticeQuizFlowState.Active ?: return
        val q = curr.currentQuestion ?: return
        if (curr.isEvaluating) return
        if (curr.config.mode != QuizMode.EXAM && curr.evaluations.containsKey(q.id)) return
        val existing = curr.answers[q.id] ?: QuizQuestionAnswer(questionId = q.id)
        _state.value = curr.copy(
            answers = curr.answers + (q.id to existing.copy(selectedOptionId = optionId))
        )
    }

    fun updateWrittenAnswer(text: String) {
        val curr = _state.value as? PracticeQuizFlowState.Active ?: return
        val q = curr.currentQuestion ?: return
        if (curr.isEvaluating) return
        if (curr.config.mode != QuizMode.EXAM && curr.evaluations.containsKey(q.id)) return
        val existing = curr.answers[q.id] ?: QuizQuestionAnswer(questionId = q.id)
        _state.value = curr.copy(
            answers = curr.answers + (q.id to existing.copy(writtenAnswer = text))
        )
    }

    fun revealHint() {
        val curr = _state.value as? PracticeQuizFlowState.Active ?: return
        if (curr.config.mode == QuizMode.EXAM) return
        val q = curr.currentQuestion ?: return
        val existing = curr.answers[q.id] ?: QuizQuestionAnswer(questionId = q.id)
        _state.value = curr.copy(
            hintRevealedIds = curr.hintRevealedIds + q.id,
            answers = curr.answers + (q.id to existing.copy(hintUsed = true))
        )
    }

    fun submitCurrentAnswer() {
        val curr = _state.value as? PracticeQuizFlowState.Active ?: return
        val q = curr.currentQuestion ?: return
        val ans = curr.answers[q.id] ?: return
        if (!ans.hasResponse || curr.isEvaluating) return
        if (curr.config.mode == QuizMode.EXAM) return

        coroutineScope.launch {
            _state.value = curr.copy(isEvaluating = true, errorMessage = null)
            try {
                val evaluation = repository.evaluatePracticeQuizAnswer(
                    question = q,
                    answer = ans,
                    scope = curr.scope
                )
                val latest = _state.value as? PracticeQuizFlowState.Active ?: return@launch
                if (evaluation.verificationStatus == VerificationStatus.FAILED ||
                    evaluation.verificationStatus == VerificationStatus.UNAVAILABLE
                ) {
                    _state.value = latest.copy(
                        isEvaluating = false,
                        errorMessage = evaluation.errorMessage ?: evaluation.feedbackText
                    )
                    return@launch
                }

                val submittedAnswer = ans.copy(submitted = true)
                repository.recordPracticeQuizAttempt(
                    scope = latest.scope,
                    quizSessionId = latest.sessionId,
                    question = q,
                    answer = submittedAnswer,
                    evaluation = evaluation,
                    mode = latest.config.mode
                )

                val nextDiff = if (latest.config.mode == QuizMode.ADAPTIVE) {
                    AdaptiveQuizEngine.computeNextDifficulty(
                        current = latest.currentDifficulty,
                        evaluation = evaluation,
                        hintUsed = submittedAnswer.hintUsed
                    )
                } else {
                    latest.currentDifficulty
                }
                val delta = nextDiff.level - latest.currentDifficulty.level

                _state.value = latest.copy(
                    answers = latest.answers + (q.id to submittedAnswer),
                    evaluations = latest.evaluations + (q.id to evaluation),
                    currentDifficulty = nextDiff,
                    lastDifficultyDelta = delta,
                    isEvaluating = false,
                    errorMessage = null
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val latest = _state.value as? PracticeQuizFlowState.Active ?: return@launch
                _state.value = latest.copy(
                    isEvaluating = false,
                    errorMessage = e.localizedMessage ?: "Evaluation failed. Please retry."
                )
            }
        }
    }

    fun nextQuestion() {
        val curr = _state.value as? PracticeQuizFlowState.Active ?: return
        val nextIndex = curr.currentIndex + 1
        if (nextIndex >= curr.config.questionCount) {
            if (curr.config.mode == QuizMode.EXAM) {
                submitExam()
            } else {
                finishToSummary(curr)
            }
            return
        }
        if (nextIndex < curr.questions.size) {
            _state.value = curr.copy(currentIndex = nextIndex, errorMessage = null, lastDifficultyDelta = 0)
        } else {
            _state.value = curr.copy(lastDifficultyDelta = 0)
            generateQuestionAt(nextIndex, curr.currentDifficulty)
        }
    }

    fun goToQuestion(index: Int) {
        val curr = _state.value as? PracticeQuizFlowState.Active ?: return
        if (index in curr.questions.indices) {
            _state.value = curr.copy(currentIndex = index, errorMessage = null)
        }
    }

    fun submitExam() {
        val curr = _state.value as? PracticeQuizFlowState.Active ?: return
        if (curr.isSubmittingExam) return
        timerJob?.cancel()
        prefetchJob?.cancel()
        coroutineScope.launch {
            _state.value = curr.copy(isSubmittingExam = true, errorMessage = null)
            try {
                val evalMap = coroutineScope {
                    curr.questions.map { q ->
                        async {
                            val ans = curr.answers[q.id] ?: QuizQuestionAnswer(questionId = q.id)
                            val eval = repository.evaluatePracticeQuizAnswer(
                                question = q,
                                answer = ans,
                                scope = curr.scope
                            )
                            q.id to eval
                        }
                    }.awaitAll().toMap()
                }
                curr.questions.forEach { q ->
                    val ans = curr.answers[q.id] ?: QuizQuestionAnswer(questionId = q.id)
                    val eval = evalMap[q.id] ?: return@forEach
                    if (ans.hasResponse && eval.verificationStatus != VerificationStatus.FAILED) {
                        repository.recordPracticeQuizAttempt(
                            scope = curr.scope,
                            quizSessionId = curr.sessionId,
                            question = q,
                            answer = ans.copy(submitted = true),
                            evaluation = eval,
                            mode = QuizMode.EXAM
                        )
                    }
                }
                val latest = _state.value as? PracticeQuizFlowState.Active ?: return@launch
                finishToSummary(latest.copy(evaluations = evalMap, isSubmittingExam = false))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val latest = _state.value as? PracticeQuizFlowState.Active ?: return@launch
                _state.value = latest.copy(
                    isSubmittingExam = false,
                    errorMessage = e.localizedMessage ?: "Failed to grade exam. Please retry."
                )
            }
        }
    }

    private fun finishToSummary(active: PracticeQuizFlowState.Active) {
        cancelJobs()
        val summary = AdaptiveQuizEngine.computeSummary(
            scope = active.scope,
            questions = active.questions,
            answers = active.answers,
            evaluations = active.evaluations,
            elapsedSeconds = active.elapsedSeconds
        )
        _state.value = PracticeQuizFlowState.Summary(
            scope = active.scope,
            config = active.config,
            questions = active.questions,
            answers = active.answers,
            evaluations = active.evaluations,
            summary = summary,
            masteryMarked = active.scope.masterySnapshot.isCourseSkillMastered
        )
    }

    fun markLessonMastered() {
        val summary = _state.value as? PracticeQuizFlowState.Summary ?: return
        val courseId = summary.scope.courseId ?: return
        val skillId = summary.scope.skillId ?: return
        onMarkSkillMastered(courseId, skillId)
        _state.value = summary.copy(masteryMarked = true)
    }

    fun dismiss() {
        cancelJobs()
        _state.value = PracticeQuizFlowState.Idle
    }

    private fun cancelJobs() {
        timerJob?.cancel()
        generationJob?.cancel()
        prefetchJob?.cancel()
        timerJob = null
        generationJob = null
        prefetchJob = null
        prefetchedQuestion = null
    }
}
