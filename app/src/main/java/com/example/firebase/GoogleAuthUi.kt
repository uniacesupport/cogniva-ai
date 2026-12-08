package com.example.firebase

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.ui.theme.BrassAmber
import com.example.ui.theme.NightBrass
import com.example.ui.theme.ScholarCobalt
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(context, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val activityContext = context as? Activity ?: run {
                onAuthError("Sign-in requires an Activity context.")
                return@launch
            }
            val cred = credentialManager.getCredential(activityContext, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type returned.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Sign in failed")
        }
    }
}

fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var entered by remember { mutableStateOf(false) }

    val isDark = isSystemInDarkTheme()
    val canvasBase = MaterialTheme.colorScheme.background
    val haloPeakColor = if (isDark) Color(0xFF1B3654) else Color(0xFFE7EFF8)
    val haloMidColor = if (isDark) Color(0xFF122336) else Color(0xFFF3F4F0)
    val orbitalStrokeColor = if (isDark) Color(0xFF7CA4CA) else Color(0xFF3E5B78)
    val portraitRimColor = if (isDark) NightBrass.copy(alpha = 0.65f) else BrassAmber.copy(alpha = 0.50f)
    val eyebrowInkColor = if (isDark) Color(0xFF9FB4CE) else MaterialTheme.colorScheme.secondary
    val eyebrowDotColor = if (isDark) NightBrass else BrassAmber
    val ctaGlowColor = if (isDark) ScholarCobalt.copy(alpha = 0.24f) else ScholarCobalt.copy(alpha = 0.14f)

    LaunchedEffect(Unit) {
        entered = true
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = { /* Interactive sign-in button remains visible */ },
            scope = scope
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(canvasBase)
            .drawBehind {
                // Localized atmospheric radial glow behind the top portrait cluster
                val heroGlowCenter = Offset(size.width * 0.48f, size.height * 0.26f)
                val heroGlowRadius = size.maxDimension * 0.46f
                drawRect(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to haloPeakColor,
                            0.45f to haloMidColor,
                            0.85f to canvasBase.copy(alpha = 0.92f),
                            1.0f to canvasBase
                        ),
                        center = heroGlowCenter,
                        radius = heroGlowRadius
                    )
                )

                // Subtle bottom ambient wash anchoring the Google CTA
                val ctaGlowCenter = Offset(size.width * 0.50f, size.height * 0.90f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(ctaGlowColor, Color.Transparent),
                        center = ctaGlowCenter,
                        radius = size.width * 0.62f
                    ),
                    radius = size.width * 0.62f,
                    center = ctaGlowCenter
                )
            }
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter
        ) {
            val viewportHeight = maxHeight
            val collageHeight = (viewportHeight * 0.55f).coerceIn(275.dp, 455.dp)

            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .heightIn(min = viewportHeight)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                AnimatedVisibility(
                    visible = entered,
                    enter = fadeIn(tween(260)) + scaleIn(initialScale = 0.96f, animationSpec = tween(260))
                ) {
                    ScholarCollageHero(
                        orbitalColor = orbitalStrokeColor,
                        rimColor = portraitRimColor,
                        haloColor = canvasBase,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(collageHeight)
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val eyebrowText = stringResource(R.string.auth_eyebrow)
                    val parts = eyebrowText.split("·", limit = 2)
                    Text(
                        text = buildAnnotatedString {
                            if (parts.size == 2) {
                                append(parts[0].trim())
                                withStyle(SpanStyle(color = eyebrowDotColor, fontWeight = FontWeight.Bold)) {
                                    append("  •  ")
                                }
                                append(parts[1].trim())
                            } else {
                                append(eyebrowText)
                            }
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            letterSpacing = 1.4.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = eyebrowInkColor,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = stringResource(R.string.auth_headline),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = stringResource(R.string.auth_tagline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(max = 360.dp)
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .padding(top = 12.dp, bottom = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!errorMessage.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }

                    Button(
                        onClick = {
                            errorMessage = null
                            isLoading = true
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                onAuthSuccess = {
                                    isLoading = false
                                    onAuthSuccess()
                                },
                                onAuthError = { msg ->
                                    isLoading = false
                                    errorMessage = msg
                                },
                                scope = scope,
                                onAuthCancelled = {
                                    isLoading = false
                                }
                            )
                        },
                        enabled = !isLoading,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ScholarCobalt,
                            contentColor = Color.White,
                            disabledContainerColor = ScholarCobalt.copy(alpha = 0.7f),
                            disabledContentColor = Color.White.copy(alpha = 0.9f)
                        ),
                        elevation = ButtonDefaults.buttonElevation(
                            defaultElevation = 4.dp,
                            pressedElevation = 1.dp
                        ),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 56.dp)
                            .testTag("google_sign_in_button")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = Color.White,
                                strokeWidth = 2.2.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.auth_cta_loading),
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp),
                                color = Color.White
                            )
                        } else {
                            GoogleMonogramBadge(modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.auth_cta_google),
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp),
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScholarCollageHero(
    orbitalColor: Color,
    rimColor: Color,
    haloColor: Color,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
    ) {
        val w = maxWidth
        val h = maxHeight

        val topPortraitSize = minOf(w * 0.41f, h * 0.43f)
        val leftPortraitSize = minOf(w * 0.51f, h * 0.54f)
        val rightPortraitSize = minOf(w * 0.39f, h * 0.41f)

        val topX = w * 0.52f - topPortraitSize * 0.50f
        val topY = h * 0.05f

        val leftX = w * 0.05f
        val leftY = h * 0.35f

        val rightX = w - rightPortraitSize - w * 0.04f
        val rightY = h * 0.25f

        // Precision orbital geometry & delicate astrolabe construction lines with radial fade
        Canvas(modifier = Modifier.fillMaxSize()) {
            val focalCenter = Offset(size.width * 0.50f, size.height * 0.48f)
            val maxFadeRadius = size.maxDimension * 0.62f

            val fadingRingBrush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to orbitalColor.copy(alpha = 0.28f),
                    0.65f to orbitalColor.copy(alpha = 0.20f),
                    1.0f to Color.Transparent
                ),
                center = focalCenter,
                radius = maxFadeRadius
            )
            val subtleAxisBrush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to orbitalColor.copy(alpha = 0.16f),
                    0.75f to orbitalColor.copy(alpha = 0.09f),
                    1.0f to Color.Transparent
                ),
                center = focalCenter,
                radius = maxFadeRadius
            )

            val primaryRingStroke = Stroke(width = 1.15.dp.toPx())
            val dashedRingStroke = Stroke(
                width = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()))
            )

            // Primary sweeping orbital circles
            drawCircle(
                brush = fadingRingBrush,
                radius = size.minDimension * 0.45f,
                center = Offset(size.width * 0.50f, size.height * 0.46f),
                style = primaryRingStroke
            )
            drawCircle(
                brush = fadingRingBrush,
                radius = size.minDimension * 0.56f,
                center = Offset(size.width * 0.52f, size.height * 0.44f),
                style = primaryRingStroke
            )
            drawCircle(
                brush = fadingRingBrush,
                radius = size.minDimension * 0.33f,
                center = Offset(size.width * 0.69f, size.height * 0.52f),
                style = primaryRingStroke
            )
            drawCircle(
                brush = subtleAxisBrush,
                radius = size.minDimension * 0.38f,
                center = Offset(size.width * 0.29f, size.height * 0.58f),
                style = dashedRingStroke
            )

            // Subtle geometric axis & compass lines anchored behind the portraits
            drawLine(
                brush = subtleAxisBrush,
                start = Offset(size.width * 0.50f, 0f),
                end = Offset(size.width * 0.50f, size.height * 0.96f),
                strokeWidth = 0.9.dp.toPx()
            )
            drawLine(
                brush = subtleAxisBrush,
                start = Offset(size.width * 0.12f, size.height * 0.14f),
                end = Offset(size.width * 0.88f, size.height * 0.84f),
                strokeWidth = 0.9.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 6.dp.toPx()))
            )
        }

        // Portrait 1: Top-Center Scholar (Studio)
        CircularScholarPortrait(
            drawableRes = R.drawable.img_scholar_studio_1796729459688,
            contentDescription = "University engineering student working at a study desk",
            size = topPortraitSize,
            rimColor = rimColor,
            separationColor = haloColor,
            orbitalAccent = orbitalColor,
            modifier = Modifier.offset(x = topX, y = topY)
        )

        // Portrait 3: Mid-Right Scholar (Library)
        CircularScholarPortrait(
            drawableRes = R.drawable.img_scholar_library_1796729459803,
            contentDescription = "University graduate student studying by a sunlit library window",
            size = rightPortraitSize,
            rimColor = rimColor,
            separationColor = haloColor,
            orbitalAccent = orbitalColor,
            modifier = Modifier.offset(x = rightX, y = rightY)
        )

        // Portrait 2: Bottom-Left Hero Scholar (Graduation)
        CircularScholarPortrait(
            drawableRes = R.drawable.img_scholar_grad_1796729473846,
            contentDescription = "Smiling university graduate in academic regalia",
            size = leftPortraitSize,
            rimColor = rimColor,
            separationColor = haloColor,
            orbitalAccent = orbitalColor,
            modifier = Modifier.offset(x = leftX, y = leftY)
        )
    }
}

