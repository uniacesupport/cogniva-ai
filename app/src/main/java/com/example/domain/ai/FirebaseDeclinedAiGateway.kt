package com.example.domain.ai

import com.example.data.local.entity.KnowledgeComponentEntity
import com.example.data.local.entity.ProblemStepEntity
import com.example.domain.model.AttachmentInfo
import com.example.domain.model.Discipline
import com.example.domain.model.PracticeQuizQuestion
import com.example.domain.model.PracticeQuizQuestionResult
import com.example.domain.model.QuizConfiguration
import com.example.domain.model.QuizDifficultyLevel
import com.example.domain.model.QuizEvaluationResult
import com.example.domain.model.QuizQuestionAnswer
import com.example.domain.model.QuizQuestionFormat
import com.example.domain.model.QuizScopeContext
import com.example.domain.model.ResponseClassification
import com.example.domain.model.VerificationStatus
import java.util.Locale

/**
 * Governed implementation used when Firebase AI Logic was declined during setup.
 * Combines:
 * 1. Explicit VerificationStatus.UNAVAILABLE for live LLM/OCR operations (never fabricated).
 * 2. Real deterministic subject-matter heuristics grounded in verified Knowledge Components.
 * 3. Clearly labeled illustrative Socratic scaffolding for open-ended queries.
 */
class FirebaseDeclinedAiGateway : CognivaAiGateway {

    override val liveAiAvailable: Boolean = false
    override val capabilityStatus: VerificationStatus = VerificationStatus.UNAVAILABLE
    override val capabilityNotice: String =
        "Live Gemini AI & Vision OCR require Firebase AI Logic (declined during setup). " +
            "Using verified local Knowledge Base retrieval, deterministic checks, and clearly labeled illustrative Socratic guidance."

    override suspend fun extractAttachment(context: android.content.Context?, attachment: AttachmentInfo): AttachmentExtractionResult {
        val kind = if (attachment.isPdf) "PDF (${attachment.pageCount} page(s))" else "Image (${attachment.mimeType})"
        return AttachmentExtractionResult(
            extractedText = null,
            status = VerificationStatus.UNAVAILABLE,
            message = "Attached $kind: ${attachment.displayName}. Live OCR extraction requires Firebase AI Logic, " +
                "so Cogniva will not guess unreadable symbols. Please transcribe or edit the problem statement below before confirming.",
            detectedMissingOrAmbiguous = "OCR unavailable without Firebase AI Logic; student confirmation required."
        )
    }

    override suspend fun buildGuidedProblemPlan(
        problemText: String,
        selectedDiscipline: Discipline?,
        matchedKnowledge: KnowledgeComponentEntity?
    ): GuidedProblemPlan {
        val normalized = problemText.trim()
        val lower = normalized.lowercase(Locale.ROOT)
        val inferredDiscipline = selectedDiscipline ?: inferDiscipline(lower, matchedKnowledge)
        val numbers = Regex("""-?\d+(?:\.\d+)?""").findAll(normalized).map { it.value }.toList()

        val givenSummary = buildString {
            if (numbers.isNotEmpty()) {
                append("Extracted numerical values: ${numbers.joinToString(", ")}. ")
            }
            append("Statement: ${normalized.take(180)}")
            if (normalized.length > 180) append("...")
        }

        val requiredSummary = inferRequiredTarget(normalized, lower)
        val missingNotes = detectMissingOrAmbiguousInfo(lower, numbers)

        val steps = when (matchedKnowledge?.id) {
            "kc_phys_vector_resultant" -> buildVectorResultantSteps(matchedKnowledge, numbers)
            "kc_math_chain_rule" -> buildChainRuleSteps(matchedKnowledge)
            "kc_math_implicit_diff" -> buildImplicitDiffSteps(matchedKnowledge)
            "kc_math_integration_sub" -> buildIntegrationSubSteps(matchedKnowledge)
            "kc_phys_newton_second" -> buildNewtonSteps(matchedKnowledge)
            "kc_elec_kirchhoff" -> buildKirchhoffSteps(matchedKnowledge)
            "kc_chem_ideal_gas_stoich" -> buildChemSteps(matchedKnowledge)
            "kc_cs_recurrence_asymptotic" -> buildAlgorithmSteps(matchedKnowledge)
            "kc_econ_elasticity" -> buildEconomicsSteps(matchedKnowledge)
            else -> buildUniversalSocraticSteps(inferredDiscipline, matchedKnowledge)
        }

        val planStatus = if (matchedKnowledge != null) {
            VerificationStatus.PARTIALLY_VERIFIED
        } else {
            VerificationStatus.UNAVAILABLE
        }

        val title = matchedKnowledge?.conceptName?.let { "$it · Guided Study" }
            ?: "${inferredDiscipline.label} · Guided Session"

        return GuidedProblemPlan(
            title = title,
            detectedDiscipline = inferredDiscipline,
            detectedTopic = matchedKnowledge?.topic ?: "General ${inferredDiscipline.label}",
            detectedSubtopic = matchedKnowledge?.subtopic ?: "Structured Problem Solving",
            givenSummary = givenSummary,
            requiredSummary = requiredSummary,
            missingInfoNotes = missingNotes,
            primaryKnowledgeComponentId = matchedKnowledge?.id,
            steps = steps,
            aiStatus = planStatus,
            isIllustrativeGuidance = true,
            capabilityNotice = capabilityNotice
        )
    }

    override suspend fun evaluateStudentReasoning(
        step: ProblemStepEntity,
        studentResponse: String,
        problemText: String,
        matchedKnowledge: KnowledgeComponentEntity?,
        recentDialogue: List<String>,
        unsatisfiedPrerequisites: List<ProblemStepEntity>
    ): ReasoningEvaluation {
        val trimmed = studentResponse.trim()
        val lower = trimmed.lowercase(Locale.ROOT)

        if (trimmed.length < 3 || lower in setOf("idk", "no", "?", "help", "skip", "none", "n/a")) {
            return ReasoningEvaluation(
                classification = ResponseClassification.NO_MEANINGFUL_ATTEMPT,
                feedbackText = "[Illustrative Local Guidance · Live AI Unavailable]\n" +
                    "It looks like you haven't shared your reasoning yet — that's completely fine! " +
                    "Start small: what quantities or relationships do you notice first in this problem? " +
                    "You can also tap \"Need a Hint\" for a gentle nudge.",
                diagnosedMisconception = null,
                shouldAdvanceStep = false,
                verificationStatus = VerificationStatus.UNAVAILABLE,
                isSampleGuidance = true
            )
        }

        // Check common verified misconceptions first
        val misconceptionFeedback = detectKnownMisconception(lower, matchedKnowledge?.id)
        if (misconceptionFeedback != null) {
            return ReasoningEvaluation(
                classification = ResponseClassification.INCORRECT,
                feedbackText = "[Grounded in Verified Knowledge Base · Local Heuristic Check]\n$misconceptionFeedback",
                diagnosedMisconception = matchedKnowledge?.commonMisconceptions ?: "Conceptual misconception detected",
                shouldAdvanceStep = false,
                verificationStatus = VerificationStatus.PARTIALLY_VERIFIED,
                isSampleGuidance = true
            )
        }

        val expectedTokens = step.expectedKeywords
            .split(",")
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }

