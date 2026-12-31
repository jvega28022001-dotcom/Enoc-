package com.example.video

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * Universal Motion Design principles adapted for Enoc's Video Studio and Compose UI
 * (inspired by `reallynattu/motion-design-skill` / LottieFiles, MIT license).
 *
 * Replaces linear robotic animations with emotional intent, Disney principles adapted
 * for screen (anticipation, squash & stretch, overshoot/follow-through, arcs, staging),
 * purposeful easing curves, and staggered choreography.
 */
enum class MotionPersonality(
    val code: String,
    val labelEs: String,
    val emotionalIntentEs: String,
    val enterCurveCss: String,
    val exitCurveCss: String,
    val bezierEnter: FloatArray, // x1, y1, x2, y2
    val bezierExit: FloatArray,
    val elementDurationMs: Int,
    val transitionDurationMs: Int,
    val staggerMs: Int,
    val overshootFactor: Float,      // 0f = crisp/no bounce, >0f = expressive overshoot
    val squashStretchAmount: Float,  // 0f..0.16f
    val anticipationAmount: Float,   // subtle counter-move before arrival
    val idleFloatAmplitude: Float,   // organic breathing/arc multiplier
    val cameraDriftStrength: Float,  // organic camera zoom/pan multiplier
    val disneyPrinciplesEs: List<String>,
) {
    CORPORATE(
        code = "CORP",
        labelEs = "Corporativo",
        emotionalIntentEs = "Claridad, precisión y confianza sin distracciones",
        enterCurveCss = "cubic-bezier(0.22, 1.0, 0.36, 1.0)",
        exitCurveCss = "cubic-bezier(0.4, 0.0, 1.0, 1.0)",
        bezierEnter = floatArrayOf(0.22f, 1.0f, 0.36f, 1.0f),
        bezierExit = floatArrayOf(0.40f, 0.0f, 1.0f, 1.0f),
        elementDurationMs = 240,
        transitionDurationMs = 320,
        staggerMs = 60,
        overshootFactor = 0.0f,
        squashStretchAmount = 0.0f,
        anticipationAmount = 0.02f,
        idleFloatAmplitude = 0.55f,
        cameraDriftStrength = 0.72f,
        disneyPrinciplesEs = listOf("Slow In & Slow Out", "Staging limpio", "Timing consistente"),
    ),
    PREMIUM(
        code = "PREM",
        labelEs = "Premium",
        emotionalIntentEs = "Calma, peso físico y aterrizajes sedosos de lujo",
        enterCurveCss = "cubic-bezier(0.16, 1.0, 0.3, 1.0)",
        exitCurveCss = "cubic-bezier(0.55, 0.0, 1.0, 0.45)",
        bezierEnter = floatArrayOf(0.16f, 1.0f, 0.30f, 1.0f),
        bezierExit = floatArrayOf(0.55f, 0.0f, 1.0f, 0.45f),
        elementDurationMs = 360,
        transitionDurationMs = 460,
        staggerMs = 85,
        overshootFactor = 0.08f,
        squashStretchAmount = 0.03f,
        anticipationAmount = 0.04f,
        idleFloatAmplitude = 0.85f,
        cameraDriftStrength = 1.0f,
        disneyPrinciplesEs = listOf("Peso y gracia", "Slow In & Slow Out", "Follow Through suave", "Arcos naturales"),
    ),
    PLAYFUL(
        code = "PLAY",
        labelEs = "Juguetón",
        emotionalIntentEs = "Alegre, elástico y expresivo con rebote orgánico",
        enterCurveCss = "cubic-bezier(0.34, 1.56, 0.64, 1.0)",
        exitCurveCss = "cubic-bezier(0.36, 0.0, 0.66, -0.25)",
        bezierEnter = floatArrayOf(0.34f, 1.56f, 0.64f, 1.0f),
        bezierExit = floatArrayOf(0.36f, 0.0f, 0.66f, 0.0f),
        elementDurationMs = 340,
        transitionDurationMs = 420,
        staggerMs = 75,
        overshootFactor = 0.42f,
        squashStretchAmount = 0.14f,
        anticipationAmount = 0.09f,
        idleFloatAmplitude = 1.35f,
        cameraDriftStrength = 1.15f,
        disneyPrinciplesEs = listOf("Squash & Stretch", "Anticipación", "Overshoot / Rebote", "Overlapping Action"),
    ),
    ENERGETIC(
        code = "ENER",
        labelEs = "Enérgico",
        emotionalIntentEs = "Rápido, contundente y dinámico para alto impacto",
        enterCurveCss = "cubic-bezier(0.08, 0.96, 0.22, 1.0)",
        exitCurveCss = "cubic-bezier(0.64, 0.0, 0.78, 0.0)",
        bezierEnter = floatArrayOf(0.08f, 0.96f, 0.22f, 1.0f),
        bezierExit = floatArrayOf(0.64f, 0.0f, 0.78f, 0.0f),
        elementDurationMs = 190,
        transitionDurationMs = 260,
        staggerMs = 45,
        overshootFactor = 0.22f,
        squashStretchAmount = 0.09f,
        anticipationAmount = 0.06f,
        idleFloatAmplitude = 1.25f,
        cameraDriftStrength = 1.45f,
        disneyPrinciplesEs = listOf("Anticipación rápida", "Impacto / Follow Through", "Timing ágil", "Arcos dinámicos"),
    );

    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("personality", name)
        put("labelEs", labelEs)
        put("emotionalIntent", emotionalIntentEs)
        put("enterEasingCss", enterCurveCss)
        put("exitEasingCss", exitCurveCss)
        put("elementDurationMs", elementDurationMs)
        put("transitionDurationMs", transitionDurationMs)
        put("staggerMs", staggerMs)
        put("overshootFactor", overshootFactor.toDouble())
        put("squashStretchAmount", squashStretchAmount.toDouble())
        put("anticipationAmount", anticipationAmount.toDouble())
        put("disneyPrinciples", JSONArray(disneyPrinciplesEs))
    }
}

