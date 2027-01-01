package com.example

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.EnocNavDestination
import com.example.core.LocalPreferences
import com.example.core.NotificationHelper
import com.example.core.PreferencesManager
import com.example.core.TaskScheduler
import com.example.core.authStateFlow
import com.example.core.configureAppCheck
import com.example.core.signOut
import com.example.data.ApiConnectorClient
import com.example.data.EnocAiService
import com.example.data.EnocRepository
import com.example.data.UiState
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalAppStrings
import com.example.i18n.stringsFor
import com.example.ui.components.EnocNavigationDrawer
import com.example.ui.components.ProjectPermissionDialog
import com.example.ui.components.SentinelActionDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BiometricLockOverlay
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.StatsSettingsScreen
import com.example.ui.screens.TasksScreen
import com.example.ui.theme.EnocMotionTokens
import com.example.ui.theme.EnocTheme
import com.example.ui.theme.ThemeMode
import com.example.viewmodel.EnocViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

enum class EnocTab(
    val route: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val navDestination: EnocNavDestination,
) {
    CHAT("chat", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, EnocNavDestination.CHAT),
    PROJECTS("projects", Icons.Filled.FolderSpecial, Icons.Outlined.FolderSpecial, EnocNavDestination.PROJECTS),
    LIBRARY("library", Icons.Filled.MenuBook, Icons.Outlined.MenuBook, EnocNavDestination.LIBRARY),
    TASKS("tasks", Icons.Filled.TaskAlt, Icons.Outlined.TaskAlt, EnocNavDestination.TASKS),
    MEMORY("memory", Icons.Filled.Psychology, Icons.Outlined.Psychology, EnocNavDestination.MEMORY),
    PANEL("panel", Icons.Filled.Insights, Icons.Outlined.Insights, EnocNavDestination.PANEL),
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE Compose UI / ViewModels
        configureAppCheck(this, intent)

        NotificationHelper.ensureChannels(this)
        enableEdgeToEdge()

        setContent {
            EnocRootApp()
        }
    }
}

