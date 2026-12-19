package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ProjectCoverTheme
import com.example.data.ProjectIconType

@Composable
fun CreateProjectPageDialog(
    parentTitle: String?,
    onDismiss: () -> Unit,
    onCreate: (
        title: String,
        icon: ProjectIconType,
        cover: ProjectCoverTheme,
        content: String,
        tags: List<String>,
    ) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var selectedTemplate by remember { mutableStateOf(ProjectTemplates.first()) }
    var selectedIcon by remember { mutableStateOf(selectedTemplate.icon) }
    var selectedCover by remember { mutableStateOf(selectedTemplate.cover) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (parentTitle.isNullOrBlank()) "Nueva página en Proyectos" else "Nueva subpágina",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!parentTitle.isNullOrBlank()) {
                    Text(
                        text = "Dentro de: $parentTitle",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Título de la página") },
                    placeholder = { Text("Ej. Plan de lanzamiento, Notas de lectura…") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_project_title_input"),
                )

                Text(
                    text = "Plantilla rápida",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProjectTemplates.forEach { tpl ->
                        val active = selectedTemplate.id == tpl.id
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    selectedTemplate = tpl
                                    selectedIcon = tpl.icon
                                    selectedCover = tpl.cover
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = projectIconVector(tpl.icon),
                                    contentDescription = tpl.label,
                                    tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tpl.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = tpl.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "Portada editorial",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ProjectCoverTheme.entries
                        .filter { it != ProjectCoverTheme.CUSTOM_IMAGE }
                        .forEach { theme ->
                            FilterChip(
                                selected = selectedCover == theme,
                                onClick = { selectedCover = theme },
                                label = { Text(theme.labelEs) },
                            )
                        }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = title.trim().ifBlank { selectedTemplate.label }
                    onCreate(
                        cleanTitle,
                        selectedIcon,
                        selectedCover,
                        selectedTemplate.defaultContent,
                        selectedTemplate.defaultTags,
                    )
                },
                modifier = Modifier.testTag("confirm_create_project_button"),
            ) {
                Text("Crear")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        },
    )
}

@Composable
fun ProjectCoverPickerDialog(
    currentTheme: ProjectCoverTheme,
    onDismiss: () -> Unit,
    onSelectTheme: (ProjectCoverTheme) -> Unit,
    onPickPhotoFromGallery: () -> Unit,
    onAskEnocGenerateCover: (String) -> Unit,
) {
    var aiPrompt by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Personalizar portada",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Estilos editoriales de Enoc",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProjectCoverTheme.entries
                        .filter { it != ProjectCoverTheme.CUSTOM_IMAGE }
                        .forEach { theme ->
                            val selected = theme == currentTheme
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(projectCoverBrush(theme))
                                    .clickable {
                                        onSelectTheme(theme)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(
                                    text = if (selected) "${theme.labelEs} · Actual" else theme.labelEs,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                }

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onPickPhotoFromGallery()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("pick_cover_photo_button"),
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = "Elegir imagen de portada")
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Subir imagen propia de portada")
                }

                OutlinedTextField(
                    value = aiPrompt,
                    onValueChange = { aiPrompt = it },
                    label = { Text("O pedir portada IA a Enoc") },
                    placeholder = { Text("Ej. Biblioteca minimalista en negro carbón y gris") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        val prompt = aiPrompt.trim()
                            .ifBlank { "Portada editorial minimalista en negro carbón, gris pizarra y sutiles acentos blancos" }
                        onDismiss()
                        onAskEnocGenerateCover(prompt)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("generate_ai_cover_button"),
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = "Generar portada IA")
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Pedir a Enoc generar portada")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        },
    )
}
