package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.EnocNavDestination
import com.example.data.Conversation
import com.example.i18n.LocalAppLanguage
import com.example.i18n.displayLabel
import com.example.i18n.extraLabelsFor

@Composable
fun EnocNavigationDrawer(
    activeDestination: EnocNavDestination,
    conversations: List<Conversation>,
    archivedChatIds: Set<String>,
    activeConversationId: String?,
    projectCount: Int,
    libraryCount: Int,
    tasksCount: Int,
    triadPendingCount: Int,
    memoryAndSkillsCount: Int,
    userDisplayName: String,
    userEmail: String,
    expandArchivedInitially: Boolean,
    onConsumeExpandArchived: () -> Unit,
    onNavigate: (destination: EnocNavDestination, tasksSubTab: Int?) -> Unit,
    onSelectConversation: (String) -> Unit,
    onNewChat: () -> Unit,
    onTogglePin: (Conversation) -> Unit,
    onArchiveConversation: (String) -> Unit,
    onUnarchiveConversation: (String) -> Unit,
    onDeleteConversation: (String) -> Unit,
) {
    val currentLanguage = LocalAppLanguage.current
    val extra = remember(currentLanguage) { extraLabelsFor(currentLanguage) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showArchivedList by remember { mutableStateOf(false) }

    LaunchedEffect(expandArchivedInitially) {
        if (expandArchivedInitially) {
            showArchivedList = true
            onConsumeExpandArchived()
        }
    }

    val normalizedQuery = searchQuery.trim().lowercase()
    val visibleConversations = remember(conversations, archivedChatIds, normalizedQuery) {
        conversations.filter { conv ->
            conv.id !in archivedChatIds && (
                normalizedQuery.isBlank() || conv.title.lowercase().contains(normalizedQuery)
            )
        }
    }
    val pinnedConversations = remember(visibleConversations) {
        visibleConversations.filter { it.pinned }
    }
    val recentConversations = remember(visibleConversations) {
        visibleConversations.filterNot { it.pinned }
    }
    val archivedConversations = remember(conversations, archivedChatIds, normalizedQuery) {
        conversations.filter { conv ->
            conv.id in archivedChatIds && (
                normalizedQuery.isBlank() || conv.title.lowercase().contains(normalizedQuery)
            )
        }
    }

    val initials = remember(userDisplayName, userEmail) {
        val base = userDisplayName.ifBlank { userEmail.substringBefore('@') }.trim()
        val parts = base.split(" ", ".", "_").filter { it.isNotBlank() }
        when {
            parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
            parts.size == 1 && parts[0].length >= 2 -> parts[0].take(2).uppercase()
            parts.size == 1 -> parts[0].take(1).uppercase()
            else -> "EN"
        }
    }

    ModalDrawerSheet(
        modifier = Modifier
            .widthIn(min = 286.dp, max = 328.dp)
            .fillMaxHeight()
            .testTag("enoc_navigation_drawer"),
        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        drawerContentColor = MaterialTheme.colorScheme.onSurface,
        drawerShape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            // Top bar: Emblem + Enoc + Circular Search toggle (ChatGPT style)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 2.dp, top = 4.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    EnocEmblem(size = 28.dp)
                    Text(
                        text = "Enoc",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.2.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                    modifier = Modifier.size(44.dp),
                ) {
                    IconButton(
                        onClick = {
                            searchOpen = !searchOpen
                            if (!searchOpen) searchQuery = ""
                        },
                        modifier = Modifier.testTag("drawer_search_toggle"),
                    ) {
                        Icon(
                            imageVector = if (searchOpen) Icons.Filled.Close else Icons.Outlined.Search,
                            contentDescription = extra.drawerSearchChats,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            AnimatedVisibility(visible = searchOpen) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(extra.drawerSearchPlaceholder, maxLines = 1) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                        .testTag("drawer_search_input"),
                )
            }

            // Scrollable main sections + pinned + recents + archived
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                item("nav_sections") {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        DrawerSectionItem(
                            label = EnocNavDestination.CHAT.displayLabel(currentLanguage),
                            icon = Icons.Outlined.AutoAwesome,
                            selected = activeDestination == EnocNavDestination.CHAT && !showArchivedList,
                            badge = null,
                            testTag = "drawer_nav_chat",
                            onClick = {
                                showArchivedList = false
                                onNavigate(EnocNavDestination.CHAT, null)
                            },
                        )
                        DrawerSectionItem(
                            label = EnocNavDestination.PROJECTS.displayLabel(currentLanguage),
                            icon = Icons.Outlined.FolderSpecial,
                            selected = activeDestination == EnocNavDestination.PROJECTS,
                            badge = projectCount.takeIf { it > 0 }?.toString(),
                            testTag = "drawer_nav_projects",
                            onClick = { onNavigate(EnocNavDestination.PROJECTS, null) },
                        )
                        DrawerSectionItem(
                            label = EnocNavDestination.LIBRARY.displayLabel(currentLanguage),
                            icon = Icons.Outlined.MenuBook,
                            selected = activeDestination == EnocNavDestination.LIBRARY,
                            badge = libraryCount.takeIf { it > 0 }?.toString(),
                            testTag = "drawer_nav_library",
                            onClick = { onNavigate(EnocNavDestination.LIBRARY, null) },
                        )
                        DrawerSectionItem(
                            label = EnocNavDestination.TASKS.displayLabel(currentLanguage),
                            icon = Icons.Outlined.TaskAlt,
                            selected = activeDestination == EnocNavDestination.TASKS,
                            badge = (tasksCount + triadPendingCount).takeIf { it > 0 }?.toString(),
                            testTag = "drawer_nav_tasks",
                            onClick = { onNavigate(EnocNavDestination.TASKS, 0) },
                        )

                        // Quick sub-jumps inside Tareas (Today, Triad, APIs/Notion, Studio)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(start = 40.dp, end = 6.dp, bottom = 6.dp, top = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            DrawerShortcutChip(extra.todayTab, "drawer_jump_hoy") {
                                onNavigate(EnocNavDestination.TASKS, 1)
                            }
                            DrawerShortcutChip(
                                label = if (triadPendingCount > 0) "${extra.triadTab} ($triadPendingCount)" else extra.triadTab,
                                testTag = "drawer_jump_triada",
                            ) {
                                onNavigate(EnocNavDestination.TASKS, 2)
                            }
                            DrawerShortcutChip("APIs / Notion", "drawer_jump_apis") {
                                onNavigate(EnocNavDestination.TASKS, 3)
                            }
                            DrawerShortcutChip(extra.studioTab, "drawer_jump_estudio") {
                                onNavigate(EnocNavDestination.TASKS, 6)
                            }
                        }

                        DrawerSectionItem(
                            label = EnocNavDestination.MEMORY.displayLabel(currentLanguage),
                            icon = Icons.Outlined.Psychology,
                            selected = activeDestination == EnocNavDestination.MEMORY,
                            badge = memoryAndSkillsCount.takeIf { it > 0 }?.toString(),
                            testTag = "drawer_nav_memory",
                            onClick = { onNavigate(EnocNavDestination.MEMORY, null) },
                        )
                        DrawerSectionItem(
                            label = EnocNavDestination.PANEL.displayLabel(currentLanguage),
                            icon = Icons.Outlined.Insights,
                            selected = activeDestination == EnocNavDestination.PANEL,
                            badge = null,
                            testTag = "drawer_nav_panel",
                            onClick = { onNavigate(EnocNavDestination.PANEL, null) },
                        )
                        DrawerSectionItem(
                            label = extra.drawerArchivedChats,
                            icon = Icons.Outlined.Archive,
                            selected = showArchivedList,
                            badge = archivedConversations.size.takeIf { it > 0 }?.toString(),
                            testTag = "drawer_nav_archived",
                            onClick = { showArchivedList = !showArchivedList },
                        )
                    }
                }

                item("section_divider") {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    )
                }

                if (showArchivedList) {
                    item("archived_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = extra.drawerArchivedChats,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            TextButton(onClick = { showArchivedList = false }) {
                                Text(extra.drawerViewRecent, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    if (archivedConversations.isEmpty()) {
                        item("archived_empty") {
                            Text(
                                text = extra.drawerArchivedEmpty,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }
                    } else {
                        items(archivedConversations, key = { "arch_${it.id}" }) { conv ->
                            DrawerChatRow(
                                conversation = conv,
                                isActive = conv.id == activeConversationId,
                                isArchived = true,
                                onSelect = { onSelectConversation(conv.id) },
                                onTogglePin = { onTogglePin(conv) },
                                onArchive = { onArchiveConversation(conv.id) },
                                onUnarchive = { onUnarchiveConversation(conv.id) },
                                onDelete = { onDeleteConversation(conv.id) },
                            )
                        }
                    }
                } else {
                    if (pinnedConversations.isNotEmpty()) {
                        item("pinned_header") {
                            Text(
                                text = extra.drawerPinned,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                        items(pinnedConversations, key = { "pin_${it.id}" }) { conv ->
                            DrawerChatRow(
                                conversation = conv,
                                isActive = conv.id == activeConversationId,
                                isArchived = false,
                                onSelect = { onSelectConversation(conv.id) },
                                onTogglePin = { onTogglePin(conv) },
                                onArchive = { onArchiveConversation(conv.id) },
                                onUnarchive = { onUnarchiveConversation(conv.id) },
                                onDelete = { onDeleteConversation(conv.id) },
                            )
                        }
                    }

                    item("chats_header") {
                        Text(
                            text = extra.drawerChats,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }

                    if (recentConversations.isEmpty() && pinnedConversations.isEmpty()) {
                        item("chats_empty") {
                            Text(
                                text = if (normalizedQuery.isNotBlank()) {
                                    "${extra.drawerNoResultsPrefix} «$searchQuery»."
                                } else {
                                    extra.drawerStartChatHint
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    } else {
                        items(recentConversations, key = { "rec_${it.id}" }) { conv ->
                            DrawerChatRow(
                                conversation = conv,
                                isActive = conv.id == activeConversationId,
                                isArchived = false,
                                onSelect = { onSelectConversation(conv.id) },
                                onTogglePin = { onTogglePin(conv) },
                                onArchive = { onArchiveConversation(conv.id) },
                                onUnarchive = { onUnarchiveConversation(conv.id) },
                                onDelete = { onDeleteConversation(conv.id) },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )
            Spacer(Modifier.height(10.dp))

            // Bottom row: "+ Nuevo chat" pill + circular user avatar (ChatGPT style)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    onClick = {
                        showArchivedList = false
                        onNewChat()
                    },
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("drawer_new_chat_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Nuevo chat",
                            modifier = Modifier.size(19.dp),
                        )
                        Text(
                            text = "Nuevo chat",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                }

                Surface(
                    onClick = { onNavigate(EnocNavDestination.PANEL, null) },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("drawer_profile_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerSectionItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    badge: String?,
    testTag: String,
    onClick: () -> Unit,
) {
    val bgColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    } else {
        Color.Transparent
    }
    val tint = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(21.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!badge.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun DrawerShortcutChip(
    label: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .heightIn(min = 34.dp)
            .testTag(testTag),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DrawerChatRow(
    conversation: Conversation,
    isActive: Boolean,
    isArchived: Boolean,
    onSelect: () -> Unit,
    onTogglePin: () -> Unit,
    onArchive: () -> Unit,
    onUnarchive: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isActive) MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)
                else Color.Transparent
            )
            .clickable(onClick = onSelect)
            .padding(start = 12.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (conversation.pinned && !isArchived) {
            Icon(
                imageVector = Icons.Filled.PushPin,
                contentDescription = "Fijado",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(end = 8.dp)
                    .size(14.dp),
            )
        }
        Text(
            text = conversation.title.ifBlank { "Conversación" },
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = if (isActive) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        Box {
            IconButton(
                onClick = { menuOpen = true },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = "Opciones del chat",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
            ) {
                if (!isArchived) {
                    DropdownMenuItem(
                        text = { Text(if (conversation.pinned) "Desfijar" else "Fijar") },
                        leadingIcon = {
                            Icon(
                                imageVector = if (conversation.pinned) Icons.Outlined.PushPin else Icons.Filled.PushPin,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            menuOpen = false
                            onTogglePin()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Archivar") },
                        leadingIcon = {
                            Icon(Icons.Outlined.Archive, contentDescription = null)
                        },
                        onClick = {
                            menuOpen = false
                            onArchive()
                        },
                    )
                } else {
                    DropdownMenuItem(
                        text = { Text("Restaurar al chat") },
                        leadingIcon = {
                            Icon(Icons.Outlined.Unarchive, contentDescription = null)
                        },
                        onClick = {
                            menuOpen = false
                            onUnarchive()
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Eliminar", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = {
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                    },
                    onClick = {
                        menuOpen = false
                        onDelete()
                    },
                )
            }
        }
    }
}
