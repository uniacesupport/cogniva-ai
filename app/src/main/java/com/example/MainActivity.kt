package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.domain.model.Discipline
import com.example.firebase.AuthScreen
import com.example.firebase.configureAppCheck
import com.example.firebase.signOutUser
import com.example.ui.screens.KnowledgeBaseScreen
import com.example.ui.screens.ProgressDashboardScreen
import com.example.ui.screens.StudyWorkspaceScreen
import com.example.ui.screens.TutoringWorkspaceScreen
import com.example.ui.theme.CognivaTheme
import com.example.ui.viewmodel.CognivaViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

object CognivaRoutes {
    const val STUDY = "study"
    const val TUTOR = "tutor"
    const val KNOWLEDGE = "knowledge"
    const val PROGRESS = "progress"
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
        setContent {
            CognivaTheme {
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
                            email = user.email
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CognivaAppRoot(
    currentUserId: String,
    displayName: String?,
    email: String?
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

    val activeSession by viewModel.activeSession.collectAsStateWithLifecycle()
    val activeSteps by viewModel.activeSteps.collectAsStateWithLifecycle()
    val activeDialogue by viewModel.activeDialogue.collectAsStateWithLifecycle()

    val pendingAttachment by viewModel.pendingAttachment.collectAsStateWithLifecycle()
    val pendingPdfPreview by viewModel.pendingPdfPreview.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isProcessing by viewModel.isProcessing.collectAsStateWithLifecycle()
    val activeStepChoices by viewModel.activeStepChoices.collectAsStateWithLifecycle()
    val isGeneratingChoices by viewModel.isGeneratingChoices.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val isFullScreenTutor = currentRoute == CognivaRoutes.TUTOR && activeSession != null

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp && !isFullScreenTutor

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = if (isFullScreenTutor) {
                WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            } else {
                WindowInsets.safeDrawing
            },
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                if (!isFullScreenTutor) {
                    TopAppBar(
                        title = {
                            Column {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val scholarSubtitle = displayName?.takeIf { it.isNotBlank() }
                                    ?: email?.takeIf { it.isNotBlank() }
                                if (scholarSubtitle != null) {
                                    Text(
                                        text = scholarSubtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = {
                                    signOutUser(
                                        credentialManager = credentialManager,
                                        scope = scope
                                    )
                                },
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("sign_out_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Logout,
                                    contentDescription = "Sign out of Google account"
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    )
                }
            },
            bottomBar = {
                if (!useRail && !isFullScreenTutor) {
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
                if (useRail) {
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
                        startDestination = CognivaRoutes.STUDY
                    ) {
                        composable(CognivaRoutes.STUDY) {
                            StudyWorkspaceScreen(
                                sessions = sessions,
                                pendingAttachment = pendingAttachment,
                                pendingPdfPreview = pendingPdfPreview,
                                aiStatus = viewModel.aiStatus,
                                aiNotice = viewModel.aiCapabilityNotice,
                                isProcessing = isProcessing,
                                onAttachUri = { ctx, uri -> viewModel.selectAttachmentUri(ctx, uri) },
                                onClearAttachment = { viewModel.clearAttachment() },
                                onStartSession = { text, disc, uni, fac, crs ->
                                    viewModel.startNewSession(
                                        context = context,
                                        problemText = text,
                                        selectedDiscipline = disc,
                                        university = uni,
                                        faculty = fac,
                                        course = crs,
                                        onCreated = { navigateToTab(CognivaRoutes.TUTOR) }
                                    )
                                },
                                onResumeSession = { sessionId ->
                                    viewModel.openSession(sessionId)
                                    navigateToTab(CognivaRoutes.TUTOR)
                                },
                                onDeleteSession = { sessionId ->
                                    viewModel.deleteSession(sessionId)
                                }
                            )
                        }

                        composable(CognivaRoutes.TUTOR) {
                            TutoringWorkspaceScreen(
                                session = activeSession,
                                steps = activeSteps,
                                dialogue = activeDialogue,
                                isProcessing = isProcessing,
                                stepChoices = activeStepChoices,
                                isGeneratingChoices = isGeneratingChoices,
                                onConfirmProblem = { sid, text, disc ->
                                    viewModel.confirmProblemStatement(sid, text, disc)
                                },
                                onSubmitResponse = { sid, text ->
                                    viewModel.submitStudentResponse(sid, text)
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
                                onRequestWhyClarification = { sid, q ->
                                    viewModel.requestWhyClarification(sid, q)
                                },
                                onRequestHint = { sid ->
                                    viewModel.requestNextHint(sid)
                                },
                                onNavigateToStudy = { navigateToTab(CognivaRoutes.STUDY) },
                                onNavigateToProgress = { navigateToTab(CognivaRoutes.PROGRESS) }
                            )
                        }

                        composable(CognivaRoutes.KNOWLEDGE) {
                            KnowledgeBaseScreen(
                                knowledgeComponents = knowledgeComponents,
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
                                onPracticeConcept = { kc ->
                                    val disc = Discipline.entries.firstOrNull {
                                        it.label.equals(kc.discipline, ignoreCase = true)
                                    }
                                    viewModel.startNewSession(
                                        context = context,
                                        problemText = "Guide me through applying ${kc.conceptName}: ${kc.workedExample}",
                                        selectedDiscipline = disc,
                                        university = kc.university,
                                        faculty = kc.faculty,
                                        course = kc.course,
                                        onCreated = { navigateToTab(CognivaRoutes.TUTOR) }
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
                                aiStatus = viewModel.aiStatus,
                                onLaunchRecommendedPrompt = { prompt ->
                                    viewModel.startNewSession(
                                        context = context,
                                        problemText = prompt,
                                        selectedDiscipline = null,
                                        university = null,
                                        faculty = null,
                                        course = null,
                                        onCreated = { navigateToTab(CognivaRoutes.TUTOR) }
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
