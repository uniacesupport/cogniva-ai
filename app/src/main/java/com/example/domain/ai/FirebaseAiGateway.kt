package com.example.domain.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.example.data.local.entity.KnowledgeComponentEntity
import com.example.data.local.entity.ProblemStepEntity
import com.example.domain.engine.DocumentAttachmentProcessor
import com.example.domain.model.AttachmentInfo
import com.example.domain.model.Discipline
import com.example.domain.model.ResponseClassification
import com.example.domain.model.VerificationStatus
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.Locale

private const val TAG = "FirebaseAiGateway"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

/**
 * Live Gemini gateway powered by Firebase AI Logic + App Check.
 * Never fabricates results on AI failures: surfaces errors transparently via
 * VerificationStatus.FAILED / UNAVAILABLE so ZeroMock integrity holds end-to-end.
 */
class FirebaseAiGateway : CognivaAiGateway {

    override val liveAiAvailable: Boolean = true
    override val capabilityStatus: VerificationStatus = VerificationStatus.VERIFIED
    override val capabilityNotice: String =
        "Live Gemini AI Logic & Vision OCR active (App Check protected). " +
            "Explanations are grounded in verified Knowledge Base records alongside Socratic reasoning."

    private val ocrSchema = Schema.obj(
        properties = mapOf(
            "isReadable" to Schema.boolean(description = "True if the academic text/equations are legible enough to read reliably"),
            "extractedText" to Schema.string(description = "Exact transcribed academic question, equations, numbers, and units"),
            "confidence" to Schema.enumeration(listOf("HIGH", "MEDIUM", "LOW"), description = "Legibility confidence"),
            "detectedSubject" to Schema.string(description = "Academic discipline name"),
            "ambiguitiesOrMissing" to Schema.string(description = "Any illegible parts, cropped diagrams, or missing units/values")
        )
    )

