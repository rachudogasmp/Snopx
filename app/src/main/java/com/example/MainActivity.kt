package com.example

import android.Manifest
import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.CallPhase
import com.example.ui.SnopxTab
import com.example.ui.SnopxViewModel
import com.example.ui.components.MiniActiveCallBar
import com.example.ui.screens.ActiveCallScreen
import com.example.ui.screens.ChatRoomScreen
import com.example.ui.screens.ChatsListScreen
import com.example.ui.screens.IncomingCallDialog
import com.example.ui.screens.LiveHubScreen
import com.example.ui.screens.RadarScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WebRemoteScreen
import com.example.ui.theme.CharcoalPanel
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonPulse
import com.example.ui.theme.SnopxTheme
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import com.example.util.LocaleHelper

class MainActivity : ComponentActivity() {

    private val viewModel: SnopxViewModel by viewModels()
    private val isInPipMode = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            val localizedContext = remember(prefs.language) {
                LocaleHelper.wrapContext(this@MainActivity, prefs.language)
            }
            val layoutDirection = remember(prefs.language) {
                LocaleHelper.resolveLayoutDirection(prefs.language)
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedContext.resources.configuration,
                LocalLayoutDirection provides layoutDirection
            ) {
                SnopxTheme {
                    SnopxMainApp(
                        viewModel = viewModel,
                        isInPipMode = isInPipMode.value,
                        onRequestEnterPip = { enterGamePipMode() }
                    )
                }
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val callActive = viewModel.callState.value.phase == CallPhase.ACTIVE
        val autoPip = viewModel.preferences.value.autoPip
        if (callActive && autoPip) {
            enterGamePipMode()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode.value = isInPictureInPictureMode
    }

    private fun enterGamePipMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            }.onFailure {
                Toast.makeText(this, R.string.live_pip_unavailable, Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(this, R.string.live_pip_unavailable, Toast.LENGTH_SHORT).show()
        }
    }
}

