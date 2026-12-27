package com.mohar.app.ui.components

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Unified snappy motion choreography for Mohar.
 * Designed for 90–120Hz Android displays: high initial velocity, crisp exponential settle,
 * zero sluggish 700ms default crossfades.
 */
object MoharMotion {
    val SnappyDecel = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
    val SnappyAccel = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    // --- Hierarchical push / pop (Settings hub -> sub-screen, etc.) ---
    val pushEnter: EnterTransition =
        slideInHorizontally(tween(210, easing = SnappyDecel)) { (it * 0.24f).toInt() } +
            fadeIn(tween(140, easing = LinearOutSlowInEasing))

    val pushExit: ExitTransition =
        slideOutHorizontally(tween(200, easing = SnappyDecel)) { -(it * 0.08f).toInt() } +
            fadeOut(tween(110, easing = FastOutLinearInEasing))

    val popEnter: EnterTransition =
        slideInHorizontally(tween(190, easing = SnappyDecel)) { -(it * 0.08f).toInt() } +
            fadeIn(tween(130, easing = LinearOutSlowInEasing))

    val popExit: ExitTransition =
        slideOutHorizontally(tween(175, easing = SnappyDecel)) { (it * 0.24f).toInt() } +
            fadeOut(tween(115, easing = FastOutLinearInEasing))

    // --- Top-level Bottom Tab switches ---
    val tabEnter: EnterTransition =
        fadeIn(tween(130, easing = LinearOutSlowInEasing)) +
            scaleIn(initialScale = 0.985f, animationSpec = tween(150, easing = SnappyDecel))

    val tabExit: ExitTransition =
        fadeOut(tween(80, easing = FastOutLinearInEasing))

    // --- Modal / Creation flows (Add/Edit Entry, Bill Scanner) ---
    val modalEnter: EnterTransition =
        slideInVertically(tween(210, easing = SnappyDecel)) { (it * 0.12f).toInt() } +
            fadeIn(tween(135, easing = LinearOutSlowInEasing))

    val modalExit: ExitTransition =
        fadeOut(tween(100, easing = FastOutLinearInEasing))

    val modalPopEnter: EnterTransition =
        fadeIn(tween(125, easing = LinearOutSlowInEasing))

    val modalPopExit: ExitTransition =
        slideOutVertically(tween(160, easing = SnappyAccel)) { (it * 0.12f).toInt() } +
            fadeOut(tween(110, easing = FastOutLinearInEasing))

    // --- Persistent Chrome (Bottom NavigationBar & FAB) ---
    val chromeBarEnter: EnterTransition =
        slideInVertically(tween(175, easing = SnappyDecel)) { it } +
            fadeIn(tween(130))

    val chromeBarExit: ExitTransition =
        slideOutVertically(tween(130, easing = SnappyAccel)) { it } +
            fadeOut(tween(90))

    val fabEnter: EnterTransition =
        scaleIn(tween(165, easing = SnappyDecel), initialScale = 0.8f) +
            fadeIn(tween(120))

    val fabExit: ExitTransition =
        scaleOut(tween(110, easing = SnappyAccel), targetScale = 0.8f) +
            fadeOut(tween(85))

    val fabSpeedDialEnter: EnterTransition =
        expandVertically(tween(165, easing = SnappyDecel), expandFrom = Alignment.Bottom) +
            fadeIn(tween(120))

    val fabSpeedDialExit: ExitTransition =
        shrinkVertically(tween(120, easing = SnappyAccel), shrinkTowards = Alignment.Bottom) +
            fadeOut(tween(85))

    // --- Inline Expand / Collapse (Search bar, Review inbox) ---
    val expandEnter: EnterTransition =
        expandVertically(tween(175, easing = SnappyDecel)) +
            fadeIn(tween(130))

    val expandExit: ExitTransition =
        shrinkVertically(tween(130, easing = SnappyAccel)) +
            fadeOut(tween(90))
}

/**
 * Pure GPU micro-scale press feedback for cards, settings rows, and tactile keys.
 */
fun Modifier.tactilePressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.98f
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 1100f
        ),
        label = "tactilePressScale"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