        val matchCount = expectedTokens.count { token -> lower.contains(token) }
        val hasReasoningConnector = listOf("because", "since", "therefore", "=", "so", "gives", "means", "by ")
            .any { lower.contains(it) } || trimmed.any { it.isDigit() }

        return when {
            expectedTokens.isNotEmpty() && matchCount >= 2 && hasReasoningConnector -> {
                ReasoningEvaluation(
                    classification = ResponseClassification.CORRECT,
                    feedbackText = "[Local Pedagogical Check · Live AI Unavailable]\n" +
                        "Strong reasoning! You identified the key idea (${step.expectedPrinciple}). " +
                        "Let's carry that forward into the next logical step.",
                    diagnosedMisconception = null,
                    shouldAdvanceStep = true,
                    verificationStatus = VerificationStatus.PARTIALLY_VERIFIED,
                    isSampleGuidance = true
                )
            }
            matchCount >= 1 || (trimmed.length >= 18 && hasReasoningConnector) -> {
                ReasoningEvaluation(
                    classification = ResponseClassification.PARTIALLY_CORRECT,
                    feedbackText = "[Illustrative Local Guidance · Live AI Unavailable]\n" +
                        "You're moving in the right direction! You touched on part of the relationship, " +
                        "but can you make the governing principle (${step.expectedPrinciple}) or the specific condition explicit before we move on?",
                    diagnosedMisconception = null,
                    shouldAdvanceStep = false,
                    verificationStatus = VerificationStatus.UNAVAILABLE,
                    isSampleGuidance = true
                )
            }
            trimmed.length < 10 -> {
                ReasoningEvaluation(
                    classification = ResponseClassification.UNCLEAR,
                    feedbackText = "[Illustrative Local Guidance · Live AI Unavailable]\n" +
                        "Could you expand slightly on how you arrived at \"$trimmed\"? " +
                        "Explain what principle connects the given data to your statement.",
                    diagnosedMisconception = null,
                    shouldAdvanceStep = false,
                    verificationStatus = VerificationStatus.UNAVAILABLE,
                    isSampleGuidance = true
                )
            }
            else -> {
                ReasoningEvaluation(
                    classification = ResponseClassification.INCORRECT,
                    feedbackText = "[Illustrative Local Guidance · Live AI Unavailable]\n" +
                        "Let's pause and test that idea against the problem's assumptions. " +
                        "Focus on: ${step.expectedPrinciple}. Look at what is given — how must the quantities relate here?",
                    diagnosedMisconception = "Mismatch with ${step.expectedPrinciple}",
                    shouldAdvanceStep = false,
                    verificationStatus = VerificationStatus.UNAVAILABLE,
                    isSampleGuidance = true
                )
            }
        }
    }

    override suspend fun generateClarification(
        studentQuestion: String,
        currentStep: ProblemStepEntity,
        matchedKnowledge: KnowledgeComponentEntity?
    ): ClarificationResponse {
        if (matchedKnowledge != null) {
            val explanation = buildString {
                append("[Verified Knowledge Base · ${matchedKnowledge.conceptName}]\n")
                append("Why this step (${currentStep.operationSummary}) matters:\n")
                append(matchedKnowledge.conceptualExplanation)
                append("\n\nFormula / Principle:\n${matchedKnowledge.formula}")
                append("\n\nApplicable Conditions:\n${matchedKnowledge.applicableConditions}")
                append("\n\nQuick Example:\n${matchedKnowledge.workedExample}")
                append("\n\nSource: ${matchedKnowledge.sourceReference}")
            }
            return ClarificationResponse(
                explanationText = explanation,
                comprehensionQuestion = matchedKnowledge.comprehensionCheckQuestion,
                knowledgeComponentId = matchedKnowledge.id,
                sourceReference = matchedKnowledge.sourceReference,
                verificationStatus = VerificationStatus.VERIFIED,
                isSampleGuidance = false
            )
        }

        return ClarificationResponse(
            explanationText = "[Illustrative Guidance · Live AI & Verified KC Match Unavailable]\n" +
                "Live Gemini explanation requires Firebase AI Logic, and no exact verified Knowledge Component matched \"$studentQuestion\". " +
                "In this step (${currentStep.operationSummary}), we apply ${currentStep.expectedPrinciple} so the relationship remains valid while isolating the unknown.",
            comprehensionQuestion = "In your own words, what condition makes ${currentStep.expectedPrinciple} valid on this step?",
            knowledgeComponentId = null,
            sourceReference = null,
            verificationStatus = VerificationStatus.UNAVAILABLE,
            isSampleGuidance = true
        )
    }

    override suspend fun disputeOrCheckStep(
        problemText: String,
        step: ProblemStepEntity,
        priorSteps: List<ProblemStepEntity>,
        studentConcern: String,
        matchedKnowledge: KnowledgeComponentEntity?
    ): StepDisputeResult = StepDisputeResult(
        errorFound = false,
        verdictTitle = "Verification Unavailable",
        explanationText = "Live AI verification requires Firebase AI Logic (declined during setup). Your concern about Step ${step.stepIndex + 1} could not be independently checked.",
        verificationStatus = VerificationStatus.UNAVAILABLE,
        errorMessage = "Firebase AI Logic is unavailable."
    )

    override suspend fun regenerateStep(
        problemText: String,
        step: ProblemStepEntity,
        priorSteps: List<ProblemStepEntity>,
        matchedKnowledge: KnowledgeComponentEntity?
    ): RegeneratedStepResult = RegeneratedStepResult(
        success = false,
        verificationStatus = VerificationStatus.UNAVAILABLE,
        errorMessage = "Live AI step regeneration requires Firebase AI Logic."
    )

    override suspend fun evaluateClarificationCheck(
        studentQuestion: String,
        explanationGiven: String,
        comprehensionQuestion: String,
        studentAnswer: String,
        pausedStep: ProblemStepEntity?,
        matchedKnowledge: KnowledgeComponentEntity?
    ): ClarificationEvaluation {
        val lower = studentAnswer.lowercase(Locale.ROOT)
        val keywords = matchedKnowledge?.comprehensionCheckKeyConcept
            ?.split(" ")
            ?.filter { it.length > 2 }
            ?: emptyList()
        val passed = keywords.any { lower.contains(it.lowercase(Locale.ROOT)) } ||
            (studentAnswer.trim().length >= 15 &&
                pausedStep?.expectedKeywords?.split(",")?.any {
                    it.trim().isNotEmpty() && lower.contains(it.trim().lowercase(Locale.ROOT))
                } == true)

        val feedback = if (passed) {
            "[Local Comprehension Check · Live AI Unavailable]\n" +
                "Your explanation connects well to ${matchedKnowledge?.conceptName ?: pausedStep?.expectedPrinciple ?: "the underlying rule"}."
        } else {
            "[Local Comprehension Check · Live AI Unavailable]\n" +
                "Keep in mind: ${matchedKnowledge?.applicableConditions ?: pausedStep?.expectedPrinciple ?: "verify the rule's conditions before applying it"}."
        }

        return ClarificationEvaluation(
            passed = passed,
            feedbackText = feedback,
            verificationStatus = if (matchedKnowledge != null) VerificationStatus.VERIFIED else VerificationStatus.UNAVAILABLE,
            isSampleGuidance = matchedKnowledge == null
        )
    }

    override suspend fun generateIndependentVerificationPrompt(
        problemText: String,
        completedSteps: List<ProblemStepEntity>,
        matchedKnowledge: KnowledgeComponentEntity?
    ): IndependentPromptResult {
        val concept = matchedKnowledge?.conceptName
            ?: completedSteps.lastOrNull()?.expectedPrinciple
            ?: "the core principle"
        val snippet = problemText.trim().take(120)
        return IndependentPromptResult(
            promptText = "[Illustrative Local Guidance · Live AI Unavailable]\n" +
                "Looking back at \"$snippet\", explain in your own words why $concept applied here and how you verified the final result.",
            verificationStatus = if (matchedKnowledge != null) VerificationStatus.PARTIALLY_VERIFIED else VerificationStatus.UNAVAILABLE,
            isSampleGuidance = true
        )
    }

    override suspend fun evaluateIndependentExplanation(
        problemText: String,
        verificationQuestion: String,
        studentExplanation: String,
        steps: List<ProblemStepEntity>,
        matchedKnowledge: KnowledgeComponentEntity?
    ): IndependentCheckEvaluation {
        val lower = studentExplanation.lowercase(Locale.ROOT).trim()
        val isClarificationRequest = lower.contains("explain") ||
            lower.contains("what do you mean") ||
            lower.contains("don't understand") ||
            lower.endsWith("?")
        if (isClarificationRequest) {
            return IndependentCheckEvaluation(
                passed = false,
                feedbackText = "Final Verification asks you to briefly explain in your own words why the key step (${matchedKnowledge?.conceptName ?: steps.lastOrNull()?.expectedPrinciple ?: "your chosen method"}) worked for this specific problem before finishing.",
                verificationStatus = VerificationStatus.UNAVAILABLE,
                isSampleGuidance = true
            )
        }

        val wordCount = studentExplanation.split(Regex("\\s+")).filter { it.isNotBlank() }.size
        val stepTokens = steps.flatMap { it.expectedKeywords.split(",") }
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.length >= 3 }
        val hitsConcept = stepTokens.any { lower.contains(it) } ||
            (matchedKnowledge != null && lower.contains(matchedKnowledge.conceptName.lowercase(Locale.ROOT)))
        val passed = wordCount >= 8 && (hitsConcept || stepTokens.isEmpty())

        val feedback = if (passed) {
            "[Local Verification · Live AI Unavailable]\n" +
                "Clear summary connecting ${matchedKnowledge?.conceptName ?: "your steps"} back to the problem."
        } else {
            "[Local Verification · Live AI Unavailable]\n" +
                "Please expand on why ${matchedKnowledge?.conceptName ?: steps.lastOrNull()?.expectedPrinciple ?: "your chosen method"} applies to this specific problem."
        }

        return IndependentCheckEvaluation(
            passed = passed,
            feedbackText = feedback,
            verificationStatus = if (matchedKnowledge != null) VerificationStatus.PARTIALLY_VERIFIED else VerificationStatus.UNAVAILABLE,
            isSampleGuidance = true
        )
    }

    override suspend fun generateStepChoices(
        problemText: String,
        currentStep: ProblemStepEntity,
        matchedKnowledge: KnowledgeComponentEntity?,
        recentDialogue: List<String>
    ): StepChoicesResult {
        val principle = currentStep.expectedPrinciple
        val distraction1 = matchedKnowledge?.commonMisconceptions?.take(90)
            ?.takeIf { it.isNotBlank() }
            ?: "Skip straight to plugging in numbers without checking conditions."
        val distraction2 = "Assume symmetry or standard values hold without checking ${currentStep.operationSummary.lowercase(Locale.ROOT)}."
        val options = listOf(
            StepChoiceOption("choice_0", "Apply $principle carefully to connect givens to the unknown."),
            StepChoiceOption("choice_1", distraction1),
            StepChoiceOption("choice_2", distraction2)
        )
        return StepChoicesResult(
            stepIndex = currentStep.stepIndex,
            promptCaption = "[Illustrative Local Choices · Live AI Unavailable] Pick the strongest next step:",
            options = options,
            verificationStatus = if (matchedKnowledge != null) VerificationStatus.PARTIALLY_VERIFIED else VerificationStatus.UNAVAILABLE,
            isSampleGuidance = true
        )
    }

    override suspend fun extractKnowledgeFromSession(
        problemText: String,
        discipline: Discipline,
        topic: String,
        steps: List<ProblemStepEntity>
    ): SynthesizedKnowledgeResult = SynthesizedKnowledgeResult(
        success = false,
        status = VerificationStatus.UNAVAILABLE,
        errorMessage = "Automatic study-note synthesis requires live Gemini AI."
    )

    override suspend fun extractKnowledgeFromNotes(
        context: android.content.Context?,
        noteText: String,
        imageUriString: String?,
        selectedDiscipline: Discipline?,
        sourceLabel: String
    ): SynthesizedKnowledgeResult = SynthesizedKnowledgeResult(
        success = false,
        status = VerificationStatus.UNAVAILABLE,
        errorMessage = "AI concept extraction requires Firebase AI Logic. Add a manual concept entry instead."
    )

    private fun inferDiscipline(lower: String, kc: KnowledgeComponentEntity?): Discipline {
        if (kc != null) {
            return Discipline.entries.firstOrNull {
                it.label.equals(kc.discipline, ignoreCase = true)
            } ?: Discipline.MATHEMATICS
        }
        return when {
            listOf("force", "velocity", "mass", "acceleration", "vector", "momentum", "wave", "newton", "resultant")
                .any { lower.contains(it) } -> Discipline.PHYSICS
            listOf("circuit", "resistor", "voltage", "current", "kirchhoff", "ohm", "beam", "stress", "strain")
                .any { lower.contains(it) } -> Discipline.ENGINEERING
            listOf("mole", "molar", "reaction", "stoichiometry", "gas", "enthalpy", "ph ", "acid", "kelvin")
                .any { lower.contains(it) } -> Discipline.CHEMISTRY
            listOf("algorithm", "big o", "recurrence", "complexity", "array", "tree", "graph", "runtime")
                .any { lower.contains(it) } -> Discipline.COMPUTER_SCIENCE
            listOf("demand", "elasticity", "supply", "marginal", "revenue", "equilibrium", "gdp")
                .any { lower.contains(it) } -> Discipline.ECONOMICS
            listOf("cell", "enzyme", "dna", "mitosis", "atp", "genetics")
                .any { lower.contains(it) } -> Discipline.BIOLOGY
            else -> Discipline.MATHEMATICS
        }
    }

    private fun inferRequiredTarget(original: String, lower: String): String {
        val match = Regex("""(?:find|calculate|determine|solve for|prove|differentiate|integrate|evaluate|compute)\s+([^.?;\n]+)""", RegexOption.IGNORE_CASE)
            .find(original)
        return if (match != null) {
            "Determine: ${match.groupValues[1].trim()}"
        } else if ("?" in original) {
            original.substringBefore("?").takeLast(100).trim() + "?"
        } else if (lower.contains("differentiate")) {
            "Find the derivative with respect to the independent variable."
        } else {
            "Identify and justify the requested unknown quantity."
        }
    }

    private fun detectMissingOrAmbiguousInfo(lower: String, numbers: List<String>): String {
        if (lower.contains("force") && lower.contains("perpendicular") && numbers.size < 2) {
            return "Notice: Only ${numbers.size} numerical magnitude is stated. If neither the resultant magnitude nor the angle between forces is given, you can express the smaller force symbolically or check if an angle/resultant value was omitted."
        }
        if (lower.contains("pv") && !lower.contains("k") && !lower.contains("°c") && !lower.contains("c")) {
            return "Check temperature units before substituting into PV = nRT (must be Kelvin)."
        }
        return "Verify all units, boundary conditions, and given constraints before computing."
    }

    private fun detectKnownMisconception(lower: String, kcId: String?): String? {
        return when (kcId) {
            "kc_math_chain_rule" -> {
                if ((lower.contains("5(") || lower.contains("cos(") || lower.contains("sin(")) &&
                    !lower.contains("*") && !lower.contains("×") && !lower.contains("inner") && !lower.contains("du/dx")
                ) {
                    "Careful: differentiating only the outer expression overlooks the rate of change of the inner function. Remember the Chain Rule multiplies by du/dx!"
                } else null
            }
            "kc_phys_vector_resultant" -> {
                if (lower.contains("p^2 + q^2") || lower.contains("p² + q²") || lower.contains("20^2 +")) {
                    "Watch the right-triangle geometry! If the resultant R is perpendicular to the smaller force P, then P and R are the perpendicular legs, making the larger force Q the hypotenuse (Q² = P² + R²), not R."
                } else null
            }
            "kc_chem_ideal_gas_stoich" -> {
                if (lower.contains("celsius") || lower.contains("°c")) {
                    "Careful with temperature units: Celsius is not an absolute scale. Convert T(K) = T(°C) + 273.15 before using PV = nRT."
                } else null
            }
            else -> null
        }
    }

    private fun buildVectorResultantSteps(kc: KnowledgeComponentEntity, numbers: List<String>): List<PlannedStepBlueprint> {
        val largerHint = numbers.firstOrNull()?.let { "$it N" } ?: "the larger force Q"
        return listOf(
            PlannedStepBlueprint(
                stepIndex = 0,
                title = "Stage 1 · Problem Decomposition",
                promptQuestion = "Before calculating anything, what information about the two forces and their resultant can you identify as given versus unknown?",
                expectedKeywords = "larger,smaller,perpendicular,resultant,angle,force,given,unknown",
                expectedPrinciple = "Identify known force magnitudes, unknown force, and perpendicularity constraint",
                operationSummary = "Decompose knowns (e.g., $largerHint) and unknowns",
                hintLevel1 = "Focus on the roles of the two forces and the direction of their resultant.",
                hintLevel2 = "List the larger force Q, smaller force P, angle θ, and resultant vector R = P + Q.",
                hintLevel3 = "We know $largerHint is the larger force and R is perpendicular to the smaller force P.",
                hintLevel4 = "Write down: Known = $largerHint (larger force Q), Condition = R ⟂ P; Unknown = P (and θ/R if unstated).",
                fullExplanation = "We separate the given larger force Q ($largerHint) and the geometric condition R ⟂ P from the target smaller force P.",
                knowledgeComponentId = kc.id,
                verificationStatus = VerificationStatus.VERIFIED
            ),
            PlannedStepBlueprint(
                stepIndex = 1,
                title = "Stage 2–3 · Geometric & Vector Condition",
                promptQuestion = "What geometric shape or dot-product condition must hold if the resultant R = P + Q is perpendicular to the smaller force P?",
                expectedKeywords = "dot product,zero,90,right triangle,hypotenuse,cos,q^2,pythagor",
                expectedPrinciple = "R · P = 0 ⟹ P + Q cos θ = 0 and Q is the hypotenuse of the right triangle",
                operationSummary = "Apply orthogonality condition R · P = 0",
                hintLevel1 = "Think about what 'perpendicular' means for the dot product of two vectors.",
                hintLevel2 = "Two vectors R and P are perpendicular when R · P = 0, and head-to-tail vectors P, R, Q form a right triangle.",
                hintLevel3 = "Since R = P + Q and R ⟂ P, we get (P + Q) · P = P² + P Q cos θ = 0, so P = -Q cos θ and Q² = P² + R².",
                hintLevel4 = "Set up: P + Q cos θ = 0 (or Q² = P² + R²) with Q as the hypotenuse.",
                fullExplanation = kc.derivation,
                knowledgeComponentId = kc.id,
                verificationStatus = VerificationStatus.VERIFIED
            ),
            PlannedStepBlueprint(
                stepIndex = 2,
                title = "Stage 4–5 · Solve & Physical Check",
                promptQuestion = "Using that relationship, express or compute the smaller force P and check whether P < Q holds physically.",
                expectedKeywords = "p,q,cos,theta,less,smaller,n,newton,sqrt",
                expectedPrinciple = "Solve P = -Q cos θ (or √(Q² - R²)) and confirm P < Q",
                operationSummary = "Compute P and verify physical bounds (P < Q)",
                hintLevel1 = "Isolate P from the orthogonality or right-triangle equation.",
                hintLevel2 = "If θ is known, P = -Q cos θ (with θ obtuse). If R is known, P = √(Q² - R²).",
                hintLevel3 = "Substitute the given magnitude $largerHint into your expression and verify units (N).",
                hintLevel4 = "Check that |cos θ| < 1 so P is strictly smaller than Q.",
                fullExplanation = kc.workedExample,
                knowledgeComponentId = kc.id,
                verificationStatus = VerificationStatus.VERIFIED
            )
        )
    }

    private fun buildChainRuleSteps(kc: KnowledgeComponentEntity): List<PlannedStepBlueprint> = listOf(
        PlannedStepBlueprint(
            stepIndex = 0,
            title = "Stage 1 · Composite Structure",
            promptQuestion = "Before differentiating, what are the outer function f(u) and inner function u = g(x) in this expression?",
            expectedKeywords = "inner,outer,u,g(x),f(u),composite",
            expectedPrinciple = "Decompose composite expression into outer f(u) and inner u = g(x)",
            operationSummary = "Identify inner u = g(x) and outer f(u)",
            hintLevel1 = "Look for an expression nested inside a power, trig, exponential, or log function.",
            hintLevel2 = "Let u = g(x) be the inside expression so the whole function reads y = f(u).",
            hintLevel3 = "Isolate the inner expression u(x) first without differentiating yet.",
            hintLevel4 = "Write u = [inner expression] and y = [outer function of u].",
            fullExplanation = kc.problemSolvingTechniques,
            knowledgeComponentId = kc.id,
            verificationStatus = VerificationStatus.VERIFIED
        ),
        PlannedStepBlueprint(
            stepIndex = 1,
            title = "Stage 2–3 · Apply Chain Rule",
            promptQuestion = "Now compute dy/du and du/dx separately. How does the Chain Rule combine them?",
            expectedKeywords = "dy/du,du/dx,multiply,chain,derivative,times",
            expectedPrinciple = "dy/dx = (dy/du) × (du/dx)",
            operationSummary = "Differentiate outer w.r.t. u and multiply by du/dx",
            hintLevel1 = "Differentiate the outer function keeping u unchanged first.",
            hintLevel2 = "Formula: dy/dx = (dy/du) × (du/dx).",
            hintLevel3 = "Multiply your outer derivative f'(u) by the derivative of the inner expression g'(x).",
            hintLevel4 = "Compute f'(u) · g'(x) before substituting u back.",
            fullExplanation = kc.workedExample,
            knowledgeComponentId = kc.id,
            verificationStatus = VerificationStatus.VERIFIED
        ),
        PlannedStepBlueprint(
            stepIndex = 2,
            title = "Stage 4–5 · Substitute & Verify",
            promptQuestion = "Substitute u = g(x) back and simplify. How can you double-check you didn't miss the inner factor?",
            expectedKeywords = "substitute,x,simplify,check,factor,inner",
            expectedPrinciple = "Express final derivative solely in x and verify inner factor",
            operationSummary = "Substitute u back and verify derivative",
            hintLevel1 = "Make sure the variable u no longer appears in your final answer.",
            hintLevel2 = "Replace every u with g(x) and combine numerical coefficients.",
            hintLevel3 = "Check a simple test point or expand a low-degree polynomial case to confirm.",
            hintLevel4 = "Combine constants with g'(x) in front of f'(g(x)).",
            fullExplanation = kc.workedExample,
            knowledgeComponentId = kc.id,
            verificationStatus = VerificationStatus.VERIFIED
        )
    )

    private fun buildImplicitDiffSteps(kc: KnowledgeComponentEntity): List<PlannedStepBlueprint> = listOf(
        PlannedStepBlueprint(
            stepIndex = 0,
            title = "Stage 1 · Implicit Relation",
            promptQuestion = "Which variables depend on x here, and what happens when we differentiate both sides with respect to x?",
            expectedKeywords = "y,depends,function,both sides,dy/dx,chain",
            expectedPrinciple = "Treat y = y(x) and apply d/dx to both sides",
            operationSummary = "Differentiate both sides with respect to x",
            hintLevel1 = "Remember y is an implicit function of x, not an independent constant.",
            hintLevel2 = "Every time you differentiate a term containing y, apply the Chain Rule.",
            hintLevel3 = "d/dx[f(y)] becomes f'(y) · (dy/dx), while constants differentiate to 0.",
            hintLevel4 = "Differentiate each x-term normally and multiply every y-term's derivative by dy/dx.",
            fullExplanation = kc.workedExample,
            knowledgeComponentId = kc.id,
            verificationStatus = VerificationStatus.VERIFIED
        ),
        PlannedStepBlueprint(
            stepIndex = 1,
            title = "Stage 2–3 · Isolate dy/dx",
            promptQuestion = "After differentiating both sides, how do you algebraically isolate dy/dx?",
            expectedKeywords = "group,factor,divide,dy/dx,isolate",
            expectedPrinciple = "Collect dy/dx terms, factor out dy/dx, and divide",
            operationSummary = "Group dy/dx terms and solve",
            hintLevel1 = "Move all terms containing dy/dx to one side of the equation.",
            hintLevel2 = "Factor dy/dx out as a common factor, then divide both sides.",
            hintLevel3 = "Check that the denominator is non-zero at any point you evaluate.",
            hintLevel4 = "dy/dx = -(x-terms) / (coefficient of dy/dx).",
            fullExplanation = kc.problemSolvingTechniques,
            knowledgeComponentId = kc.id,
            verificationStatus = VerificationStatus.VERIFIED
        )
    )

    private fun buildIntegrationSubSteps(kc: KnowledgeComponentEntity): List<PlannedStepBlueprint> = listOf(
        PlannedStepBlueprint(
            stepIndex = 0,
            title = "Stage 1 · Identify Substitution u",
            promptQuestion = "Looking at the integrand, what choice of inner expression u = g(x) simplifies it because g'(x) also appears?",
            expectedKeywords = "u,du,derivative,inner,dx",
            expectedPrinciple = "Choose u = g(x) such that du = g'(x)dx matches part of the integrand",
            operationSummary = "Select u = g(x) and compute du = g'(x)dx",
            hintLevel1 = "Look inside parentheses, exponents, roots, or denominators.",
            hintLevel2 = "Set u equal to the inner function and compute du = g'(x)dx.",
            hintLevel3 = "Solve for dx = du / g'(x) and check that remaining x terms cancel.",
            hintLevel4 = "Write u = ... and du = ... dx explicitly.",
            fullExplanation = kc.workedExample,
            knowledgeComponentId = kc.id,
            verificationStatus = VerificationStatus.VERIFIED
        ),
        PlannedStepBlueprint(
            stepIndex = 1,
            title = "Stage 2–3 · Integrate in u & Back-Substitute",
            promptQuestion = "Rewrite the integral purely in terms of u, integrate, and handle either limits (if definite) or + C (if indefinite). What do you get?",
            expectedKeywords = "integral,u,limits,c,substitute,antiderivative",
            expectedPrinciple = "∫ f(u) du = F(u) + C (or evaluate F(g(b)) - F(g(a)))",
            operationSummary = "Evaluate ∫ f(u) du and restore x or update limits",
            hintLevel1 = "Never mix x and u inside the same integral sign.",
            hintLevel2 = "Integrate the standard form in u, then replace u with g(x) for indefinite integrals.",
            hintLevel3 = "If definite, convert lower/upper limits using u = g(a) and u = g(b).",
            hintLevel4 = "Differentiate your antiderivative via the Chain Rule to verify it recovers the integrand.",
            fullExplanation = kc.problemSolvingTechniques,
            knowledgeComponentId = kc.id,
            verificationStatus = VerificationStatus.VERIFIED
        )
    )

    private fun buildNewtonSteps(kc: KnowledgeComponentEntity): List<PlannedStepBlueprint> = listOf(
        PlannedStepBlueprint(
            stepIndex = 0,
            title = "Stage 1 · Free-Body Isolation",
            promptQuestion = "Which real external forces act on the object, and what coordinate axes best align with its motion?",
            expectedKeywords = "gravity,weight,normal,tension,friction,axis,free body,force",
            expectedPrinciple = "Identify all real contact/field forces on a Free-Body Diagram",
            operationSummary = "List external forces and choose axes",
            hintLevel1 = "Only include forces exerted by external objects (never include 'ma' as a force).",
            hintLevel2 = "Consider weight mg, normal force N, tension T, and friction f.",
            hintLevel3 = "Align one axis parallel to the acceleration direction and the other perpendicular to it.",
            hintLevel4 = "Resolve weight into mg sin θ (parallel) and mg cos θ (perpendicular) if on an incline.",
            fullExplanation = kc.problemSolvingTechniques,
            knowledgeComponentId = kc.id,
            verificationStatus = VerificationStatus.VERIFIED
        ),
        PlannedStepBlueprint(
            stepIndex = 1,
            title = "Stage 2–3 · Apply ΣF = m a",
            promptQuestion = "Write ΣF = m a along each axis. What is the acceleration perpendicular to the surface, and what does that tell you?",
            expectedKeywords = "sum,ma,zero,perpendicular,acceleration,cos,sin",
            expectedPrinciple = "ΣF_x = m a_x and ΣF_y = m a_y",
            operationSummary = "Resolve components and solve ΣF = m a",
            hintLevel1 = "Set acceleration perpendicular to a rigid surface equal to zero.",
            hintLevel2 = "Use ΣF_y = 0 to find Normal force N, then ΣF_x = m a_x along motion.",
            hintLevel3 = "Substitute f = μN if kinetic friction is present.",
            hintLevel4 = "Solve algebraically for the target acceleration or force and check units (N or m/s²).",
            fullExplanation = kc.workedExample,
            knowledgeComponentId = kc.id,
            verificationStatus = VerificationStatus.VERIFIED
        )
    )

    private fun buildKirchhoffSteps(kc: KnowledgeComponentEntity): List<PlannedStepBlueprint> = listOf(
        PlannedStepBlueprint(
            stepIndex = 0,
            title = "Stage 1 · Circuit Topology & Sign Convention",
            promptQuestion = "Identify the nodes and closed loops. Which current directions and passive sign conventions will you assign first?",
            expectedKeywords = "node,loop,mesh,current,voltage,kcl,kvl,sign",
            expectedPrinciple = "Label nodes/loops and assign consistent reference current directions",
            operationSummary = "Define nodes, loops, and passive sign convention",
            hintLevel1 = "Choose a ground reference node (0 V) or a consistent clockwise loop traversal.",
            hintLevel2 = "By passive sign convention, current enters the '+' terminal of a resistor.",
            hintLevel3 = "Check whether series/parallel simplification or KCL/KVL equations is cleaner.",
            hintLevel4 = "Label branch currents I₁, I₂, ... entering/leaving each junction.",
            fullExplanation = kc.problemSolvingTechniques,
            knowledgeComponentId = kc.id,
            verificationStatus = VerificationStatus.VERIFIED
        ),
        PlannedStepBlueprint(
            stepIndex = 1,
            title = "Stage 2–3 · Conservation Equations & Ohm's Law",
            promptQuestion = "Write the KCL (Σ I = 0) or KVL (Σ V = 0) equation using V = I R. What linear equation do you obtain?",
            expectedKeywords = "sum,zero,v=ir,ir,ohm,loop,node,amp,volt",
            expectedPrinciple = "Combine KCL/KVL with Ohm's Law V = IR",
            operationSummary = "Formulate KCL/KVL equations and solve",
            hintLevel1 = "Sum voltage rises (+) and drops (-) around the closed loop to zero.",
            hintLevel2 = "Substitute V_R = I · R for every resistor term.",
            hintLevel3 = "Solve the resulting linear equation(s) for unknown currents or node voltages.",
            hintLevel4 = "Verify power balance: total power supplied equals total I²R dissipated.",
            fullExplanation = kc.workedExample,
            knowledgeComponentId = kc.id,
            verificationStatus = VerificationStatus.VERIFIED
        )
    )

    private fun buildChemSteps(kc: KnowledgeComponentEntity): List<PlannedStepBlueprint> = listOf(
        PlannedStepBlueprint(
            stepIndex = 0,
            title = "Stage 1 · Convert to Moles",
            promptQuestion = "Why can't we apply balanced equation coefficients directly to grams or °C, and how do we convert our givens to moles?",
            expectedKeywords = "mole,molar mass,kelvin,pv=nrt,n=,balanced",
            expectedPrinciple = "Convert mass (n = m/M) or gas state (n = PV/RT with T in K) to moles",
            operationSummary = "Convert given quantities to moles with consistent units",
            hintLevel1 = "Balanced chemical coefficients count molecules/moles, never grams.",
            hintLevel2 = "Use n = m / M for mass or n = PV / (RT) for ideal gases.",
            hintLevel3 = "Convert temperature to Kelvin: T(K) = T(°C) + 273.15.",
            hintLevel4 = "Compute n for each reactant before comparing stoichiometry.",
            fullExplanation = kc.problemSolvingTechniques,
            knowledgeComponentId = kc.id,
            verificationStatus = VerificationStatus.VERIFIED
        ),
        PlannedStepBlueprint(
            stepIndex = 1,
            title = "Stage 2–3 · Limiting Reagent & Yield",
            promptQuestion = "Divide each reactant's moles by its stoichiometric coefficient. Which reactant limits the reaction, and how many moles of product form?",
            expectedKeywords = "limiting,ratio,coefficient,product,moles,yield",
            expectedPrinciple = "Minimum (moles / stoichiometric coefficient) identifies limiting reagent",
            operationSummary = "Identify limiting reagent and compute theoretical yield",
            hintLevel1 = "Compare n_reactant / coeff_reactant for all reactants.",
            hintLevel2 = "The smaller ratio identifies the limiting reagent.",
            hintLevel3 = "Multiply limiting moles by (coeff_product / coeff_limiting).",
            hintLevel4 = "Convert product moles back to grams or gas volume as asked.",
            fullExplanation = kc.workedExample,
            knowledgeComponentId = kc.id,
            verificationStatus = VerificationStatus.VERIFIED
        )
    )

    private fun buildAlgorithmSteps(kc: KnowledgeComponentEntity): List<PlannedStepBlueprint> = listOf(
        PlannedStepBlueprint(
            stepIndex = 0,
            title = "Stage 1 · Recurrence Parameters",
            promptQuestion = "From the algorithm or recurrence T(n) = a T(n/b) + f(n), what are a, b, and f(n), and what is n^(log_b a)?",
            expectedKeywords = "a,b,f(n),log,subproblem,tree,leaf",
            expectedPrinciple = "Extract branching factor a, shrink factor b, and combine cost f(n)",
            operationSummary = "Identify a, b, f(n), and critical exponent log_b(a)",
            hintLevel1 = "Count how many recursive subcalls happen (a) and how much smaller each input is (n/b).",
            hintLevel2 = "Compute the critical exponent c_crit = log_b(a).",
            hintLevel3 = "Check whether a ≥ 1 and b > 1 are constants so Master Theorem applies.",
            hintLevel4 = "Compare f(n) against n^c_crit.",
            fullExplanation = kc.workedExample,
            knowledgeComponentId = kc.id,
            verificationStatus = VerificationStatus.VERIFIED
        ),
        PlannedStepBlueprint(
            stepIndex = 1,
            title = "Stage 2–3 · Asymptotic Bound",
            promptQuestion = "Which of the three Master Theorem cases applies when comparing f(n) to n^(log_b a), and what is the resulting Θ(...) complexity?",
            expectedKeywords = "case,theta,big o,log,dominate,balanced",
            expectedPrinciple = "Compare f(n) with n^(log_b a) and verify polynomial separation / regularity",
            operationSummary = "Determine asymptotic bound Θ(...)",
            hintLevel1 = "Ask: is f(n) polynomially smaller, equal (up to log^k n), or polynomially larger than n^c_crit?",
            hintLevel2 = "Case 1: leaves dominate; Case 2: equal work per level (multiply by log n); Case 3: root dominates.",
            hintLevel3 = "Remember to verify the regularity condition a f(n/b) ≤ c f(n) if using Case 3.",
            hintLevel4 = "State the tight Θ bound and justify why.",
            fullExplanation = kc.problemSolvingTechniques,
            knowledgeComponentId = kc.id,
            verificationStatus = VerificationStatus.VERIFIED
        )
    )

    private fun buildEconomicsSteps(kc: KnowledgeComponentEntity): List<PlannedStepBlueprint> = listOf(
        PlannedStepBlueprint(
            stepIndex = 0,
            title = "Stage 1 · Demand Derivative & Point Evaluation",
            promptQuestion = "Given the demand relationship Q(P), what are dQ/dP and the quantity Q at the specified price P?",
            expectedKeywords = "dq/dp,derivative,slope,quantity,price,q,p",
            expectedPrinciple = "Differentiate demand Q(P) and evaluate Q at P",
            operationSummary = "Find dQ/dP and evaluate Q at target P",
            hintLevel1 = "Check whether the equation is written as Q(P) or inverse demand P(Q).",
            hintLevel2 = "If inverse demand P(Q) is given, invert or use dQ/dP = 1 / (dP/dQ).",
            hintLevel3 = "Substitute P into Q(P) to obtain the baseline quantity Q.",
            hintLevel4 = "Verify Q > 0 and P > 0 before computing point elasticity.",
            fullExplanation = kc.workedExample,
            knowledgeComponentId = kc.id,
            verificationStatus = VerificationStatus.VERIFIED
        ),
        PlannedStepBlueprint(
            stepIndex = 1,
            title = "Stage 2–3 · Elasticity & Revenue Interpretation",
            promptQuestion = "Compute E_d = (dQ/dP)·(P/Q). Is demand elastic or inelastic, and how would a price increase affect total revenue?",
            expectedKeywords = "elastic,inelastic,revenue,ed,ratio,1",
            expectedPrinciple = "E_d = (dQ/dP)(P/Q); |E_d| > 1 elastic, |E_d| < 1 inelastic",
            operationSummary = "Compute E_d and interpret revenue direction",
            hintLevel1 = "Multiply the slope dQ/dP by the ratio P/Q.",
            hintLevel2 = "Compare |E_d| against 1.",
            hintLevel3 = "Remember dR/dP = Q(1 + E_d): if inelastic (|E_d| < 1), raising P increases R.",
            hintLevel4 = "Calculate E_d numerically and state its economic interpretation.",
            fullExplanation = kc.problemSolvingTechniques,
            knowledgeComponentId = kc.id,
            verificationStatus = VerificationStatus.VERIFIED
        )
    )

    private fun buildUniversalSocraticSteps(
        discipline: Discipline,
        kc: KnowledgeComponentEntity?
    ): List<PlannedStepBlueprint> = listOf(
        PlannedStepBlueprint(
            stepIndex = 0,
            title = "Stage 1 · Understand Given & Required",
            promptQuestion = "[Illustrative Socratic Scaffold · Live AI Unavailable]\n" +
                "Before attempting a calculation or argument, what exact facts/quantities are given in this ${discipline.label} problem, what is required, and is any assumption needed?",
            expectedKeywords = "given,find,unknown,require,assume,condition,unit",
            expectedPrinciple = "Problem decomposition: separate knowns, unknowns, and assumptions",
            operationSummary = "Decompose problem constraints and target",
            hintLevel1 = "List every stated value, condition, or term from the question.",
            hintLevel2 = "Clearly separate what you are given from what you are asked to prove or compute.",
            hintLevel3 = "Check whether any boundary condition, unit conversion, or domain restriction applies.",
            hintLevel4 = "Write 'Given: ... | Required: ... | Assumptions: ...' in one line.",
            fullExplanation = kc?.problemSolvingTechniques
                ?: "Start every university problem by separating given data, target unknowns, and applicable domain assumptions.",
            knowledgeComponentId = kc?.id,
            verificationStatus = if (kc != null) VerificationStatus.PARTIALLY_VERIFIED else VerificationStatus.UNAVAILABLE
        ),
        PlannedStepBlueprint(
            stepIndex = 1,
            title = "Stage 2–3 · Select Governing Principle",
            promptQuestion = "Which fundamental theorem, conservation law, definition, or framework in ${discipline.label} connects the givens to the required result, and why is it valid here?",
            expectedKeywords = "law,principle,theorem,formula,definition,because,applies,conservation",
            expectedPrinciple = "Justified principle selection before symbolic manipulation",
            operationSummary = "Identify and justify governing principle",
            hintLevel1 = "Recall the core definitions or conservation laws from your ${discipline.label} course.",
            hintLevel2 = "Check the preconditions of the formula or theorem before applying it.",
            hintLevel3 = "State the relationship symbolically first without plugging in numbers.",
            hintLevel4 = "Write the governing equation or conceptual rule and explain why it holds.",
            fullExplanation = kc?.conceptualExplanation
                ?: "Select the governing principle only after verifying its assumptions match the problem context.",
            knowledgeComponentId = kc?.id,
            verificationStatus = VerificationStatus.UNAVAILABLE
        ),
        PlannedStepBlueprint(
            stepIndex = 2,
            title = "Stage 4–5 · Execute & Verify Independently",
            promptQuestion = "Carry out the key logical or algebraic step, then state how you can verify that your result makes sense.",
            expectedKeywords = "result,check,unit,sense,verify,substitute,therefore",
            expectedPrinciple = "Stepwise execution followed by independent sanity verification",
            operationSummary = "Execute solution step and verify plausibility",
            hintLevel1 = "Work carefully one transformation at a time, preserving units or logical quantifiers.",
            hintLevel2 = "Check limiting cases, signs, dimensions, or substitute back into the original condition.",
            hintLevel3 = "Summarize why the final answer follows logically from the premises.",
            hintLevel4 = "Verify units/domain and summarize your reasoning in two sentences.",
            fullExplanation = kc?.workedExample
                ?: "Always verify final answers by checking units, boundary cases, or substituting back into the original statement.",
            knowledgeComponentId = kc?.id,
            verificationStatus = VerificationStatus.UNAVAILABLE
        )
    )

    override suspend fun buildCheckWorkPlan(
        problemText: String,
        studentAttemptText: String,
        selectedDiscipline: Discipline?,
        matchedKnowledge: KnowledgeComponentEntity?
    ): GuidedProblemPlan {
        val basePlan = buildGuidedProblemPlan(problemText, selectedDiscipline, matchedKnowledge)
        val combinedLower = (studentAttemptText + "\n" + problemText).lowercase(Locale.ROOT)
        val misconceptionFeedback = detectKnownMisconception(combinedLower, matchedKnowledge?.id)
        val summary = buildString {
            append("[Local Work Check · Live AI Unavailable]\n")
            if (misconceptionFeedback != null) {
                append(misconceptionFeedback)
            } else {
                append(
                    "Full line-by-line solution inspection requires live Gemini AI (declined during setup). " +
                        "Walk through Step 1 below so Cogniva can check your reasoning using local rules."
                )
            }
        }
        return basePlan.copy(
            isCheckWorkMode = true,
            preCompletedStepCount = 0,
            workDiagnosticSummary = summary,
            diagnosedMisconception = if (misconceptionFeedback != null) {
                matchedKnowledge?.commonMisconceptions ?: "Misconception detected via local check"
            } else null,
            aiStatus = if (matchedKnowledge != null) VerificationStatus.PARTIALLY_VERIFIED else VerificationStatus.UNAVAILABLE
        )
    }

    override suspend fun generateSimilarPracticeProblem(
        previousProblemText: String,
        discipline: Discipline,
        conceptName: String,
        steps: List<ProblemStepEntity>,
        increaseChallenge: Boolean
    ): SimilarProblemResult = SimilarProblemResult(
        success = false,
        discipline = discipline,
        targetConceptName = conceptName,
        status = VerificationStatus.UNAVAILABLE,
        errorMessage = "Generating fresh transfer practice problems requires live Gemini AI (declined during setup)."
    )

    override suspend fun generateDrillQuestion(
        drillType: DrillType,
        targetMisconception: String?,
        matchedKnowledge: KnowledgeComponentEntity?,
        discipline: Discipline,
        recentMistakes: List<String>
    ): DrillQuestion = DrillQuestion(
        success = false,
        drillType = drillType,
        discipline = discipline,
        conceptName = matchedKnowledge?.conceptName ?: "",
        knowledgeComponentId = matchedKnowledge?.id,
        targetedMisconception = targetMisconception,
        verificationStatus = VerificationStatus.UNAVAILABLE,
        errorMessage = "Generating dynamic Active Recall and Spot-the-Error drills requires live Gemini AI (declined during setup). Under Cogniva's ZeroMock Policy, static questions or simulated grading are never fabricated."
    )

    override suspend fun evaluateDrillAnswer(
        drill: DrillQuestion,
        studentResponse: String,
        selectedOptionId: String?,
        matchedKnowledge: KnowledgeComponentEntity?
    ): DrillEvaluationResult = DrillEvaluationResult(
        isCorrect = false,
        feedbackText = "Live AI evaluation requires Firebase AI Logic (declined during setup). Under Cogniva's ZeroMock Policy, grading is never simulated or fabricated.",
        diagnosedMisconception = null,
        underlyingPrinciple = drill.underlyingPrinciple,
        verificationStatus = VerificationStatus.UNAVAILABLE,
        isSampleGuidance = false
    )

    override suspend fun generateCourseCurriculum(
        context: android.content.Context?,
        sourceText: String,
        attachmentInfo: AttachmentInfo?,
        depth: CurriculumDepth,
        unitScope: CourseUnitScope,
        refinementInstructions: String?,
        selectedDiscipline: Discipline?,
        currentOutlineContext: String?
    ): CourseOutlinePlan = CourseOutlinePlan(
        courseTitle = sourceText.take(80),
        detectedDiscipline = selectedDiscipline ?: Discipline.MATHEMATICS,
        totalUnits = 0,
        totalSkills = 0,
        units = emptyList(),
        aiStatus = VerificationStatus.UNAVAILABLE,
        depth = depth,
        unitScope = unitScope,
        errorMessage = "Dynamic course curriculum generation requires Firebase AI Logic (declined during setup). Under Cogniva's strict ZeroMock Policy, fake courses or mock syllabi are never fabricated."
    )

    override suspend fun generateCourseSkillLesson(
        courseTitle: String,
        unitTitle: String,
        skillName: String,
        skillDescription: String,
        formulaSnippet: String?,
        discipline: Discipline,
        sourceContext: String
    ): Result<CourseSkillLesson> = Result.failure(
        IllegalStateException(
            "Comprehensive lesson generation requires live Gemini AI (declined during setup). Under Cogniva's strict ZeroMock Policy, placeholder lessons are never fabricated."
        )
    )

    override suspend fun generateUnitFlashcards(
        courseTitle: String,
        unitNumber: Int,
        unitTitle: String,
        skills: List<CourseCurriculumSkill>,
        discipline: Discipline,
        sourceContext: String
    ): Result<List<CourseFlashcard>> = Result.failure(
        IllegalStateException(
            "AI flashcard generation requires live Gemini AI (declined during setup). Under Cogniva's strict ZeroMock Policy, static mock flashcards are never fabricated."
        )
    )

    override suspend fun generateLessonExample(
        courseTitle: String,
        unitTitle: String,
        skillName: String,
        skillDescription: String,
        discipline: Discipline,
        lessonSummary: String,
        intent: ExampleGenerationIntent,
        existingExamples: List<LessonExample>,
        recentMisconceptions: List<String>,
        failedCheckpointPrompts: List<String>
    ): Result<LessonExample> = Result.failure(
        IllegalStateException(
            "Generating tailored learning examples (${intent.label}) requires live Gemini AI (declined during setup). Under Cogniva's strict ZeroMock Policy, placeholder examples are never fabricated."
        )
    )

    override suspend fun evaluateLessonPracticeAnswer(
        courseTitle: String,
        skillName: String,
        discipline: Discipline,
        question: LessonPracticeQuestion,
        studentAnswer: String
    ): LessonPracticeEvaluation = LessonPracticeEvaluation(
        isCorrect = false,
        scoreFraction = 0f,
        feedbackText = "Live checkpoint grading requires Firebase AI Logic (declined during setup). Under Cogniva's strict ZeroMock Policy, evaluations are never simulated.",
        diagnosedMisconception = null,
        verificationStatus = VerificationStatus.UNAVAILABLE
    )

    override fun streamLessonChatReply(
        courseTitle: String,
        unitTitle: String,
        skillName: String,
        discipline: Discipline,
        lesson: CourseSkillLesson,
        history: List<LessonChatMessage>,
        userMessage: String,
        activeMisconceptions: List<String>
    ): kotlinx.coroutines.flow.Flow<String> = kotlinx.coroutines.flow.flow {
        throw IllegalStateException(
            "Live lesson chat requires Firebase AI Logic (declined during setup). Under Cogniva's strict ZeroMock Policy, tutor replies are never simulated."
        )
    }

    override suspend fun generatePracticeQuizQuestion(
        scope: QuizScopeContext,
        config: QuizConfiguration,
        questionIndex: Int,
        format: QuizQuestionFormat,
        difficulty: QuizDifficultyLevel,
        previousPrompts: List<String>,
        recentMistakes: List<String>
    ): PracticeQuizQuestionResult = PracticeQuizQuestionResult(
        success = false,
        verificationStatus = VerificationStatus.UNAVAILABLE,
        errorMessage = "Dynamic practice quiz generation requires live Firebase AI Logic (declined during setup). Under Cogniva's strict ZeroMock Policy, static mock questions are never fabricated."
    )

    override suspend fun evaluatePracticeQuizAnswer(
        question: PracticeQuizQuestion,
        answer: QuizQuestionAnswer,
        scope: QuizScopeContext
    ): QuizEvaluationResult = QuizEvaluationResult(
        questionId = question.id,
        isCorrect = false,
        scoreFraction = 0f,
        feedbackText = "Live conceptual grading requires Firebase AI Logic (declined during setup). Under Cogniva's ZeroMock Policy, grading is never simulated.",
        underlyingPrinciple = question.rubricPrinciple,
        verificationStatus = VerificationStatus.UNAVAILABLE,
        errorMessage = "Live AI evaluation is unavailable."
    )

    override suspend fun gradeScratchWorkPhoto(
        context: android.content.Context?,
        imageUriString: String,
        problemText: String,
        currentStepText: String,
        discipline: Discipline
    ): ScratchWorkCheckResult = ScratchWorkCheckResult(
        success = false,
        verdict = ScratchWorkVerdict.ILLEGIBLE,
        verificationStatus = VerificationStatus.UNAVAILABLE,
        errorMessage = "Handwritten scratch-work grading requires live Vision AI. Under Cogniva's ZeroMock Policy, grades are never fabricated."
    )
}
