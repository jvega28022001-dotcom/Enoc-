package com.example

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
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
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppStrings
import com.example.i18n.stringsFor
import com.example.ui.components.ProjectPermissionDialog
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
) {
    CHAT("chat", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    PROJECTS("projects", Icons.Filled.FolderSpecial, Icons.Outlined.FolderSpecial),
    LIBRARY("library", Icons.Filled.MenuBook, Icons.Outlined.MenuBook),
    TASKS("tasks", Icons.Filled.TaskAlt, Icons.Outlined.TaskAlt),
    MEMORY("memory", Icons.Filled.Psychology, Icons.Outlined.Psychology),
    PANEL("panel", Icons.Filled.Insights, Icons.Outlined.Insights),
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

    CompositionLocalProvider(LocalAppStrings provides appStrings) {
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
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarMsg by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val pendingProposal by viewModel.pendingProjectProposal.collectAsStateWithLifecycle()
    val isExecutingProposal by viewModel.isExecutingProjectAction.collectAsStateWithLifecycle()

    LaunchedEffect(snackbarMsg) {
        snackbarMsg?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    // Hardware back from any secondary tab returns to Chat
    BackHandler(enabled = selectedTab != EnocTab.CHAT) {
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

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useNavRail && !isImeVisible) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.navigationBars),
                        ) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                thickness = 0.5.dp,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 60.dp)
                                    .padding(horizontal = 2.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                EnocTab.entries.forEach { tab ->
                                    val selected = selectedTab == tab
                                    val tint = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.72f)
                                    }
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 52.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { selectedTab = tab }
                                            .testTag("nav_${tab.route}"),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(42.dp)
                                                .height(26.dp)
                                                .clip(RoundedCornerShape(13.dp))
                                                .background(
                                                    if (selected) {
                                                        MaterialTheme.colorScheme.primaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = labelFor(tab),
                                                tint = tint,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                        Text(
                                            text = labelFor(tab),
                                            color = tint,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 8.5.sp,
                                                letterSpacing = (-0.3).sp,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            ),
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 2.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding),
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        EnocTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = labelFor(tab),
                                    )
                                },
                                label = { Text(labelFor(tab), maxLines = 1) },
                                modifier = Modifier.testTag("nav_${tab.route}"),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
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
}
