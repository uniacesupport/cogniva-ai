package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.example.domain.tts.CognivaTtsManager
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.AppThemeMode
import com.example.domain.ai.DrillType
import com.example.domain.engine.FormulaAndBookmarksEngine
import com.example.domain.engine.TutoringFlowSupport
import com.example.domain.reminders.StudyReminderScheduler
import com.example.domain.model.Discipline
import com.example.domain.model.SessionState
import com.example.domain.model.OnboardingStartAction
import com.example.firebase.AuthScreen
import com.example.firebase.configureAppCheck
import com.example.firebase.signOutUser
import com.example.ui.screens.ActiveRecallDrillOverlay
import com.example.ui.screens.KnowledgeBaseScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ProblemCaptureOverlay
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ProgressDashboardScreen
import com.example.ui.screens.StudyWorkspaceScreen
import com.example.ui.screens.TutoringWorkspaceScreen
import com.example.ui.components.AcademicMotion
import com.example.ui.components.AdminStudioOverlay
import com.example.ui.components.CourseDetailOverlay
import com.example.ui.components.CourseFlashcardsOverlay
import com.example.ui.components.CourseLessonOverlay
import com.example.ui.components.CreateCourseOverlay
import com.example.ui.components.FormulaSheetDialog
import com.example.ui.components.PracticeQuizOverlay
import com.example.ui.components.StemCourseDirectoryOverlay
import com.example.ui.theme.CognivaTheme
import com.example.ui.viewmodel.CognivaViewModel
import com.example.ui.viewmodel.CourseGenerationFlowState
import com.example.ui.viewmodel.PhotoCaptureFlowState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch

object CognivaRoutes {
    const val STUDY = "study"
    const val TUTOR = "tutor"
    const val KNOWLEDGE = "knowledge"
    const val PROGRESS = "progress"
    const val PROFILE = "profile"
}

private data class NavDestinationItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val NAV_ITEMS = listOf(
    NavDestinationItem(
        route = CognivaRoutes.STUDY,
        labelRes = R.string.nav_study,
        selectedIcon = Icons.Filled.AutoStories,
        unselectedIcon = Icons.Outlined.AutoStories,
        testTag = "nav_tab_study"
    ),
    NavDestinationItem(
        route = CognivaRoutes.TUTOR,
        labelRes = R.string.nav_tutor,
        selectedIcon = Icons.Filled.Psychology,
        unselectedIcon = Icons.Outlined.Psychology,
        testTag = "nav_tab_tutor"
    ),
    NavDestinationItem(
        route = CognivaRoutes.KNOWLEDGE,
        labelRes = R.string.nav_knowledge,
        selectedIcon = Icons.Filled.MenuBook,
        unselectedIcon = Icons.Outlined.MenuBook,
        testTag = "nav_tab_knowledge"
    ),
    NavDestinationItem(
        route = CognivaRoutes.PROGRESS,
        labelRes = R.string.nav_progress,
        selectedIcon = Icons.Filled.Analytics,
        unselectedIcon = Icons.Outlined.Analytics,
        testTag = "nav_tab_progress"
    )
)

