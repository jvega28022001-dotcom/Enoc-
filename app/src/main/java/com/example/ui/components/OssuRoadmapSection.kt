package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.OssuCourse
import com.example.data.OssuCurriculumCatalog
import com.example.data.OssuProgressState
import com.example.ui.theme.AntiqueGold
import com.example.ui.theme.EmeraldVerified

/**
 * Adds the interactive OSSU Computer Science roadmap (`ossu/computer-science`, MIT)
 * directly inside Enoc Skills Hub's LazyColumn.
 */
fun LazyListScope.ossuRoadmapItems(
    progress: OssuProgressState,
    selectedStage: String,
    searchQuery: String,
    onSelectStage: (String) -> Unit,
    onToggleCompleted: (String) -> Unit,
    onResetProgress: () -> Unit,
    onInstallOssuTutor: () -> Unit,
    isTutorInstalled: Boolean,
) {
    val q = searchQuery.trim().lowercase()
    val filtered = OssuCurriculumCatalog.courses.filter { c ->
        (selectedStage == "Todas" || c.stage == selectedStage) &&
            (q.isBlank() || c.title.lowercase().contains(q) || c.provider.lowercase().contains(q) ||
                c.stage.lowercase().contains(q) || c.summaryEs.lowercase().contains(q))
    }

    item(key = "ossu_progress_header") {
        OssuProgressHeaderCard(
            progress = progress,
            selectedStage = selectedStage,
            onSelectStage = onSelectStage,
            onResetProgress = onResetProgress,
            onInstallOssuTutor = onInstallOssuTutor,
            isTutorInstalled = isTutorInstalled,
        )
    }

    if (filtered.isEmpty()) {
        item(key = "ossu_empty_filter") {
            EnocEmptyState(
                icon = Icons.Outlined.School,
                title = "Sin cursos que coincidan",
                subtitle = "Prueba otra etapa o borra el filtro de búsqueda para ver toda la ruta OSSU.",
            )
        }
    } else {
        items(filtered, key = { it.id }) { course ->
            OssuCourseCard(
                course = course,
                completed = course.id in progress.completedCourseIds,
                onToggleCompleted = { onToggleCompleted(course.id) },
            )
        }
    }
}

@Composable
private fun OssuProgressHeaderCard(
    progress: OssuProgressState,
    selectedStage: String,
    onSelectStage: (String) -> Unit,
    onResetProgress: () -> Unit,
    onInstallOssuTutor: () -> Unit,
    isTutorInstalled: Boolean,
) {
    val uriHandler = LocalUriHandler.current
    val pct = (progress.completionFraction * 100f).toInt()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.85.dp, AntiqueGold.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ossu_progress_card"),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.School,
                        contentDescription = null,
                        tint = AntiqueGold,
                        modifier = Modifier.size(20.dp),
                    )
                    Column {
                        Text(
                            text = "Ruta OSSU · Computer Science",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = AntiqueGold,
                        )
                        Text(
                            text = "Plan universitario gratuito (MIT License · 100% Offline)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (progress.completedCount > 0) {
                    IconButton(
                        onClick = onResetProgress,
                        modifier = Modifier.testTag("ossu_reset_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.RestartAlt,
                            contentDescription = "Reiniciar progreso OSSU",
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "${progress.completedCount} de ${progress.totalCount} cursos completados",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "$pct%",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (pct == 100) EmeraldVerified else AntiqueGold,
                    )
                }
                LinearProgressIndicator(
                    progress = { progress.completionFraction },
                    modifier = Modifier.fillMaxWidth(),
                    color = if (pct == 100) EmeraldVerified else AntiqueGold,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { runCatching { uriHandler.openUri(OssuCurriculumCatalog.REPO_URL) } },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Repo OSSU", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onInstallOssuTutor,
                    enabled = !isTutorInstalled,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = if (isTutorInstalled) Icons.Outlined.CheckCircle else Icons.Outlined.School,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isTutorInstalled) "/ossu listo" else "Activar /ossu", maxLines = 1)
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OssuCurriculumCatalog.stages.forEach { stage ->
                    FilterChip(
                        selected = selectedStage == stage,
                        onClick = { onSelectStage(stage) },
                        label = { Text(stage, maxLines = 1) },
                    )
                }
            }
        }
    }
}

@Composable
private fun OssuCourseCard(
    course: OssuCourse,
    completed: Boolean,
    onToggleCompleted: () -> Unit,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            0.75.dp,
            if (completed) EmeraldVerified.copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ossu_course_${course.id}"),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(
                    onClick = onToggleCompleted,
                    modifier = Modifier.testTag("ossu_check_${course.id}"),
                ) {
                    Icon(
                        imageVector = if (completed) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                        contentDescription = if (completed) "Marcar como pendiente" else "Marcar curso completado",
                        tint = if (completed) EmeraldVerified else MaterialTheme.colorScheme.secondary,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = course.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            textDecoration = if (completed) TextDecoration.LineThrough else TextDecoration.None,
                        ),
                        color = if (completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MetallicBadge(text = course.stage, accentGold = true)
                        MetallicBadge(text = course.provider, accentGold = false)
                        MetallicBadge(text = "${course.durationLabel} · ${course.effortLabel}", accentGold = false)
                    }
                }
            }

            Text(
                text = course.summaryEs,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Prompt OSSU", course.studyPromptEs))
                        Toast.makeText(context, "Prompt /ossu copiado. Pégalo en el Chat.", Toast.LENGTH_SHORT).show()
                    },
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Estudiar /ossu")
                }
                TextButton(
                    onClick = { runCatching { uriHandler.openUri(course.officialUrl) } },
                ) {
                    Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Ir al curso")
                }
            }
        }
    }
}
