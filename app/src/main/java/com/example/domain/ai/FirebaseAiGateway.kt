package com.example.domain.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import com.example.data.local.entity.KnowledgeComponentEntity
import com.example.data.local.entity.ProblemStepEntity
import com.example.domain.engine.DocumentAttachmentProcessor
import com.example.domain.engine.TutoringFlowSupport
import com.example.domain.model.AttachmentInfo
import com.example.domain.model.Discipline
import com.example.domain.model.PracticeQuizQuestion
import com.example.domain.model.PracticeQuizQuestionResult
import com.example.domain.model.QuizConfiguration
import com.example.domain.model.QuizDifficultyLevel
import com.example.domain.model.QuizEvaluationResult
import com.example.domain.model.QuizOption
import com.example.domain.model.QuizQuestionAnswer
import com.example.domain.model.QuizQuestionFormat
import com.example.domain.model.QuizScopeContext
import com.example.domain.model.ResponseClassification
import com.example.domain.model.VerificationStatus
import com.google.firebase.ai.type.ThinkingLevel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

private const val TAG = "FirebaseAiGateway"

private val RAW_JSON_T_LATEX_TAIL = Regex(
    """^(?:heta|au|anh?|imes|ext(?:rm|bf|sf)?|frac|ilde|riangle|herefore|op|o)(?![a-zA-Z])"""
)
private val RAW_JSON_N_LATEX_TAIL_MATH = Regex(
    """^(?:u|abla|eq|e|otin|ot|eg|atural|less|gtr|parallel)(?![a-zA-Z])"""
)
private val RAW_JSON_N_LATEX_TAIL_PROSE = Regex(
    """^(?:u|abla|eq|otin|less|gtr|parallel)(?![a-zA-Z])"""
)

/**
 * Builds the live Gemini Socratic evaluation prompt using the full step context
 * (including expectedKeywords and operationSummary), explicit acceptance of mathematically
 * equivalent methods/shortcuts, separate method/calculation/unit diagnostics, and strict
 * LaTeX delimiter hygiene.
 */
internal fun buildEvaluationPrompt(
    step: ProblemStepEntity,
    studentResponse: String,
    problemText: String,
    matchedKnowledge: KnowledgeComponentEntity?,
    recentDialogue: List<String>,
    unsatisfiedPrerequisites: List<ProblemStepEntity> = emptyList()
): String {
    val dialogueContext = if (recentDialogue.isEmpty()) {
        "None yet."
    } else {
        recentDialogue.takeLast(6).joinToString("\n")
    }
    val keywords = step.expectedKeywords.trim().ifBlank { "None specified" }
    val operation = step.operationSummary.trim().ifBlank { "None specified" }
    val roleLine = step.stepRole.trim().takeIf { it.isNotBlank() }?.let { "Step Role: $it\n" }.orEmpty()
    val objectiveLine = step.objective.trim().takeIf { it.isNotBlank() }?.let { "Step Objective: $it\n" }.orEmpty()
    val validityLine = step.validityRationale.trim().takeIf { it.isNotBlank() }?.let { "Validity / Dependency Rationale (DO NOT spoil unless student earned it): $it\n" }.orEmpty()
    val requiredOutputLine = step.requiredOutputSummary.trim().takeIf { it.isNotBlank() }?.let { "Required Step Output (feeds later steps): $it\n" }.orEmpty()
    val prereqWarning = if (unsatisfiedPrerequisites.isNotEmpty()) {
        val names = unsatisfiedPrerequisites.joinToString("; ") { "Step ${it.stepIndex + 1} (${it.title})" }
        "UNSATISFIED PREREQUISITE STEPS: $names. Verify whether the student already established consistent quantities/units from these prerequisite(s) before accepting downstream calculations.\n"
    } else ""

    return """
        Evaluate this university student's response to the current Socratic step.
        Problem: $problemText
        Current Step (${step.title}): ${step.promptQuestion}
        ${roleLine}${objectiveLine}Operation Summary: $operation
        Expected Principle: ${step.expectedPrinciple}
        Expected Keywords / Concepts: $keywords
        ${requiredOutputLine}${validityLine}${prereqWarning}Verified Knowledge Misconception Note: ${matchedKnowledge?.commonMisconceptions ?: "None"}

        Recent Dialogue Context:
        $dialogueContext

        Latest Student Message:
        $studentResponse

        PEDAGOGICAL & EQUIVALENCE RULES (STRICT):
        1. ACCEPT EQUIVALENT METHODS & SHORTCUTS: If the student uses a mathematically equivalent shortcut, algebraic rearrangement, or alternative representation that differs from the preferred multi-step derivation, accept it as valid! For example, converting 680 k\Omega to M\Omega by dividing directly by 10^3 (680 \div 10^3 = 0.68 M\Omega) is 100% mathematically equivalent to converting to base ohms first ((680 \times 10^3) / 10^6 = 0.68 M\Omega). NEVER reject or repeatedly challenge a valid shortcut just because it skips an intermediate base-unit step.
        2. LOGICAL DEPENDENCIES & UNITS: Verify that prerequisite relationships hold — consistent quantities/units before substitution, and both units and physical meaning checked on final calculation/verification steps. Do NOT accept a final numerical answer on a CALCULATE/VERIFY step without verifying units and physical meaning when applicable.
        3. SEPARATE DIAGNOSTICS: Evaluate independently:
           - methodCorrect: Is the student's chosen method/principle/shortcut mathematically valid?
           - calculationCorrect: Is any numerical arithmetic shown accurate? (Set null if no calculation was provided yet.)
           - unitCorrect: Are units correct? (Set false only if units are wrong or omitted when explicitly required; null if not applicable yet.)
           - missingInformation: If the method is valid but the final numerical result, unit, or physical meaning is still missing, name specifically what remains (e.g. "final numerical result and unit"); otherwise empty string.
        4. CLASSIFY PRECISELY:
           - CORRECT: Valid reasoning/method AND complete answer for what this step asks (or correct calculation, unit & meaning when required).
           - PARTIALLY_CORRECT: Clearly state which part IS correct (e.g., valid method or shortcut) and which specific part is incomplete or wrong (e.g., missing calculation or wrong unit). NEVER pretend a valid method is incorrect!
           - INCORRECT: Fundamental conceptual or mathematical error in the method/principle.
           - UNCLEAR: Too vague to assess.
           - NO_MEANINGFUL_ATTEMPT: Off-topic, blank, or refusal.
        5. DO NOT REPEAT CHALLENGES: Check Recent Dialogue Context. If the student already correctly answered the underlying concept or valid shortcut in an earlier turn, explicitly affirm it and DO NOT repeat the same question challenging it.
        6. PROGRESSION: Only set shouldAdvanceStep = true when classification is CORRECT, methodCorrect is not false, calculationCorrect is not false, unitCorrect is not false, and missingInformation is empty.
        7. RESPONSE SHAPE:
           - If shouldAdvanceStep is false: feedbackText MUST acknowledge any valid reasoning first, pinpoint the single remaining gap/error, and end with ONE targeted Socratic follow-up question.
           - If shouldAdvanceStep is true: affirm specifically what the student reasoned well in 1-2 concise sentences with NO question mark, NO follow-up question, and NO preview/transition into the next step.
        8. CLEAN LATEX DELIMITERS: Wrap ONLY pure math expressions/values in $...$ (or $$...$$ for display equations). NEVER put English prose words, commas, or periods spanning clauses inside $...$ (write e.g. "If $680\text{ k}\Omega$ equals $680 \times 10^3\,\Omega$, how do you convert to M$\Omega$ where $1\text{ M}\Omega = 10^6\,\Omega$?").
    """.trimIndent()
}

internal fun sanitizePrerequisiteIndices(rawIndices: List<Int>, stepIndex: Int): String =
    rawIndices
        .filter { it in 0 until stepIndex }
        .distinct()
        .sorted()
        .joinToString(",")

internal fun buildGuidedPlanPrompt(
    problemText: String,
    selectedDiscipline: Discipline?,
    matchedKnowledge: KnowledgeComponentEntity?
): String {
    val kcContext = matchedKnowledge?.let {
        "Verified Knowledge Base Match:\nConcept: ${it.conceptName}\nFormula: ${it.formula}\n" +
            "Conditions: ${it.applicableConditions}\nCommon Misconception: ${it.commonMisconceptions}\nSource: ${it.sourceReference}"
    } ?: "No pre-seeded Knowledge Component matched directly; reason rigorously from first principles without inventing textbook citations."

    return """
        You are Cogniva AI, a patient, rigorous university Socratic tutor.
        Decompose the following university problem into a LOGICALLY CONNECTED sequence of instructional steps matching its genuine conceptual and mathematical complexity (no artificial step cap — concise for direct questions, granular for multi-part derivations, unit conversions, circuits, or proofs).

        INSTRUCTIONAL STEP ARCHITECTURE (every step MUST connect its output to the next step's input):
        - Assign each step a dynamic stepRole: IDENTIFY (select law/principle/model), CONVERT (prepare consistent SI or compatible units/quantities), SETUP (establish equations/constraints/free-body/assumptions), SUBSTITUTE (insert known quantities into the relationship), CALCULATE (evaluate result with correct units & physical meaning), DERIVE (symbolic manipulation/proof step), ANALYZE (interpret case/algorithm/qualitative condition), or VERIFY (check units, sign, boundary condition, or physical meaning).
        - objective: 1 concise sentence explaining WHAT this step accomplishes (safe to show in Socratic mode without spoiling the answer).
        - promptQuestion: Single clear Socratic question asking the student to think, set up, or compute this step (NEVER reveal the answer or final formula here unless it is a given).
        - validityRationale: Concise explanation of HOW the step is performed and WHY it is valid / necessary before proceeding (shown ONLY via hints or Reveal Step / Worked Solution).
        - prerequisiteStepIndices: Exact 0-based indices of EARLIER steps (strictly less than this step's index) whose output feeds directly into this step. Example: Step 0 has [], Step 1 converting quantities may have [], Step 2 substituting may have [0, 1], Step 3 calculating may have [2].
        - requiredOutputSummary: The exact concrete artifact, expression, quantity, unit, or conclusion this step produces for downstream steps.
        - keyFormulaLatex: Pure LaTeX equation/expression representing the core result of this step (NO surrounding $ or $$ delimiters; empty string if purely qualitative). Shown ONLY when completed or revealed.
        - hintLevel1..4: Progressive scaffolding moving from concept pointer -> principle -> problem application -> immediate next operation without finishing the problem.
        - fullExplanation: Crisp, connected textbook-style explanation of this step (2-4 sentences) including the key operation, unit handling, and physical/mathematical meaning where applicable.

        DEPENDENCY & LATEX RULES:
        - NEVER dump the complete solution upfront in promptQuestion or objective.
        - Make sure unit conversions happen BEFORE substitution when units are mixed, and final calculation steps check BOTH units and physical meaning/sign.
        - Wrap ONLY pure math expressions inside $...$ (or $$...$$ for display equations) in prose fields; never put English clauses inside $...$.
        - Inside LaTeX `\text{...}`, NEVER put math-mode commands like `\Omega`, `\mu`, `\Delta`, `\theta`, `\pi`, or `\times`; write them outside `\text{}` (e.g. `35.27\,\Omega` or `35.27\text{ }\Omega`, `3\,\mu\text{m}`).
        - Selected discipline hint: ${selectedDiscipline?.label ?: "Auto-detect"}.
        $kcContext

        Problem:
        $problemText
    """.trimIndent()
}

internal fun parsePlannedStepBlueprints(
    json: JSONObject,
    matchedKnowledgeId: String?
): List<PlannedStepBlueprint> {
    val stepsArr = json.optJSONArray("steps") ?: return emptyList()
    val result = mutableListOf<PlannedStepBlueprint>()
    for (idx in 0 until stepsArr.length()) {
        val obj = stepsArr.optJSONObject(idx) ?: continue
        val rawPrereqs = obj.optJSONArray("prerequisiteStepIndices")
        val prereqList = if (rawPrereqs != null) {
            buildList {
                for (p in 0 until rawPrereqs.length()) {
                    val value = rawPrereqs.optInt(p, -1)
                    if (value >= 0) add(value)
                }
            }
        } else {
            emptyList()
        }
        val cleanFormula = obj.optString("keyFormulaLatex", "")
            .trim()
            .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            ?.removePrefix("$$")?.removeSuffix("$$")
            ?.removePrefix("$")?.removeSuffix("$")
            ?.trim()
            .orEmpty()
        val rawRole = obj.optString("stepRole", "")
            .trim()
            .uppercase(java.util.Locale.ROOT)
            .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            .orEmpty()
        result.add(
            PlannedStepBlueprint(
                stepIndex = idx,
                title = obj.optString("title", "Step ${idx + 1}").trim(),
                promptQuestion = obj.optString("promptQuestion", "").trim(),
                expectedKeywords = obj.optString("expectedKeywords", "").trim(),
                expectedPrinciple = obj.optString("expectedPrinciple", "").trim(),
                operationSummary = obj.optString("operationSummary", "").trim(),
                hintLevel1 = obj.optString("hintLevel1", "").trim(),
                hintLevel2 = obj.optString("hintLevel2", "").trim(),
                hintLevel3 = obj.optString("hintLevel3", "").trim(),
                hintLevel4 = obj.optString("hintLevel4", "").trim(),
                fullExplanation = obj.optString("fullExplanation", "").trim(),
                knowledgeComponentId = matchedKnowledgeId,
                verificationStatus = if (matchedKnowledgeId != null) {
                    VerificationStatus.VERIFIED
                } else {
                    VerificationStatus.PARTIALLY_VERIFIED
                },
                stepRole = rawRole,
                objective = obj.optString("objective", "")
                    .trim()
                    .takeIf { !it.equals("null", ignoreCase = true) }
                    .orEmpty(),
                validityRationale = obj.optString("validityRationale", "")
                    .trim()
                    .takeIf { !it.equals("null", ignoreCase = true) }
                    .orEmpty(),
                prerequisiteStepIndices = sanitizePrerequisiteIndices(prereqList, idx),
                requiredOutputSummary = obj.optString("requiredOutputSummary", "")
                    .trim()
                    .takeIf { !it.equals("null", ignoreCase = true) }
                    .orEmpty(),
                keyFormulaLatex = cleanFormula
            )
        )
    }
    return result
}

/**
 * Parses the structured JSON evaluation from Gemini and deterministically reconciles
 * classification, diagnostic flags, and shouldAdvanceStep so inconsistent model outputs
 * can never prematurely advance a tutoring step.
 */
internal fun parseAndReconcileEvaluationJson(
    rawJson: String,
    hasMatchedKnowledge: Boolean
): ReasoningEvaluation {
    val json = parseAiJsonObject(rawJson)
    val clsName = json.optString("classification", "UNCLEAR")
    val rawClassification = ResponseClassification.entries.firstOrNull { it.name == clsName }
        ?: ResponseClassification.UNCLEAR
    val rawFeedback = json.getString("feedbackText")
    val misconception = json.optString("diagnosedMisconception", "")
        .takeIf { it.isNotBlank() && it != "null" }
    val rawAdvance = json.optBoolean("shouldAdvanceStep", false)
    val methodCorrect = if (json.has("methodCorrect") && !json.isNull("methodCorrect")) {
        json.optBoolean("methodCorrect")
    } else null
    val calculationCorrect = if (json.has("calculationCorrect") && !json.isNull("calculationCorrect")) {
        json.optBoolean("calculationCorrect")
    } else null
    val unitCorrect = if (json.has("unitCorrect") && !json.isNull("unitCorrect")) {
        json.optBoolean("unitCorrect")
    } else null
    val missingInfo = json.optString("missingInformation", "")
        .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }

    val draft = ReasoningEvaluation(
        classification = rawClassification,
        feedbackText = rawFeedback,
        diagnosedMisconception = misconception,
        shouldAdvanceStep = rawAdvance,
        verificationStatus = if (hasMatchedKnowledge) VerificationStatus.VERIFIED else VerificationStatus.PARTIALLY_VERIFIED,
        isSampleGuidance = false,
        methodCorrect = methodCorrect,
        calculationCorrect = calculationCorrect,
        unitCorrect = unitCorrect,
        missingInformation = missingInfo
    )
    val reconciled = TutoringFlowSupport.reconcileEvaluationProgression(draft)
    val feedback = if (reconciled.shouldAdvanceStep) {
        TutoringFlowSupport.stripTrailingQuestionWhenAdvancing(rawFeedback)
    } else {
        rawFeedback
    }

    return draft.copy(
        classification = reconciled.classification,
        shouldAdvanceStep = reconciled.shouldAdvanceStep,
        feedbackText = feedback
    )
}

internal fun parseScratchWorkCheckJson(rawJson: String): ScratchWorkCheckResult {
    if (rawJson.isBlank()) {
        return ScratchWorkCheckResult(
            success = false,
            verdict = ScratchWorkVerdict.ILLEGIBLE,
            verificationStatus = VerificationStatus.FAILED,
            errorMessage = "Received an empty response while analyzing the photo."
        )
    }
    return try {
        val json = parseAiJsonObject(rawJson)
        val rawVerdict = json.optString("verdict", "ILLEGIBLE").trim().uppercase(Locale.ROOT)
        val verdict = ScratchWorkVerdict.entries.firstOrNull { it.name == rawVerdict }
            ?: ScratchWorkVerdict.ILLEGIBLE
        val transcribed = json.optString("transcribedWork", "")
            .trim()
            .takeUnless { it.equals("null", ignoreCase = true) }
            .orEmpty()
        val firstError = json.optString("firstErrorStep", "")
            .trim()
            .takeUnless { it.equals("null", ignoreCase = true) }
            .orEmpty()
        val diagnosis = json.optString("diagnosis", "")
            .trim()
            .takeUnless { it.equals("null", ignoreCase = true) }
            .orEmpty()
        val hint = json.optString("hintToFix", "")
            .trim()
            .takeUnless { it.equals("null", ignoreCase = true) }
            .orEmpty()
        val errorCategory = json.optString("errorCategory", "NONE")
            .trim()
            .uppercase(Locale.ROOT)

        ScratchWorkCheckResult(
            success = true,
            verdict = verdict,
            transcribedWork = transcribed,
            firstErrorStep = firstError,
            diagnosis = diagnosis.ifBlank {
                if (verdict == ScratchWorkVerdict.ILLEGIBLE) {
                    "The handwriting could not be read reliably. Please take a brighter, closer photo."
                } else {
                    ""
                }
            },
            hintToFix = hint,
            errorCategory = errorCategory,
            verificationStatus = if (verdict == ScratchWorkVerdict.ILLEGIBLE) {
                VerificationStatus.PARTIALLY_VERIFIED
            } else {
                VerificationStatus.VERIFIED
            }
        )
    } catch (e: Exception) {
        ScratchWorkCheckResult(
            success = false,
            verdict = ScratchWorkVerdict.ILLEGIBLE,
            verificationStatus = VerificationStatus.FAILED,
            errorMessage = CognivaBrandSanitizer.sanitizeErrorOrStatus(
                e.localizedMessage,
                "Could not parse scratch-work evaluation."
            )
        )
    }
}

