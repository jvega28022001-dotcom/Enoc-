package com.example.video

import java.util.UUID

enum class StickmanStyle(
    val code: String,
    val labelEs: String,
    val subtitleEs: String,
    val isPureCodeFree: Boolean = true,
) {
    B9_WHITEBOARD(
        code = "B9",
        labelEs = "Pizarra trazo",
        subtitleEs = "Dibujo progresivo línea por línea",
    ),
    B1_MINIMAL(
        code = "B1",
        labelEs = "Minimalista papel",
        subtitleEs = "Tinta expresiva sobre papel marfil",
    ),
    B3_RETRO_CRT(
        code = "B3",
        labelEs = "Retro CRT",
        subtitleEs = "Monitor fósforo verde y scanlines",
    ),
    B7_PIXEL_THEATER(
        code = "B7",
        labelEs = "Pixel Theater",
        subtitleEs = "Escenario retro estilo pixel-art",
    ),
    B10_SLICE_NIGHT(
        code = "B10",
        labelEs = "Nocturno 2D",
        subtitleEs = "Ambiente cian y luz cálida interior",
    ),
}

enum class VideoAspectRatio(
    val labelEs: String,
    val widthPx: Int,
    val heightPx: Int,
    val ratioValue: Float,
) {
    PORTRAIT_9_16(
        labelEs = "9:16 Shorts",
        widthPx = 720,
        heightPx = 1280,
        ratioValue = 9f / 16f,
    ),
    LANDSCAPE_16_9(
        labelEs = "16:9 YouTube",
        widthPx = 1280,
        heightPx = 720,
        ratioValue = 16f / 9f,
    ),
}

enum class StickmanPose(val labelEs: String) {
    IDLE("Quieto"),
    TALKING("Hablando"),
    POINTING("Señalando"),
    WALKING("Caminando"),
    THINKING("Pensando"),
    CELEBRATING("Celebrando"),
    SHOCKED("Sorprendido"),
    TYPING("Escribiendo"),
}

enum class StickmanProp(val labelEs: String) {
    NONE("Sin objeto"),
    LIGHTBULB("Idea"),
    CHART("Gráfico"),
    LAPTOP("Laptop"),
    CLOCK("Reloj"),
    CHECKLIST("Lista"),
    ROCKET("Cohete"),
    SHIELD("Escudo"),
    ARROW_UP("Subida"),
    QUESTION("Duda"),
    MONEY("Finanzas"),
    BOOKS("Libros"),
    GLOBE("Mundo"),
}

enum class CameraMove(val labelEs: String) {
    STATIC("Fija"),
    ZOOM_IN("Zoom suave"),
    PAN_LEFT("Paneo izq."),
    PAN_RIGHT("Paneo der."),
}

data class StickmanScene(
    val id: String = UUID.randomUUID().toString(),
    val index: Int,
    val durationSec: Float,
    val headline: String,
    val narration: String,
    val caption: String,
    val pose: StickmanPose,
    val prop: StickmanProp,
    val cameraMove: CameraMove = CameraMove.ZOOM_IN,
    val sfxCue: String = "pop",
    val externalPrompt: String = "",
)

data class StickmanProject(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val rawScript: String,
    val style: StickmanStyle,
    val aspectRatio: VideoAspectRatio,
    val scenes: List<StickmanScene>,
    val createdAtMs: Long = System.currentTimeMillis(),
    val isPreviewApproved: Boolean = false,
    val includeVoiceover: Boolean = true,
    val includeSfx: Boolean = true,
    val renderedMp4Path: String = "",
    val renderedPreviewPath: String = "",
    val exportedZipPath: String = "",
    val savedGalleryUri: String = "",
    val modelUsed: String = "",
) {
    val totalDurationSec: Float get() = scenes.sumOf { it.durationSec.toDouble() }.toFloat().coerceAtLeast(1f)
    val previewDurationSec: Float get() = totalDurationSec.coerceAtMost(20f)
}