/**
 * Computed per-frame choreographed animation values for a single scene.
 * Follows Setup → Action → Resolution with staggered entrances and organic exit acceleration.
 */
data class SceneChoreography(
    val cameraProgress: Float,    // 0f..1f eased camera drift
    val headlineAlpha: Float,     // 0f..1f
    val headlineOffsetY: Float,   // normalized (-1..1) slide fraction
    val headlineUnderline: Float, // 0f..1f eased stroke draw
    val stickmanReveal: Float,    // 0f..1f progressive draw / arrival
    val stickmanOffsetY: Float,   // bounce/drop arc offset fraction
    val stickmanScaleX: Float,    // squash & stretch X
    val stickmanScaleY: Float,    // squash & stretch Y
    val propReveal: Float,        // 0f..1f staggered prop entrance
    val propScale: Float,         // overshoot / spring pop scale
    val propOffsetY: Float,       // arc drop-in + gentle follow-through
    val captionAlpha: Float,      // 0f..1f final stagger entrance
    val captionOffsetY: Float,    // glide-in fraction
    val exitFade: Float,          // 1f normally, eases smoothly to 0f on exit
)

object MotionDesignEngine {

    fun easeOutCubic(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return 1f - (1f - x).pow(3)
    }

    fun easeOutQuart(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return 1f - (1f - x).pow(4)
    }

    fun easeInCubic(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * x
    }

