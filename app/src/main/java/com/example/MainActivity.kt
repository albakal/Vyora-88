package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.remote.EarnProgramRepository
import com.example.data.remote.FirebaseBackendRepository
import com.example.data.remote.PaymentGatewayRepository
import com.example.data.remote.StorageMediaRepository
import com.example.data.remote.SupportAiRepository
import com.example.data.repository.AgencyRepository
import com.example.data.repository.ChannelRepository
import com.example.data.repository.ChatRepository
import com.example.data.repository.LiveRepository
import com.example.data.repository.NotificationRepository
import com.example.data.repository.UserRepository
import com.example.data.repository.VideoRepository
import com.example.data.repository.WalletAdminRepository
import com.example.earn.EarnLogic
import com.example.media.BackgroundNotificationScheduler
import com.example.media.LocalNotificationHelper
import com.example.media.VyoraStorageCleanupScheduler
import com.example.security.DeviceIntegrityHelper
import com.example.security.configureAppCheck
import android.app.Activity
import com.example.ads.AdMobManager
import com.example.ui.VyoraAppViewModel
import com.example.ui.admin.AdminDashboardScreen
import com.example.ui.agency.AgencyDashboardScreen
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.observeFirebaseAuthUser
import com.example.ui.auth.registerAuthSessionTokenPersistence
import com.example.ui.auth.restoreSessionOnStartup
import com.example.ui.channels.BuyChannelScreen
import com.example.ui.channels.ChannelDetailScreen
import com.example.ui.channels.ChannelOwnerDashboardScreen
import com.example.ui.channels.VyoraChannelsScreen
import com.example.ui.components.AppUpdateFullScreenOverlay
import com.example.ui.components.InterstitialAdDialog
import com.example.ui.components.InterestsPickerBottomSheet
import com.example.ui.discover.DiscoverSearchScreen
import com.example.ui.discover.SoundDetailScreen
import com.example.ui.earn.EarnWithUsScreen
import com.example.ui.feed.HomeFeedScreen
import com.example.ui.feed.PostDownloadShareSheet
import com.example.ui.feed.openSavedVideoInGallery
import com.example.ui.feed.shareMp4ToFacebookStory
import com.example.ui.feed.shareMp4ViaSystemChooser
import com.example.ui.feed.shareMp4ViaWhatsApp
import com.example.ui.friends.FriendsScreen
import com.example.ui.live.LiveLobbyScreen
import com.example.ui.live.LiveRoomScreen
import com.example.ui.messages.ChatRoomScreen
import com.example.ui.messages.ConversationsListScreen
import com.example.ui.messages.VyoraChatHubScreen
import com.example.ui.profile.CreateAdScreen
import com.example.ui.profile.ProfileScreen
import com.example.ui.profile.SupportScreen
import com.example.ui.studio.CreateStudioScreen
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.PulseMagenta
import com.example.ui.theme.AppThemeCatalog
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.VyoraThemeIcon
import com.example.ui.theme.VyoraThemeIconKind
import com.example.ui.theme.vString
import com.example.ui.wallet.NotificationsScreen
import com.example.ui.wallet.WalletScreen
import com.example.util.ChannelShareLinkBuilder
import com.example.util.InAppUpdateController
import com.example.util.SharedChannelDeepLink
import com.example.util.SharedVideoDeepLink
import com.example.util.VideoShareLinkBuilder
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

object VyoraRoutes {
    const val HOME = "home"
    const val FRIENDS = "friends"
    const val MESSAGES = "messages"
    const val PROFILE = "profile"
    const val CREATE = "create"
    const val DISCOVER = "discover"
    const val NOTIFICATIONS = "notifications"
    const val WALLET = "wallet?topUp={topUp}&verify={verify}"
    const val EARN_WITH_US = "earn_with_us"
    const val ADMIN = "admin"
    const val SUPPORT = "support"
    const val CREATE_AD = "create_ad"
    const val AGENCY_DASHBOARD = "agency_dashboard"
    const val LIVE_LOBBY = "live_lobby"
    const val LIVE_ROOM = "live_room/{streamId}/{isHost}"
    const val CHANNELS = "channels"
    const val CHANNEL_DETAIL = "channel_detail/{channelId}"
    const val CHANNEL_OWNER_DASHBOARD = "channel_owner_dashboard/{channelId}"
    const val BUY_CHANNEL = "buy_channel"
    const val CHAT = "chat/{convId}/{peerId}"
    const val VYORA_CHAT = "vyora_chat?roomId={roomId}&privatePeerId={privatePeerId}"
    const val USER_PROFILE = "user_profile/{userId}"
    const val SOUND = "sound?id={soundId}&title={soundTitle}&videoId={sourceVideoId}"

    fun wallet(topUp: Boolean = false, verify: Boolean = false) = "wallet?topUp=$topUp&verify=$verify"
    fun liveRoom(streamId: String, isHost: Boolean) = "live_room/${Uri.encode(streamId)}/$isHost"
    fun channelDetail(channelId: String) = "channel_detail/${Uri.encode(channelId)}"
    fun channelOwnerDashboard(channelId: String) = "channel_owner_dashboard/${Uri.encode(channelId)}"
    fun chat(convId: String, peerId: String) = "chat/${Uri.encode(convId)}/${Uri.encode(peerId)}"
    fun vyoraChat(roomId: String = "room_global", privatePeerId: String = "") =
        "vyora_chat?roomId=${Uri.encode(roomId)}&privatePeerId=${Uri.encode(privatePeerId)}"
    fun userProfile(userId: String) = "user_profile/${Uri.encode(userId)}"
    fun sound(soundId: String, soundTitle: String, sourceVideoId: String = "") =
        "sound?id=${Uri.encode(soundId)}&title=${Uri.encode(soundTitle)}&videoId=${Uri.encode(sourceVideoId)}"
}

data class PendingNotificationNav(
    val type: String,
    val targetId: String,
    val actorId: String
)

class MainActivity : ComponentActivity() {
    private val pendingInviteReferralCode = MutableStateFlow("")
    private val pendingNotificationNav = MutableStateFlow<PendingNotificationNav?>(null)
    private val pendingWalletOrderReturn = MutableStateFlow<String?>(null)
    private val pendingWatchDeepLink = MutableStateFlow<SharedVideoDeepLink?>(null)
    private val pendingChannelDeepLink = MutableStateFlow<SharedChannelDeepLink?>(null)
    private val pendingChatRoomDeepLink = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { enableEdgeToEdge() }
        VyoraApplication.ensureFirebaseInitialized(this)
        runCatching { configureAppCheck(this, intent) }
        runCatching { LocalNotificationHelper.ensureChannel(this) }
        runCatching { captureInviteReferralIntent(intent) }
        runCatching { captureNotificationIntent(intent) }
        runCatching { captureWalletReturnIntent(intent) }
        runCatching { captureWatchIntent(intent) }
        runCatching { captureChannelIntent(intent) }
        runCatching { captureChatRoomIntent(intent) }

