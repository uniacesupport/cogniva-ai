package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Shared academic motion tokens for Cogniva AI.
 * Keeps transitions restrained, fast (< 280ms), and free of distracting bounce.
 */
object AcademicMotion {
    const val ENTER_DURATION_MS = 220
    const val EXIT_DURATION_MS = 160
    const val FAST_DURATION_MS = 150
    const val STAGGER_STEP_MS = 35L
    const val MAX_STAGGER_INDEX = 5

    val ElevationSpring = spring<Dp>(
        dampingRatio = 0.88f,
        stiffness = Spring.StiffnessMediumLow
    )

    val ScaleSpring = spring<Float>(
        dampingRatio = 0.86f,
        stiffness = Spring.StiffnessMediumLow
    )

    val DirectoryFadeInSpec = tween<Float>(
        durationMillis = ENTER_DURATION_MS,
        easing = FastOutSlowInEasing
    )

    val DirectoryFadeOutSpec = tween<Float>(
        durationMillis = EXIT_DURATION_MS,
        easing = FastOutSlowInEasing
    )

    val DirectoryPlacementSpec = spring<IntOffset>(
        dampingRatio = 0.86f,
        stiffness = Spring.StiffnessMediumLow,
        visibilityThreshold = IntOffset.VisibilityThreshold
    )

    fun tabEnterTransition(): EnterTransition =
        fadeIn(tween(durationMillis = ENTER_DURATION_MS, easing = FastOutSlowInEasing)) +
            slideInVertically(
                animationSpec = tween(durationMillis = ENTER_DURATION_MS, easing = FastOutSlowInEasing),
                initialOffsetY = { fullHeight -> (fullHeight * 0.025f).toInt().coerceAtMost(28) }
            )

    fun tabExitTransition(): ExitTransition =
        fadeOut(tween(durationMillis = EXIT_DURATION_MS, easing = FastOutSlowInEasing))

    fun profileEnterTransition(): EnterTransition =
        fadeIn(tween(durationMillis = ENTER_DURATION_MS, easing = FastOutSlowInEasing)) +
            slideInHorizontally(
                animationSpec = tween(durationMillis = ENTER_DURATION_MS, easing = FastOutSlowInEasing),
                initialOffsetX = { fullWidth -> (fullWidth * 0.08f).toInt() }
            )

    fun profileExitTransition(): ExitTransition =
        fadeOut(tween(durationMillis = EXIT_DURATION_MS, easing = FastOutSlowInEasing)) +
            slideOutHorizontally(
                animationSpec = tween(durationMillis = EXIT_DURATION_MS, easing = FastOutSlowInEasing),
                targetOffsetX = { fullWidth -> (fullWidth * 0.08f).toInt() }
            )

    fun overlayContentTransform(): ContentTransform =
        (fadeIn(tween(durationMillis = ENTER_DURATION_MS, easing = FastOutSlowInEasing)) +
            slideInVertically(
                animationSpec = tween(durationMillis = ENTER_DURATION_MS, easing = FastOutSlowInEasing),
                initialOffsetY = { fullHeight -> (fullHeight * 0.035f).toInt().coerceAtMost(48) }
            )).togetherWith(
            fadeOut(tween(durationMillis = EXIT_DURATION_MS, easing = FastOutSlowInEasing)) +
                slideOutVertically(
                    animationSpec = tween(durationMillis = EXIT_DURATION_MS, easing = FastOutSlowInEasing),
                    targetOffsetY = { fullHeight -> (fullHeight * 0.02f).toInt().coerceAtMost(28) }
                )
        )

    fun adminTabContentTransform(forward: Boolean): ContentTransform {
        val dir = if (forward) 1 else -1
        return (fadeIn(tween(durationMillis = 200, easing = FastOutSlowInEasing)) +
            slideInHorizontally(
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                initialOffsetX = { width -> dir * (width * 0.05f).toInt() }
            )).togetherWith(
            fadeOut(tween(durationMillis = 140, easing = FastOutSlowInEasing)) +
                slideOutHorizontally(
                    animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
                    targetOffsetX = { width -> -dir * (width * 0.04f).toInt() }
                )
        )
    }

