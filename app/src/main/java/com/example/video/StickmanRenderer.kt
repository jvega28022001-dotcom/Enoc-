package com.example.video

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private data class StylePalette(
    val bgTop: Int,
    val bgBottom: Int,
    val ink: Int,
    val accent: Int,
    val secondary: Int,
    val captionBg: Int,
    val captionText: Int,
    val floorColor: Int,
)

/**
 * Pure-code procedural Canvas renderer inspired by `stickman-video-director` (zero API, zero assets).
 * Renders the same crisp frames both for the live in-app Compose preview AND the real H.264 MP4 encoder.
 */
object StickmanRenderer {

    private fun paletteFor(style: StickmanStyle): StylePalette = when (style) {
        StickmanStyle.B9_WHITEBOARD -> StylePalette(
            bgTop = Color.parseColor("#FCFCFA"),
            bgBottom = Color.parseColor("#F1EFEA"),
            ink = Color.parseColor("#1A1C1E"),
            accent = Color.parseColor("#D49B1A"),
            secondary = Color.parseColor("#2B6CB0"),
            captionBg = Color.argb(225, 22, 24, 28),
            captionText = Color.parseColor("#FFF8E1"),
            floorColor = Color.parseColor("#C7C3B8"),
        )
        StickmanStyle.B1_MINIMAL -> StylePalette(
            bgTop = Color.parseColor("#F7F3EA"),
            bgBottom = Color.parseColor("#ECE5D5"),
            ink = Color.parseColor("#1D1A16"),
            accent = Color.parseColor("#C0392B"),
            secondary = Color.parseColor("#B89648"),
            captionBg = Color.argb(220, 29, 26, 22),
            captionText = Color.parseColor("#F8F2E4"),
            floorColor = Color.parseColor("#BDB4A2"),
        )
        StickmanStyle.B3_RETRO_CRT -> StylePalette(
            bgTop = Color.parseColor("#0A160E"),
            bgBottom = Color.parseColor("#030805"),
            ink = Color.parseColor("#4DFF88"),
            accent = Color.parseColor("#FFD166"),
            secondary = Color.parseColor("#22C55E"),
            captionBg = Color.argb(220, 6, 24, 12),
            captionText = Color.parseColor("#8CFFB2"),
            floorColor = Color.parseColor("#1B5E34"),
        )
        StickmanStyle.B7_PIXEL_THEATER -> StylePalette(
            bgTop = Color.parseColor("#1D1833"),
            bgBottom = Color.parseColor("#100D1E"),
            ink = Color.parseColor("#F4F1DE"),
            accent = Color.parseColor("#E07A5F"),
            secondary = Color.parseColor("#F2CC8F"),
            captionBg = Color.argb(235, 16, 13, 30),
            captionText = Color.parseColor("#F2CC8F"),
            floorColor = Color.parseColor("#3D405B"),
        )
        StickmanStyle.B10_SLICE_NIGHT -> StylePalette(
            bgTop = Color.parseColor("#0E2233"),
            bgBottom = Color.parseColor("#09131C"),
            ink = Color.parseColor("#E8EDF2"),
            accent = Color.parseColor("#E5B567"),
            secondary = Color.parseColor("#4FD1C5"),
            captionBg = Color.argb(225, 10, 20, 28),
            captionText = Color.parseColor("#F5E6C4"),
            floorColor = Color.parseColor("#1F3A4D"),
        )
        StickmanStyle.NLM_ANIME -> StylePalette(
            bgTop = Color.parseColor("#1F3561"),
            bgBottom = Color.parseColor("#0E1730"),
            ink = Color.parseColor("#FFFDF7"),
            accent = Color.parseColor("#FFB703"),
            secondary = Color.parseColor("#FF5D8F"),
            captionBg = Color.argb(225, 16, 22, 46),
            captionText = Color.parseColor("#FFF8E6"),
            floorColor = Color.parseColor("#4CC9F0"),
        )
        StickmanStyle.NLM_HERITAGE -> StylePalette(
            bgTop = Color.parseColor("#EFE2C6"),
            bgBottom = Color.parseColor("#DAC49B"),
            ink = Color.parseColor("#2B2118"),
            accent = Color.parseColor("#8C5A2B"),
            secondary = Color.parseColor("#6B4F35"),
            captionBg = Color.argb(228, 43, 33, 24),
            captionText = Color.parseColor("#F6ECD4"),
            floorColor = Color.parseColor("#8C6F4D"),
        )
        StickmanStyle.NLM_WATERCOLOR -> StylePalette(
            bgTop = Color.parseColor("#F4F8F6"),
            bgBottom = Color.parseColor("#DCEAE5"),
            ink = Color.parseColor("#253642"),
            accent = Color.parseColor("#457B9D"),
            secondary = Color.parseColor("#D4A373"),
            captionBg = Color.argb(215, 37, 54, 66),
            captionText = Color.parseColor("#F8FBF9"),
            floorColor = Color.parseColor("#84A59D"),
        )
        StickmanStyle.NLM_PAPERCRAFT -> StylePalette(
            bgTop = Color.parseColor("#F2ECE1"),
            bgBottom = Color.parseColor("#E1D6C4"),
            ink = Color.parseColor("#2B2D42"),
            accent = Color.parseColor("#E76F51"),
            secondary = Color.parseColor("#2A9D8F"),
            captionBg = Color.argb(232, 43, 45, 66),
            captionText = Color.parseColor("#FAF6F0"),
            floorColor = Color.parseColor("#B8AA95"),
        )
        StickmanStyle.NLM_RETRO_PRINT -> StylePalette(
            bgTop = Color.parseColor("#F4EBD0"),
            bgBottom = Color.parseColor("#E6D5A9"),
            ink = Color.parseColor("#1D3557"),
            accent = Color.parseColor("#D64933"),
            secondary = Color.parseColor("#E9C46A"),
            captionBg = Color.argb(232, 29, 53, 87),
            captionText = Color.parseColor("#F4EBD0"),
            floorColor = Color.parseColor("#457B9D"),
        )
        StickmanStyle.NLM_CLASSIC -> StylePalette(
            bgTop = Color.parseColor("#16171B"),
            bgBottom = Color.parseColor("#0D0E12"),
            ink = Color.parseColor("#F1EDE4"),
            accent = Color.parseColor("#C9A24B"),
            secondary = Color.parseColor("#9DA3AE"),
            captionBg = Color.argb(230, 12, 13, 17),
            captionText = Color.parseColor("#F4E8C8"),
            floorColor = Color.parseColor("#4E483A"),
        )
        StickmanStyle.NLM_KAWAII -> StylePalette(
            bgTop = Color.parseColor("#FFF0F6"),
            bgBottom = Color.parseColor("#E8F4FF"),
            ink = Color.parseColor("#4A3F55"),
            accent = Color.parseColor("#FF7AA2"),
            secondary = Color.parseColor("#8EECF5"),
            captionBg = Color.argb(222, 74, 63, 85),
            captionText = Color.parseColor("#FFF7FA"),
            floorColor = Color.parseColor("#CDB4DB"),
        )
        StickmanStyle.EXPLAINER_VOX -> StylePalette(
            bgTop = Color.parseColor("#F5F1E6"),
            bgBottom = Color.parseColor("#E7DFCE"),
            ink = Color.parseColor("#181818"),
            accent = Color.parseColor("#FACC15"),
            secondary = Color.parseColor("#DC2626"),
            captionBg = Color.argb(240, 24, 24, 24),
            captionText = Color.parseColor("#FEF08A"),
            floorColor = Color.parseColor("#B5AC9A"),
        )
        StickmanStyle.EXPLAINER_KURZGESAGT -> StylePalette(
            bgTop = Color.parseColor("#1A1347"),
            bgBottom = Color.parseColor("#0A0826"),
            ink = Color.parseColor("#FFFFFF"),
            accent = Color.parseColor("#00E5FF"),
            secondary = Color.parseColor("#FF6B6B"),
            captionBg = Color.argb(232, 14, 12, 42),
            captionText = Color.parseColor("#E0F7FF"),
            floorColor = Color.parseColor("#3B2F80"),
        )
        StickmanStyle.EXPLAINER_3B1B -> StylePalette(
            bgTop = Color.parseColor("#0B0F1A"),
            bgBottom = Color.parseColor("#06080F"),
            ink = Color.parseColor("#F0F4F8"),
            accent = Color.parseColor("#58C4DD"),
            secondary = Color.parseColor("#F4D35E"),
            captionBg = Color.argb(230, 10, 14, 24),
            captionText = Color.parseColor("#E3F6FC"),
            floorColor = Color.parseColor("#2A3B54"),
        )
        StickmanStyle.EXPLAINER_FERN -> StylePalette(
            bgTop = Color.parseColor("#182026"),
            bgBottom = Color.parseColor("#0E1418"),
            ink = Color.parseColor("#EDF2F4"),
            accent = Color.parseColor("#F59E0B"),
            secondary = Color.parseColor("#2DD4BF"),
            captionBg = Color.argb(235, 16, 22, 26),
            captionText = Color.parseColor("#F8FAFC"),
            floorColor = Color.parseColor("#334155"),
        )
        StickmanStyle.EXPLAINER_KEYNOTE -> StylePalette(
            bgTop = Color.parseColor("#1C1D22"),
            bgBottom = Color.parseColor("#0B0B0E"),
            ink = Color.parseColor("#F9FAFB"),
            accent = Color.parseColor("#D4AF37"),
            secondary = Color.parseColor("#94A3B8"),
            captionBg = Color.argb(228, 15, 16, 20),
            captionText = Color.parseColor("#F3F4F6"),
            floorColor = Color.parseColor("#374151"),
        )
        StickmanStyle.EXPLAINER_LEMMINO -> StylePalette(
            bgTop = Color.parseColor("#161618"),
            bgBottom = Color.parseColor("#09090B"),
            ink = Color.parseColor("#E5E5E5"),
            accent = Color.parseColor("#E0A458"),
            secondary = Color.parseColor("#B9382C"),
            captionBg = Color.argb(238, 12, 12, 14),
            captionText = Color.parseColor("#F5EFE6"),
            floorColor = Color.parseColor("#2E2C28"),
        )
        StickmanStyle.EXPLAINER_BRANCH -> StylePalette(
            bgTop = Color.parseColor("#0E2A47"),
            bgBottom = Color.parseColor("#07182B"),
            ink = Color.parseColor("#EBF5FF"),
            accent = Color.parseColor("#38BDF8"),
            secondary = Color.parseColor("#FDE047"),
            captionBg = Color.argb(234, 6, 22, 40),
            captionText = Color.parseColor("#E0F2FE"),
            floorColor = Color.parseColor("#1E4E79"),
        )
        StickmanStyle.EXPLAINER_HARRIS -> StylePalette(
            bgTop = Color.parseColor("#212722"),
            bgBottom = Color.parseColor("#121714"),
            ink = Color.parseColor("#F2EEE3"),
            accent = Color.parseColor("#EA584C"),
            secondary = Color.parseColor("#EAB308"),
            captionBg = Color.argb(236, 18, 22, 19),
            captionText = Color.parseColor("#FAF6EE"),
            floorColor = Color.parseColor("#3B473D"),
        )
        StickmanStyle.EXPLAINER_ABDAAL -> StylePalette(
            bgTop = Color.parseColor("#FAF6F0"),
            bgBottom = Color.parseColor("#EFE7DA"),
            ink = Color.parseColor("#1F2937"),
            accent = Color.parseColor("#4F7A65"),
            secondary = Color.parseColor("#D97757"),
            captionBg = Color.argb(235, 31, 41, 55),
            captionText = Color.parseColor("#FAF6F0"),
            floorColor = Color.parseColor("#CFC5B4"),
        )
        StickmanStyle.EXPLAINER_FIRESHIP -> StylePalette(
            bgTop = Color.parseColor("#13151B"),
            bgBottom = Color.parseColor("#0B0C10"),
            ink = Color.parseColor("#F8FAFC"),
            accent = Color.parseColor("#22C55E"),
            secondary = Color.parseColor("#EC4899"),
            captionBg = Color.argb(238, 12, 14, 20),
            captionText = Color.parseColor("#DCFCE7"),
            floorColor = Color.parseColor("#2D3342"),
        )
        StickmanStyle.EXPLAINER_MAGNATES -> StylePalette(
            bgTop = Color.parseColor("#1B1710"),
            bgBottom = Color.parseColor("#090806"),
            ink = Color.parseColor("#FDF8ED"),
            accent = Color.parseColor("#D4AF37"),
            secondary = Color.parseColor("#F59E0B"),
            captionBg = Color.argb(240, 14, 11, 7),
            captionText = Color.parseColor("#FEF3C7"),
            floorColor = Color.parseColor("#3F3520"),
        )
        StickmanStyle.EXPLAINER_POLYMATT -> StylePalette(
            bgTop = Color.parseColor("#E6ECF2"),
            bgBottom = Color.parseColor("#D4DEE8"),
            ink = Color.parseColor("#172033"),
            accent = Color.parseColor("#3B5BDB"),
            secondary = Color.parseColor("#E8590C"),
            captionBg = Color.argb(236, 23, 32, 51),
            captionText = Color.parseColor("#F1F5F9"),
            floorColor = Color.parseColor("#9FB0C4"),
        )
        StickmanStyle.EXPLAINER_COLDFUSION -> StylePalette(
            bgTop = Color.parseColor("#0D1530"),
            bgBottom = Color.parseColor("#060A18"),
            ink = Color.parseColor("#F0F9FF"),
            accent = Color.parseColor("#14F1D9"),
            secondary = Color.parseColor("#A78BFA"),
            captionBg = Color.argb(235, 9, 13, 30),
            captionText = Color.parseColor("#CCFBF1"),
            floorColor = Color.parseColor("#233262"),
        )
    }

