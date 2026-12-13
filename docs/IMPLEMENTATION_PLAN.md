# Implementation Plan — Session Lifecycle & Tutor Hub

## Problem Summary
Previously, closing a tutoring session with **X**, system **Back**, **View Mastery**, or **+ New Problem** navigated away from the Tutor screen without clearing `_activeSessionId` in `CognivaViewModel`. As a result, tapping the **Tutor** tab reopened the finished problem in full-screen mode with the bottom navigation bar hidden.

## Architectural Decisions

1. **Decouple navigation state from persisted session state**
   - Persisted session records remain the single source of truth in Room/Firestore (`TutoringSessionEntity.sessionState`). No duplicate database columns or schema migrations were introduced.
   - `_activeSessionId` in `CognivaViewModel` represents *only* the currently displayed session on the Tutor screen.
   - `TutorSessionLifecycleStatus` (`IN_PROGRESS`, `COMPLETED`) is derived explicitly via `TutoringFlowSupport.classifySessionLifecycle(sessionState)`.

2. **Consistent non-destructive close behavior (`X`, Back, `+ New Problem`, `View Mastery`)**
   - Added `CognivaViewModel.closeActiveSession()` which clears `_activeSessionId`, clears `_activeStepChoices`, and cancels any pending launch—without deleting, resetting, or updating persisted Room/Firestore data.
   - **X** and system **Back** inside an active or completed session invoke `closeActiveSession()`, returning directly to the **Tutor Hub** with the bottom navigation bar visible.
   - **+ New Problem** invokes `closeActiveSession()` and navigates to **Study**, ensuring the previous completed session cannot reopen accidentally when revisiting **Tutor**.
   - **View Mastery** invokes `closeActiveSession()` and navigates to **Progress**, keeping the Tutor tab clean afterward.

3. **Explicit resumption & multiple in-progress sessions**
   - Closing an in-progress session never auto-reopens it. The student explicitly selects **Resume Session →** from the Tutor Hub (or **Resume** from Study).
   - `TutoringFlowSupport.partitionTutorHubSessions(sessions)` separates all persisted sessions into:
     - `inProgress`: all non-completed sessions (supporting multiple concurrent in-progress sessions), sorted newest `updatedAt` first.
     - `recentlyCompleted`: all `SESSION_COMPLETED` sessions, sorted newest `updatedAt` first.

4. **Read-only protection for completed sessions**
   - Opening a completed session (`openSession(sessionId)`) only updates `_activeSessionId` and performs zero database or Firestore writes.
   - Added an early return guard (`if (session.sessionState == SessionState.SESSION_COMPLETED.name) return`) at the top of `CognivaRepository.submitStudentResponse(...)` before any failed-turn cleanup runs, matching existing guards in `requestNextHint`, `generateChoicesForCurrentStep`, and `revealCurrentStep`.
   - The UI hides the composer and step action pills for completed sessions.

5. **Tutor Hub landing screen (`TutorHubView.kt`)**
   - Shown whenever `activeSession == null && pendingTutorSession == null` on the **Tutor** tab, with bottom navigation remaining visible.
   - Sections:
     - **What would you like to learn?** hero card with **Start New Problem** CTA.
     - **Continue Learning** list with count badge, progress bar, step/topic label, and **Resume Session →** for every in-progress session.
     - **Recently Completed** list with count badge, completed badge, step summary, and **Review Session →**.
     - Calm empty-state helper when the student has no sessions yet.

## Modified & Added Files
- `app/src/main/java/com/example/domain/engine/TutoringFlowSupport.kt`: Added `TutorSessionLifecycleStatus`, `TutorHubSections`, `classifySessionLifecycle`, `partitionTutorHubSessions`, and `buildSessionProgressLabel`.
- `app/src/main/java/com/example/data/repository/CognivaRepository.kt`: Added early read-only return guard for `SESSION_COMPLETED` at the start of `submitStudentResponse`.
- `app/src/main/java/com/example/ui/viewmodel/CognivaViewModel.kt`: Added `closeActiveSession()`.
- `app/src/main/java/com/example/ui/screens/TutorHubView.kt`: New Tutor Hub landing screen.
- `app/src/main/java/com/example/ui/screens/TutoringWorkspaceScreen.kt`: Replaced `No Active Tutoring Session` card with `TutorHubView`, routed `X` and `BackHandler` to `onCloseSession`, and routed completed footer actions to `onViewMastery` and `onNewProblem`.
- `app/src/main/java/com/example/MainActivity.kt`: Wired `sessions`, `onCloseSession`, `onOpenSession`, `onNewProblem`, and `onViewMastery`.
- `app/src/test/java/com/example/TutorSessionHubTest.kt`: Unit tests for lifecycle classification, multiple in-progress session partitioning, ordering, and progress labels.

