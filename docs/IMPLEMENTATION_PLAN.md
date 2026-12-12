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

## Verification
- `compile_applet` succeeds cleanly.
- Targeted unit tests pass: `TutorSessionHubTest`, `TutoringFlowSupportTest`, `CognivaEngineTest`, `OnboardingModelsTest`, `CourseCatalogLogicTest`.
