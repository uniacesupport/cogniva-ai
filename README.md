# Cogniva AI

Cogniva AI is a native Android Socratic university learning platform built with **Kotlin**, **Jetpack Compose**, and **Material 3**. It guides students step by step through STEM and academic problems using multimodal input, dynamic Socratic tutoring, contextual knowledge retrieval, offline KaTeX/STIX math rendering, and evidence-based mastery tracking.

---

## Core Features

- **Study Workspace (`StudyWorkspaceScreen`)**
  - Submit problems by typing, importing an image via the zero-permission Android Photo Picker, capturing and cropping a photo (`PhotoProblemEditor` / `ProblemCaptureOverlay`), or attaching a PDF (`DocumentAttachmentProcessor`).
  - Optional **Check My Work** mode evaluates an existing student attempt and pre-credits verified steps before tutoring any remaining steps or jumping directly to Stage 6 verification.
  - Supports optional academic context (`university`, `faculty`, `course`) and recent session resume/delete management.
- **AI Course Curriculum, Lesson Reader & Module Flashcards (`CreateCourseOverlay`, `CourseDetailOverlay`, `CourseLessonOverlay`, `CourseFlashcardsOverlay`)**
  - **Curriculum Generation (`CreateCourseOverlay`)**: Turn any topic, pasted syllabus, image, or PDF into a structured multi-unit university STEM course with unit/skill selection, size refinement, and saved course progress (`CourseRepository` in `cogniva_courses.json`).
  - **Comprehensive Lesson Reader (`CourseLessonOverlay`)**: On-demand AI textbook-style lessons per skill covering big-picture summary, multi-paragraph conceptual intuition, LaTeX-formatted formulas and SI units, applicable conditions, worked examples with toggleable step-by-step solutions, common pitfalls, and an interactive quick check. Generated lessons are cached locally offline and enrich matching Knowledge Base entries.
  - **Module Flashcards (`CourseFlashcardsOverlay`)**: One-tap active-recall decks generated live per course module (Concept Recall, Formula Recall, SI Units & Symbols, Condition & Trap), featuring animated 3D tap-to-flip cards, optional retrieval hints, shuffle/regenerate controls, spaced session re-queueing for **Still Learning** cards, persistent per-card confidence status (`UNREVIEWED`, `NEEDS_REVIEW`, `MASTERED`), and end-of-deck summaries with **Review Missed Cards Only** or **Practice** handoff to the Socratic Tutor.
- **Dynamic Socratic Tutor (`TutoringWorkspaceScreen`, `StepRoadmapCards`)**
  - Uses Gemini via **Firebase AI Logic** (`FirebaseAiGateway`) to decompose problems into a dynamic number of steps suited to the problem's real complexity.
  - Evaluates student reasoning turn by turn, supports progressive hints (up to 5 levels), multiple-choice step scaffolding (**Give Me Choices**), **Reveal Step**, **"Why?"** clarification pauses (with Knowledge Component lookup and comprehension checks before resuming), and **Stage 6 Independent Verification**.
  - **Retryable Recovery**: Failed turns and failed initial step-planning calls expose in-place **Retry** / **Retry Step Planning** actions without duplicating error cards or stacking failed turns.
- **Hybrid Math & Chemistry Rendering (`MathSegmentParser`, `MathText`, `KatexEquationView`)**
  - Inline `$...$` / `\(...\)` expressions stay inline within sentences using unified **`STIX Two Text`** typography while keeping math function names (`sin`, `cos`, `ln`, etc.), `\text`/`\mathrm`, and SI units (`m/s²`, `kg`, `N`) upright, preserving literal currency (`$50`), and maintaining clean word spacing around inline formulas.
  - Pre-parse LaTeX JSON escape sanitization (`FirebaseAiGateway.parseAiJsonObject`) and control-character recovery (`repairBrokenLatexControlChars`) prevent single-backslash LaTeX commands (`\rho`, `\nu`, `\theta`, `\frac`, `\vec`) from corrupting during JSON parsing.
  - Standalone and block display equations (`$$...$$`, `\[...\]`) and chemistry notation (`\ce{...}`) render in calm, borderless containers via bundled offline **KaTeX + `mhchem`** and `.woff2` fonts in `app/src/main/assets/katex/`.
- **Personal Knowledge Base & Drills (`KnowledgeBaseScreen`, `ActiveRecallDrillOverlay`)**
  - Browse pre-seeded, course-curriculum (**Course Skill** badge + **From Courses** filter), session-distilled, and custom university Knowledge Components, add manual entries, or extract structured concepts directly from lecture notes/images with AI.
  - Generate fresh similar or **"Exam Twist"** transfer problems directly from a concept card or completed session, and practice **Active Recall** or **Spot-the-Error** drills.