        setContent {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val auth = remember {
                VyoraApplication.ensureFirebaseInitialized(context.applicationContext)
                FirebaseAuth.getInstance()
            }
            val prefsRepo = remember(context) { AppPreferencesRepository(context.applicationContext) }
            val credentialManager = remember(context) { CredentialManager.create(context) }
            val prefs by prefsRepo.preferencesFlow.collectAsStateWithLifecycle(initialValue = AppPreferences())
            val currentUser by remember(auth) { observeFirebaseAuthUser(auth) }
                .collectAsStateWithLifecycle(initialValue = auth.currentUser)

            LaunchedEffect(Unit) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { AdMobManager.initialize(context.applicationContext) }
                    runCatching { BackgroundNotificationScheduler.ensurePeriodicSync(context.applicationContext) }
                    runCatching { VyoraStorageCleanupScheduler.ensurePeriodicCleanup(context.applicationContext) }
                }
            }
            val incomingReferral by pendingInviteReferralCode.collectAsStateWithLifecycle()
            val incomingNotifNav by pendingNotificationNav.collectAsStateWithLifecycle()
            val incomingWalletOrder by pendingWalletOrderReturn.collectAsStateWithLifecycle()
            val incomingWatchLink by pendingWatchDeepLink.collectAsStateWithLifecycle()
            val incomingChannelLink by pendingChannelDeepLink.collectAsStateWithLifecycle()
            val incomingChatRoomLink by pendingChatRoomDeepLink.collectAsStateWithLifecycle()

            LaunchedEffect(incomingReferral) {
                val code = incomingReferral
                if (code.isNotBlank()) {
                    prefsRepo.setPendingReferralCode(code)
                }
            }

            LaunchedEffect(prefs.clipboardInviteChecked, prefs.pendingReferralCode) {
                if (!prefs.clipboardInviteChecked) {
                    val clipText = runCatching {
                        val cm = context.getSystemService(CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                        cm?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                    }.getOrDefault("")
                    if (prefs.pendingReferralCode.isBlank()) {
                        val clipCode = EarnLogic.extractReferralCodeFromClipboardText(clipText)
                        if (clipCode.isNotBlank()) {
                            prefsRepo.setPendingReferralCode(clipCode)
                        }
                    }
                    if (pendingChannelDeepLink.value == null) {
                        val clipChannel = ChannelShareLinkBuilder.extractChannelIdFromClipboardText(clipText)
                        if (clipChannel != null) {
                            pendingChannelDeepLink.value = clipChannel
                        }
                    }
                    if (pendingChatRoomDeepLink.value == null) {
                        val clipRoom = com.example.util.ChatRoomShareLinkBuilder.extractRoomIdFromClipboardText(clipText)
                        if (clipRoom != null) {
                            pendingChatRoomDeepLink.value = clipRoom
                        }
                    }
                    prefsRepo.setClipboardInviteChecked()
                }
            }

            var isRestoringSession by remember { mutableStateOf(false) }

            DisposableEffect(auth, prefsRepo) {
                val idTokenListener = registerAuthSessionTokenPersistence(
                    auth = auth,
                    prefsRepo = prefsRepo,
                    scope = scope
                )
                onDispose {
                    auth.removeIdTokenListener(idTokenListener)
                }
            }

            LaunchedEffect(Unit) {
                try {
                    restoreSessionOnStartup(
                        context = context,
                        auth = auth,
                        credentialManager = credentialManager,
                        prefsRepo = prefsRepo,
                        onRestoringChanged = { isRestoringSession = it }
                    )
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    isRestoringSession = false
                }
            }

            val rootNotifPermLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                scope.launch { prefsRepo.setNotificationPermissionPrompted() }
                if (granted) {
                    LocalNotificationHelper.ensureChannel(this@MainActivity)
                    BackgroundNotificationScheduler.ensurePeriodicSync(this@MainActivity)
                    BackgroundNotificationScheduler.scheduleCatchUpOnInternet(this@MainActivity, delaySeconds = 5L)
                }
            }

            LaunchedEffect(prefs.notificationPermissionPrompted) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !LocalNotificationHelper.hasNotificationPermission(context) &&
                    !prefs.notificationPermissionPrompted
                ) {
                    prefsRepo.setNotificationPermissionPrompted()
                    runCatching { rootNotifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                }
            }

            VyoraTheme(
                themeId = prefs.activeThemeId,
                themeMode = prefs.themeMode,
                language = prefs.language
            ) {
                val user = currentUser
                LaunchedEffect(user?.uid) {
                    if (user == null && prefs.pendingAccountSignOutUid.isNotEmpty()) {
                        prefsRepo.clearPendingAccountSignOutUid()
                    }
                }
                if (user == null) {
                    AuthScreen(
                        currentLanguage = prefs.language,
                        onToggleLanguage = {
                            val nextLang = if (prefs.language == "ar") "en" else "ar"
                            scope.launch { prefsRepo.setLanguage(nextLang) }
                        },
                        onAuthSuccess = { isRestoringSession = false },
                        hasAutoInvitePending = prefs.pendingReferralCode.isNotBlank(),
                        externalLoading = isRestoringSession,
                        loadingLabelOverride = if (isRestoringSession) vString(R.string.auth_restoring_session) else null
                    )
                } else {
                    key(user.uid) {
                        val vm: VyoraAppViewModel = viewModel(
                            key = user.uid,
                            factory = viewModelFactory {
                                initializer {
                                    val appCtx = context.applicationContext
                                    VyoraApplication.ensureFirebaseInitialized(appCtx)
                                    val dbId = appCtx.getString(R.string.firestore_database_id)
                                    val firestore = FirebaseFirestore.getInstance(dbId)
                                    val firebaseAuth = FirebaseAuth.getInstance()
                                    val agencyRepo = AgencyRepository(firestore, firebaseAuth)
                                    VyoraAppViewModel(
                                        currentUserId = user.uid,
                                        auth = firebaseAuth,
                                        userRepo = UserRepository(firestore, firebaseAuth),
                                        videoRepo = VideoRepository(firestore, firebaseAuth),
                                        chatRepo = ChatRepository(firestore, firebaseAuth),
                                        liveRepo = LiveRepository(firestore, firebaseAuth, agencyRepo),
                                        notifRepo = NotificationRepository(firestore, firebaseAuth),
                                        walletAdminRepo = WalletAdminRepository(firestore, firebaseAuth),
                                        storageRepo = StorageMediaRepository(appCtx, firebaseAuth),
                                        backendRepo = FirebaseBackendRepository(firestore, firebaseAuth),
                                        earnRepo = EarnProgramRepository(firestore, firebaseAuth),
                                        supportRepo = SupportAiRepository(firestore, firebaseAuth, appCtx),
                                        deviceIntegrityHelper = DeviceIntegrityHelper(appCtx),
                                        prefsRepo = prefsRepo,
                                        appContext = appCtx,
                                        agencyRepo = agencyRepo,
                                        paymentGatewayRepo = PaymentGatewayRepository(firebaseAuth),
                                        channelRepo = ChannelRepository(firestore, firebaseAuth)
                                    )
                                }
                            }
                        )

                        LaunchedEffect(incomingReferral) {
                            val code = incomingReferral
                            if (code.isNotBlank()) {
                                pendingInviteReferralCode.value = ""
                                vm.applyIncomingReferralCode(code)
                            }
                        }

                        LaunchedEffect(incomingWatchLink) {
                            val target = incomingWatchLink
                            if (target != null) {
                                pendingWatchDeepLink.value = null
                                vm.setPendingSharedWatchTarget(target)
                            }
                        }

                        LaunchedEffect(incomingChannelLink) {
                            val target = incomingChannelLink
                            if (target != null) {
                                pendingChannelDeepLink.value = null
                                vm.setPendingSharedChannelTarget(target)
                            }
                        }

                        LaunchedEffect(incomingChatRoomLink) {
                            val target = incomingChatRoomLink
                            if (!target.isNullOrBlank()) {
                                pendingChatRoomDeepLink.value = null
                                vm.setPendingSharedChatRoomTarget(target)
                            }
                        }

                        VyoraAuthenticatedApp(
                            viewModel = vm,
                            prefs = prefs,
                            onSyncGlobalThemeId = { globalThemeId ->
                                scope.launch { prefsRepo.setActiveThemeId(globalThemeId) }
                            },
                            onMarkNotificationPrompted = {
                                scope.launch { prefsRepo.setNotificationPermissionPrompted() }
                            },
                            pendingNotificationNav = incomingNotifNav,
                            onConsumeNotificationNav = { pendingNotificationNav.value = null },
                            pendingWalletOrderReturn = incomingWalletOrder,
                            onConsumeWalletOrderReturn = { pendingWalletOrderReturn.value = null },
                            onChangeLanguage = { lang ->
                                scope.launch {
                                    prefsRepo.setLanguage(lang)
                                    vm.updateUserPreferences(lang, prefs.themeMode)
                                }
                            },
                            onChangeTheme = { theme ->
                                scope.launch {
                                    prefsRepo.setThemeMode(theme)
                                    vm.updateUserPreferences(prefs.language, theme)
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.hasExtra("FIREBASE_APPCHECK_DEBUG_TOKEN")) {
            configureAppCheck(this, intent)
        }
        captureInviteReferralIntent(intent)
        captureNotificationIntent(intent)
        captureWalletReturnIntent(intent)
        captureWatchIntent(intent)
        captureChannelIntent(intent)
        captureChatRoomIntent(intent)
    }

    private fun captureInviteReferralIntent(intent: Intent?) {
        val code = EarnLogic.extractReferralCodeFromUri(intent?.data)
        if (code.isNotBlank()) {
            pendingInviteReferralCode.value = code
        }
    }

    private fun captureNotificationIntent(intent: Intent?) {
        val type = intent?.getStringExtra(LocalNotificationHelper.EXTRA_NOTIF_TYPE).orEmpty()
        val targetId = intent?.getStringExtra(LocalNotificationHelper.EXTRA_TARGET_ID).orEmpty()
        val actorId = intent?.getStringExtra(LocalNotificationHelper.EXTRA_ACTOR_ID).orEmpty()
        if (type.isNotBlank() || targetId.isNotBlank() || actorId.isNotBlank()) {
            pendingNotificationNav.value = PendingNotificationNav(type, targetId, actorId)
        }
    }

    private fun captureWalletReturnIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme == "vyora" && uri.host == "wallet") {
            val orderId = uri.getQueryParameter("orderId").orEmpty().trim()
            pendingWalletOrderReturn.value = orderId.ifBlank { "__wallet_topup__" }
        }
    }

    private fun captureWatchIntent(intent: Intent?) {
        val parsed = VideoShareLinkBuilder.extractWatchTargetFromUri(intent?.data?.toString())
        if (parsed != null) {
            pendingWatchDeepLink.value = parsed
        }
    }

    private fun captureChannelIntent(intent: Intent?) {
        val parsed = ChannelShareLinkBuilder.extractChannelTargetFromUri(intent?.data?.toString())
        if (parsed != null) {
            pendingChannelDeepLink.value = parsed
        }
    }

    private fun captureChatRoomIntent(intent: Intent?) {
        val parsed = com.example.util.ChatRoomShareLinkBuilder.extractRoomIdFromUri(intent?.data?.toString())
        if (!parsed.isNullOrBlank()) {
            pendingChatRoomDeepLink.value = parsed
        }
    }
}

@Composable
private fun VyoraAuthenticatedApp(
    viewModel: VyoraAppViewModel,
    prefs: AppPreferences,
    onSyncGlobalThemeId: (String) -> Unit,
    onMarkNotificationPrompted: () -> Unit,
    pendingNotificationNav: PendingNotificationNav?,
    onConsumeNotificationNav: () -> Unit,
    pendingWalletOrderReturn: String?,
    onConsumeWalletOrderReturn: () -> Unit,
    onChangeLanguage: (String) -> Unit,
    onChangeTheme: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val snackbarHostState = remember { SnackbarHostState() }
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val currentUserProfile by viewModel.currentUserProfile.collectAsStateWithLifecycle()
    val adminSettings by viewModel.adminSettings.collectAsStateWithLifecycle()
    val activeInterstitialAd by viewModel.activeInterstitialAd.collectAsStateWithLifecycle()
    val pendingAdMobInterstitial by viewModel.pendingAdMobInterstitial.collectAsStateWithLifecycle()
    val isAdMobInterstitialActive by viewModel.isAdMobInterstitialActive.collectAsStateWithLifecycle()
    val completedDownloadResult by viewModel.completedDownloadResult.collectAsStateWithLifecycle()
    val isPublishingStory by viewModel.isPublishingStory.collectAsStateWithLifecycle()
    val hasDismissedUpdatePrompt by viewModel.hasDismissedUpdatePromptThisLaunch.collectAsStateWithLifecycle()
    val pendingSharedWatchTarget by viewModel.pendingSharedWatchTarget.collectAsStateWithLifecycle()
    val pendingSharedChannelTarget by viewModel.pendingSharedChannelTarget.collectAsStateWithLifecycle()
    val pendingSharedChatRoomTarget by viewModel.pendingSharedChatRoomTarget.collectAsStateWithLifecycle()
    val loadedChannels by viewModel.channels.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val adminSettingsLoaded by viewModel.adminSettingsLoaded.collectAsStateWithLifecycle()
    val isAnyInterstitialShowing = (activeInterstitialAd != null) || isAdMobInterstitialActive
    val inAppUpdateController = remember(context) { InAppUpdateController(context) }
    val inAppUpdateState by inAppUpdateController.state.collectAsStateWithLifecycle()
    val inAppUpdateLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        inAppUpdateController.onActivityResult(result.resultCode)
    }

    LaunchedEffect(pendingSharedWatchTarget) {
        if (pendingSharedWatchTarget != null && currentRoute != VyoraRoutes.HOME) {
            navController.navigate(VyoraRoutes.HOME) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    LaunchedEffect(pendingSharedChannelTarget, loadedChannels) {
        val target = pendingSharedChannelTarget ?: return@LaunchedEffect
        if (target.openChannelsDirectory) {
            viewModel.consumePendingSharedChannelTarget()
            navController.navigate(VyoraRoutes.CHANNELS) {
                launchSingleTop = true
            }
            return@LaunchedEffect
        }
        val resolvedChannelId = viewModel.resolveDeepLinkedChannelId(target)
        if (resolvedChannelId.isNotBlank()) {
            viewModel.consumePendingSharedChannelTarget()
            navController.navigate(VyoraRoutes.channelDetail(resolvedChannelId)) {
                launchSingleTop = true
            }
        } else if (loadedChannels.isNotEmpty()) {
            viewModel.consumePendingSharedChannelTarget()
            navController.navigate(VyoraRoutes.CHANNELS) {
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(pendingSharedChatRoomTarget) {
        val targetRoomId = pendingSharedChatRoomTarget ?: return@LaunchedEffect
        kotlinx.coroutines.delay(80L)
        viewModel.consumePendingSharedChatRoomTarget()
        navController.navigate(VyoraRoutes.vyoraChat(roomId = targetRoomId)) {
            launchSingleTop = true
        }
    }

    LaunchedEffect(adminSettings.activeThemeId) {
        val remoteId = adminSettings.activeThemeId.trim().lowercase()
        if (remoteId.isNotBlank() && remoteId != prefs.activeThemeId) {
            onSyncGlobalThemeId(remoteId)
        }
    }

    var showNotifPromptDialog by remember { mutableStateOf(false) }
    var promptCheckedOnLaunch by remember { mutableStateOf(false) }
    var interestsSheetDismissedThisSession by remember { mutableStateOf(false) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        onMarkNotificationPrompted()
        if (granted) {
            showNotifPromptDialog = false
            LocalNotificationHelper.ensureChannel(context)
            BackgroundNotificationScheduler.ensurePeriodicSync(context)
            BackgroundNotificationScheduler.scheduleCatchUpOnInternet(context, delaySeconds = 5L)
        }
    }

    LaunchedEffect(Unit) {
        if (!promptCheckedOnLaunch) {
            promptCheckedOnLaunch = true
            if (!LocalNotificationHelper.areNotificationsEnabled(context) &&
                prefs.notificationPermissionPrompted
            ) {
                showNotifPromptDialog = true
            }
        }
    }

    LaunchedEffect(pendingNotificationNav) {
        val nav = pendingNotificationNav ?: return@LaunchedEffect
        val dest = com.example.media.NotificationChannelRouter.resolveDeepLinkDestination(
            rawType = nav.type,
            targetId = nav.targetId,
            actorId = nav.actorId
        )
        when (dest.routeKey) {
            "live_room" -> navController.navigate(VyoraRoutes.liveRoom(dest.targetId, isHost = false))
            "live_lobby" -> navController.navigate(VyoraRoutes.LIVE_LOBBY)
            "chat" -> navController.navigate(VyoraRoutes.chat(dest.targetId, dest.actorId))
            "messages" -> navController.navigate(VyoraRoutes.MESSAGES)
            "vyora_chat" -> navController.navigate(VyoraRoutes.vyoraChat(privatePeerId = dest.actorId))
            "watch_video" -> {
                viewModel.setPendingSharedWatchTarget(SharedVideoDeepLink(videoId = dest.targetId))
                if (currentRoute != VyoraRoutes.HOME) {
                    navController.navigate(VyoraRoutes.HOME)
                }
            }
            "user_profile" -> navController.navigate(VyoraRoutes.userProfile(dest.actorId))
            "friends" -> navController.navigate(VyoraRoutes.FRIENDS)
            "support" -> navController.navigate(VyoraRoutes.SUPPORT)
            "channel_detail" -> navController.navigate(VyoraRoutes.channelDetail(dest.targetId))
            "channels" -> navController.navigate(VyoraRoutes.CHANNELS)
            else -> navController.navigate(VyoraRoutes.NOTIFICATIONS)
        }
        onConsumeNotificationNav()
    }

    LaunchedEffect(pendingWalletOrderReturn) {
        val rawOrderId = pendingWalletOrderReturn ?: return@LaunchedEffect
        navController.navigate(VyoraRoutes.wallet(topUp = true)) {
            launchSingleTop = true
        }
        if (rawOrderId != "__wallet_topup__") {
            viewModel.refreshGatewayOrderStatus(rawOrderId, silent = false)
        }
        onConsumeWalletOrderReturn()
    }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.onAppForegroundChanged(true)
                    BackgroundNotificationScheduler.ensurePeriodicSync(context)
                    if (LocalNotificationHelper.areNotificationsEnabled(context)) {
                        showNotifPromptDialog = false
                    }
                    inAppUpdateController.resumeIfUpdateInProgress(
                        launcher = inAppUpdateLauncher,
                        isMandatory = adminSettings.appUpdateForceMandatory
                    )
                }
                Lifecycle.Event.ON_PAUSE -> viewModel.onAppForegroundChanged(false)
                Lifecycle.Event.ON_STOP -> {
                    viewModel.onAppForegroundChanged(false)
                    BackgroundNotificationScheduler.scheduleCatchUpOnInternet(context)
                }
                else -> Unit
            }
        }
        inAppUpdateController.registerListener()
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            viewModel.onAppForegroundChanged(true)
        }
        onDispose {
            viewModel.onAppForegroundChanged(false)
            inAppUpdateController.unregisterListener()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    if (showNotifPromptDialog) {
        val canPromptSystem = LocalNotificationHelper.canRequestNotificationPermissionViaSystemPrompt(
            context = context,
            alreadyPrompted = prefs.notificationPermissionPrompted
        )
        AlertDialog(
            onDismissRequest = { showNotifPromptDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.NotificationsActive,
                    contentDescription = null,
                    tint = com.example.ui.theme.VyoraTheme.tokens.secondary,
                    modifier = Modifier.size(34.dp)
                )
            },
            title = { Text(vString(R.string.notif_permission_title)) },
            text = {
                Text(
                    text = if (canPromptSystem) {
                        vString(R.string.notif_permission_body)
                    } else {
                        vString(R.string.notif_permission_settings_body)
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        LocalNotificationHelper.requestNotificationPermissionOrOpenSettings(
                            context = context,
                            alreadyPrompted = prefs.notificationPermissionPrompted,
                            launchSystemRequest = {
                                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        )
                        if (!canPromptSystem) {
                            showNotifPromptDialog = false
                        }
                    },
                    modifier = Modifier.testTag("notif_permission_allow_btn")
                ) {
                    Text(
                        if (canPromptSystem) {
                            vString(R.string.notif_permission_allow)
                        } else {
                            vString(R.string.notif_permission_open_settings)
                        }
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showNotifPromptDialog = false },
                    modifier = Modifier.testTag("notif_permission_later_btn")
                ) {
                    Text(vString(R.string.notif_permission_later))
                }
            }
        )
    }

    val shouldShowInterestsOnboarding = !showNotifPromptDialog &&
        !interestsSheetDismissedThisSession &&
        currentUserProfile != null &&
        currentUserProfile!!.interests.isEmpty() &&
        viewModel.currentUserId !in prefs.interestsPromptedUids

    if (shouldShowInterestsOnboarding) {
        InterestsPickerBottomSheet(
            initialSelection = currentUserProfile?.interests.orEmpty(),
            isOnboarding = true,
            onSave = { selected ->
                interestsSheetDismissedThisSession = true
                viewModel.updateInterests(selected)
            },
            onDismiss = {
                interestsSheetDismissedThisSession = true
                viewModel.dismissInterestsOnboarding()
            }
        )
    }

    LaunchedEffect(pendingAdMobInterstitial, currentRoute) {
        if (!pendingAdMobInterstitial) return@LaunchedEffect
        val isFeedBrowseRoute = currentRoute == VyoraRoutes.HOME ||
            currentRoute == VyoraRoutes.FRIENDS ||
            currentRoute == VyoraRoutes.DISCOVER
        val activity = context as? Activity
        if (!isFeedBrowseRoute || activity == null) {
            viewModel.onAdMobInterstitialFinished(wasShown = false, allowSponsoredFallback = false)
            return@LaunchedEffect
        }
        AdMobManager.showInterstitialIfReady(
            activity = activity,
            onAdOpened = { viewModel.setAdMobInterstitialShowing(true) },
            onAdDismissed = { viewModel.onAdMobInterstitialFinished(wasShown = true) },
            onNotReady = { viewModel.onAdMobInterstitialFinished(wasShown = false, allowSponsoredFallback = true) }
        )
    }

    activeInterstitialAd?.let { interstitial ->
        InterstitialAdDialog(
            ad = interstitial,
            onImpression = { viewModel.recordAdImpression(it) },
            onAdClick = { viewModel.recordAdClick(it.id) },
            onDismiss = { viewModel.dismissInterstitialAd() }
        )
    }

    completedDownloadResult?.let { downloaded ->
        PostDownloadShareSheet(
            result = downloaded,
            isPublishingStory = isPublishingStory,
            onShareToVyoraStory = {
                viewModel.publishStoryFromVideo(context, downloaded.sourceVideo) { ok ->
                    if (ok) {
                        viewModel.recordShare(downloaded.sourceVideo)
                        viewModel.consumeCompletedDownload()
                    }
                }
            },
            onShareWhatsApp = {
                viewModel.recordShare(downloaded.sourceVideo)
                shareMp4ViaWhatsApp(context, downloaded) { msg ->
                    viewModel.showToast(msg)
                }
            },
            onShareFacebookStory = {
                viewModel.recordShare(downloaded.sourceVideo)
                shareMp4ToFacebookStory(context, downloaded) { msg ->
                    viewModel.showToast(msg)
                }
            },
            onShareMoreApps = {
                viewModel.recordShare(downloaded.sourceVideo)
                shareMp4ViaSystemChooser(context, downloaded)
            },
            onOpenSavedVideo = {
                openSavedVideoInGallery(context, downloaded)
            },
            onStartDuet = {
                viewModel.consumeCompletedDownload()
                viewModel.startDuetForVideo(downloaded.sourceVideo)
                navController.navigate(VyoraRoutes.CREATE)
            },
            onDismiss = { viewModel.consumeCompletedDownload() }
        )
    }

    val topLevelRoutes = setOf(
        VyoraRoutes.HOME,
        VyoraRoutes.FRIENDS,
        VyoraRoutes.MESSAGES,
        VyoraRoutes.PROFILE
    )
    val showBottomBar = currentRoute in topLevelRoutes
    val isDarkFeedBar = currentRoute == VyoraRoutes.HOME || currentRoute == VyoraRoutes.FRIENDS

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                VyoraBottomNavBar(
                    currentRoute = currentRoute,
                    isOverlayDark = isDarkFeedBar,
                    onSelectTab = { route ->
                        navController.navigate(route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onCreateClick = {
                        navController.navigate(VyoraRoutes.CREATE)
                    }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            NavHost(
                navController = navController,
                startDestination = VyoraRoutes.HOME,
                enterTransition = { fadeIn(tween(220)) },
                exitTransition = { fadeOut(tween(180)) },
                popEnterTransition = { fadeIn(tween(220)) },
                popExitTransition = { fadeOut(tween(180)) }
            ) {
                composable(VyoraRoutes.HOME) {
                    HomeFeedScreen(
                        viewModel = viewModel,
                        isScreenActive = (currentRoute == VyoraRoutes.HOME) && !isAnyInterstitialShowing,
                        onOpenSearch = { navController.navigate(VyoraRoutes.DISCOVER) },
                        onOpenNotifications = { navController.navigate(VyoraRoutes.NOTIFICATIONS) },
                        onOpenLiveLobby = { navController.navigate(VyoraRoutes.LIVE_LOBBY) },
                        onOpenLiveStream = { streamId -> navController.navigate(VyoraRoutes.liveRoom(streamId, false)) },
                        onOpenUserProfile = { uid -> navController.navigate(VyoraRoutes.userProfile(uid)) },
                        onOpenSoundDetail = { id, title, vidId -> navController.navigate(VyoraRoutes.sound(id, title, vidId)) },
                        onOpenCreate = { navController.navigate(VyoraRoutes.CREATE) },
                        onOpenWallet = { navController.navigate(VyoraRoutes.wallet()) }
                    )
                }

                composable(VyoraRoutes.FRIENDS) {
                    FriendsScreen(
                        viewModel = viewModel,
                        isScreenActive = (currentRoute == VyoraRoutes.FRIENDS) && !isAnyInterstitialShowing,
                        onOpenUserProfile = { uid -> navController.navigate(VyoraRoutes.userProfile(uid)) },
                        onOpenChat = { convId, peerId -> navController.navigate(VyoraRoutes.chat(convId, peerId)) },
                        onOpenSoundDetail = { id, title, vidId -> navController.navigate(VyoraRoutes.sound(id, title, vidId)) },
                        onOpenCreate = { navController.navigate(VyoraRoutes.CREATE) }
                    )
                }

                composable(VyoraRoutes.MESSAGES) {
                    ConversationsListScreen(
                        viewModel = viewModel,
                        onOpenChat = { convId, peerId -> navController.navigate(VyoraRoutes.chat(convId, peerId)) },
                        onOpenVyoraChat = { roomId -> navController.navigate(VyoraRoutes.vyoraChat(roomId)) }
                    )
                }

                composable(VyoraRoutes.PROFILE) {
                    ProfileScreen(
                        targetUserId = viewModel.currentUserId,
                        viewModel = viewModel,
                        currentLanguage = prefs.language,
                        currentThemeMode = prefs.themeMode,
                        onChangeLanguage = onChangeLanguage,
                        onChangeTheme = onChangeTheme,
                        onOpenWallet = { navController.navigate(VyoraRoutes.wallet()) },
                        onOpenWalletVerify = { navController.navigate(VyoraRoutes.wallet(verify = true)) },
                        onOpenAdmin = { navController.navigate(VyoraRoutes.ADMIN) },
                        onOpenNotifications = { navController.navigate(VyoraRoutes.NOTIFICATIONS) },
                        onOpenChat = { convId, peerId -> navController.navigate(VyoraRoutes.chat(convId, peerId)) },
                        onOpenEarnWithUs = { navController.navigate(VyoraRoutes.EARN_WITH_US) },
                        onOpenUserProfile = { uid -> navController.navigate(VyoraRoutes.userProfile(uid)) },
                        onOpenSupport = { navController.navigate(VyoraRoutes.SUPPORT) },
                        onOpenCreateAd = { navController.navigate(VyoraRoutes.CREATE_AD) },
                        onOpenAgencies = { navController.navigate(VyoraRoutes.AGENCY_DASHBOARD) },
                        onOpenSoundDetail = { id, title, vidId -> navController.navigate(VyoraRoutes.sound(id, title, vidId)) },
                        onOpenCreate = { navController.navigate(VyoraRoutes.CREATE) }
                    )
                }

                composable(VyoraRoutes.CREATE) {
                    CreateStudioScreen(
                        viewModel = viewModel,
                        onClose = { navController.popBackStack() },
                        onGoLive = {
                            navController.popBackStack()
                            navController.navigate(VyoraRoutes.LIVE_LOBBY)
                        }
                    )
                }

                composable(VyoraRoutes.DISCOVER) {
                    DiscoverSearchScreen(
                        viewModel = viewModel,
                        isInterstitialShowing = isAnyInterstitialShowing,
                        onBack = { navController.popBackStack() },
                        onOpenUserProfile = { uid -> navController.navigate(VyoraRoutes.userProfile(uid)) },
                        onOpenSoundDetail = { id, title, vidId -> navController.navigate(VyoraRoutes.sound(id, title, vidId)) },
                        onOpenCreate = { navController.navigate(VyoraRoutes.CREATE) }
                    )
                }

                composable(VyoraRoutes.NOTIFICATIONS) {
                    NotificationsScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenUserProfile = { uid -> navController.navigate(VyoraRoutes.userProfile(uid)) },
                        onOpenLiveStream = { streamId ->
                            navController.navigate(VyoraRoutes.liveRoom(streamId, isHost = false))
                        },
                        onOpenChat = { convId, peerId ->
                            navController.navigate(VyoraRoutes.chat(convId, peerId))
                        },
                        onOpenChannel = { chId ->
                            navController.navigate(VyoraRoutes.channelDetail(chId))
                        }
                    )
                }

                composable(
                    route = VyoraRoutes.WALLET,
                    arguments = listOf(
                        navArgument("topUp") {
                            type = NavType.BoolType
                            defaultValue = false
                        },
                        navArgument("verify") {
                            type = NavType.BoolType
                            defaultValue = false
                        }
                    )
                ) { entry ->
                    val openTopUp = entry.arguments?.getBoolean("topUp") ?: false
                    val openVerify = entry.arguments?.getBoolean("verify") ?: false
                    WalletScreen(
                        viewModel = viewModel,
                        openTopUpInitially = openTopUp,
                        openVerifyInitially = openVerify,
                        onBack = { navController.popBackStack() },
                        onOpenEarnWithUs = { navController.navigate(VyoraRoutes.EARN_WITH_US) },
                        onOpenChannelDetail = { chId ->
                            navController.navigate(VyoraRoutes.channelDetail(chId)) {
                                popUpTo(VyoraRoutes.WALLET) { inclusive = true }
                            }
                        }
                    )
                }

                composable(VyoraRoutes.EARN_WITH_US) {
                    EarnWithUsScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(VyoraRoutes.ADMIN) {
                    AdminDashboardScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenUserProfile = { uid -> navController.navigate(VyoraRoutes.userProfile(uid)) }
                    )
                }

                composable(VyoraRoutes.SUPPORT) {
                    SupportScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(VyoraRoutes.CREATE_AD) {
                    CreateAdScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onNavigateToWalletTopUp = {
                            navController.popBackStack()
                            navController.navigate(VyoraRoutes.wallet(topUp = true))
                        }
                    )
                }

                composable(VyoraRoutes.AGENCY_DASHBOARD) {
                    AgencyDashboardScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(VyoraRoutes.LIVE_LOBBY) {
                    LiveLobbyScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenAgencies = { navController.navigate(VyoraRoutes.AGENCY_DASHBOARD) },
                        onOpenChannels = { navController.navigate(VyoraRoutes.CHANNELS) },
                        onEnterStream = { streamId, isHost ->
                            navController.navigate(VyoraRoutes.liveRoom(streamId, isHost))
                        }
                    )
                }

                composable(VyoraRoutes.CHANNELS) {
                    VyoraChannelsScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenChannelDetail = { chId -> navController.navigate(VyoraRoutes.channelDetail(chId)) },
                        onOpenBuyChannel = { navController.navigate(VyoraRoutes.BUY_CHANNEL) },
                        onOpenOwnerDashboard = { chId -> navController.navigate(VyoraRoutes.channelOwnerDashboard(chId)) }
                    )
                }

                composable(
                    route = VyoraRoutes.CHANNEL_DETAIL,
                    arguments = listOf(navArgument("channelId") { type = NavType.StringType })
                ) { entry ->
                    val channelId = Uri.decode(entry.arguments?.getString("channelId").orEmpty())
                    ChannelDetailScreen(
                        channelId = channelId,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onEnterLiveStream = { streamId, isHost ->
                            navController.navigate(VyoraRoutes.liveRoom(streamId, isHost))
                        },
                        onNavigateToWalletTopUp = {
                            navController.navigate(VyoraRoutes.wallet(topUp = true))
                        },
                        onOpenOwnerDashboard = { chId ->
                            navController.navigate(VyoraRoutes.channelOwnerDashboard(chId))
                        }
                    )
                }

                composable(
                    route = VyoraRoutes.CHANNEL_OWNER_DASHBOARD,
                    arguments = listOf(navArgument("channelId") { type = NavType.StringType })
                ) { entry ->
                    val channelId = Uri.decode(entry.arguments?.getString("channelId").orEmpty())
                    ChannelOwnerDashboardScreen(
                        channelId = channelId,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onEnterLiveStream = { streamId, isHost ->
                            navController.navigate(VyoraRoutes.liveRoom(streamId, isHost))
                        }
                    )
                }

                composable(VyoraRoutes.BUY_CHANNEL) {
                    BuyChannelScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onProceedToPaymentMethods = {
                            navController.popBackStack()
                            navController.navigate(VyoraRoutes.wallet(topUp = true))
                        }
                    )
                }

                composable(
                    route = VyoraRoutes.LIVE_ROOM,
                    arguments = listOf(
                        navArgument("streamId") { type = NavType.StringType },
                        navArgument("isHost") { type = NavType.BoolType }
                    )
                ) { entry ->
                    val streamId = Uri.decode(entry.arguments?.getString("streamId").orEmpty())
                    val isHost = entry.arguments?.getBoolean("isHost") ?: false
                    LiveRoomScreen(
                        streamId = streamId,
                        isHost = isHost,
                        viewModel = viewModel,
                        onExit = { navController.popBackStack() },
                        onNavigateToWalletTopUp = {
                            navController.popBackStack()
                            navController.navigate(VyoraRoutes.wallet(topUp = true))
                        }
                    )
                }

                composable(
                    route = VyoraRoutes.CHAT,
                    arguments = listOf(
                        navArgument("convId") { type = NavType.StringType },
                        navArgument("peerId") { type = NavType.StringType }
                    )
                ) { entry ->
                    val convId = Uri.decode(entry.arguments?.getString("convId").orEmpty())
                    val peerId = Uri.decode(entry.arguments?.getString("peerId").orEmpty())
                    ChatRoomScreen(
                        conversationId = convId,
                        peerId = peerId,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = VyoraRoutes.VYORA_CHAT,
                    arguments = listOf(
                        navArgument("roomId") {
                            type = NavType.StringType
                            defaultValue = "room_global"
                        },
                        navArgument("privatePeerId") {
                            type = NavType.StringType
                            defaultValue = ""
                        }
                    )
                ) { entry ->
                    val roomId = Uri.decode(entry.arguments?.getString("roomId").orEmpty())
                        .ifBlank { "room_global" }
                    val privatePeerId = Uri.decode(entry.arguments?.getString("privatePeerId").orEmpty())
                    VyoraChatHubScreen(
                        viewModel = viewModel,
                        initialRoomId = roomId,
                        initialPrivatePeerId = privatePeerId,
                        onBack = { navController.popBackStack() },
                        onOpenUserProfile = { uid ->
                            navController.navigate(VyoraRoutes.userProfile(uid))
                        }
                    )
                }

                composable(
                    route = VyoraRoutes.USER_PROFILE,
                    arguments = listOf(navArgument("userId") { type = NavType.StringType })
                ) { entry ->
                    val uid = Uri.decode(entry.arguments?.getString("userId").orEmpty())
                    ProfileScreen(
                        targetUserId = uid,
                        viewModel = viewModel,
                        currentLanguage = prefs.language,
                        currentThemeMode = prefs.themeMode,
                        onChangeLanguage = onChangeLanguage,
                        onChangeTheme = onChangeTheme,
                        onOpenWallet = { navController.navigate(VyoraRoutes.wallet()) },
                        onOpenWalletVerify = { navController.navigate(VyoraRoutes.wallet(verify = true)) },
                        onOpenAdmin = { navController.navigate(VyoraRoutes.ADMIN) },
                        onOpenNotifications = { navController.navigate(VyoraRoutes.NOTIFICATIONS) },
                        onOpenChat = { convId, peerId -> navController.navigate(VyoraRoutes.chat(convId, peerId)) },
                        onOpenUserProfile = { uid -> navController.navigate(VyoraRoutes.userProfile(uid)) },
                        onOpenSupport = { navController.navigate(VyoraRoutes.SUPPORT) },
                        onOpenCreateAd = { navController.navigate(VyoraRoutes.CREATE_AD) },
                        onOpenSoundDetail = { id, title, vidId -> navController.navigate(VyoraRoutes.sound(id, title, vidId)) },
                        onOpenCreate = { navController.navigate(VyoraRoutes.CREATE) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = VyoraRoutes.SOUND,
                    arguments = listOf(
                        navArgument("soundId") {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                        navArgument("soundTitle") {
                            type = NavType.StringType
                            defaultValue = "Original Sound"
                        },
                        navArgument("sourceVideoId") {
                            type = NavType.StringType
                            defaultValue = ""
                        }
                    )
                ) { entry ->
                    val soundId = Uri.decode(entry.arguments?.getString("soundId").orEmpty())
                    val soundTitle = Uri.decode(entry.arguments?.getString("soundTitle").orEmpty())
                        .ifBlank { vString(R.string.studio_original_sound) }
                    val sourceVideoId = Uri.decode(entry.arguments?.getString("sourceVideoId").orEmpty())
                    SoundDetailScreen(
                        soundId = soundId,
                        soundTitle = soundTitle,
                        sourceVideoId = sourceVideoId,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onUseSound = { navController.navigate(VyoraRoutes.CREATE) },
                        onOpenUserProfile = { uid -> navController.navigate(VyoraRoutes.userProfile(uid)) }
                    )
                }
            }
        }

        val packageInfoSnapshot = remember(context) {
            runCatching {
                val pInfo = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    context.packageManager.getPackageInfo(
                        context.packageName,
                        android.content.pm.PackageManager.PackageInfoFlags.of(0)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageInfo(context.packageName, 0)
                }
                val ver = pInfo.versionName?.takeIf { it.isNotBlank() } ?: com.example.BuildConfig.VERSION_NAME
                ver to pInfo.lastUpdateTime
            }.getOrDefault(com.example.BuildConfig.VERSION_NAME to 0L)
        }
        val installedAppVersion = packageInfoSnapshot.first
        val installedPackageUpdateTimeMs = packageInfoSnapshot.second

        LaunchedEffect(installedPackageUpdateTimeMs) {
            viewModel.syncInstalledApkDownloadState(installedPackageUpdateTimeMs)
        }

        val currentDeviceDownloadUrl by viewModel.currentDeviceDownloadUrl.collectAsStateWithLifecycle()
        val appVersionCheckResult by viewModel.appVersionCheckResult.collectAsStateWithLifecycle()

        LaunchedEffect(isAdmin, adminSettingsLoaded, installedAppVersion) {
            if (isAdmin && adminSettingsLoaded) {
                viewModel.syncAdminInstalledVersionIfNewer(installedAppVersion)
            }
        }

        LaunchedEffect(
            currentDeviceDownloadUrl,
            installedAppVersion,
            adminSettings.resolvedAppUpdateWorkerBaseUrl(),
            adminSettings.appUpdateForceMandatory,
            adminSettings.appUpdatePromptEnabled,
            adminSettings.apkDownloadUrl,
            adminSettings.appLatestVersion,
            adminSettings.appMinSupportedVersion,
            adminSettings.appUpdateMessage,
            adminSettings.appUpdateUpdatedAtMs
        ) {
            viewModel.checkAppVersionViaApi(
                currentDownloadUrl = currentDeviceDownloadUrl,
                installedVersion = installedAppVersion
            )
        }

        val showUpdateOverlay = if (appVersionCheckResult != null) {
            appVersionCheckResult!!.shouldShowToUser(hasDismissedUpdatePrompt, installedAppVersion)
        } else {
            adminSettings.shouldPromptAppUpdate(hasDismissedUpdatePrompt, currentDeviceDownloadUrl, installedAppVersion)
        }

        if (showUpdateOverlay || inAppUpdateState.isDownloadedReadyToInstall) {
            val isMandatoryNow = appVersionCheckResult?.isActuallyMandatory(installedAppVersion)
                ?: adminSettings.isMandatoryUpdate(installedAppVersion)
            AppUpdateFullScreenOverlay(
                settings = adminSettings,
                installedVersion = installedAppVersion,
                apiResult = appVersionCheckResult,
                isCheckingInternalUpdate = inAppUpdateState.isCheckingPlayStore,
                inAppDownloadProgress = inAppUpdateState.downloadProgressPercent,
                isInAppUpdateDownloaded = inAppUpdateState.isDownloadedReadyToInstall,
                onRestartToApplyUpdate = {
                    inAppUpdateController.completeFlexibleUpdate()
                },
                onUpdateNow = {
                    val targetUrl = appVersionCheckResult?.resolvedDownloadUrl() ?: adminSettings.resolvedApkDownloadUrl()
                    inAppUpdateController.startInternalUpdate(
                        launcher = inAppUpdateLauncher,
                        isMandatory = isMandatoryNow,
                        onFallbackExternalUpdate = {
                            viewModel.recordPendingApkUpdateDownload(targetUrl)
                            val opened = EarnLogic.openExternalUrl(context, targetUrl)
                            if (!opened) {
                                viewModel.showToast(context.getString(R.string.admin_apk_url_invalid))
                            }
                        }
                    )
                },
                onSkip = { viewModel.dismissAppUpdateOverlayThisLaunch() }
            )
        }
    }
}

@Composable
private fun VyoraBottomNavBar(
    currentRoute: String?,
    isOverlayDark: Boolean,
    onSelectTab: (String) -> Unit,
    onCreateClick: () -> Unit
) {
    val tokens = com.example.ui.theme.VyoraTheme.tokens
    val containerColor = if (isOverlayDark) tokens.overlayBarBg else MaterialTheme.colorScheme.surface
    val activeColor = if (isOverlayDark) tokens.secondary else MaterialTheme.colorScheme.primary
    val inactiveColor = if (isOverlayDark) Color.White.copy(alpha = 0.68f) else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        color = containerColor,
        tonalElevation = if (isOverlayDark) 0.dp else 4.dp,
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(64.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            VyoraNavTabItem(
                iconKind = VyoraThemeIconKind.HOME,
                label = vString(R.string.nav_home),
                selected = currentRoute == VyoraRoutes.HOME,
                activeColor = activeColor,
                inactiveColor = inactiveColor,
                testTag = "nav_home_tab",
                onClick = { onSelectTab(VyoraRoutes.HOME) },
                modifier = Modifier.weight(1f)
            )
            VyoraNavTabItem(
                iconKind = VyoraThemeIconKind.FRIENDS,
                label = vString(R.string.nav_friends),
                selected = currentRoute == VyoraRoutes.FRIENDS,
                activeColor = activeColor,
                inactiveColor = inactiveColor,
                testTag = "nav_friends_tab",
                onClick = { onSelectTab(VyoraRoutes.FRIENDS) },
                modifier = Modifier.weight(1f)
            )

            Box(
                modifier = Modifier
                    .padding(horizontal = 6.dp)
                    .size(width = 52.dp, height = 38.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.horizontalGradient(tokens.accentGradient)
                    )
                    .clickable { onCreateClick() }
                    .testTag("nav_create_button"),
                contentAlignment = Alignment.Center
            ) {
                VyoraThemeIcon(
                    kind = VyoraThemeIconKind.CREATE_ADD,
                    contentDescription = vString(R.string.nav_create),
                    size = 26.dp,
                    isSelected = true,
                    tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) Color.White else null
                )
            }

            VyoraNavTabItem(
                iconKind = VyoraThemeIconKind.MESSAGES,
                label = vString(R.string.nav_messages),
                selected = currentRoute == VyoraRoutes.MESSAGES,
                activeColor = activeColor,
                inactiveColor = inactiveColor,
                testTag = "nav_messages_tab",
                onClick = { onSelectTab(VyoraRoutes.MESSAGES) },
                modifier = Modifier.weight(1f)
            )
            VyoraNavTabItem(
                iconKind = VyoraThemeIconKind.PROFILE,
                label = vString(R.string.nav_profile),
                selected = currentRoute == VyoraRoutes.PROFILE,
                activeColor = activeColor,
                inactiveColor = inactiveColor,
                testTag = "nav_profile_tab",
                onClick = { onSelectTab(VyoraRoutes.PROFILE) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun VyoraNavTabItem(
    iconKind: VyoraThemeIconKind,
    label: String,
    selected: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = com.example.ui.theme.VyoraTheme.tokens
    val tint = if (selected) activeColor else inactiveColor
    Column(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        VyoraThemeIcon(
            kind = iconKind,
            contentDescription = label,
            size = 24.dp,
            isSelected = selected,
            tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) tint else null
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