## Refinements Added
- **Duplicate in-progress session prevention**: `CognivaViewModel.startNewSession` calls `TutoringFlowSupport.findMatchingInProgressSession(...)` (for non-attachment, non-Check-My-Work launches) to resume an existing unfinished session matching the same normalized problem text and course instead of creating duplicate Room/Firestore records. Completed sessions are never matched so students can intentionally practice again after finishing.
- **Timestamp disambiguation**: When two distinct persisted records already share the same title inside a hub section, `TutorHubSessionCard` shows a compact `Updated MMM d · h:mm a` caption without hiding or deleting backend data.
- **Final Verification progress clarity**: `TutoringFlowSupport.computeSessionProgressFraction(...)` treats Final Verification as its own stage (`totalSteps + 1`), so a 3-step problem progresses strictly as `Step 1 (0%) → Step 2 (25%) → Step 3 (50%, "Verification next") → Final Verification (75%, distinct pill & "3/3 steps done · Verification pending") → Completed (100%, "3/3 steps · Verified")`. Redundant course names are stripped from the progress subtitle.
- **Complete read-only protection**: Added early `SESSION_COMPLETED` return guards in `confirmProblemStatement` and `requestClarification` alongside `submitStudentResponse`, `requestNextHint`, `generateChoicesForCurrentStep`, and `revealCurrentStep`. Completed sessions display `Review · <Discipline>` in the top bar.

## Automated Course Skill Completion
- **Quick Understanding Check Success**: In `CourseLessonOverlay`, when a student submits their answer to the interactive check and gets it right (`isCheckSubmitted && gotItRight`), `onSetMastery(course.id, skill.id, true)` is triggered automatically via `LaunchedEffect`. The callout replaces the manual "Mark Mastered" button with a green `✓ Mastered · Quick Check Passed` confirmation, and the lesson header chip immediately turns into green `Mastered`.
- **Socratic Practice / Tutor Completion**: In `CognivaRepository.handleIndependentCheckResponse`, when a practice session passes Final Verification (`checkEval.passed`), the repository uses `TutoringFlowSupport.findMatchingCourseSkill(...)` to match the session to its enrolled course skill and calls `courseRepository.setSkillMastered(matchingCourse.id, matchingSkill.id, true)`. Returning to the course directory immediately shows the green checkmark and updated course/unit percentage.
- **Recall Drill Success**: In `CognivaRepository.recordDrillAttempt`, when a student correctly answers a drill linked to a course knowledge component, the corresponding course skill is automatically marked as Mastered.
- **Manual Toggle Override**: The checkmark circle in `CourseDetailOverlay` and the `Mark Mastered` pill in `CourseLessonOverlay` remain fully interactive as manual overrides.

## Verification
- `compile_applet` succeeds cleanly.
- Targeted unit tests pass: `TutorSessionHubTest`, `TutoringFlowSupportTest`, `CognivaEngineTest`, `OnboardingModelsTest`, `CourseCatalogLogicTest`.

## Code Review Hardening & Formula Rendering Fixes

1. **Formula / LaTeX rendering (`MathSegmentParser.kt`, `MathText.kt`)**
   - Fixed `isCurrencyToken()` so numeric LaTeX spans with a same-line closing `$` and math signal (e.g., `$680 \times 10^3\Omega$`, `$1\text{ M}\Omega = 10^6\Omega$`) are parsed as inline math instead of currency, eliminating leaked `$` signs and inverted math spans that italicized English words (`by`, `how do you`).
   - Added electrical/engineering SI units (`kΩ`, `MΩ`, `GΩ`, `mΩ`, `pF`, `nF`, `uF`, `μF`, `mF`, `GW`, `TW`, `mW`, `μW`, `MV`, `μA`, `dB`, `Wb`, `F`, `Ω`) to stay upright in STIX font, handled escaped `\$`, and added `looksLikeStrayProseBridge`.

2. **Socratic evaluation accuracy & progression safeguards (`FirebaseAiGateway.kt`, `TutoringFlowSupport.kt`, `CognivaRepository.kt`)**
   - `buildEvaluationPrompt()` now passes `expectedKeywords` and `operationSummary`, explicitly accepts mathematically equivalent methods and shortcuts (including the `680 kΩ → 0.68 MΩ` shortcut), separates `methodCorrect`, `calculationCorrect`, `unitCorrect`, and `missingInformation`, prevents repeating answered challenges, enforces a single follow-up question, and specifies clean LaTeX delimiter hygiene.
   - `TutoringFlowSupport.reconcileEvaluationProgression()` deterministically blocks premature step advancement whenever classification is not `CORRECT`, any diagnostic flag is `false`, or `missingInformation` is non-empty. Overrides are logged transparently to `AuditLogEntity`.

3. **Explicit assistance tracking & mastery integrity (`CognivaModels.kt`, `CognivaEntities.kt`, `CognivaDatabase.kt`, `CognivaRepository.kt`, `CognivaViewModel.kt`)**
   - Added `AssistanceType` (`NONE`, `CLARIFICATION`, `CHOICE_SCAFFOLD`, `HINT`, `REVEALED`) on `problem_steps` and `learning_attempts` with Room schema version `2` and `MIGRATION_1_2`.
   - Scaffolded multiple-choice (`CHOICE_SCAFFOLD`), concept clarifications (`CLARIFICATION`), hints (`HINT`), and revealed steps (`REVEALED`) are tracked explicitly and excluded from independent mastery. `submitChoiceResponse` now passes `fromChoiceSelection = true`.
   - Updated `dominantSessionAssistanceType()` and `isSessionFullyIndependent()` so `clarificationCount > 0` or any step scaffold marks final completion as assisted.

