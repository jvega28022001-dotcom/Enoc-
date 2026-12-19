package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.ProjectAttachmentMeta
import com.example.core.ProjectMediaStore
import com.example.data.ProjectIconType
import com.example.data.ProjectPage
import com.example.data.ProjectPageStatus

@Composable
fun ProjectSubpagesSection(
    subpages: List<ProjectPage>,
    allPages: List<ProjectPage>,
    onOpenSubpage: (String) -> Unit,
    onCreateSubpage: () -> Unit,
    onRequestDeleteSubpage: (ProjectPage) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Subpáginas (${subpages.size})",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
            TextButton(
                onClick = onCreateSubpage,
                modifier = Modifier.testTag("add_subpage_button"),
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Nueva subpágina", modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Subpágina")
            }
        }

        if (subpages.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            ) {
                Text(
                    text = "Organiza este proyecto en subpáginas ilimitadas o pide a Enoc que cree la estructura por ti.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                )
            }
        } else {
            subpages.forEach { child ->
                val grandChildrenCount = allPages.count { it.parentId == child.id }
                val childStatus = ProjectPageStatus.fromRaw(child.status)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onOpenSubpage(child.id) }
                        .testTag("subpage_card_${child.id}"),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = projectIconVector(ProjectIconType.fromRaw(child.iconName)),
                            contentDescription = child.title,
                            tint = projectStatusColor(childStatus),
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = child.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = buildString {
                                    append(childStatus.labelEs)
                                    append(" · ${child.progressPercent}%")
                                    if (grandChildrenCount > 0) append(" · $grandChildrenCount sub")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { onRequestDeleteSubpage(child) },
                            modifier = Modifier.testTag("delete_subpage_button_${child.id}"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Solicitar eliminar subpágina",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Abrir subpágina",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ProjectAttachmentsSection(
    attachments: List<ProjectAttachmentMeta>,
    onAttachImage: () -> Unit,
    onAttachFile: () -> Unit,
    onAskEnocGenerate: (format: String) -> Unit,
    onOpenAttachment: (ProjectAttachmentMeta) -> Unit,
    onShareAttachment: (ProjectAttachmentMeta) -> Unit,
    onTranscribeAttachment: (ProjectAttachmentMeta) -> Unit,
    onRemoveAttachment: (ProjectAttachmentMeta) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Archivos, imágenes, PDF y ZIP (${attachments.size})",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AssistChip(
                onClick = onAttachImage,
                label = { Text("Imagen") },
                leadingIcon = { Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("project_attach_image_chip"),
            )
            AssistChip(
                onClick = onAttachFile,
                label = { Text("PDF / Doc / ZIP") },
                leadingIcon = { Icon(Icons.Filled.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("project_attach_file_chip"),
            )
            AssistChip(
                onClick = { onAskEnocGenerate("PDF") },
                label = { Text("Enoc · PDF") },
                leadingIcon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
            )
            AssistChip(
                onClick = { onAskEnocGenerate("ZIP") },
                label = { Text("Enoc · ZIP") },
                leadingIcon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
            )
            AssistChip(
                onClick = { onAskEnocGenerate("IMAGE") },
                label = { Text("Enoc · Imagen") },
                leadingIcon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
            )
        }

        if (attachments.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            ) {
                Text(
                    text = "Adjunta imágenes, documentos, PDFs o paquetes ZIP con acceso local instantáneo, o pide a Enoc que los elabore y adjunte.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                )
            }
        } else {
            attachments.forEach { meta ->
                ProjectAttachmentRowCard(
                    meta = meta,
                    onOpen = { onOpenAttachment(meta) },
                    onShare = { onShareAttachment(meta) },
                    onTranscribe = { onTranscribeAttachment(meta) },
                    onRemove = { onRemoveAttachment(meta) },
                )
            }
        }
    }
}

@Composable
private fun ProjectAttachmentRowCard(
    meta: ProjectAttachmentMeta,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onTranscribe: () -> Unit,
    onRemove: () -> Unit,
) {
    val thumb = remember(meta.localPath, meta.kind) {
        if (meta.kind == "IMAGE") ProjectMediaStore.loadBitmapOrNull(meta.localPath, maxSize = 480) else null
    }
    val kindIcon = when (meta.kind) {
        "IMAGE" -> Icons.Filled.Image
        "PDF" -> Icons.Filled.PictureAsPdf
        "ZIP" -> Icons.Filled.FolderZip
        else -> Icons.Filled.Description
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            if (thumb != null) {
                Image(
                    bitmap = thumb.asImageBitmap(),
                    contentDescription = meta.fileName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpen() },
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = kindIcon,
                    contentDescription = meta.kind,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = meta.fileName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${meta.kind} · ${formatFileSize(meta.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onOpen) {
                    Icon(Icons.Filled.OpenInNew, contentDescription = "Abrir archivo", modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onShare) {
                    Icon(Icons.Filled.Share, contentDescription = "Compartir archivo", modifier = Modifier.size(20.dp))
                }
                if (meta.extractedPreview.isNotBlank()) {
                    IconButton(onClick = onTranscribe) {
                        Icon(
                            Icons.Filled.RecordVoiceOver,
                            contentDescription = "Transcribir contenido con Enoc",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                IconButton(onClick = onRemove) {
                    Icon(
                        Icons.Filled.DeleteOutline,
                        contentDescription = "Retirar archivo",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
