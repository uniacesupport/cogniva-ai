package com.example.domain.ai

internal object AiGatewaySchemas {

    val ocrSchema = AiSchemaField.ObjectField(
        properties = mapOf(
            "isReadable" to AiSchemaField.BoolField(description = "True if the academic text/equations are legible enough to read reliably"),
            "extractedText" to AiSchemaField.StringField(description = "Exact transcribed academic question, equations, numbers, and units"),
            "studentAttemptText" to AiSchemaField.StringField(
                description = "If handwritten or typed student solution steps appear in the image alongside the problem, transcribe them faithfully; otherwise empty string",
                nullable = true
            ),
            "confidence" to AiSchemaField.EnumField(listOf("HIGH", "MEDIUM", "LOW"), description = "Legibility confidence"),
            "detectedSubject" to AiSchemaField.StringField(description = "Academic discipline name"),
            "ambiguitiesOrMissing" to AiSchemaField.StringField(description = "Any illegible parts, cropped diagrams, or missing units/values")
        ),
        optionalProperties = listOf("studentAttemptText")
    )

    private val stepObjectField = AiSchemaField.ObjectField(
        properties = mapOf(
            "title" to AiSchemaField.StringField(description = "Short Socratic stage title"),
            "stepRole" to AiSchemaField.EnumField(
                listOf("IDENTIFY", "CONVERT", "SETUP", "SUBSTITUTE", "CALCULATE", "DERIVE", "ANALYZE", "VERIFY"),
                description = "Dynamic instructional role of this step"
            ),
            "objective" to AiSchemaField.StringField(description = "1 concise sentence explaining what this step accomplishes without spoiling the answer"),
            "promptQuestion" to AiSchemaField.StringField(description = "Single Socratic question asking the student to think before revealing next step"),
            "expectedKeywords" to AiSchemaField.StringField(description = "Comma-separated key concepts or tokens expected in sound student reasoning"),
            "expectedPrinciple" to AiSchemaField.StringField(description = "Underlying theorem, law, or algebraic principle for this step"),
            "operationSummary" to AiSchemaField.StringField(description = "Short summary of the operation for Why-did-we-do-that context"),
            "validityRationale" to AiSchemaField.StringField(description = "How this step is performed and why it is mathematically/physically valid (hidden until hinted or revealed)"),
            "prerequisiteStepIndices" to AiSchemaField.ArrayField(
                items = AiSchemaField.IntField(description = "0-based index of an earlier step strictly less than this step's index"),
                description = "Earlier step indices whose outputs feed directly into this step"
            ),
            "requiredOutputSummary" to AiSchemaField.StringField(description = "Exact output, quantity, unit, or equation produced by this step for downstream steps"),
            "keyFormulaLatex" to AiSchemaField.StringField(
                description = "Core pure LaTeX equation or result for this step without surrounding $ or $$ delimiters, or empty string if qualitative",
                nullable = true
            ),
            "hintLevel1" to AiSchemaField.StringField(description = "Hint 1: Point toward the relevant concept"),
            "hintLevel2" to AiSchemaField.StringField(description = "Hint 2: Suggest appropriate principle or formula"),
            "hintLevel3" to AiSchemaField.StringField(description = "Hint 3: Explain how principle applies to current problem"),
            "hintLevel4" to AiSchemaField.StringField(description = "Hint 4: Demonstrate immediate next operation without finishing problem"),
            "fullExplanation" to AiSchemaField.StringField(description = "Accessible full step explanation if explicitly requested")
        ),
        optionalProperties = listOf("keyFormulaLatex", "prerequisiteStepIndices")
    )

    val planSchema = AiSchemaField.ObjectField(
        properties = mapOf(
            "title" to AiSchemaField.StringField(description = "Concise problem title"),
            "discipline" to AiSchemaField.StringField(description = "Academic discipline"),
            "topic" to AiSchemaField.StringField(description = "Topic name"),
            "subtopic" to AiSchemaField.StringField(description = "Subtopic name"),
            "givenSummary" to AiSchemaField.StringField(description = "Given quantities, constraints, and equations"),
            "requiredSummary" to AiSchemaField.StringField(description = "Target unknown or proof objective"),
            "missingInfoNotes" to AiSchemaField.StringField(description = "Missing information or assumptions to verify"),
            "steps" to AiSchemaField.ArrayField(
                items = stepObjectField,
                description = "Sequential logically connected Socratic steps tailored dynamically to the problem's real complexity and sub-parts; never dump the complete solution upfront"
            )
        )
    )