- **Evidence-Based Progress & Profile (`ProgressDashboardScreen`, `ProfileScreen`)**
  - Tracks **independent** vs. **assisted** attempts separately (`LearningAttemptEntity`), surfaces mastery metrics, adaptive study recommendations, and diagnostic audit logs, and manages theme (`AUTO` / `LIGHT` / `DARK`), academic profile sync, cache clearing, and sign-out.

---

## Architecture & Project Structure

The app follows a layered **MVVM + Repository** architecture under `app/src/main/java/com/example/`:

```text
com/example/
├── MainActivity.kt                  # App entry, Google Sign-In gate, edge-to-edge scaffold, Navigation Compose
├── firebase/
│   ├── AppCheckInit.kt              # Debug & reCAPTCHA Firebase App Check initialization
│   ├── GoogleAuthUi.kt              # Google Sign-In UI & Jetpack Credential Manager integration
│   └── FirestoreErrorHandler.kt     # Firestore exception mapping
├── domain/
│   ├── ai/
│   │   ├── CognivaAiGateway.kt      # AI contract & models (Tutor, Courses, Lessons, Flashcards)
│   │   ├── FirebaseAiGateway.kt     # Live Gemini (Firebase AI Logic) multimodal, course, lesson & flashcard gateway
│   │   └── FirebaseDeclinedAiGateway.kt
│   ├── engine/
│   │   ├── DocumentAttachmentProcessor.kt
│   │   └── SocraticQuestionLibrary.kt
│   └── model/
│       └── CognivaModels.kt         # SessionState, VerificationStatus, Discipline, DialogueRole
├── data/
│   ├── local/
│   │   ├── CognivaDatabase.kt       # Room database ("cogniva_academic.db", version = 1)
│   │   ├── dao/CognivaDao.kt
│   │   └── entity/                  # Session, Step, DialogueTurn, Hint, Clarification, Attempt, KC, AuditLog
│   ├── preferences/                 # DataStore theme & user preferences
│   ├── remote/
│   │   └── FirestoreSyncRepository.kt # Per-user Firestore sync & delete propagation
│   └── repository/
│       ├── CognivaRepository.kt     # Single source of truth coordinating Room, Firestore, Courses, and AI
│       └── CourseRepository.kt      # Thread-safe local JSON store (courses, cached lessons, module flashcards)
└── ui/
    ├── viewmodel/CognivaViewModel.kt
    ├── screens/                     # Study, Tutoring, KnowledgeBase, Progress, Profile, ActiveRecallDrill, ProblemCapture
    ├── components/                  # CourseDetailOverlay, CourseLessonOverlay, CourseFlashcardsOverlay, CreateCourseOverlay,
    │                                # MathText, MathSegmentParser, KatexEquationView, StepRoadmapCards, PhotoProblemEditor
    └── theme/                       # Material 3 Theme, ColorScheme, Typography (STIX Two Text)
```

**Navigation Routes (`MainActivity.kt`):**
- `study` · `tutor` · `knowledge` · `progress` · `profile` (uses responsive `NavigationBar` on compact screens and `NavigationRail` on screens `>= 600.dp`).

---

## Tech Stack & Dependencies

Managed via `gradle/libs.versions.toml` and `app/build.gradle.kts`:

- **SDK & Language:** Android `compileSdk 36`, `targetSdk 36`, `minSdk 24`, Kotlin `2.4.21`, Java 11 bytecode target, KSP `2.3.14`
- **UI:** Jetpack Compose BOM `2024.09.00`, Material 3, Material Icons Extended, Navigation Compose `2.8.9`, Coil `2.7.0`
- **Persistence:** Room `2.7.0` (local SQLite) + local course/lesson/flashcard JSON storage (`CourseRepository`) + DataStore Preferences `1.1.7` + Cloud Firestore (`firebase-bom:35.1.0`)
- **Auth & AI Security:** Firebase Auth + Jetpack Credential Manager (`credentials:1.5.0`, `googleid:1.1.1`), Firebase AI Logic (`firebase-ai`, primary model `gemini-4-hydrogen`, fallback `gemini-3.5-flash-lite`), Firebase App Check (`debug` & `recaptcha`)
- **Testing:** JUnit 4, Kotlinx Coroutines Test, Robolectric `4.16.1`, Node.js `@firebase/rules-unit-testing` (`firestore.test.js`)

---