    val CompletionPopSpring = spring<Float>(
        dampingRatio = 0.68f,
        stiffness = Spring.StiffnessMedium
    )

    fun stepDecompositionTransform(): ContentTransform =
        (fadeIn(tween(durationMillis = 260, easing = FastOutSlowInEasing)) +
            slideInVertically(
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                initialOffsetY = { fullHeight -> (fullHeight * 0.04f).toInt().coerceAtMost(44) }
            )).togetherWith(
            fadeOut(tween(durationMillis = 160, easing = FastOutSlowInEasing)) +
                slideOutVertically(
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                    targetOffsetY = { fullHeight -> -(fullHeight * 0.025f).toInt().coerceAtMost(24) }
                )
        )

    fun stepStatusContentTransform(): ContentTransform =
        (fadeIn(tween(durationMillis = 200, easing = FastOutSlowInEasing)) +
            slideInVertically(
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                initialOffsetY = { height -> height / 2 }
            )).togetherWith(
            fadeOut(tween(durationMillis = 140, easing = FastOutSlowInEasing)) +
                slideOutVertically(
                    animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                    targetOffsetY = { height -> -height / 2 }
                )
        )

    fun stepPhaseContentTransform(): ContentTransform =
        (fadeIn(tween(durationMillis = 260, easing = FastOutSlowInEasing)) +
            slideInVertically(
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                initialOffsetY = { height -> (height * 0.06f).toInt().coerceAtMost(28) }
            )).togetherWith(
            fadeOut(tween(durationMillis = 160, easing = FastOutSlowInEasing))
        )

    fun directoryStatusTransform(): ContentTransform =
        (fadeIn(tween(durationMillis = 180, easing = FastOutSlowInEasing)) +
            scaleIn(
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                initialScale = 0.92f
            )).togetherWith(
            fadeOut(tween(durationMillis = 120, easing = FastOutSlowInEasing)) +
                scaleOut(
                    animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
                    targetScale = 0.92f
                )
        )

    fun directorySectionTitleTransform(): ContentTransform =
        (fadeIn(tween(durationMillis = 180, easing = FastOutSlowInEasing)) +
            slideInVertically(
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                initialOffsetY = { height -> (height * 0.25f).toInt().coerceAtMost(14) }
            )).togetherWith(
            fadeOut(tween(durationMillis = 120, easing = FastOutSlowInEasing)) +
                slideOutVertically(
                    animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
                    targetOffsetY = { height -> -(height * 0.2f).toInt().coerceAtLeast(-12) }
                )
        )

    fun directoryPreviewContentTransform(): ContentTransform =
        (fadeIn(tween(durationMillis = ENTER_DURATION_MS, easing = FastOutSlowInEasing)) +
            slideInVertically(
                animationSpec = tween(durationMillis = ENTER_DURATION_MS, easing = FastOutSlowInEasing),
                initialOffsetY = { height -> (height * 0.04f).toInt().coerceAtMost(24) }
            )).togetherWith(
            fadeOut(tween(durationMillis = EXIT_DURATION_MS, easing = FastOutSlowInEasing))
        )

    fun directionalTabEnterTransition(forward: Boolean): EnterTransition {
        val dir = if (forward) 1 else -1
        return fadeIn(tween(durationMillis = ENTER_DURATION_MS, easing = FastOutSlowInEasing)) +
            slideInHorizontally(
                animationSpec = tween(durationMillis = ENTER_DURATION_MS, easing = FastOutSlowInEasing),
                initialOffsetX = { fullWidth -> dir * (fullWidth * 0.04f).toInt().coerceIn(-36, 36) }
            )
    }

    fun directionalTabExitTransition(forward: Boolean): ExitTransition {
        val dir = if (forward) -1 else 1
        return fadeOut(tween(durationMillis = EXIT_DURATION_MS, easing = FastOutSlowInEasing)) +
            slideOutHorizontally(
                animationSpec = tween(durationMillis = EXIT_DURATION_MS, easing = FastOutSlowInEasing),
                targetOffsetX = { fullWidth -> dir * (fullWidth * 0.03f).toInt().coerceIn(-24, 24) }
            )
    }

