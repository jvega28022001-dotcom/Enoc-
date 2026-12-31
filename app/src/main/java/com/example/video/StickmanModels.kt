package com.example.video

import java.util.UUID

enum class StickmanStyle(
    val code: String,
    val labelEs: String,
    val subtitleEs: String,
    val isPureCodeFree: Boolean = true,
    val isNotebookStyle: Boolean = false,
    val isExplainerStyle: Boolean = false,
    val stylePromptEn: String = "",
) {
    B9_WHITEBOARD(
        code = "B9",
        labelEs = "Pizarra trazo",
        subtitleEs = "Dibujo progresivo línea por línea",
        stylePromptEn = "clean minimalist whiteboard marker sketch illustration, cream paper background, crisp dark ink lines and warm gold highlights, no text",
    ),
    B1_MINIMAL(
        code = "B1",
        labelEs = "Minimalista papel",
        subtitleEs = "Tinta expresiva sobre papel marfil",
        stylePromptEn = "minimalist editorial ink illustration on warm ivory textured paper, subtle terracotta and gold accents, calm composition, no text",
    ),
    B3_RETRO_CRT(
        code = "B3",
        labelEs = "Retro CRT",
        subtitleEs = "Monitor fósforo verde y scanlines",
        stylePromptEn = "retro CRT phosphor green terminal aesthetic, dark emerald glow, subtle scanlines, vintage computing illustration, no text",
    ),
    B7_PIXEL_THEATER(
        code = "B7",
        labelEs = "Pixel Theater",
        subtitleEs = "Escenario retro estilo pixel-art",
        stylePromptEn = "charming 16-bit pixel art theater stage backdrop, deep indigo sky, pixel stars, warm amber stage lighting, no text",
    ),
    B10_SLICE_NIGHT(
        code = "B10",
        labelEs = "Nocturno 2D",
        subtitleEs = "Ambiente cian y luz cálida interior",
        stylePromptEn = "cozy slice-of-life 2D night illustration, deep teal moonlit atmosphere with warm golden lamp light, atmospheric depth, no text",
    ),
    NLM_ANIME(
        code = "ANM",
        labelEs = "Anime",
        subtitleEs = "Cel shading dinámico y líneas de velocidad",
        isNotebookStyle = true,
        stylePromptEn = "high-craft modern Japanese anime background illustration, vibrant cel shading, soft atmospheric clouds, subtle golden rim light, cinematic composition, no text",
    ),
    NLM_HERITAGE(
        code = "LEG",
        labelEs = "Legado",
        subtitleEs = "Grabado sepia, pergamino y marco clásico",
        isNotebookStyle = true,
        stylePromptEn = "classic heritage archival engraving illustration on aged sepia parchment paper, ornate vintage editorial atmosphere, warm bronze and charcoal ink tones, no text",
    ),
    NLM_WATERCOLOR(
        code = "ACU",
        labelEs = "Acuarela",
        subtitleEs = "Lavados suaves y bordes orgánicos",
        isNotebookStyle = true,
        stylePromptEn = "delicate hand-painted watercolor illustration on cold-press textured paper, luminous translucent washes in indigo, sage, and warm ochre, airy soft composition, no text",
    ),
    NLM_PAPERCRAFT(
        code = "PAP",
        labelEs = "Papercraft",
        subtitleEs = "Capas recortadas con relieve y sombras",
        isNotebookStyle = true,
        stylePromptEn = "layered handcrafted papercraft diorama illustration, stacked matte cardstock cutouts with soft realistic drop shadows, warm studio lighting, clean minimalist shapes, no text",
    ),
    NLM_RETRO_PRINT(
        code = "RET",
        labelEs = "Retro Print",
        subtitleEs = "Trama halftone y serigrafía editorial",
        isNotebookStyle = true,
        stylePromptEn = "mid-century vintage risograph print illustration, subtle halftone dots, warm mustard, burnt coral, and slate teal ink overlay on off-white paper, bold graphic shapes, no text",
    ),
    NLM_CLASSIC(
        code = "CLA",
        labelEs = "Clásico",
        subtitleEs = "Editorial elegante y equilibrado",
        isNotebookStyle = true,
        stylePromptEn = "refined classic editorial magazine illustration, balanced architectural framing, muted charcoal, ivory, and antique gold palette, crisp dignified mood, no text",
    ),
    NLM_KAWAII(
        code = "KAW",
        labelEs = "Kawaii",
        subtitleEs = "Pasteles suaves, destellos y nubes",
        isNotebookStyle = true,
        stylePromptEn = "adorable kawaii pastel illustration, soft cotton-candy clouds, gentle cream and lavender palette, tiny sparkles, cozy rounded shapes, cheerful calm mood, no text",
    ),
    EXPLAINER_VOX(
        code = "VOX",
        labelEs = "Vox Editorial",
        subtitleEs = "Papel crema, cinta amarilla y recorte gráfico",
        isExplainerStyle = true,
        stylePromptEn = "editorial documentary paper collage illustration inspired by Vox explainers, warm off-white newsprint texture, bold highlighter yellow and crimson accents, subtle halftone dots, minimalist modern framing, no text",
    ),
    EXPLAINER_KURZGESAGT(
        code = "KRZ",
        labelEs = "Vector Glow",
        subtitleEs = "Cosmos índigo, orbes luminosos y color plano",
        isExplainerStyle = true,
        stylePromptEn = "flat geometric space science illustration inspired by modern animated explainers, deep indigo cosmos backdrop, glowing cyan coral and amber planetary orbs, clean vector minimalism, no text",
    ),
    EXPLAINER_3B1B(
        code = "MTH",
        labelEs = "Pizarra Math",
        subtitleEs = "Ejes cian, vectores dorados y geometría pura",
        isExplainerStyle = true,
        stylePromptEn = "minimalist mathematical blackboard aesthetic, deep midnight blue background, luminous cyan coordinate grid, crisp golden geometric vectors and curves, clean scientific elegance, no text",
    ),
    EXPLAINER_FERN(
        code = "ISO",
        labelEs = "Isométrico Dark",
        subtitleEs = "Plano pizarra, bloques 3D y cotas limpias",
        isExplainerStyle = true,
        stylePromptEn = "sleek dark slate isometric architectural documentary backdrop, subtle perspective grid, glowing amber and cool teal focal lighting, refined technical minimalism, no text",
    ),
    EXPLAINER_KEYNOTE(
        code = "KEY",
        labelEs = "Keynote Minimal",
        subtitleEs = "Degradado limpio, tarjetas de vidrio y acentos",
        isExplainerStyle = true,
        stylePromptEn = "ultra-clean modern tech keynote stage backdrop, subtle obsidian and deep charcoal radial light, soft translucent glass layers, crisp minimal silver and gold accents, no text",
    ),
    EXPLAINER_LEMMINO(
        code = "LEM",
        labelEs = "Dossier Noir",
        subtitleEs = "Investigación oscura, retícula y sello ámbar",
        isExplainerStyle = true,
        stylePromptEn = "cinematic dark investigative documentary dossier backdrop, deep charcoal matte texture, subtle radial compass reticle lines, warm amber and muted crimson edge accent, moody noir atmosphere, no text",
    ),
    EXPLAINER_BRANCH(
        code = "BRC",
        labelEs = "Plano Técnico",
        subtitleEs = "Blueprint azul, retícula milimetrada y cotas",
        isExplainerStyle = true,
        stylePromptEn = "precision engineering blueprint illustration, deep cobalt blue schematic grid, fine crisp cyan and white dimension lines, clean technical hardware aesthetic, no text",
    ),
    EXPLAINER_HARRIS(
        code = "MAP",
        labelEs = "Mapa Editorial",
        subtitleEs = "Curvas de nivel, rutas punteadas y coral",
        isExplainerStyle = true,
        stylePromptEn = "editorial cartography documentary map backdrop, muted dark olive-slate terrain contours, subtle dashed travel route lines, warm coral and gold pin markers, moody film grain, no text",
    ),
    EXPLAINER_ABDAAL(
        code = "CRD",
        labelEs = "Tarjetas Limpias",
        subtitleEs = "Papel cálido, bloques flotantes y verde salvia",
        isExplainerStyle = true,
        stylePromptEn = "clean minimalist productivity explainer backdrop, warm cream paper surface, soft floating rounded card shapes, gentle sage green and terracotta accents, bright calm lighting, no text",
    ),
    EXPLAINER_FIRESHIP(
        code = "CLI",
        labelEs = "Terminal Rápida",
        subtitleEs = "IDE oscuro, sintaxis neón y barra minimalista",
        isExplainerStyle = true,
        stylePromptEn = "sleek dark code editor IDE aesthetic, deep graphite background, subtle glowing green cyan and magenta syntax bars, crisp modern tech energy, no text",
    ),
    EXPLAINER_MAGNATES(
        code = "GLD",
        labelEs = "Oro Cinematográfico",
        subtitleEs = "Negro humo, haces dorados y marco editorial",
        isExplainerStyle = true,
        stylePromptEn = "dramatic luxury documentary backdrop, deep obsidian smoke gradient, soft diagonal golden light beams, fine antique gold editorial border lines, rich cinematic contrast, no text",
    ),
    EXPLAINER_POLYMATT(
        code = "PLY",
        labelEs = "Geometría Limpia",
        subtitleEs = "Gris azulado claro, planos y acento índigo",
        isExplainerStyle = true,
        stylePromptEn = "modern flat geometric policy explainer illustration, pale cool mist blue-gray background, crisp overlapping indigo coral and teal architectural blocks, clean vector clarity, no text",
    ),
    EXPLAINER_COLDFUSION(
        code = "NEO",
        labelEs = "Ciber Neón",
        subtitleEs = "Azul noche, ondas luminosas y turquesa/violeta",
        isExplainerStyle = true,
        stylePromptEn = "futuristic tech documentary backdrop, deep midnight navy sky, smooth glowing turquoise and violet waveform ribbons, subtle atmospheric lens glow, sleek modern minimalism, no text",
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

data class StudioReferenceAttachment(
    val id: String = UUID.randomUUID().toString(),
    val fileName: String,
    val mimeType: String,
    val isImage: Boolean,
    val localPath: String,
    val extractedText: String = "",
)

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
    val backgroundImagePath: String = "",
    val reviewNote: String = "",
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
    val includeStickman: Boolean = true,
    val includeVoiceover: Boolean = true,
    val includeSfx: Boolean = true,
    val selectedVoiceId: String = "Charon",
    val useAiBackgrounds: Boolean = false,
    val backgroundMusicPath: String = "",
    val backgroundMusicVolume: Float = 0.22f,
    val motionPersonality: MotionPersonality = MotionPersonality.PREMIUM,
    val references: List<StudioReferenceAttachment> = emptyList(),
    val renderedMp4Path: String = "",
    val renderedPreviewPath: String = "",
    val exportedZipPath: String = "",
    val savedGalleryUri: String = "",
    val modelUsed: String = "",
) {
    val totalDurationSec: Float get() = scenes.sumOf { it.durationSec.toDouble() }.toFloat().coerceAtLeast(1f)
    val previewDurationSec: Float get() = totalDurationSec.coerceAtMost(20f)
}