## Reliability & Integrity Principles

- **ZeroMock & Transparent Failures:** Live AI requests—including tutoring, curriculum generation, textbook lessons, and module flashcards—do not substitute fabricated or hardcoded placeholder responses on network, quota, or App Check failures. Failures surface explicitly with `VerificationStatus.FAILED` / `UNAVAILABLE` and offer retry actions.
- **Clean Room + Cloud & Offline Sync:** Room acts as the reactive offline-first local store for tutoring, diagnostics, and Knowledge Components, `CourseRepository` caches generated courses, skill lessons, and flashcard decks locally without breaking Room schema compatibility (`version = 1`), and `FirestoreSyncRepository` syncs user-owned records (`users`, `sessions`, `dialogue`, `attempts`, `customKnowledge`) under `users/{userId}` with server timestamps.

---

## Permissions & Privacy

Declared in `app/src/main/AndroidManifest.xml`:

- **`CAMERA`** (`android.hardware.camera`, `required="false"`): Requested at runtime only when the student captures a photo of a problem or lecture notes. Gallery selection uses the zero-permission Android Photo Picker (`PickVisualMedia`).
- **`FileProvider`** (`${applicationId}.fileprovider`): Scoped URI sharing for cropped problem photos.

---

## Firebase, Security & Configuration

- **No Client-Side `GEMINI_API_KEY`:** AI requests authenticate via **Firebase AI Logic** and **Firebase App Check** (see `.env.example`).
  - Debug builds install `DebugAppCheckProviderFactory` (accepting optional `FIREBASE_APPCHECK_DEBUG_TOKEN` intent extra).
  - Release builds install `RecaptchaAppCheckProviderFactory` using `R.string.recaptcha_site_key`.
- **Required Firebase Files (do not commit credentials):**
  - `app/google-services.json` (Android Firebase config)
  - `app/src/main/res/values/firebase_applet_config.xml` (named Firestore database & App Check config)
- **Firestore Schema & Rules:**
  - Defined in `firebase-blueprint.json`, configured in `firebase.json` (named database `ai-studio-android-cognivaa-aada0fc7-bea2-4839-a85d-c1f1110fbf8a`), and enforced by zero-trust owner-only `firestore.rules`.
- **Signing & Build Guardrails:**
  - Never modify `signingConfigs` (`release` / `debugConfig`) in `app/build.gradle.kts` or overwrite `debug.keystore` / `debug.keystore.base64`.

---

## Building, Testing & CI/CD

### Local Gradle Commands

```bash
# Build Debug APK
./gradlew :app:assembleDebug

# Run all JVM unit tests
./gradlew :app:testDebugUnitTest

# Run targeted fast unit tests (math parsing & Socratic engine)
./gradlew :app:testDebugUnitTest --tests "com.example.MathSegmentParserTest" --tests "com.example.CognivaEngineTest"
```

> **Note:** `ExampleRobolectricTest` uses Robolectric and requires Maven network access on first run to fetch Android framework artifacts; in offline environments, run targeted non-Robolectric tests (`MathSegmentParserTest`, `CognivaEngineTest`).

### Firestore Rules Testing (Emulator)

```bash
# Requires Firebase CLI & Firestore emulator (default port 8085 in firebase.json)
firebase emulators:exec --only firestore "node --test firestore.test.js"
```

### GitHub Actions CI (`.github/workflows/build-apk.yml`)

Triggered on `push` and `workflow_dispatch` using JDK 21:
- **Required secret:** `GOOGLE_SERVICES_JSON` (written to `app/google-services.json`).
- **Optional secrets:** `DEBUG_KEYSTORE_BASE64`, `RECAPTCHA_SITE_KEY`, `RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_PASSWORD` (builds a signed Release APK when `recaptcha_site_key` is present, otherwise builds and uploads `app-debug.apk`).

---

## When to Update This README

Keep this document in sync whenever changes affect contributors or runtime behavior:

1. **Features & UX:** Adding, renaming, or removing screens, navigation routes, tutoring states, or overlays.
2. **AI & Math Rendering:** Updating Gemini model constants (`FirebaseAiGateway.kt`), prompt/schema capabilities, or KaTeX/font assets.
3. **Persistence & Firebase:** Modifying Room entities/version (`CognivaDatabase.kt`), Firestore collections (`firebase-blueprint.json`), security rules (`firestore.rules`), or `firebase.json`.
4. **Build, CI & Secrets:** Changing SDK versions, `gradle/libs.versions.toml` dependencies, manifest permissions, `.github/workflows/build-apk.yml` secrets, or test commands.
