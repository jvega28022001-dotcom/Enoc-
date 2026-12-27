package com.example.video

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.cos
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
    ) {
        val p = localProgress.coerceIn(0f, 1f)
        val w = width.toFloat()
        val h = height.toFloat()
        val pal = paletteFor(style)
        val isPortrait = h >= w
        val unit = min(w, h) / 720f

        // 1. Background
        drawBackground(canvas, w, h, style, pal, unit, globalTimeSec)

        // Subtle camera motion
        val camScale = when (scene.cameraMove) {
            CameraMove.ZOOM_IN -> 1f + (p * 0.045f)
            else -> 1f
        }
        val camOffsetX = when (scene.cameraMove) {
            CameraMove.PAN_LEFT -> (0.5f - p) * 18f * unit
            CameraMove.PAN_RIGHT -> (p - 0.5f) * 18f * unit
            else -> 0f
        }

        // Reveal factor for B9 progressive stroke-by-stroke whiteboard drawing
        val drawReveal = if (style == StickmanStyle.B9_WHITEBOARD) {
            (p / 0.42f).coerceIn(0.08f, 1f)
        } else {
            1f
        }

        canvas.save()
        canvas.translate(w / 2f + camOffsetX, h / 2f)
        canvas.scale(camScale, camScale)
        canvas.translate(-w / 2f, -h / 2f)

        // Floor baseline
        val floorY = if (isPortrait) h * 0.665f else h * 0.72f
        val floorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.floorColor
            strokeWidth = 3f * unit
            strokeCap = Paint.Cap.ROUND
        }
        val floorEndX = w * 0.10f + (w * 0.80f * drawReveal)
        canvas.drawLine(w * 0.10f, floorY, floorEndX, floorY, floorPaint)

        // Stage positions
        val stickX = if (scene.prop == StickmanProp.NONE) w * 0.50f else if (isPortrait) w * 0.34f else w * 0.35f
        val propX = if (isPortrait) w * 0.69f else w * 0.66f
        val propY = if (isPortrait) h * 0.47f else h * 0.46f
        val figScale = (if (isPortrait) 1.05f else 0.92f) * unit

        // 2. Animated Stickman
        drawStickman(
            canvas = canvas,
            cx = stickX,
            floorY = floorY,
            scale = figScale,
            pose = scene.pose,
            style = style,
            pal = pal,
            timeSec = globalTimeSec,
            reveal = drawReveal,
        )

        // 3. Procedural Prop with progressive entrance
        if (scene.prop != StickmanProp.NONE) {
            val propReveal = if (style == StickmanStyle.B9_WHITEBOARD) {
                ((p - 0.15f) / 0.38f).coerceIn(0f, 1f)
            } else {
                (p / 0.20f).coerceIn(0.15f, 1f)
            }
            if (propReveal > 0.02f) {
                drawProp(
                    canvas = canvas,
                    prop = scene.prop,
                    cx = propX,
                    cy = propY,
                    size = (if (isPortrait) 142f else 132f) * unit,
                    pal = pal,
                    style = style,
                    timeSec = globalTimeSec,
                    reveal = propReveal,
                )
            }
        }

        // 4. Whiteboard marker tip when actively drawing in B9
        if (style == StickmanStyle.B9_WHITEBOARD && p < 0.48f) {
            val markerX = stickX + sin(globalTimeSec * 14f) * 35f * unit + (p * 180f * unit)
            val markerY = floorY - 120f * unit - cos(globalTimeSec * 11f) * 45f * unit
            drawMarkerTip(canvas, markerX, markerY, unit, pal)
        }

        canvas.restore()

        // 5. Top Scene Headline + Index Pill (always crisp, unscaled)
        drawHeadline(canvas, w, h, scene, sceneCount, style, pal, unit, p)

        // 6. Bottom Timed Subtitles / Captions
        drawCaptionBox(canvas, w, h, scene.caption.ifBlank { scene.narration }, pal, unit, style)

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
        }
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
            canvas.drawCircle(cx - 12f * scale, headCy - 6f * scale, 4.5f * scale, eyePaint)
            canvas.drawCircle(cx + 12f * scale, headCy - 6f * scale, 4.5f * scale, eyePaint)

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
    ) {
        canvas.save()
        canvas.translate(cx, cy + sin(timeSec * 3f) * (size * 0.04f))
        val popScale = 0.75f + 0.25f * reveal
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
        localProgress: Float,
    ) {
        val topPad = if (h >= w) h * 0.065f else h * 0.055f
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.accent }
        val pillText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111214")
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
            textSize = (if (h >= w) 44f else 42f) * unit
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val lines = wrapText(scene.headline.ifBlank { "Enoc Video Director" }, headPaint, w * 0.86f, maxLines = 2)
        var ty = topPad + ph + 54f * unit
        lines.forEachIndexed { idx, line ->
            canvas.drawText(line, w / 2f, ty, headPaint)
            if (idx == lines.lastIndex) {
                val lw = headPaint.measureText(line) * (localProgress / 0.25f).coerceIn(0.2f, 1f)
                val underline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = pal.accent
                    strokeWidth = 6f * unit
                    strokeCap = Paint.Cap.ROUND
                }
                canvas.drawLine((w - lw) / 2f, ty + 12f * unit, (w + lw) / 2f, ty + 12f * unit, underline)
            }
            ty += 50f * unit
        }
    }

    private fun drawCaptionBox(
        canvas: Canvas,
        w: Float,
        h: Float,
        text: String,
        pal: StylePalette,
        unit: Float,
        style: StickmanStyle,
    ) {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.captionText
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

        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.captionBg }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.accent
            this.style = Paint.Style.STROKE
            strokeWidth = 2.2f * unit
        }
        canvas.drawRoundRect(RectF(left, topY, left + boxW, bottomY), 18f * unit, 18f * unit, bg)
        canvas.drawRoundRect(RectF(left, topY, left + boxW, bottomY), 18f * unit, 18f * unit, border)

        var y = topY + 17f * unit + lineH * 0.72f
        lines.forEach { line ->
            canvas.drawText(line, w / 2f, y, textPaint)
            y += lineH
        }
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
