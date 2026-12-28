package com.example.ui.theme

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith

/**
 * Shared Motion Design tokens for Enoc's Compose UI, derived from the Premium
 * motion archetype (`cubic-bezier(0.16, 1.0, 0.3, 1.0)` enter, weighted deceleration,
 * calm pacing, zero harsh linear snaps).
 */
object EnocMotionTokens {
    // Timing bands (ms)
    const val MICRO_MS = 140
    const val ELEMENT_MS = 260
    const val TAB_MS = 300
    const val SCREEN_MS = 360

    // Purposeful easing curves
    val EaseOutPremium = CubicBezierEasing(0.16f, 1.0f, 0.30f, 1.0f)
    val EaseInExit = CubicBezierEasing(0.55f, 0.0f, 1.0f, 0.45f)
    val EaseOutPlayful = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1.0f)
    val EaseStandard = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)

    /** Smooth top-level navigation transition with subtle depth scale & fade. */
    fun screenTransition(forward: Boolean = true): ContentTransform {
        val dir = if (forward) 1 else -1
        return (fadeIn(animationSpec = tween(SCREEN_MS, easing = EaseOutPremium)) +
            slideInHorizontally(
                animationSpec = tween(SCREEN_MS, easing = EaseOutPremium),
                initialOffsetX = { (it * 0.04f * dir).toInt() },
            ) +
            scaleIn(
                initialScale = 0.985f,
                animationSpec = tween(SCREEN_MS, easing = EaseOutPremium),
            )) togetherWith
            (fadeOut(animationSpec = tween(MICRO_MS, easing = EaseInExit)) +
                slideOutHorizontally(
                    animationSpec = tween(MICRO_MS + 40, easing = EaseInExit),
                    targetOffsetX = { (-it * 0.025f * dir).toInt() },
                ))
    }

    /** Crisp intra-screen tab transition following the 1/3 subtle distance rule. */
    fun tabTransition(targetIndex: Int, initialIndex: Int): ContentTransform {
        val dir = if (targetIndex >= initialIndex) 1 else -1
        return (fadeIn(animationSpec = tween(TAB_MS, easing = EaseStandard)) +
            slideInHorizontally(
                animationSpec = tween(TAB_MS, easing = EaseOutPremium),
                initialOffsetX = { (it * 0.05f * dir).toInt() },
            )) togetherWith
            (fadeOut(animationSpec = tween(MICRO_MS, easing = EaseInExit)) +
                slideOutHorizontally(
                    animationSpec = tween(MICRO_MS, easing = EaseInExit),
                    targetOffsetX = { (-it * 0.04f * dir).toInt() },
                ))
    }
}