/**
 * Escapes single-backslash LaTeX commands inside Gemini JSON string literals (such as `\rho`, `\nu`,
 * `\theta`, `\frac`, `\beta`, `\gamma`, `\vec`) before [JSONObject] parses them so `\r`/`\n`/`\t`/`\f`/`\b`
 * are not silently converted into ASCII control characters or invalid JSON escapes.
 */
internal fun repairAiLatexJsonEscapes(rawJson: String): String {
    var source = rawJson.trim()
    if (source.startsWith("```")) {
        val firstNewline = source.indexOf('\n')
        if (firstNewline != -1) {
            source = source.substring(firstNewline + 1)
        }
        if (source.endsWith("```")) {
            source = source.dropLast(3)
        }
        source = source.trim()
    }
    if (!source.contains('\\')) return source

    val len = source.length
    val out = StringBuilder(len + 32)
    var inString = false
    var inDollarMath = false
    var i = 0

    while (i < len) {
        val ch = source[i]
        if (!inString) {
            out.append(ch)
            if (ch == '"') {
                inString = true
                inDollarMath = false
            }
            i++
            continue
        }

        if (ch == '"') {
            out.append('"')
            inString = false
            inDollarMath = false
            i++
            continue
        }

        if (source.startsWith("$$", i)) {
            inDollarMath = !inDollarMath
            out.append("$$")
            i += 2
            continue
        }

        if (ch == '$') {
            inDollarMath = !inDollarMath
            out.append('$')
            i++
            continue
        }

        if (ch == '\\') {
            val esc = source.getOrNull(i + 1)
            when (esc) {
                null -> {
                    out.append('\\')
                    i++
                }
                '\\', '"', '/' -> {
                    out.append('\\').append(esc)
                    i += 2
                }
                'u' -> {
                    val hasFourHex = i + 5 < len && (2..5).all { offset ->
                        val h = source[i + offset]
                        h in '0'..'9' || h in 'a'..'f' || h in 'A'..'F'
                    }
                    if (hasFourHex) {
                        out.append(source, i, i + 6)
                        i += 6
                    } else {
                        out.append("\\\\")
                        i++
                    }
                }
                'r', 'f', 'b' -> {
                    val next = source.getOrNull(i + 2)
                    if (next != null && (next in 'A'..'Z' || next in 'a'..'z')) {
                        out.append("\\\\")
                        i++
                    } else {
                        out.append('\\').append(esc)
                        i += 2
                    }
                }
                't' -> {
                    val tail = source.substring((i + 2).coerceAtMost(len))
                    if (RAW_JSON_T_LATEX_TAIL.containsMatchIn(tail)) {
                        out.append("\\\\")
                        i++
                    } else {
                        out.append("\\t")
                        i += 2
                    }
                }
                'n' -> {
                    val tail = source.substring((i + 2).coerceAtMost(len))
                    val regex = if (inDollarMath) RAW_JSON_N_LATEX_TAIL_MATH else RAW_JSON_N_LATEX_TAIL_PROSE
                    if (regex.containsMatchIn(tail)) {
                        out.append("\\\\")
                        i++
                    } else {
                        out.append("\\n")
                        i += 2
                    }
                }
                else -> {
                    // Invalid JSON escape such as \gamma, \sigma, \vec, \sqrt, \(, \)
                    out.append("\\\\")
                    i++
                }
            }
            continue
        }

        out.append(ch)
        i++
    }
    return out.toString()
}

private fun parseAiJsonObject(rawJson: String): JSONObject =
    JSONObject(repairAiLatexJsonEscapes(extractRawJsonObject(rawJson)))

/**
 * Multi-provider dynamic AI gateway supporting Firebase AI Logic (Gemini), Groq Cloud, and Mistral AI.
 * Active provider and model slots are resolved at runtime from admin-configured [configFlow].
 * Student-facing notices and errors are consistently branded as Cogniva AI, and ZeroMock integrity
 * holds end-to-end (failures surface transparently without fabricating results).
 */
