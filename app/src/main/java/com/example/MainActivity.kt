package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.local.PreferencesManager
import com.example.data.local.UzerDatabase
import com.example.data.repository.AuthRepository
import com.example.data.repository.MeetingRepository
import com.example.ui.components.UzerBrandLogo
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MeetingRoomScreen
import com.example.ui.screens.PreJoinLobbyScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.UzerMeetTheme
import com.example.ui.viewmodel.AppViewModel
import com.example.ui.viewmodel.MeetingViewModel
import com.example.webrtc.MeetingConfig
import kotlinx.serialization.Serializable

@Serializable object HomeRoute
@Serializable object HistoryRoute
@Serializable object SettingsRoute
@Serializable object AuthRoute
@Serializable data class LobbyRoute(
    val meetingCode: String,
    val meetingTitle: String,
    val isHost: Boolean,
    val waitingRoomEnabled: Boolean,
    val customEndpoint: String
)
@Serializable object MeetingRoomRoute

private data class TopLevelTab<T : Any>(
    val route: T,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {

    private var deepLinkUri by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        deepLinkUri = intent?.data?.toString()

        setContent {
            val context = LocalContext.current.applicationContext
            val db = remember { UzerDatabase.getInstance(context) }
            val prefs = remember { PreferencesManager(context) }
            val authRepo = remember { AuthRepository(db.userDao(), prefs) }
            val meetingRepo = remember { MeetingRepository(db.meetingHistoryDao(), db.notificationDao()) }

            val appViewModel: AppViewModel = viewModel(
                factory = AppViewModel.factory(authRepo, meetingRepo, prefs)
            )
            val meetingViewModel: MeetingViewModel = viewModel(
                factory = MeetingViewModel.factory(context, meetingRepo)
            )

            val settings by appViewModel.settings.collectAsStateWithLifecycle()

            UzerMeetTheme(themeMode = settings.themeMode) {
                UzerMeetAppRoot(
                    appViewModel = appViewModel,
                    meetingViewModel = meetingViewModel,
                    pendingDeepLink = deepLinkUri,
                    onConsumeDeepLink = { deepLinkUri = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        deepLinkUri = intent.data?.toString()
    }
}

@Composable
private fun UzerMeetAppRoot(
    appViewModel: AppViewModel,
    meetingViewModel: MeetingViewModel,
    pendingDeepLink: String?,
    onConsumeDeepLink: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination

    val currentUser by appViewModel.currentUser.collectAsStateWithLifecycle()
    val settings by appViewModel.settings.collectAsStateWithLifecycle()
    val history by appViewModel.history.collectAsStateWithLifecycle()
    val notifications by appViewModel.notifications.collectAsStateWithLifecycle()
    val unreadCount by appViewModel.unreadNotificationCount.collectAsStateWithLifecycle()
    val authUiState by appViewModel.authUiState.collectAsStateWithLifecycle()

    LaunchedEffect(pendingDeepLink) {
        val raw = pendingDeepLink ?: return@LaunchedEffect
        val parsed = appViewModel.meetingRepository.parseMeetingInput(raw)
        if (parsed != null) {
            navController.navigate(
                LobbyRoute(
                    meetingCode = parsed.meetingCode,
                    meetingTitle = "Invited Meeting",
                    isHost = false,
                    waitingRoomEnabled = settings.waitingRoomDefault,
                    customEndpoint = parsed.customSignalingEndpoint ?: settings.signalingServerUrl
                )
            )
        }
        onConsumeDeepLink()
    }

    val topLevelTabs = remember {
        listOf(
            TopLevelTab(HomeRoute, "Meet", Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
            TopLevelTab(HistoryRoute, "History", Icons.Rounded.History, Icons.Outlined.History, "nav_history"),
            TopLevelTab(SettingsRoute, "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
        )
    }

    val showTopLevelNav = destination?.let { dest ->
        dest.hasRoute<HomeRoute>() || dest.hasRoute<HistoryRoute>() || dest.hasRoute<SettingsRoute>()
    } ?: true

    fun navigateTopLevel(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 720.dp

        Scaffold(
            contentWindowInsets = if (showTopLevelNav && !useNavRail) {
                WindowInsets.navigationBars
            } else {
                WindowInsets(0, 0, 0, 0)
            },
            bottomBar = {
                if (showTopLevelNav && !useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        topLevelTabs.forEach { tab ->
                            val selected = when (tab.route) {
                                is HomeRoute -> destination?.hasRoute<HomeRoute>() == true
                                is HistoryRoute -> destination?.hasRoute<HistoryRoute>() == true
                                is SettingsRoute -> destination?.hasRoute<SettingsRoute>() == true
                                else -> false
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showTopLevelNav && useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        Spacer(Modifier.padding(top = 12.dp))
                        UzerBrandLogo(compact = true, badgeSize = 38.dp)
                        Spacer(Modifier.padding(top = 20.dp))
                        topLevelTabs.forEach { tab ->
                            val selected = when (tab.route) {
                                is HomeRoute -> destination?.hasRoute<HomeRoute>() == true
                                is HistoryRoute -> destination?.hasRoute<HistoryRoute>() == true
                                is SettingsRoute -> destination?.hasRoute<SettingsRoute>() == true
                                else -> false
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = HomeRoute,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable<HomeRoute> {
                            HomeScreen(
                                currentUser = currentUser,
                                settings = settings,
                                recentHistory = history,
                                notifications = notifications,
                                unreadNotificationCount = unreadCount,
                                onCreateInstantMeeting = { title, waitingRoom ->
                                    val code = appViewModel.meetingRepository.generateMeetingCode()
                                    navController.navigate(
                                        LobbyRoute(
                                            meetingCode = code,
                                            meetingTitle = title,
                                            isHost = true,
                                            waitingRoomEnabled = waitingRoom,
                                            customEndpoint = settings.signalingServerUrl
                                        )
                                    )
                                },
                                onGenerateShareableCode = {
                                    appViewModel.meetingRepository.generateMeetingCode()
                                },
                                onBuildInviteLink = { code ->
                                    appViewModel.meetingRepository.buildInviteLink(code)
                                },
                                onJoinMeetingInput = { rawInput ->
                                    val parsed = appViewModel.meetingRepository.parseMeetingInput(rawInput)
                                    if (parsed != null) {
                                        navController.navigate(
                                            LobbyRoute(
                                                meetingCode = parsed.meetingCode,
                                                meetingTitle = "Meeting ${parsed.meetingCode}",
                                                isHost = false,
                                                waitingRoomEnabled = settings.waitingRoomDefault,
                                                customEndpoint = parsed.customSignalingEndpoint
                                                    ?: settings.signalingServerUrl
                                            )
                                        )
                                    }
                                },
                                onRejoinHistory = { entry ->
                                    navController.navigate(
                                        LobbyRoute(
                                            meetingCode = entry.meetingCode,
                                            meetingTitle = entry.title,
                                            isHost = entry.wasHost,
                                            waitingRoomEnabled = settings.waitingRoomDefault,
                                            customEndpoint = settings.signalingServerUrl
                                        )
                                    )
                                },
                                onOpenAuth = { navController.navigate(AuthRoute) },
                                onOpenSettings = { navigateTopLevel(SettingsRoute) },
                                onOpenHistory = { navigateTopLevel(HistoryRoute) },
                                onCycleTheme = { appViewModel.cycleThemeMode() },
                                onMarkNotificationsRead = { appViewModel.markAllNotificationsRead() },
                                onClearNotifications = { appViewModel.clearNotifications() }
                            )
                        }

                        composable<HistoryRoute> {
                            HistoryScreen(
                                history = history,
                                onBuildInviteLink = { code ->
                                    appViewModel.meetingRepository.buildInviteLink(code)
                                },
                                onRejoin = { entry ->
                                    navController.navigate(
                                        LobbyRoute(
                                            meetingCode = entry.meetingCode,
                                            meetingTitle = entry.title,
                                            isHost = entry.wasHost,
                                            waitingRoomEnabled = settings.waitingRoomDefault,
                                            customEndpoint = settings.signalingServerUrl
                                        )
                                    )
                                },
                                onDelete = { id -> appViewModel.deleteHistoryItem(id) },
                                onClearAll = { appViewModel.clearHistory() }
                            )
                        }

                        composable<SettingsRoute> {
                            SettingsScreen(
                                currentUser = currentUser,
                                settings = settings,
                                onOpenAuth = { navController.navigate(AuthRoute) },
                                onLogout = { appViewModel.logout() },
                                onSaveProfile = { name, role, color, onDone ->
                                    appViewModel.updateProfile(name, role, color, onDone)
                                },
                                onThemeModeChange = { appViewModel.setThemeMode(it) },
                                onDefaultMicChange = { appViewModel.setDefaultMicOn(it) },
                                onDefaultCameraChange = { appViewModel.setDefaultCameraOn(it) },
                                onWaitingRoomDefaultChange = { appViewModel.setWaitingRoomDefault(it) },
                                onSignalingServerUrlChange = { appViewModel.setSignalingServerUrl(it) },
                                onPreferSfuChange = { appViewModel.setPreferSfuMode(it) }
                            )
                        }

                        composable<AuthRoute> {
                            AuthScreen(
                                authUiState = authUiState,
                                onLogin = { email, password ->
                                    appViewModel.login(email, password) {
                                        navController.popBackStack()
                                    }
                                },
                                onRegister = { name, email, password, role ->
                                    appViewModel.register(name, email, password, role) {
                                        navController.popBackStack()
                                    }
                                },
                                onClearFeedback = { appViewModel.clearAuthFeedback() },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable<LobbyRoute> { entry ->
                            val args = entry.toRoute<LobbyRoute>()
                            val initialConfig = MeetingConfig(
                                meetingCode = args.meetingCode,
                                meetingTitle = args.meetingTitle,
                                isHost = args.isHost,
                                displayName = appViewModel.effectiveDisplayName(),
                                avatarColorArgb = appViewModel.effectiveAvatarColor(),
                                initialMicOn = settings.defaultMicOn,
                                initialCameraOn = settings.defaultCameraOn,
                                waitingRoomEnabled = args.waitingRoomEnabled,
                                signalingEndpoint = args.customEndpoint,
                                preferSfuMode = settings.preferSfuMode
                            )
                            PreJoinLobbyScreen(
                                initialConfig = initialConfig,
                                inviteLink = appViewModel.meetingRepository.buildInviteLink(args.meetingCode),
                                meetingViewModel = meetingViewModel,
                                onEnterMeeting = { finalConfig, hasCam, hasMic ->
                                    appViewModel.recordCreatedOrJoinedNotification(
                                        meetingCode = finalConfig.meetingCode,
                                        title = finalConfig.meetingTitle,
                                        wasHost = finalConfig.isHost
                                    )
                                    meetingViewModel.enterMeeting(
                                        config = finalConfig,
                                        ownerUserId = appViewModel.activeUserId(),
                                        hasCameraPermission = hasCam,
                                        hasMicPermission = hasMic
                                    )
                                    navController.navigate(MeetingRoomRoute) {
                                        popUpTo(HomeRoute) { inclusive = false }
                                    }
                                },
                                onBack = {
                                    meetingViewModel.webRtcEngine.stopCameraPreview()
                                    navController.popBackStack()
                                }
                            )
                        }

                        composable<MeetingRoomRoute> {
                            MeetingRoomScreen(
                                meetingViewModel = meetingViewModel,
                                buildInviteLink = { code, lan ->
                                    appViewModel.meetingRepository.buildInviteLink(code, lan)
                                },
                                onLeaveCompleted = {
                                    navController.popBackStack(HomeRoute, inclusive = false)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