    fun lessonSlideTransform(forward: Boolean): ContentTransform {
        val dir = if (forward) 1 else -1
        return (fadeIn(tween(durationMillis = 240, easing = FastOutSlowInEasing)) +
            slideInHorizontally(
                animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
                initialOffsetX = { fullWidth -> dir * (fullWidth * 0.06f).toInt().coerceIn(-48, 48) }
            )).togetherWith(
            fadeOut(tween(durationMillis = 150, easing = FastOutSlowInEasing)) +
                slideOutHorizontally(
                    animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                    targetOffsetX = { fullWidth -> -dir * (fullWidth * 0.04f).toInt().coerceIn(-32, 32) }
                )
        )
    }

    fun choiceFeedbackTransform(): ContentTransform =
        (fadeIn(tween(durationMillis = 210, easing = FastOutSlowInEasing)) +
            slideInVertically(
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                initialOffsetY = { height -> (height * 0.14f).toInt().coerceAtMost(24) }
            )).togetherWith(
            fadeOut(tween(durationMillis = 120, easing = FastOutSlowInEasing))
        )
}

@Immutable
data class InteractiveCardMotion(
    val elevation: Dp,
    val scale: Float
)

/**
 * Computes restrained elevation lift and subtle press scale for interactive cards.
 */
@Composable
fun rememberInteractiveCardMotion(
    interactionSource: InteractionSource,
    isSelected: Boolean = false,
    restElevation: Dp = 0.dp,
    hoveredElevation: Dp = 3.dp,
    selectedElevation: Dp = 3.dp,
    pressedElevation: Dp = 6.dp,
    pressedScale: Float = 0.985f
): InteractiveCardMotion {
    val isPressed by interactionSource.collectIsPressedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()

    val targetElevation = when {
        isPressed -> pressedElevation
        isSelected -> selectedElevation
        isHovered -> hoveredElevation
        else -> restElevation
    }
    val targetScale = if (isPressed) pressedScale else 1f

    val elevation by animateDpAsState(
        targetValue = targetElevation,
        animationSpec = AcademicMotion.ElevationSpring,
        label = "card_elevation"
    )
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = AcademicMotion.ScaleSpring,
        label = "card_press_scale"
    )
    return InteractiveCardMotion(elevation = elevation, scale = scale)
}

fun Modifier.subtlePressScale(scale: Float): Modifier = graphicsLayer {
    scaleX = scale
    scaleY = scale
}

/**
 * Performs a subtle staggered fade, rise, and micro-scale reveal on initial appearance.
 * Capped at a short total delay so scrolling and discovery remain responsive.
 * Passing [alreadyRevealed] = true skips the initial delay when scrolling back to seen items.
 */
@Composable
fun StaggeredCardEntrance(
    index: Int,
    modifier: Modifier = Modifier,
    alreadyRevealed: Boolean = false,
    onRevealed: () -> Unit = {},
    content: @Composable () -> Unit
) {
    var visible by remember { mutableStateOf(alreadyRevealed) }
    val clampedIndex = index.coerceIn(0, AcademicMotion.MAX_STAGGER_INDEX)

    LaunchedEffect(alreadyRevealed) {
        if (!visible) {
            if (!alreadyRevealed && clampedIndex > 0) {
                delay(clampedIndex * AcademicMotion.STAGGER_STEP_MS)
            }
            visible = true
            onRevealed()
        }
    }

    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(
            animationSpec = tween(
                durationMillis = AcademicMotion.ENTER_DURATION_MS,
                easing = FastOutSlowInEasing
            )
        ) + slideInVertically(
            animationSpec = tween(
                durationMillis = AcademicMotion.ENTER_DURATION_MS,
                easing = FastOutSlowInEasing
            ),
            initialOffsetY = { 20 }
        ) + scaleIn(
            animationSpec = tween(
                durationMillis = AcademicMotion.ENTER_DURATION_MS,
                easing = FastOutSlowInEasing
            ),
            initialScale = 0.97f
        ),
        exit = fadeOut(tween(durationMillis = AcademicMotion.EXIT_DURATION_MS)) +
            scaleOut(
                animationSpec = tween(durationMillis = AcademicMotion.EXIT_DURATION_MS),
                targetScale = 0.97f
            )
    ) {
        content()
    }
}