class FirebaseAiGateway(
    private val configFlow: StateFlow<AiEngineConfig> = MutableStateFlow(AiEngineConfig()),
    usageChecker: (() -> AiQuotaCheckResult)? = null,
    usageRecorder: (suspend (
        provider: AiProviderType,
        modelId: String,
        taskType: AiTaskType,
        usage: AiTokenUsage,
        latencyMs: Long,
        success: Boolean
    ) -> Unit)? = null
) : CognivaAiGateway {

    private val transport = AiBackendTransport(
        configFlow = configFlow,
        usageChecker = usageChecker,
        usageRecorder = usageRecorder
    )

    override val liveAiAvailable: Boolean
        get() {
            val cfg = configFlow.value
            val primaryReady = AiProviderCredentials.isConfigured(cfg.activeProvider) &&
                cfg.selectionFor(cfg.activeProvider).primaryModel.isNotBlank()
            if (primaryReady) return true
            if (cfg.taskRoutingEnabled || cfg.allowCrossProviderFallback) {
                return AiProviderType.entries.any { provider ->
                    AiProviderCredentials.isConfigured(provider) &&
                        cfg.selectionFor(provider).primaryModel.isNotBlank()
                }
            }
            return false
        }

    override val capabilityStatus: VerificationStatus
        get() = if (liveAiAvailable) VerificationStatus.VERIFIED else VerificationStatus.UNAVAILABLE

    override val capabilityNotice: String
        get() = if (liveAiAvailable) {
            "Live Cogniva AI & Vision OCR active. Explanations are grounded in verified Knowledge Base records alongside Socratic reasoning."
        } else {
            "Cogniva AI engine is currently awaiting configuration by an administrator. Verified Knowledge Base records remain available."
        }

    private suspend fun generateJson(
        schema: AiSchemaField.ObjectField,
        promptText: String,
        bitmaps: List<Bitmap> = emptyList(),
        maxTokens: Int = 4096,
        thinkingLevel: ThinkingLevel = ThinkingLevel.LOW,
        taskType: AiTaskType = AiTaskType.SOCRATIC_TUTORING
    ): String = transport.generateStructuredJson(
        schema = schema,
        promptText = promptText,
        bitmaps = bitmaps,
        maxOutputTokens = maxTokens,
        thinkingLevel = thinkingLevel,
        taskType = taskType
    )

    override suspend fun extractAttachment(
        context: Context?,
        attachment: AttachmentInfo
    ): AttachmentExtractionResult {
        if (context == null) {
            return AttachmentExtractionResult(
                extractedText = null,
                status = VerificationStatus.FAILED,
                message = "Android context missing for attachment decoding.",
                detectedMissingOrAmbiguous = "Could not inspect URI."
            )
        }

        val bitmap: Bitmap? = if (attachment.isPdf) {
            DocumentAttachmentProcessor.renderPdfFirstPagePreview(context, Uri.parse(attachment.uriString), maxWidthPx = 1400)
        } else {
            decodeScaledBitmap(context, Uri.parse(attachment.uriString))
        }

        if (bitmap == null) {
            return AttachmentExtractionResult(
                extractedText = null,
                status = VerificationStatus.FAILED,
                message = "Could not decode image/PDF pixels from ${attachment.displayName}. Please upload a clearer photo or type the problem.",
                detectedMissingOrAmbiguous = "Attachment unreadable."
            )
        }

        return try {
            val promptText =
                "Perform strict academic OCR on this student problem image/page. " +
                    "Transcribe the problem statement (questions, equations, numbers, units) faithfully in extractedText, using standard LaTeX ($...$ / $$...$$) for fractions, roots, vectors, integrals, or matrices. " +
                    "If handwritten or typed student working/calculations/attempt appear alongside or below the problem, transcribe them separately in studentAttemptText WITHOUT fixing any student errors. " +
                    "NEVER invent missing values or silently guess illegible text. If any portion is blurry or cropped, mark confidence LOW or MEDIUM and list ambiguities."
            val rawJson = generateJson(
                schema = AiGatewaySchemas.ocrSchema,
                promptText = promptText,
                bitmaps = listOf(bitmap),
                taskType = AiTaskType.VISION_OCR
            )
            val json = parseAiJsonObject(rawJson)
            val isReadable = json.optBoolean("isReadable", false)
            val extracted = json.optString("extractedText", "").trim()
            val detectedAttempt = json.optString("studentAttemptText", "").trim()
                .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            val confidence = json.optString("confidence", "LOW")
            val subjectStr = json.optString("detectedSubject", "")
            val detectedDiscipline = Discipline.entries.firstOrNull {
                subjectStr.contains(it.label, ignoreCase = true) ||
                    it.label.contains(subjectStr, ignoreCase = true)
            }
            val ambiguities = json.optString("ambiguitiesOrMissing", "Please review extracted notation.")

            if (!isReadable || extracted.isBlank()) {
                AttachmentExtractionResult(
                    extractedText = extracted.ifBlank { null },
                    status = VerificationStatus.FAILED,
                    message = "Image was too unclear to extract reliably ($ambiguities). Please upload a clearer photo or transcribe the question below.",
                    detectedMissingOrAmbiguous = ambiguities,
                    detectedDiscipline = detectedDiscipline,
                    detectedStudentAttempt = detectedAttempt
                )
            } else {
                val status = if (confidence == "HIGH") VerificationStatus.VERIFIED else VerificationStatus.PARTIALLY_VERIFIED
                AttachmentExtractionResult(
                    extractedText = extracted,
                    status = status,
                    message = "Cogniva AI Vision OCR extracted problem ($confidence confidence). Please confirm or edit any mathematical notation below before starting.",
                    detectedMissingOrAmbiguous = ambiguities,
                    detectedDiscipline = detectedDiscipline,
                    detectedStudentAttempt = detectedAttempt
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Vision OCR failed", e)
            val cleanErr = CognivaBrandSanitizer.sanitizeErrorOrStatus(e.localizedMessage, "OCR request failed")
            AttachmentExtractionResult(
                extractedText = null,
                status = VerificationStatus.FAILED,
                message = "Cogniva AI Vision OCR failed: $cleanErr. Please type the problem statement below rather than guessing.",
                detectedMissingOrAmbiguous = cleanErr
            )
        }
    }

    override suspend fun buildGuidedProblemPlan(
        problemText: String,
        selectedDiscipline: Discipline?,
        matchedKnowledge: KnowledgeComponentEntity?
    ): GuidedProblemPlan {
        val promptText = buildGuidedPlanPrompt(
            problemText = problemText,
            selectedDiscipline = selectedDiscipline,
            matchedKnowledge = matchedKnowledge
        )

        return try {
            val rawJson = generateJson(
                schema = AiGatewaySchemas.planSchema,
                promptText = promptText,
                taskType = AiTaskType.MATH_REASONING
            )
            val json = parseAiJsonObject(rawJson)
            val steps = parsePlannedStepBlueprints(json, matchedKnowledge?.id)
            val discLabel = json.optString("discipline", selectedDiscipline?.label ?: "Mathematics")
            val resolvedDisc = selectedDiscipline
                ?: Discipline.entries.firstOrNull { discLabel.contains(it.label, ignoreCase = true) }
                ?: Discipline.MATHEMATICS

            GuidedProblemPlan(
                title = json.optString("title", "${resolvedDisc.label} Guided Session"),
                detectedDiscipline = resolvedDisc,
                detectedTopic = json.optString("topic", matchedKnowledge?.topic ?: resolvedDisc.label),
                detectedSubtopic = json.optString("subtopic", matchedKnowledge?.subtopic ?: "Guided Reasoning"),
                givenSummary = json.optString("givenSummary", "See problem statement"),
                requiredSummary = json.optString("requiredSummary", "Target unknown"),
                missingInfoNotes = json.optString("missingInfoNotes", "None noted"),
                primaryKnowledgeComponentId = matchedKnowledge?.id,
                steps = steps.ifEmpty { throw IllegalStateException("Empty steps returned") },
                aiStatus = if (matchedKnowledge != null) VerificationStatus.VERIFIED else VerificationStatus.PARTIALLY_VERIFIED,
                isIllustrativeGuidance = false,
                capabilityNotice = capabilityNotice
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to generate Socratic plan", e)
            val cleanErr = CognivaBrandSanitizer.sanitizeErrorOrStatus(e.localizedMessage, "Cogniva AI plan generation failed")
            GuidedProblemPlan(
                title = "Session Setup Error",
                detectedDiscipline = selectedDiscipline ?: Discipline.MATHEMATICS,
                detectedTopic = matchedKnowledge?.topic ?: "Unclassified",
                detectedSubtopic = "AI Error",
                givenSummary = problemText.take(200),
                requiredSummary = "Unavailable due to AI failure",
                missingInfoNotes = "Error: $cleanErr",
                primaryKnowledgeComponentId = matchedKnowledge?.id,
                steps = listOf(
                    PlannedStepBlueprint(
                        stepIndex = 0,
                        title = "AI Request Failed",
                        promptQuestion = "Cogniva AI planning failed ($cleanErr). Please check connection or retry.",
                        expectedKeywords = "",
                        expectedPrinciple = "Error recovery",
                        operationSummary = "AI error surfaced transparently",
                        hintLevel1 = "Retry submitting or check connectivity.",
                        hintLevel2 = "Cogniva AI returned an error: $cleanErr",
                        hintLevel3 = "No step plan was fabricated.",
                        hintLevel4 = "Please try creating the session again.",
                        fullExplanation = cleanErr,
                        knowledgeComponentId = matchedKnowledge?.id,
                        verificationStatus = VerificationStatus.FAILED
                    )
                ),
                aiStatus = VerificationStatus.FAILED,
                isIllustrativeGuidance = false,
                capabilityNotice = "Cogniva AI request failed: $cleanErr"
            )
        }
    }

    override suspend fun buildCheckWorkPlan(
        problemText: String,
        studentAttemptText: String,
        selectedDiscipline: Discipline?,
        matchedKnowledge: KnowledgeComponentEntity?
    ): GuidedProblemPlan {
        val kcContext = matchedKnowledge?.let {
            "Verified Knowledge Base Match:\nConcept: ${it.conceptName}\nFormula: ${it.formula}\n" +
                "Conditions: ${it.applicableConditions}\nCommon Misconception: ${it.commonMisconceptions}\nSource: ${it.sourceReference}"
        } ?: "No pre-seeded Knowledge Component matched directly; reason rigorously from first principles without inventing textbook citations."

        val attemptSection = studentAttemptText.trim().ifBlank {
            "(Student indicated their working is included inside the problem text above — examine that attempt carefully.)"
        }

        val promptText = """
            You are Cogniva AI in "Check My Work" Socratic mode for university students.
            1. Decompose the problem dynamically into a LOGICALLY CONNECTED sequence of instructional steps matching its genuine mathematical stages (no artificial step cap). For each step, populate stepRole (IDENTIFY, CONVERT, SETUP, SUBSTITUTE, CALCULATE, DERIVE, ANALYZE, VERIFY), objective, validityRationale, prerequisiteStepIndices (0-based indices strictly less than the current step index), requiredOutputSummary, and keyFormulaLatex (pure LaTeX without $$/$ delimiters, empty if qualitative).
            2. Carefully inspect the student's submitted working line by line against those connected steps.
            3. Set preCompletedStepCount to the exact count of consecutive initial steps (starting from Step 1, value from 0 up to steps.size) that the student ALREADY completed accurately without error.
               - If Step 1 has an error, preCompletedStepCount = 0.
               - If Step 1 is valid and Step 2 contains an error or is incomplete, preCompletedStepCount = 1.
               - Only set preCompletedStepCount = steps.size if every single step is completely solved and mathematically sound.
            4. Write workDiagnosticSummary:
               - Specifically credit what the student did right in their attempt (mentioning their actual terms/values).
               - If a mistake or gap exists, pinpoint the EXACT step/line where reasoning drifted and ask ONE focused Socratic question to guide them past it WITHOUT giving away the final numerical answer.
               - If everything is already sound, congratulate them concisely on completing the reasoning cleanly and invite them to finalize verification.
            5. Set diagnosedMisconception if a conceptual or sign/algebraic slip occurred, or empty string if none.
            6. Format math cleanly using standard LaTeX: wrap ONLY pure math expressions inside $...$ (or $$...$$ for display blocks); never put English clauses inside $...$.
            Selected discipline hint: ${selectedDiscipline?.label ?: "Auto-detect"}.
            $kcContext

            Problem:
            $problemText

            Student's Attempt / Working:
            $attemptSection
        """.trimIndent()

        return try {
            val rawJson = generateJson(
                schema = AiGatewaySchemas.checkWorkPlanSchema,
                promptText = promptText,
                taskType = AiTaskType.MATH_REASONING
            )
            val json = parseAiJsonObject(rawJson)
            val steps = parsePlannedStepBlueprints(json, matchedKnowledge?.id)
                .ifEmpty { throw IllegalStateException("Empty steps returned") }

            val discLabel = json.optString("discipline", selectedDiscipline?.label ?: "Mathematics")
            val resolvedDisc = selectedDiscipline
                ?: Discipline.entries.firstOrNull { discLabel.contains(it.label, ignoreCase = true) }
                ?: Discipline.MATHEMATICS

            val preCompleted = json.optInt("preCompletedStepCount", 0).coerceIn(0, steps.size)
            val diagnostic = json.optString("workDiagnosticSummary", "").trim()
            val misconception = json.optString("diagnosedMisconception", "")
                .trim()
                .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }

            GuidedProblemPlan(
                title = json.optString("title", "${resolvedDisc.label} Work Check"),
                detectedDiscipline = resolvedDisc,
                detectedTopic = json.optString("topic", matchedKnowledge?.topic ?: resolvedDisc.label),
                detectedSubtopic = json.optString("subtopic", matchedKnowledge?.subtopic ?: "Work Check & Diagnosis"),
                givenSummary = json.optString("givenSummary", "See problem statement"),
                requiredSummary = json.optString("requiredSummary", "Target unknown"),
                missingInfoNotes = json.optString("missingInfoNotes", "None noted"),
                primaryKnowledgeComponentId = matchedKnowledge?.id,
                steps = steps,
                aiStatus = if (matchedKnowledge != null) VerificationStatus.VERIFIED else VerificationStatus.PARTIALLY_VERIFIED,
                isIllustrativeGuidance = false,
                capabilityNotice = capabilityNotice,
                isCheckWorkMode = true,
                preCompletedStepCount = preCompleted,
                workDiagnosticSummary = diagnostic,
                diagnosedMisconception = misconception
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to run Check My Work analysis", e)
            val cleanErr = CognivaBrandSanitizer.sanitizeErrorOrStatus(e.localizedMessage, "Cogniva AI work check failed")
            GuidedProblemPlan(
                title = "Work Check Error",
                detectedDiscipline = selectedDiscipline ?: Discipline.MATHEMATICS,
                detectedTopic = matchedKnowledge?.topic ?: "Unclassified",
                detectedSubtopic = "AI Error",
                givenSummary = problemText.take(200),
                requiredSummary = "Unavailable due to AI failure",
                missingInfoNotes = "Error: $cleanErr",
                primaryKnowledgeComponentId = matchedKnowledge?.id,
                steps = listOf(
                    PlannedStepBlueprint(
                        stepIndex = 0,
                        title = "AI Request Failed",
                        promptQuestion = "Cogniva AI work check failed ($cleanErr). Please check connection or retry.",
                        expectedKeywords = "",
                        expectedPrinciple = "Error recovery",
                        operationSummary = "AI error surfaced transparently",
                        hintLevel1 = "Retry submitting or check connectivity.",
                        hintLevel2 = "Cogniva AI work check returned an error: $cleanErr",
                        hintLevel3 = "No diagnostic was fabricated.",
                        hintLevel4 = "Please try submitting again.",
                        fullExplanation = cleanErr,
                        knowledgeComponentId = matchedKnowledge?.id,
                        verificationStatus = VerificationStatus.FAILED
                    )
                ),
                aiStatus = VerificationStatus.FAILED,
                isIllustrativeGuidance = false,
                capabilityNotice = "Cogniva AI request failed: $cleanErr",
                isCheckWorkMode = true,
                preCompletedStepCount = 0,
                workDiagnosticSummary = null
            )
        }
    }

    override suspend fun generateSimilarPracticeProblem(
        previousProblemText: String,
        discipline: Discipline,
        conceptName: String,
        steps: List<ProblemStepEntity>,
        increaseChallenge: Boolean
    ): SimilarProblemResult {
        val stepSummary = if (steps.isEmpty()) {
            "Core concept: $conceptName"
        } else {
            steps.joinToString("\n") { "- ${it.title}: ${it.expectedPrinciple}" }
        }
        val variationInstruction = if (increaseChallenge) {
            "Create an EXAM TWIST variation: preserve the exact same governing concept/theorem, but invert what is unknown, introduce a unit conversion or boundary condition, or combine two conceptual checks cleanly without making it unfair."
        } else {
            "Create a SAME-LEVEL TRANSFER problem: preserve the exact same governing concept/theorem and comparable complexity, but change all numerical values, functions, or physical framing so the student must genuinely apply the method anew."
        }

        val promptText = """
            Generate ONE fresh university practice problem for a student who just studied:
            Discipline: ${discipline.label}
            Target Concept: $conceptName
            Previous Problem:
            $previousProblemText

            Reasoning Structure Covered:
            $stepSummary

            TASK:
            $variationInstruction

            RULES:
            - Write a crisp, self-contained academic question in problemText with all numerical constants, units, and boundary conditions clearly stated so it is unambiguously solvable.
            - NEVER include hints, step spoilers, or the solution inside problemText.
            - Format math cleanly with standard LaTeX ($...$ for inline expressions, $$...$$ on its own line for structural equations like \frac, \sqrt, \int, or matrices).
        """.trimIndent()

        return try {
            val rawJson = generateJson(
                schema = AiGatewaySchemas.similarProblemSchema,
                promptText = promptText,
                taskType = AiTaskType.MATH_REASONING
            )
            val json = parseAiJsonObject(rawJson)
            val generatedText = json.optString("problemText", "").trim()
            if (generatedText.isBlank()) {
                return SimilarProblemResult(
                    success = false,
                    status = VerificationStatus.FAILED,
                    errorMessage = "Cogniva AI returned an empty practice problem."
                )
            }
            val discStr = json.optString("discipline", discipline.label)
            val resolvedDisc = Discipline.entries.firstOrNull {
                discStr.contains(it.label, ignoreCase = true) ||
                    it.label.contains(discStr, ignoreCase = true)
            } ?: discipline

            SimilarProblemResult(
                success = true,
                problemText = generatedText,
                discipline = resolvedDisc,
                targetConceptName = json.optString("targetConceptName", conceptName).ifBlank { conceptName },
                focusNote = json.optString("focusNote", ""),
                status = VerificationStatus.VERIFIED
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Similar practice problem generation failed", e)
            val cleanErr = CognivaBrandSanitizer.sanitizeErrorOrStatus(e.localizedMessage, "Failed to generate transfer practice problem.")
            SimilarProblemResult(
                success = false,
                status = VerificationStatus.FAILED,
                errorMessage = cleanErr
            )
        }
    }

    override suspend fun generateDrillQuestion(
        drillType: DrillType,
        targetMisconception: String?,
        matchedKnowledge: KnowledgeComponentEntity?,
        discipline: Discipline,
        recentMistakes: List<String>
    ): DrillQuestion {
        val concept = matchedKnowledge?.conceptName ?: "Core ${discipline.label} Problem Solving"
        val formula = matchedKnowledge?.formula?.takeIf { it != "N/A" } ?: ""
        val misconceptions = listOfNotNull(targetMisconception, matchedKnowledge?.commonMisconceptions)
            .plus(recentMistakes)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString("; ")

        val promptText = """
            You are Cogniva AI, an expert Socratic university tutor in ${discipline.label}.
            Generate a rapid 2-minute diagnostic academic drill for the student.

            DRILL SPECIFICATION:
            - Drill Type: ${drillType.name} (${drillType.label})
            - Discipline: ${discipline.label}
            - Concept: $concept
            ${if (formula.isNotBlank()) "- Governing Formula/Principle: $formula" else ""}
            ${if (misconceptions.isNotBlank()) "- Target Known Misconceptions / Pitfalls: $misconceptions" else ""}

            OBJECTIVE BY DRILL TYPE:
            1. If SPOT_THE_ERROR:
               - In 'scenarioSnippet', write a 2 to 4 line student working snippet solving an academic problem, where exactly ONE line contains a realistic, subtle error reflecting the target misconception (e.g. treated resultant as hypotenuse, missed inner derivative du/dx in chain rule, negative sign error, Celsius vs Kelvin, canceled non-factors).
               - In 'questionPrompt', ask the student to diagnose what went wrong and which step is flawed.
               - Provide 3-4 options: exactly 1 must correctly spot the flawed step and explain the error; the others should be plausible distractors.
            2. If ACTIVE_RECALL:
               - In 'scenarioSnippet', provide a brief real-world or theoretical scenario requiring this concept.
               - In 'questionPrompt', ask a sharp conceptual question testing why the principle applies or predicting an outcome.
               - Provide 3-4 options with exactly 1 correct option.
            3. If CONCEPT_CONDITION:
               - In 'scenarioSnippet', state an application of the theorem/formula.
               - In 'questionPrompt', test the exact validity conditions, domain boundaries, or assumptions (e.g., constant acceleration, non-zero denominator, isolated system, continuity).
               - Provide 3-4 options with exactly 1 correct option.

            RULES:
            - Use clear, professional academic language appropriate for university STEM.
            - Format equations using standard LaTeX ($...$ inline and $$...$$ for multi-line or structural equations like \frac, \sqrt, \int, or matrices).
            - Ensure exactly ONE option has isCorrect = true.
        """.trimIndent()

        return try {
            val rawJson = generateJson(
                schema = AiGatewaySchemas.drillQuestionSchema,
                promptText = promptText
            )
            val json = parseAiJsonObject(rawJson)
            val title = json.optString("title", "${drillType.label} · $concept")
            val scenario = json.optString("scenarioSnippet", "")
            val questionPrompt = json.optString("questionPrompt", "Analyze the reasoning above:")
            val optionsJson = json.optJSONArray("options")
            val optionsList = mutableListOf<DrillOption>()
            var correctId: String? = null
            if (optionsJson != null) {
                for (i in 0 until optionsJson.length()) {
                    val optObj = optionsJson.getJSONObject(i)
                    val optId = "opt_$i"
                    val isCorrect = optObj.optBoolean("isCorrect", false)
                    val label = optObj.optString("label", "")
                    val explanation = optObj.optString("explanation", "")
                    if (isCorrect && correctId == null) {
                        correctId = optId
                    }
                    optionsList.add(
                        DrillOption(
                            id = optId,
                            label = label,
                            isCorrect = isCorrect,
                            explanation = explanation
                        )
                    )
                }
            }
            if (optionsList.none { it.isCorrect } && optionsList.isNotEmpty()) {
                val first = optionsList[0]
                optionsList[0] = first.copy(isCorrect = true)
                correctId = optionsList[0].id
            }

            DrillQuestion(
                id = "drill_${System.currentTimeMillis()}_${(1000..9999).random()}",
                drillType = drillType,
                discipline = discipline,
                conceptName = concept,
                knowledgeComponentId = matchedKnowledge?.id,
                targetedMisconception = targetMisconception ?: matchedKnowledge?.commonMisconceptions,
                title = title,
                scenarioSnippet = scenario,
                questionPrompt = questionPrompt,
                options = optionsList,
                correctOptionId = correctId,
                expectedExplanationKeywords = json.optString("expectedExplanationKeywords", concept),
                underlyingPrinciple = json.optString("underlyingPrinciple", matchedKnowledge?.conceptualExplanation ?: concept),
                fullExplanation = json.optString("fullExplanation", matchedKnowledge?.workedExample ?: ""),
                verificationStatus = VerificationStatus.VERIFIED
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to generate drill question", e)
            val cleanErr = CognivaBrandSanitizer.sanitizeErrorOrStatus(e.localizedMessage, "Drill generation failed")
            DrillQuestion(
                id = "drill_err_${System.currentTimeMillis()}",
                success = false,
                drillType = drillType,
                discipline = discipline,
                conceptName = concept,
                knowledgeComponentId = matchedKnowledge?.id,
                targetedMisconception = targetMisconception,
                title = "Drill Unavailable",
                scenarioSnippet = "",
                questionPrompt = "Cogniva AI was temporarily unable to generate this drill: $cleanErr. Please retry or select another topic.",
                options = emptyList(),
                correctOptionId = null,
                expectedExplanationKeywords = "",
                underlyingPrinciple = "",
                fullExplanation = "",
                verificationStatus = VerificationStatus.FAILED,
                errorMessage = cleanErr
            )
        }
    }

    override suspend fun evaluateDrillAnswer(
        drill: DrillQuestion,
        studentResponse: String,
        selectedOptionId: String?,
        matchedKnowledge: KnowledgeComponentEntity?
    ): DrillEvaluationResult {
        val selectedOpt = drill.options.firstOrNull { it.id == selectedOptionId }
        val trimmedResp = studentResponse.trim()

        if (selectedOpt != null && trimmedResp.isBlank()) {
            return DrillEvaluationResult(
                isCorrect = selectedOpt.isCorrect,
                feedbackText = if (selectedOpt.isCorrect) {
                    "Correct! ${selectedOpt.explanation.ifBlank { "You accurately identified the key principle: ${drill.underlyingPrinciple}." }}"
                } else {
                    "Not quite. ${selectedOpt.explanation.ifBlank { "Remember: ${drill.underlyingPrinciple}." }}"
                },
                diagnosedMisconception = if (!selectedOpt.isCorrect) drill.targetedMisconception ?: "Misconception in selected option" else null,
                underlyingPrinciple = drill.underlyingPrinciple,
                verificationStatus = VerificationStatus.VERIFIED,
                isSampleGuidance = false
            )
        }

        val promptText = """
            You are Cogniva AI evaluating a student's answer to a diagnostic university drill.

            DRILL CONTEXT:
            - Concept: ${drill.conceptName} (${drill.discipline.label})
            - Drill Type: ${drill.drillType.label}
            - Scenario: ${drill.scenarioSnippet}
            - Question: ${drill.questionPrompt}
            - Underlying Principle: ${drill.underlyingPrinciple}
            - Expected Keywords: ${drill.expectedExplanationKeywords}
            ${selectedOpt?.let { "- Student Selected Option: '${it.label}' (Is Option Correct: ${it.isCorrect})" } ?: ""}
            - Student Written Response: "$trimmedResp"

            EVALUATION CRITERIA:
            - Check whether the student's reasoning correctly pinpoints the error / answers the question.
            - If correct: validate their insight and reinforce the governing principle (${drill.underlyingPrinciple}).
            - If incorrect: diagnose specifically what misconception was applied and explain the correction without shame.
            - Set isCorrect = true only if the student demonstrated genuine understanding.
            - Format mathematical expressions cleanly using standard LaTeX ($...$ inline and $$...$$ for complex fractions/equations).
        """.trimIndent()

        return try {
            val rawJson = generateJson(
                schema = AiGatewaySchemas.drillEvaluationSchema,
                promptText = promptText
            )
            val json = parseAiJsonObject(rawJson)
            val isCorrect = json.optBoolean("isCorrect", selectedOpt?.isCorrect ?: false)
            val feedback = json.optString("feedbackText", "")
            val diag = json.optString("diagnosedMisconception", "").takeIf { it.isNotBlank() }
            DrillEvaluationResult(
                isCorrect = isCorrect,
                feedbackText = feedback.ifBlank {
                    if (isCorrect) "Strong analysis! Your explanation aligns with ${drill.underlyingPrinciple}."
                    else "Notice the governing principle: ${drill.underlyingPrinciple}."
                },
                diagnosedMisconception = diag ?: if (!isCorrect) drill.targetedMisconception else null,
                underlyingPrinciple = json.optString("underlyingPrinciple", drill.underlyingPrinciple),
                verificationStatus = VerificationStatus.VERIFIED,
                isSampleGuidance = false
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to evaluate drill answer", e)
            val cleanErr = CognivaBrandSanitizer.sanitizeErrorOrStatus(e.localizedMessage, "Evaluation error")
            val fallbackCorrect = selectedOpt?.isCorrect ?: false
            DrillEvaluationResult(
                isCorrect = fallbackCorrect,
                feedbackText = if (fallbackCorrect) {
                    "Your choice was correct! (${drill.underlyingPrinciple})"
                } else {
                    "Evaluation notice: Cogniva AI was temporarily unavailable ($cleanErr). Check the underlying principle: ${drill.underlyingPrinciple}."
                },
                diagnosedMisconception = if (!fallbackCorrect) drill.targetedMisconception else null,
                underlyingPrinciple = drill.underlyingPrinciple,
                verificationStatus = VerificationStatus.PARTIALLY_VERIFIED,
                isSampleGuidance = true
            )
        }
    }

    override suspend fun evaluateStudentReasoning(
        step: ProblemStepEntity,
        studentResponse: String,
        problemText: String,
        matchedKnowledge: KnowledgeComponentEntity?,
        recentDialogue: List<String>,
        unsatisfiedPrerequisites: List<ProblemStepEntity>
    ): ReasoningEvaluation {
        val promptText = buildEvaluationPrompt(
            step = step,
            studentResponse = studentResponse,
            problemText = problemText,
            matchedKnowledge = matchedKnowledge,
            recentDialogue = recentDialogue,
            unsatisfiedPrerequisites = unsatisfiedPrerequisites
        )

        return try {
            val rawJson = generateJson(
                schema = AiGatewaySchemas.evaluationSchema,
                promptText = promptText,
                taskType = AiTaskType.MATH_REASONING
            )
            parseAndReconcileEvaluationJson(rawJson, matchedKnowledge != null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to evaluate student reasoning", e)
            val cleanErr = CognivaBrandSanitizer.sanitizeErrorOrStatus(e.localizedMessage, "Evaluation error")
            ReasoningEvaluation(
                classification = ResponseClassification.UNCLEAR,
                feedbackText = "Live Cogniva AI evaluation failed ($cleanErr). Your attempt is preserved — please retry submitting.",
                diagnosedMisconception = null,
                shouldAdvanceStep = false,
                verificationStatus = VerificationStatus.FAILED,
                isSampleGuidance = false
            )
        }
    }

    override suspend fun generateClarification(
        studentQuestion: String,
        currentStep: ProblemStepEntity,
        matchedKnowledge: KnowledgeComponentEntity?
    ): ClarificationResponse {
        val kcBlock = matchedKnowledge?.let {
            "Verified Knowledge Component (${it.conceptName}):\nDefinition: ${it.definition}\n" +
                "Explanation: ${it.conceptualExplanation}\nFormula: ${it.formula}\n" +
                "Conditions: ${it.applicableConditions}\nSource: ${it.sourceReference}"
        } ?: "No pre-seeded Knowledge Component matched directly; do not invent textbook citations."

        val promptText = """
            The student paused at step "${currentStep.title}" (operation: ${currentStep.operationSummary}, principle: ${currentStep.expectedPrinciple})
            and asked: "$studentQuestion"

            $kcBlock

            Provide:
            1. A concise, intuitive explanation of WHY this specific operation is valid and helpful here (without jumping ahead or solving the rest of the problem). Wrap ONLY pure math expressions/values in $...$ (or $$...$$ for display equations) — never include English prose words, commas, or periods across clauses inside $...$.
            2. One short comprehension check question to verify understanding before returning to the paused step.
        """.trimIndent()

        return try {
            val rawJson = generateJson(
                schema = AiGatewaySchemas.clarificationSchema,
                promptText = promptText
            )
            val json = parseAiJsonObject(rawJson)
            val explanation = buildString {
                if (matchedKnowledge != null) {
                    append("[Grounded in Verified Knowledge Base · ${matchedKnowledge.conceptName}]\n")
                }
                append(json.getString("explanationText"))
                if (matchedKnowledge != null) {
                    append("\n\nSource: ${matchedKnowledge.sourceReference}")
                }
            }
            ClarificationResponse(
                explanationText = explanation,
                comprehensionQuestion = json.getString("comprehensionQuestion"),
                knowledgeComponentId = matchedKnowledge?.id,
                sourceReference = matchedKnowledge?.sourceReference,
                verificationStatus = if (matchedKnowledge != null) VerificationStatus.VERIFIED else VerificationStatus.PARTIALLY_VERIFIED,
                isSampleGuidance = false
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to generate clarification", e)
            val cleanErr = CognivaBrandSanitizer.sanitizeErrorOrStatus(e.localizedMessage, "Clarification failed")
            if (matchedKnowledge != null) {
                ClarificationResponse(
                    explanationText = "[Verified Knowledge Base Fallback · Live AI Error: $cleanErr]\n" +
                        matchedKnowledge.conceptualExplanation + "\n\nSource: ${matchedKnowledge.sourceReference}",
                    comprehensionQuestion = matchedKnowledge.comprehensionCheckQuestion,
                    knowledgeComponentId = matchedKnowledge.id,
                    sourceReference = matchedKnowledge.sourceReference,
                    verificationStatus = VerificationStatus.PARTIALLY_VERIFIED,
                    isSampleGuidance = false
                )
            } else {
                ClarificationResponse(
                    explanationText = "Clarification request failed ($cleanErr). Please retry.",
                    comprehensionQuestion = "Would you like to retry this clarification request?",
                    knowledgeComponentId = null,
                    sourceReference = null,
                    verificationStatus = VerificationStatus.FAILED,
                    isSampleGuidance = false
                )
            }
        }
    }

    override suspend fun disputeOrCheckStep(
        problemText: String,
        step: ProblemStepEntity,
        priorSteps: List<ProblemStepEntity>,
        studentConcern: String,
        matchedKnowledge: KnowledgeComponentEntity?
    ): StepDisputeResult {
        val priorSummary = if (priorSteps.isEmpty()) {
            "None (this is Step 1)."
        } else {
            priorSteps.joinToString("\n") { p ->
                "- Step ${p.stepIndex + 1} (${p.title}): ${p.requiredOutputSummary.ifBlank { p.operationSummary }}"
            }
        }
        val kcBlock = matchedKnowledge?.let {
            "Reference KC (${it.conceptName}): ${it.formula} | Conditions: ${it.applicableConditions}"
        } ?: ""

        val promptText = """
            Independently audit Step ${step.stepIndex + 1} of a university tutoring solution because a student disputed or questioned it.
            Be completely honest and mathematically rigorous: ONLY set `errorFound = true` if there is a genuine error (wrong arithmetic, sign, unit conversion, formula, missing assumption, or bad KaTeX). If the step is genuinely correct, set `errorFound = false` and explain clearly why it holds.

            Original Problem:
            $problemText

            Earlier Steps:
            $priorSummary

            Step ${step.stepIndex + 1} Under Review (${step.title}):
            Prompt: ${step.promptQuestion}
            Explanation: ${step.fullExplanation}
            Why valid: ${step.validityRationale}
            Formula LaTeX: ${step.keyFormulaLatex}
            Output / Result: ${step.requiredOutputSummary}

            Student's Concern:
            "$studentConcern"
            $kcBlock

            Formatting rules:
            - Double-escape LaTeX backslashes inside JSON.
            - NEVER put math-mode commands like \Omega, \mu, \Delta, \theta, \pi, or \times inside \text{...} (write 35.27\,\Omega or 35.27\text{ }\Omega).
            - Leave `correctedExplanation`, `correctedFormulaLatex`, and `correctedOutputSummary` empty strings when `errorFound` is false.
        """.trimIndent()

        return try {
            val rawJson = generateJson(
                schema = AiGatewaySchemas.stepDisputeSchema,
                promptText = promptText,
                taskType = AiTaskType.MATH_REASONING
            )
            val json = parseAiJsonObject(rawJson)
            val errorFound = json.optBoolean("errorFound", false)
            val correctedFormula = json.optString("correctedFormulaLatex", "")
                .trim()
                .takeIf { !it.equals("null", ignoreCase = true) }
                ?.removePrefix("$$")?.removeSuffix("$$")
                ?.removePrefix("$")?.removeSuffix("$")
                ?.trim()
                .orEmpty()
            StepDisputeResult(
                errorFound = errorFound,
                verdictTitle = json.optString("verdictTitle", if (errorFound) "Error Found & Corrected" else "Step Verified Correct").trim(),
                explanationText = json.optString("explanationText", "").trim(),
                correctedExplanation = json.optString("correctedExplanation", "").trim().takeIf { !it.equals("null", ignoreCase = true) }.orEmpty(),
                correctedFormulaLatex = correctedFormula,
                correctedOutputSummary = json.optString("correctedOutputSummary", "").trim().takeIf { !it.equals("null", ignoreCase = true) }.orEmpty(),
                verificationStatus = VerificationStatus.VERIFIED
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to verify disputed step", e)
            val cleanErr = CognivaBrandSanitizer.sanitizeErrorOrStatus(e.localizedMessage, "Verification error")
            StepDisputeResult(
                errorFound = false,
                verdictTitle = "Verification Failed",
                explanationText = "Could not verify Step ${step.stepIndex + 1} right now ($cleanErr).",
                verificationStatus = VerificationStatus.FAILED,
                errorMessage = cleanErr
            )
        }
    }

    override suspend fun regenerateStep(
        problemText: String,
        step: ProblemStepEntity,
        priorSteps: List<ProblemStepEntity>,
        matchedKnowledge: KnowledgeComponentEntity?
    ): RegeneratedStepResult {
        val priorSummary = if (priorSteps.isEmpty()) {
            "None (this is Step 1)."
        } else {
            priorSteps.joinToString("\n") { p ->
                "- Step ${p.stepIndex + 1} (${p.title}): ${p.requiredOutputSummary.ifBlank { p.operationSummary }}"
            }
        }
        val kcBlock = matchedKnowledge?.let {
            "Reference KC (${it.conceptName}): ${it.formula}"
        } ?: ""

        val promptText = """
            Regenerate a cleaner, clearer, mathematically verified explanation for Step ${step.stepIndex + 1} ONLY. Do not solve later steps or alter the step's goal.

            Original Problem:
            $problemText

            Earlier Steps:
            $priorSummary

            Target Step ${step.stepIndex + 1}:
            Title: ${step.title}
            Role: ${step.stepRole}
            Objective: ${step.objective}
            Prompt Question: ${step.promptQuestion}
            Expected Principle: ${step.expectedPrinciple}
            $kcBlock

            Formatting rules:
            - Keep `fullExplanation` crisp (1–2 short sentences) without awkwardly repeating the final formula inline as a raw slash fraction.
            - Put the clean pure KaTeX equation inside `keyFormulaLatex` (NO surrounding $ or $$).
            - NEVER put math-mode commands like \Omega, \mu, \Delta, \theta, \pi, or \times inside \text{...} (use 35.27\,\Omega or 35.27\text{ }\Omega).
            - Double-escape LaTeX backslashes inside JSON.
        """.trimIndent()

        return try {
            val rawJson = generateJson(
                schema = AiGatewaySchemas.regenerateStepSchema,
                promptText = promptText,
                taskType = AiTaskType.MATH_REASONING
            )
            val json = parseAiJsonObject(rawJson)
            val formula = json.optString("keyFormulaLatex", "")
                .trim()
                .takeIf { !it.equals("null", ignoreCase = true) }
                ?.removePrefix("$$")?.removeSuffix("$$")
                ?.removePrefix("$")?.removeSuffix("$")
                ?.trim()
                .orEmpty()
            val explanation = json.optString("fullExplanation", "").trim()
            if (explanation.isEmpty()) {
                return RegeneratedStepResult(
                    success = false,
                    verificationStatus = VerificationStatus.FAILED,
                    errorMessage = "Empty explanation returned."
                )
            }
            RegeneratedStepResult(
                success = true,
                fullExplanation = explanation,
                validityRationale = json.optString("validityRationale", "").trim().takeIf { !it.equals("null", ignoreCase = true) }.orEmpty(),
                keyFormulaLatex = formula,
                requiredOutputSummary = json.optString("requiredOutputSummary", "").trim().takeIf { !it.equals("null", ignoreCase = true) }.orEmpty(),
                verificationStatus = VerificationStatus.VERIFIED
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to regenerate step", e)
            val cleanErr = CognivaBrandSanitizer.sanitizeErrorOrStatus(e.localizedMessage, "Regeneration error")
            RegeneratedStepResult(
                success = false,
                verificationStatus = VerificationStatus.FAILED,
                errorMessage = cleanErr
            )
        }
    }

    override suspend fun evaluateClarificationCheck(
        studentQuestion: String,
        explanationGiven: String,
        comprehensionQuestion: String,
        studentAnswer: String,
        pausedStep: ProblemStepEntity?,
        matchedKnowledge: KnowledgeComponentEntity?
    ): ClarificationEvaluation {
        val promptText = """
            The student paused step "${pausedStep?.title ?: "current step"}" to ask: "$studentQuestion"
            You explained:
            $explanationGiven

            Then you asked the comprehension check:
            "$comprehensionQuestion"

            The student answered:
            "$studentAnswer"

            RULES:
            - Evaluate whether the student understood the core condition/principle behind that clarification.
            - Set passed = true only if their answer reflects genuine understanding (not vague or off-topic).
            - Write concise, context-driven feedback referencing what the student said and connecting back to ${pausedStep?.operationSummary ?: "the paused step"}. Never use canned boilerplate.
            - Format any formulas cleanly with standard LaTeX ($...$ inline and $$...$$ for display equations).
        """.trimIndent()

        return try {
            val rawJson = generateJson(
                schema = AiGatewaySchemas.checkEvaluationSchema,
                promptText = promptText
            )
            val json = parseAiJsonObject(rawJson)
            ClarificationEvaluation(
                passed = json.optBoolean("passed", false),
                feedbackText = json.getString("feedbackText"),
                verificationStatus = if (matchedKnowledge != null) VerificationStatus.VERIFIED else VerificationStatus.PARTIALLY_VERIFIED,
                isSampleGuidance = false
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to evaluate clarification check", e)
            val cleanErr = CognivaBrandSanitizer.sanitizeErrorOrStatus(e.localizedMessage, "Evaluation error")
            ClarificationEvaluation(
                passed = false,
                feedbackText = "Live Cogniva AI comprehension evaluation failed ($cleanErr). Please retry your answer.",
                verificationStatus = VerificationStatus.FAILED,
                isSampleGuidance = false
            )
        }
    }

    override suspend fun generateIndependentVerificationPrompt(
        problemText: String,
        completedSteps: List<ProblemStepEntity>,
        matchedKnowledge: KnowledgeComponentEntity?
    ): IndependentPromptResult {
        val stepsSummary = completedSteps.joinToString("\n") {
            "- Step ${it.stepIndex + 1} (${it.title}): ${it.expectedPrinciple}"
        }
        val promptText = """
            The university student just completed all guided steps for this specific problem:
            Problem: $problemText
            Completed Steps:
            $stepsSummary
            Knowledge Concept: ${matchedKnowledge?.conceptName ?: "General reasoning"}

            Write ONE concise, problem-specific final verification question asking the student to explain in their own words why this method worked for their exact problem or what would change if a key quantity/assumption shifted. Do NOT give generic boilerplate or mention internal stage numbers. Format any math cleanly with standard LaTeX ($...$ inline and $$...$$ for display equations).
        """.trimIndent()

        return try {
            val rawJson = generateJson(
                schema = AiGatewaySchemas.independentPromptSchema,
                promptText = promptText
            )
            val json = parseAiJsonObject(rawJson)
            IndependentPromptResult(
                promptText = json.getString("verificationPrompt"),
                verificationStatus = if (matchedKnowledge != null) VerificationStatus.VERIFIED else VerificationStatus.PARTIALLY_VERIFIED,
                isSampleGuidance = false
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to generate independent verification prompt", e)
            val cleanErr = CognivaBrandSanitizer.sanitizeErrorOrStatus(e.localizedMessage, "Verification prompt error")
            IndependentPromptResult(
                promptText = "Live Cogniva AI verification prompt generation failed ($cleanErr). Please describe in your own words how your reasoning solved this specific problem, or retry.",
                verificationStatus = VerificationStatus.FAILED,
                isSampleGuidance = false
            )
        }
    }

    override suspend fun evaluateIndependentExplanation(
        problemText: String,
        verificationQuestion: String,
        studentExplanation: String,
        steps: List<ProblemStepEntity>,
        matchedKnowledge: KnowledgeComponentEntity?
    ): IndependentCheckEvaluation {
        val principles = steps.joinToString("; ") { it.expectedPrinciple }
        val promptText = """
            Evaluate this student's final check explanation for mastery verification.
            Problem: $problemText
            Key Principles Covered: $principles
            Knowledge Concept: ${matchedKnowledge?.conceptName ?: "General"}
            Verification Question Asked: $verificationQuestion

            Student's Explanation:
            $studentExplanation

            RULES:
            - If the student is asking a question or asking you to clarify/explain what the final check means (e.g., "Explain clearly", "What do you mean?", "I don't understand"): set passed = false, give a warm, crystal-clear 2-3 sentence explanation tailored to this exact problem, and gently re-ask the check question.
            - Set passed = true only if the student accurately explained the reasoning behind the solution in their own words (grounded in this problem).
            - If passed = false on an explanation attempt, pinpoint what is missing or imprecise and ask a specific follow-up question tailored to their answer and problem.
            - If passed = true, acknowledge the exact insight they explained well without robotic boilerplate.
            - Format mathematical expressions cleanly using standard LaTeX ($...$ inline and $$...$$ for complex equations).
        """.trimIndent()

        return try {
            val rawJson = generateJson(
                schema = AiGatewaySchemas.checkEvaluationSchema,
                promptText = promptText
            )
            val json = parseAiJsonObject(rawJson)
            IndependentCheckEvaluation(
                passed = json.optBoolean("passed", false),
                feedbackText = json.getString("feedbackText"),
                verificationStatus = if (matchedKnowledge != null) VerificationStatus.VERIFIED else VerificationStatus.PARTIALLY_VERIFIED,
                isSampleGuidance = false
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to evaluate independent explanation", e)
            val cleanErr = CognivaBrandSanitizer.sanitizeErrorOrStatus(e.localizedMessage, "Verification error")
            IndependentCheckEvaluation(
                passed = false,
                feedbackText = "Live Cogniva AI verification failed ($cleanErr). Your explanation is preserved — please retry submitting.",
                verificationStatus = VerificationStatus.FAILED,
                isSampleGuidance = false
            )
        }
    }

    override suspend fun generateStepChoices(
        problemText: String,
        currentStep: ProblemStepEntity,
        matchedKnowledge: KnowledgeComponentEntity?,
        recentDialogue: List<String>
    ): StepChoicesResult {
        val dialogueContext = if (recentDialogue.isEmpty()) {
            "None yet."
        } else {
            recentDialogue.takeLast(4).joinToString("\n")
        }

        val promptText = """
            Generate 3 to 4 multiple-choice reasoning options for a university student currently working on this Socratic step:
            Problem: $problemText
            Current Step (${currentStep.title}): ${currentStep.promptQuestion}
            Expected Principle: ${currentStep.expectedPrinciple}
            Verified Knowledge Misconception Note: ${matchedKnowledge?.commonMisconceptions ?: "None"}

            Recent Dialogue:
            $dialogueContext

            RULES:
            - Exactly 1 option should be the sound reasoning/expression for this step; 2 to 3 options should reflect realistic student misconceptions or traps without looking absurd.
            - Keep each option concise (1 sentence or compact equation, max ~18 words).
            - Format math cleanly with standard LaTeX (${'$'}F_1${'$'}, ${'$'}x^2${'$'}, \frac{a}{b}, \theta = 120^\circ inside $...$).
            - Do NOT label which option is correct. Randomize position.
        """.trimIndent()

        return try {
            val rawJson = generateJson(
                schema = AiGatewaySchemas.stepChoicesSchema,
                promptText = promptText
            )
            val json = parseAiJsonObject(rawJson)
            val arr = json.getJSONArray("choices")
            val options = (0 until arr.length()).mapNotNull { idx ->
                val label = arr.getJSONObject(idx).optString("label", "").trim()
                if (label.isNotEmpty()) StepChoiceOption(id = "choice_$idx", label = label) else null
            }
            if (options.isEmpty()) throw IllegalStateException("Empty choices returned")
            StepChoicesResult(
                stepIndex = currentStep.stepIndex,
                promptCaption = json.optString("promptCaption", "Choose the reasoning that best fits this step:"),
                options = options,
                verificationStatus = if (matchedKnowledge != null) VerificationStatus.VERIFIED else VerificationStatus.PARTIALLY_VERIFIED,
                isSampleGuidance = false
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to generate step choices", e)
            val cleanErr = CognivaBrandSanitizer.sanitizeErrorOrStatus(e.localizedMessage, "Choice generation error")
            StepChoicesResult(
                stepIndex = currentStep.stepIndex,
                promptCaption = "Could not load choices ($cleanErr). Please type your reasoning or retry.",
                options = emptyList(),
                verificationStatus = VerificationStatus.FAILED,
                isSampleGuidance = false
            )
        }
    }

    override suspend fun extractKnowledgeFromSession(
        problemText: String,
        discipline: Discipline,
        topic: String,
        steps: List<ProblemStepEntity>
    ): SynthesizedKnowledgeResult {
        val stepsSummary = steps.joinToString("\n") {
            "- ${it.title}: ${it.expectedPrinciple} (${it.operationSummary})"
        }
        val promptText = """
            Synthesize ONE clean, reusable university-level study note (Knowledge Component) from this completed tutoring session.
            Discipline: ${discipline.label}
            Topic: $topic
            Problem Solved:
            $problemText

            Reasoning Steps Mastered:
            $stepsSummary

            RULES:
            - Extract the core concept/theorem/principle the student just practiced.
            - Use standard LaTeX ($...$ inline and $$...$$ for key formulas/derivations like \frac, \sqrt, \int, or vectors).
            - Include concise formula, applicable conditions, worked example based on this problem, common misconceptions, and keywords.
            - Do NOT fabricate textbook edition numbers or external page citations.
        """.trimIndent()
        return synthesizeKnowledge(promptText, emptyList(), discipline)
    }

    override suspend fun extractKnowledgeFromNotes(
        context: Context?,
        noteText: String,
        imageUriString: String?,
        selectedDiscipline: Discipline?,
        sourceLabel: String
    ): SynthesizedKnowledgeResult {
        val bitmap = if (!imageUriString.isNullOrBlank() && context != null) {
            decodeScaledBitmap(context, Uri.parse(imageUriString))
        } else null

        if (noteText.isBlank() && bitmap == null) {
            return SynthesizedKnowledgeResult(
                success = false,
                status = VerificationStatus.FAILED,
                errorMessage = "Provide lecture notes text or attach a note image to extract."
            )
        }

        val promptText = """
            Extract ONE clean, structured university study concept (Knowledge Component) strictly from the student's lecture note/source provided below.
            Source Label: $sourceLabel
            Preferred Discipline: ${selectedDiscipline?.label ?: "Auto-detect"}
            Note Content:
            ${noteText.ifBlank { "(Extract directly from the attached image.)" }}

            RULES:
            - Faithfully reflect definitions, formulas, and conditions present in the provided notes without inventing external textbook page numbers.
            - Use standard LaTeX ($...$ inline and $$...$$ for structural formulas/reactions like \frac, \sqrt, \int, \ce{}).
        """.trimIndent()
        return synthesizeKnowledge(promptText, listOfNotNull(bitmap), selectedDiscipline ?: Discipline.MATHEMATICS)
    }

    private suspend fun synthesizeKnowledge(
        promptText: String,
        bitmaps: List<Bitmap>,
        fallbackDiscipline: Discipline
    ): SynthesizedKnowledgeResult {
        return try {
            val rawJson = generateJson(
                schema = AiGatewaySchemas.knowledgeSchema,
                promptText = promptText,
                bitmaps = bitmaps,
                taskType = if (bitmaps.isNotEmpty()) AiTaskType.VISION_OCR else AiTaskType.LESSON_GENERATION
            )
            val json = parseAiJsonObject(rawJson)
            val discStr = json.optString("discipline", fallbackDiscipline.label)
            val resolvedDiscipline = Discipline.entries.firstOrNull {
                discStr.contains(it.label, ignoreCase = true) ||
                    it.label.contains(discStr, ignoreCase = true)
            } ?: fallbackDiscipline
            val conceptName = json.optString("conceptName", "").trim()
            val definition = json.optString("definition", "").trim()
            if (conceptName.isEmpty() || definition.isEmpty()) {
                return SynthesizedKnowledgeResult(
                    success = false,
                    status = VerificationStatus.FAILED,
                    errorMessage = "Cogniva AI could not isolate a complete concept and definition from this input."
                )
            }
            SynthesizedKnowledgeResult(
                success = true,
                status = VerificationStatus.PENDING_REVIEW,
                discipline = resolvedDiscipline,
                topic = json.optString("topic", "General").ifBlank { "General" },
                subtopic = json.optString("subtopic", "Study Concept").ifBlank { "Study Concept" },
                conceptName = conceptName,
                definition = definition,
                conceptualExplanation = json.optString("conceptualExplanation", definition),
                prerequisites = json.optString("prerequisites", ""),
                formula = json.optString("formula", "N/A").ifBlank { "N/A" },
                symbolDefinitions = json.optString("symbolDefinitions", ""),
                applicableConditions = json.optString("applicableConditions", "Verify against your course notes."),
                problemSolvingTechniques = json.optString("problemSolvingTechniques", ""),
                workedExample = json.optString("workedExample", ""),
                commonMisconceptions = json.optString("commonMisconceptions", ""),
                keywords = json.optString("keywords", conceptName.lowercase(Locale.ROOT)),
                socraticQuestion = json.optString("socraticQuestion", "How does $conceptName apply here?"),
                comprehensionQuestion = json.optString("comprehensionQuestion", "When does $conceptName hold?"),
                comprehensionKeyConcept = json.optString("comprehensionKeyConcept", conceptName.lowercase(Locale.ROOT))
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Knowledge synthesis failed", e)
            val cleanErr = CognivaBrandSanitizer.sanitizeErrorOrStatus(e.localizedMessage, "Knowledge extraction failed.")
            SynthesizedKnowledgeResult(
                success = false,
                status = VerificationStatus.FAILED,
                errorMessage = cleanErr
            )
        }
    }

    override suspend fun gradeScratchWorkPhoto(
        context: Context?,
        imageUriString: String,
        problemText: String,
        currentStepText: String,
        discipline: Discipline
    ): ScratchWorkCheckResult {
        if (context == null || imageUriString.isBlank()) {
            return ScratchWorkCheckResult(
                success = false,
                verdict = ScratchWorkVerdict.ILLEGIBLE,
                verificationStatus = VerificationStatus.FAILED,
                errorMessage = "No image was provided to check."
            )
        }
        val bitmap = decodeScaledBitmap(context, Uri.parse(imageUriString))
            ?: return ScratchWorkCheckResult(
                success = false,
                verdict = ScratchWorkVerdict.ILLEGIBLE,
                verificationStatus = VerificationStatus.FAILED,
                errorMessage = "Could not decode the selected image. Please try another photo."
            )

        val promptText = """
            You are Cogniva AI inspecting a university student's handwritten scratch-work photo for the current tutoring step.
            STRICT HONESTY RULES:
            - If the handwriting is blurry, cropped, dark, or unreadable, set verdict="ILLEGIBLE", errorCategory="ILLEGIBLE", and explain clearly what needs to be retaken. NEVER guess symbols.
            - Transcribe what is genuinely visible in transcribedWork using clean LaTeX ($...$) for math expressions.
            - Compare the student's work carefully against the problem statement and current step objective.
            - Set verdict="CORRECT" ONLY when the work for this step is mathematically/conceptually sound.
            - Set verdict="PARTIAL" when the direction is valid but incomplete or missing units/justification.
            - Set verdict="ERROR_FOUND" when there is a sign, algebra, unit, arithmetic, or conceptual error; quote the first wrong line in firstErrorStep.
            - Write diagnosis in 2–4 concise, encouraging sentences. If an error exists, give ONE non-spoiling nudge in hintToFix.

            Discipline: ${discipline.label}
            Problem Statement:
            $problemText

            Current Step Objective / Prompt:
            $currentStepText
        """.trimIndent()

        return try {
            val rawJson = generateJson(
                schema = AiGatewaySchemas.scratchWorkCheckSchema,
                promptText = promptText,
                bitmaps = listOf(bitmap),
                taskType = AiTaskType.VISION_OCR
            )
            parseScratchWorkCheckJson(rawJson)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Scratch-work photo grading failed", e)
            val cleanErr = CognivaBrandSanitizer.sanitizeErrorOrStatus(
                e.localizedMessage,
                "Could not analyze scratch-work photo."
            )
            ScratchWorkCheckResult(
                success = false,
                verdict = ScratchWorkVerdict.ILLEGIBLE,
                verificationStatus = VerificationStatus.FAILED,
                errorMessage = cleanErr
            )
        }
    }

    private suspend fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                val maxDim = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
                var sampleSize = 1
                while (maxDim / sampleSize > 1600) {
                    sampleSize *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val raw = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                } ?: return@withContext null

                val rotationDegrees = try {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        when (ExifInterface(stream).getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_NORMAL
                        )) {
                            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                            else -> 0f
                        }
                    } ?: 0f
                } catch (_: Exception) {
                    0f
                }

                if (rotationDegrees != 0f) {
                    val matrix = Matrix().apply { postRotate(rotationDegrees) }
                    Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
                } else {
                    raw
                }
            } catch (e: Exception) {
                Log.e(TAG, "Bitmap decode failed", e)
                null
            }
        }

    override suspend fun generateCourseCurriculum(
        context: Context?,
        sourceText: String,
        attachmentInfo: AttachmentInfo?,
        depth: CurriculumDepth,
        unitScope: CourseUnitScope,
        refinementInstructions: String?,
        selectedDiscipline: Discipline?,
        currentOutlineContext: String?
    ): CourseOutlinePlan = withContext(Dispatchers.IO) {
        val localSourceNotes = mutableListOf<String>()
        val attachedBitmaps = mutableListOf<Bitmap>()
        var extractedTextAttachment: String? = null

        if (attachmentInfo != null) {
            if (context == null) {
                return@withContext CourseOutlinePlan(
                    courseTitle = sourceText.ifBlank { attachmentInfo.displayName }.take(80),
                    detectedDiscipline = selectedDiscipline ?: Discipline.MATHEMATICS,
                    totalUnits = 0,
                    totalSkills = 0,
                    units = emptyList(),
                    aiStatus = VerificationStatus.FAILED,
                    depth = depth,
                    unitScope = unitScope,
                    errorMessage = "Unable to read attachment '${attachmentInfo.displayName}' because Android context is unavailable."
                )
            }

            val uri = Uri.parse(attachmentInfo.uriString)
            val isTextAttachment = attachmentInfo.mimeType.startsWith("text/", ignoreCase = true) ||
                attachmentInfo.displayName.endsWith(".txt", ignoreCase = true) ||
                attachmentInfo.displayName.endsWith(".md", ignoreCase = true)

            when {
                attachmentInfo.isPdf -> {
                    val pdfPages = DocumentAttachmentProcessor.renderPdfPages(
                        context = context,
                        uri = uri,
                        maxPages = 6,
                        maxWidthPx = 1280
                    )
                    if (pdfPages == null || pdfPages.bitmaps.isEmpty()) {
                        return@withContext CourseOutlinePlan(
                            courseTitle = sourceText.ifBlank { attachmentInfo.displayName }.take(80),
                            detectedDiscipline = selectedDiscipline ?: Discipline.MATHEMATICS,
                            totalUnits = 0,
                            totalSkills = 0,
                            units = emptyList(),
                            aiStatus = VerificationStatus.FAILED,
                            depth = depth,
                            unitScope = unitScope,
                            errorMessage = "Could not render PDF pages from '${attachmentInfo.displayName}'. Please check the file or paste the outline text."
                        )
                    }
                    attachedBitmaps.addAll(pdfPages.bitmaps)
                    if (pdfPages.totalPages > pdfPages.renderedPages) {
                        localSourceNotes.add(
                            "Analyzed pages 1–${pdfPages.renderedPages} of ${pdfPages.totalPages} in ${attachmentInfo.displayName}. Paste any remaining topics if needed."
                        )
                    }
                }
                isTextAttachment -> {
                    val textResult = DocumentAttachmentProcessor.readTextAttachment(context, uri)
                    if (textResult == null || textResult.content.isBlank()) {
                        return@withContext CourseOutlinePlan(
                            courseTitle = sourceText.ifBlank { attachmentInfo.displayName }.take(80),
                            detectedDiscipline = selectedDiscipline ?: Discipline.MATHEMATICS,
                            totalUnits = 0,
                            totalSkills = 0,
                            units = emptyList(),
                            aiStatus = VerificationStatus.FAILED,
                            depth = depth,
                            unitScope = unitScope,
                            errorMessage = "Could not read text from '${attachmentInfo.displayName}'. It may be empty or inaccessible."
                        )
                    }
                    extractedTextAttachment = textResult.content
                    if (textResult.truncated) {
                        localSourceNotes.add(
                            "Read the first ${textResult.content.length} of ${textResult.totalLength} characters in ${attachmentInfo.displayName}."
                        )
                    }
                }
                else -> {
                    val bitmap = decodeScaledBitmap(context, uri)
                    if (bitmap == null) {
                        return@withContext CourseOutlinePlan(
                            courseTitle = sourceText.ifBlank { attachmentInfo.displayName }.take(80),
                            detectedDiscipline = selectedDiscipline ?: Discipline.MATHEMATICS,
                            totalUnits = 0,
                            totalSkills = 0,
                            units = emptyList(),
                            aiStatus = VerificationStatus.FAILED,
                            depth = depth,
                            unitScope = unitScope,
                            errorMessage = "Could not decode image '${attachmentInfo.displayName}'. Please choose a clearer photo or paste the outline text."
                        )
                    }
                    attachedBitmaps.add(bitmap)
                }
            }
        }

        val promptText = buildString {
            append("You are an expert university curriculum designer and Socratic STEM educator.\n")
            append("Inspect ALL provided text and attached syllabus images/pages (even if handwritten or rotated 90°/180°/upside-down) and build a clean, hierarchical curriculum.\n\n")
            if (sourceText.isNotBlank()) {
                append("Student Input / Prompt:\n\"$sourceText\"\n\n")
            }
            if (!extractedTextAttachment.isNullOrBlank()) {
                append("Attached Syllabus Text (${attachmentInfo?.displayName ?: "document"}):\n$extractedTextAttachment\n\n")
            }
            attachmentInfo?.let {
                append("Attached Source Metadata: ${it.displayName} (${it.mimeType}, ${it.pageCount} page(s))\n\n")
            }
            selectedDiscipline?.let { append("Preferred Discipline: ${it.label}\n\n") }
            if (!currentOutlineContext.isNullOrBlank()) {
                append("Existing Curriculum Outline (preserve every unit and order unless explicitly asked to modify/merge/remove):\n$currentOutlineContext\n\n")
            }
            if (!refinementInstructions.isNullOrBlank()) {
                append("Student Refinement / Depth Adjustment Request:\n\"$refinementInstructions\"\nApply this carefully while respecting all unmentioned topics.\n\n")
            }
            append("SOURCE-FIRST COVERAGE RULES (CRITICAL):\n")
            append("1. If the input or attachment contains an explicit syllabus, numbered/bulleted/Roman-numeral list, course outline, or handwritten/printed list of topics:\n")
            append("   - Set coverageMode = \"PRESERVED_OUTLINE\".\n")
            append("   - Set detectedTopicCount to the EXACT count of distinct topics found.\n")
            append("   - Preserve EVERY single topic in order as its own unit. NEVER drop, omit, truncate, cap at 3/4/5 units, or mash unrelated topics together.\n")
            append("   - If handwriting or wording has a minor typo/ambiguity (e.g. 'Matrices & determination' or 'different equation'), normalize the unit title accurately AND record what was originally written in sourceNotes.\n")
            append("   - If any line is genuinely illegible, do NOT invent a topic — explicitly note it in sourceNotes.\n")
            append("2. If NO explicit outline is provided (only a course code or broad subject title like 'GET205' or 'Calculus III'):\n")
            append("   - Set coverageMode = \"AUTO_SCOPED\".\n")
            append("   - ${unitScope.promptGuideline}\n")
            append("   - Set detectedTopicCount equal to the number of derived units.\n\n")
            append("STUDY DEPTH SETTING (controls skill detail per topic, NEVER drops topics):\n")
            append("${depth.promptGuideline}\n\n")
            append("PEDAGOGICAL & FORMATTING RULES:\n")
            append("- Title: Crisp, official academic course title (preserve course code if present, e.g. 'GET 209: Engineering Mathematics').\n")
            append("- Subtopics / Skills: Write each `skillName` as a specific, numbered academic syllabus subtopic title matching its unit number (format: `<unitNumber>.<subtopicNumber> <Specific Topic Title>`, e.g., `1.1 Definition of force and applied mechanics`, `1.2 Classification of engineering mechanics`, `1.3 Statics and dynamics`, `1.4 Kinematics and kinetics`, `1.5 Newton's laws of motion (introduction)`). NEVER output bare standalone verbs like 'Define', 'Distinguish', 'Compare', 'Classify', 'Analyze', or generic labels like 'Overview' or 'Skill 1'.\n")
            append("- Conciseness: Keep each description to 1 crisp sentence (12–20 words max) so outlines with 10+ units never truncate.\n")
            append("- Math formatting: Use clean LaTeX (\$...\$) for formulas.\n")
            append("- Zero fabrication: Never invent topics not supported by the source/subject, and report uncertainties honestly in sourceNotes.")
        }

        val rawJson = try {
            generateJson(
                schema = AiGatewaySchemas.courseOutlineSchema,
                promptText = promptText,
                bitmaps = attachedBitmaps,
                maxTokens = 8192,
                taskType = if (attachedBitmaps.isNotEmpty()) AiTaskType.VISION_OCR else AiTaskType.LESSON_GENERATION
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Course curriculum generation timed out", e)
            val cleanErr = CognivaBrandSanitizer.sanitizeErrorOrStatus(e.localizedMessage, "Live AI curriculum generation timed out. Please check your connection and try again.")
            return@withContext CourseOutlinePlan(
                courseTitle = sourceText.ifBlank { attachmentInfo?.displayName ?: "Course Outline" }.take(80),
                detectedDiscipline = selectedDiscipline ?: Discipline.MATHEMATICS,
                totalUnits = 0,
                totalSkills = 0,
                units = emptyList(),
                aiStatus = VerificationStatus.FAILED,
                depth = depth,
                unitScope = unitScope,
                errorMessage = cleanErr
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Course curriculum generation failed", e)
            val cleanErr = CognivaBrandSanitizer.sanitizeErrorOrStatus(e.localizedMessage, "Live AI curriculum generation failed.")
            return@withContext CourseOutlinePlan(
                courseTitle = sourceText.ifBlank { attachmentInfo?.displayName ?: "Course Outline" }.take(80),
                detectedDiscipline = selectedDiscipline ?: Discipline.MATHEMATICS,
                totalUnits = 0,
                totalSkills = 0,
                units = emptyList(),
                aiStatus = VerificationStatus.FAILED,
                depth = depth,
                unitScope = unitScope,
                errorMessage = cleanErr
            )
        }

        val text = rawJson.trim()
        if (text.isEmpty()) {
            return@withContext CourseOutlinePlan(
                courseTitle = sourceText.ifBlank { attachmentInfo?.displayName ?: "Course Outline" }.take(80),
                detectedDiscipline = selectedDiscipline ?: Discipline.MATHEMATICS,
                totalUnits = 0,
                totalSkills = 0,
                units = emptyList(),
                aiStatus = VerificationStatus.FAILED,
                depth = depth,
                unitScope = unitScope,
                errorMessage = "Live AI curriculum generation returned no output. ZeroMock policy prohibits fabricating a course outline."
            )
        }

        try {
            val json = parseAiJsonObject(text)
            val fallbackTitle = sourceText.ifBlank { attachmentInfo?.displayName ?: "Course Outline" }.take(80)
            val title = json.optString("courseTitle", fallbackTitle).ifBlank { fallbackTitle }
            val discStr = json.optString("discipline", selectedDiscipline?.name ?: "ENGINEERING")
            val disc = Discipline.entries.firstOrNull { it.name.equals(discStr, ignoreCase = true) }
                ?: selectedDiscipline
                ?: Discipline.MATHEMATICS

            val coverageStr = json.optString("coverageMode", "AUTO_SCOPED")
            val coverageMode = if (coverageStr.equals("PRESERVED_OUTLINE", ignoreCase = true)) {
                CurriculumCoverageMode.PRESERVED_OUTLINE
            } else {
                CurriculumCoverageMode.AUTO_SCOPED
            }

            val aiSourceNotes = mutableListOf<String>()
            val notesArray = json.optJSONArray("sourceNotes")
            if (notesArray != null) {
                for (i in 0 until notesArray.length()) {
                    val note = notesArray.optString(i, "").trim()
                    if (note.isNotBlank()) aiSourceNotes.add(note)
                }
            }
            val combinedNotes = (localSourceNotes + aiSourceNotes).distinct()

            val unitsArray = json.optJSONArray("units") ?: JSONArray()
            val parsedUnits = mutableListOf<CourseCurriculumUnit>()
            val rejectedBareVerbSamples = mutableListOf<String>()
            var skillCount = 0

            for (u in 0 until unitsArray.length()) {
                val uObj = unitsArray.optJSONObject(u) ?: continue
                val unitNumber = u + 1
                val unitTitle = uObj.optString("unitTitle", "Unit $unitNumber").ifBlank { "Unit $unitNumber" }
                val skillsArray = uObj.optJSONArray("skills") ?: JSONArray()
                val unitSkills = mutableListOf<CourseCurriculumSkill>()

                for (s in 0 until skillsArray.length()) {
                    val sObj = skillsArray.optJSONObject(s) ?: continue
                    val rawSkillName = sObj.optString("skillName", "").trim()
                    if (rawSkillName.isBlank()) continue
                    if (CurriculumSubtopicFormatting.isBareVerbOrGenericLabel(rawSkillName)) {
                        if (rejectedBareVerbSamples.size < 4) {
                            rejectedBareVerbSamples.add(rawSkillName)
                        }
                        continue
                    }
                    val subtopicIndex = unitSkills.size + 1
                    val formattedName = CurriculumSubtopicFormatting.normalizeSubtopicTitle(
                        rawName = rawSkillName,
                        unitNumber = unitNumber,
                        subtopicIndex = subtopicIndex
                    )
                    if (formattedName.isNotBlank()) {
                        skillCount++
                        unitSkills.add(
                            CourseCurriculumSkill(
                                id = "skill_${unitNumber}_${subtopicIndex}_${System.currentTimeMillis()}_$skillCount",
                                name = formattedName,
                                description = sObj.optString("description", "").trim(),
                                formulaSnippet = sObj.optString("formulaSnippet", "").trim().takeIf { it.isNotBlank() },
                                isSelected = true
                            )
                        )
                    }
                }
                if (unitSkills.isNotEmpty()) {
                    parsedUnits.add(
                        CourseCurriculumUnit(
                            id = "unit_${unitNumber}_${System.currentTimeMillis()}",
                            unitNumber = unitNumber,
                            title = unitTitle,
                            skills = unitSkills
                        )
                    )
                }
            }

            val detectedTopicCount = json.optInt("detectedTopicCount", parsedUnits.size).coerceAtLeast(parsedUnits.size)

            if (parsedUnits.isEmpty()) {
                val bareVerbNote = if (rejectedBareVerbSamples.isNotEmpty()) {
                    "Cogniva AI returned bare action labels (${rejectedBareVerbSamples.joinToString(", ") { "\"$it\"" }}) instead of numbered syllabus subtopics. Please tap Generate Draft again."
                } else {
                    "Live AI returned an empty curriculum outline. Please clarify the topic or upload a clearer image."
                }
                return@withContext CourseOutlinePlan(
                    courseTitle = title,
                    detectedDiscipline = disc,
                    totalUnits = 0,
                    totalSkills = 0,
                    units = emptyList(),
                    aiStatus = VerificationStatus.FAILED,
                    depth = depth,
                    unitScope = unitScope,
                    coverageMode = coverageMode,
                    detectedTopicCount = detectedTopicCount,
                    sourceNotes = combinedNotes,
                    errorMessage = bareVerbNote
                )
            }

            val finalNotes = combinedNotes.toMutableList()
            if (rejectedBareVerbSamples.isNotEmpty()) {
                finalNotes.add(
                    "Filtered incomplete bare-verb labels (${rejectedBareVerbSamples.joinToString(", ") { "\"$it\"" }}). Regenerate for fuller subtopic coverage if needed."
                )
            }
            if (coverageMode == CurriculumCoverageMode.PRESERVED_OUTLINE && parsedUnits.size < detectedTopicCount) {
                finalNotes.add(
                    "Detected $detectedTopicCount topics in your outline, extracted ${parsedUnits.size} units. Review below and use Refine if anything should be split out."
                )
            }
            CourseOutlinePlan(
                courseTitle = title,
                detectedDiscipline = disc,
                totalUnits = parsedUnits.size,
                totalSkills = skillCount,
                units = parsedUnits,
                aiStatus = VerificationStatus.VERIFIED,
                coverageMode = coverageMode,
                detectedTopicCount = detectedTopicCount,
                depth = depth,
                unitScope = unitScope,
                sourceNotes = finalNotes
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Course curriculum parsing failed", e)
            CourseOutlinePlan(
                courseTitle = sourceText.ifBlank { attachmentInfo?.displayName ?: "Course Outline" }.take(80),
                detectedDiscipline = selectedDiscipline ?: Discipline.MATHEMATICS,
                totalUnits = 0,
                totalSkills = 0,
                units = emptyList(),
                aiStatus = VerificationStatus.FAILED,
                depth = depth,
                unitScope = unitScope,
                errorMessage = e.localizedMessage ?: "Failed to parse course outline JSON."
            )
        }
    }

    override suspend fun generateCourseSkillLesson(
        courseTitle: String,
        unitTitle: String,
        skillName: String,
        skillDescription: String,
        formulaSnippet: String?,
        discipline: Discipline,
        sourceContext: String
    ): Result<CourseSkillLesson> = withContext(Dispatchers.IO) {
        val promptText = """
                You are an authoritative, engaging university lecturer designing a bespoke, textbook-grade lesson module for this EXACT topic and discipline.
                Discipline: ${discipline.label}
                Course: $courseTitle
                Unit: $unitTitle
                Target Skill: $skillName
                Skill Brief: ${skillDescription.ifBlank { skillName }}
                Known Formula/Notation Hint (only if relevant): ${formulaSnippet?.takeIf { it.isNotBlank() && it != "N/A" } ?: "None"}
                ${if (sourceContext.isNotBlank()) "Course Background Context:\n${sourceContext.take(1600)}\n" else ""}

                DYNAMIC, DISCIPLINE-NATIVE ARCHITECTURE (NO ONE-SIZE-FITS-ALL TEMPLATE):
                Design the lesson's structure, section titles, order, and visual roles specifically for "$skillName" inside ${discipline.label}.
                - Do NOT force an engineering/physics layout onto other disciplines. For example, never force "SI Units" onto Biology, Economics, Humanities, or pure proof topics, and never force formal equations where qualitative reasoning, mechanisms, frameworks, or arguments are primary.
                - Conversely, when the skill IS quantitative, mathematical, physical, chemical, or algorithmic, give it full mathematical/analytical rigor (governing relationships, symbol meanings, units or complexity bounds, derivations, or traces) naturally where they belong.
                - Choose 3 to 6 crisp, uniquely titled `sections` in the most pedagogical order for THIS skill, assigning each a `role` from:
                  * `CONCEPT` — core definition, intuition, mental model, or theoretical framing
                  * `REFERENCE` — high-yield reference table/list: equations & units, theorems, key terms, constants, syntax, or key texts/dates (ONLY if genuinely useful)
                  * `CONDITIONS` — assumptions, scope, validity limits, edge cases, or historical/institutional context (ONLY if genuinely useful)
                  * `COMPARISON` — contrasting competing types, theories, models, structures, or schools of thought (ONLY if genuinely useful)
                  * `PROCESS` — biological pathway, reaction mechanism, derivation, workflow, or algorithm trace (ONLY if genuinely useful)
                  * `TRAPS` — genuine misconceptions, exam traps, sign/unit errors, or analytical fallacies
                  * `TAKEAWAYS` — compact synthesis (only if you prefer it as a section instead of `quickTakeaways`)

                STRICT QUALITY & ZERO-DUPLICATION RULES:
                1. `whyItMatters`: One sharp sentence explaining why this concept matters in practice, theory, or the rest of $courseTitle. NEVER start with "In this lesson, you will learn…".
                2. `prerequisites`: 0 to 3 short prerequisite names the learner genuinely needs first (empty list if self-contained).
                3. ZERO DUPLICATION: Define each equation, symbol, term, or distinction ONCE in the single best section. Do not repeat the same formula breakdown inside both `CONCEPT` and `REFERENCE`.
                4. Textbook-grade formatting inside `body` (ADAPTIVE TO DISCIPLINE):
                   - Keep every paragraph crisp and airy: **1–2 sentences max** per paragraph (never dump 4+ sentence blocks). Separate paragraphs with blank lines.
                   - Whenever a section presents **3 or more laws, formulas, properties, symbols/units, cases, or side-by-side comparisons**, format them as a clean **Markdown table** (`| Col 1 | Col 2 | Col 3 |` with `| --- | --- | --- |` separator). Inside math table cells, put ONLY pure inline LaTeX wrapped in single `${'$'}...${'$'}` (e.g. `${'$'}\lim_{x\to a} f(x)${'$'}`). Escape literal pipes inside cells as `\|`. Do NOT force tables onto pure qualitative narrative prose when bullets or short paragraphs read better.
                   - Put every key standalone equation, limit, fraction, integral, matrix, or piecewise definition (`\begin{cases}...\end{cases}`) on its own **display math** block (`${'$'}${'$'}...${'$'}${'$'}`, separated by blank lines, double-escaped backslashes in JSON). Always close display math with BOTH dollar signs (`${'$'}${'$'}` — never a single `${'$'}`), never append `|` after `${'$'}${'$'}`, and leave a blank line before any Markdown table. Avoid cramming tall fractions or limits inline inside dense sentences. Inside `\text{...}`, NEVER put math-mode commands like `\Omega`, `\mu`, `\Delta`, or `\times` (write `\,\Omega` or `\text{ }\Omega`).
                   - Use short `###` micro-subheadings (e.g. `### Core Idea`, `### Assumptions & Premises`, `### Key Takeaways`) and numbered items (`1.`, `2.`, `3.`) for sequential derivations, proofs, mechanisms, or algorithmic steps.
                5. Dynamic Typed Examples (`examples`, 0 to 3 items):
                   - Determine dynamically whether 0, 1, 2, or 3 distinct examples best teach THIS skill in ${discipline.label}:
                     * Quantitative / Engineering / Physics / Math / CS: progressive calculations, derivations/proofs, or code traces (`QUANTITATIVE_WALKTHROUGH`, `PROOF_DERIVATION`, `CODE_TRACE`). Populate `steps` + `finalAnswer` when quantitative.
                     * Biology / Medicine / Chemistry / Biochemistry: mechanism traces, genetic crosses, enzyme kinetics, lab investigations, or clinical cases (`MECHANISM_TRACE`, `EXPERIMENTAL_DESIGN`, `CLINICAL_CASE`). Use `observations` for findings/data, `steps` with `equationsLatex: []` for qualitative reasoning, and `takeaway` — NEVER force fake math boxes or `finalAnswer`.
                     * Law / Economics / Humanities: `CASE_ANALYSIS` with realistic case brief in `contextOrPrompt`, key facts in `observations`, legal/economic reasoning `steps` (`equationsLatex: []`), and synthesis `takeaway`.
                     * Purely introductory conceptual overviews that need no formal example may return an empty array `[]` for `examples`.
                   - When 2+ examples are generated, make each meaningfully distinct (e.g., core concept -> edge case / variation or real-world system). Keep each step concise (1–2 short sentences, no "Step N:" prefix in titles). Put multi-line/fractional/piecewise math on `${'$'}${'$'}...${'$'}${'$'}` display blocks inside `contextOrPrompt`.
                6. `quickTakeaways`: 2–3 crisp exam-ready memory points (leave empty if you already included a `TAKEAWAYS` section in `sections`).
                7. Progressive Checkpoints (`practiceQuestions`, 2 to 3 items):
                   - Replace single trivia recall with 2–3 progressively deeper checkpoints suited to ${discipline.label} (e.g. 1: Identify Principle / Concept Check -> 2: Interpret Configuration / Predict Outcome -> 3: Calculate Numerical Result OR Analyze Case/Mechanism).
                   - Mix formats authentically: `MULTIPLE_CHOICE` (4 options), `NUMERIC_INPUT` (for quantitative skills: set `choices: []`, exact `acceptedNumericValue`, `numericToleranceFraction`, `expectedUnit`, and `rubricAnswer`), `SHORT_ANSWER`, `PREDICT_OUTCOME`, or `SCENARIO_REASONING` (set `choices: []` for open-ended reasoning, OR provide 4 options if choice-based, plus clear `rubricAnswer`).
                   - Every checkpoint MUST include a Socratic `hint` (guides without spoiling the answer) and clear `explanation`.
                8. Never invent missing syllabus content, textbook citations, or unverified facts.
                """.trimIndent()

        try {
            val rawJson = generateJson(
                schema = AiGatewaySchemas.skillLessonSchema,
                promptText = promptText,
                maxTokens = 8192,
                taskType = AiTaskType.LESSON_GENERATION
            )
            val json = parseAiJsonObject(rawJson)
            val whyItMatters = json.optString("whyItMatters", "").trim()
                .takeIf { !it.equals("null", ignoreCase = true) }
                .orEmpty()

            val prereqArr = json.optJSONArray("prerequisites") ?: JSONArray()
            val prerequisites = (0 until prereqArr.length())
                .map { idx -> prereqArr.optString(idx, "").trim() }
                .filter { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                .distinct()
                .take(4)

            val sectionsArr = json.optJSONArray("sections") ?: JSONArray()
            val parsedSections = mutableListOf<DynamicLessonSection>()
            for (i in 0 until sectionsArr.length()) {
                val sObj = sectionsArr.optJSONObject(i) ?: continue
                val title = sObj.optString("title", "").trim()
                val roleRaw = sObj.optString("role", "CONCEPT").trim()
                val body = sObj.optString("body", "").trim()
                if (title.isNotEmpty() && body.isNotEmpty()) {
                    parsedSections.add(
                        DynamicLessonSection(
                            title = title,
                            role = LessonSectionRole.fromRaw(roleRaw),
                            body = body
                        )
                    )
                }
            }

            if (parsedSections.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("Cogniva AI returned an incomplete lesson with no sections for \"$skillName\". Please retry.")
                )
            }

            val parsedExamples = mutableListOf<LessonExample>()
            val examplesArr = json.optJSONArray("examples")
            if (examplesArr != null) {
                for (exIdx in 0 until examplesArr.length()) {
                    val exObj = examplesArr.optJSONObject(exIdx) ?: continue
                    parseLessonExampleObject(exObj, fallbackIndex = exIdx + 1)?.let { parsedExamples.add(it) }
                }
            }

            // Backwards-compatible fallback to legacy top-level example fields ONLY if examples array was empty
            val legacyExampleLabel = json.optString("exampleLabel", "").trim()
                .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                .orEmpty()
            val legacyProblem = json.optString("workedExampleProblem", "").trim()
                .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                .orEmpty()
            val legacyRawSolution = json.optString("workedExampleSolution", "").trim()
                .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                .orEmpty()
            val legacyFinalAnswer = json.optString("workedExampleFinalAnswer", "").trim()
                .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            val legacyConclusion = json.optString("workedExampleConclusion", "").trim()
                .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            val legacySteps = parseWorkedStepsArray(json.optJSONArray("workedExampleSteps"))

            val finalExamples = if (parsedExamples.isNotEmpty()) {
                parsedExamples
            } else if (legacyProblem.isNotBlank() || legacySteps.isNotEmpty() || legacyRawSolution.isNotBlank()) {
                listOf(
                    LessonExample(
                        id = "ex_1_${java.util.UUID.randomUUID().toString().take(6)}",
                        exampleType = LessonExampleType.QUANTITATIVE_WALKTHROUGH,
                        typeLabel = legacyExampleLabel.ifBlank { LessonExampleType.QUANTITATIVE_WALKTHROUGH.defaultLabel },
                        title = legacyExampleLabel.ifBlank { "Applied Example" },
                        contextOrPrompt = legacyProblem,
                        steps = legacySteps,
                        finalAnswer = legacyFinalAnswer,
                        takeaway = legacyConclusion,
                        solutionSummary = formatWorkedStepsSummary(legacySteps, legacyFinalAnswer, legacyConclusion, legacyRawSolution)
                    )
                )
            } else {
                emptyList()
            }

            val primaryEx = finalExamples.firstOrNull()
            val exampleLabel = primaryEx?.typeLabel?.ifBlank { primaryEx.title } ?: legacyExampleLabel
            val workedExampleProblem = primaryEx?.contextOrPrompt ?: legacyProblem
            val parsedWorkedSteps = primaryEx?.steps ?: legacySteps
            val workedExampleFinalAnswer = primaryEx?.finalAnswer ?: legacyFinalAnswer
            val workedExampleConclusion = primaryEx?.takeaway ?: legacyConclusion
            val formattedWorkedSolution = if (primaryEx != null) {
                primaryEx.solutionSummary.ifBlank {
                    formatWorkedStepsSummary(primaryEx.steps, primaryEx.finalAnswer, primaryEx.takeaway, "")
                }
            } else {
                formatWorkedStepsSummary(legacySteps, legacyFinalAnswer, legacyConclusion, legacyRawSolution)
            }

            val takeawaysArr = json.optJSONArray("quickTakeaways") ?: JSONArray()
            val quickTakeaways = (0 until takeawaysArr.length())
                .map { idx -> takeawaysArr.optString(idx, "").trim() }
                .filter { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                .take(4)

            val parsedPractice = mutableListOf<LessonPracticeQuestion>()
            val practiceArr = json.optJSONArray("practiceQuestions")
            if (practiceArr != null) {
                for (qIdx in 0 until practiceArr.length()) {
                    val qObj = practiceArr.optJSONObject(qIdx) ?: continue
                    val qPrompt = qObj.optString("prompt", "").trim()
                    if (qPrompt.isBlank()) continue
                    val qFormat = LessonPracticeFormat.fromRaw(qObj.optString("format", "MULTIPLE_CHOICE"))
                    val qChoicesArr = qObj.optJSONArray("choices") ?: JSONArray()
                    val qChoices = (0 until qChoicesArr.length())
                        .map { cIdx -> qChoicesArr.optString(cIdx, "").trim() }
                        .filter { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                    val qCorrectIdx = if (qChoices.isNotEmpty()) qObj.optInt("correctChoiceIndex", 0).coerceIn(0, qChoices.lastIndex) else 0
                    val acceptedNum = if (!qObj.has("acceptedNumericValue") || qObj.isNull("acceptedNumericValue")) {
                        null
                    } else {
                        qObj.optDouble("acceptedNumericValue").takeIf { !it.isNaN() && !it.isInfinite() }
                    }
                    val tol = qObj.optDouble("numericToleranceFraction", 0.03).let { if (it.isNaN() || it <= 0.0) 0.03 else it.coerceIn(0.005, 0.25) }
                    val unit = qObj.optString("expectedUnit", "").trim().takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                    val rubric = qObj.optString("rubricAnswer", "").trim().takeIf { !it.equals("null", ignoreCase = true) }.orEmpty()
                    val hint = qObj.optString("hint", "").trim().takeIf { !it.equals("null", ignoreCase = true) }.orEmpty()
                    val explanation = qObj.optString("explanation", "").trim().takeIf { !it.equals("null", ignoreCase = true) }.orEmpty()
                    val misconception = qObj.optString("targetedMisconception", "").trim().takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                    val diffLabel = qObj.optString("difficultyLabel", "").trim().takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                        ?: "Checkpoint ${parsedPractice.size + 1}"

                    val resolvedFormat = when {
                        qFormat == LessonPracticeFormat.MULTIPLE_CHOICE && qChoices.size < 2 -> {
                            if (acceptedNum != null) LessonPracticeFormat.NUMERIC_INPUT else LessonPracticeFormat.SHORT_ANSWER
                        }
                        else -> qFormat
                    }
                    parsedPractice.add(
                        LessonPracticeQuestion(
                            id = "cp_${parsedPractice.size + 1}_${java.util.UUID.randomUUID().toString().take(6)}",
                            format = resolvedFormat,
                            difficultyLabel = diffLabel,
                            prompt = qPrompt,
                            choices = qChoices,
                            correctChoiceIndex = qCorrectIdx,
                            acceptedNumericValue = acceptedNum,
                            numericToleranceFraction = tol,
                            expectedUnit = unit,
                            rubricAnswer = rubric,
                            hint = hint,
                            explanation = explanation,
                            targetedMisconception = misconception
                        )
                    )
                }
            }

            val legacyQcQuestion = json.optString("quickCheckQuestion", "").trim()
            val legacyQcExplanation = json.optString("quickCheckExplanation", "").trim()
            val legacyChoicesArr = json.optJSONArray("quickCheckChoices") ?: JSONArray()
            val legacyChoices = (0 until legacyChoicesArr.length())
                .map { idx -> legacyChoicesArr.optString(idx, "").trim() }
                .filter { it.isNotEmpty() }
            val legacyCorrectIdx = if (legacyChoices.isNotEmpty()) json.optInt("correctChoiceIndex", 0).coerceIn(0, legacyChoices.lastIndex) else 0

            val finalPractice = if (parsedPractice.isNotEmpty()) {
                parsedPractice
            } else if (legacyQcQuestion.isNotBlank() && legacyChoices.isNotEmpty()) {
                listOf(
                    LessonPracticeQuestion(
                        id = "cp_1_${java.util.UUID.randomUUID().toString().take(6)}",
                        format = LessonPracticeFormat.MULTIPLE_CHOICE,
                        difficultyLabel = "Concept Check",
                        prompt = legacyQcQuestion,
                        choices = legacyChoices,
                        correctChoiceIndex = legacyCorrectIdx,
                        explanation = legacyQcExplanation
                    )
                )
            } else {
                emptyList()
            }

            val firstMcq = finalPractice.firstOrNull { it.choices.isNotEmpty() }
            val quickCheckQuestion = firstMcq?.prompt ?: legacyQcQuestion
            val choices = firstMcq?.choices ?: legacyChoices
            val safeCorrectIndex = firstMcq?.correctChoiceIndex ?: legacyCorrectIdx
            val quickCheckExplanation = firstMcq?.explanation ?: legacyQcExplanation

            // Derive legacy compatibility fields strictly from returned AI sections (zero fabricated text)
            val conceptJoined = parsedSections
                .filter { it.role == LessonSectionRole.CONCEPT || it.role == LessonSectionRole.COMPARISON || it.role == LessonSectionRole.PROCESS }
                .joinToString("\n\n") { "### ${it.title}\n${it.body}" }
            val referenceJoined = parsedSections
                .filter { it.role == LessonSectionRole.REFERENCE }
                .joinToString("\n\n") { if (parsedSections.count { s -> s.role == LessonSectionRole.REFERENCE } > 1) "### ${it.title}\n${it.body}" else it.body }
            val conditionsJoined = parsedSections
                .filter { it.role == LessonSectionRole.CONDITIONS }
                .joinToString("\n\n") { if (parsedSections.count { s -> s.role == LessonSectionRole.CONDITIONS } > 1) "### ${it.title}\n${it.body}" else it.body }
            val trapsJoined = parsedSections
                .filter { it.role == LessonSectionRole.TRAPS }
                .joinToString("\n\n") { if (parsedSections.count { s -> s.role == LessonSectionRole.TRAPS } > 1) "### ${it.title}\n${it.body}" else it.body }

            val wordCount = buildList {
                add(whyItMatters)
                parsedSections.forEach { add(it.title); add(it.body) }
                finalExamples.forEach { ex ->
                    add(ex.title)
                    add(ex.contextOrPrompt)
                    add(ex.solutionSummary)
                }
                quickTakeaways.forEach { add(it) }
            }.sumOf { it.split(Regex("""\s+""")).count { w -> w.isNotBlank() } }
            val readMinutes = ((wordCount + 149) / 150).coerceIn(2, 14)

            Result.success(
                CourseSkillLesson(
                    summaryOverview = whyItMatters,
                    coreExplanation = conceptJoined,
                    keyFormulasAndUnits = referenceJoined,
                    applicableConditions = conditionsJoined,
                    workedExampleProblem = workedExampleProblem,
                    workedExampleSolution = formattedWorkedSolution,
                    commonPitfalls = trapsJoined,
                    quickCheckQuestion = quickCheckQuestion,
                    quickCheckChoices = choices,
                    correctChoiceIndex = safeCorrectIndex,
                    quickCheckExplanation = quickCheckExplanation,
                    estimatedReadMinutes = readMinutes,
                    generatedAt = System.currentTimeMillis(),
                    workedExampleSteps = parsedWorkedSteps,
                    workedExampleFinalAnswer = workedExampleFinalAnswer,
                    workedExampleConclusion = workedExampleConclusion,
                    whyItMatters = whyItMatters,
                    prerequisites = prerequisites,
                    sections = parsedSections,
                    exampleLabel = exampleLabel,
                    quickTakeaways = quickTakeaways,
                    examples = finalExamples,
                    practiceQuestions = finalPractice
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Skill lesson generation failed for $skillName", e)
            Result.failure(
                IllegalStateException(
                    e.localizedMessage ?: "Live lesson generation failed. Under ZeroMock policy, mock lessons are not fabricated.",
                    e
                )
            )
        }
    }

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
    ): Result<LessonExample> = withContext(Dispatchers.IO) {
        val existingBlock = if (existingExamples.isEmpty()) {
            "None yet."
        } else {
            existingExamples.takeLast(6).mapIndexed { idx, ex ->
                "${idx + 1}. [${ex.typeLabel.ifBlank { ex.exampleType.defaultLabel }}] ${ex.title.ifBlank { "Example ${idx + 1}" }} — ${ex.contextOrPrompt.take(180)}"
            }.joinToString("\n")
        }
        val misconceptionBlock = if (recentMisconceptions.isEmpty() && failedCheckpointPrompts.isEmpty()) {
            "None logged yet — rely purely on the requested pedagogical intent."
        } else {
            buildString {
                if (recentMisconceptions.isNotEmpty()) {
                    append("Student's observed misconceptions:\n")
                    recentMisconceptions.take(5).forEach { append("- $it\n") }
                }
                if (failedCheckpointPrompts.isNotEmpty()) {
                    append("Checkpoints recently missed in this lesson:\n")
                    failedCheckpointPrompts.take(3).forEach { append("- ${it.take(180)}\n") }
                }
            }.trim()
        }

        val promptText = """
                You are Cogniva AI, an expert university ${discipline.label} tutor creating ONE fresh, high-yield learning example for a student reading this lesson.

                CONTEXT:
                - Course: $courseTitle
                - Unit: $unitTitle
                - Target Skill: $skillName
                - Skill Brief: ${skillDescription.ifBlank { skillName }}
                ${if (lessonSummary.isNotBlank()) "- Lesson Hook: $lessonSummary\n" else ""}
                STUDENT'S REQUESTED DIRECTION:
                ${intent.promptInstruction}

                STUDENT DIFFICULTY EVIDENCE (Address any real trouble spots shown here when natural):
                $misconceptionBlock

                EXISTING EXAMPLES ALREADY SHOWN (MUST BE SUBSTANTIVELY DIFFERENT — never repeat numbers, patients, cases, or code):
                $existingBlock

                RULES:
                1. Pick the most authentic `exampleType` and `typeLabel` for ${discipline.label} and "$skillName":
                   - Quantitative / Math / Physics / Engineering / CS -> `QUANTITATIVE_WALKTHROUGH`, `PROOF_DERIVATION`, or `CODE_TRACE`.
                   - Biology / Chemistry / Biochemistry / Medicine -> `MECHANISM_TRACE`, `EXPERIMENTAL_DESIGN`, or `CLINICAL_CASE` (leave `equationsLatex: []` and `finalAnswer: ""` unless genuine stoichiometry/kinetics/pH calculations apply).
                   - Law / Economics / Humanities -> `CASE_ANALYSIS` (leave `equationsLatex: []` and `finalAnswer: ""` unless genuine mathematical modeling applies).
                2. Put any multi-line, piecewise (`\begin{cases}`), or standalone equations inside `contextOrPrompt` on `${'$'}${'$'}...${'$'}${'$'}` display blocks (double-escaped backslashes in JSON).
                3. Provide 2 to 5 crisp `steps` (1-2 short sentences each, no "Step N:" prefix in titles) plus a sharp `takeaway`.
                4. Keep all details factually accurate under ${discipline.label}.
                """.trimIndent()

        try {
            val rawJson = generateJson(
                schema = AiGatewaySchemas.lessonExampleObjectSchema,
                promptText = promptText,
                taskType = AiTaskType.LESSON_GENERATION
            )
            val json = parseAiJsonObject(rawJson)
            val parsed = parseLessonExampleObject(
                exObj = json,
                fallbackIndex = existingExamples.size + 1,
                intentTag = intent
            ) ?: return@withContext Result.failure(
                IllegalStateException("Cogniva AI returned an incomplete example without steps or prompt. Please retry.")
            )
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Dynamic example generation failed for $skillName (${intent.name})", e)
            val cleanErr = CognivaBrandSanitizer.sanitizeErrorOrStatus(e.localizedMessage, "Live example generation failed. Please retry.")
            Result.failure(
                IllegalStateException(cleanErr, e)
            )
        }
    }

    override suspend fun evaluateLessonPracticeAnswer(
        courseTitle: String,
        skillName: String,
        discipline: Discipline,
        question: LessonPracticeQuestion,
        studentAnswer: String
    ): LessonPracticeEvaluation = withContext(Dispatchers.IO) {
        val trimmed = studentAnswer.trim()
        if (trimmed.isBlank()) {
            return@withContext LessonPracticeEvaluation(
                isCorrect = false,
                scoreFraction = 0f,
                feedbackText = "Write an answer or reasoning attempt first so Cogniva can check it.",
                verificationStatus = VerificationStatus.VERIFIED
            )
        }

        val promptText = """
            You are Cogniva AI evaluating a university student's response to an in-lesson checkpoint.
            Discipline: ${discipline.label}
            Course: $courseTitle
            Skill: $skillName
            Question Format: ${question.format.label}
            Question: ${question.prompt}
            Expected Answer / Rubric Principle: ${question.rubricAnswer.ifBlank { question.explanation }}
            ${question.acceptedNumericValue?.let { "Expected Numerical Value: $it ${question.expectedUnit.orEmpty()}\n" } ?: ""}
            Student's Response: $trimmed

            GRADING RULES:
            1. Accept equivalent valid formulations, notation, or concise clear explanations that capture the core causal/quantitative principle accurately.
            2. Give constructive Socratic feedback citing WHY their reasoning works or where the flaw lies. Use `${'$'}...${'$'}` inline LaTeX only where symbols belong.
            3. If inaccurate, populate `diagnosedMisconception` cleanly (short phrase); otherwise leave it empty.
        """.trimIndent()

        try {
            val rawJson = generateJson(
                schema = AiGatewaySchemas.lessonPracticeEvalSchema,
                promptText = promptText
            )
            val json = parseAiJsonObject(rawJson)
            val isCorrect = json.optBoolean("isCorrect", false)
            val score = json.optDouble("scoreFraction", if (isCorrect) 1.0 else 0.0).toFloat().coerceIn(0f, 1f)
            val feedback = json.optString("feedbackText", "").trim().ifBlank {
                if (isCorrect) "Sound reasoning — matches the core principle." else question.explanation.ifBlank { "Review the core principle in the lesson and try again." }
            }
            val misconception = json.optString("diagnosedMisconception", "").trim()
                .takeIf { !isCorrect && it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            LessonPracticeEvaluation(
                isCorrect = isCorrect,
                scoreFraction = score,
                feedbackText = feedback,
                diagnosedMisconception = misconception,
                verificationStatus = VerificationStatus.VERIFIED
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Lesson practice answer evaluation failed", e)
            val cleanErr = CognivaBrandSanitizer.sanitizeErrorOrStatus(e.localizedMessage, "Live answer evaluation failed. Please retry.")
            LessonPracticeEvaluation(
                isCorrect = false,
                scoreFraction = 0f,
                feedbackText = cleanErr,
                verificationStatus = VerificationStatus.FAILED
            )
        }
    }

    private fun parseWorkedStepsArray(stepsArr: JSONArray?): List<WorkedSolutionStep> {
        if (stepsArr == null) return emptyList()
        val parsed = mutableListOf<WorkedSolutionStep>()
        for (sIdx in 0 until stepsArr.length()) {
            val sObj = stepsArr.optJSONObject(sIdx) ?: continue
            val title = sObj.optString("title", "").trim().ifBlank { "Step ${sIdx + 1}" }
            val explanation = sObj.optString("explanation", "").trim()
            val eqArr = sObj.optJSONArray("equationsLatex") ?: JSONArray()
            val eqList = (0 until eqArr.length())
                .map { eIdx ->
                    eqArr.optString(eIdx, "")
                        .trim()
                        .removePrefix("$$").removeSuffix("$$")
                        .removePrefix("$").removeSuffix("$")
                        .trim()
                }
                .filter { it.isNotEmpty() }
            if (explanation.isNotEmpty() || eqList.isNotEmpty()) {
                parsed.add(
                    WorkedSolutionStep(
                        stepNumber = parsed.size + 1,
                        title = title,
                        explanation = explanation,
                        equationsLatex = eqList
                    )
                )
            }
        }
        return parsed
    }

    private fun formatWorkedStepsSummary(
        steps: List<WorkedSolutionStep>,
        finalAnswer: String?,
        conclusion: String?,
        fallbackSummary: String
    ): String {
        if (steps.isEmpty()) return fallbackSummary
        return buildString {
            steps.forEachIndexed { idx, step ->
                if (idx > 0) append("\n\n")
                append("Step ${step.stepNumber}: ${step.title}")
                if (step.explanation.isNotBlank()) {
                    append("\n")
                    append(step.explanation)
                }
                step.equationsLatex.forEach { eq ->
                    append("\n\n$$")
                    append(eq)
                    append("$$")
                }
            }
            finalAnswer?.takeIf { it.isNotBlank() }?.let { ans ->
                val cleanAns = ans.removePrefix("$$").removeSuffix("$$").removePrefix("$").removeSuffix("$").trim()
                append("\n\nFinal Answer:\n$$")
                append(cleanAns)
                append("$$")
            }
            conclusion?.takeIf { it.isNotBlank() }?.let { conc ->
                append("\n\n")
                append(conc)
            }
        }
    }

    private fun parseLessonExampleObject(
        exObj: JSONObject,
        fallbackIndex: Int,
        intentTag: ExampleGenerationIntent? = null
    ): LessonExample? {
        val exType = LessonExampleType.fromRaw(exObj.optString("exampleType", "QUANTITATIVE_WALKTHROUGH"))
        val typeLabel = exObj.optString("typeLabel", "").trim()
            .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            ?: exType.defaultLabel
        val title = exObj.optString("title", "").trim()
            .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            ?: "$typeLabel $fallbackIndex"
        val contextOrPrompt = exObj.optString("contextOrPrompt", "").trim()
            .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            .orEmpty()
        val obsArr = exObj.optJSONArray("observations") ?: JSONArray()
        val observations = (0 until obsArr.length())
            .map { idx -> obsArr.optString(idx, "").trim() }
            .filter { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
        val steps = parseWorkedStepsArray(exObj.optJSONArray("steps"))
        val finalAnswer = exObj.optString("finalAnswer", "").trim()
            .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
        val takeaway = exObj.optString("takeaway", "").trim()
            .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
        val rawSummary = exObj.optString("solutionSummary", "").trim()
            .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            .orEmpty()
        if (contextOrPrompt.isBlank() && steps.isEmpty() && rawSummary.isBlank() && observations.isEmpty()) {
            return null
        }
        val summary = formatWorkedStepsSummary(steps, finalAnswer, takeaway, rawSummary)
        return LessonExample(
            id = "ex_${fallbackIndex}_${java.util.UUID.randomUUID().toString().take(6)}",
            exampleType = exType,
            typeLabel = typeLabel,
            title = title,
            contextOrPrompt = contextOrPrompt,
            observations = observations,
            steps = steps,
            finalAnswer = finalAnswer,
            takeaway = takeaway,
            solutionSummary = summary,
            intentTag = intentTag
        )
    }

    override suspend fun generateUnitFlashcards(
        courseTitle: String,
        unitNumber: Int,
        unitTitle: String,
        skills: List<CourseCurriculumSkill>,
        discipline: Discipline,
        sourceContext: String
    ): Result<List<CourseFlashcard>> = withContext(Dispatchers.IO) {
        val activeSkills = skills.filter { it.isSelected }.ifEmpty { skills }
        if (activeSkills.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("This unit has no skills to generate flashcards from.")
            )
        }

        val targetCardCount = (activeSkills.size * 2).coerceIn(5, 12)
        val skillsSummary = buildString {
            activeSkills.forEachIndexed { idx, s ->
                append("${idx + 1}. ${s.name}")
                if (s.description.isNotBlank()) {
                    append(" — ${s.description}")
                }
                s.formulaSnippet?.takeIf { it.isNotBlank() && it != "N/A" }?.let { f ->
                    append(" | Formula: $f")
                }
                append("\n")
            }
        }

        val prompt = """
            You are Cogniva, an expert ${discipline.label} educator designing high-yield active-recall flashcards for university STEM mastery.

            COURSE: "$courseTitle"
            MODULE: Unit $unitNumber — "$unitTitle"
            SOURCE CONTEXT: ${sourceContext.take(900)}

            MODULE SKILLS TO COVER:
            $skillsSummary

            Generate exactly $targetCardCount varied active-recall flashcards distributed across all skills listed above.
            Choose discipline-appropriate card types dynamically for ${discipline.label} (e.g., for quantitative/STEM skills: equations, mechanisms, derivations, units, assumptions, edge cases; for qualitative/biological/economic/humanities skills: key distinctions, causal mechanisms, models & trade-offs, primary evidence, counterarguments, or case applications). Never force SI-unit or formula cards where they do not belong.

            STRICT RULES:
            - Never reveal the answer on the frontPrompt!
            - Keep frontPrompt sharp and scannable (1-3 sentences).
            - Keep backAnswer crisp, complete, and directly answering frontPrompt.
            - Use standard LaTeX ($...$ inline, $$...$$ block) ONLY when equations/Greek letters/variables are genuinely part of the topic. Always escape backslashes properly in JSON.
            - Put a supporting equation, distinction, or condition note in formulaNote when helpful (or "" if not applicable).
            - Provide a genuinely helpful 1-sentence retrieval cue in hint that nudges recall without spoiling backAnswer.
        """.trimIndent()

        try {
            val rawJson = generateJson(
                schema = AiGatewaySchemas.unitFlashcardsSchema,
                promptText = prompt,
                taskType = AiTaskType.LESSON_GENERATION
            )
            val root = parseAiJsonObject(rawJson)
            val cardsArr = root.optJSONArray("flashcards") ?: JSONArray()
            val parsedCards = mutableListOf<CourseFlashcard>()
            for (i in 0 until cardsArr.length()) {
                val obj = cardsArr.optJSONObject(i) ?: continue
                val front = obj.optString("frontPrompt", "").trim()
                val back = obj.optString("backAnswer", "").trim()
                if (front.isBlank() || back.isBlank()) continue

                val fallbackSkillName = activeSkills[i % activeSkills.size].name
                val skillName = obj.optString("skillName", "").trim().ifBlank { fallbackSkillName }
                val cardType = obj.optString("cardType", "").trim().ifBlank { "Concept Recall" }
                val hint = obj.optString("hint", "").trim()
                val formulaNote = obj.optString("formulaNote", "").trim().takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }

                parsedCards.add(
                    CourseFlashcard(
                        id = "fc_u${unitNumber}_${i}_${java.util.UUID.randomUUID().toString().take(6)}",
                        skillName = skillName,
                        cardType = cardType,
                        frontPrompt = front,
                        hint = hint,
                        backAnswer = back,
                        formulaNote = formulaNote,
                        recallStatus = FlashcardRecallStatus.UNREVIEWED
                    )
                )
            }

            if (parsedCards.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("Cogniva AI could not produce valid flashcards for Unit $unitNumber. Please retry.")
                )
            }

            Result.success(parsedCards)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Unit flashcard generation failed for Unit $unitNumber: $unitTitle", e)
            val cleanErr = CognivaBrandSanitizer.sanitizeErrorOrStatus(e.localizedMessage, "Live flashcard generation failed. Under ZeroMock policy, mock flashcards are not fabricated.")
            Result.failure(
                IllegalStateException(cleanErr, e)
            )
        }
    }

    override fun streamLessonChatReply(
        courseTitle: String,
        unitTitle: String,
        skillName: String,
        discipline: Discipline,
        lesson: CourseSkillLesson,
        history: List<LessonChatMessage>,
        userMessage: String,
        activeMisconceptions: List<String>
    ): Flow<String> {
        val systemPrompt = buildString {
            append("You are Cogniva AI, an encouraging, Socratic university tutor guiding a student reading this lesson.\n")
            append("Course: $courseTitle\n")
            append("Unit: $unitTitle\n")
            append("Discipline: ${discipline.label}\n")
            append("Current Lesson: $skillName\n\n")
            if (activeMisconceptions.isNotEmpty()) {
                append("OBSERVED STUDENT DIFFICULTIES:\n")
                activeMisconceptions.take(4).forEach { append("- $it\n") }
                append("\n")
            }
            append("--- LESSON CONTEXT ---\n")
            val hook = lesson.whyItMatters.ifBlank { lesson.summaryOverview }
            if (hook.isNotBlank()) append("Why It Matters: $hook\n")
            if (lesson.prerequisites.isNotEmpty()) {
                append("Prerequisites: ${lesson.prerequisites.joinToString(", ")}\n")
            }
            val dynamicSections = lesson.resolvedSections()
            val perSectionCap = if (dynamicSections.isNotEmpty()) (5200 / dynamicSections.size).coerceIn(650, 2000) else 2000
            dynamicSections.forEach { sec ->
                append("\n[${sec.title}]\n${sec.body.take(perSectionCap)}\n")
            }
            val dynamicExamples = lesson.resolvedExamples()
            if (dynamicExamples.isNotEmpty()) {
                append("\n[Learning Examples Shown in Lesson (${dynamicExamples.size})]\n")
                dynamicExamples.take(4).forEachIndexed { idx, ex ->
                    append("Example ${idx + 1} (${ex.typeLabel.ifBlank { ex.exampleType.defaultLabel }}): ${ex.title}\n")
                    if (ex.contextOrPrompt.isNotBlank()) append("Prompt: ${ex.contextOrPrompt.take(600)}\n")
                    if (ex.takeaway != null) append("Takeaway: ${ex.takeaway}\n")
                }
            }
            if (lesson.quickTakeaways.isNotEmpty()) {
                append("\n[Quick Takeaways]\n")
                lesson.quickTakeaways.forEach { append("- $it\n") }
            }
            append("--- END LESSON CONTEXT ---\n\n")
            append("SOCRATIC TEACHING RULES (COGNIVA IDENTITY):\n")
            append("1. When the student asks 'how did we get X?' or expresses confusion on an example/checkpoint step, guide them Socratic-style FIRST—clarify the governing premise cleanly and ask ONE pointed guiding question to help them deduce the next link before handing out the full solution (unless they explicitly ask for a concept overview or full derivation).\n")
            append("2. Adapt your reasoning voice naturally to ${discipline.label}; ground explanations in the lesson context above and address any observed misconceptions directly.\n")
            append("3. Use standard LaTeX (\$...\$ inline, \$\$...\$\$ display) only when mathematical/symbolic notation belongs.\n")
            append("4. Keep paragraphs crisp (1-3 sentences), use bullet points or short subheadings when comparing ideas, and encourage active thinking.")
        }

        val sanitizedHistory = history
            .filter { !it.isError && !it.isStreaming && it.text.isNotBlank() && (it.role == "user" || it.role == "model") }
            .dropWhile { it.role != "user" }

        return transport.streamChatReply(
            systemPrompt = systemPrompt,
            history = sanitizedHistory,
            userMessage = userMessage,
            maxOutputTokens = 2048,
            thinkingLevel = ThinkingLevel.LOW,
            taskType = AiTaskType.FAST_CHAT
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
    ): PracticeQuizQuestionResult {
        val misconceptions = (scope.targetedMisconceptions + scope.masterySnapshot.loggedMisconceptions + recentMistakes)
            .filter { it.isNotBlank() }
            .distinct()
            .take(6)
        val avoidBlock = if (previousPrompts.isEmpty()) {
            "None yet — this is question ${questionIndex + 1} of ${config.questionCount}."
        } else {
            previousPrompts.takeLast(8).mapIndexed { idx, p -> "${idx + 1}. ${p.take(200)}" }.joinToString("\n")
        }
        val difficultyGuidance = when (difficulty) {
            QuizDifficultyLevel.FOUNDATIONAL ->
                "FOUNDATIONAL: Test core definitions, symbol meanings, SI units, direct relationships, or basic recognition with clear wording."
            QuizDifficultyLevel.DEVELOPING ->
                "DEVELOPING: Test straightforward conceptual application, interpreting a formula or condition, or diagnosing a common mistake."
            QuizDifficultyLevel.PROFICIENT ->
                "PROFICIENT: Test deeper multi-factor reasoning, comparing cases, checking boundary conditions, or quantitative/qualitative problem solving."
            QuizDifficultyLevel.TRANSFER ->
                "TRANSFER & EDGE CASES: Test novel scenarios, limiting/edge cases, inverse reasoning, spotting subtle invalid assumptions, or synthesizing multiple ideas."
        }
        val formatInstructions = if (format == QuizQuestionFormat.MULTIPLE_CHOICE) {
            """
            FORMAT: MULTIPLE_CHOICE
            - Produce EXACTLY 4 distinct, plausible options.
            - EXACTLY 1 option MUST have isCorrect = true.
            - The 3 distractors should represent realistic student misconceptions (and each distractor's explanation must explain precisely WHY it is flawed).
            """.trimIndent()
        } else {
            """
            FORMAT: WRITTEN (Conceptual / Short Explanation)
            - Set `options` to an empty array [].
            - Ask the student to explain *why*, justify a condition, compare two concepts, diagnose an error, or derive a relationship in 1–3 concise sentences.
            - Write a clear `rubricPrinciple` capturing the exact core understanding required for full credit.
            """.trimIndent()
        }
        val mistakeRevisionDirective = if (scope.scopeType == com.example.domain.model.QuizScopeType.MISTAKE_REVISION) {
            """
            MISTAKE REVISION FOCUS:
            - This question specifically targets the student's recurring weakness (${scope.targetedErrorCategory ?: "Misconception"}): ${misconceptions.joinToString("; ").ifBlank { scope.title }}.
            - Craft the scenario so the student MUST confront and overcome that exact misconception rather than relying on rote memorization.
            - In `explanation`, explicitly break down WHY the tempting mistake fails and walk through the exact correct reasoning step-by-step.
            """.trimIndent()
        } else ""

        val promptText = """
                You are Cogniva AI, a university academic assessment designer in ${scope.discipline.label}.
                Generate ONE fresh, high-rigor adaptive quiz question strictly grounded in the scope below.

                ASSESSMENT CONTEXT:
                - Scope Type: ${scope.scopeType.name}
                - Title: ${scope.title}
                - Course / Context: ${scope.subtitle}
                - Question Position: ${questionIndex + 1} of ${config.questionCount}
                - Quiz Mode: ${config.mode.label}
                - Student Mastery Status: ${scope.masterySnapshot.formatStatusLine()}
                - Target Difficulty: ${difficulty.label} (Level ${difficulty.level}/4)
                ${if (misconceptions.isNotEmpty()) "- Known Misconceptions to Target: ${misconceptions.joinToString("; ")}" else ""}

                SOURCE MATERIAL (ground your question strictly here; do not invent unrelated syllabus content):
                ${scope.contentDigest.ifBlank { "Core ${scope.discipline.label} topic: ${scope.title}" }}

                $mistakeRevisionDirective

                $difficultyGuidance

                $formatInstructions

                DO NOT REPEAT OR CLOSELY PARAPHRASE THESE PRIOR QUESTIONS:
                $avoidBlock

                FORMATTING RULES:
                - Use standard LaTeX delimiters: inline `${'$'}...${'$'}` and display `${'$'}${'$'}...${'$'}${'$'}` for fractions, integrals, roots, summations, or multi-line equations.
                - Use clean Markdown tables only when tabular comparison genuinely aids comprehension.
                - Ensure `hint` points to the governing principle WITHOUT spoiling the answer or option letter.
                """.trimIndent()

        return try {
            val rawJson = generateJson(
                schema = AiGatewaySchemas.practiceQuizQuestionSchema,
                promptText = promptText,
                taskType = AiTaskType.MATH_REASONING
            )
            val json = parseAiJsonObject(rawJson)
            val questionPrompt = json.optString("prompt", "").trim()
            if (questionPrompt.isBlank()) {
                return PracticeQuizQuestionResult(
                    success = false,
                    verificationStatus = VerificationStatus.FAILED,
                    errorMessage = "Live AI returned an empty question. Please retry."
                )
            }

            val optionsList = mutableListOf<QuizOption>()
            if (format == QuizQuestionFormat.MULTIPLE_CHOICE) {
                val optionsArr = json.optJSONArray("options")
                if (optionsArr != null) {
                    for (i in 0 until optionsArr.length()) {
                        val o = optionsArr.optJSONObject(i) ?: continue
                        val label = o.optString("label", "").trim()
                        if (label.isNotBlank()) {
                            optionsList.add(
                                QuizOption(
                                    id = "q${questionIndex}_opt_$i",
                                    label = label,
                                    isCorrect = o.optBoolean("isCorrect", false),
                                    explanation = o.optString("explanation", "").trim()
                                )
                            )
                        }
                    }
                }
                if (optionsList.size < 2) {
                    return PracticeQuizQuestionResult(
                        success = false,
                        verificationStatus = VerificationStatus.FAILED,
                        errorMessage = "Live AI returned incomplete multiple-choice options. Please retry."
                    )
                }
                // Enforce strictly one correct option deterministically
                val firstCorrectIdx = optionsList.indexOfFirst { it.isCorrect }.takeIf { it >= 0 } ?: 0
                for (i in optionsList.indices) {
                    optionsList[i] = optionsList[i].copy(isCorrect = i == firstCorrectIdx)
                }
            }

            val resolvedConcept = json.optString("conceptName", "").trim()
                .ifBlank { scope.conceptNames.firstOrNull() ?: scope.title }
            val matchedKcId = scope.conceptNames
                .indexOfFirst { it.equals(resolvedConcept, ignoreCase = true) }
                .takeIf { it >= 0 }
                ?.let { scope.knowledgeComponentIds.getOrNull(it) }
                ?: scope.knowledgeComponentIds.firstOrNull()

            PracticeQuizQuestionResult(
                success = true,
                question = PracticeQuizQuestion(
                    id = "quiz_q_${System.currentTimeMillis()}_${questionIndex}_${(100..999).random()}",
                    index = questionIndex,
                    format = format,
                    difficulty = difficulty,
                    conceptName = resolvedConcept,
                    knowledgeComponentId = matchedKcId,
                    targetedMisconception = json.optString("targetedMisconception", "").trim().takeIf { it.isNotBlank() },
                    scenarioSnippet = json.optString("scenarioSnippet", "").trim(),
                    prompt = questionPrompt,
                    options = optionsList,
                    hint = json.optString("hint", "").trim(),
                    rubricPrinciple = json.optString("rubricPrinciple", "").trim().ifBlank { resolvedConcept },
                    explanation = json.optString("explanation", "").trim()
                ),
                verificationStatus = VerificationStatus.VERIFIED
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Practice quiz question generation failed", e)
            PracticeQuizQuestionResult(
                success = false,
                verificationStatus = VerificationStatus.FAILED,
                errorMessage = e.localizedMessage ?: "Cogniva AI could not generate this quiz question. Please retry."
            )
        }
    }

    override suspend fun evaluatePracticeQuizAnswer(
        question: PracticeQuizQuestion,
        answer: QuizQuestionAnswer,
        scope: QuizScopeContext
    ): QuizEvaluationResult {
        if (question.format == QuizQuestionFormat.MULTIPLE_CHOICE) {
            return com.example.domain.model.AdaptiveQuizEngine.gradeMultipleChoice(question, answer.selectedOptionId)
        }

        if (answer.writtenAnswer.isBlank()) {
            return QuizEvaluationResult(
                questionId = question.id,
                isCorrect = false,
                scoreFraction = 0f,
                feedbackText = "No written response was submitted. Key principle: ${question.rubricPrinciple.ifBlank { question.explanation }}",
                diagnosedMisconception = question.targetedMisconception,
                underlyingPrinciple = question.rubricPrinciple.ifBlank { question.conceptName },
                verificationStatus = VerificationStatus.VERIFIED
            )
        }

        val promptText = """
            You are Cogniva AI, an objective university grader in ${scope.discipline.label}.
            Evaluate the student's short conceptual written response fairly and rigorously.

            QUESTION CONTEXT:
            - Concept: ${question.conceptName}
            - Difficulty: ${question.difficulty.label}
            ${if (question.scenarioSnippet.isNotBlank()) "- Scenario: ${question.scenarioSnippet}" else ""}
            - Question: ${question.prompt}
            - Core Rubric Principle: ${question.rubricPrinciple}
            - Model Explanation: ${question.explanation}
            ${if (!question.targetedMisconception.isNullOrBlank()) "- Known Misconception to Watch For: ${question.targetedMisconception}" else ""}

            STUDENT RESPONSE:
            ${answer.writtenAnswer.trim()}

            GRADING RULES:
            1. Accept equivalent phrasing, concise notation, or valid mathematical/physical reasoning even if wording differs from the model explanation.
            2. Award `scoreFraction = 1.0` and `isCorrect = true` if core understanding is sound and complete.
            3. Award partial credit (e.g. `0.4`–`0.7`) with `isCorrect = false` if the core idea is partly right but misses an essential condition, sign, unit, or justification.
            4. Award `0.0` with `isCorrect = false` if the answer reflects a misconception or misses the principle entirely.
            5. In `feedbackText`, when incorrect or partial, clearly explain WHY the student's answer breaks down AND demonstrate the correct step-by-step approach.
            6. Format any equations in `feedbackText` using standard LaTeX (`${'$'}...${'$'}` inline, `${'$'}${'$'}...${'$'}${'$'}` display).
        """.trimIndent()

        return try {
            val rawJson = generateJson(
                schema = AiGatewaySchemas.practiceQuizEvalSchema,
                promptText = promptText,
                taskType = AiTaskType.MATH_REASONING
            )
            val json = parseAiJsonObject(rawJson)
            val rawScore = json.optDouble("scoreFraction", 0.0).toFloat().coerceIn(0f, 1f)
            val isCorrect = json.optBoolean("isCorrect", rawScore >= 0.85f)
            QuizEvaluationResult(
                questionId = question.id,
                isCorrect = isCorrect,
                scoreFraction = if (isCorrect) maxOf(rawScore, 1f) else rawScore.coerceAtMost(0.8f),
                feedbackText = json.optString("feedbackText", question.explanation).trim(),
                diagnosedMisconception = json.optString("diagnosedMisconception", "").trim().takeIf { it.isNotBlank() && !isCorrect },
                underlyingPrinciple = json.optString("underlyingPrinciple", question.rubricPrinciple).trim(),
                verificationStatus = VerificationStatus.VERIFIED
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Practice quiz written evaluation failed", e)
            val cleanErr = CognivaBrandSanitizer.sanitizeErrorOrStatus(e.localizedMessage, "Live AI grading failed. Please retry grading.")
            QuizEvaluationResult(
                questionId = question.id,
                isCorrect = false,
                scoreFraction = 0f,
                feedbackText = "Live AI grading failed: $cleanErr. Please retry grading.",
                underlyingPrinciple = question.rubricPrinciple,
                verificationStatus = VerificationStatus.FAILED,
                errorMessage = cleanErr
            )
        }
    }
}