    private val planSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Concise problem title"),
            "discipline" to Schema.string(description = "Academic discipline"),
            "topic" to Schema.string(description = "Topic name"),
            "subtopic" to Schema.string(description = "Subtopic name"),
            "givenSummary" to Schema.string(description = "Given quantities, constraints, and equations"),
            "requiredSummary" to Schema.string(description = "Target unknown or proof objective"),
            "missingInfoNotes" to Schema.string(description = "Missing information or assumptions to verify"),
            "steps" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Short Socratic stage title"),
                        "promptQuestion" to Schema.string(description = "Single Socratic question asking the student to think before revealing next step"),
                        "expectedKeywords" to Schema.string(description = "Comma-separated key concepts or tokens expected in sound student reasoning"),
                        "expectedPrinciple" to Schema.string(description = "Underlying theorem, law, or algebraic principle for this step"),
                        "operationSummary" to Schema.string(description = "Short summary of the operation for Why-did-we-do-that context"),
                        "hintLevel1" to Schema.string(description = "Hint 1: Point toward the relevant concept"),
                        "hintLevel2" to Schema.string(description = "Hint 2: Suggest appropriate principle or formula"),
                        "hintLevel3" to Schema.string(description = "Hint 3: Explain how principle applies to current problem"),
                        "hintLevel4" to Schema.string(description = "Hint 4: Demonstrate immediate next operation without finishing problem"),
                        "fullExplanation" to Schema.string(description = "Accessible full step explanation if explicitly requested")
                    )
                ),
                description = "2 to 4 progressive Socratic steps; never dump the complete solution upfront"
            )
        )
    )

    private val evaluationSchema = Schema.obj(
        properties = mapOf(
            "classification" to Schema.enumeration(
                listOf("CORRECT", "PARTIALLY_CORRECT", "INCORRECT", "UNCLEAR", "NO_MEANINGFUL_ATTEMPT"),
                description = "Classification of student reasoning"
            ),
            "feedbackText" to Schema.string(description = "Compassionate, rigorous Socratic response diagnosing any misconception without spoiling the full solution"),
            "diagnosedMisconception" to Schema.string(description = "Specific misconception name if incorrect, or empty string if none", nullable = true),
            "shouldAdvanceStep" to Schema.boolean(description = "True only when student genuinely engaged and demonstrated sound reasoning for the current step")
        ),
        optionalProperties = listOf("diagnosedMisconception")
    )

    private val clarificationSchema = Schema.obj(
        properties = mapOf(
            "explanationText" to Schema.string(description = "Focused explanation of why the current operation is mathematically or scientifically valid, using a brief example if helpful"),
            "comprehensionQuestion" to Schema.string(description = "One short comprehension check question before returning to the paused step")
        )
    )

    private val independentPromptSchema = Schema.obj(
        properties = mapOf(
            "verificationPrompt" to Schema.string(description = "One problem-specific reflection/verification question asking the student to justify why the method worked for their exact problem or test a variation")
        )
    )

    private val checkEvaluationSchema = Schema.obj(
        properties = mapOf(
            "passed" to Schema.boolean(description = "True only if the student demonstrated genuine conceptual understanding in their own words"),
            "feedbackText" to Schema.string(description = "Context-driven, encouraging response addressing the student's exact answer and asking a targeted follow-up if incomplete")
        )
    )

    private val stepChoicesSchema = Schema.obj(
        properties = mapOf(
            "promptCaption" to Schema.string(description = "Short 1-line instruction introducing the choices for this step"),
            "choices" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "label" to Schema.string(description = "Concise, self-contained student reasoning statement or algebraic expression")
                    )
                ),
                description = "3 to 4 distinct reasoning choices: 1 conceptually sound choice and 2 to 3 plausible misconceptions for this exact step"
            )
        )
    )

    private fun createStructuredModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
        maxTokens: Int = 4096
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = maxTokens
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private val primaryOcrModel by lazy { createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, ocrSchema) }
    private val fallbackOcrModel by lazy { createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, ocrSchema) }

    private val primaryPlanModel by lazy { createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, planSchema, maxTokens = 8192) }
    private val fallbackPlanModel by lazy { createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, planSchema, maxTokens = 8192) }

    private val primaryEvalModel by lazy { createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, evaluationSchema) }
    private val fallbackEvalModel by lazy { createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, evaluationSchema) }

    private val primaryClarifyModel by lazy { createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, clarificationSchema) }
    private val fallbackClarifyModel by lazy { createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, clarificationSchema) }

    private val primaryIndepPromptModel by lazy { createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, independentPromptSchema) }
    private val fallbackIndepPromptModel by lazy { createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, independentPromptSchema) }

    private val primaryCheckEvalModel by lazy { createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, checkEvaluationSchema) }
    private val fallbackCheckEvalModel by lazy { createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, checkEvaluationSchema) }

    private val primaryChoicesModel by lazy { createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, stepChoicesSchema) }
    private val fallbackChoicesModel by lazy { createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, stepChoicesSchema) }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase(Locale.ROOT)
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private suspend fun streamJson(model: GenerativeModel, promptContent: com.google.firebase.ai.type.Content): String {
        val buffer = StringBuilder()
        model.generateContentStream(promptContent).collect { chunk ->
            buffer.append(chunk.text.orEmpty())
        }
        return buffer.toString()
    }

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
            val prompt = content {
                image(bitmap)
                text(
                    "Perform strict academic OCR on this student problem image/page. " +
                        "Transcribe equations, numbers, units, and instructions faithfully. " +
                        "NEVER invent missing values or silently guess illegible text. If any portion is blurry or cropped, mark confidence LOW or MEDIUM and list ambiguities."
                )
            }
            val rawJson = runWithFallback(primaryOcrModel, fallbackOcrModel) { model ->
                streamJson(model, prompt)
            }
            val json = JSONObject(rawJson)
            val isReadable = json.optBoolean("isReadable", false)
            val extracted = json.optString("extractedText", "").trim()
            val confidence = json.optString("confidence", "LOW")
            val ambiguities = json.optString("ambiguitiesOrMissing", "Please review extracted notation.")

            if (!isReadable || extracted.isBlank()) {
                AttachmentExtractionResult(
                    extractedText = extracted.ifBlank { null },
                    status = VerificationStatus.FAILED,
                    message = "Image was too unclear to extract reliably ($ambiguities). Please upload a clearer photo or transcribe the question below.",
                    detectedMissingOrAmbiguous = ambiguities
                )
            } else {
                val status = if (confidence == "HIGH") VerificationStatus.VERIFIED else VerificationStatus.PARTIALLY_VERIFIED
                AttachmentExtractionResult(
                    extractedText = extracted,
                    status = status,
                    message = "Vision OCR extracted problem ($confidence confidence). Please confirm or edit any mathematical notation below before starting.",
                    detectedMissingOrAmbiguous = ambiguities
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Vision OCR failed", e)
            AttachmentExtractionResult(
                extractedText = null,
                status = VerificationStatus.FAILED,
                message = "Vision OCR failed: ${e.localizedMessage ?: "Unknown AI error"}. Please type the problem statement below rather than guessing.",
                detectedMissingOrAmbiguous = e.localizedMessage ?: "OCR request failed"
            )
        }
    }

    override suspend fun buildGuidedProblemPlan(
        problemText: String,
        selectedDiscipline: Discipline?,
        matchedKnowledge: KnowledgeComponentEntity?
    ): GuidedProblemPlan {
        val kcContext = matchedKnowledge?.let {
            "Verified Knowledge Base Match:\nConcept: ${it.conceptName}\nFormula: ${it.formula}\n" +
                "Conditions: ${it.applicableConditions}\nCommon Misconception: ${it.commonMisconceptions}\nSource: ${it.sourceReference}"
        } ?: "No pre-seeded Knowledge Component matched directly; reason rigorously from first principles without inventing textbook citations."

        val prompt = content {
            text(
                """
                You are Cogniva AI, a patient, rigorous university Socratic tutor.
                Break the following university problem into 2 to 4 sequential Socratic steps.
                RULES:
                - NEVER reveal the complete solution upfront.
                - Step 1 must ask the student to define/identify the givens, variables, or governing conditions cleanly.
                - Each step should read cleanly like a concise textbook step prompt (2-3 sentences max) and include 4 progressive hint levels + fullExplanation.
                - Use clean readable math notation like F_1, F_2, x^2, θ = 120°, √, ∫, or Σ without wrapping prose in raw LaTeX dollar-sign fences.
                - Selected discipline hint: ${selectedDiscipline?.label ?: "Auto-detect"}.
                $kcContext

                Problem:
                $problemText
                """.trimIndent()
            )
        }

        return try {
            val rawJson = runWithFallback(primaryPlanModel, fallbackPlanModel) { model ->
                streamJson(model, prompt)
            }
            val json = JSONObject(rawJson)
            val stepsArr = json.getJSONArray("steps")
            val steps = (0 until stepsArr.length()).map { idx ->
                val obj = stepsArr.getJSONObject(idx)
                PlannedStepBlueprint(
                    stepIndex = idx,
                    title = obj.getString("title"),
                    promptQuestion = obj.getString("promptQuestion"),
                    expectedKeywords = obj.optString("expectedKeywords", ""),
                    expectedPrinciple = obj.getString("expectedPrinciple"),
                    operationSummary = obj.getString("operationSummary"),
                    hintLevel1 = obj.getString("hintLevel1"),
                    hintLevel2 = obj.getString("hintLevel2"),
                    hintLevel3 = obj.getString("hintLevel3"),
                    hintLevel4 = obj.getString("hintLevel4"),
                    fullExplanation = obj.getString("fullExplanation"),
                    knowledgeComponentId = matchedKnowledge?.id,
                    verificationStatus = if (matchedKnowledge != null) VerificationStatus.VERIFIED else VerificationStatus.PARTIALLY_VERIFIED
                )
            }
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
            Log.e(TAG, "Failed to generate Socratic plan via Gemini", e)
            val errMsg = e.localizedMessage ?: "Live Gemini AI call failed"
            GuidedProblemPlan(
                title = "Session Setup Error",
                detectedDiscipline = selectedDiscipline ?: Discipline.MATHEMATICS,
                detectedTopic = matchedKnowledge?.topic ?: "Unclassified",
                detectedSubtopic = "AI Error",
                givenSummary = problemText.take(200),
                requiredSummary = "Unavailable due to AI failure",
                missingInfoNotes = "Error: $errMsg",
                primaryKnowledgeComponentId = matchedKnowledge?.id,
                steps = listOf(
                    PlannedStepBlueprint(
                        stepIndex = 0,
                        title = "AI Request Failed",
                        promptQuestion = "Live Gemini planning failed ($errMsg). Please check network/App Check status or re-submit your reasoning.",
                        expectedKeywords = "",
                        expectedPrinciple = "Error recovery",
                        operationSummary = "AI error surfaced transparently",
                        hintLevel1 = "Retry submitting or check connectivity.",
                        hintLevel2 = "Live Gemini planning returned an error: $errMsg",
                        hintLevel3 = "No step plan was fabricated.",
                        hintLevel4 = "Please try creating the session again.",
                        fullExplanation = errMsg,
                        knowledgeComponentId = matchedKnowledge?.id,
                        verificationStatus = VerificationStatus.FAILED
                    )
                ),
                aiStatus = VerificationStatus.FAILED,
                isIllustrativeGuidance = false,
                capabilityNotice = "Gemini AI request failed: $errMsg"
            )
        }
    }

    override suspend fun evaluateStudentReasoning(
        step: ProblemStepEntity,
        studentResponse: String,
        problemText: String,
        matchedKnowledge: KnowledgeComponentEntity?,
        recentDialogue: List<String>
    ): ReasoningEvaluation {
        val dialogueContext = if (recentDialogue.isEmpty()) {
            "None yet."
        } else {
            recentDialogue.takeLast(6).joinToString("\n")
        }

        val prompt = content {
            text(
                """
                Evaluate this university student's response to the current Socratic step.
                Problem: $problemText
                Current Step (${step.title}): ${step.promptQuestion}
                Expected Principle: ${step.expectedPrinciple}
                Verified Knowledge Misconception Note: ${matchedKnowledge?.commonMisconceptions ?: "None"}

                Recent Dialogue Context:
                $dialogueContext

                Latest Student Message:
                $studentResponse

                RULES:
                - Classify accurately as CORRECT, PARTIALLY_CORRECT, INCORRECT, UNCLEAR, or NO_MEANINGFUL_ATTEMPT.
                - Respond directly to what the student actually wrote/asked, grounded in this specific problem. Never use generic boilerplate.
                - Never shame or overwhelm the student.
                - Only set shouldAdvanceStep = true if the student demonstrated genuine understanding of this step.
                - If shouldAdvanceStep is false, feedbackText MUST include ONE natural, targeted Socratic follow-up question tailored to the student's message and this specific problem (since nothing else will append a question after your text).
                - If shouldAdvanceStep is true, affirm specifically what the student reasoned well and keep feedback concise without adding another question (the next step prompt will immediately follow).
                """.trimIndent()
            )
        }

        return try {
            val rawJson = runWithFallback(primaryEvalModel, fallbackEvalModel) { model ->
                streamJson(model, prompt)
            }
            val json = JSONObject(rawJson)
            val clsName = json.optString("classification", "UNCLEAR")
            val classification = ResponseClassification.entries.firstOrNull { it.name == clsName }
                ?: ResponseClassification.UNCLEAR
            val feedback = json.getString("feedbackText")
            val misconception = json.optString("diagnosedMisconception", "").takeIf { it.isNotBlank() && it != "null" }
            val advance = json.optBoolean("shouldAdvanceStep", false)

            ReasoningEvaluation(
                classification = classification,
                feedbackText = feedback,
                diagnosedMisconception = misconception,
                shouldAdvanceStep = advance,
                verificationStatus = if (matchedKnowledge != null) VerificationStatus.VERIFIED else VerificationStatus.PARTIALLY_VERIFIED,
                isSampleGuidance = false
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to evaluate student reasoning", e)
            ReasoningEvaluation(
                classification = ResponseClassification.UNCLEAR,
                feedbackText = "Live Gemini evaluation failed (${e.localizedMessage ?: "error"}). Your attempt is preserved — please retry submitting.",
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

        val prompt = content {
            text(
                """
                The student paused at step "${currentStep.title}" (operation: ${currentStep.operationSummary}, principle: ${currentStep.expectedPrinciple})
                and asked: "$studentQuestion"

                $kcBlock

                Provide:
                1. A concise, intuitive explanation of WHY this specific operation is valid and helpful here (without jumping ahead or solving the rest of the problem).
                2. One short comprehension check question to verify understanding before returning to the paused step.
                """.trimIndent()
            )
        }

        return try {
            val rawJson = runWithFallback(primaryClarifyModel, fallbackClarifyModel) { model ->
                streamJson(model, prompt)
            }
            val json = JSONObject(rawJson)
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
            Log.e(TAG, "Failed to generate clarification via Gemini", e)
            if (matchedKnowledge != null) {
                ClarificationResponse(
                    explanationText = "[Verified Knowledge Base Fallback · Live AI Error: ${e.localizedMessage}]\n" +
                        matchedKnowledge.conceptualExplanation + "\n\nSource: ${matchedKnowledge.sourceReference}",
                    comprehensionQuestion = matchedKnowledge.comprehensionCheckQuestion,
                    knowledgeComponentId = matchedKnowledge.id,
                    sourceReference = matchedKnowledge.sourceReference,
                    verificationStatus = VerificationStatus.PARTIALLY_VERIFIED,
                    isSampleGuidance = false
                )
            } else {
                ClarificationResponse(
                    explanationText = "Clarification request failed (${e.localizedMessage ?: "error"}). Please retry.",
                    comprehensionQuestion = "Would you like to retry this clarification request?",
                    knowledgeComponentId = null,
                    sourceReference = null,
                    verificationStatus = VerificationStatus.FAILED,
                    isSampleGuidance = false
                )
            }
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
        val prompt = content {
            text(
                """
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
                """.trimIndent()
            )
        }

        return try {
            val rawJson = runWithFallback(primaryCheckEvalModel, fallbackCheckEvalModel) { model ->
                streamJson(model, prompt)
            }
            val json = JSONObject(rawJson)
            ClarificationEvaluation(
                passed = json.optBoolean("passed", false),
                feedbackText = json.getString("feedbackText"),
                verificationStatus = if (matchedKnowledge != null) VerificationStatus.VERIFIED else VerificationStatus.PARTIALLY_VERIFIED,
                isSampleGuidance = false
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to evaluate clarification check via Gemini", e)
            ClarificationEvaluation(
                passed = false,
                feedbackText = "Live Gemini comprehension evaluation failed (${e.localizedMessage ?: "error"}). Please retry your answer.",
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
        val prompt = content {
            text(
                """
                The university student just completed all guided steps for this specific problem:
                Problem: $problemText
                Completed Steps:
                $stepsSummary
                Knowledge Concept: ${matchedKnowledge?.conceptName ?: "General reasoning"}

                Write ONE concise, problem-specific independent verification question (Stage 6) asking the student to explain in their own words why this method worked for their exact problem or what would change if a key quantity/assumption shifted. Do NOT give generic boilerplate.
                """.trimIndent()
            )
        }

        return try {
            val rawJson = runWithFallback(primaryIndepPromptModel, fallbackIndepPromptModel) { model ->
                streamJson(model, prompt)
            }
            val json = JSONObject(rawJson)
            IndependentPromptResult(
                promptText = json.getString("verificationPrompt"),
                verificationStatus = if (matchedKnowledge != null) VerificationStatus.VERIFIED else VerificationStatus.PARTIALLY_VERIFIED,
                isSampleGuidance = false
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to generate independent verification prompt via Gemini", e)
            IndependentPromptResult(
                promptText = "Live Gemini verification prompt generation failed (${e.localizedMessage ?: "error"}). Please describe in your own words how your reasoning solved this specific problem, or retry.",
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
        val prompt = content {
            text(
                """
                Evaluate this student's Stage 6 independent explanation for mastery verification.
                Problem: $problemText
                Key Principles Covered: $principles
                Knowledge Concept: ${matchedKnowledge?.conceptName ?: "General"}
                Verification Question Asked: $verificationQuestion

                Student's Explanation:
                $studentExplanation

                RULES:
                - Set passed = true only if the student accurately explained the reasoning behind the solution in their own words (grounded in this problem).
                - If passed = false, pinpoint what is missing or imprecise and ask a specific follow-up question tailored to their answer and problem.
                - If passed = true, acknowledge the exact insight they explained well without robotic boilerplate.
                """.trimIndent()
            )
        }

        return try {
            val rawJson = runWithFallback(primaryCheckEvalModel, fallbackCheckEvalModel) { model ->
                streamJson(model, prompt)
            }
            val json = JSONObject(rawJson)
            IndependentCheckEvaluation(
                passed = json.optBoolean("passed", false),
                feedbackText = json.getString("feedbackText"),
                verificationStatus = if (matchedKnowledge != null) VerificationStatus.VERIFIED else VerificationStatus.PARTIALLY_VERIFIED,
                isSampleGuidance = false
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to evaluate independent explanation via Gemini", e)
            IndependentCheckEvaluation(
                passed = false,
                feedbackText = "Live Gemini verification failed (${e.localizedMessage ?: "error"}). Your explanation is preserved — please retry submitting.",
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

        val prompt = content {
            text(
                """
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
                - Use clean notation like F_1, x^2, θ = 120° (avoid raw LaTeX dollar-sign fences).
                - Do NOT label which option is correct. Randomize position.
                """.trimIndent()
            )
        }

        return try {
            val rawJson = runWithFallback(primaryChoicesModel, fallbackChoicesModel) { model ->
                streamJson(model, prompt)
            }
            val json = JSONObject(rawJson)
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
            Log.e(TAG, "Failed to generate step choices via Gemini", e)
            StepChoicesResult(
                stepIndex = currentStep.stepIndex,
                promptCaption = "Could not load choices (${e.localizedMessage ?: "error"}). Please type your reasoning or retry.",
                options = emptyList(),
                verificationStatus = VerificationStatus.FAILED,
                isSampleGuidance = false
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
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Bitmap decode failed", e)
                null
            }
        }
}