@Composable
private fun EnocRootApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefsManager = remember(context) { PreferencesManager(context.applicationContext) }
    val localPrefs by prefsManager.preferencesFlow.collectAsStateWithLifecycle(initialValue = LocalPreferences())

    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    var biometricUnlocked by rememberSaveable(currentUser?.uid) { mutableStateOf(false) }

    val appStrings = remember(localPrefs.language) { stringsFor(localPrefs.language) }

    CompositionLocalProvider(
        LocalAppStrings provides appStrings,
        LocalAppLanguage provides localPrefs.language,
    ) {
        EnocTheme(themeMode = localPrefs.themeMode) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                val user = currentUser
                if (user == null) {
                    AuthScreen(onAuthSuccess = { /* AuthStateListener updates currentUser */ })
                } else if (localPrefs.biometricLockEnabled && !biometricUnlocked) {
                    BiometricLockOverlay(onUnlocked = { biometricUnlocked = true })
                } else {
                    val uid = user.uid
                    key(uid) {
                        EnocAuthenticatedShell(
                            userId = uid,
                            userEmail = user.email.orEmpty(),
                            userDisplayName = user.displayName.orEmpty(),
                            localPrefs = localPrefs,
                            onSetThemeMode = { mode ->
                                scope.launch { prefsManager.setThemeMode(mode) }
                            },
                            onSetLanguage = { lang ->
                                scope.launch { prefsManager.setLanguage(lang) }
                            },
                            onSetBiometricEnabled = { enabled ->
                                scope.launch {
                                    prefsManager.setBiometricLockEnabled(enabled)
                                    if (enabled) biometricUnlocked = true
                                }
                            },
                            onSetNotificationsEnabled = { enabled ->
                                scope.launch { prefsManager.setNotificationsEnabled(enabled) }
                            },
                            onSignOut = {
                                val cm = CredentialManager.create(context)
                                signOut(cm, scope) {
                                    biometricUnlocked = false
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EnocAuthenticatedShell(
    userId: String,
    userEmail: String,
    userDisplayName: String,
    localPrefs: LocalPreferences,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetBiometricEnabled: (Boolean) -> Unit,
    onSetNotificationsEnabled: (Boolean) -> Unit,
    onSignOut: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val viewModel: EnocViewModel = viewModel(
        key = userId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                EnocViewModel(
                    appContext = app.applicationContext,
                    repository = EnocRepository(db),
                    aiService = EnocAiService(),
                    connectorClient = ApiConnectorClient(),
                    taskScheduler = TaskScheduler(app.applicationContext),
                    currentUserId = userId,
                )
            }
        }
    )

    var selectedTab by rememberSaveable { mutableStateOf(EnocTab.CHAT) }
    var requestedTasksSubTab by remember { mutableStateOf<Int?>(null) }
    var expandArchivedInDrawer by remember { mutableStateOf(false) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }

    val snackbarMsg by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val pendingProposal by viewModel.pendingProjectProposal.collectAsStateWithLifecycle()
    val isExecutingProposal by viewModel.isExecutingProjectAction.collectAsStateWithLifecycle()
    val pendingSentinelAction by viewModel.pendingSentinelAction.collectAsStateWithLifecycle()
    val navRequest by viewModel.navRequest.collectAsStateWithLifecycle()

    val conversationsUi by viewModel.conversationsState.collectAsStateWithLifecycle()
    val archivedChatIds by viewModel.archivedChatIds.collectAsStateWithLifecycle()
    val chatUi by viewModel.chatUiState.collectAsStateWithLifecycle()
    val projectPagesUi by viewModel.projectPagesState.collectAsStateWithLifecycle()
    val libraryUi by viewModel.libraryState.collectAsStateWithLifecycle()
    val tasksUi by viewModel.tasksState.collectAsStateWithLifecycle()
    val triadState by viewModel.localTriadQueueState.collectAsStateWithLifecycle()
    val memoriesUi by viewModel.memoriesState.collectAsStateWithLifecycle()
    val skillsState by viewModel.skillsState.collectAsStateWithLifecycle()

    val conversations = (conversationsUi as? UiState.Success)?.data.orEmpty()
    val projectCount = (projectPagesUi as? UiState.Success)?.data.orEmpty().size
    val libraryCount = (libraryUi as? UiState.Success)?.data.orEmpty().count { it.enabledForAi }
    val tasksCount = (tasksUi as? UiState.Success)?.data.orEmpty().size
    val triadPendingCount = triadState.pendingTasks.size
    val memoryAndSkillsCount = (memoriesUi as? UiState.Success)?.data.orEmpty().count { it.active } +
        skillsState.installedSkills.count { it.active }

    LaunchedEffect(snackbarMsg) {
        snackbarMsg?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    LaunchedEffect(navRequest) {
        val req = navRequest ?: return@LaunchedEffect
        selectedTab = when (req.destination) {
            EnocNavDestination.CHAT -> EnocTab.CHAT
            EnocNavDestination.PROJECTS -> EnocTab.PROJECTS
            EnocNavDestination.LIBRARY -> EnocTab.LIBRARY
            EnocNavDestination.TASKS -> EnocTab.TASKS
            EnocNavDestination.MEMORY -> EnocTab.MEMORY
            EnocNavDestination.PANEL -> EnocTab.PANEL
        }
        if (req.tasksSubTab != null) {
            requestedTasksSubTab = req.tasksSubTab
        }
        if (req.openArchivedChats) {
            expandArchivedInDrawer = true
            drawerState.open()
        }
        viewModel.consumeNavRequest()
    }

    // Back closes drawer first, then returns from secondary tabs to Chat
    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }
    BackHandler(enabled = !drawerState.isOpen && selectedTab != EnocTab.CHAT) {
        selectedTab = EnocTab.CHAT
    }

    fun labelFor(tab: EnocTab): String = when (tab) {
        EnocTab.CHAT -> strings.navChat
        EnocTab.PROJECTS -> strings.navProjects
        EnocTab.LIBRARY -> strings.navLibrary
        EnocTab.TASKS -> strings.navTasks
        EnocTab.MEMORY -> strings.navMemory
        EnocTab.PANEL -> strings.navPanel
    }

    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        drawerContent = {
            EnocNavigationDrawer(
                activeDestination = selectedTab.navDestination,
                conversations = conversations,
                archivedChatIds = archivedChatIds,
                activeConversationId = chatUi.activeConversationId,
                projectCount = projectCount,
                libraryCount = libraryCount,
                tasksCount = tasksCount,
                triadPendingCount = triadPendingCount,
                memoryAndSkillsCount = memoryAndSkillsCount,
                userDisplayName = userDisplayName,
                userEmail = userEmail,
                expandArchivedInitially = expandArchivedInDrawer,
                onConsumeExpandArchived = { expandArchivedInDrawer = false },
                onNavigate = { destination, subTab ->
                    selectedTab = when (destination) {
                        EnocNavDestination.CHAT -> EnocTab.CHAT
                        EnocNavDestination.PROJECTS -> EnocTab.PROJECTS
                        EnocNavDestination.LIBRARY -> EnocTab.LIBRARY
                        EnocNavDestination.TASKS -> EnocTab.TASKS
                        EnocNavDestination.MEMORY -> EnocTab.MEMORY
                        EnocNavDestination.PANEL -> EnocTab.PANEL
                    }
                    if (subTab != null) {
                        requestedTasksSubTab = subTab
                    }
                    scope.launch { drawerState.close() }
                },
                onSelectConversation = { convId ->
                    viewModel.selectConversation(convId)
                    selectedTab = EnocTab.CHAT
                    scope.launch { drawerState.close() }
                },
                onNewChat = {
                    viewModel.startNewChat()
                    selectedTab = EnocTab.CHAT
                    scope.launch { drawerState.close() }
                },
                onTogglePin = { viewModel.togglePinConversation(it) },
                onArchiveConversation = { viewModel.archiveConversation(it) },
                onUnarchiveConversation = { viewModel.unarchiveConversation(it) },
                onDeleteConversation = { viewModel.deleteConversation(it) },
            )
        },
    ) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .background(MaterialTheme.colorScheme.background),
            ) {
                // Minimal ChatGPT-style top bar with ≡ button for all secondary sections
                if (selectedTab != EnocTab.CHAT) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        border = BorderStroke(
                                            0.65.dp,
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                        ),
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        IconButton(
                                            onClick = { scope.launch { drawerState.open() } },
                                            modifier = Modifier.testTag("open_menu_drawer_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Menu,
                                                contentDescription = "Abrir menú",
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = labelFor(selectedTab),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                TextButton(
                                    onClick = { selectedTab = EnocTab.CHAT },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("return_to_chat_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = " Chat",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                }
                            }
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                                thickness = 0.6.dp,
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = {
                            EnocMotionTokens.screenTransition(
                                forward = targetState.ordinal >= initialState.ordinal,
                            )
                        },
                        label = "main_tab_motion",
                    ) { tab ->
                        when (tab) {
                            EnocTab.CHAT -> ChatScreen(
                                viewModel = viewModel,
                                currentLanguage = localPrefs.language,
                                isImeVisible = isImeVisible,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                archivedChatIds = archivedChatIds,
                            )
                            EnocTab.PROJECTS -> ProjectsScreen(
                                viewModel = viewModel,
                                currentLanguage = localPrefs.language,
                            )
                            EnocTab.LIBRARY -> LibraryScreen(
                                viewModel = viewModel,
                            )
                            EnocTab.TASKS -> TasksScreen(
                                viewModel = viewModel,
                                currentLanguage = localPrefs.language,
                                notificationsEnabled = localPrefs.notificationsEnabled,
                                initialSubTab = requestedTasksSubTab,
                                onConsumeInitialSubTab = { requestedTasksSubTab = null },
                            )
                            EnocTab.MEMORY -> MemoryScreen(
                                viewModel = viewModel,
                                currentLanguage = localPrefs.language,
                            )
                            EnocTab.PANEL -> StatsSettingsScreen(
                                viewModel = viewModel,
                                userEmail = userEmail,
                                userDisplayName = userDisplayName,
                                localPrefs = localPrefs,
                                onSetThemeMode = onSetThemeMode,
                                onSetLanguage = onSetLanguage,
                                onSetBiometricEnabled = onSetBiometricEnabled,
                                onSetNotificationsEnabled = onSetNotificationsEnabled,
                                onSignOut = onSignOut,
                            )
                        }
                    }
                }
            }
        }
    }

    // Global Sentinel Permission Dialog (Aceptar / Denegar) whenever Enoc proposes any Proyectos action
    pendingProposal?.let { proposal ->
        ProjectPermissionDialog(
            proposal = proposal,
            isExecuting = isExecutingProposal,
            onAccept = { viewModel.acceptPendingProjectProposal(localPrefs.language) },
            onDeny = { viewModel.denyPendingProjectProposal() },
        )
    }

    // Global Sentinel Action Dialog whenever Enoc proposes a task, offline Triad job, API connector, or Notion setup from Chat
    pendingSentinelAction?.let { proposal ->
        SentinelActionDialog(
            proposal = proposal,
            onAccept = { viewModel.acceptPendingSentinelAction(localPrefs.language) },
            onDeny = { viewModel.denyPendingSentinelAction() },
        )
    }
}