    val evaluationSchema = AiSchemaField.ObjectField(
        properties = mapOf(
            "classification" to AiSchemaField.EnumField(
                listOf("CORRECT", "PARTIALLY_CORRECT", "INCORRECT", "UNCLEAR", "NO_MEANINGFUL_ATTEMPT"),
                description = "Classification of student reasoning"
            ),
            "feedbackText" to AiSchemaField.StringField(description = "Compassionate, rigorous Socratic response diagnosing any misconception without spoiling the full solution. When shouldAdvanceStep is true, write ONLY 1-2 affirming sentences with NO question and NO preview of the next step."),
            "diagnosedMisconception" to AiSchemaField.StringField(description = "Specific misconception name if incorrect, or empty string if none", nullable = true),
            "shouldAdvanceStep" to AiSchemaField.BoolField(description = "True only when student genuinely engaged and demonstrated sound reasoning for the current step"),
            "methodCorrect" to AiSchemaField.BoolField(description = "True if the student's chosen method, principle, or mathematical shortcut is valid", nullable = true),
            "calculationCorrect" to AiSchemaField.BoolField(description = "True if any numerical arithmetic shown is accurate; null if no calculation was requested or provided yet", nullable = true),
            "unitCorrect" to AiSchemaField.BoolField(description = "True if units are correct or not applicable; false if wrong or missing when explicitly required", nullable = true),
            "missingInformation" to AiSchemaField.StringField(description = "Concise note of what is still missing if incomplete, or empty string if complete", nullable = true)
        ),
        optionalProperties = listOf(
            "diagnosedMisconception",
            "methodCorrect",
            "calculationCorrect",
            "unitCorrect",
            "missingInformation"
        )
    )

    val clarificationSchema = AiSchemaField.ObjectField(
        properties = mapOf(
            "explanationText" to AiSchemaField.StringField(description = "Focused explanation of why the current operation is mathematically or scientifically valid, using a brief example if helpful"),
            "comprehensionQuestion" to AiSchemaField.StringField(description = "One short comprehension check question before returning to the paused step")
        )
    )

    val stepDisputeSchema = AiSchemaField.ObjectField(
        properties = mapOf(
            "errorFound" to AiSchemaField.BoolField(description = "True ONLY if the original step actually contains a factual, algebraic, sign, unit, or conceptual error"),
            "verdictTitle" to AiSchemaField.StringField(description = "Short honest headline, e.g. 'Error Found & Corrected' or 'Step Verified Correct'"),
            "explanationText" to AiSchemaField.StringField(description = "Concise, rigorous line-by-line check directly addressing the student's concern"),
            "correctedExplanation" to AiSchemaField.StringField(description = "Updated full explanation if errorFound is true; otherwise empty string", nullable = true),
            "correctedFormulaLatex" to AiSchemaField.StringField(description = "Corrected pure LaTeX equation without $ delimiters if errorFound is true; otherwise empty string", nullable = true),
            "correctedOutputSummary" to AiSchemaField.StringField(description = "Corrected result summary with units if errorFound is true; otherwise empty string", nullable = true)
        )
    )

    val regenerateStepSchema = AiSchemaField.ObjectField(
        properties = mapOf(
            "fullExplanation" to AiSchemaField.StringField(description = "Fresh, clearer, concise 1-3 sentence explanation for this step"),
            "validityRationale" to AiSchemaField.StringField(description = "Clear 1-sentence reason why this operation is valid"),
            "keyFormulaLatex" to AiSchemaField.StringField(description = "Pure valid KaTeX equation without surrounding $ delimiters, or empty string if qualitative", nullable = true),
            "requiredOutputSummary" to AiSchemaField.StringField(description = "Clean final output summary with exact units for this step")
        )
    )

