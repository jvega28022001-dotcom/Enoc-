package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiOff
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.ArtifactGenerator
import com.example.core.ArtifactKind
import com.example.core.AttachmentKind
import com.example.core.ChatAttachment
import com.example.core.DocumentExtractor
import com.example.core.GeneratedArtifact
import com.example.core.NetworkStatus
import com.example.core.NetworkTransport

@Composable
fun NetworkStatusBadge(
    status: NetworkStatus,
    modifier: Modifier = Modifier,
) {
    val (icon, label, isOffline) = when {
        !status.isOnline -> Triple(Icons.Outlined.WifiOff, "Sin red", true)
        status.transport == NetworkTransport.WIFI -> Triple(Icons.Outlined.Wifi, "Wi-Fi", false)
        status.transport == NetworkTransport.CELLULAR -> Triple(Icons.Outlined.SignalCellularAlt, "Datos", false)
        else -> Triple(Icons.Outlined.Wifi, "En línea", false)
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (isOffline) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            0.75.dp,
            if (isOffline) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = modifier.testTag("network_status_badge"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(13.dp),
                tint = if (isOffline) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.primary,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (isOffline) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun AttachmentsPreviewStrip(
    attachments: List<ChatAttachment>,
    onRemove: (String) -> Unit,
    onSaveToLibrary: (ChatAttachment) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        attachments.forEach { att ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (att.kind == AttachmentKind.IMAGE && att.bitmap != null) {
                        Image(
                            bitmap = att.bitmap.asImageBitmap(),
                            contentDescription = att.fileName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp)),
                        )
                    } else {
                        val icon = when (att.kind) {
                            AttachmentKind.PDF -> Icons.Outlined.PictureAsPdf
                            AttachmentKind.ZIP -> Icons.Outlined.FolderZip
                            else -> Icons.Outlined.Description
                        }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = att.kind.name,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    Column(modifier = Modifier.width(120.dp)) {
                        Text(
                            text = att.fileName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = listOfNotNull(
                            att.summaryBadge.takeIf { it.isNotBlank() },
                            att.sizeBytes.takeIf { it > 0L }?.let { DocumentExtractor.formatBytes(it) },
                        ).joinToString(" · ")
                        if (meta.isNotBlank()) {
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                maxLines = 1,
                            )
                        }
                    }

                    if (att.kind != AttachmentKind.IMAGE && att.extractedText.isNotBlank()) {
                        IconButton(
                            onClick = { onSaveToLibrary(att) },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.BookmarkAdd,
                                contentDescription = "Guardar en Biblioteca",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    IconButton(
                        onClick = { onRemove(att.id) },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Quitar adjunto",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AttachAndCreateSheet(
    onPickImage: () -> Unit,
    onPickDocument: () -> Unit,
    onPickZip: () -> Unit,
    onCreateImageMode: () -> Unit,
    onCreatePdfMode: () -> Unit,
    onCreateDocumentMode: () -> Unit,
    onCreateZipMode: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "Adjuntar para analizar",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SheetActionTile(
                icon = Icons.Outlined.Image,
                title = "Imagen",
                subtitle = "Fotos y capturas",
                accentGold = true,
                onClick = onPickImage,
                modifier = Modifier
                    .weight(1f)
                    .testTag("sheet_attach_image"),
            )
            SheetActionTile(
                icon = Icons.Outlined.PictureAsPdf,
                title = "PDF / Docs",
                subtitle = "PDF, Word, Excel, TXT",
                accentGold = false,
                onClick = onPickDocument,
                modifier = Modifier
                    .weight(1f)
                    .testTag("sheet_attach_document"),
            )
            SheetActionTile(
                icon = Icons.Outlined.FolderZip,
                title = "ZIP / Código",
                subtitle = "Archivos comprimidos",
                accentGold = false,
                onClick = onPickZip,
                modifier = Modifier
                    .weight(1f)
                    .testTag("sheet_attach_zip"),
            )
        }

        GoldSilverDivider()

        Text(
            text = "Crear y elaborar con Enoc (Coste 0)",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SheetActionTile(
                icon = Icons.Outlined.AutoAwesome,
                title = "Imagen IA",
                subtitle = "Generar o editar",
                accentGold = true,
                onClick = onCreateImageMode,
                modifier = Modifier
                    .weight(1f)
                    .testTag("sheet_create_image"),
            )
            SheetActionTile(
                icon = Icons.Outlined.PictureAsPdf,
                title = "Elaborar PDF",
                subtitle = "Informe multipágina",
                accentGold = true,
                onClick = onCreatePdfMode,
                modifier = Modifier
                    .weight(1f)
                    .testTag("sheet_create_pdf"),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SheetActionTile(
                icon = Icons.Outlined.Description,
                title = "Documento",
                subtitle = "Markdown / HTML / TXT",
                accentGold = false,
                onClick = onCreateDocumentMode,
                modifier = Modifier
                    .weight(1f)
                    .testTag("sheet_create_doc"),
            )
            SheetActionTile(
                icon = Icons.Outlined.FolderZip,
                title = "Paquete ZIP",
                subtitle = "Varios archivos listos",
                accentGold = false,
                onClick = onCreateZipMode,
                modifier = Modifier
                    .weight(1f)
                    .testTag("sheet_create_zip"),
            )
        }

        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun SheetActionTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentGold: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            0.85.dp,
            if (accentGold) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
        onClick = onClick,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (accentGold) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun GeneratedArtifactCard(
    artifact: GeneratedArtifact,
    onOpen: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
    onSaveToDrive: (() -> Unit)? = null,
) {
    val bitmapPreview = remember(artifact.filePath) {
        if (artifact.kind == ArtifactKind.IMAGE) ArtifactGenerator.loadBitmapThumbnail(artifact) else null
    }
    val icon = when (artifact.kind) {
        ArtifactKind.IMAGE -> Icons.Outlined.Image
        ArtifactKind.PDF -> Icons.Outlined.PictureAsPdf
        ArtifactKind.ZIP -> Icons.Outlined.FolderZip
        ArtifactKind.DOCUMENT -> Icons.Outlined.Description
        ArtifactKind.VIDEO -> Icons.Outlined.Movie
        ArtifactKind.AUDIO -> Icons.Outlined.Audiotrack
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (bitmapPreview != null) {
                Image(
                    bitmap = bitmapPreview.asImageBitmap(),
                    contentDescription = artifact.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = artifact.kind.name,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = artifact.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${artifact.kind.name} · ${DocumentExtractor.formatBytes(artifact.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(
                    onClick = onOpen,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Abrir", style = MaterialTheme.typography.labelMedium)
                }
                TextButton(
                    onClick = onSave,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Guardar", style = MaterialTheme.typography.labelMedium)
                }
                TextButton(
                    onClick = onShare,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Compartir", style = MaterialTheme.typography.labelMedium)
                }
                if (onSaveToDrive != null) {
                    TextButton(
                        onClick = onSaveToDrive,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Drive", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