    fun easeInOutCubic(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).pow(3) / 2f
    }

    /** Classic overshoot curve scaled by [strength] (0 = crisp easeOutCubic, 0.42 = playful bounce). */
    fun easeOutBack(t: Float, strength: Float): Float {
        val x = t.coerceIn(0f, 1f)
        if (strength <= 0.01f) return easeOutCubic(x)
        val c1 = 1.70158f * (strength / 0.30f).coerceIn(0.25f, 1.6f)
        val c3 = c1 + 1f
        return 1f + c3 * (x - 1f).pow(3) + c1 * (x - 1f).pow(2)
    }

    /** Damped physical spring settle (0 -> 1 with gentle organic overshoot). */
    fun dampedSpring(t: Float, overshoot: Float): Float {
        val x = t.coerceIn(0f, 1f)
        if (x == 0f || x == 1f) return x
        val damping = (0.95f - overshoot * 0.9f).coerceIn(0.42f, 0.95f)
        val freq = 7.5f + overshoot * 10f
        return (1f - exp((-damping * freq * x).toDouble()) * cos((freq * x).toDouble())).toFloat()
            .coerceIn(-0.1f, 1.35f)
    }

    /** Normalized staggered progress inside [start, start + duration]. */
    private fun window(progress: Float, start: Float, duration: Float): Float =
        ((progress - start) / duration.coerceAtLeast(0.01f)).coerceIn(0f, 1f)

    /**
     * Computes full staggered choreography for a scene frame:
     *  - 0.00..0.22: Headline pill + title arrive with anticipation & ease-out
     *  - 0.06..0.38: Stickman arrives with squash & stretch + arc settle
     *  - 0.16..0.46: Prop enters with overshoot / spring pop
     *  - 0.22..0.42: Caption box glides smoothly upward
     *  - 0.91..1.00: Subtle accelerated exit hand-off to next scene
     */
    fun computeSceneChoreography(
        localProgress: Float,
        sceneDurationSec: Float,
        personality: MotionPersonality,
    ): SceneChoreography {
        val p = localProgress.coerceIn(0f, 1f)
        val safeDur = sceneDurationSec.coerceAtLeast(2.5f)
        // Stagger converted to normalized scene fraction (clamped so short & long scenes both feel crisp)
        val staggerFrac = (personality.staggerMs / 1000f / safeDur).coerceIn(0.025f, 0.075f)
        val speedScale = when (personality) {
            MotionPersonality.ENERGETIC -> 0.78f
            MotionPersonality.CORPORATE -> 0.88f
            MotionPersonality.PLAYFUL -> 1.00f
            MotionPersonality.PREMIUM -> 1.12f
        }

        // Camera: smooth ease-in-out instead of rigid linear pan/zoom
        val cameraProg = easeInOutCubic(p)

        // 1. Headline (first element on stage)
        val headT = window(p, 0.0f, 0.20f * speedScale)
        val headEased = easeOutQuart(headT)
        val headAnticipation = if (headT < 0.25f) -personality.anticipationAmount * sin(headT * 4f * PI).toFloat() else 0f
        val headAlpha = headEased
        val headOffsetY = (1f - headEased) * -1f + headAnticipation
        val headUnderline = easeOutCubic(window(p, staggerFrac * 0.8f, 0.22f * speedScale))

        // 2. Stickman (second beat — squash & stretch + arc landing)
        val stickT = window(p, staggerFrac, 0.30f * speedScale)
        val stickSpring = dampedSpring(stickT, personality.overshootFactor)
        val stickReveal = easeOutCubic(stickT)
        // Squash & stretch impulse strongest at mid-arrival then settles smoothly to (1,1)
        val impulse = sin(stickT * PI).toFloat().coerceAtLeast(0f) * (1f - stickT * 0.45f)
        val ss = personality.squashStretchAmount * impulse
        val stickScaleX = (1f + ss * 0.85f).coerceIn(0.84f, 1.18f)
        val stickScaleY = (1f - ss * 0.75f).coerceIn(0.84f, 1.18f)
        val stickOffsetY = (1f - stickSpring) * -1f

        // 3. Prop (third beat — expressive spring/overshoot pop)
        val propT = window(p, staggerFrac * 2.1f, 0.28f * speedScale)
        val propReveal = easeOutCubic(propT)
        val propScale = if (propT <= 0.001f) 0f else easeOutBack(propT, personality.overshootFactor).coerceIn(0f, 1.24f)
        val propOffsetY = (1f - easeOutBack(propT, personality.overshootFactor * 0.65f)) * 0.8f

        // 4. Caption box (fourth beat — calm glide-in so narration is readable quickly)
        val capT = window(p, staggerFrac * 2.6f, 0.19f * speedScale)
        val capEased = easeOutCubic(capT)
        val capAlpha = capEased
        val capOffsetY = (1f - capEased) * 1f

        // 5. Exit hand-off (last 8% accelerates gently with ease-in)
        val exitFade = if (p > 0.92f) {
            1f - easeInCubic(window(p, 0.92f, 0.08f)) * 0.35f
        } else {
            1f
        }

        return SceneChoreography(
            cameraProgress = cameraProg,
            headlineAlpha = (headAlpha * exitFade).coerceIn(0f, 1f),
            headlineOffsetY = headOffsetY,
            headlineUnderline = headUnderline,
            stickmanReveal = stickReveal,
            stickmanOffsetY = stickOffsetY,
            stickmanScaleX = stickScaleX,
            stickmanScaleY = stickScaleY,
            propReveal = propReveal,
            propScale = propScale,
            propOffsetY = propOffsetY,
            captionAlpha = (capAlpha * exitFade).coerceIn(0f, 1f),
            captionOffsetY = capOffsetY,
            exitFade = exitFade,
        )
    }

    /** Recommends a MotionPersonality when none is explicitly set, based on visual style. */
    fun recommendedForStyle(style: StickmanStyle): MotionPersonality = when (style) {
        StickmanStyle.NLM_KAWAII, StickmanStyle.B7_PIXEL_THEATER -> MotionPersonality.PLAYFUL
        StickmanStyle.NLM_ANIME, StickmanStyle.B3_RETRO_CRT, StickmanStyle.EXPLAINER_FIRESHIP -> MotionPersonality.ENERGETIC
        StickmanStyle.B9_WHITEBOARD, StickmanStyle.NLM_CLASSIC, StickmanStyle.NLM_HERITAGE, StickmanStyle.EXPLAINER_BRANCH, StickmanStyle.EXPLAINER_ABDAAL -> MotionPersonality.CORPORATE
        else -> MotionPersonality.PREMIUM
    }
}