private data class NavDestination(
    val tab: SnopxTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
private fun SnopxMainApp(
    viewModel: SnopxViewModel,
    isInPipMode: Boolean,
    onRequestEnterPip: () -> Unit
) {
    val context = LocalContext.current
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val activeChatPeerId by viewModel.activeChatPeerId.collectAsStateWithLifecycle()
    val callScreenOpen by viewModel.callScreenOpen.collectAsStateWithLifecycle()
    val selectedLivePeerId by viewModel.selectedLivePeerId.collectAsStateWithLifecycle()
    val localIp by viewModel.localIp.collectAsStateWithLifecycle()
    val isWifiActive by viewModel.isWifiActive.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val peers by viewModel.peerList.collectAsStateWithLifecycle()
    val peersMap by viewModel.peersMap.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val activeMessages by viewModel.activeChatMessages.collectAsStateWithLifecycle()
    val typingPeers by viewModel.typingPeers.collectAsStateWithLifecycle()
    val callState by viewModel.callState.collectAsStateWithLifecycle()
    val remoteVideoFrame by viewModel.remoteVideoFrame.collectAsStateWithLifecycle()
    val remoteScreenFrame by viewModel.remoteScreenFrame.collectAsStateWithLifecycle()
    val localScreenPreview by viewModel.localScreenPreview.collectAsStateWithLifecycle()
    val webPortalState by viewModel.webPortalState.collectAsStateWithLifecycle()

    var pendingCallRequest by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val micGranted = result[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val camGranted = result[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        hasCameraPermission = camGranted

        val req = pendingCallRequest
        pendingCallRequest = null
        if (req != null && micGranted) {
            if (req.first == "__ACCEPT__") {
                viewModel.acceptIncomingCall()
            } else {
                viewModel.startOutgoingCall(req.first, req.second)
            }
        } else if (req != null) {
            Toast.makeText(context, R.string.live_permissions_needed, Toast.LENGTH_SHORT).show()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val screenShareLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        viewModel.onScreenSharePermissionResult(res.resultCode, res.data)
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toastEvent.collect { resId ->
            Toast.makeText(context, resId, Toast.LENGTH_SHORT).show()
        }
    }

    fun launchCallWithPermissions(peerId: String, isVideo: Boolean) {
        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) needed.add(Manifest.permission.RECORD_AUDIO)
        if (isVideo && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) !=
            PackageManager.PERMISSION_GRANTED
        ) needed.add(Manifest.permission.CAMERA)

        if (needed.isEmpty()) {
            hasCameraPermission = ContextCompat.checkSelfPermission(
                context, Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
            if (peerId == "__ACCEPT__") viewModel.acceptIncomingCall()
            else viewModel.startOutgoingCall(peerId, isVideo)
        } else {
            pendingCallRequest = peerId to isVideo
            mediaPermissionLauncher.launch(needed.toTypedArray())
        }
    }

    fun launchScreenShareConsent() {
        val mpm = context.getSystemService(MediaProjectionManager::class.java)
        if (mpm != null) {
            screenShareLauncher.launch(mpm.createScreenCaptureIntent())
        }
    }

    // Active Call or PiP Full-Screen View
    if ((callScreenOpen && callState.isInSession) || (isInPipMode && callState.isInSession)) {
        ActiveCallScreen(
            callState = callState,
            performanceProfile = prefs.performanceProfile,
            remoteVideoFrame = remoteVideoFrame,
            remoteScreenFrame = remoteScreenFrame,
            localScreenPreview = localScreenPreview,
            isInPipMode = isInPipMode,
            hasCameraPermission = hasCameraPermission,
            onMinimize = { viewModel.minimizeCallScreen() },
            onEnterPip = onRequestEnterPip,
            onToggleMute = { viewModel.toggleMute() },
            onToggleCamera = {
                if (!callState.isLocalCameraOn && !hasCameraPermission) {
                    mediaPermissionLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                } else {
                    viewModel.toggleCamera()
                }
            },
            onFlipCamera = { viewModel.flipCamera() },
            onToggleSpeaker = { viewModel.toggleSpeaker() },
            onToggleScreenShare = {
                if (callState.isSharingScreen) viewModel.stopScreenShare()
                else launchScreenShareConsent()
            },
            onEndCall = { viewModel.endCall() }
        )
        return
    }

    // Incoming Call Dialog
    if (callState.phase == CallPhase.INCOMING_RINGING) {
        IncomingCallDialog(
            callState = callState,
            onAccept = { launchCallWithPermissions("__ACCEPT__", callState.isVideoCall) },
            onDecline = { viewModel.declineIncomingCall() }
        )
    }

    // Full-screen Chat Room
    val openPeerId = activeChatPeerId
    if (openPeerId != null) {
        val fallbackName = conversations.firstOrNull { it.peerId == openPeerId }?.peerName ?: openPeerId
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(VoidBlack)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (callState.isInSession) {
                    MiniActiveCallBar(
                        callState = callState,
                        reduceAnimations = prefs.reduceAnimations,
                        onOpenCall = { viewModel.openCallScreen() },
                        onToggleMute = { viewModel.toggleMute() },
                        onEndCall = { viewModel.endCall() }
                    )
                }
                ChatRoomScreen(
                    peerId = openPeerId,
                    peer = peersMap[openPeerId],
                    fallbackName = fallbackName,
                    messages = activeMessages,
                    isPeerTyping = typingPeers.contains(openPeerId),
                    onBack = { viewModel.closeChat() },
                    onSendMessage = { viewModel.sendMessage(openPeerId, it) },
                    onTypingChange = { viewModel.sendTyping(openPeerId, it) },
                    onVoiceCall = { launchCallWithPermissions(openPeerId, isVideo = false) },
                    onVideoCall = { launchCallWithPermissions(openPeerId, isVideo = true) },
                    onClearChat = { viewModel.clearChat(openPeerId) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        return
    }

    // Main Tabbed Shell (Adaptive: NavigationBar on phones, NavigationRail on tablets/wide screens)
    val destinations = listOf(
        NavDestination(SnopxTab.RADAR, R.string.nav_radar, Icons.Filled.Radar, Icons.Outlined.Radar, "nav_radar"),
        NavDestination(SnopxTab.CHATS, R.string.nav_chats, Icons.AutoMirrored.Filled.Chat, Icons.AutoMirrored.Outlined.Chat, "nav_chats"),
        NavDestination(SnopxTab.LIVE, R.string.nav_live, Icons.Filled.LiveTv, Icons.Outlined.LiveTv, "nav_live"),
        NavDestination(SnopxTab.WEB_REMOTE, R.string.nav_web_remote, Icons.Filled.Public, Icons.Outlined.Public, "nav_web_remote"),
        NavDestination(SnopxTab.SETTINGS, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack)
    ) {
        val useNavRail = maxWidth >= 600.dp

        val mainContent: @Composable (Modifier) -> Unit = { contentMod ->
            Column(modifier = contentMod.fillMaxSize()) {
                if (callState.isInSession) {
                    MiniActiveCallBar(
                        callState = callState,
                        reduceAnimations = prefs.reduceAnimations,
                        onOpenCall = { viewModel.openCallScreen() },
                        onToggleMute = { viewModel.toggleMute() },
                        onEndCall = { viewModel.endCall() }
                    )
                }
                when (selectedTab) {
                    SnopxTab.RADAR -> RadarScreen(
                        preferences = prefs,
                        localIp = localIp,
                        isWifiActive = isWifiActive,
                        isScanning = isScanning,
                        peers = peers,
                        onScan = { viewModel.triggerScan() },
                        onAddManualPeer = { ip, name -> viewModel.addManualPeer(ip, name) },
                        onOpenChat = { viewModel.openChat(it) },
                        onVoiceCall = { launchCallWithPermissions(it, isVideo = false) },
                        onVideoCall = { launchCallWithPermissions(it, isVideo = true) },
                        modifier = Modifier.weight(1f)
                    )
                    SnopxTab.CHATS -> ChatsListScreen(
                        preferences = prefs,
                        isWifiActive = isWifiActive,
                        conversations = conversations,
                        onOpenChat = { viewModel.openChat(it) },
                        modifier = Modifier.weight(1f)
                    )
                    SnopxTab.LIVE -> LiveHubScreen(
                        preferences = prefs,
                        isWifiActive = isWifiActive,
                        peers = peers,
                        selectedPeerId = selectedLivePeerId,
                        callState = callState,
                        localScreenPreview = localScreenPreview,
                        remoteScreenFrame = remoteScreenFrame,
                        onSelectPeer = { viewModel.selectLivePeer(it) },
                        onStartVoiceCall = { launchCallWithPermissions(it, isVideo = false) },
                        onStartVideoCall = { launchCallWithPermissions(it, isVideo = true) },
                        onStartScreenShare = { launchScreenShareConsent() },
                        onStopScreenShare = { viewModel.stopScreenShare() },
                        onOpenActiveCall = { viewModel.openCallScreen() },
                        onOpenRadar = { viewModel.selectTab(SnopxTab.RADAR) },
                        modifier = Modifier.weight(1f)
                    )
                    SnopxTab.WEB_REMOTE -> WebRemoteScreen(
                        preferences = prefs,
                        localIp = localIp,
                        isWifiActive = isWifiActive,
                        webState = webPortalState,
                        onToggleWebPortal = { viewModel.toggleWebPortal(it) },
                        onToggleRequirePin = { viewModel.setWebPortalRequirePin(it) },
                        onRegeneratePin = { viewModel.regenerateWebPin() },
                        onJoinRemoteInvite = { viewModel.joinRemoteInvite(it) },
                        modifier = Modifier.weight(1f)
                    )
                    SnopxTab.SETTINGS -> SettingsScreen(
                        preferences = prefs,
                        isWifiActive = isWifiActive,
                        onSaveNickname = { viewModel.updateNickname(it) },
                        onSelectLanguage = { viewModel.updateLanguage(it) },
                        onSelectPerformance = { viewModel.updatePerformanceProfile(it) },
                        onToggleReduceAnimations = { viewModel.updateReduceAnimations(it) },
                        onToggleAutoPip = { viewModel.updateAutoPip(it) },
                        onToggleSpeakerDefault = { viewModel.updateSpeakerDefault(it) },
                        onClearAllChats = { viewModel.clearAllChats() },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (useNavRail) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                NavigationRail(
                    containerColor = CharcoalPanel,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    destinations.forEach { dest ->
                        val selected = selectedTab == dest.tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { viewModel.selectTab(dest.tab) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = stringResource(dest.labelRes)
                                )
                            },
                            label = { Text(stringResource(dest.labelRes)) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = CrimsonPulse,
                                selectedTextColor = TextPrimary,
                                indicatorColor = CrimsonContainer,
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary
                            ),
                            modifier = Modifier.testTag(dest.testTag)
                        )
                    }
                }
                mainContent(Modifier.weight(1f))
            }
        } else {
            Scaffold(
                containerColor = VoidBlack,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    NavigationBar(containerColor = CharcoalPanel) {
                        destinations.forEach { dest ->
                            val selected = selectedTab == dest.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CrimsonPulse,
                                    selectedTextColor = TextPrimary,
                                    indicatorColor = CrimsonContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            ) { innerPadding ->
                mainContent(Modifier.padding(innerPadding))
            }
        }
    }
}