    val independentPromptSchema = AiSchemaField.ObjectField(
        properties = mapOf(
            "verificationPrompt" to AiSchemaField.StringField(description = "One problem-specific reflection/verification question asking the student to justify why the method worked for their exact problem or test a variation")
        )
    )

    val checkEvaluationSchema = AiSchemaField.ObjectField(
        properties = mapOf(
            "passed" to AiSchemaField.BoolField(description = "True only if the student demonstrated genuine conceptual understanding in their own words"),
            "feedbackText" to AiSchemaField.StringField(description = "Context-driven, encouraging response addressing the student's exact answer and asking a targeted follow-up if incomplete")
        )
    )

    val stepChoicesSchema = AiSchemaField.ObjectField(
        properties = mapOf(
            "promptCaption" to AiSchemaField.StringField(description = "Short 1-line instruction introducing the choices for this step"),
            "choices" to AiSchemaField.ArrayField(
                items = AiSchemaField.ObjectField(
                    properties = mapOf(
                        "label" to AiSchemaField.StringField(description = "Concise, self-contained student reasoning statement or algebraic expression")
                    )
                ),
                description = "3 to 4 distinct reasoning choices: 1 conceptually sound choice and 2 to 3 plausible misconceptions for this exact step"
            )
        )
    )

    val knowledgeSchema = AiSchemaField.ObjectField(
        properties = mapOf(
            "discipline" to AiSchemaField.StringField(description = "Academic discipline (e.g., Mathematics, Physics, Chemistry, Biology, Computer Science, Engineering, Economics & Management)"),
            "topic" to AiSchemaField.StringField(description = "Concise academic topic"),
            "subtopic" to AiSchemaField.StringField(description = "Specific subtopic"),
            "conceptName" to AiSchemaField.StringField(description = "Clear concept or theorem title"),
            "definition" to AiSchemaField.StringField(description = "Rigorous 1-2 sentence definition"),
            "conceptualExplanation" to AiSchemaField.StringField(description = "Intuitive explanation of why the concept holds"),
            "prerequisites" to AiSchemaField.StringField(description = "Comma-separated prerequisite concepts"),
            "formula" to AiSchemaField.StringField(description = "Key formula or governing principle, or N/A if purely conceptual"),
            "symbolDefinitions" to AiSchemaField.StringField(description = "Brief symbol legend"),
            "applicableConditions" to AiSchemaField.StringField(description = "Assumptions or domain restrictions required"),
            "problemSolvingTechniques" to AiSchemaField.StringField(description = "Concise numbered method steps"),
            "workedExample" to AiSchemaField.StringField(description = "Short concrete worked example based on the source material"),
            "commonMisconceptions" to AiSchemaField.StringField(description = "Typical pitfalls students make on this concept"),
            "keywords" to AiSchemaField.StringField(description = "Comma-separated lowercase keywords for concept matching"),
            "socraticQuestion" to AiSchemaField.StringField(description = "One guiding Socratic question to open practice on this concept"),
            "comprehensionQuestion" to AiSchemaField.StringField(description = "One short comprehension check question"),
            "comprehensionKeyConcept" to AiSchemaField.StringField(description = "Space-separated key concepts expected in a good answer")
        )
    )

    val checkWorkPlanSchema = AiSchemaField.ObjectField(
        properties = mapOf(
            "title" to AiSchemaField.StringField(description = "Concise problem title"),
            "discipline" to AiSchemaField.StringField(description = "Academic discipline"),
            "topic" to AiSchemaField.StringField(description = "Topic name"),
            "subtopic" to AiSchemaField.StringField(description = "Subtopic name"),
            "givenSummary" to AiSchemaField.StringField(description = "Given quantities, constraints, and equations"),
            "requiredSummary" to AiSchemaField.StringField(description = "Target unknown or proof objective"),
            "missingInfoNotes" to AiSchemaField.StringField(description = "Missing information or assumptions to verify"),
            "preCompletedStepCount" to AiSchemaField.IntField(description = "Exact number of consecutive initial steps (0 to steps.size) that the student already solved accurately without error"),
            "workDiagnosticSummary" to AiSchemaField.StringField(description = "Warm, specific line-by-line review noting valid work, pinpointing the first mistake or missing step without spoiling the full solution, and ending with a coaching question"),
            "diagnosedMisconception" to AiSchemaField.StringField(description = "Specific misconception identified in the student's work, or empty string if none", nullable = true),
            "steps" to AiSchemaField.ArrayField(
                items = stepObjectField,
                description = "Sequential logically connected Socratic steps matching the problem's real stages; never dump the complete solution upfront"
            )
        ),
        optionalProperties = listOf("diagnosedMisconception")
    )

