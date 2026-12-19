package com.example.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.data.ProjectCoverTheme
import com.example.data.ProjectIconType
import com.example.data.ProjectPageStatus
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CharcoalContainer
import com.example.ui.theme.CharcoalHigh
import com.example.ui.theme.CharcoalHighest
import com.example.ui.theme.EmeraldContainerDark
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.GrayMuted
import com.example.ui.theme.GrayPrimary
import com.example.ui.theme.GraySecondary
import com.example.ui.theme.SlateBorder

data class ProjectQuickTemplate(
    val id: String,
    val label: String,
    val subtitle: String,
    val icon: ProjectIconType,
    val cover: ProjectCoverTheme,
    val defaultContent: String,
    val defaultTags: List<String>,
)

val ProjectTemplates = listOf(
    ProjectQuickTemplate(
        id = "project",
        label = "Proyecto",
        subtitle = "Objetivo, hitos y próximos pasos",
        icon = ProjectIconType.ROCKET,
        cover = ProjectCoverTheme.OBSIDIAN_GOLD,
        defaultContent = "## Objetivo principal\nDefine en una frase qué quieres lograr.\n\n## Hitos clave\n- [ ] Fase 1: Investigación y estructura\n- [ ] Fase 2: Ejecución principal\n- [ ] Fase 3: Revisión y entrega\n\n## Notas y recursos\nAdjunta imágenes, PDFs, ZIPs o pide a Enoc que redacte y organice esta página.",
        defaultTags = listOf("Proyecto"),
    ),
    ProjectQuickTemplate(
        id = "research",
        label = "Investigación",
        subtitle = "Fuentes, hallazgos y conclusiones",
        icon = ProjectIconType.BOOK,
        cover = ProjectCoverTheme.ROYAL_SILVER,
        defaultContent = "## Pregunta de investigación\n\n## Fuentes y documentos consultados\n- \n\n## Hallazgos principales\n- \n\n## Conclusiones y pendientes\n- ",
        defaultTags = listOf("Investigación"),
    ),
    ProjectQuickTemplate(
        id = "transcript",
        label = "Notas / Transcripción",
        subtitle = "Dictado por voz y transcripción de archivos",
        icon = ProjectIconType.MIC,
        cover = ProjectCoverTheme.EMERALD_INK,
        defaultContent = "## Contexto de la sesión\nFecha y tema principal.\n\n## Transcripción y notas\nUsa el botón de dictado o pide a Enoc transcribir un documento adjunto.\n\n## Acciones derivadas\n- [ ] ",
        defaultTags = listOf("Transcripción"),
    ),
    ProjectQuickTemplate(
        id = "blank",
        label = "Página libre",
        subtitle = "Lienzo limpio y rápido sin fricción",
        icon = ProjectIconType.DOCUMENT,
        cover = ProjectCoverTheme.MIDNIGHT_SLATE,
        defaultContent = "",
        defaultTags = emptyList(),
    ),
)

fun projectIconVector(type: ProjectIconType): ImageVector = when (type) {
    ProjectIconType.FOLDER -> Icons.Filled.Folder
    ProjectIconType.BOOK -> Icons.Filled.MenuBook
    ProjectIconType.ROCKET -> Icons.Filled.RocketLaunch
    ProjectIconType.LIGHTBULB -> Icons.Filled.Lightbulb
    ProjectIconType.CODE -> Icons.Filled.Code
    ProjectIconType.DOCUMENT -> Icons.Filled.Description
    ProjectIconType.STAR -> Icons.Filled.Star
    ProjectIconType.ARCHIVE -> Icons.Filled.Archive
    ProjectIconType.MIC -> Icons.Filled.Mic
    ProjectIconType.TARGET -> Icons.Filled.TrackChanges
}

fun projectCoverBrush(theme: ProjectCoverTheme): Brush = when (theme) {
    ProjectCoverTheme.OBSIDIAN_GOLD -> Brush.linearGradient(
        listOf(SlateBorder, CharcoalHighest, CharcoalContainer)
    )
    ProjectCoverTheme.ROYAL_SILVER -> Brush.linearGradient(
        listOf(GrayMuted.copy(alpha = 0.72f), CharcoalHighest, CharcoalContainer)
    )
    ProjectCoverTheme.EMERALD_INK -> Brush.linearGradient(
        listOf(EmeraldVerified.copy(alpha = 0.55f), EmeraldContainerDark, CharcoalContainer)
    )
    ProjectCoverTheme.CRIMSON_BRONZE -> Brush.linearGradient(
        listOf(Color(0xFF454854), Color(0xFF2B2D35), CharcoalContainer)
    )
    ProjectCoverTheme.MIDNIGHT_SLATE -> Brush.linearGradient(
        listOf(CharcoalHighest, CharcoalHigh, CharcoalContainer)
    )
    ProjectCoverTheme.CUSTOM_IMAGE -> Brush.linearGradient(
        listOf(SlateBorder, CharcoalHigh)
    )
}

fun projectStatusColor(status: ProjectPageStatus): Color = when (status) {
    ProjectPageStatus.ACTIVE -> GrayPrimary
    ProjectPageStatus.IN_PROGRESS -> AmberWarning
    ProjectPageStatus.COMPLETED -> EmeraldVerified
    ProjectPageStatus.ARCHIVED -> GraySecondary
}

fun formatFileSize(bytes: Long): String = when {
    bytes <= 0L -> "0 B"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
    else -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}