    fun renderFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        style: StickmanStyle,
        scene: StickmanScene,
        localProgress: Float, // 0f..1f within scene
        globalTimeSec: Float,
        sceneCount: Int,
        bgBitmap: Bitmap? = null,
        motionPersonality: MotionPersonality = MotionPersonality.PREMIUM,
        includeStickman: Boolean = true,
    ) {
        val p = localProgress.coerceIn(0f, 1f)
        val w = width.toFloat()
        val h = height.toFloat()
        val pal = paletteFor(style)
        val isPortrait = h >= w
        val unit = min(w, h) / 720f

        // Compute universal motion-design choreography (easing, stagger, squash & stretch, overshoot)
        val choreo = MotionDesignEngine.computeSceneChoreography(
            localProgress = p,
            sceneDurationSec = scene.durationSec,
            personality = motionPersonality,
        )

        // 1. Background (hybrid image with eased Ken Burns OR pure-code procedural backdrop)
        if (bgBitmap != null && !bgBitmap.isRecycled) {
            drawBitmapBackground(canvas, w, h, bgBitmap, choreo.cameraProgress, scene.cameraMove, style)
        } else {
            drawBackground(canvas, w, h, style, pal, unit, globalTimeSec)
        }

        // Eased organic camera motion (no rigid linear pan/zoom)
        val drift = motionPersonality.cameraDriftStrength
        val camScale = when (scene.cameraMove) {
            CameraMove.ZOOM_IN -> 1f + (choreo.cameraProgress * 0.05f * drift)
            else -> 1f + (choreo.cameraProgress * 0.014f * drift)
        }
        val camOffsetX = when (scene.cameraMove) {
            CameraMove.PAN_LEFT -> (0.5f - choreo.cameraProgress) * 24f * unit * drift
            CameraMove.PAN_RIGHT -> (choreo.cameraProgress - 0.5f) * 24f * unit * drift
            else -> 0f
        }

        // Reveal factor for B9 progressive stroke-by-stroke whiteboard drawing
        val drawReveal = if (style == StickmanStyle.B9_WHITEBOARD) {
            (choreo.stickmanReveal).coerceIn(0.08f, 1f)
        } else {
            1f
        }

        canvas.save()
        canvas.translate(w / 2f + camOffsetX, h / 2f)
        canvas.scale(camScale, camScale)
        canvas.translate(-w / 2f, -h / 2f)

        // Floor baseline draws smoothly with ease-out
        val floorY = if (isPortrait) h * 0.665f else h * 0.72f
        val floorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.floorColor
            strokeWidth = 3f * unit
            strokeCap = Paint.Cap.ROUND
        }
        val floorEndX = w * 0.10f + (w * 0.80f * MotionDesignEngine.easeOutQuart(p / 0.28f))
        canvas.drawLine(w * 0.10f, floorY, floorEndX, floorY, floorPaint)

        // Stage positions (center graphic cleanly when Stickman character is OFF)
        val stickX = if (scene.prop == StickmanProp.NONE) w * 0.50f else if (isPortrait) w * 0.34f else w * 0.35f
        val propX = if (!includeStickman) w * 0.50f else if (isPortrait) w * 0.69f else w * 0.66f
        val propY = if (!includeStickman) (if (isPortrait) h * 0.48f else h * 0.47f) else if (isPortrait) h * 0.47f else h * 0.46f
        val propSize = (if (!includeStickman) {
            if (isPortrait) 212f else 192f
        } else {
            if (isPortrait) 142f else 132f
        }) * unit
        val figScale = (if (isPortrait) 1.05f else 0.92f) * unit

        // 2. Animated Stickman with squash & stretch + arc settle landing (optional via toggle)
        if (includeStickman && choreo.stickmanReveal > 0.01f) {
            canvas.save()
            val arcLift = choreo.stickmanOffsetY * (if (style == StickmanStyle.B9_WHITEBOARD) 12f else 56f) * unit
            canvas.translate(stickX, floorY + arcLift)
            canvas.scale(choreo.stickmanScaleX, choreo.stickmanScaleY)
            canvas.translate(-stickX, -floorY)
            drawStickman(
                canvas = canvas,
                cx = stickX,
                floorY = floorY,
                scale = figScale,
                pose = scene.pose,
                style = style,
                pal = pal,
                timeSec = globalTimeSec * (0.85f + 0.25f * motionPersonality.idleFloatAmplitude),
                reveal = drawReveal,
            )
            canvas.restore()
        }

        // 3. Procedural Prop / Graphic Card with staggered overshoot + organic arc float
        if (scene.prop != StickmanProp.NONE && choreo.propReveal > 0.01f && choreo.propScale > 0.01f) {
            val propArcY = choreo.propOffsetY * 38f * unit
            drawProp(
                canvas = canvas,
                prop = scene.prop,
                cx = propX,
                cy = propY + propArcY,
                size = propSize,
                pal = pal,
                style = style,
                timeSec = globalTimeSec,
                reveal = choreo.propScale,
                idleAmp = motionPersonality.idleFloatAmplitude,
            )
        }

        // 4. Whiteboard marker tip with organic follow-through arc when drawing in B9
        if (includeStickman && style == StickmanStyle.B9_WHITEBOARD && p < 0.44f) {
            val mp = MotionDesignEngine.easeInOutCubic(p / 0.44f)
            val markerX = stickX + sin(globalTimeSec * 12f) * 32f * unit + (mp * 185f * unit)
            val markerY = floorY - 120f * unit - cos(globalTimeSec * 9.5f) * 42f * unit
            drawMarkerTip(canvas, markerX, markerY, unit, pal)
        }

        canvas.restore()

        // 5. Top Scene Headline + Index Pill (stagger 1: anticipation + ease-out + underline draw)
        drawHeadline(canvas, w, h, scene, sceneCount, style, pal, unit, choreo)

        // 6. Bottom Timed Subtitles / Captions (stagger 4: smooth glide-in)
        drawCaptionBox(canvas, w, h, scene.caption.ifBlank { scene.narration }, pal, unit, style, choreo)

        // 7. Progress Strip at very bottom
        val totalProgress = ((scene.index + p) / sceneCount.coerceAtLeast(1)).coerceIn(0f, 1f)
        val progBg = Paint().apply { color = Color.argb(65, 255, 255, 255) }
        val progFg = Paint().apply { color = pal.accent }
        val barH = 7f * unit
        canvas.drawRect(0f, h - barH, w, h, progBg)
        canvas.drawRect(0f, h - barH, w * totalProgress, h, progFg)

        // 8. CRT Scanlines & Vignette overlay for B3
        if (style == StickmanStyle.B3_RETRO_CRT) {
            drawCrtOverlay(canvas, w, h, unit)
        }
    }

    private fun drawBackground(
        canvas: Canvas,
        w: Float,
        h: Float,
        style: StickmanStyle,
        pal: StylePalette,
        unit: Float,
        timeSec: Float,
    ) {
        val bgPaint = Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, h, pal.bgTop, pal.bgBottom, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        when (style) {
            StickmanStyle.B9_WHITEBOARD -> {
                val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(22, 120, 120, 110)
                    strokeWidth = 1f * unit
                }
                val step = 48f * unit
                var x = step
                while (x < w) {
                    canvas.drawLine(x, 0f, x, h, grid)
                    x += step
                }
                var y = step
                while (y < h) {
                    canvas.drawLine(0f, y, w, y, grid)
                    y += step
                }
            }
            StickmanStyle.B1_MINIMAL -> {
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(45, 90, 75, 50)
                    this.style = Paint.Style.STROKE
                    strokeWidth = 2.5f * unit
                }
                canvas.drawRect(22f * unit, 22f * unit, w - 22f * unit, h - 22f * unit, border)
            }
            StickmanStyle.B7_PIXEL_THEATER -> {
                // Retro stage curtains + pixel stars
                val curtainPaint = Paint().apply { color = Color.parseColor("#6D2E46") }
                val cw = w * 0.08f
                canvas.drawRect(0f, 0f, cw, h, curtainPaint)
                canvas.drawRect(w - cw, 0f, w, h, curtainPaint)
                val starPaint = Paint().apply { color = pal.secondary }
                for (i in 0..14) {
                    val sx = (w * 0.14f) + ((i * 173) % 72) / 100f * w
                    val sy = (h * 0.18f) + ((i * 97) % 34) / 100f * h
                    val blink = if (((timeSec * 3f).toInt() + i) % 5 == 0) 6f else 3.5f
                    canvas.drawRect(sx, sy, sx + blink * unit, sy + blink * unit, starPaint)
                }
            }
            StickmanStyle.B10_SLICE_NIGHT -> {
                // Cozy warm lamp glow + moonlit window hint
                val glow = Paint().apply {
                    shader = RadialGradient(
                        w * 0.78f,
                        h * 0.24f,
                        260f * unit,
                        Color.argb(65, 229, 181, 103),
                        Color.TRANSPARENT,
                        Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(0f, 0f, w, h, glow)
                val moon = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(190, 245, 230, 196) }
                canvas.drawCircle(w * 0.80f, h * 0.19f, 26f * unit, moon)
            }
            StickmanStyle.B3_RETRO_CRT -> {
                val glow = Paint().apply {
                    shader = RadialGradient(
                        w * 0.5f,
                        h * 0.45f,
                        maxOf(w, h) * 0.65f,
                        Color.argb(42, 77, 255, 136),
                        Color.TRANSPARENT,
                        Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(0f, 0f, w, h, glow)
            }
            StickmanStyle.NLM_ANIME -> {
                // Radiant cel sky glow + dynamic radial speedlines
                val sun = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        w * 0.5f,
                        h * 0.42f,
                        maxOf(w, h) * 0.55f,
                        Color.argb(95, 255, 183, 3),
                        Color.TRANSPARENT,
                        Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(0f, 0f, w, h, sun)
                val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(48, 255, 255, 255)
                    strokeWidth = 2.6f * unit
                }
                val rays = 20
                for (i in 0 until rays) {
                    val ang = (i * (360f / rays) + timeSec * 12f) * PI / 180.0
                    val rIn = maxOf(w, h) * 0.34f
                    val rOut = maxOf(w, h) * 0.78f
                    canvas.drawLine(
                        w / 2f + (cos(ang) * rIn).toFloat(),
                        h * 0.44f + (sin(ang) * rIn).toFloat(),
                        w / 2f + (cos(ang) * rOut).toFloat(),
                        h * 0.44f + (sin(ang) * rOut).toFloat(),
                        linePaint,
                    )
                }
            }
            StickmanStyle.NLM_HERITAGE -> {
                // Aged double ornamental parchment border + corner ticks
                val outer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(120, 107, 79, 53)
                    this.style = Paint.Style.STROKE
                    strokeWidth = 3.2f * unit
                }
                val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(80, 140, 90, 43)
                    this.style = Paint.Style.STROKE
                    strokeWidth = 1.4f * unit
                }
                val m1 = 20f * unit
                val m2 = 30f * unit
                canvas.drawRect(m1, m1, w - m1, h - m1, outer)
                canvas.drawRect(m2, m2, w - m2, h - m2, inner)
                val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(140, 140, 90, 43) }
                canvas.drawCircle(m1, m1, 7f * unit, dot)
                canvas.drawCircle(w - m1, m1, 7f * unit, dot)
                canvas.drawCircle(m1, h - m1, 7f * unit, dot)
                canvas.drawCircle(w - m1, h - m1, 7f * unit, dot)
            }
            StickmanStyle.NLM_WATERCOLOR -> {
                // Translucent layered watercolor washes
                val wash1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(w * 0.25f, h * 0.30f, w * 0.6f, Color.argb(72, 69, 123, 157), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                }
                val wash2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(w * 0.78f, h * 0.65f, w * 0.55f, Color.argb(66, 212, 163, 115), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                }
                val wash3 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(w * 0.62f, h * 0.24f, w * 0.45f, Color.argb(56, 132, 165, 157), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                }
                canvas.drawRect(0f, 0f, w, h, wash1)
                canvas.drawRect(0f, 0f, w, h, wash2)
                canvas.drawRect(0f, 0f, w, h, wash3)
            }
            StickmanStyle.NLM_PAPERCRAFT -> {
                // Stacked cardstock hills with soft drop shadows
                val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(38, 43, 45, 66) }
                val layer1 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E6D5C3") }
                val layer2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#B8D8D0") }
                val p1 = Path().apply {
                    moveTo(0f, h * 0.78f)
                    quadTo(w * 0.3f, h * 0.62f, w * 0.68f, h * 0.74f)
                    quadTo(w * 0.88f, h * 0.80f, w, h * 0.68f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                canvas.save()
                canvas.translate(0f, -8f * unit)
                canvas.drawPath(p1, shadow)
                canvas.restore()
                canvas.drawPath(p1, layer1)
                val p2 = Path().apply {
                    moveTo(0f, h * 0.86f)
                    quadTo(w * 0.42f, h * 0.76f, w, h * 0.84f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                canvas.save()
                canvas.translate(0f, -6f * unit)
                canvas.drawPath(p2, shadow)
                canvas.restore()
                canvas.drawPath(p2, layer2)
            }
            StickmanStyle.NLM_RETRO_PRINT -> {
                // Bold mid-century diagonal ribbon + subtle halftone dot field
                val stripe = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(55, 214, 73, 51) }
                val ribbon = Path().apply {
                    moveTo(0f, h * 0.14f)
                    lineTo(w, h * 0.06f)
                    lineTo(w, h * 0.20f)
                    lineTo(0f, h * 0.28f)
                    close()
                }
                canvas.drawPath(ribbon, stripe)
                val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(28, 29, 53, 87) }
                val step = 36f * unit
                var y = step
                while (y < h) {
                    var x = step
                    while (x < w) {
                        canvas.drawCircle(x, y, 2.5f * unit, dot)
                        x += step
                    }
                    y += step
                }
            }
            StickmanStyle.NLM_CLASSIC -> {
                // Refined gold editorial frame + subtle top vignette
                val goldFrame = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(120, 201, 162, 75)
                    this.style = Paint.Style.STROKE
                    strokeWidth = 1.8f * unit
                }
                val pad = 26f * unit
                canvas.drawRect(pad, pad, w - pad, h - pad, goldFrame)
                val topGlow = Paint().apply {
                    shader = RadialGradient(w * 0.5f, h * 0.12f, w * 0.7f, Color.argb(38, 201, 162, 75), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                }
                canvas.drawRect(0f, 0f, w, h, topGlow)
            }
            StickmanStyle.NLM_KAWAII -> {
                // Pastel floating clouds + twinkles
                val cloud = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(180, 255, 255, 255) }
                val drift = sin(timeSec * 0.8f) * 18f * unit
                drawCloud(canvas, w * 0.22f + drift, h * 0.24f, 44f * unit, cloud)
                drawCloud(canvas, w * 0.78f - drift, h * 0.28f, 38f * unit, cloud)
                val spark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.accent }
                for (i in 0..6) {
                    val sx = w * (0.14f + (i * 0.12f))
                    val sy = h * (0.20f + ((i * 31) % 18) / 100f)
                    val sr = (4f + sin(timeSec * 3f + i) * 2f) * unit
                    canvas.drawCircle(sx, sy, sr, spark)
                }
            }
            StickmanStyle.EXPLAINER_VOX -> {
                // Newsprint grid + bold highlighter tape strips + halftone dots
                val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(26, 24, 24, 24) }
                val step = 32f * unit
                var y = step
                while (y < h) {
                    var x = step
                    while (x < w) {
                        canvas.drawCircle(x, y, 2f * unit, dot)
                        x += step
                    }
                    y += step
                }
                val tapeY = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(115, 250, 204, 21) }
                canvas.save()
                canvas.rotate(-2.5f, w * 0.5f, h * 0.22f)
                canvas.drawRect(-w * 0.05f, h * 0.18f, w * 1.05f, h * 0.24f, tapeY)
                canvas.restore()
                val rule = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.secondary; strokeWidth = 4f * unit }
                canvas.drawLine(w * 0.08f, h * 0.72f, w * 0.92f, h * 0.72f, rule)
            }
            StickmanStyle.EXPLAINER_KURZGESAGT -> {
                // Deep space radial glow + layered geometric planetary orbs + crisp stars
                val glow1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(w * 0.22f, h * 0.28f, w * 0.42f, Color.argb(95, 0, 229, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                }
                val glow2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(w * 0.80f, h * 0.62f, w * 0.36f, Color.argb(85, 255, 107, 107), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                }
                canvas.drawRect(0f, 0f, w, h, glow1)
                canvas.drawRect(0f, 0f, w, h, glow2)
                val orbit = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(55, 255, 255, 255)
                    this.style = Paint.Style.STROKE
                    strokeWidth = 1.6f * unit
                }
                canvas.drawCircle(w * 0.5f, h * 0.48f, min(w, h) * 0.36f, orbit)
                val orbAngle = timeSec * 0.35f
                val ox = w * 0.5f + cos(orbAngle) * min(w, h) * 0.36f
                val oy = h * 0.48f + sin(orbAngle) * min(w, h) * 0.36f
                canvas.drawCircle(ox, oy, 14f * unit, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.accent })
            }
            StickmanStyle.EXPLAINER_3B1B -> {
                // Crisp coordinate blackboard grid + sine wave trace in glowing cyan/gold
                val gridMinor = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(38, 88, 196, 221)
                    strokeWidth = 1.2f * unit
                }
                val step = 56f * unit
                var gx = (w * 0.5f) % step
                while (gx < w) {
                    canvas.drawLine(gx, 0f, gx, h, gridMinor)
                    gx += step
                }
                var gy = (h * 0.5f) % step
                while (gy < h) {
                    canvas.drawLine(0f, gy, w, gy, gridMinor)
                    gy += step
                }
                val axis = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(120, 240, 244, 248)
                    strokeWidth = 2.4f * unit
                }
                canvas.drawLine(w * 0.08f, h * 0.50f, w * 0.92f, h * 0.50f, axis)
                canvas.drawLine(w * 0.50f, h * 0.16f, w * 0.50f, h * 0.80f, axis)
                val wavePath = Path()
                var started = false
                var wx = w * 0.10f
                while (wx <= w * 0.90f) {
                    val norm = (wx - w * 0.10f) / (w * 0.80f)
                    val wy = h * 0.50f - sin(norm * PI * 3.0 + timeSec * 1.4).toFloat() * 58f * unit
                    if (!started) {
                        wavePath.moveTo(wx, wy)
                        started = true
                    } else {
                        wavePath.lineTo(wx, wy)
                    }
                    wx += 12f * unit
                }
                canvas.drawPath(
                    wavePath,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = pal.secondary
                        this.style = Paint.Style.STROKE
                        strokeWidth = 3.2f * unit
                    },
                )
            }
            StickmanStyle.EXPLAINER_FERN -> {
                // Dark slate isometric diagonal grid + floating documentary corner ticks
                val iso = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(30, 148, 163, 184)
                    strokeWidth = 1.2f * unit
                }
                val step = 64f * unit
                var offset = -h
                while (offset < w + h) {
                    canvas.drawLine(offset, 0f, offset + h * 0.6f, h, iso)
                    canvas.drawLine(offset, h, offset + h * 0.6f, 0f, iso)
                    offset += step
                }
                val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(w * 0.5f, h * 0.45f, min(w, h) * 0.65f, Color.argb(40, 45, 212, 191), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                }
                canvas.drawRect(0f, 0f, w, h, glow)
            }
            StickmanStyle.EXPLAINER_KEYNOTE -> {
                // Sleek stage radial spotlight + subtle horizontal glass divider
                val spot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(w * 0.5f, h * 0.36f, max(w, h) * 0.62f, Color.argb(65, 212, 175, 55), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                }
                canvas.drawRect(0f, 0f, w, h, spot)
                val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(48, 255, 255, 255)
                    this.style = Paint.Style.STROKE
                    strokeWidth = 1.5f * unit
                }
                canvas.drawRoundRect(RectF(28f * unit, 28f * unit, w - 28f * unit, h - 28f * unit), 24f * unit, 24f * unit, frame)
            }
            StickmanStyle.EXPLAINER_LEMMINO -> {
                // Dark investigative dossier reticle + subtle amber compass sweep + film crosshair
                val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(46, 224, 164, 88)
                    this.style = Paint.Style.STROKE
                    strokeWidth = 1.4f * unit
                }
                val rBase = min(w, h) * 0.34f
                canvas.drawCircle(w * 0.5f, h * 0.48f, rBase, ring)
                canvas.drawCircle(w * 0.5f, h * 0.48f, rBase * 0.65f, ring)
                val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(65, 229, 229, 229)
                    strokeWidth = 1.2f * unit
                }
                canvas.drawLine(w * 0.5f - rBase * 1.15f, h * 0.48f, w * 0.5f + rBase * 1.15f, h * 0.48f, tick)
                canvas.drawLine(w * 0.5f, h * 0.48f - rBase * 1.15f, w * 0.5f, h * 0.48f + rBase * 1.15f, tick)
                val angle = timeSec * 0.25f
                val px = w * 0.5f + cos(angle) * rBase
                val py = h * 0.48f + sin(angle) * rBase
                canvas.drawCircle(px, py, 6f * unit, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.secondary })
                val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(120, 185, 56, 44) }
                canvas.drawRect(w * 0.06f, h * 0.08f, w * 0.22f, h * 0.088f, bar)
            }
            StickmanStyle.EXPLAINER_BRANCH -> {
                // Engineering blueprint millimeter grid + subtle dimension lines
                val minor = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(26, 186, 230, 253)
                    strokeWidth = 1f * unit
                }
                val major = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(56, 56, 189, 248)
                    strokeWidth = 1.6f * unit
                }
                val step = 28f * unit
                var i = 0
                var x = 0f
                while (x <= w) {
                    canvas.drawLine(x, 0f, x, h, if (i % 4 == 0) major else minor)
                    x += step; i++
                }
                i = 0
                var y = 0f
                while (y <= h) {
                    canvas.drawLine(0f, y, w, y, if (i % 4 == 0) major else minor)
                    y += step; i++
                }
                val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(95, 235, 245, 255)
                    this.style = Paint.Style.STROKE
                    strokeWidth = 2f * unit
                }
                canvas.drawRect(24f * unit, 24f * unit, w - 24f * unit, h - 24f * unit, frame)
                val pulseR = (20f + sin(timeSec * 2f) * 6f) * unit
                canvas.drawCircle(w * 0.80f, h * 0.26f, pulseR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(80, 253, 224, 71)
                    this.style = Paint.Style.STROKE
                    strokeWidth = 2f * unit
                })
            }
            StickmanStyle.EXPLAINER_HARRIS -> {
                // Topographic contour arcs + dashed map route + coral marker pin
                val contour = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(42, 242, 238, 227)
                    this.style = Paint.Style.STROKE
                    strokeWidth = 1.4f * unit
                }
                for (k in 1..5) {
                    canvas.drawOval(
                        RectF(w * (0.04f - k * 0.04f), h * (0.18f + k * 0.05f), w * (0.64f + k * 0.08f), h * (0.88f - k * 0.04f)),
                        contour,
                    )
                }
                val route = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = pal.secondary
                    this.style = Paint.Style.STROKE
                    strokeWidth = 3f * unit
                    pathEffect = DashPathEffect(floatArrayOf(14f * unit, 10f * unit), -timeSec * 22f * unit)
                }
                val routePath = Path().apply {
                    moveTo(w * 0.14f, h * 0.68f)
                    quadTo(w * 0.45f, h * 0.30f, w * 0.84f, h * 0.42f)
                }
                canvas.drawPath(routePath, route)
                canvas.drawCircle(w * 0.84f, h * 0.42f, 9f * unit, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.accent })
                canvas.drawCircle(w * 0.14f, h * 0.68f, 6f * unit, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.secondary })
            }
            StickmanStyle.EXPLAINER_ABDAAL -> {
                // Soft rounded floating card accents on warm cream canvas
                val card1 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(140, 255, 255, 255) }
                val drift = sin(timeSec * 0.9f) * 8f * unit
                canvas.drawRoundRect(
                    RectF(w * 0.06f, h * 0.12f + drift, w * 0.46f, h * 0.44f + drift),
                    24f * unit, 24f * unit, card1,
                )
                canvas.drawRoundRect(
                    RectF(w * 0.56f, h * 0.46f - drift, w * 0.94f, h * 0.78f - drift),
                    24f * unit, 24f * unit, card1,
                )
                val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(68, 79, 122, 101) }
                canvas.drawCircle(w * 0.84f, h * 0.18f, 26f * unit, dot)
                canvas.drawCircle(w * 0.16f, h * 0.74f, 18f * unit, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(60, 217, 119, 87) })
            }
            StickmanStyle.EXPLAINER_FIRESHIP -> {
                // Dark IDE header strip + glowing syntax bars + subtle scan accent
                val header = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(200, 22, 26, 36) }
                canvas.drawRect(0f, 0f, w, h * 0.08f, header)
                val dotR = 7f * unit
                canvas.drawCircle(26f * unit, h * 0.04f, dotR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#EF4444") })
                canvas.drawCircle(48f * unit, h * 0.04f, dotR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F59E0B") })
                canvas.drawCircle(70f * unit, h * 0.04f, dotR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#22C55E") })
                val barG = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(46, 34, 197, 94) }
                val barM = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(40, 236, 72, 153) }
                for (row in 0..7) {
                    val by = h * (0.16f + row * 0.08f)
                    val bw = w * (0.20f + ((row * 37) % 35) / 100f)
                    canvas.drawRoundRect(RectF(w * 0.07f, by, w * 0.07f + bw, by + 10f * unit), 5f * unit, 5f * unit, if (row % 2 == 0) barG else barM)
                }
            }
            StickmanStyle.EXPLAINER_MAGNATES -> {
                // Diagonal golden cinema rays + double gold editorial border
                val beam = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, w * 0.8f, h,
                        intArrayOf(Color.argb(58, 212, 175, 55), Color.TRANSPARENT),
                        null, Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(0f, 0f, w, h, beam)
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(95, 212, 175, 55)
                    this.style = Paint.Style.STROKE
                    strokeWidth = 2f * unit
                }
                canvas.drawRect(22f * unit, 22f * unit, w - 22f * unit, h - 22f * unit, border)
                val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(42, 245, 158, 11)
                    this.style = Paint.Style.STROKE
                    strokeWidth = 1f * unit
                }
                canvas.drawRect(34f * unit, 34f * unit, w - 34f * unit, h - 34f * unit, inner)
            }
            StickmanStyle.EXPLAINER_POLYMATT -> {
                // Flat geometric overlapping indigo & coral blocks
                val shift = sin(timeSec * 0.6f) * 10f * unit
                canvas.drawRect(w * 0.62f, h * 0.08f + shift, w * 1.02f, h * 0.42f + shift, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(36, 59, 91, 219) })
                canvas.drawCircle(w * 0.14f, h * 0.28f - shift, min(w, h) * 0.18f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(34, 232, 89, 12) })
                canvas.drawRect(0f, h * 0.72f, w * 0.44f, h, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(28, 23, 32, 51) })
            }
            StickmanStyle.EXPLAINER_COLDFUSION -> {
                // Midnight sky glow + dual flowing turquoise/violet waveform ribbons
                val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(w * 0.72f, h * 0.26f, max(w, h) * 0.55f, Color.argb(72, 167, 139, 250), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                }
                canvas.drawRect(0f, 0f, w, h, glow)
                val wave1 = Path()
                val wave2 = Path()
                var started = false
                var wx = 0f
                while (wx <= w) {
                    val norm = wx / w.coerceAtLeast(1f)
                    val wy1 = h * 0.64f + sin(norm * PI * 2.5 + timeSec * 1.1).toFloat() * 34f * unit
                    val wy2 = h * 0.70f + cos(norm * PI * 2.0 - timeSec * 0.9).toFloat() * 28f * unit
                    if (!started) {
                        wave1.moveTo(wx, wy1); wave2.moveTo(wx, wy2); started = true
                    } else {
                        wave1.lineTo(wx, wy1); wave2.lineTo(wx, wy2)
                    }
                    wx += 16f * unit
                }
                canvas.drawPath(wave1, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(135, 20, 241, 217)
                    this.style = Paint.Style.STROKE
                    strokeWidth = 3.2f * unit
                })
                canvas.drawPath(wave2, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(115, 167, 139, 250)
                    this.style = Paint.Style.STROKE
                    strokeWidth = 2.6f * unit
                })
            }
        }
    }

    private fun drawBitmapBackground(
        canvas: Canvas,
        w: Float,
        h: Float,
        bitmap: Bitmap,
        localProgress: Float,
        cameraMove: CameraMove,
        style: StickmanStyle,
    ) {
        val bw = bitmap.width.toFloat().coerceAtLeast(1f)
        val bh = bitmap.height.toFloat().coerceAtLeast(1f)
        val scaleBase = max(w / bw, h / bh)
        val zoom = when (cameraMove) {
            CameraMove.ZOOM_IN -> 1.0f + localProgress * 0.08f
            CameraMove.STATIC -> 1.03f
            else -> 1.06f
        }
        val drawW = bw * scaleBase * zoom
        val drawH = bh * scaleBase * zoom
        val panX = when (cameraMove) {
            CameraMove.PAN_LEFT -> (0.5f - localProgress) * (drawW - w) * 0.5f
            CameraMove.PAN_RIGHT -> (localProgress - 0.5f) * (drawW - w) * 0.5f
            else -> 0f
        }
        val left = (w - drawW) / 2f + panX
        val top = (h - drawH) / 2f
        val dst = RectF(left, top, left + drawW, top + drawH)
        val src = Rect(0, 0, bitmap.width, bitmap.height)
        val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(bitmap, src, dst, imgPaint)

        // Subtle readability scrim so text, captions, and stickman stay crisp over any image
        val isLight = style in setOf(
            StickmanStyle.B9_WHITEBOARD,
            StickmanStyle.B1_MINIMAL,
            StickmanStyle.NLM_HERITAGE,
            StickmanStyle.NLM_WATERCOLOR,
            StickmanStyle.NLM_PAPERCRAFT,
            StickmanStyle.NLM_RETRO_PRINT,
            StickmanStyle.NLM_KAWAII,
            StickmanStyle.EXPLAINER_VOX,
            StickmanStyle.EXPLAINER_ABDAAL,
            StickmanStyle.EXPLAINER_POLYMATT,
        )
        val scrimTop = if (isLight) Color.argb(150, 248, 245, 236) else Color.argb(145, 10, 12, 18)
        val scrimMid = if (isLight) Color.argb(72, 248, 245, 236) else Color.argb(70, 10, 12, 18)
        val scrim = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, h,
                intArrayOf(scrimTop, scrimMid, scrimTop),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w, h, scrim)
    }

    private fun drawCloud(canvas: Canvas, cx: Float, cy: Float, r: Float, paint: Paint) {
        canvas.drawCircle(cx, cy, r * 0.65f, paint)
        canvas.drawCircle(cx - r * 0.55f, cy + r * 0.14f, r * 0.45f, paint)
        canvas.drawCircle(cx + r * 0.55f, cy + r * 0.14f, r * 0.48f, paint)
    }

    private fun drawStickman(
        canvas: Canvas,
        cx: Float,
        floorY: Float,
        scale: Float,
        pose: StickmanPose,
        style: StickmanStyle,
        pal: StylePalette,
        timeSec: Float,
        reveal: Float,
    ) {
        val strokeW = (if (style == StickmanStyle.B7_PIXEL_THEATER) 13f else 9.5f) * scale
        val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.ink
            this.style = Paint.Style.STROKE
            strokeWidth = strokeW
            strokeCap = if (style == StickmanStyle.B7_PIXEL_THEATER) Paint.Cap.SQUARE else Paint.Cap.ROUND
            strokeJoin = if (style == StickmanStyle.B7_PIXEL_THEATER) Paint.Join.MITER else Paint.Join.ROUND
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.accent
            this.style = Paint.Style.STROKE
            strokeWidth = 5f * scale
            strokeCap = Paint.Cap.ROUND
        }

        val bob = when (pose) {
            StickmanPose.WALKING -> kotlin.math.abs(sin(timeSec * 8f)) * 12f * scale
            StickmanPose.CELEBRATING -> kotlin.math.abs(sin(timeSec * 6f)) * 22f * scale
            StickmanPose.TALKING -> sin(timeSec * 5f) * 4f * scale
            else -> sin(timeSec * 2.2f) * 3.5f * scale
        }

        val headR = 38f * scale
        val headCy = floorY - 236f * scale - bob
        val neckY = headCy + headR + 4f * scale
        val hipY = floorY - 98f * scale - bob

        // Legs
        val legSwing = if (pose == StickmanPose.WALKING) sin(timeSec * 8f) * 34f * scale else 0f
        val leftFootX = cx - 34f * scale + legSwing
        val rightFootX = cx + 34f * scale - legSwing
        if (reveal > 0.10f) {
            canvas.drawLine(cx, hipY, leftFootX, floorY, inkPaint)
            canvas.drawLine(cx, hipY, rightFootX, floorY, inkPaint)
        }

        // Torso
        if (reveal > 0.25f) {
            canvas.drawLine(cx, neckY, cx, hipY, inkPaint)
        }

        // Arms per pose
        val shoulderY = neckY + 26f * scale
        val wave = sin(timeSec * 6.5f) * 18f * scale
        val (lElbowX, lElbowY, lHandX, lHandY) = when (pose) {
            StickmanPose.POINTING -> listOf(cx - 42f * scale, shoulderY + 34f * scale, cx - 54f * scale, shoulderY + 62f * scale)
            StickmanPose.THINKING -> listOf(cx - 44f * scale, shoulderY + 22f * scale, cx - 18f * scale, headCy + 26f * scale)
            StickmanPose.CELEBRATING -> listOf(cx - 48f * scale, shoulderY - 28f * scale, cx - 72f * scale, headCy - 42f * scale - wave * 0.4f)
            StickmanPose.SHOCKED -> listOf(cx - 56f * scale, shoulderY - 12f * scale, cx - 76f * scale, headCy - 8f * scale)
            StickmanPose.TYPING -> listOf(cx - 32f * scale, shoulderY + 34f * scale, cx + 10f * scale, shoulderY + 46f * scale + wave * 0.25f)
            StickmanPose.WALKING -> listOf(cx - 32f * scale - legSwing * 0.6f, shoulderY + 30f * scale, cx - 44f * scale - legSwing * 0.8f, shoulderY + 60f * scale)
            StickmanPose.TALKING -> listOf(cx - 46f * scale, shoulderY + 24f * scale, cx - 64f * scale, shoulderY - 2f * scale + wave * 0.4f)
            StickmanPose.IDLE -> listOf(cx - 38f * scale, shoulderY + 36f * scale, cx - 46f * scale, shoulderY + 68f * scale)
        }
        val (rElbowX, rElbowY, rHandX, rHandY) = when (pose) {
            StickmanPose.POINTING -> listOf(cx + 48f * scale, shoulderY + 4f * scale, cx + 114f * scale, shoulderY - 18f * scale + wave * 0.2f)
            StickmanPose.THINKING -> listOf(cx + 36f * scale, shoulderY + 34f * scale, cx + 12f * scale, hipY - 12f * scale)
            StickmanPose.CELEBRATING -> listOf(cx + 48f * scale, shoulderY - 28f * scale, cx + 72f * scale, headCy - 42f * scale + wave * 0.4f)
            StickmanPose.SHOCKED -> listOf(cx + 56f * scale, shoulderY - 12f * scale, cx + 76f * scale, headCy - 8f * scale)
            StickmanPose.TYPING -> listOf(cx + 46f * scale, shoulderY + 30f * scale, cx + 78f * scale, shoulderY + 44f * scale - wave * 0.25f)
            StickmanPose.WALKING -> listOf(cx + 32f * scale + legSwing * 0.6f, shoulderY + 30f * scale, cx + 44f * scale + legSwing * 0.8f, shoulderY + 60f * scale)
            StickmanPose.TALKING -> listOf(cx + 48f * scale, shoulderY + 18f * scale, cx + 78f * scale, shoulderY - 10f * scale - wave * 0.45f)
            StickmanPose.IDLE -> listOf(cx + 38f * scale, shoulderY + 36f * scale, cx + 46f * scale, shoulderY + 68f * scale)
        }

        if (reveal > 0.42f) {
            canvas.drawLine(cx, shoulderY, lElbowX, lElbowY, inkPaint)
            canvas.drawLine(lElbowX, lElbowY, lHandX, lHandY, inkPaint)
            canvas.drawLine(cx, shoulderY, rElbowX, rElbowY, inkPaint)
            canvas.drawLine(rElbowX, rElbowY, rHandX, rHandY, inkPaint)
        }

        // Head
        if (reveal > 0.58f) {
            val headFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.bgTop }
            if (style == StickmanStyle.B7_PIXEL_THEATER) {
                canvas.drawRect(cx - headR, headCy - headR, cx + headR, headCy + headR, headFill)
                canvas.drawRect(cx - headR, headCy - headR, cx + headR, headCy + headR, inkPaint)
            } else {
                canvas.drawCircle(cx, headCy, headR, headFill)
                canvas.drawCircle(cx, headCy, headR, inkPaint)
            }
        }

        // Expressive Face
        if (reveal > 0.80f) {
            val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.ink }
            val eyeR = if (style == StickmanStyle.NLM_KAWAII) 6.0f * scale else 4.5f * scale
            canvas.drawCircle(cx - 12f * scale, headCy - 6f * scale, eyeR, eyePaint)
            canvas.drawCircle(cx + 12f * scale, headCy - 6f * scale, eyeR, eyePaint)
            if (style == StickmanStyle.NLM_KAWAII) {
                val shine = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
                canvas.drawCircle(cx - 14f * scale, headCy - 8f * scale, 2.2f * scale, shine)
                canvas.drawCircle(cx + 10f * scale, headCy - 8f * scale, 2.2f * scale, shine)
                val blush = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(130, 255, 122, 162) }
                canvas.drawOval(RectF(cx - 26f * scale, headCy + 2f * scale, cx - 14f * scale, headCy + 10f * scale), blush)
                canvas.drawOval(RectF(cx + 14f * scale, headCy + 2f * scale, cx + 26f * scale, headCy + 10f * scale), blush)
            }

            val mouthPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = pal.ink
                this.style = Paint.Style.STROKE
                strokeWidth = 4.2f * scale
                strokeCap = Paint.Cap.ROUND
            }
            when (pose) {
                StickmanPose.TALKING -> {
                    val open = 5f + kotlin.math.abs(sin(timeSec * 12f)) * 9f
                    canvas.drawOval(
                        RectF(cx - 10f * scale, headCy + 10f * scale - open * 0.5f * scale, cx + 10f * scale, headCy + 10f * scale + open * 0.5f * scale),
                        mouthPaint,
                    )
                }
                StickmanPose.SHOCKED -> {
                    canvas.drawCircle(cx, headCy + 14f * scale, 8.5f * scale, mouthPaint)
                }
                StickmanPose.CELEBRATING, StickmanPose.POINTING -> {
                    canvas.drawArc(
                        RectF(cx - 15f * scale, headCy + 2f * scale, cx + 15f * scale, headCy + 22f * scale),
                        10f,
                        160f,
                        false,
                        mouthPaint,
                    )
                }
                else -> {
                    canvas.drawLine(cx - 10f * scale, headCy + 14f * scale, cx + 10f * scale, headCy + 13f * scale, mouthPaint)
                }
            }
        }

        // Accent tie/scarf signature detail
        if (reveal > 0.65f) {
            canvas.drawLine(cx, neckY + 4f * scale, cx + 6f * scale, neckY + 34f * scale, accentPaint)
        }
    }

    private fun drawProp(
        canvas: Canvas,
        prop: StickmanProp,
        cx: Float,
        cy: Float,
        size: Float,
        pal: StylePalette,
        style: StickmanStyle,
        timeSec: Float,
        reveal: Float,
        idleAmp: Float = 1f,
    ) {
        canvas.save()
        canvas.translate(cx, cy + sin(timeSec * 3f) * (size * 0.04f * idleAmp))
        val popScale = reveal.coerceIn(0.05f, 1.24f)
        canvas.scale(popScale, popScale)

        val r = size * 0.48f
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.ink
            this.style = Paint.Style.STROKE
            strokeWidth = (if (style == StickmanStyle.B7_PIXEL_THEATER) 8f else 5.8f) * (size / 140f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val accentStroke = Paint(stroke).apply { color = pal.accent }
        val accentFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.accent }
        val secFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.secondary }

        // Soft backing card
        val cardBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(if (style == StickmanStyle.B9_WHITEBOARD || style == StickmanStyle.B1_MINIMAL) 35 else 45, 212, 175, 55)
        }
        canvas.drawRoundRect(RectF(-r * 1.15f, -r * 1.15f, r * 1.15f, r * 1.15f), r * 0.24f, r * 0.24f, cardBg)
        canvas.drawRoundRect(RectF(-r * 1.15f, -r * 1.15f, r * 1.15f, r * 1.15f), r * 0.24f, r * 0.24f, stroke)

        when (prop) {
            StickmanProp.LIGHTBULB -> {
                canvas.drawCircle(0f, -r * 0.14f, r * 0.46f, accentFill)
                canvas.drawCircle(0f, -r * 0.14f, r * 0.46f, stroke)
                canvas.drawRect(-r * 0.22f, r * 0.28f, r * 0.22f, r * 0.56f, stroke)
                for (ang in -140..140 step 45) {
                    val rad = ang * PI / 180.0
                    canvas.drawLine(
                        (cos(rad) * r * 0.62f).toFloat(),
                        (-r * 0.14f + sin(rad) * r * 0.62f).toFloat(),
                        (cos(rad) * r * 0.86f).toFloat(),
                        (-r * 0.14f + sin(rad) * r * 0.86f).toFloat(),
                        accentStroke,
                    )
                }
            }
            StickmanProp.CHART -> {
                canvas.drawLine(-r * 0.72f, r * 0.58f, r * 0.72f, r * 0.58f, stroke)
                canvas.drawLine(-r * 0.72f, r * 0.58f, -r * 0.72f, -r * 0.58f, stroke)
                val barHeights = listOf(0.32f, 0.55f, 0.78f, 0.96f)
                barHeights.forEachIndexed { idx, bh ->
                    val bx = -r * 0.55f + idx * r * 0.34f
                    val topY = r * 0.55f - bh * r * 0.95f * reveal
                    canvas.drawRect(bx, topY, bx + r * 0.22f, r * 0.55f, if (idx == 3) accentFill else secFill)
                    canvas.drawRect(bx, topY, bx + r * 0.22f, r * 0.55f, stroke)
                }
            }
            StickmanProp.ARROW_UP -> {
                val path = Path().apply {
                    moveTo(-r * 0.65f, r * 0.48f)
                    lineTo(-r * 0.15f, r * 0.08f)
                    lineTo(r * 0.18f, r * 0.28f)
                    lineTo(r * 0.65f, -r * 0.55f)
                }
                canvas.drawPath(path, accentStroke)
                canvas.drawLine(r * 0.65f, -r * 0.55f, r * 0.28f, -r * 0.48f, accentStroke)
                canvas.drawLine(r * 0.65f, -r * 0.55f, r * 0.58f, -r * 0.16f, accentStroke)
            }
            StickmanProp.LAPTOP -> {
                canvas.drawRoundRect(RectF(-r * 0.64f, -r * 0.42f, r * 0.64f, r * 0.28f), 8f, 8f, stroke)
                canvas.drawLine(-r * 0.80f, r * 0.42f, r * 0.80f, r * 0.42f, stroke)
                canvas.drawLine(-r * 0.42f, -r * 0.15f, r * 0.32f, -r * 0.15f, accentStroke)
                canvas.drawLine(-r * 0.42f, r * 0.05f, r * 0.14f, r * 0.05f, stroke)
            }
            StickmanProp.CLOCK -> {
                canvas.drawCircle(0f, 0f, r * 0.68f, stroke)
                val handAng = timeSec * 1.4f
                canvas.drawLine(0f, 0f, (cos(handAng) * r * 0.42f), (sin(handAng) * r * 0.42f), accentStroke)
                canvas.drawLine(0f, 0f, 0f, -r * 0.50f, stroke)
            }
            StickmanProp.CHECKLIST -> {
                for (i in 0..2) {
                    val y = -r * 0.42f + i * r * 0.42f
                    canvas.drawRect(-r * 0.62f, y - r * 0.12f, -r * 0.36f, y + r * 0.14f, accentStroke)
                    canvas.drawLine(-r * 0.20f, y, r * 0.62f, y, stroke)
                }
            }
            StickmanProp.ROCKET -> {
                val body = Path().apply {
                    moveTo(0f, -r * 0.72f)
                    quadTo(r * 0.42f, -r * 0.10f, r * 0.26f, r * 0.45f)
                    lineTo(-r * 0.26f, r * 0.45f)
                    quadTo(-r * 0.42f, -r * 0.10f, 0f, -r * 0.72f)
                    close()
                }
                canvas.drawPath(body, secFill)
                canvas.drawPath(body, stroke)
                canvas.drawCircle(0f, -r * 0.12f, r * 0.16f, stroke)
                canvas.drawLine(-r * 0.12f, r * 0.48f, 0f, r * 0.78f, accentStroke)
                canvas.drawLine(r * 0.12f, r * 0.48f, 0f, r * 0.78f, accentStroke)
            }
            StickmanProp.SHIELD -> {
                val sh = Path().apply {
                    moveTo(0f, -r * 0.68f)
                    lineTo(r * 0.58f, -r * 0.42f)
                    quadTo(r * 0.54f, r * 0.32f, 0f, r * 0.70f)
                    quadTo(-r * 0.54f, r * 0.32f, -r * 0.58f, -r * 0.42f)
                    close()
                }
                canvas.drawPath(sh, accentFill)
                canvas.drawPath(sh, stroke)
                canvas.drawLine(-r * 0.20f, 0f, -r * 0.04f, r * 0.18f, stroke)
                canvas.drawLine(-r * 0.04f, r * 0.18f, r * 0.26f, -r * 0.18f, stroke)
            }
            StickmanProp.QUESTION -> {
                val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = pal.accent
                    textSize = r * 1.45f
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                canvas.drawText("?", 0f, r * 0.50f, txt)
            }
            StickmanProp.MONEY -> {
                canvas.drawCircle(0f, 0f, r * 0.66f, accentFill)
                canvas.drawCircle(0f, 0f, r * 0.66f, stroke)
                val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = pal.ink
                    textSize = r * 0.90f
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                canvas.drawText("$", 0f, r * 0.30f, txt)
            }
            StickmanProp.BOOKS -> {
                for (i in 0..2) {
                    val y = -r * 0.35f + i * r * 0.36f
                    val bookFill = if (i == 1) accentFill else secFill
                    canvas.drawRoundRect(RectF(-r * 0.62f, y - r * 0.13f, r * 0.62f, y + r * 0.13f), 6f, 6f, bookFill)
                    canvas.drawRoundRect(RectF(-r * 0.62f, y - r * 0.13f, r * 0.62f, y + r * 0.13f), 6f, 6f, stroke)
                }
            }
            StickmanProp.GLOBE -> {
                canvas.drawCircle(0f, 0f, r * 0.66f, stroke)
                canvas.drawOval(RectF(-r * 0.30f, -r * 0.66f, r * 0.30f, r * 0.66f), accentStroke)
                canvas.drawLine(-r * 0.66f, 0f, r * 0.66f, 0f, stroke)
                canvas.drawLine(-r * 0.54f, -r * 0.32f, r * 0.54f, -r * 0.32f, stroke)
                canvas.drawLine(-r * 0.54f, r * 0.32f, r * 0.54f, r * 0.32f, stroke)
            }
            StickmanProp.NONE -> Unit
        }
        canvas.restore()
    }

    private fun drawMarkerTip(canvas: Canvas, x: Float, y: Float, unit: Float, pal: StylePalette) {
        val shaft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.accent
            strokeWidth = 10f * unit
            strokeCap = Paint.Cap.ROUND
        }
        val tip = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.ink }
        canvas.drawLine(x, y, x + 46f * unit, y - 58f * unit, shaft)
        canvas.drawCircle(x, y, 5.5f * unit, tip)
    }

    private fun drawHeadline(
        canvas: Canvas,
        w: Float,
        h: Float,
        scene: StickmanScene,
        sceneCount: Int,
        style: StickmanStyle,
        pal: StylePalette,
        unit: Float,
        choreo: SceneChoreography,
    ) {
        val alphaInt = (choreo.headlineAlpha * 255f).toInt().coerceIn(0, 255)
        if (alphaInt < 4) return
        val slideY = choreo.headlineOffsetY * 26f * unit

        canvas.save()
        canvas.translate(0f, slideY)

        val topPad = if (h >= w) h * 0.065f else h * 0.055f
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.accent
            alpha = alphaInt
        }
        val pillText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111214")
            alpha = alphaInt
            textSize = 20f * unit
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val pillLabel = "${style.code} · ESCENA ${scene.index + 1}/$sceneCount"
        val pw = pillText.measureText(pillLabel) + 34f * unit
        val ph = 34f * unit
        val px = (w - pw) / 2f
        canvas.drawRoundRect(RectF(px, topPad, px + pw, topPad + ph), 17f * unit, 17f * unit, pillPaint)
        canvas.drawText(pillLabel, w / 2f, topPad + ph * 0.69f, pillText)

        val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.ink
            alpha = alphaInt
            textSize = (if (h >= w) 44f else 42f) * unit
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val lines = wrapText(scene.headline.ifBlank { "Enoc Video Director" }, headPaint, w * 0.86f, maxLines = 2)
        var ty = topPad + ph + 54f * unit
        lines.forEachIndexed { idx, line ->
            canvas.drawText(line, w / 2f, ty, headPaint)
            if (idx == lines.lastIndex) {
                val lw = headPaint.measureText(line) * choreo.headlineUnderline.coerceIn(0f, 1f)
                val underline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = pal.accent
                    alpha = alphaInt
                    strokeWidth = 6f * unit
                    strokeCap = Paint.Cap.ROUND
                }
                canvas.drawLine((w - lw) / 2f, ty + 12f * unit, (w + lw) / 2f, ty + 12f * unit, underline)
            }
            ty += 50f * unit
        }
        canvas.restore()
    }

    private fun drawCaptionBox(
        canvas: Canvas,
        w: Float,
        h: Float,
        text: String,
        pal: StylePalette,
        unit: Float,
        style: StickmanStyle,
        choreo: SceneChoreography,
    ) {
        val capAlpha = (choreo.captionAlpha * 255f).toInt().coerceIn(0, 255)
        if (capAlpha < 4) return
        val slideY = choreo.captionOffsetY * 32f * unit

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.captionText
            alpha = capAlpha
            textSize = (if (h >= w) 30f else 28f) * unit
            typeface = Typeface.create(
                if (style == StickmanStyle.B3_RETRO_CRT) Typeface.MONOSPACE else Typeface.DEFAULT,
                Typeface.BOLD,
            )
            textAlign = Paint.Align.CENTER
        }
        val lines = wrapText(text.trim(), textPaint, w * 0.80f, maxLines = 3)
        if (lines.isEmpty()) return
        val lineH = 38f * unit
        val boxH = lines.size * lineH + 34f * unit
        val boxW = w * 0.88f
        val left = (w - boxW) / 2f
        val bottomY = h - (if (h >= w) h * 0.085f else h * 0.06f)
        val topY = bottomY - boxH

        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.captionBg
            alpha = ((Color.alpha(pal.captionBg) * choreo.captionAlpha).toInt()).coerceIn(0, 255)
        }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.accent
            alpha = capAlpha
            this.style = Paint.Style.STROKE
            strokeWidth = 2.2f * unit
        }
        canvas.save()
        canvas.translate(0f, slideY)
        canvas.drawRoundRect(RectF(left, topY, left + boxW, bottomY), 18f * unit, 18f * unit, bg)
        canvas.drawRoundRect(RectF(left, topY, left + boxW, bottomY), 18f * unit, 18f * unit, border)

        var y = topY + 17f * unit + lineH * 0.72f
        lines.forEach { line ->
            canvas.drawText(line, w / 2f, y, textPaint)
            y += lineH
        }
        canvas.restore()
    }

    private fun drawCrtOverlay(canvas: Canvas, w: Float, h: Float, unit: Float) {
        val scan = Paint().apply {
            color = Color.argb(38, 0, 0, 0)
            strokeWidth = 2f * unit
        }
        var y = 0f
        val step = 6f * unit
        while (y < h) {
            canvas.drawLine(0f, y, w, y, scan)
            y += step
        }
        val vig = Paint().apply {
            shader = RadialGradient(
                w / 2f,
                h / 2f,
                maxOf(w, h) * 0.72f,
                Color.TRANSPARENT,
                Color.argb(145, 0, 0, 0),
                Shader.TileMode.CLAMP,
            )
            pathEffect = DashPathEffect(floatArrayOf(10f, 0f), 0f)
        }
        canvas.drawRect(0f, 0f, w, h, vig)
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float, maxLines: Int): List<String> {
        val words = text.replace(Regex("\\s+"), " ").trim().split(" ").filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = candidate
            } else {
                if (current.isNotEmpty()) lines.add(current)
                current = word
                if (lines.size == maxLines - 1) {
                    // Pack remaining briefly with ellipsis if needed
                    break
                }
            }
        }
        val consumedCount = lines.sumOf { it.split(" ").size }
        val remaining = words.drop(consumedCount).joinToString(" ")
        if (remaining.isNotBlank()) {
            var last = remaining
            while (last.length > 4 && paint.measureText(last) > maxWidth) {
                last = last.dropLast(2).trimEnd() + "…"
            }
            lines.add(last)
        }
        return lines.take(maxLines)
    }
}