    val similarProblemSchema = AiSchemaField.ObjectField(
        properties = mapOf(
            "problemText" to AiSchemaField.StringField(description = "Fresh, self-contained academic problem testing the same underlying concept/theorem with changed values or framing, without revealing hints or the answer"),
            "discipline" to AiSchemaField.StringField(description = "Academic discipline name"),
            "targetConceptName" to AiSchemaField.StringField(description = "Core concept/theorem being practiced"),
            "focusNote" to AiSchemaField.StringField(description = "Short 1-sentence note describing what shifted in this practice problem")
        )
    )

    val drillQuestionSchema = AiSchemaField.ObjectField(
        properties = mapOf(
            "title" to AiSchemaField.StringField(description = "Short, engaging drill challenge title"),
            "scenarioSnippet" to AiSchemaField.StringField(description = "1 to 3 lines of student working or problem context"),
            "questionPrompt" to AiSchemaField.StringField(description = "Clear, focused drill question asking the student to spot the error, evaluate a condition, or recall the principle"),
            "options" to AiSchemaField.ArrayField(
                items = AiSchemaField.ObjectField(
                    properties = mapOf(
                        "label" to AiSchemaField.StringField(description = "Choice label representing a diagnosis or answer"),
                        "isCorrect" to AiSchemaField.BoolField(description = "True if this choice represents sound conceptual understanding"),
                        "explanation" to AiSchemaField.StringField(description = "1-sentence explanation of why this choice is correct or flawed")
                    )
                ),
                description = "3 to 4 multiple-choice options with exactly 1 correct option"
            ),
            "expectedExplanationKeywords" to AiSchemaField.StringField(description = "Comma-separated key conceptual terms expected in a written answer"),
            "underlyingPrinciple" to AiSchemaField.StringField(description = "The governing theorem, rule, or boundary condition"),
            "fullExplanation" to AiSchemaField.StringField(description = "Complete explanation of the error or principle for post-drill review")
        )
    )

    val drillEvaluationSchema = AiSchemaField.ObjectField(
        properties = mapOf(
            "isCorrect" to AiSchemaField.BoolField(description = "True only if student correctly spotted the error / recalled the principle"),
            "feedbackText" to AiSchemaField.StringField(description = "Encouraging, rigorous Socratic feedback explaining what was right or where the reasoning fell short, citing the governing principle"),
            "diagnosedMisconception" to AiSchemaField.StringField(description = "Specific misconception name if incorrect, or empty string if none", nullable = true),
            "underlyingPrinciple" to AiSchemaField.StringField(description = "The underlying rule or theorem tested")
        ),
        optionalProperties = listOf("diagnosedMisconception")
    )