@Composable
private fun CircularScholarPortrait(
    drawableRes: Int,
    contentDescription: String,
    size: Dp,
    rimColor: Color,
    separationColor: Color,
    orbitalAccent: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .drawBehind {
                // Delicate spaced concentric outer halo ring unifying the 3 circular portraits
                drawCircle(
                    color = orbitalAccent.copy(alpha = 0.34f),
                    radius = (this.size.minDimension / 2f) + 6.dp.toPx(),
                    style = Stroke(width = 1.dp.toPx())
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .shadow(elevation = 8.dp, shape = CircleShape, clip = false)
                .clip(CircleShape)
                .border(width = 2.5.dp, color = separationColor, shape = CircleShape)
                .padding(2.5.dp)
                .clip(CircleShape)
                .border(width = 1.2.dp, color = rimColor, shape = CircleShape)
        ) {
            Image(
                painter = painterResource(id = drawableRes),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            // Very subtle edge vignette so varying photo lighting blends smoothly into the rim
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colorStops = arrayOf(
                                0.72f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = 0.16f)
                            )
                        )
                    )
            )
        }
    }
}

@Composable
private fun GoogleMonogramBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Color.White),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
            val strokeWidth = size.minDimension * 0.22f
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
            val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Butt)

            // Red top arc
            drawArc(
                color = Color(0xFFEA4335),
                startAngle = -140f,
                sweepAngle = 100f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = stroke
            )
            // Yellow left arc
            drawArc(
                color = Color(0xFFFBBC05),
                startAngle = 140f,
                sweepAngle = 80f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = stroke
            )
            // Green bottom arc
            drawArc(
                color = Color(0xFF34A853),
                startAngle = 40f,
                sweepAngle = 100f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = stroke
            )
            // Blue right arc
            drawArc(
                color = Color(0xFF4285F4),
                startAngle = 0f,
                sweepAngle = 45f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = stroke
            )
            // Blue horizontal crossbar
            drawLine(
                color = Color(0xFF4285F4),
                start = Offset(size.width * 0.50f, size.height * 0.50f),
                end = Offset(size.width - strokeWidth * 0.1f, size.height * 0.50f),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Butt
            )
        }
    }
}