4. **Firestore rules & sync (`firestore.rules`, `FirestoreSyncRepository.kt`, `firestore.test.js`)**
   - Added optional `assistanceType` enum validation (`NONE`, `CLARIFICATION`, `CHOICE_SCAFFOLD`, `HINT`, `REVEALED`) on `attempts` (backward-compatible with older records omitting the field).

5. **CI/CD, backup rules & production release notes**
   - `.github/workflows/build-apk.yml` runs `./gradlew :app:testDebugUnitTest --no-daemon` prior to APK assembly, emits a warning on debug-keystore fallback for release builds, and runs `firestore.test.js` conditionally when `package.json` exists.
   - `backup_rules.xml` and `data_extraction_rules.xml` explicitly include `cogniva_academic.db` and exclude transient image caches, SQLite WAL/SHM files, and device-scoped App Check debug preferences.
   - **Release signing & R8 notes**: `signingConfigs` in `app/build.gradle.kts` remain untouched for AI Studio build compatibility; for Google Play production releases outside AI Studio, configure a dedicated upload keystore via CI secrets and evaluate enabling `isMinifyEnabled = true` with explicit keep rules for Room, Firestore `@Keep` models, and Compose.

## Connected Instructional Steps & Dual Tutoring Modes

1. **Dynamic connected step blueprint (`CognivaModels.kt`, `CognivaAiGateway.kt`, `FirebaseAiGateway.kt`, `CognivaEntities.kt`, `CognivaDatabase.kt`)**
   - Added `StepInstructionalRole` (`IDENTIFY`, `CONVERT`, `SETUP`, `SUBSTITUTE`, `CALCULATE`, `DERIVE`, `ANALYZE`, `VERIFY`) and `TutoringMode` (`GUIDED_SOCRATIC`, `WORKED_SOLUTION`).
   - Extended `PlannedStepBlueprint` and `ProblemStepEntity` with `stepRole`, `objective`, `validityRationale`, `prerequisiteStepIndices`, `requiredOutputSummary`, and `keyFormulaLatex`.
   - Upgraded Room database to version `3` with `MIGRATION_2_3` adding `tutoring_sessions.tutoringMode` and the 6 `problem_steps` columns.
   - Added `parsePlannedStepBlueprints()` with cycle-safe `sanitizePrerequisiteIndices()` so prerequisites strictly reference earlier steps (`0 <= prereq < stepIndex`). Blank optional fields are omitted rather than fabricated.

2. **Dependency-aware evaluation (`FirebaseAiGateway.kt`, `TutoringFlowSupport.kt`, `CognivaRepository.kt`)**
   - `submitStudentResponse()` resolves unsatisfied prerequisite steps via `TutoringFlowSupport.resolveUnsatisfiedPrerequisites()` and passes them into `evaluateStudentReasoning()`.
   - `buildEvaluationPrompt()` surfaces `stepRole`, `objective`, `validityRationale` (marked do-not-spoil), `requiredOutputSummary`, unsatisfied prerequisite warnings, and explicit unit/physical-meaning checks on `CALCULATE` and `VERIFY` steps.

3. **Dual Tutoring Modes & mastery integrity (`CognivaRepository.kt`, `CognivaViewModel.kt`, `FirestoreSyncRepository.kt`, `firestore.rules`)**
   - Added `setTutoringMode()` and `revealNextWorkedStep()` sharing `performAssistedStepReveal()` with `revealCurrentStep()`.
   - Both **Guided Socratic** reveals and **Worked Solution** steps format connected metadata cleanly via `TutoringFlowSupport.formatRevealedStepContent()` and always record `AssistanceType.REVEALED`, `completedIndependently = false`, `isEligibleIndependent = false`, `usedHint = true`, and `hintsUsedForStep = 5` so revealed steps never count as independent mastery.
   - Added `tutoringMode` validation (`GUIDED_SOCRATIC`, `WORKED_SOLUTION`) in `firestore.rules` and synced it via `FirestoreSyncRepository`.

4. **Progressive UI cards & mode toggle (`StepRoadmapCards.kt`, `TutoringWorkspaceScreen.kt`, `MainActivity.kt`)**
   - Step cards render dynamic role pills, dependency badges (`Uses Step 1 & 2`), active `objective` text (keeping `validityRationale` and `keyFormulaLatex` hidden until earned/revealed), and completed display equations + `Result:` summaries without duplicating revealed turns.
   - Added a compact **Guided Socratic | Worked Solution** segmented toggle (`48dp` touch targets) and a **Show Next Step** action bar with `"Assisted · excluded from independent mastery"` notice.
   - Added `app/src/test/java/com/example/ConnectedStepsAndModeTest.kt`.