    val practiceQuizQuestionSchema = AiSchemaField.ObjectField(
        properties = mapOf(
            "conceptName" to AiSchemaField.StringField(description = "Specific concept or subtopic tested by this question"),
            "targetedMisconception" to AiSchemaField.StringField(description = "Misconception tested by distractors or prompt, empty string if general", nullable = true),
            "scenarioSnippet" to AiSchemaField.StringField(description = "Brief context, table, or problem setup in Markdown/LaTeX if helpful; empty string if standalone question"),
            "prompt" to AiSchemaField.StringField(description = "Clear university-level question prompt formatted with standard LaTeX ($...$ inline, $$...$$ display)"),
            "options" to AiSchemaField.ArrayField(
                items = AiSchemaField.ObjectField(
                    properties = mapOf(
                        "label" to AiSchemaField.StringField(description = "Distinct option text with LaTeX formatting if mathematical"),
                        "isCorrect" to AiSchemaField.BoolField(description = "True for the single mathematically/conceptually valid option"),
                        "explanation" to AiSchemaField.StringField(description = "Concise 1-sentence reason why this option is correct or reflects a specific misconception")
                    )
                ),
                description = "Exactly 4 distinct options for MULTIPLE_CHOICE, or an empty array for WRITTEN"
            ),
            "hint" to AiSchemaField.StringField(description = "Non-spoiling conceptual pointer guiding the student toward the governing principle without giving away the answer"),
            "rubricPrinciple" to AiSchemaField.StringField(description = "Core governing theorem, formula, condition, or principle required for full credit"),
            "explanation" to AiSchemaField.StringField(description = "Complete academic explanation reviewing the correct reasoning")
        ),
        optionalProperties = listOf("targetedMisconception")
    )

    val practiceQuizEvalSchema = AiSchemaField.ObjectField(
        properties = mapOf(
            "isCorrect" to AiSchemaField.BoolField(description = "True if the written response demonstrates accurate conceptual understanding and earns full credit"),
            "scoreFraction" to AiSchemaField.DoubleField(description = "Credit earned from 0.0 (incorrect) to 1.0 (fully correct)"),
            "feedbackText" to AiSchemaField.StringField(description = "Specific, constructive academic feedback explaining what was accurate, what was missing or flawed, and citing the governing principle"),
            "diagnosedMisconception" to AiSchemaField.StringField(description = "Specific misconception name if flawed, or empty string if none", nullable = true),
            "underlyingPrinciple" to AiSchemaField.StringField(description = "The core principle tested")
        ),
        optionalProperties = listOf("diagnosedMisconception")
    )

    val courseOutlineSchema = AiSchemaField.ObjectField(
        properties = mapOf(
            "courseTitle" to AiSchemaField.StringField(description = "Concise university course title or topic name, e.g. 'GET209: Engineering Mathematics'"),
            "discipline" to AiSchemaField.StringField(description = "Academic discipline (MATHEMATICS, PHYSICS, CHEMISTRY, BIOLOGY, ENGINEERING, COMPUTER_SCIENCE, GENERAL_SCIENCE)"),
            "coverageMode" to AiSchemaField.EnumField(
                values = listOf("PRESERVED_OUTLINE", "AUTO_SCOPED"),
                description = "PRESERVED_OUTLINE when source contains an explicit syllabus/outline; AUTO_SCOPED when only a course code or broad topic was supplied."
            ),
            "detectedTopicCount" to AiSchemaField.IntField(description = "Exact count of distinct topics found in outline, or derived unit count if AUTO_SCOPED."),
            "sourceNotes" to AiSchemaField.ArrayField(
                items = AiSchemaField.StringField(description = "Brief factual note about OCR ambiguity or wording normalization."),
                description = "Honest notes about unclear handwriting or typos. Empty if fully clear."
            ),
            "units" to AiSchemaField.ArrayField(
                items = AiSchemaField.ObjectField(
                    properties = mapOf(
                        "unitTitle" to AiSchemaField.StringField(description = "Academic unit or module title matching source topic order"),
                        "skills" to AiSchemaField.ArrayField(
                            items = AiSchemaField.ObjectField(
                                properties = mapOf(
                                    "skillName" to AiSchemaField.StringField(
                                        description = "Specific numbered syllabus subtopic title (4-8 words), e.g. '1.1 Definition of force and applied mechanics'. NEVER output a standalone verb like 'Define', 'Compare', 'Classify', or 'Distinguish'."
                                    ),
                                    "description" to AiSchemaField.StringField(description = "Crisp 1-sentence description (12-20 words max) of the concrete concept covered in this subtopic"),
                                    "formulaSnippet" to AiSchemaField.StringField(description = "Key formula in standard LaTeX if applicable ($...$), otherwise empty string", nullable = true)
                                ),
                                optionalProperties = listOf("formulaSnippet")
                            ),
                            description = "Sequential numbered subtopics under this unit (e.g. 1.1, 1.2, 1.3)"
                        )
                    )
                ),
                description = "Sequential modules/units preserving every topic from any uploaded or pasted outline"
            )
        ),
        optionalProperties = listOf("sourceNotes")
    )

