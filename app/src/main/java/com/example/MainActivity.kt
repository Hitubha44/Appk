package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.auth.authStateFlow
import com.example.auth.performSignOut
import com.example.data.DeviceIdentityManager
import com.example.data.MonitorRepository
import com.example.ui.AppViewModel
import com.example.ui.navigation.AppRoutes
import com.example.ui.screens.ActivityHistoryScreen
import com.example.ui.screens.AddDeviceScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DeviceDetailsScreen
import com.example.ui.screens.DeviceMonitoringScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.LiveScreenViewerScreen
import com.example.ui.screens.QrScannerScreen
import com.example.ui.screens.RemoteSupportScreen
import com.example.ui.screens.ScreenRecordingScreen
import com.example.ui.screens.SecuritySettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.UserProfileScreen
import com.example.ui.theme.AIRemoteMonitorTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb())
        )
        setContent {
            var splashDone by remember { mutableStateOf(false) }
            val currentUser by Firebase.auth.authStateFlow()
                .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

            AIRemoteMonitorTheme(darkTheme = true) {
                if (!splashDone) {
                    SplashScreen(onFinished = { splashDone = true })
                } else {
                    val user = currentUser
                    if (user == null) {
                        AuthScreen(onAuthSuccess = { /* AuthStateListener advances automatically */ })
                    } else {
                        key(user.uid) {
                            val appViewModel: AppViewModel = viewModel(
                                key = user.uid,
                                factory = viewModelFactory {
                                    initializer {
                                        val app = checkNotNull(this[APPLICATION_KEY]) {
                                            "APPLICATION_KEY missing from CreationExtras"
                                        }
                                        val databaseId = app.getString(R.string.firestore_database_id)
                                        val db = FirebaseFirestore.getInstance(databaseId)
                                        AppViewModel(
                                            appContext = app,
                                            repository = MonitorRepository(db),
                                            deviceIdentity = DeviceIdentityManager(app),
                                            currentUserId = user.uid,
                                            initialDisplayName = user.displayName
                                                ?: user.email?.substringBefore("@")
                                                ?: "Owner",
                                            initialEmail = user.email.orEmpty()
                                        )
                                    }
                                }
                            )
                            val uiState by appViewModel.uiState.collectAsStateWithLifecycle()

                            LaunchedEffect(uiState.isDarkTheme) {
                                if (uiState.isDarkTheme) {
                                    enableEdgeToEdge(
                                        statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
                                        navigationBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb())
                                    )
                                } else {
                                    enableEdgeToEdge(
                                        statusBarStyle = SystemBarStyle.light(Color.Transparent.toArgb(), Color.Transparent.toArgb()),
                                        navigationBarStyle = SystemBarStyle.light(Color.Transparent.toArgb(), Color.Transparent.toArgb())
                                    )
                                }
                            }

                            AIRemoteMonitorTheme(darkTheme = uiState.isDarkTheme) {
                                AuthenticatedMonitorApp(viewModel = appViewModel)
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class BottomNavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val bottomTabs = listOf(
    BottomNavTab(AppRoutes.HOME, "Home", Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_home"),
    BottomNavTab(AppRoutes.LIVE_VIEWER, "Live", Icons.Filled.Cast, Icons.Outlined.Cast, "nav_live"),
    BottomNavTab(AppRoutes.MONITORING, "Monitor", Icons.Filled.MonitorHeart, Icons.Outlined.MonitorHeart, "nav_monitor"),
    BottomNavTab(AppRoutes.ACTIVITY_HISTORY, "History", Icons.Filled.History, Icons.Outlined.History, "nav_history")
)

@Composable
private fun AuthenticatedMonitorApp(viewModel: AppViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val navController = rememberNavController()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val snackbarHostState = remember { SnackbarHostState() }

    var pendingProjectionSession by remember { mutableStateOf<com.example.data.StreamSessionDoc?>(null) }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val session = pendingProjectionSession
        pendingProjectionSession = null
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null && session != null) {
            viewModel.acceptShareRequest(session, data)
        } else if (session != null) {
            viewModel.showMessage("Screen capture permission cancelled. Sharing did not start.")
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        // Proceed to official MediaProjection consent prompt regardless (Android requires the ongoing FGS notification either way)
        val session = pendingProjectionSession ?: return@rememberLauncherForActivityResult
        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
    }

    fun launchConsentForShareRequest(session: com.example.data.StreamSessionDoc) {
        pendingProjectionSession = session
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.sendHeartbeat()
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearSnackbar()
        }
    }

    val showBottomBar = currentRoute in bottomTabs.map { it.route }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = if (showBottomBar) WindowInsets.safeDrawing else WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    windowInsets = WindowInsets.navigationBars
                ) {
                    bottomTabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (currentRoute != tab.route) {
                                    navController.navigate(tab.route) {
                                        popUpTo(AppRoutes.HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            modifier = Modifier.testTag(tab.testTag),
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.secondary,
                                selectedTextColor = MaterialTheme.colorScheme.secondary,
                                indicatorColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .let { mod -> if (showBottomBar) mod else mod.windowInsetsPadding(WindowInsets(0, 0, 0, 0)) }
        ) {
            NavHost(navController = navController, startDestination = AppRoutes.HOME) {
                composable(AppRoutes.HOME) {
                    HomeDashboardScreen(
                        uiState = uiState,
                        onToggleTheme = viewModel::toggleTheme,
                        onOpenProfile = { navController.navigate(AppRoutes.USER_PROFILE) },
                        onOpenAddDevice = { navController.navigate(AppRoutes.ADD_DEVICE) },
                        onOpenQrScanner = { navController.navigate(AppRoutes.QR_SCANNER) },
                        onOpenDeviceDetails = { device ->
                            viewModel.selectDevice(device.id)
                            navController.navigate(AppRoutes.DEVICE_DETAILS)
                        },
                        onViewLive = { device ->
                            viewModel.selectDevice(device.id)
                            navController.navigate(AppRoutes.LIVE_VIEWER) {
                                popUpTo(AppRoutes.HOME) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onOpenSupport = { navController.navigate(AppRoutes.REMOTE_SUPPORT) },
                        onOpenRecording = { navController.navigate(AppRoutes.SCREEN_RECORDING) },
                        onOpenHistory = {
                            navController.navigate(AppRoutes.ACTIVITY_HISTORY) {
                                popUpTo(AppRoutes.HOME) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onOpenSecurity = { navController.navigate(AppRoutes.SECURITY_SETTINGS) },
                        onApprovePairing = viewModel::approvePairingAsHost,
                        onRejectPairing = viewModel::rejectPairing,
                        onDismissError = viewModel::clearCloudError,
                        onSignOut = {
                            performSignOut(
                                credentialManager = credentialManager,
                                scope = scope,
                                beforeSignOut = { viewModel.markOfflineForExit() }
                            )
                        },
                        onAcceptShareRequest = { session -> launchConsentForShareRequest(session) },
                        onDeclineShareRequest = viewModel::declineShareRequest,
                        onStopSharing = viewModel::stopLiveStream
                    )
                }

                composable(AppRoutes.ADD_DEVICE) {
                    AddDeviceScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onSelectRole = viewModel::setPairingRole,
                        onCreatePairingSession = viewModel::createCloudPairingSession,
                        onApproveAsHost = viewModel::approvePairingAsHost,
                        onRejectPairing = viewModel::rejectPairing,
                        onOpenScanner = { navController.navigate(AppRoutes.QR_SCANNER) },
                        onCodeCopied = { viewModel.showMessage("Pairing code copied to clipboard") }
                    )
                }

                composable(AppRoutes.QR_SCANNER) {
                    QrScannerScreen(
                        isPairingBusy = uiState.isPairingBusy,
                        onBack = { navController.popBackStack() },
                        onPairApproved = { code ->
                            viewModel.approvePairingAsScanner(code) {
                                navController.navigate(AppRoutes.HOME) {
                                    popUpTo(AppRoutes.HOME) { inclusive = false }
                                    launchSingleTop = true
                                }
                            }
                        }
                    )
                }

                composable(AppRoutes.DEVICE_DETAILS) {
                    DeviceDetailsScreen(
                        device = uiState.selectedDevice,
                        onBack = { navController.popBackStack() },
                        onOpenLive = {
                            navController.navigate(AppRoutes.LIVE_VIEWER) {
                                popUpTo(AppRoutes.HOME) { saveState = true }
                                launchSingleTop = true
                            }
                        },
                        onOpenMonitoring = {
                            navController.navigate(AppRoutes.MONITORING) {
                                popUpTo(AppRoutes.HOME) { saveState = true }
                                launchSingleTop = true
                            }
                        },
                        onOpenSupport = { navController.navigate(AppRoutes.REMOTE_SUPPORT) },
                        onOpenRecording = { navController.navigate(AppRoutes.SCREEN_RECORDING) },
                        onRevokeDevice = { deviceId ->
                            viewModel.revokeDevice(deviceId)
                            navController.popBackStack()
                        }
                    )
                }

                composable(AppRoutes.LIVE_VIEWER) {
                    LiveScreenViewerScreen(
                        uiState = uiState,
                        onSelectDevice = viewModel::selectDevice,
                        onRequestStream = viewModel::requestLiveStream,
                        onStopStream = viewModel::stopLiveStream,
                        onAcceptShareRequest = { session -> launchConsentForShareRequest(session) },
                        onDeclineShareRequest = viewModel::declineShareRequest,
                        onSelectQuality = viewModel::setQualityPreset,
                        onOpenSupport = { navController.navigate(AppRoutes.REMOTE_SUPPORT) },
                        onOpenRecording = { navController.navigate(AppRoutes.SCREEN_RECORDING) }
                    )
                }

                composable(AppRoutes.MONITORING) {
                    DeviceMonitoringScreen(
                        uiState = uiState,
                        onSelectDevice = viewModel::selectDevice
                    )
                }

                composable(AppRoutes.REMOTE_SUPPORT) {
                    RemoteSupportScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onToggleSupport = viewModel::toggleSupportSession,
                        onTriggerAction = viewModel::triggerSupportAction
                    )
                }

                composable(AppRoutes.SCREEN_RECORDING) {
                    ScreenRecordingScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onRequestRecord = viewModel::requestStartRecording,
                        onConfirmConsent = viewModel::confirmStartRecording,
                        onDismissConsent = viewModel::dismissRecordingConsent,
                        onDeleteRecording = viewModel::deleteRecording
                    )
                }

                composable(AppRoutes.ACTIVITY_HISTORY) {
                    ActivityHistoryScreen(
                        uiState = uiState,
                        onSelectFilter = viewModel::setActivityFilter
                    )
                }

                composable(AppRoutes.SECURITY_SETTINGS) {
                    SecuritySettingsScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onSetDarkTheme = viewModel::setDarkTheme,
                        onSetAppLock = viewModel::setAppLockEnabled,
                        onSetRequireConsent = viewModel::setRequireExplicitConsentPrompt,
                        onSetAutoTerminate = viewModel::setAutoTerminateMinutes,
                        onRevokeAllSessions = viewModel::revokeAllDemoSessions
                    )
                }

                composable(AppRoutes.USER_PROFILE) {
                    UserProfileScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onSaveProfile = viewModel::updateProfile,
                        onSetDarkTheme = viewModel::setDarkTheme,
                        onOpenSecurity = { navController.navigate(AppRoutes.SECURITY_SETTINGS) },
                        onSignOut = {
                            performSignOut(
                                credentialManager = credentialManager,
                                scope = scope,
                                beforeSignOut = { viewModel.markOfflineForExit() }
                            )
                        }
                    )
                }
            }
        }
    }
}