private fun authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val auth = Firebase.auth
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    auth.addAuthStateListener(listener)
    trySend(auth.currentUser)
    awaitClose {
        auth.removeAuthStateListener(listener)
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        val appPreferences = AppPreferences(applicationContext)
        setContent {
            val themeMode by appPreferences.themeMode.collectAsStateWithLifecycle(
                initialValue = AppThemeMode.AUTO
            )
            val useDarkTheme = when (themeMode) {
                AppThemeMode.AUTO -> isSystemInDarkTheme()
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }
            val themeScope = rememberCoroutineScope()

            LaunchedEffect(useDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (useDarkTheme) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (useDarkTheme) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                )
            }

            CognivaTheme(darkTheme = useDarkTheme) {
                val authFlow = remember { authStateFlow() }
                val currentUser by authFlow.collectAsStateWithLifecycle(
                    initialValue = Firebase.auth.currentUser
                )
                val user = currentUser
                if (user == null) {
                    AuthScreen(
                        onAuthSuccess = { /* authStateFlow updates automatically */ }
                    )
                } else {
                    key(user.uid) {
                        CognivaAppRoot(
                            currentUserId = user.uid,
                            displayName = user.displayName,
                            email = user.email,
                            photoUrl = user.photoUrl?.toString(),
                            themeMode = themeMode,
                            onSelectTheme = { mode ->
                                themeScope.launch { appPreferences.setThemeMode(mode) }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CognivaAppRoot(
    currentUserId: String,
    displayName: String?,
    email: String?,
    photoUrl: String?,
    themeMode: AppThemeMode,
    onSelectTheme: (AppThemeMode) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: CognivaViewModel = viewModel(
        key = currentUserId,
        factory = remember(context, currentUserId, displayName) {
            CognivaViewModel.createFactory(
                context = context,
                userId = currentUserId,
                displayName = displayName
            )
        }
    )

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: CognivaRoutes.STUDY

    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val knowledgeComponents by viewModel.knowledgeComponents.collectAsStateWithLifecycle()
    val learningAttempts by viewModel.learningAttempts.collectAsStateWithLifecycle()
    val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()
    val conceptMastery by viewModel.conceptMastery.collectAsStateWithLifecycle()
    val recommendations by viewModel.adaptiveRecommendations.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()

    val activeSession by viewModel.activeSession.collectAsStateWithLifecycle()
    val activeSteps by viewModel.activeSteps.collectAsStateWithLifecycle()
    val activeDialogue by viewModel.activeDialogue.collectAsStateWithLifecycle()

    val pendingAttachment by viewModel.pendingAttachment.collectAsStateWithLifecycle()
    val pendingPdfPreview by viewModel.pendingPdfPreview.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isProcessing by viewModel.isProcessing.collectAsStateWithLifecycle()
    val activeStepChoices by viewModel.activeStepChoices.collectAsStateWithLifecycle()
    val isGeneratingChoices by viewModel.isGeneratingChoices.collectAsStateWithLifecycle()
    val photoCaptureState by viewModel.photoCaptureState.collectAsStateWithLifecycle()
    val isExtractingKnowledge by viewModel.isExtractingKnowledge.collectAsStateWithLifecycle()
    val isGeneratingSimilar by viewModel.isGeneratingSimilar.collectAsStateWithLifecycle()
    val drillState by viewModel.drillState.collectAsStateWithLifecycle()
    val practiceQuizState by viewModel.practiceQuizState.collectAsStateWithLifecycle()
    val courses by viewModel.courses.collectAsStateWithLifecycle()
    val courseFlowState by viewModel.courseFlowState.collectAsStateWithLifecycle()
    val catalogFaculties by viewModel.catalogFaculties.collectAsStateWithLifecycle()

    val catalogCourses by viewModel.catalogCourses.collectAsStateWithLifecycle()
    val catalogAnalytics by viewModel.catalogAnalytics.collectAsStateWithLifecycle()
    val isCatalogLoading by viewModel.isCatalogLoading.collectAsStateWithLifecycle()
    val catalogError by viewModel.catalogError.collectAsStateWithLifecycle()
    val isEnrollingInCourse by viewModel.isEnrollingInCourse.collectAsStateWithLifecycle()
    val showOnboarding by viewModel.showOnboarding.collectAsStateWithLifecycle()
    val isCustomizingInterests by viewModel.isCustomizingInterests.collectAsStateWithLifecycle()
    val isSavingOnboarding by viewModel.isSavingOnboarding.collectAsStateWithLifecycle()
    val directoryInitialFacultyId by viewModel.directoryInitialFacultyId.collectAsStateWithLifecycle()
    val pendingTutorSession by viewModel.pendingTutorSession.collectAsStateWithLifecycle()
    val aiEngineConfig by viewModel.aiEngineConfig.collectAsStateWithLifecycle()
    val aiEngineSyncError by viewModel.aiEngineSyncError.collectAsStateWithLifecycle()
    val isAiEngineConfigLoaded by viewModel.isAiEngineConfigLoaded.collectAsStateWithLifecycle()
    val dailyAiUsage by viewModel.dailyAiUsage.collectAsStateWithLifecycle()
    val aiQuotaStatus by viewModel.aiQuotaStatus.collectAsStateWithLifecycle()
    val struggleProfiles by viewModel.struggleProfiles.collectAsStateWithLifecycle()
    val spacedRepetitionItems by viewModel.spacedRepetitionItems.collectAsStateWithLifecycle()
    val dueSpacedRepetitionItems by viewModel.dueSpacedRepetitionItems.collectAsStateWithLifecycle()
    val dailyFocusSummary by viewModel.dailyFocusSummary.collectAsStateWithLifecycle()
    val dailyStudyGoalState by viewModel.dailyStudyGoalState.collectAsStateWithLifecycle()
    val revisionFrequency by viewModel.revisionFrequency.collectAsStateWithLifecycle()
    val providerScanStates by viewModel.providerScanStates.collectAsStateWithLifecycle()
    val connectionTestStates by viewModel.connectionTestStates.collectAsStateWithLifecycle()
    val isSavingAiEngineConfig by viewModel.isSavingAiEngineConfig.collectAsStateWithLifecycle()
    val aiEngineSaveStatus by viewModel.aiEngineSaveStatus.collectAsStateWithLifecycle()
    val aiEngineSaveIsError by viewModel.aiEngineSaveIsError.collectAsStateWithLifecycle()
    val isCheckingScratchWork by viewModel.isCheckingScratchWork.collectAsStateWithLifecycle()
    val scratchWorkResult by viewModel.scratchWorkResult.collectAsStateWithLifecycle()
    val scratchWorkPhotoUri by viewModel.scratchWorkPhotoUri.collectAsStateWithLifecycle()
    val reminderEnabled by viewModel.reminderEnabled.collectAsStateWithLifecycle()
    val reminderHour by viewModel.reminderHour.collectAsStateWithLifecycle()
    val reminderMinute by viewModel.reminderMinute.collectAsStateWithLifecycle()
    val bookmarkedLessonKeys by viewModel.bookmarkedLessonKeys.collectAsStateWithLifecycle()

    var isFormulaSheetOpen by remember { mutableStateOf(false) }
    var formulaSheetInitialTab by remember { mutableIntStateOf(0) }

    val formulaSheetEntries = remember(courses, knowledgeComponents) {
        FormulaAndBookmarksEngine.buildFormulaEntries(courses, knowledgeComponents)
    }
    val bookmarkedLessons = remember(courses, bookmarkedLessonKeys) {
        FormulaAndBookmarksEngine.resolveBookmarkedLessons(courses, bookmarkedLessonKeys)
    }

    LaunchedEffect(Unit) {
        StudyReminderScheduler.ensureChannel(context)
    }

    val liveAiAvailable = remember(aiEngineConfig, aiQuotaStatus) {
        viewModel.aiAvailable && aiQuotaStatus.allowed
    }
    val liveAiStatus = remember(aiEngineConfig) { viewModel.aiStatus }
    val liveAiCapabilityNotice = remember(aiEngineConfig, aiQuotaStatus) {
        val base = viewModel.aiCapabilityNotice
        val budgetNote = aiQuotaStatus.reason?.takeIf { it.isNotBlank() }
        if (budgetNote != null && !base.contains(budgetNote)) {
            "$base $budgetNote".trim()
        } else {
            base
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val ttsManager = remember(context) { CognivaTtsManager(context) }
    DisposableEffect(ttsManager) {
        onDispose {
            ttsManager.shutdown()
        }
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    fun navigateToTab(route: String) {
        ttsManager.stop(hideBar = true)
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openProfile() {
        navController.navigate(CognivaRoutes.PROFILE) {
            launchSingleTop = true
        }
    }

    fun launchPracticeFromCourse(
        sourceOverlay: CourseGenerationFlowState,
        skillTitle: String,
        courseTitle: String,
        discipline: Discipline
    ) {
        val originRoute = currentRoute.takeIf {
            it == CognivaRoutes.STUDY ||
                it == CognivaRoutes.TUTOR ||
                it == CognivaRoutes.KNOWLEDGE ||
                it == CognivaRoutes.PROGRESS
        } ?: CognivaRoutes.KNOWLEDGE
        viewModel.closeCourseFlow()
        viewModel.startNewSession(
            context = context,
            problemText = "Guide me through understanding and applying: $skillTitle ($courseTitle)",
            selectedDiscipline = discipline,
            university = userProfile.university.takeIf { it.isNotBlank() },
            faculty = userProfile.faculty.takeIf { it.isNotBlank() },
            course = courseTitle,
            launchLabel = skillTitle,
            launchSubtitle = courseTitle,
            returnRoute = originRoute,
            returnToOverlayOnFailure = sourceOverlay,
            onStarted = { navigateToTab(CognivaRoutes.TUTOR) },
            onCreated = { navigateToTab(CognivaRoutes.TUTOR) }
        )
    }

    val isFullScreenTutor = currentRoute == CognivaRoutes.TUTOR && (activeSession != null || pendingTutorSession != null)
    val isProfileRoute = currentRoute == CognivaRoutes.PROFILE
    val hideChromeBars = isFullScreenTutor || isProfileRoute || showOnboarding

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp && !hideChromeBars

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing.only(
                WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
            ),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                AnimatedVisibility(
                    visible = !useRail && !hideChromeBars,
                    enter = fadeIn(tween(durationMillis = AcademicMotion.ENTER_DURATION_MS)) +
                        expandVertically(
                            expandFrom = Alignment.Bottom,
                            animationSpec = tween(durationMillis = AcademicMotion.ENTER_DURATION_MS, easing = FastOutSlowInEasing)
                        ),
                    exit = fadeOut(tween(durationMillis = AcademicMotion.EXIT_DURATION_MS)) +
                        shrinkVertically(
                            shrinkTowards = Alignment.Bottom,
                            animationSpec = tween(durationMillis = AcademicMotion.EXIT_DURATION_MS, easing = FastOutSlowInEasing)
                        )
                ) {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        NAV_ITEMS.forEach { item ->
                            val selected = currentRoute == item.route
                            val label = stringResource(item.labelRes)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .imePadding()
            ) {
                AnimatedVisibility(
                    visible = useRail,
                    enter = fadeIn(tween(durationMillis = AcademicMotion.ENTER_DURATION_MS)) +
                        expandHorizontally(
                            expandFrom = Alignment.Start,
                            animationSpec = tween(durationMillis = AcademicMotion.ENTER_DURATION_MS, easing = FastOutSlowInEasing)
                        ),
                    exit = fadeOut(tween(durationMillis = AcademicMotion.EXIT_DURATION_MS)) +
                        shrinkHorizontally(
                            shrinkTowards = Alignment.Start,
                            animationSpec = tween(durationMillis = AcademicMotion.EXIT_DURATION_MS, easing = FastOutSlowInEasing)
                        )
                ) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        NAV_ITEMS.forEach { item ->
                            val selected = currentRoute == item.route
                            val label = stringResource(item.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = CognivaRoutes.STUDY,
                        enterTransition = {
                            val fromIdx = NAV_ITEMS.indexOfFirst { it.route == initialState.destination.route }
                            val toIdx = NAV_ITEMS.indexOfFirst { it.route == targetState.destination.route }
                            if (fromIdx != -1 && toIdx != -1 && fromIdx != toIdx) {
                                AcademicMotion.directionalTabEnterTransition(forward = toIdx > fromIdx)
                            } else {
                                AcademicMotion.tabEnterTransition()
                            }
                        },
                        exitTransition = {
                            val fromIdx = NAV_ITEMS.indexOfFirst { it.route == initialState.destination.route }
                            val toIdx = NAV_ITEMS.indexOfFirst { it.route == targetState.destination.route }
                            if (fromIdx != -1 && toIdx != -1 && fromIdx != toIdx) {
                                AcademicMotion.directionalTabExitTransition(forward = toIdx > fromIdx)
                            } else {
                                AcademicMotion.tabExitTransition()
                            }
                        },
                        popEnterTransition = {
                            val fromIdx = NAV_ITEMS.indexOfFirst { it.route == initialState.destination.route }
                            val toIdx = NAV_ITEMS.indexOfFirst { it.route == targetState.destination.route }
                            if (fromIdx != -1 && toIdx != -1 && fromIdx != toIdx) {
                                AcademicMotion.directionalTabEnterTransition(forward = toIdx > fromIdx)
                            } else {
                                AcademicMotion.tabEnterTransition()
                            }
                        },
                        popExitTransition = {
                            val fromIdx = NAV_ITEMS.indexOfFirst { it.route == initialState.destination.route }
                            val toIdx = NAV_ITEMS.indexOfFirst { it.route == targetState.destination.route }
                            if (fromIdx != -1 && toIdx != -1 && fromIdx != toIdx) {
                                AcademicMotion.directionalTabExitTransition(forward = toIdx > fromIdx)
                            } else {
                                AcademicMotion.tabExitTransition()
                            }
                        }
                    ) {
                        composable(CognivaRoutes.STUDY) {
                            StudyWorkspaceScreen(
                                sessions = sessions,
                                pendingAttachment = pendingAttachment,
                                pendingPdfPreview = pendingPdfPreview,
                                aiStatus = liveAiStatus,
                                aiNotice = liveAiCapabilityNotice,
                                isProcessing = isProcessing,
                                userDisplayName = userProfile.displayName,
                                userPhotoUrl = photoUrl,
                                defaultUniversity = userProfile.university,
                                defaultFaculty = userProfile.faculty,
                                onOpenProfile = { openProfile() },
                                onAttachUri = { ctx, uri -> viewModel.selectAttachmentUri(ctx, uri) },
                                onPhotoCapturedForEdit = { ctx, uri -> viewModel.openPhotoEditor(ctx, uri) },
                                onClearAttachment = { viewModel.clearAttachment() },
                                onStartSession = { text, disc, uni, fac, crs, attempt, checkWork ->
                                    viewModel.startNewSession(
                                        context = context,
                                        problemText = text,
                                        selectedDiscipline = disc,
                                        university = uni,
                                        faculty = fac,
                                        course = crs,
                                        studentAttemptText = attempt,
                                        isCheckMyWork = checkWork,
                                        launchSubtitle = crs?.takeIf { it.isNotBlank() } ?: disc?.label,
                                        returnRoute = CognivaRoutes.STUDY,
                                        onStarted = { navigateToTab(CognivaRoutes.TUTOR) },
                                        onCreated = { navigateToTab(CognivaRoutes.TUTOR) }
                                    )
                                },
                                onResumeSession = { sessionId ->
                                    viewModel.openSession(sessionId)
                                    navigateToTab(CognivaRoutes.TUTOR)
                                },
                                onDeleteSession = { sessionId ->
                                    viewModel.deleteSession(sessionId)
                                },
                                onCreateCourseClick = { viewModel.openCreateCourse() },
                                catalogCourses = catalogCourses,
                                catalogFaculties = catalogFaculties,
                                enrolledCourses = courses,
                                preferredFacultyIds = userProfile.preferredFacultyIds,
                                onOpenDirectoryWithFaculty = { facultyId ->
                                    viewModel.openCourseDirectory(facultyId)
                                },
                                onOpenEnrolledCourse = { enrolled ->
                                    viewModel.openCourseDetail(enrolled)
                                },
                                onCustomizeInterests = {
                                    viewModel.openOnboardingCustomizer()
                                },
                                dailyFocusSummary = dailyFocusSummary,
                                dailyStudyGoalState = dailyStudyGoalState,
                                dueReviewItems = dueSpacedRepetitionItems,
                                struggleProfiles = struggleProfiles,
                                revisionFrequency = revisionFrequency,
                                onSetDailyReviewGoal = { goal -> viewModel.setDailyReviewGoal(goal) },
                                onSetRevisionFrequency = { freq -> viewModel.setRevisionFrequency(freq) },
                                onGradeSpacedRepetition = { itemId, quality ->
                                    viewModel.gradeSpacedRepetitionItem(itemId, quality)
                                },
                                onEditSpacedRepetition = { itemId, front, back, hint ->
                                    viewModel.editSpacedRepetitionItem(itemId, front, back, hint)
                                },
                                onDismissSpacedRepetition = { itemId ->
                                    viewModel.dismissSpacedRepetitionItem(itemId)
                                },
                                onQuickRevisionQuiz = {
                                    viewModel.openQuickDailyRevisionQuiz()
                                },
                                onTargetedMistakeQuiz = { profile ->
                                    viewModel.openTargetedMistakeQuiz(profile)
                                },
                                reminderEnabled = reminderEnabled,
                                reminderHour = reminderHour,
                                reminderMinute = reminderMinute,
                                onUpdateStudyReminder = { enabled, hour, minute ->
                                    viewModel.setStudyReminder(enabled, hour, minute)
                                },
                                formulaCount = formulaSheetEntries.size,
                                bookmarkCount = bookmarkedLessons.size,
                                onOpenFormulaSheet = { tab ->
                                    formulaSheetInitialTab = tab
                                    isFormulaSheetOpen = true
                                },
                                onStartTimedExam = {
                                    viewModel.openTimedExamPracticeQuiz()
                                }
                            )
                        }

                        composable(CognivaRoutes.TUTOR) {
                            val activeSessionSourceLabel = remember(
                                activeSession?.activeKnowledgeComponentId,
                                activeSession?.course,
                                knowledgeComponents
                            ) {
                                val matchedKc = activeSession?.activeKnowledgeComponentId?.let { kcId ->
                                    knowledgeComponents.firstOrNull { it.id == kcId }
                                }
                                TutoringFlowSupport.resolveSourceBadgeLabel(
                                    course = activeSession?.course,
                                    knowledgeComponent = matchedKc
                                )
                            }
                            TutoringWorkspaceScreen(
                                session = activeSession,
                                steps = activeSteps,
                                dialogue = activeDialogue,
                                isProcessing = isProcessing,
                                stepChoices = activeStepChoices,
                                isGeneratingChoices = isGeneratingChoices,
                                isGeneratingSimilar = isGeneratingSimilar,
                                isCheckingScratchWork = isCheckingScratchWork,
                                scratchWorkResult = scratchWorkResult,
                                scratchWorkPhotoUri = scratchWorkPhotoUri,
                                onCheckScratchWorkPhoto = { sid, uriString ->
                                    viewModel.gradeTutoringScratchWork(context, sid, uriString)
                                },
                                onDismissScratchWorkResult = {
                                    viewModel.clearScratchWorkResult()
                                },
                                pendingLaunch = pendingTutorSession,
                                sourceBadgeLabel = activeSessionSourceLabel,
                                onCancelPendingLaunch = {
                                    val previous = viewModel.dismissPendingTutorSession(restoreOverlay = true)
                                    val returnRoute = previous?.returnRoute
                                    if (returnRoute != null && returnRoute != CognivaRoutes.TUTOR) {
                                        navigateToTab(returnRoute)
                                    } else if (previous?.restoresOverlay == false && activeSession == null) {
                                        navigateToTab(CognivaRoutes.STUDY)
                                    }
                                },
                                onConfirmProblem = { sid, text, disc ->
                                    viewModel.confirmProblemStatement(sid, text, disc)
                                },
                                onSubmitResponse = { sid, text ->
                                    viewModel.submitStudentResponse(sid, text)
                                },
                                onRetryResponse = { sid, text ->
                                    viewModel.retryStudentResponse(sid, text)
                                },
                                onRetryPlan = { sid ->
                                    viewModel.retrySessionPlan(sid)
                                },
                                onToggleStepChoices = { sid ->
                                    viewModel.toggleOrLoadStepChoices(sid)
                                },
                                onSelectChoice = { sid, choiceLabel ->
                                    viewModel.submitChoiceResponse(sid, choiceLabel)
                                },
                                onDismissChoices = {
                                    activeSession?.id?.let { viewModel.toggleOrLoadStepChoices(it) }
                                },
                                onRevealStep = { sid ->
                                    viewModel.revealCurrentStep(sid)
                                },
                                onRevealNextWorkedStep = { sid ->
                                    viewModel.revealNextWorkedStep(sid)
                                },
                                onSetTutoringMode = { sid, mode ->
                                    viewModel.setTutoringMode(sid, mode)
                                },
                                onRequestWhyClarification = { sid, q ->
                                    viewModel.requestWhyClarification(sid, q)
                                },
                                onRequestHint = { sid ->
                                    viewModel.requestNextHint(sid)
                                },
                                onClarifySpecificStep = { sid, idx, q ->
                                    viewModel.clarifyStepReadOnly(sid, idx, q)
                                },
                                onDisputeStep = { sid, idx, concern ->
                                    viewModel.disputeStep(sid, idx, concern)
                                },
                                onRegenerateStep = { sid, idx ->
                                    viewModel.regenerateStep(sid, idx)
                                },
                                onTrySimilarProblem = { sid, challenge ->
                                    viewModel.launchSimilarProblemFromSession(
                                        context = context,
                                        sessionId = sid,
                                        increaseChallenge = challenge,
                                        university = userProfile.university.takeIf { it.isNotBlank() },
                                        faculty = userProfile.faculty.takeIf { it.isNotBlank() },
                                        launchLabel = if (challenge) "Challenge Practice Problem" else "Similar Practice Problem",
                                        launchSubtitle = activeSession?.discipline,
                                        returnRoute = CognivaRoutes.TUTOR,
                                        onStarted = { navigateToTab(CognivaRoutes.TUTOR) },
                                        onCreated = { navigateToTab(CognivaRoutes.TUTOR) }
                                    )
                                },
                                onNavigateToStudy = { navigateToTab(CognivaRoutes.STUDY) },
                                onNavigateToProgress = { navigateToTab(CognivaRoutes.PROGRESS) },
                                sessions = sessions,
                                onCloseSession = {
                                    ttsManager.stop(hideBar = true)
                                    viewModel.closeActiveSession()
                                },
                                onOpenSession = { sessionId -> viewModel.openSession(sessionId) },
                                onNewProblem = {
                                    ttsManager.stop(hideBar = true)
                                    viewModel.closeActiveSession()
                                    navigateToTab(CognivaRoutes.STUDY)
                                },
                                onViewMastery = {
                                    ttsManager.stop(hideBar = true)
                                    viewModel.closeActiveSession()
                                    navigateToTab(CognivaRoutes.PROGRESS)
                                },
                                ttsManager = ttsManager
                            )
                        }

                        composable(CognivaRoutes.KNOWLEDGE) {
                            KnowledgeBaseScreen(
                                knowledgeComponents = knowledgeComponents,
                                courses = courses,
                                aiAvailable = liveAiAvailable,
                                isExtracting = isExtractingKnowledge,
                                isGeneratingSimilar = isGeneratingSimilar,
                                userDisplayName = userProfile.displayName,
                                userPhotoUrl = photoUrl,
                                defaultUniversity = userProfile.university,
                                defaultFaculty = userProfile.faculty,
                                onOpenProfile = { openProfile() },
                                onOpenDirectoryClick = { viewModel.openCourseDirectory() },
                                onCreateCourseClick = { viewModel.openCreateCourse() },
                                onOpenCourseClick = { course -> viewModel.openCourseDetail(course) },
                                onAddCustomEntry = { uni, fac, crs, disc, top, name, def, form, cond, src ->
                                    viewModel.addCustomKnowledgeEntry(
                                        university = uni,
                                        faculty = fac,
                                        course = crs,
                                        discipline = disc,
                                        topic = top,
                                        conceptName = name,
                                        definition = def,
                                        formula = form,
                                        applicableConditions = cond,
                                        sourceReference = src
                                    )
                                },
                                onExtractFromNotes = { ctx, noteText, imgUri, disc, uni, fac, crs, src, onComplete ->
                                    viewModel.extractKnowledgeFromNotes(
                                        context = ctx,
                                        noteText = noteText,
                                        imageUriString = imgUri,
                                        discipline = disc,
                                        university = uni,
                                        faculty = fac,
                                        course = crs,
                                        sourceReference = src,
                                        onComplete = onComplete
                                    )
                                },
                                onDeleteConcept = { id ->
                                    viewModel.deleteKnowledgeComponent(id)
                                },
                                onPracticeConcept = { kc ->
                                    val disc = Discipline.entries.firstOrNull {
                                        it.label.equals(kc.discipline, ignoreCase = true)
                                    }
                                    viewModel.startNewSession(
                                        context = context,
                                        problemText = "Guide me through applying ${kc.conceptName}: ${kc.workedExample}",
                                        selectedDiscipline = disc,
                                        university = kc.university ?: userProfile.university.takeIf { it.isNotBlank() },
                                        faculty = kc.faculty ?: userProfile.faculty.takeIf { it.isNotBlank() },
                                        course = kc.course,
                                        launchLabel = kc.conceptName,
                                        launchSubtitle = kc.course ?: kc.topic,
                                        returnRoute = CognivaRoutes.KNOWLEDGE,
                                        onStarted = { navigateToTab(CognivaRoutes.TUTOR) },
                                        onCreated = { navigateToTab(CognivaRoutes.TUTOR) }
                                    )
                                },
                                onTryTransferConcept = { kc, onDone ->
                                    viewModel.launchSimilarProblemFromConcept(
                                        context = context,
                                        kc = kc,
                                        increaseChallenge = false,
                                        university = kc.university ?: userProfile.university.takeIf { it.isNotBlank() },
                                        faculty = kc.faculty ?: userProfile.faculty.takeIf { it.isNotBlank() },
                                        launchLabel = kc.conceptName,
                                        launchSubtitle = kc.course ?: "Transfer Practice",
                                        returnRoute = CognivaRoutes.KNOWLEDGE,
                                        onStarted = {
                                            onDone()
                                            navigateToTab(CognivaRoutes.TUTOR)
                                        },
                                        onCreated = { navigateToTab(CognivaRoutes.TUTOR) }
                                    )
                                },
                                onStartConceptDrill = { kc ->
                                    val disc = Discipline.entries.firstOrNull {
                                        it.label.equals(kc.discipline, ignoreCase = true)
                                    }
                                    viewModel.startDrill(
                                        drillType = DrillType.ACTIVE_RECALL,
                                        knowledgeComponentId = kc.id,
                                        discipline = disc
                                    )
                                }
                            )
                        }

                        composable(CognivaRoutes.PROGRESS) {
                            ProgressDashboardScreen(
                                sessions = sessions,
                                attempts = learningAttempts,
                                conceptMastery = conceptMastery,
                                recommendations = recommendations,
                                auditLogs = auditLogs,
                                aiStatus = liveAiStatus,
                                userDisplayName = userProfile.displayName,
                                userPhotoUrl = photoUrl,
                                onOpenProfile = { openProfile() },
                                onLaunchRecommendedPrompt = { prompt ->
                                    viewModel.startNewSession(
                                        context = context,
                                        problemText = prompt,
                                        selectedDiscipline = null,
                                        university = userProfile.university.takeIf { it.isNotBlank() },
                                        faculty = userProfile.faculty.takeIf { it.isNotBlank() },
                                        course = null,
                                        launchSubtitle = "Recommended Practice",
                                        returnRoute = CognivaRoutes.PROGRESS,
                                        onStarted = { navigateToTab(CognivaRoutes.TUTOR) },
                                        onCreated = { navigateToTab(CognivaRoutes.TUTOR) }
                                    )
                                },
                                onStartMistakeDrill = { misconception ->
                                    viewModel.startDrill(
                                        drillType = DrillType.SPOT_THE_ERROR,
                                        targetMisconception = misconception
                                    )
                                },
                                onStartConceptDrill = { kcId ->
                                    viewModel.startDrill(
                                        drillType = DrillType.ACTIVE_RECALL,
                                        knowledgeComponentId = kcId
                                    )
                                },
                                onStartAdaptiveQuiz = {
                                    viewModel.openMasteryPracticeQuiz()
                                },
                                onStartTimedExam = {
                                    viewModel.openTimedExamPracticeQuiz()
                                },
                                dailyStudyGoalState = dailyStudyGoalState,
                                onSetDailyReviewGoal = { goal -> viewModel.setDailyReviewGoal(goal) },
                                struggleProfiles = struggleProfiles,
                                dueReviewItems = dueSpacedRepetitionItems,
                                totalSpacedRepetitionItems = spacedRepetitionItems.size,
                                onGradeSpacedRepetition = { itemId, quality ->
                                    viewModel.gradeSpacedRepetitionItem(itemId, quality)
                                },
                                onEditSpacedRepetition = { itemId, front, back, hint ->
                                    viewModel.editSpacedRepetitionItem(itemId, front, back, hint)
                                },
                                onDismissSpacedRepetition = { itemId ->
                                    viewModel.dismissSpacedRepetitionItem(itemId)
                                },
                                onPracticeStruggleConcept = { profile ->
                                    viewModel.practiceStruggleConcept(profile)
                                }
                            )
                        }

                        composable(
                            route = CognivaRoutes.PROFILE,
                            enterTransition = { AcademicMotion.profileEnterTransition() },
                            exitTransition = { AcademicMotion.profileExitTransition() },
                            popEnterTransition = { AcademicMotion.tabEnterTransition() },
                            popExitTransition = { AcademicMotion.profileExitTransition() }
                        ) {
                            val independentSolves = sessions.count {
                                it.sessionState == SessionState.SESSION_COMPLETED.name && it.independentCompleted
                            }
                            val eligibleIndependent = learningAttempts.filter { it.isEligibleIndependent }
                            val accuracyPct = if (eligibleIndependent.isNotEmpty()) {
                                (eligibleIndependent.count { it.isCorrect }.toDouble() / eligibleIndependent.size) * 100.0
                            } else {
                                null
                            }

                            ProfileScreen(
                                profileState = userProfile,
                                email = email,
                                photoUrl = photoUrl,
                                themeMode = themeMode,
                                aiStatus = liveAiStatus,
                                aiNotice = liveAiCapabilityNotice,
                                totalSessions = sessions.size,
                                independentSolves = independentSolves,
                                savedConceptsCount = knowledgeComponents.size,
                                independentAccuracyPct = accuracyPct,
                                onBack = { navController.popBackStack() },
                                onSelectTheme = onSelectTheme,
                                onSaveAcademicProfile = { name, uni, fac, onDone ->
                                    viewModel.updateAcademicProfile(name, uni, fac, onDone)
                                },
                                onRefreshCloudSync = { viewModel.refreshCloudProfile() },
                                onClearTemporaryCache = { viewModel.clearTemporaryCache(context) },
                                onNavigateToProgress = {
                                    navController.popBackStack()
                                    navigateToTab(CognivaRoutes.PROGRESS)
                                },
                                onOpenAdminStudio = {
                                    navController.popBackStack()
                                    viewModel.openAdminStudio()
                                },
                                onSignOut = {
                                    signOutUser(
                                        credentialManager = credentialManager,
                                        scope = scope
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }

        if (photoCaptureState !is PhotoCaptureFlowState.Idle) {
            ProblemCaptureOverlay(
                flowState = photoCaptureState,
                isStartingSession = isProcessing,
                onCancel = { viewModel.cancelPhotoCaptureFlow() },
                onCropConfirmed = { croppedUri, sourceUri, displayName ->
                    viewModel.submitCroppedPhotoForAnalysis(
                        context = context,
                        croppedUri = croppedUri,
                        sourceUri = sourceUri,
                        displayName = displayName
                    )
                },
                onReCrop = { viewModel.reopenCropFromReview() },
                onRetryAnalysis = { viewModel.retryPhotoAnalysis(context) },
                onSwitchToManual = { viewModel.switchCaptureToManualReview() },
                onConfirmProblem = { confirmedText, discipline, croppedUri, displayName, extractionStatus, attemptText, checkWork ->
                    viewModel.confirmAnalyzedProblemAndStart(
                        context = context,
                        confirmedText = confirmedText,
                        discipline = discipline,
                        croppedUri = croppedUri,
                        displayName = displayName,
                        extractionStatus = extractionStatus,
                        university = userProfile.university.takeIf { it.isNotBlank() },
                        faculty = userProfile.faculty.takeIf { it.isNotBlank() },
                        course = null,
                        studentAttemptText = attemptText,
                        isCheckMyWork = checkWork,
                        onCreated = { navigateToTab(CognivaRoutes.TUTOR) }
                    )
                }
            )
        }

        ActiveRecallDrillOverlay(
            drillState = drillState,
            onDismiss = { viewModel.dismissDrill() },
            onSelectOption = { optId -> viewModel.selectDrillOption(optId) },
            onUpdateExplanation = { text -> viewModel.updateDrillExplanation(text) },
            onSubmitAnswer = { viewModel.submitDrillAnswer() },
            onNextDrill = { viewModel.nextDrillQuestion() },
            onLaunchFullSession = { prompt ->
                val originRoute = currentRoute.takeIf {
                    it == CognivaRoutes.STUDY ||
                        it == CognivaRoutes.TUTOR ||
                        it == CognivaRoutes.KNOWLEDGE ||
                        it == CognivaRoutes.PROGRESS
                } ?: CognivaRoutes.STUDY
                viewModel.dismissDrill()
                viewModel.startNewSession(
                    context = context,
                    problemText = prompt,
                    selectedDiscipline = null,
                    university = userProfile.university.takeIf { it.isNotBlank() },
                    faculty = userProfile.faculty.takeIf { it.isNotBlank() },
                    course = null,
                    launchSubtitle = "From Active Recall Drill",
                    returnRoute = originRoute,
                    onStarted = { navigateToTab(CognivaRoutes.TUTOR) },
                    onCreated = { navigateToTab(CognivaRoutes.TUTOR) }
                )
            }
        )

        CreateCourseOverlay(
            state = courseFlowState,
            onClose = { viewModel.closeCourseFlow() },
            onSubmitPrompt = { ctx, prompt, attachment, depth, unitScope ->
                viewModel.submitCoursePrompt(ctx, prompt, attachment, depth, unitScope)
            },
            onChangeCourseSize = { ctx, newDepth, newUnitScope ->
                viewModel.changeCourseSize(ctx, newDepth, newUnitScope)
            },
            onToggleSkill = { uIdx, sIdx ->
                viewModel.toggleCurriculumSkill(uIdx, sIdx)
            },
            onToggleUnit = { uIdx ->
                viewModel.toggleCurriculumUnit(uIdx)
            },
            onRenameUnit = { uIdx, newTitle ->
                viewModel.renameCurriculumUnit(uIdx, newTitle)
            },
            onRenameCourseTitle = { newTitle ->
                viewModel.renameCourseTitle(newTitle)
            },
            onMoveUnit = { uIdx, direction ->
                viewModel.moveCurriculumUnit(uIdx, direction)
            },
            onRefineOutline = { ctx, instruction ->
                viewModel.refineCourseOutline(ctx, instruction)
            },
            onFinalizeCourse = {
                viewModel.finalizeAndSaveCourse()
            }
        )

        val overlayTargetState = if (courseFlowState is CourseGenerationFlowState.AdminStudio && !userProfile.isAdmin) {
            CourseGenerationFlowState.Idle
        } else {
            courseFlowState
        }

        AnimatedContent(
            targetState = overlayTargetState,
            contentKey = { state ->
                when (state) {
                    is CourseGenerationFlowState.CourseDetail -> "detail_${state.course.id}"
                    is CourseGenerationFlowState.LessonReader -> "lesson_${state.course.id}"
                    is CourseGenerationFlowState.FlashcardReview -> "flashcards_${state.course.id}"
                    is CourseGenerationFlowState.DirectoryBrowser -> "directory"
                    is CourseGenerationFlowState.AdminStudio -> "admin"
                    else -> "none"
                }
            },
            transitionSpec = { AcademicMotion.overlayContentTransform() },
            label = "cogniva_overlay_transition"
        ) { activeOverlay ->
            when (activeOverlay) {
                is CourseGenerationFlowState.CourseDetail -> {
                    val detailCourse = activeOverlay.course
                    CourseDetailOverlay(
                        course = detailCourse,
                        onBack = { viewModel.closeCourseFlow() },
                        onContinueLearning = { course ->
                            viewModel.openContinueLearningLesson(course)
                        },
                        onReadLesson = { unitIdx, skillIdx ->
                            viewModel.openCourseSkillLesson(detailCourse, unitIdx, skillIdx)
                        },
                        onOpenUnitFlashcards = { unitIdx ->
                            viewModel.openUnitFlashcards(detailCourse, unitIdx)
                        },
                        onOpenUnitPracticeQuiz = { unitIdx ->
                            viewModel.openUnitPracticeQuiz(detailCourse, unitIdx)
                        },
                        onToggleSkillMastery = { courseId, skillId ->
                            viewModel.toggleCourseSkillMastery(courseId, skillId)
                        },
                        onPracticeSkill = { skillTitle, discipline ->
                            launchPracticeFromCourse(
                                sourceOverlay = activeOverlay,
                                skillTitle = skillTitle,
                                courseTitle = detailCourse.courseTitle,
                                discipline = discipline
                            )
                        },
                        onDrillSkill = { skillTitle, kcId, discipline ->
                            val resolvedKcId = kcId ?: knowledgeComponents.firstOrNull {
                                it.conceptName.equals(skillTitle, ignoreCase = true)
                            }?.id
                            viewModel.closeCourseFlow()
                            viewModel.startDrill(
                                drillType = DrillType.ACTIVE_RECALL,
                                knowledgeComponentId = resolvedKcId,
                                discipline = discipline
                            )
                        },
                        onViewKnowledgeComponent = { _ ->
                            viewModel.closeCourseFlow()
                            navigateToTab(CognivaRoutes.KNOWLEDGE)
                        },
                        onDeleteCourse = { courseId ->
                            viewModel.deleteCourse(courseId)
                        }
                    )
                }
                is CourseGenerationFlowState.LessonReader -> {
                    val lessonChatMap by viewModel.lessonChatMessagesBySkill.collectAsStateWithLifecycle()
                    val isLessonChatStreaming by viewModel.isLessonChatStreaming.collectAsStateWithLifecycle()
                    val lessonChatError by viewModel.lessonChatError.collectAsStateWithLifecycle()
                    val checkpointStatesMap by viewModel.checkpointStatesBySkill.collectAsStateWithLifecycle()
                    val activeExampleIntentMap by viewModel.activeExampleIntentBySkill.collectAsStateWithLifecycle()
                    val exampleErrorMap by viewModel.exampleErrorBySkill.collectAsStateWithLifecycle()
                    val lessonMisconceptionsMap by viewModel.lessonMisconceptionsBySkill.collectAsStateWithLifecycle()
                    val activeSkillId = activeOverlay.currentSkill?.id.orEmpty()

                    CourseLessonOverlay(
                        state = activeOverlay,
                        lessonChatMessages = lessonChatMap[activeSkillId].orEmpty(),
                        isLessonChatStreaming = isLessonChatStreaming,
                        lessonChatError = lessonChatError,
                        checkpointStates = checkpointStatesMap[activeSkillId].orEmpty(),
                        activeExampleIntent = activeExampleIntentMap[activeSkillId],
                        exampleGenerationError = exampleErrorMap[activeSkillId],
                        recentMisconceptions = lessonMisconceptionsMap[activeSkillId].orEmpty(),
                        onGenerateExample = { intent -> viewModel.generateAdditionalLessonExample(intent) },
                        onClearExampleError = { viewModel.clearExampleGenerationError(activeSkillId) },
                        onSelectCheckpointChoice = { qId, idx ->
                            viewModel.selectCheckpointChoice(activeSkillId, qId, idx)
                        },
                        onUpdateCheckpointText = { qId, text ->
                            viewModel.updateCheckpointText(activeSkillId, qId, text)
                        },
                        onToggleCheckpointHint = { qId ->
                            viewModel.toggleCheckpointHint(activeSkillId, qId)
                        },
                        onSubmitCheckpointAnswer = { question ->
                            viewModel.submitCheckpointAttempt(question)
                        },
                        onResetCheckpointAttempt = { qId ->
                            viewModel.resetCheckpointAttempt(activeSkillId, qId)
                        },
                        onSendLessonChat = { msg -> viewModel.sendLessonChatMessage(msg) },
                        onStopLessonChat = { viewModel.stopLessonChatStreaming() },
                        onClearLessonChat = { viewModel.clearLessonChat(activeSkillId) },
                        onRetryLessonChat = { viewModel.retryLastLessonChatMessage() },
                        onBack = {
                            ttsManager.stop(hideBar = true)
                            viewModel.backFromLessonReader()
                        },
                        onNavigateSkill = { delta ->
                            ttsManager.stop(hideBar = true)
                            viewModel.navigateLessonSkill(delta)
                        },
                        onRetryLesson = { viewModel.retryOrRegenerateCourseSkillLesson(forceRegenerate = false) },
                        onRegenerateLesson = { viewModel.retryOrRegenerateCourseSkillLesson(forceRegenerate = true) },
                        onToggleMastery = { courseId, skillId ->
                            viewModel.toggleCourseSkillMastery(courseId, skillId)
                        },
                        onSetMastery = { courseId, skillId, isMastered ->
                            viewModel.setCourseSkillMastery(courseId, skillId, isMastered)
                        },
                        onPracticeSkill = { skillTitle, discipline ->
                            launchPracticeFromCourse(
                                sourceOverlay = activeOverlay,
                                skillTitle = skillTitle,
                                courseTitle = activeOverlay.course.courseTitle,
                                discipline = discipline
                            )
                        },
                        onDrillSkill = { skillTitle, discipline ->
                            val resolvedKcId = knowledgeComponents.firstOrNull {
                                it.conceptName.equals(skillTitle, ignoreCase = true)
                            }?.id
                            ttsManager.stop(hideBar = true)
                            viewModel.closeCourseFlow()
                            viewModel.startDrill(
                                drillType = DrillType.ACTIVE_RECALL,
                                knowledgeComponentId = resolvedKcId,
                                discipline = discipline
                            )
                        },
                        onOpenPracticeQuiz = {
                            ttsManager.stop(hideBar = true)
                            viewModel.openLessonPracticeQuiz(
                                course = activeOverlay.course,
                                unitIndex = activeOverlay.unitIndex,
                                skillIndex = activeOverlay.skillIndex
                            )
                        },
                        isBookmarked = run {
                            val unitId = activeOverlay.currentUnit?.id
                            val skillId = activeOverlay.currentSkill?.id
                            if (unitId != null && skillId != null) {
                                FormulaAndBookmarksEngine.buildLessonKey(
                                    activeOverlay.course.id,
                                    unitId,
                                    skillId
                                ) in bookmarkedLessonKeys
                            } else false
                        },
                        onToggleBookmark = {
                            val unitId = activeOverlay.currentUnit?.id
                            val skillId = activeOverlay.currentSkill?.id
                            if (unitId != null && skillId != null) {
                                viewModel.toggleLessonBookmark(activeOverlay.course.id, unitId, skillId)
                            }
                        },
                        ttsManager = ttsManager
                    )
                }
                is CourseGenerationFlowState.FlashcardReview -> {
                    CourseFlashcardsOverlay(
                        state = activeOverlay,
                        onBack = { viewModel.backFromFlashcardReview() },
                        onFlipCard = { viewModel.flipFlashcard() },
                        onToggleHint = { viewModel.toggleFlashcardHint() },
                        onGradeCard = { gotIt -> viewModel.gradeFlashcard(gotIt) },
                        onShuffleDeck = { viewModel.shuffleFlashcardDeck() },
                        onRestartDeck = { missedOnly, shuffled ->
                            viewModel.restartFlashcardDeck(missedOnly = missedOnly, shuffled = shuffled)
                        },
                        onRetryDeck = { viewModel.retryOrRegenerateUnitFlashcards(forceRegenerate = false) },
                        onRegenerateDeck = { viewModel.retryOrRegenerateUnitFlashcards(forceRegenerate = true) },
                        onPracticeSkill = { skillTitle, discipline ->
                            launchPracticeFromCourse(
                                sourceOverlay = activeOverlay,
                                skillTitle = skillTitle,
                                courseTitle = activeOverlay.course.courseTitle,
                                discipline = discipline
                            )
                        }
                    )
                }
                is CourseGenerationFlowState.DirectoryBrowser -> {
                    StemCourseDirectoryOverlay(
                        faculties = catalogFaculties,
                        courses = catalogCourses,
                        enrolledCourses = courses,
                        isLoading = isCatalogLoading,
                        catalogError = catalogError,
                        isEnrolling = isEnrollingInCourse,
                        onLoadPublishedVersionPreview = { courseId, versionId ->
                            viewModel.loadPublishedVersionPreview(courseId, versionId)
                        },
                        onEnrollCourse = { catalogCourse, onDone ->
                            viewModel.enrollInCatalogCourse(catalogCourse, onDone)
                        },
                        onUpdateEnrolledCourse = { enrolled, catalogCourse, onDone ->
                            viewModel.updateEnrolledCourse(enrolled, catalogCourse, onDone)
                        },
                        onOpenEnrolledCourse = { enrolled ->
                            viewModel.openCourseDetail(enrolled)
                        },
                        onCreateCustomCourseClick = {
                            viewModel.openCreateCourse()
                        },
                        onBack = { viewModel.closeCourseFlow() },
                        initialFacultyId = directoryInitialFacultyId
                    )
                }
                is CourseGenerationFlowState.AdminStudio -> {
                    if (userProfile.isAdmin) {
                        AdminStudioOverlay(
                            faculties = catalogFaculties,
                            courses = catalogCourses,
                            analyticsByCourse = catalogAnalytics,
                            isAiAvailable = liveAiAvailable,
                            aiEngineConfig = aiEngineConfig,
                            aiConfigSyncError = aiEngineSyncError,
                            isAiConfigLoaded = isAiEngineConfigLoaded,
                            dailyAiUsage = dailyAiUsage,
                            providerScanStates = providerScanStates,
                            connectionTestStates = connectionTestStates,
                            isSavingAiConfig = isSavingAiEngineConfig,
                            aiConfigSaveStatus = aiEngineSaveStatus,
                            aiConfigSaveIsError = aiEngineSaveIsError,
                            onScanProviderModels = { provider -> viewModel.scanProviderModels(provider) },
                            onTestModelConnection = { provider, modelId ->
                                viewModel.testModelConnection(provider, modelId)
                            },
                            onSaveAiEngineConfig = { cfg, onComplete ->
                                viewModel.saveAiEngineConfig(cfg, onComplete)
                            },
                            onBack = { viewModel.closeCourseFlow() },
                            onSaveFaculty = { faculty, isNew -> viewModel.adminSaveFaculty(faculty, isNew) },
                            onArchiveFaculty = { id, archived -> viewModel.adminArchiveFaculty(id, archived) },
                            onSaveCourse = { course, isNew -> viewModel.adminSaveCourse(course, isNew) },
                            onArchiveCourse = { id, archived -> viewModel.adminArchiveCourse(id, archived) },
                            onSetCoursePublished = { course, publish -> viewModel.adminSetCoursePublished(course, publish) },
                            onLoadCurriculumVersions = { courseId -> viewModel.adminLoadCurriculumVersions(courseId) },
                            onGenerateDraftCurriculum = { course, depth, unitScope, existingOutlineContext ->
                                viewModel.adminGenerateDraftCurriculum(course, depth, unitScope, existingOutlineContext)
                            },
                            onSaveDraftCurriculum = { courseId, verId, verNum, modules, by ->
                                viewModel.adminSaveDraftCurriculum(courseId, verId, verNum, modules, by)
                            },
                            onPublishCurriculum = { courseId, draftId, verNum, modules, by ->
                                viewModel.adminPublishCurriculum(courseId, draftId, verNum, modules, by)
                            },
                            onRefreshCourseAnalytics = { courseId -> viewModel.adminRefreshCourseAnalytics(courseId) }
                        )
                    }
                }
                else -> Unit
            }
        }

        PracticeQuizOverlay(
            state = practiceQuizState,
            onDismiss = { viewModel.practiceQuizController.dismiss() },
            onSelectMode = { mode -> viewModel.practiceQuizController.updateMode(mode) },
            onSelectQuestionCount = { count -> viewModel.practiceQuizController.updateQuestionCount(count) },
            onSelectQuestionType = { type -> viewModel.practiceQuizController.updateQuestionType(type) },
            onStartQuiz = { viewModel.practiceQuizController.startQuiz() },
            onSelectOption = { optId -> viewModel.practiceQuizController.selectOption(optId) },
            onUpdateWrittenAnswer = { text -> viewModel.practiceQuizController.updateWrittenAnswer(text) },
            onRevealHint = { viewModel.practiceQuizController.revealHint() },
            onSubmitAnswer = { viewModel.practiceQuizController.submitCurrentAnswer() },
            onNextQuestion = { viewModel.practiceQuizController.nextQuestion() },
            onJumpToQuestion = { index -> viewModel.practiceQuizController.goToQuestion(index) },
            onSubmitExam = { viewModel.practiceQuizController.submitExam() },
            onRetryGeneration = { viewModel.practiceQuizController.retryCurrentGeneration() },
            onMarkLessonMastered = { viewModel.practiceQuizController.markLessonMastered() },
            onRetakeQuiz = { viewModel.practiceQuizController.retakeQuiz() },
            onPracticeInTutor = { topic, discipline ->
                val originRoute = currentRoute.takeIf {
                    it == CognivaRoutes.STUDY ||
                        it == CognivaRoutes.TUTOR ||
                        it == CognivaRoutes.KNOWLEDGE ||
                        it == CognivaRoutes.PROGRESS
                } ?: CognivaRoutes.STUDY
                viewModel.practiceQuizController.dismiss()
                if (courseFlowState !is CourseGenerationFlowState.Idle) {
                    viewModel.closeCourseFlow()
                }
                viewModel.startNewSession(
                    context = context,
                    problemText = "Guide me step-by-step through $topic",
                    selectedDiscipline = discipline,
                    university = userProfile.university.takeIf { it.isNotBlank() },
                    faculty = userProfile.faculty.takeIf { it.isNotBlank() },
                    course = null,
                    launchSubtitle = "From Practice Quiz Review",
                    returnRoute = originRoute,
                    onStarted = { navigateToTab(CognivaRoutes.TUTOR) },
                    onCreated = { navigateToTab(CognivaRoutes.TUTOR) }
                )
            }
        )

        if (showOnboarding) {
            OnboardingScreen(
                displayName = userProfile.displayName,
                faculties = catalogFaculties,
                courses = catalogCourses,
                isCatalogLoading = isCatalogLoading,
                catalogError = catalogError,
                initialSelectedFacultyIds = userProfile.preferredFacultyIds,
                initialStartAction = userProfile.preferredStartAction,
                isSaving = isSavingOnboarding,
                isCustomizingExisting = isCustomizingInterests,
                onSkip = {
                    viewModel.skipOnboarding {
                        navigateToTab(CognivaRoutes.STUDY)
                    }
                },
                onComplete = { selectedIds, startAction ->
                    viewModel.completeOnboarding(selectedIds, startAction) { action, ids, wasCustomizing ->
                        if (!wasCustomizing) {
                            when (action) {
                                OnboardingStartAction.SOLVE_PROBLEM -> {
                                    navigateToTab(CognivaRoutes.STUDY)
                                }
                                OnboardingStartAction.BROWSE_COURSES -> {
                                    navigateToTab(CognivaRoutes.KNOWLEDGE)
                                    viewModel.openCourseDirectory(ids.firstOrNull())
                                }
                                OnboardingStartAction.CREATE_COURSE -> {
                                    navigateToTab(CognivaRoutes.KNOWLEDGE)
                                    viewModel.openCreateCourse()
                                }
                            }
                        }
                    }
                }
            )
        }

        if (isFormulaSheetOpen) {
            FormulaSheetDialog(
                formulas = formulaSheetEntries,
                bookmarks = bookmarkedLessons,
                initialTab = formulaSheetInitialTab,
                onOpenFormulaLesson = { courseId, unitIndex, skillIndex ->
                    val targetCourse = courses.firstOrNull { it.id == courseId }
                    if (targetCourse != null) {
                        isFormulaSheetOpen = false
                        viewModel.openCourseSkillLesson(targetCourse, unitIndex, skillIndex)
                    }
                },
                onOpenBookmarkedLesson = { entry ->
                    val targetCourse = courses.firstOrNull { it.id == entry.courseId }
                    if (targetCourse != null) {
                        isFormulaSheetOpen = false
                        viewModel.openCourseSkillLesson(targetCourse, entry.unitIndex, entry.skillIndex)
                    }
                },
                onRemoveBookmark = { entry ->
                    viewModel.toggleLessonBookmark(entry.courseId, entry.unitId, entry.skillId)
                },
                onDismiss = { isFormulaSheetOpen = false }
            )
        }
    }
}