    private val workedStepObjectField = AiSchemaField.ObjectField(
        properties = mapOf(
            "title" to AiSchemaField.StringField(description = "Short action or reasoning heading for this step."),
            "explanation" to AiSchemaField.StringField(description = "Concise 1-2 sentence reasoning, mechanism, trace, or derivation explanation."),
            "equationsLatex" to AiSchemaField.ArrayField(
                items = AiSchemaField.StringField(description = "Pure LaTeX equation or expression without surrounding $$ delimiters. Leave EMPTY for qualitative steps."),
                description = "0 to 3 centered display equations (empty list for qualitative steps)."
            )
        )
    )

    val lessonExampleObjectSchema = AiSchemaField.ObjectField(
        properties = mapOf(
            "exampleType" to AiSchemaField.EnumField(
                values = listOf(
                    "QUANTITATIVE_WALKTHROUGH",
                    "PROOF_DERIVATION",
                    "CODE_TRACE",
                    "MECHANISM_TRACE",
                    "CASE_ANALYSIS",
                    "EXPERIMENTAL_DESIGN",
                    "CLINICAL_CASE"
                ),
                description = "Discipline-appropriate format chosen dynamically for this topic."
            ),
            "typeLabel" to AiSchemaField.StringField(description = "Human-readable badge matching this discipline."),
            "title" to AiSchemaField.StringField(description = "Concise, descriptive title for this specific example."),
            "contextOrPrompt" to AiSchemaField.StringField(description = "Realistic problem statement, scenario, patient context, lab setup, code snippet, reaction prompt, or case brief."),
            "observations" to AiSchemaField.ArrayField(
                items = AiSchemaField.StringField(description = "Relevant observation, experimental reading, clinical finding, or constraint."),
                description = "0 to 5 key observations, givens, or findings."
            ),
            "steps" to AiSchemaField.ArrayField(
                items = workedStepObjectField,
                description = "2 to 5 crisp progressive reasoning, calculation, trace, or diagnostic steps."
            ),
            "finalAnswer" to AiSchemaField.StringField(description = "Crisp final quantitative expression/value in LaTeX without $$ delimiters ONLY when quantitative; empty string otherwise.", nullable = true),
            "takeaway" to AiSchemaField.StringField(description = "Crisp 1-2 sentence conceptual, diagnostic, experimental, or clinical takeaway.", nullable = true),
            "solutionSummary" to AiSchemaField.StringField(description = "Optional brief Markdown summary if steps list is empty.", nullable = true)
        ),
        optionalProperties = listOf("observations", "steps", "finalAnswer", "takeaway", "solutionSummary")
    )

    private val lessonPracticeQuestionObjectSchema = AiSchemaField.ObjectField(
        properties = mapOf(
            "format" to AiSchemaField.EnumField(
                values = listOf(
                    "MULTIPLE_CHOICE",
                    "NUMERIC_INPUT",
                    "SHORT_ANSWER",
                    "PREDICT_OUTCOME",
                    "SCENARIO_REASONING"
                ),
                description = "Checkpoint format fitting this progression stage and discipline."
            ),
            "difficultyLabel" to AiSchemaField.StringField(description = "Progression stage label (e.g. 'Identify Principle', 'Interpret Setup', 'Calculate Value', 'Predict Outcome', 'Mechanism Reasoning')."),
            "prompt" to AiSchemaField.StringField(description = "Clear, self-contained checkpoint question."),
            "choices" to AiSchemaField.ArrayField(
                items = AiSchemaField.StringField(description = "Plausible answer option"),
                description = "4 distinct options when MULTIPLE_CHOICE; empty array [] for open-ended formats."
            ),
            "correctChoiceIndex" to AiSchemaField.IntField(description = "0-based index (0..3) of the single correct option when choices is non-empty; 0 otherwise."),
            "acceptedNumericValue" to AiSchemaField.DoubleField(description = "Exact numeric target for NUMERIC_INPUT questions; null for other formats.", nullable = true),
            "numericToleranceFraction" to AiSchemaField.DoubleField(description = "Allowed relative tolerance fraction (e.g. 0.03) for NUMERIC_INPUT.", nullable = true),
            "expectedUnit" to AiSchemaField.StringField(description = "Expected unit symbol for NUMERIC_INPUT, or empty if dimensionless.", nullable = true),
            "rubricAnswer" to AiSchemaField.StringField(description = "Concise authoritative answer / grading rubric principle for open-ended formats."),
            "hint" to AiSchemaField.StringField(description = "One Socratic retrieval cue WITHOUT giving away the answer."),
            "explanation" to AiSchemaField.StringField(description = "1-2 sentence explanation of why the correct answer holds."),
            "targetedMisconception" to AiSchemaField.StringField(description = "Specific misconception probed by this checkpoint, or empty.", nullable = true)
        ),
        optionalProperties = listOf(
            "choices",
            "correctChoiceIndex",
            "acceptedNumericValue",
            "numericToleranceFraction",
            "expectedUnit",
            "rubricAnswer",
            "targetedMisconception"
        )
    )

