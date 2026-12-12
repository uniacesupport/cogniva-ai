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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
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
    JSONObject(repairAiLatexJsonEscapes(rawJson))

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
            "studentAttemptText" to Schema.string(
                description = "If handwritten or typed student solution steps appear in the image alongside the problem, transcribe them faithfully; otherwise empty string",
                nullable = true
            ),
            "confidence" to Schema.enumeration(listOf("HIGH", "MEDIUM", "LOW"), description = "Legibility confidence"),
            "detectedSubject" to Schema.string(description = "Academic discipline name"),
            "ambiguitiesOrMissing" to Schema.string(description = "Any illegible parts, cropped diagrams, or missing units/values")
        ),
        optionalProperties = listOf("studentAttemptText")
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
                description = "Sequential progressive Socratic steps tailored dynamically to the problem's real complexity and sub-parts; never dump the complete solution upfront"
            )
        )
    )

    private val evaluationSchema = Schema.obj(
        properties = mapOf(
            "classification" to Schema.enumeration(
                listOf("CORRECT", "PARTIALLY_CORRECT", "INCORRECT", "UNCLEAR", "NO_MEANINGFUL_ATTEMPT"),
                description = "Classification of student reasoning"
            ),
            "feedbackText" to Schema.string(description = "Compassionate, rigorous Socratic response diagnosing any misconception without spoiling the full solution. When shouldAdvanceStep is true, write ONLY 1-2 affirming sentences with NO question and NO preview of the next step."),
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

    private val knowledgeSchema = Schema.obj(
        properties = mapOf(
            "discipline" to Schema.string(description = "Academic discipline (e.g., Mathematics, Physics, Chemistry, Biology, Computer Science, Engineering, Economics & Management)"),
            "topic" to Schema.string(description = "Concise academic topic"),
            "subtopic" to Schema.string(description = "Specific subtopic"),
            "conceptName" to Schema.string(description = "Clear concept or theorem title"),
            "definition" to Schema.string(description = "Rigorous 1-2 sentence definition"),
            "conceptualExplanation" to Schema.string(description = "Intuitive explanation of why the concept holds"),
            "prerequisites" to Schema.string(description = "Comma-separated prerequisite concepts"),
            "formula" to Schema.string(description = "Key formula or governing principle, or N/A if purely conceptual"),
            "symbolDefinitions" to Schema.string(description = "Brief symbol legend"),
            "applicableConditions" to Schema.string(description = "Assumptions or domain restrictions required"),
            "problemSolvingTechniques" to Schema.string(description = "Concise numbered method steps"),
            "workedExample" to Schema.string(description = "Short concrete worked example based on the source material"),
            "commonMisconceptions" to Schema.string(description = "Typical pitfalls students make on this concept"),
            "keywords" to Schema.string(description = "Comma-separated lowercase keywords for concept matching"),
            "socraticQuestion" to Schema.string(description = "One guiding Socratic question to open practice on this concept"),
            "comprehensionQuestion" to Schema.string(description = "One short comprehension check question"),
            "comprehensionKeyConcept" to Schema.string(description = "Space-separated key concepts expected in a good answer")
        )
    )

    private val checkWorkPlanSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Concise problem title"),
            "discipline" to Schema.string(description = "Academic discipline"),
            "topic" to Schema.string(description = "Topic name"),
            "subtopic" to Schema.string(description = "Subtopic name"),
            "givenSummary" to Schema.string(description = "Given quantities, constraints, and equations"),
            "requiredSummary" to Schema.string(description = "Target unknown or proof objective"),
            "missingInfoNotes" to Schema.string(description = "Missing information or assumptions to verify"),
            "preCompletedStepCount" to Schema.integer(description = "Exact number of consecutive initial steps (0 to steps.size) that the student already solved accurately without error"),
            "workDiagnosticSummary" to Schema.string(description = "Warm, specific line-by-line review noting exactly which part of the student's work is valid, pinpointing the first mistake or missing step without spoiling the full solution, and ending with a clear coaching question for the next step"),
            "diagnosedMisconception" to Schema.string(description = "Specific misconception identified in the student's work, or empty string if none", nullable = true),
            "steps" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Short Socratic stage title"),
                        "promptQuestion" to Schema.string(description = "Single Socratic question asking the student to think or fix this step"),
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
        ),
        optionalProperties = listOf("diagnosedMisconception")
    )

    private val similarProblemSchema = Schema.obj(
        properties = mapOf(
            "problemText" to Schema.string(description = "Fresh, self-contained academic problem testing the same underlying concept/theorem with changed values or framing, without revealing hints or the answer"),
            "discipline" to Schema.string(description = "Academic discipline name"),
            "targetConceptName" to Schema.string(description = "Core concept/theorem being practiced"),
            "focusNote" to Schema.string(description = "Short 1-sentence note describing what shifted in this practice problem")
        )
    )

    private val drillQuestionSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short, engaging drill challenge title"),
            "scenarioSnippet" to Schema.string(description = "1 to 3 lines of student working or problem context. If SPOT_THE_ERROR, present an actual flawed solution attempt containing a subtle misconception. If ACTIVE_RECALL or CONDITIONS, state the theorem or context"),
            "questionPrompt" to Schema.string(description = "Clear, focused drill question asking the student to spot the error, evaluate a condition, or recall the principle"),
            "options" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "label" to Schema.string(description = "Choice label representing a diagnosis or answer"),
                        "isCorrect" to Schema.boolean(description = "True if this choice represents sound conceptual understanding"),
                        "explanation" to Schema.string(description = "1-sentence explanation of why this choice is correct or flawed")
                    )
                ),
                description = "3 to 4 multiple-choice options with exactly 1 correct option"
            ),
            "expectedExplanationKeywords" to Schema.string(description = "Comma-separated key conceptual terms expected in a written answer"),
            "underlyingPrinciple" to Schema.string(description = "The governing theorem, rule, or boundary condition"),
            "fullExplanation" to Schema.string(description = "Complete explanation of the error or principle for post-drill review")
        )
    )

    private val drillEvaluationSchema = Schema.obj(
        properties = mapOf(
            "isCorrect" to Schema.boolean(description = "True only if student correctly spotted the error / recalled the principle"),
            "feedbackText" to Schema.string(description = "Encouraging, rigorous Socratic feedback explaining what was right or where the reasoning fell short, citing the governing principle"),
            "diagnosedMisconception" to Schema.string(description = "Specific misconception name if incorrect, or empty string if none", nullable = true),
            "underlyingPrinciple" to Schema.string(description = "The underlying rule or theorem tested")
        ),
        optionalProperties = listOf("diagnosedMisconception")
    )

    private val courseOutlineSchema = Schema.obj(
        properties = mapOf(
            "courseTitle" to Schema.string(description = "Concise university course title or topic name, e.g. 'GET209: Engineering Mathematics'"),
            "discipline" to Schema.string(description = "Academic discipline (MATHEMATICS, PHYSICS, CHEMISTRY, BIOLOGY, ENGINEERING, COMPUTER_SCIENCE, GENERAL_SCIENCE)"),
            "coverageMode" to Schema.enumeration(
                values = listOf("PRESERVED_OUTLINE", "AUTO_SCOPED"),
                description = "PRESERVED_OUTLINE when the source contains an explicit syllabus, numbered/bulleted outline, or photo/document of topics; AUTO_SCOPED when only a course code or broad topic was supplied."
            ),
            "detectedTopicCount" to Schema.integer(
                description = "Exact count of distinct topics found in the provided outline/syllabus/attachment, or the derived unit count if AUTO_SCOPED."
            ),
            "sourceNotes" to Schema.array(
                items = Schema.string(description = "Brief factual note about OCR ambiguity, rotated/handwritten wording normalization, or unreadable items."),
                description = "Honest notes about unclear handwriting, corrected typos from the source (e.g. 'Read \"Matrices & determination\" as \"Matrices & determinants\"'), or illegible lines. Empty if fully clear."
            ),
            "units" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "unitTitle" to Schema.string(description = "Academic unit or module title matching the source topic order"),
                        "skills" to Schema.array(
                            items = Schema.obj(
                                properties = mapOf(
                                    "skillName" to Schema.string(description = "Action-oriented micro-skill competency statement starting with a Bloom's verb"),
                                    "description" to Schema.string(description = "Crisp 1-sentence description (12-20 words max) of the concept or skill"),
                                    "formulaSnippet" to Schema.string(description = "Key formula in standard LaTeX if applicable ($...$), otherwise empty string", nullable = true)
                                ),
                                optionalProperties = listOf("formulaSnippet")
                            ),
                            description = "Bite-sized skills under this unit"
                        )
                    )
                ),
                description = "Sequential modules/units preserving every topic from any uploaded or pasted outline"
            )
        ),
        optionalProperties = listOf("sourceNotes")
    )

    private val skillLessonSchema = Schema.obj(
        properties = mapOf(
            "whyItMatters" to Schema.string(description = "One sharp, engaging sentence connecting this skill to real systems, ideas, decisions, or later topics. NEVER start with 'In this lesson, you will learn'."),
            "prerequisites" to Schema.array(
                items = Schema.string(description = "Short prerequisite concept name (2-5 words)"),
                description = "0 to 3 prerequisite concepts the learner genuinely needs first. Omit or leave empty if self-contained."
            ),
            "sections" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Natural, discipline- and topic-specific section title chosen for this exact skill (never generic boilerplate)."),
                        "role" to Schema.enumeration(
                            listOf("CONCEPT", "REFERENCE", "CONDITIONS", "COMPARISON", "PROCESS", "TRAPS", "TAKEAWAYS"),
                            description = "Visual layout role matching this section's purpose: CONCEPT (core intuition/explanation), REFERENCE (key equations/symbols/definitions/terms/dates), CONDITIONS (assumptions/scope/constraints/when it applies vs breaks), COMPARISON (contrasting types/models/theories/schools), PROCESS (mechanisms/steps/derivations/workflows), TRAPS (common mistakes/misconceptions/exam traps), TAKEAWAYS (concise wrap-up bullets)."
                        ),
                        "body" to Schema.string(description = "Crisp Markdown + optional LaTeX body with short 1-3 sentence paragraphs, bullet lists, or ### subheadings. Zero duplication with other sections.")
                    )
                ),
                description = "3 to 6 dynamically ordered sections chosen specifically to teach THIS topic in THIS discipline. Omit any role that does not genuinely serve this skill."
            ),
            "exampleLabel" to Schema.string(description = "Discipline-authentic label for the applied example section (e.g. 'Worked Engineering Problem', 'Proof & Derivation', 'Algorithm Trace', 'Reaction Walkthrough', 'Biological Case', 'Market Case Study', 'Textual Analysis').", nullable = true),
            "workedExampleProblem" to Schema.string(description = "Realistic, discipline-authentic problem, scenario, proof statement, code input, case, or excerpt to analyze. Leave empty if an applied example genuinely does not fit.", nullable = true),
            "workedExampleSteps" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Short action heading for this step"),
                        "explanation" to Schema.string(description = "Concise 1-2 sentence explanation of this reasoning step."),
                        "equationsLatex" to Schema.array(
                            items = Schema.string(description = "Pure LaTeX equation or expression without surrounding $$ delimiters. Leave empty for qualitative/non-mathematical steps."),
                            description = "0 to 3 centered display equations for this step (empty list is encouraged when qualitative)"
                        )
                    )
                ),
                description = "0 to 5 crisp, sequential walkthrough steps"
            ),
            "workedExampleFinalAnswer" to Schema.string(description = "Final quantitative result in LaTeX without $$ delimiters, or empty string if qualitative/analytical.", nullable = true),
            "workedExampleConclusion" to Schema.string(description = "Crisp 1-sentence concluding takeaway interpreting the example result.", nullable = true),
            "workedExampleSolution" to Schema.string(description = "Optional markdown summary of the walkthrough if workedExampleSteps is empty.", nullable = true),
            "quickTakeaways" to Schema.array(
                items = Schema.string(description = "High-yield memory bullet (1 short sentence)"),
                description = "2 to 3 crisp exam-ready takeaways (do not duplicate a TAKEAWAYS section if already included in sections)."
            ),
            "quickCheckQuestion" to Schema.string(description = "One focused conceptual check question testing real understanding of this lesson."),
            "quickCheckChoices" to Schema.array(
                items = Schema.string(description = "Concise answer option"),
                description = "Exactly 4 distinct multiple-choice options"
            ),
            "correctChoiceIndex" to Schema.integer(description = "0-based index (0 to 3) of the single correct option in quickCheckChoices"),
            "quickCheckExplanation" to Schema.string(description = "1-2 sentence explanation of why the correct option holds and why distractors fail.")
        ),
        optionalProperties = listOf(
            "prerequisites",
            "exampleLabel",
            "workedExampleProblem",
            "workedExampleSteps",
            "workedExampleFinalAnswer",
            "workedExampleConclusion",
            "workedExampleSolution",
            "quickTakeaways"
        )
    )

    private val unitFlashcardsSchema = Schema.obj(
        properties = mapOf(
            "flashcards" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "skillName" to Schema.string(description = "Exact skill name from this module that the card tests"),
                        "cardType" to Schema.string(description = "Discipline-appropriate recall category chosen dynamically for this card (e.g., 'Core Concept', 'Equation Recall', 'Mechanism', 'Case Application', 'Assumption & Edge Case', 'Term & Distinction', 'Argument Analysis')"),
                        "frontPrompt" to Schema.string(description = "Sharp active-recall prompt or question for the front of the card (1-3 sentences max, no answer spoilers). Use standard LaTeX ($...$ inline) only when relevant."),
                        "hint" to Schema.string(description = "Brief 1-sentence retrieval cue that nudges memory without giving away the answer."),
                        "backAnswer" to Schema.string(description = "Clear, concise, authoritative answer for the back of the card (1-4 sentences). Use standard LaTeX where helpful."),
                        "formulaNote" to Schema.string(description = "Optional supporting equation, key distinction, or constraint note, or empty string if not applicable.", nullable = true)
                    ),
                    optionalProperties = listOf("formulaNote")
                ),
                description = "Focused active-recall flashcards covering all skills in the unit"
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

    private val primaryKnowledgeModel by lazy { createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, knowledgeSchema, maxTokens = 8192) }
    private val fallbackKnowledgeModel by lazy { createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, knowledgeSchema, maxTokens = 8192) }

    private val primaryCheckWorkModel by lazy { createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, checkWorkPlanSchema, maxTokens = 8192) }
    private val fallbackCheckWorkModel by lazy { createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, checkWorkPlanSchema, maxTokens = 8192) }

    private val primarySimilarModel by lazy { createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, similarProblemSchema) }
    private val fallbackSimilarModel by lazy { createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, similarProblemSchema) }

    private val primaryDrillModel by lazy { createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, drillQuestionSchema, maxTokens = 4096) }
    private val fallbackDrillModel by lazy { createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, drillQuestionSchema, maxTokens = 4096) }

    private val primaryDrillEvalModel by lazy { createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, drillEvaluationSchema) }
    private val fallbackDrillEvalModel by lazy { createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, drillEvaluationSchema) }

    private val primaryCourseOutlineModel by lazy { createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, courseOutlineSchema, maxTokens = 8192) }
    private val fallbackCourseOutlineModel by lazy { createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, courseOutlineSchema, maxTokens = 8192) }

    private val primarySkillLessonModel by lazy { createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, skillLessonSchema, maxTokens = 8192) }
    private val fallbackSkillLessonModel by lazy { createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, skillLessonSchema, maxTokens = 8192) }

    private val primaryUnitFlashcardsModel by lazy { createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, unitFlashcardsSchema, maxTokens = 8192) }
    private val fallbackUnitFlashcardsModel by lazy { createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, unitFlashcardsSchema, maxTokens = 8192) }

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
                        "Transcribe the problem statement (questions, equations, numbers, units) faithfully in extractedText, using standard LaTeX ($...$ / $$...$$) for fractions, roots, vectors, integrals, or matrices. " +
                        "If handwritten or typed student working/calculations/attempt appear alongside or below the problem, transcribe them separately in studentAttemptText WITHOUT fixing any student errors. " +
                        "NEVER invent missing values or silently guess illegible text. If any portion is blurry or cropped, mark confidence LOW or MEDIUM and list ambiguities."
                )
            }
            val rawJson = runWithFallback(primaryOcrModel, fallbackOcrModel) { model ->
                streamJson(model, prompt)
            }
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
                    message = "Vision OCR extracted problem ($confidence confidence). Please confirm or edit any mathematical notation below before starting.",
                    detectedMissingOrAmbiguous = ambiguities,
                    detectedDiscipline = detectedDiscipline,
                    detectedStudentAttempt = detectedAttempt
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
                Decompose the following university problem into sequential Socratic steps matching its genuine conceptual and mathematical complexity (concise steps for a direct single-concept question, or as many granular steps as needed for multi-part derivations, circuits, or multi-stage proofs) without artificial step limits.
                RULES:
                - NEVER reveal the complete solution upfront.
                - Step 1 must ask the student to define/identify the givens, variables, or governing conditions cleanly.
                - Each step should read cleanly like a concise textbook step prompt (2-3 sentences max) and include 4 progressive hint levels + fullExplanation.
                - Format math cleanly using standard LaTeX: keep simple inline terms concise (${'$'}F_1${'$'}, ${'$'}x^2${'$'}, \theta = 120^\circ), and put multi-part fractions (\frac), radicals (\sqrt), vectors (\vec), integrals (\int), or matrices inside $$...$$ display blocks when helpful.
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
            val json = parseAiJsonObject(rawJson)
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

        val prompt = content {
            text(
                """
                You are Cogniva AI in "Check My Work" Socratic mode for university students.
                1. Decompose the problem dynamically into sequential Socratic steps matching its genuine mathematical stages (as few or as many steps as the problem naturally requires, with no artificial step cap).
                2. Carefully inspect the student's submitted working line by line against those steps.
                3. Set preCompletedStepCount to the exact count of consecutive initial steps (starting from Step 1, value from 0 up to steps.size) that the student ALREADY completed accurately without error.
                   - If Step 1 has an error, preCompletedStepCount = 0.
                   - If Step 1 is valid and Step 2 contains an error or is incomplete, preCompletedStepCount = 1.
                   - Only set preCompletedStepCount = steps.size if every single step is completely solved and mathematically sound.
                4. Write workDiagnosticSummary:
                   - Specifically credit what the student did right in their attempt (mentioning their actual terms/values).
                   - If a mistake or gap exists, pinpoint the EXACT step/line where reasoning drifted and ask ONE focused Socratic question to guide them past it WITHOUT giving away the final numerical answer.
                   - If everything is already sound, congratulate them concisely on completing the reasoning cleanly and invite them to finalize verification.
                5. Set diagnosedMisconception if a conceptual or sign/algebraic slip occurred, or empty string if none.
                6. Format math cleanly using standard LaTeX: keep inline terms concise (${'$'}F_1${'$'}, ${'$'}x^2${'$'}, \theta = 120^\circ) and use $$...$$ display blocks for key fractions, roots, vectors, or multi-step equations.
                Selected discipline hint: ${selectedDiscipline?.label ?: "Auto-detect"}.
                $kcContext

                Problem:
                $problemText

                Student's Attempt / Working:
                $attemptSection
                """.trimIndent()
            )
        }

        return try {
            val rawJson = runWithFallback(primaryCheckWorkModel, fallbackCheckWorkModel) { model ->
                streamJson(model, prompt)
            }
            val json = parseAiJsonObject(rawJson)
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
            }.ifEmpty { throw IllegalStateException("Empty steps returned") }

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
            Log.e(TAG, "Failed to run Check My Work analysis via Gemini", e)
            val errMsg = e.localizedMessage ?: "Live Gemini work check failed"
            GuidedProblemPlan(
                title = "Work Check Error",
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
                        promptQuestion = "Live Gemini work check failed ($errMsg). Please check network/App Check status or retry.",
                        expectedKeywords = "",
                        expectedPrinciple = "Error recovery",
                        operationSummary = "AI error surfaced transparently",
                        hintLevel1 = "Retry submitting or check connectivity.",
                        hintLevel2 = "Live Gemini work check returned an error: $errMsg",
                        hintLevel3 = "No diagnostic was fabricated.",
                        hintLevel4 = "Please try submitting again.",
                        fullExplanation = errMsg,
                        knowledgeComponentId = matchedKnowledge?.id,
                        verificationStatus = VerificationStatus.FAILED
                    )
                ),
                aiStatus = VerificationStatus.FAILED,
                isIllustrativeGuidance = false,
                capabilityNotice = "Gemini AI request failed: $errMsg",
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

        val prompt = content {
            text(
                """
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
            )
        }

        return try {
            val rawJson = runWithFallback(primarySimilarModel, fallbackSimilarModel) { model ->
                streamJson(model, prompt)
            }
            val json = parseAiJsonObject(rawJson)
            val generatedText = json.optString("problemText", "").trim()
            if (generatedText.isBlank()) {
                return SimilarProblemResult(
                    success = false,
                    status = VerificationStatus.FAILED,
                    errorMessage = "Gemini returned an empty practice problem."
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
            SimilarProblemResult(
                success = false,
                status = VerificationStatus.FAILED,
                errorMessage = e.localizedMessage ?: "Failed to generate transfer practice problem."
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

        val prompt = content {
            text(
                """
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
            )
        }

        return try {
            val rawJson = runWithFallback(primaryDrillModel, fallbackDrillModel) { model ->
                streamJson(model, prompt)
            }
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
            Log.e(TAG, "Failed to generate drill question via Gemini", e)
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
                questionPrompt = "Gemini AI Logic was temporarily unable to generate this drill: ${e.localizedMessage ?: "Network or quota limit"}. Please retry or select another topic.",
                options = emptyList(),
                correctOptionId = null,
                expectedExplanationKeywords = "",
                underlyingPrinciple = "",
                fullExplanation = "",
                verificationStatus = VerificationStatus.FAILED,
                errorMessage = e.localizedMessage ?: "Drill generation failed."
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

        val prompt = content {
            text(
                """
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
            )
        }

        return try {
            val rawJson = runWithFallback(primaryDrillEvalModel, fallbackDrillEvalModel) { model ->
                streamJson(model, prompt)
            }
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
            Log.e(TAG, "Failed to evaluate drill answer via Gemini", e)
            val fallbackCorrect = selectedOpt?.isCorrect ?: false
            DrillEvaluationResult(
                isCorrect = fallbackCorrect,
                feedbackText = if (fallbackCorrect) {
                    "Your choice was correct! (${drill.underlyingPrinciple})"
                } else {
                    "Evaluation notice: Gemini AI was temporarily unavailable. Check the underlying principle: ${drill.underlyingPrinciple}."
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
                - If shouldAdvanceStep is true, affirm specifically what the student reasoned well in 1-2 concise sentences. Do NOT include any question mark, follow-up question, or transition phrase into the next step (e.g. never write "Now, ..." or "Next, ..."), because the app immediately displays the next step's own card and question.
                - Use standard LaTeX ($...$ inline, $$...$$ for complex equations/fractions/vectors) cleanly when writing formulas.
                """.trimIndent()
            )
        }

        return try {
            val rawJson = runWithFallback(primaryEvalModel, fallbackEvalModel) { model ->
                streamJson(model, prompt)
            }
            val json = parseAiJsonObject(rawJson)
            val clsName = json.optString("classification", "UNCLEAR")
            val classification = ResponseClassification.entries.firstOrNull { it.name == clsName }
                ?: ResponseClassification.UNCLEAR
            val rawFeedback = json.getString("feedbackText")
            val misconception = json.optString("diagnosedMisconception", "").takeIf { it.isNotBlank() && it != "null" }
            val advance = json.optBoolean("shouldAdvanceStep", false)
            val feedback = if (advance) {
                TutoringFlowSupport.stripTrailingQuestionWhenAdvancing(rawFeedback)
            } else {
                rawFeedback
            }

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
                1. A concise, intuitive explanation of WHY this specific operation is valid and helpful here (without jumping ahead or solving the rest of the problem). Use standard LaTeX ($...$ inline, $$...$$ for key equations).
                2. One short comprehension check question to verify understanding before returning to the paused step.
                """.trimIndent()
            )
        }

        return try {
            val rawJson = runWithFallback(primaryClarifyModel, fallbackClarifyModel) { model ->
                streamJson(model, prompt)
            }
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
                - Format any formulas cleanly with standard LaTeX ($...$ inline and $$...$$ for display equations).
                """.trimIndent()
            )
        }

        return try {
            val rawJson = runWithFallback(primaryCheckEvalModel, fallbackCheckEvalModel) { model ->
                streamJson(model, prompt)
            }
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

                Write ONE concise, problem-specific final verification question asking the student to explain in their own words why this method worked for their exact problem or what would change if a key quantity/assumption shifted. Do NOT give generic boilerplate or mention internal stage numbers. Format any math cleanly with standard LaTeX ($...$ inline and $$...$$ for display equations).
                """.trimIndent()
            )
        }

        return try {
            val rawJson = runWithFallback(primaryIndepPromptModel, fallbackIndepPromptModel) { model ->
                streamJson(model, prompt)
            }
            val json = parseAiJsonObject(rawJson)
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
            )
        }

        return try {
            val rawJson = runWithFallback(primaryCheckEvalModel, fallbackCheckEvalModel) { model ->
                streamJson(model, prompt)
            }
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
                - Format math cleanly with standard LaTeX (${'$'}F_1${'$'}, ${'$'}x^2${'$'}, \frac{a}{b}, \theta = 120^\circ inside $...$).
                - Do NOT label which option is correct. Randomize position.
                """.trimIndent()
            )
        }

        return try {
            val rawJson = runWithFallback(primaryChoicesModel, fallbackChoicesModel) { model ->
                streamJson(model, prompt)
            }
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

    override suspend fun extractKnowledgeFromSession(
        problemText: String,
        discipline: Discipline,
        topic: String,
        steps: List<ProblemStepEntity>
    ): SynthesizedKnowledgeResult {
        val stepsSummary = steps.joinToString("\n") {
            "- ${it.title}: ${it.expectedPrinciple} (${it.operationSummary})"
        }
        val prompt = content {
            text(
                """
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
            )
        }
        return synthesizeKnowledge(prompt, discipline)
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

        val prompt = content {
            if (bitmap != null) {
                image(bitmap)
            }
            text(
                """
                Extract ONE clean, structured university study concept (Knowledge Component) strictly from the student's lecture note/source provided below.
                Source Label: $sourceLabel
                Preferred Discipline: ${selectedDiscipline?.label ?: "Auto-detect"}
                Note Content:
                ${noteText.ifBlank { "(Extract directly from the attached image.)" }}

                RULES:
                - Faithfully reflect definitions, formulas, and conditions present in the provided notes without inventing external textbook page numbers.
                - Use standard LaTeX ($...$ inline and $$...$$ for structural formulas/reactions like \frac, \sqrt, \int, \ce{}).
                """.trimIndent()
            )
        }
        return synthesizeKnowledge(prompt, selectedDiscipline ?: Discipline.MATHEMATICS)
    }

    private suspend fun synthesizeKnowledge(
        prompt: com.google.firebase.ai.type.Content,
        fallbackDiscipline: Discipline
    ): SynthesizedKnowledgeResult {
        return try {
            val rawJson = runWithFallback(primaryKnowledgeModel, fallbackKnowledgeModel) { model ->
                streamJson(model, prompt)
            }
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
                    errorMessage = "Gemini could not isolate a complete concept and definition from this input."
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
            SynthesizedKnowledgeResult(
                success = false,
                status = VerificationStatus.FAILED,
                errorMessage = e.localizedMessage ?: "Knowledge extraction failed."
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
            append("   - Derive the natural university-level sequence of units warranted by the subject (no arbitrary 3-unit or 4-unit cap).\n")
            append("   - Set detectedTopicCount equal to the number of derived units.\n\n")
            append("STUDY DEPTH SETTING (controls skill detail per topic, NEVER drops topics):\n")
            append("${depth.promptGuideline}\n\n")
            append("PEDAGOGICAL & FORMATTING RULES:\n")
            append("- Title: Crisp, official academic course title (preserve course code if present, e.g. 'GET 209: Engineering Mathematics').\n")
            append("- Skills: Start each skillName with an active Bloom's verb ('Define', 'Calculate', 'Derive', 'Apply', 'Analyze', 'Evaluate', 'Distinguish').\n")
            append("- Conciseness: Keep each description to 1 crisp sentence (12–20 words max) so outlines with 10+ units never truncate.\n")
            append("- Math formatting: Use clean LaTeX (\$...\$) for formulas.\n")
            append("- Zero fabrication: Never invent topics not supported by the source/subject, and report uncertainties honestly in sourceNotes.")
        }

        val promptContent = content {
            attachedBitmaps.forEach { bitmap ->
                image(bitmap)
            }
            text(promptText)
        }

        val rawJson = try {
            runWithFallback(primaryCourseOutlineModel, fallbackCourseOutlineModel) { model ->
                streamJson(model, promptContent)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Course curriculum generation timed out", e)
            return@withContext CourseOutlinePlan(
                courseTitle = sourceText.ifBlank { attachmentInfo?.displayName ?: "Course Outline" }.take(80),
                detectedDiscipline = selectedDiscipline ?: Discipline.MATHEMATICS,
                totalUnits = 0,
                totalSkills = 0,
                units = emptyList(),
                aiStatus = VerificationStatus.FAILED,
                depth = depth,
                errorMessage = "Live AI curriculum generation timed out. Please check your connection and try again."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Course curriculum generation failed", e)
            return@withContext CourseOutlinePlan(
                courseTitle = sourceText.ifBlank { attachmentInfo?.displayName ?: "Course Outline" }.take(80),
                detectedDiscipline = selectedDiscipline ?: Discipline.MATHEMATICS,
                totalUnits = 0,
                totalSkills = 0,
                units = emptyList(),
                aiStatus = VerificationStatus.FAILED,
                depth = depth,
                errorMessage = e.localizedMessage ?: "Live AI curriculum generation failed."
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
            var skillCount = 0

            for (u in 0 until unitsArray.length()) {
                val uObj = unitsArray.optJSONObject(u) ?: continue
                val unitTitle = uObj.optString("unitTitle", "Unit ${u + 1}").ifBlank { "Unit ${u + 1}" }
                val skillsArray = uObj.optJSONArray("skills") ?: JSONArray()
                val unitSkills = mutableListOf<CourseCurriculumSkill>()

                for (s in 0 until skillsArray.length()) {
                    val sObj = skillsArray.optJSONObject(s) ?: continue
                    val skillName = sObj.optString("skillName", "").trim()
                    if (skillName.isNotBlank()) {
                        skillCount++
                        unitSkills.add(
                            CourseCurriculumSkill(
                                id = "skill_${u + 1}_${s + 1}_${System.currentTimeMillis()}_$skillCount",
                                name = skillName,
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
                            id = "unit_${u + 1}_${System.currentTimeMillis()}",
                            unitNumber = u + 1,
                            title = unitTitle,
                            skills = unitSkills
                        )
                    )
                }
            }

            val detectedTopicCount = json.optInt("detectedTopicCount", parsedUnits.size).coerceAtLeast(parsedUnits.size)

            if (parsedUnits.isEmpty()) {
                CourseOutlinePlan(
                    courseTitle = title,
                    detectedDiscipline = disc,
                    totalUnits = 0,
                    totalSkills = 0,
                    units = emptyList(),
                    aiStatus = VerificationStatus.FAILED,
                    coverageMode = coverageMode,
                    detectedTopicCount = 0,
                    depth = depth,
                    sourceNotes = combinedNotes,
                    errorMessage = "Gemini was unable to extract valid units and skills from the provided input."
                )
            } else {
                val finalNotes = combinedNotes.toMutableList()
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
                    sourceNotes = finalNotes
                )
            }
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
        val prompt = content {
            text(
                """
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
                4. Formatting inside `body`: Use short paragraphs (1–3 sentences), spaced bullet lists, and clean `###` subheadings where helpful. Use standard LaTeX (`${'$'}...${'$'}` inline, `$$...$$` display, double-escaped backslashes inside JSON) ONLY when math/chemistry/symbolic notation belongs. Never dump unbroken walls of text.
                5. Applied Example (`exampleLabel`, `workedExampleProblem`, `workedExampleSteps`, `workedExampleFinalAnswer`, `workedExampleConclusion`):
                   - Give `exampleLabel` an authentic title matching ${discipline.label} and this skill (e.g. "Derivation & Proof", "Worked Engineering Problem", "Reaction Mechanism", "Algorithm Trace", "Biological Case", "Market Case Study", "Primary Source Analysis").
                   - Break the walkthrough into 2 to 5 crisp `workedExampleSteps`. Keep each `explanation` to 1–2 short sentences. Put display LaTeX inside `equationsLatex` (empty list for qualitative/analytical steps).
                   - Only populate `workedExampleFinalAnswer` when there is a crisp final expression/value; leave empty for essays, analyses, or qualitative explanations.
                   - If an applied example genuinely does not fit the skill, leave `workedExampleProblem` and `workedExampleSteps` empty rather than forcing one.
                6. `quickTakeaways`: 2–3 crisp exam-ready memory points (leave empty if you already included a `TAKEAWAYS` section in `sections`).
                7. `quickCheckQuestion` / `quickCheckChoices` (4 distinct options) / `correctChoiceIndex` / `quickCheckExplanation`: One focused conceptual check testing real comprehension of this specific lesson.
                8. Never invent missing syllabus content, textbook citations, or unverified facts.
                """.trimIndent()
            )
        }

        try {
            val rawJson = runWithFallback(primarySkillLessonModel, fallbackSkillLessonModel) { model ->
                streamJson(model, prompt)
            }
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
                    IllegalStateException("Gemini returned an incomplete lesson with no sections for \"$skillName\". Please retry.")
                )
            }

            val exampleLabel = json.optString("exampleLabel", "").trim()
                .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                .orEmpty()
            val workedExampleProblem = json.optString("workedExampleProblem", "").trim()
                .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                .orEmpty()
            val rawWorkedExampleSolution = json.optString("workedExampleSolution", "").trim()
                .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                .orEmpty()
            val workedExampleFinalAnswer = json.optString("workedExampleFinalAnswer", "").trim()
                .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            val workedExampleConclusion = json.optString("workedExampleConclusion", "").trim()
                .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }

            val stepsArr = json.optJSONArray("workedExampleSteps") ?: JSONArray()
            val parsedWorkedSteps = mutableListOf<WorkedSolutionStep>()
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
                    parsedWorkedSteps.add(
                        WorkedSolutionStep(
                            stepNumber = parsedWorkedSteps.size + 1,
                            title = title,
                            explanation = explanation,
                            equationsLatex = eqList
                        )
                    )
                }
            }

            val formattedWorkedSolution = if (parsedWorkedSteps.isNotEmpty()) {
                buildString {
                    parsedWorkedSteps.forEachIndexed { idx, step ->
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
                    workedExampleFinalAnswer?.let { ans ->
                        val cleanAns = ans.removePrefix("$$").removeSuffix("$$").removePrefix("$").removeSuffix("$").trim()
                        append("\n\nFinal Answer:\n$$")
                        append(cleanAns)
                        append("$$")
                    }
                    workedExampleConclusion?.let { conc ->
                        append("\n\n")
                        append(conc)
                    }
                }
            } else {
                rawWorkedExampleSolution
            }

            val takeawaysArr = json.optJSONArray("quickTakeaways") ?: JSONArray()
            val quickTakeaways = (0 until takeawaysArr.length())
                .map { idx -> takeawaysArr.optString(idx, "").trim() }
                .filter { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                .take(4)

            val quickCheckQuestion = json.optString("quickCheckQuestion", "").trim()
            val quickCheckExplanation = json.optString("quickCheckExplanation", "").trim()

            val choicesArr = json.optJSONArray("quickCheckChoices") ?: JSONArray()
            val choices = (0 until choicesArr.length())
                .map { idx -> choicesArr.optString(idx, "").trim() }
                .filter { it.isNotEmpty() }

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
                add(workedExampleProblem)
                add(formattedWorkedSolution)
                quickTakeaways.forEach { add(it) }
            }.sumOf { it.split(Regex("""\s+""")).count { w -> w.isNotBlank() } }
            val readMinutes = ((wordCount + 149) / 150).coerceIn(2, 12)
            val safeCorrectIndex = if (choices.isNotEmpty()) {
                json.optInt("correctChoiceIndex", 0).coerceIn(0, choices.lastIndex)
            } else {
                0
            }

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
                    quickTakeaways = quickTakeaways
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
            val response = runWithFallback(primaryUnitFlashcardsModel, fallbackUnitFlashcardsModel) { model ->
                model.generateContent(prompt)
            }
            val rawJson = response.text?.trim().orEmpty()
            if (rawJson.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("Gemini returned an empty flashcard deck response. Please retry.")
                )
            }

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
                    IllegalStateException("Gemini could not produce valid flashcards for Unit $unitNumber. Please retry.")
                )
            }

            Result.success(parsedCards)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Unit flashcard generation failed for Unit $unitNumber: $unitTitle", e)
            Result.failure(
                IllegalStateException(
                    e.localizedMessage ?: "Live flashcard generation failed. Under ZeroMock policy, mock flashcards are not fabricated.",
                    e
                )
            )
        }
    }

    private fun createLessonChatModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = content { text(systemPrompt) },
        generationConfig = generationConfig {
            maxOutputTokens = 2048
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    override fun streamLessonChatReply(
        courseTitle: String,
        unitTitle: String,
        skillName: String,
        discipline: Discipline,
        lesson: CourseSkillLesson,
        history: List<LessonChatMessage>,
        userMessage: String
    ): Flow<String> = flow {
        val systemPrompt = buildString {
            append("You are an encouraging, clear university tutor answering a student's follow-up questions about the exact lesson they are currently reading.\n")
            append("Course: $courseTitle\n")
            append("Unit: $unitTitle\n")
            append("Discipline: ${discipline.label}\n")
            append("Current Lesson: $skillName\n\n")
            append("--- LESSON CONTEXT ---\n")
            val hook = lesson.whyItMatters.ifBlank { lesson.summaryOverview }
            if (hook.isNotBlank()) append("Why It Matters: $hook\n")
            if (lesson.prerequisites.isNotEmpty()) {
                append("Prerequisites: ${lesson.prerequisites.joinToString(", ")}\n")
            }
            val dynamicSections = lesson.resolvedSections()
            val perSectionCap = if (dynamicSections.isNotEmpty()) (5600 / dynamicSections.size).coerceIn(700, 2200) else 2000
            dynamicSections.forEach { sec ->
                append("\n[${sec.title}]\n${sec.body.take(perSectionCap)}\n")
            }
            if (lesson.workedExampleProblem.isNotBlank()) {
                val exTitle = lesson.exampleLabel.ifBlank { "Example" }
                append("\n[$exTitle]\n${lesson.workedExampleProblem.take(800)}\n")
                if (lesson.workedExampleConclusion != null) {
                    append("Conclusion: ${lesson.workedExampleConclusion}\n")
                }
            }
            if (lesson.quickTakeaways.isNotEmpty()) {
                append("\n[Quick Takeaways]\n")
                lesson.quickTakeaways.forEach { append("- $it\n") }
            }
            append("--- END LESSON CONTEXT ---\n\n")
            append("TEACHING RULES:\n")
            append("1. Answer the student's question directly and conversationally—do NOT force a rigid Step 1 / Step 2 solver flow.\n")
            append("2. Adapt your style naturally to ${discipline.label}; ground explanations accurately in the lesson context above and never invent citations or quote missing sections.\n")
            append("3. Use standard LaTeX (\$...\$ inline, \$\$...\$\$ display) only when mathematical/symbolic notation belongs.\n")
            append("4. Use short paragraphs, crisp bullet points, and clear subheadings when helpful. Keep responses focused and digestible.")
        }

        val sanitizedHistory = history
            .filter { !it.isError && !it.isStreaming && it.text.isNotBlank() && (it.role == "user" || it.role == "model") }
            .dropWhile { it.role != "user" }
            .map { msg -> content(msg.role) { text(msg.text) } }

        val primary = createLessonChatModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemPrompt)
        val fallback = createLessonChatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemPrompt)

        var emittedAny = false
        try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                val chat = primary.startChat(history = sanitizedHistory)
                chat.sendMessageStream(userMessage).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        emittedAny = true
                        emit(delta)
                    }
                }
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (emittedAny) throw e
            Log.w(TAG, "Primary lesson chat timed out before emitting; falling back to $FALLBACK_MODEL", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val chat = fallback.startChat(history = sanitizedHistory)
                chat.sendMessageStream(userMessage).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        emittedAny = true
                        emit(delta)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (emittedAny || !isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary lesson chat hit transient error; falling back to $FALLBACK_MODEL", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val chat = fallback.startChat(history = sanitizedHistory)
                chat.sendMessageStream(userMessage).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        emittedAny = true
                        emit(delta)
                    }
                }
            }
        }

        if (!emittedAny) {
            throw IllegalStateException("Live Gemini tutor returned an empty reply. Please try again.")
        }
    }.flowOn(Dispatchers.IO)
}