    val lessonPracticeEvalSchema = AiSchemaField.ObjectField(
        properties = mapOf(
            "isCorrect" to AiSchemaField.BoolField(description = "True if the student response demonstrates sound understanding and meets the rubric principle."),
            "scoreFraction" to AiSchemaField.DoubleField(description = "Credit earned from 0.0 to 1.0."),
            "feedbackText" to AiSchemaField.StringField(description = "Encouraging, specific Socratic feedback noting what was accurate, what missed the mark, and why."),
            "diagnosedMisconception" to AiSchemaField.StringField(description = "Concise misconception tag if inaccurate, or empty string if correct.", nullable = true)
        ),
        optionalProperties = listOf("diagnosedMisconception")
    )

    val skillLessonSchema = AiSchemaField.ObjectField(
        properties = mapOf(
            "whyItMatters" to AiSchemaField.StringField(description = "One sharp, engaging sentence connecting this skill to real systems or ideas. NEVER start with 'In this lesson, you will learn'."),
            "prerequisites" to AiSchemaField.ArrayField(
                items = AiSchemaField.StringField(description = "Short prerequisite concept name (2-5 words)"),
                description = "0 to 3 prerequisite concepts genuinely needed first."
            ),
            "sections" to AiSchemaField.ArrayField(
                items = AiSchemaField.ObjectField(
                    properties = mapOf(
                        "title" to AiSchemaField.StringField(description = "Natural, discipline- and topic-specific section title"),
                        "role" to AiSchemaField.EnumField(
                            listOf("CONCEPT", "REFERENCE", "CONDITIONS", "COMPARISON", "PROCESS", "TRAPS", "TAKEAWAYS"),
                            description = "Visual layout role matching this section's purpose"
                        ),
                        "body" to AiSchemaField.StringField(description = "Crisp Markdown + optional LaTeX body with short 1-3 sentence paragraphs.")
                    )
                ),
                description = "3 to 6 dynamically ordered sections chosen specifically to teach THIS topic in THIS discipline."
            ),
            "examples" to AiSchemaField.ArrayField(
                items = lessonExampleObjectSchema,
                description = "0 to 3 dynamic, typed learning examples tailored to THIS discipline and skill."
            ),
            "practiceQuestions" to AiSchemaField.ArrayField(
                items = lessonPracticeQuestionObjectSchema,
                description = "2 to 3 progressively challenging in-lesson checkpoints spanning formats appropriate to this discipline."
            ),
            "exampleLabel" to AiSchemaField.StringField(description = "Discipline-authentic label for the primary applied example if any.", nullable = true),
            "workedExampleProblem" to AiSchemaField.StringField(description = "Optional mirror of primary example prompt", nullable = true),
            "workedExampleSteps" to AiSchemaField.ArrayField(
                items = workedStepObjectField,
                description = "Optional mirror of primary example steps"
            ),
            "workedExampleFinalAnswer" to AiSchemaField.StringField(description = "Optional mirror of primary example final answer", nullable = true),
            "workedExampleConclusion" to AiSchemaField.StringField(description = "Optional mirror of primary example takeaway", nullable = true),
            "workedExampleSolution" to AiSchemaField.StringField(description = "Optional markdown summary", nullable = true),
            "quickTakeaways" to AiSchemaField.ArrayField(
                items = AiSchemaField.StringField(description = "High-yield memory bullet (1 short sentence)"),
                description = "2 to 3 crisp exam-ready takeaways."
            ),
            "quickCheckQuestion" to AiSchemaField.StringField(description = "Optional single-question mirror of the first checkpoint.", nullable = true),
            "quickCheckChoices" to AiSchemaField.ArrayField(
                items = AiSchemaField.StringField(description = "Concise answer option"),
                description = "Optional mirror choices"
            ),
            "correctChoiceIndex" to AiSchemaField.IntField(description = "Optional mirror index", nullable = true),
            "quickCheckExplanation" to AiSchemaField.StringField(description = "Optional mirror explanation", nullable = true)
        ),
        optionalProperties = listOf(
            "prerequisites",
            "examples",
            "practiceQuestions",
            "exampleLabel",
            "workedExampleProblem",
            "workedExampleSteps",
            "workedExampleFinalAnswer",
            "workedExampleConclusion",
            "workedExampleSolution",
            "quickTakeaways",
            "quickCheckQuestion",
            "quickCheckChoices",
            "correctChoiceIndex",
            "quickCheckExplanation"
        )
    )

    val unitFlashcardsSchema = AiSchemaField.ObjectField(
        properties = mapOf(
            "flashcards" to AiSchemaField.ArrayField(
                items = AiSchemaField.ObjectField(
                    properties = mapOf(
                        "skillName" to AiSchemaField.StringField(description = "Exact skill name from this module that the card tests"),
                        "cardType" to AiSchemaField.StringField(description = "Discipline-appropriate recall category chosen dynamically"),
                        "frontPrompt" to AiSchemaField.StringField(description = "Sharp active-recall prompt or question for the front of the card"),
                        "hint" to AiSchemaField.StringField(description = "Brief 1-sentence retrieval cue that nudges memory without giving away the answer."),
                        "backAnswer" to AiSchemaField.StringField(description = "Clear, concise, authoritative answer for the back of the card"),
                        "formulaNote" to AiSchemaField.StringField(description = "Optional supporting equation, key distinction, or constraint note, or empty string", nullable = true)
                    ),
                    optionalProperties = listOf("formulaNote")
                ),
                description = "Focused active-recall flashcards covering all skills in the unit"
            )
        )
    )

    val scratchWorkCheckSchema = AiSchemaField.ObjectField(
        properties = mapOf(
            "verdict" to AiSchemaField.EnumField(
                values = listOf("CORRECT", "PARTIAL", "ERROR_FOUND", "ILLEGIBLE"),
                description = "Honest grading verdict of the student's handwritten scratch work"
            ),
            "transcribedWork" to AiSchemaField.StringField(
                description = "Exact transcription of the student's handwritten equations and steps from the image, or empty string if illegible"
            ),
            "firstErrorStep" to AiSchemaField.StringField(
                description = "Short excerpt of the exact line or step where the first error occurred, or empty string if none",
                nullable = true
            ),
            "diagnosis" to AiSchemaField.StringField(
                description = "Clear, encouraging line-by-line feedback noting what is right and explaining the first mistake or illegibility honestly"
            ),
            "hintToFix" to AiSchemaField.StringField(
                description = "One targeted Socratic hint guiding the student to fix the mistake without spoiling the full solution, or empty string if correct",
                nullable = true
            ),
            "errorCategory" to AiSchemaField.EnumField(
                values = listOf("NONE", "SIGN_ERROR", "ALGEBRA_ERROR", "UNIT_ERROR", "CONCEPTUAL_ERROR", "ARITHMETIC_ERROR", "INCOMPLETE_WORK", "ILLEGIBLE"),
                description = "Primary category of error observed in the handwritten work"
            )
        ),
        optionalProperties = listOf("firstErrorStep", "hintToFix")
    )
}
