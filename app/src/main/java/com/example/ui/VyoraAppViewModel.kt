package com.example.ui

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.local.VideoDraft
import com.example.data.local.VideoDraftStore
import com.example.data.model.AdCampaign
import com.example.data.model.AdFrequencyScheduler
import com.example.data.model.AdminAccessState
import com.example.data.model.AdminRole
import com.example.data.model.AdminSettings
import com.example.data.model.AppVersionCheckResponse
import com.example.data.model.Agency
import com.example.data.model.AgencyCalculator
import com.example.data.model.AgencyJoinRequest
import com.example.data.model.AgencyLedgerEntry
import com.example.data.model.AgencyMember
import com.example.data.model.AgencyPayoutRequest
import com.example.data.model.AppNotification
import com.example.data.model.AppRevenueEntry
import com.example.data.model.ChannelAd
import com.example.data.model.ChannelAdMediaType
import com.example.data.model.ChannelContentDraft
import com.example.data.model.ChannelGift
import com.example.data.model.ChannelLedgerEntry
import com.example.data.model.ChannelMovie
import com.example.data.model.ChannelMovieSourceType
import com.example.data.model.ChannelNewsItem
import com.example.data.model.ChannelPackage
import com.example.data.model.ChannelPayoutRequest
import com.example.data.model.ChannelProducer
import com.example.data.model.ChannelProgram
import com.example.data.model.ChannelProtectedStreamConfig
import com.example.data.model.ChannelRevenueCalculator
import com.example.data.model.ChannelSubscription
import com.example.data.model.ChatMessage
import com.example.data.model.CloudFileClassification
import com.example.data.model.CloudMediaAsset
import com.example.data.model.CloudStoragePool
import com.example.data.model.CommentReactionType
import com.example.data.model.Conversation
import com.example.data.model.EarnAdminOverview
import com.example.data.model.EarnDashboardState
import com.example.data.model.EarnProgramConfig
import com.example.data.model.FollowEdge
import com.example.data.model.FollowRequest
import com.example.data.model.FriendEdge
import com.example.data.model.FriendRequest
import com.example.data.model.GiftCatalogEntry
import com.example.data.model.BattleTapBatcher
import com.example.data.model.HashtagItem
import com.example.data.model.LiveBattle
import com.example.data.model.LiveBattleInvite
import com.example.data.model.LiveComment
import com.example.data.model.LiveGift
import com.example.data.model.LiveGiftCatalog
import com.example.data.model.LiveGiftItem
import com.example.data.model.LiveStream
import com.example.data.model.ModerationReport
import com.example.data.model.PendingChannelPurchaseDraft
import com.example.data.model.QuranRadioDefaults
import com.example.data.model.BackupRemoteFileItem
import com.example.data.model.BackupStorageHealthSnapshot
import com.example.data.model.SoundTrack
import com.example.data.model.StorageCleanupLog
import com.example.data.model.StorageGovernancePolicy
import com.example.data.model.StorageHealthSummary
import com.example.data.model.StorageOperationLog
import com.example.data.model.SupportFaqEntry
import com.example.data.model.SupportMessage
import com.example.data.model.SupportTicket
import com.example.data.model.TopUpRequest
import com.example.data.model.TrendingSong
import com.example.data.model.UserProfile
import com.example.data.model.UserStory
import com.example.data.model.VideoComment
import com.example.data.model.VideoPost
import com.example.data.model.VyoraChatPresence
import com.example.data.model.VyoraChatReport
import com.example.data.model.VyoraChatRoomDoc
import com.example.data.model.VyoraChatUserProfile
import com.example.data.model.VyoraPrivateChat
import com.example.data.model.VyoraPrivateMessage
import com.example.data.model.VyoraPublicRoomMessage
import com.example.data.model.VyoraRankConfig
import com.example.data.model.VyoraRankDefaults
import com.example.data.model.VyoraChannel
import com.example.data.model.VyoraNewsDefaults
import com.example.data.model.Wallet
import com.example.data.model.WalletTransaction
import com.example.data.model.WithdrawalRequest
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.remote.AgoraLiveSession
import com.example.data.remote.EarnProgramRepository
import com.example.data.remote.FirebaseBackendRepository
import com.example.data.remote.FirebaseCloudSummary
import com.example.data.remote.GatewayConfigStatus
import com.example.data.remote.FreeCinemaCatalogService
import com.example.data.remote.GatewayOrderStatus
import com.example.data.remote.LicensedMovieItem
import com.example.data.remote.PaymentGatewayRepository
import com.example.data.remote.R2QuotaSummary
import com.example.data.remote.StorageMediaRepository
import com.example.data.remote.StorageOperationEvent
import com.example.util.SharedVideoDeepLink
import com.example.data.remote.SupportAiRepository
import com.example.data.remote.SupportLibraryDefaults
import com.example.data.remote.UploadStatus
import com.example.data.remote.WhatsappPrivacyHelper
import com.example.data.repository.AccountPermanentlyDeletedException
import com.example.data.repository.AgencyRepository
import com.example.data.repository.AppVersionRepository
import com.example.data.repository.ChannelRepository
import com.example.data.repository.ChatRepository
import com.example.data.repository.InsufficientWalletBalanceException
import com.example.data.repository.LivePeerSignaling
import com.example.data.repository.LiveRepository
import com.example.data.repository.NotificationRepository
import com.example.data.repository.SmartCloudStorageRepository
import com.example.data.repository.UserRepository
import com.example.data.repository.VideoRepository
import com.example.data.repository.WalletAdminRepository
import com.example.earn.EarnLogic
import com.example.live.IceCandidatePayload
import com.example.media.ChannelMontageRenderer
import com.example.media.CloudAudioRepository
import com.example.media.CloudSongCategory
import com.example.media.DownloadedVideoResult
import com.example.media.DuetGuestTimelineEvent
import com.example.media.DuetLayoutMode
import com.example.media.DuetVideoCompositor
import com.example.media.FaceFilterPreset
import com.example.media.LocalNotificationHelper
import com.example.media.MontageCredits
import com.example.media.MontageRenderResult
import com.example.media.MontageSceneInput
import com.example.media.MontageStyleTemplate
import com.example.media.NotificationSoundToggles
import com.example.media.PhotoSlideshowMaker
import com.example.media.SlideshowTransition
import com.example.media.VideoAudioMixer
import com.example.media.VideoCompressionReport
import com.example.media.VideoSegmentClip
import com.example.media.VideoSegmentEditor
import com.example.media.VideoSegmentMath
import com.example.media.VideoWatermarkDownloader
import com.example.media.VyoraAudioExtractor
import com.example.media.VyoraChatSoundPlayer
import com.example.media.VyoraVideoCompressor
import com.example.security.DeviceIntegrityHelper
import com.example.security.DeviceIntegrityInfo
import com.example.ui.feed.WatchWheelLogic
import com.example.ui.feed.WatchWheelUiState
import com.example.util.StorageCredentialCipher
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.messaging.FirebaseMessaging
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface LedgerSyncState {
    data object Checking : LedgerSyncState
    data class Synced(val summary: FirebaseCloudSummary) : LedgerSyncState
    data class Error(val message: String) : LedgerSyncState
}

data class StudioEditorUiState(
    val selectedVideoUri: Uri? = null,
    val selectedCoverUri: Uri? = null,
    val selectedSlideshowPhotos: List<Uri> = emptyList(),
    val selectedSound: SoundTrack? = null,
    val selectedFilter: FaceFilterPreset = FaceFilterPreset.NONE,
    val beautyIntensity: Float = 0.72f,
    val durationSec: Long = 5L,
    val caption: String = "",
    val originalVolume: Float = 1.0f,
    val musicVolume: Float = 0.85f,
    val editingDraftId: String? = null,
    val slideshowTransition: SlideshowTransition = SlideshowTransition.CROSSFADE,
    val secondsPerPhoto: Float = 2.5f,
    val slideshowMusicVolume: Float = 0.90f,
    val isRenderingSlideshow: Boolean = false,
    val slideshowRenderProgress: Int = 0,
    val slideshowRenderError: String? = null,
    val videoDurationMs: Long = 0L,
    val videoSegments: List<VideoSegmentClip> = emptyList(),
    val isExportingSegments: Boolean = false,
    val segmentExportProgress: Int = 0,
    val duetSourceVideo: VideoPost? = null,
    val duetLayoutMode: DuetLayoutMode = DuetLayoutMode.SIDE_BY_SIDE,
    val duetRawRecordedUri: Uri? = null,
    val duetGuestTimeline: List<DuetGuestTimelineEvent> = emptyList(),
    val duetComposedUri: Uri? = null,
    val duetComposedLayout: DuetLayoutMode? = null,
    val isComposingDuet: Boolean = false,
    val duetComposeProgress: Int = 0,
    val duetComposeError: String? = null,
    val isDraftPreComposed: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class VyoraAppViewModel(
    val currentUserId: String,
    private val auth: FirebaseAuth,
    private val userRepo: UserRepository,
    private val videoRepo: VideoRepository,
    private val chatRepo: ChatRepository,
    private val liveRepo: LiveRepository,
    private val notifRepo: NotificationRepository,
    private val walletAdminRepo: WalletAdminRepository,
    private val storageRepo: StorageMediaRepository,
    private val backendRepo: FirebaseBackendRepository,
    private val earnRepo: EarnProgramRepository,
    private val supportRepo: SupportAiRepository? = null,
    private val deviceIntegrityHelper: DeviceIntegrityHelper? = null,
    private val prefsRepo: AppPreferencesRepository? = null,
    private val appContext: Context? = null,
    private val agencyRepo: AgencyRepository? = null,
    private val paymentGatewayRepo: PaymentGatewayRepository? = null,
    private val channelRepo: ChannelRepository? = null,
    private val appVersionRepo: AppVersionRepository = AppVersionRepository()
) : ViewModel() {

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _adminAccess = MutableStateFlow(AdminAccessState())
    val adminAccess: StateFlow<AdminAccessState> = _adminAccess.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _uploadState = MutableStateFlow<UploadStatus?>(null)
    val uploadState: StateFlow<UploadStatus?> = _uploadState.asStateFlow()

    private val _ledgerSyncState = MutableStateFlow<LedgerSyncState>(LedgerSyncState.Checking)
    val ledgerSyncState: StateFlow<LedgerSyncState> = _ledgerSyncState.asStateFlow()

    private val _isUpdatingAvatar = MutableStateFlow(false)
    val isUpdatingAvatar: StateFlow<Boolean> = _isUpdatingAvatar.asStateFlow()

    private val _isAccountActionBusy = MutableStateFlow(false)
    val isAccountActionBusy: StateFlow<Boolean> = _isAccountActionBusy.asStateFlow()

    private val _earnDashboard = MutableStateFlow<EarnDashboardState?>(null)
    val earnDashboard: StateFlow<EarnDashboardState?> = _earnDashboard.asStateFlow()

    private val _earnAdminOverview = MutableStateFlow<EarnAdminOverview?>(null)
    val earnAdminOverview: StateFlow<EarnAdminOverview?> = _earnAdminOverview.asStateFlow()

    private val _isDemoSeedBusy = MutableStateFlow(false)
    val isDemoSeedBusy: StateFlow<Boolean> = _isDemoSeedBusy.asStateFlow()

    private val _lastDemoSeedSummary = MutableStateFlow<String?>(null)
    val lastDemoSeedSummary: StateFlow<String?> = _lastDemoSeedSummary.asStateFlow()

    private val _isEarnBusy = MutableStateFlow(false)
    val isEarnBusy: StateFlow<Boolean> = _isEarnBusy.asStateFlow()

    private val _watchWheelState = MutableStateFlow(WatchWheelUiState())
    val watchWheelState: StateFlow<WatchWheelUiState> = _watchWheelState.asStateFlow()

    private val _r2QuotaSummary = MutableStateFlow<R2QuotaSummary?>(null)
    val r2QuotaSummary: StateFlow<R2QuotaSummary?> = _r2QuotaSummary.asStateFlow()

    private val _r2UsageError = MutableStateFlow<String?>(null)
    val r2UsageError: StateFlow<String?> = _r2UsageError.asStateFlow()

    private val _isLoadingR2Usage = MutableStateFlow(false)
    val isLoadingR2Usage: StateFlow<Boolean> = _isLoadingR2Usage.asStateFlow()

    private val _likedVideoIds = MutableStateFlow<Set<String>>(emptySet())
    val likedVideoIds: StateFlow<Set<String>> = _likedVideoIds.asStateFlow()
    private val likingInFlightIds = HashSet<String>()
    private val _optimisticLikes = MutableStateFlow<Map<String, OptimisticLikeState>>(emptyMap())
    private val _optimisticFollows = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    private val followingInFlightIds = HashSet<String>()
    private val friendActionInFlightIds = HashSet<String>()

    private val _myCommentReactions = MutableStateFlow<Map<String, CommentReactionType>>(emptyMap())
    val myCommentReactions: StateFlow<Map<String, CommentReactionType>> = _myCommentReactions.asStateFlow()
    private val commentReactionInFlightIds = HashSet<String>()
    private val _optimisticCommentReactions = MutableStateFlow<Map<String, Pair<String, VideoComment>>>(emptyMap())

    private val _downloadProgress = MutableStateFlow<Int?>(null)
    val downloadProgress: StateFlow<Int?> = _downloadProgress.asStateFlow()

    private val _activeDownloadVideoId = MutableStateFlow<String?>(null)
    val activeDownloadVideoId: StateFlow<String?> = _activeDownloadVideoId.asStateFlow()

    private val _completedDownloadResult = MutableStateFlow<DownloadedVideoResult?>(null)
    val completedDownloadResult: StateFlow<DownloadedVideoResult?> = _completedDownloadResult.asStateFlow()

    private val _studioEditorState = MutableStateFlow(StudioEditorUiState())
    val studioEditorState: StateFlow<StudioEditorUiState> = _studioEditorState.asStateFlow()

    private val _isPublishingStory = MutableStateFlow(false)
    val isPublishingStory: StateFlow<Boolean> = _isPublishingStory.asStateFlow()

    private val _videoPrepLabel = MutableStateFlow<String?>(null)
    val videoPrepLabel: StateFlow<String?> = _videoPrepLabel.asStateFlow()

    private val _preselectedStudioSound = MutableStateFlow<SoundTrack?>(null)
    val preselectedStudioSound: StateFlow<SoundTrack?> = _preselectedStudioSound.asStateFlow()

    private val draftStore: VideoDraftStore? = appContext?.let { VideoDraftStore(it.applicationContext) }
    private val _drafts = MutableStateFlow<List<VideoDraft>>(emptyList())
    val drafts: StateFlow<List<VideoDraft>> = _drafts.asStateFlow()
    private val _pendingDraftToEdit = MutableStateFlow<VideoDraft?>(null)
    val pendingDraftToEdit: StateFlow<VideoDraft?> = _pendingDraftToEdit.asStateFlow()
    private val _isSavingDraft = MutableStateFlow(false)
    val isSavingDraft: StateFlow<Boolean> = _isSavingDraft.asStateFlow()

    private val _soundExtractionProgress = MutableStateFlow<Int?>(null)
    val soundExtractionProgress: StateFlow<Int?> = _soundExtractionProgress.asStateFlow()

    private val _cloudAudioTracks = MutableStateFlow<List<SoundTrack>>(emptyList())
    val cloudAudioTracks: StateFlow<List<SoundTrack>> = _cloudAudioTracks.asStateFlow()

    private val _selectedAudioCategory = MutableStateFlow(CloudSongCategory.ALL)
    val selectedAudioCategory: StateFlow<CloudSongCategory> = _selectedAudioCategory.asStateFlow()

    private val _isLoadingCloudAudio = MutableStateFlow(false)
    val isLoadingCloudAudio: StateFlow<Boolean> = _isLoadingCloudAudio.asStateFlow()

    private val _cloudAudioError = MutableStateFlow<String?>(null)
    val cloudAudioError: StateFlow<String?> = _cloudAudioError.asStateFlow()

    private val _inspectingReportedVideo = MutableStateFlow<VideoPost?>(null)
    val inspectingReportedVideo: StateFlow<VideoPost?> = _inspectingReportedVideo.asStateFlow()

    private val _reportedVideoPreviewState = MutableStateFlow<ReportedVideoPreviewUiState>(ReportedVideoPreviewUiState.Hidden)
    val reportedVideoPreviewState: StateFlow<ReportedVideoPreviewUiState> = _reportedVideoPreviewState.asStateFlow()

    private val _inlineReportedReportId = MutableStateFlow<String?>(null)
    val inlineReportedReportId: StateFlow<String?> = _inlineReportedReportId.asStateFlow()

    private val _inlineReportedVideo = MutableStateFlow<VideoPost?>(null)
    val inlineReportedVideo: StateFlow<VideoPost?> = _inlineReportedVideo.asStateFlow()

    private val _isLoadingReportedVideo = MutableStateFlow(false)
    val isLoadingReportedVideo: StateFlow<Boolean> = _isLoadingReportedVideo.asStateFlow()

    private val _isSupportBusy = MutableStateFlow(false)
    val isSupportBusy: StateFlow<Boolean> = _isSupportBusy.asStateFlow()

    private val _supportAiError = MutableStateFlow<String?>(null)
    val supportAiError: StateFlow<String?> = _supportAiError.asStateFlow()

    private val _supportAiTestState = MutableStateFlow<UiState<String>?>(null)
    val supportAiTestState: StateFlow<UiState<String>?> = _supportAiTestState.asStateFlow()

    private val _adUploadState = MutableStateFlow<UploadStatus?>(null)
    val adUploadState: StateFlow<UploadStatus?> = _adUploadState.asStateFlow()

    private val _isPublishingAd = MutableStateFlow(false)
    val isPublishingAd: StateFlow<Boolean> = _isPublishingAd.asStateFlow()

    private val _activeInterstitialAd = MutableStateFlow<AdCampaign?>(null)
    val activeInterstitialAd: StateFlow<AdCampaign?> = _activeInterstitialAd.asStateFlow()

    private val _pendingAdMobInterstitial = MutableStateFlow(false)
    val pendingAdMobInterstitial: StateFlow<Boolean> = _pendingAdMobInterstitial.asStateFlow()

    private val _isAdMobInterstitialActive = MutableStateFlow(false)
    val isAdMobInterstitialActive: StateFlow<Boolean> = _isAdMobInterstitialActive.asStateFlow()

    private val _lookedUpAgency = MutableStateFlow<Agency?>(null)
    val lookedUpAgency: StateFlow<Agency?> = _lookedUpAgency.asStateFlow()

    private val _isAgencyBusy = MutableStateFlow(false)
    val isAgencyBusy: StateFlow<Boolean> = _isAgencyBusy.asStateFlow()

    private val _gatewayConfigStatus = MutableStateFlow<GatewayConfigStatus?>(null)
    val gatewayConfigStatus: StateFlow<GatewayConfigStatus?> = _gatewayConfigStatus.asStateFlow()

    private val _isGatewayBusy = MutableStateFlow(false)
    val isGatewayBusy: StateFlow<Boolean> = _isGatewayBusy.asStateFlow()

    private val _activeGatewayOrder = MutableStateFlow<GatewayOrderStatus?>(null)
    val activeGatewayOrder: StateFlow<GatewayOrderStatus?> = _activeGatewayOrder.asStateFlow()

    private val _hasDismissedUpdatePromptThisLaunch = MutableStateFlow(false)
    val hasDismissedUpdatePromptThisLaunch: StateFlow<Boolean> = _hasDismissedUpdatePromptThisLaunch.asStateFlow()

    private val _appVersionCheckResult = MutableStateFlow<AppVersionCheckResponse?>(null)
    val appVersionCheckResult: StateFlow<AppVersionCheckResponse?> = _appVersionCheckResult.asStateFlow()

    private val _isCheckingAppVersion = MutableStateFlow(false)
    val isCheckingAppVersion: StateFlow<Boolean> = _isCheckingAppVersion.asStateFlow()

    val currentDeviceDownloadUrl: StateFlow<String> = (
        prefsRepo?.preferencesFlow?.map { prefs ->
            com.example.data.model.AppUpdateUrlComparator.normalizeUrl(prefs.installedApkDownloadUrl)
                .ifBlank {
                    com.example.data.model.AppUpdateUrlComparator.normalizeUrl(AdminSettings.DEFAULT_APK_DOWNLOAD_URL)
                }
        } ?: kotlinx.coroutines.flow.flowOf(
            com.example.data.model.AppUpdateUrlComparator.normalizeUrl(AdminSettings.DEFAULT_APK_DOWNLOAD_URL)
        )
    ).stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = com.example.data.model.AppUpdateUrlComparator.normalizeUrl(AdminSettings.DEFAULT_APK_DOWNLOAD_URL)
    )

    fun syncInstalledApkDownloadState(packageUpdateTimeMs: Long) {
        viewModelScope.launch {
            prefsRepo?.syncInstalledApkState(
                packageUpdateTimeMs = packageUpdateTimeMs,
                builtInDefaultUrl = AdminSettings.DEFAULT_APK_DOWNLOAD_URL
            )
        }
    }

    fun recordPendingApkUpdateDownload(targetUrl: String) {
        viewModelScope.launch {
            prefsRepo?.setPendingApkUpdateUrl(targetUrl)
        }
    }

    fun dismissAppUpdateOverlayThisLaunch() {
        _hasDismissedUpdatePromptThisLaunch.value = true
    }

    private val _pendingSharedWatchTarget = MutableStateFlow<SharedVideoDeepLink?>(null)
    val pendingSharedWatchTarget: StateFlow<SharedVideoDeepLink?> = _pendingSharedWatchTarget.asStateFlow()

    fun setPendingSharedWatchTarget(target: SharedVideoDeepLink) {
        _pendingSharedWatchTarget.value = target
    }

    fun consumePendingSharedWatchTarget() {
        _pendingSharedWatchTarget.value = null
    }

    private val _pendingSharedChannelTarget = MutableStateFlow<com.example.util.SharedChannelDeepLink?>(null)
    val pendingSharedChannelTarget: StateFlow<com.example.util.SharedChannelDeepLink?> =
        _pendingSharedChannelTarget.asStateFlow()

    fun setPendingSharedChannelTarget(target: com.example.util.SharedChannelDeepLink) {
        _pendingSharedChannelTarget.value = target
    }

    fun consumePendingSharedChannelTarget() {
        _pendingSharedChannelTarget.value = null
    }

    private val _pendingSharedChatRoomTarget = MutableStateFlow<String?>(null)
    val pendingSharedChatRoomTarget: StateFlow<String?> =
        _pendingSharedChatRoomTarget.asStateFlow()

    fun setPendingSharedChatRoomTarget(roomId: String) {
        _pendingSharedChatRoomTarget.value = roomId.trim()
    }

    fun consumePendingSharedChatRoomTarget() {
        _pendingSharedChatRoomTarget.value = null
    }

    private val shareProbeClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(2500, TimeUnit.MILLISECONDS)
            .readTimeout(2500, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .build()
    }
    private val probedWatchRouteCache = ConcurrentHashMap<String, Boolean>()
    private var lastAutoSyncedInstalledVersion: String = ""

    private suspend fun isWorkerWatchRouteAvailable(origin: String): Boolean {
        if (origin.isBlank()) return false
        probedWatchRouteCache[origin]?.let { return it }
        val available = withContext(Dispatchers.IO) {
            runCatching {
                val probeReq = Request.Builder()
                    .url("$origin/watch?vid=probe")
                    .header("Accept", "text/html")
                    .get()
                    .build()
                shareProbeClient.newCall(probeReq).execute().use { resp ->
                    val contentType = resp.header("Content-Type").orEmpty()
                    resp.isSuccessful && contentType.contains("text/html", ignoreCase = true)
                }
            }.getOrDefault(false)
        }
        probedWatchRouteCache[origin] = available
        return available
    }

    fun buildShareVideoMessage(video: VideoPost): String {
        val settings = adminSettings.value
        val resourceWorker = runCatching {
            appContext?.getString(R.string.r2_signer_base_url)?.trim().orEmpty()
        }.getOrDefault("")
        val resolvedOrigin = com.example.util.VideoShareLinkBuilder.resolveWatchOrigin(
            settings = settings,
            storagePools = storagePools.value,
            videoUrl = video.videoUrl,
            fallbackWorkerUrl = resourceWorker
        )
        val allowWatchRoute = resolvedOrigin.isNotBlank() && (probedWatchRouteCache[resolvedOrigin] ?: true)
        return com.example.util.VideoShareLinkBuilder.buildShareMessage(
            video = video,
            settings = settings,
            storagePools = storagePools.value,
            fallbackWorkerUrl = resourceWorker,
            useWorkerWatchRoute = allowWatchRoute
        )
    }

    fun prepareShareVideoMessage(video: VideoPost, onReady: (String) -> Unit) {
        val settings = adminSettings.value
        val pools = storagePools.value
        val resourceWorker = runCatching {
            appContext?.getString(R.string.r2_signer_base_url)?.trim().orEmpty()
        }.getOrDefault("")
        val resolvedOrigin = com.example.util.VideoShareLinkBuilder.resolveWatchOrigin(
            settings = settings,
            storagePools = pools,
            videoUrl = video.videoUrl,
            fallbackWorkerUrl = resourceWorker
        )
        if (resolvedOrigin.isBlank()) {
            onReady(
                com.example.util.VideoShareLinkBuilder.buildShareMessage(
                    video = video,
                    settings = settings,
                    storagePools = pools,
                    fallbackWorkerUrl = resourceWorker,
                    useWorkerWatchRoute = false
                )
            )
            return
        }
        viewModelScope.launch {
            val watchAvailable = isWorkerWatchRouteAvailable(resolvedOrigin)
            val msg = com.example.util.VideoShareLinkBuilder.buildShareMessage(
                video = video,
                settings = settings,
                storagePools = pools,
                fallbackWorkerUrl = resourceWorker,
                useWorkerWatchRoute = watchAvailable
            )
            onReady(msg)
        }
    }

    private val _isMontageRendering = MutableStateFlow(false)
    val isMontageRendering: StateFlow<Boolean> = _isMontageRendering.asStateFlow()

    private val _montageRenderProgress = MutableStateFlow(0)
    val montageRenderProgress: StateFlow<Int> = _montageRenderProgress.asStateFlow()

    private val _assembledMontageResult = MutableStateFlow<MontageRenderResult?>(null)
    val assembledMontageResult: StateFlow<MontageRenderResult?> = _assembledMontageResult.asStateFlow()

    private val recordedAdImpressionsAtMs = HashMap<String, Long>()
    private var swipesSinceLastAd: Int = 0
    private var targetSwipeGap: Int = 0
    private var interstitialShownCycleIds: Set<String> = emptySet()
    private var sessionLastAdAtMs: Long = 0L
    private var preferAdMobNext: Boolean = true

    private var cachedDeviceIntegrity: DeviceIntegrityInfo? = null
    private var heartbeatJob: Job? = null
    private var cloudAudioSearchJob: Job? = null
    private var isAppInForeground: Boolean = false
    private var activeChatConversationId: String? = null
    private var seenNotificationIds: MutableSet<String>? = null

    private val _feedRefreshTrigger = MutableStateFlow(0)

    val currentUserProfile: StateFlow<UserProfile?> = userRepo.observeUser(currentUserId)
        .catch { e ->
            if (e is CancellationException) throw e
            Log.w(TAG, "Profile observe error", e)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val rawFeedVideos: StateFlow<UiState<List<VideoPost>>> = _feedRefreshTrigger
        .flatMapLatest {
            videoRepo.observeActiveVideosState()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val feedVideos: StateFlow<UiState<List<VideoPost>>> = combine(rawFeedVideos, _optimisticLikes) { state, overrides ->
        when (state) {
            is UiState.Success -> UiState.Success(
                FeedInteractionReducer.applyOptimisticLikesToVideos(state.data, overrides)
            )
            else -> state
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val activeUsers: StateFlow<List<UserProfile>> = userRepo.observeActiveUsers()
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val verifiedUserIds: StateFlow<Set<String>> = activeUsers
        .map { users -> users.filter { it.isVerified }.mapNotNull { it.resolvedUserId().ifBlank { null } }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    private val serverFollowingIds: StateFlow<Set<String>> = userRepo.observeFollowingIds(currentUserId)
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val followingIds: StateFlow<Set<String>> = combine(serverFollowingIds, _optimisticFollows) { server, overrides ->
        FeedInteractionReducer.applyOptimisticFollows(server, overrides)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val blockedIds: StateFlow<Set<String>> = userRepo.observeBlockedIds(currentUserId)
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    private val _hiddenVideoIds = MutableStateFlow<Set<String>>(emptySet())
    val hiddenVideoIds: StateFlow<Set<String>> = _hiddenVideoIds.asStateFlow()

    fun hideVideo(videoId: String) {
        if (videoId.isBlank()) return
        _hiddenVideoIds.value = _hiddenVideoIds.value + videoId
        viewModelScope.launch {
            prefsRepo?.addHiddenVideoId(videoId)
        }
    }

    private val _wordBlacklist = MutableStateFlow<Set<String>>(setOf("spam", "abuse", "hate", "شتم", "إساءة"))
    val wordBlacklist: StateFlow<Set<String>> = _wordBlacklist.asStateFlow()

    fun addBlacklistWord(word: String) {
        val clean = word.trim().lowercase()
        if (clean.isNotBlank()) {
            _wordBlacklist.value = _wordBlacklist.value + clean
            viewModelScope.launch {
                prefsRepo?.addBlacklistWord(clean)
            }
        }
    }

    fun removeBlacklistWord(word: String) {
        val clean = word.trim().lowercase()
        _wordBlacklist.value = _wordBlacklist.value - clean
        viewModelScope.launch {
            prefsRepo?.removeBlacklistWord(clean)
        }
    }

    fun filterProfanity(text: String): String {
        var result = text
        for (w in _wordBlacklist.value) {
            if (w.isNotBlank()) {
                val replacement = "*".repeat(w.length)
                result = result.replace(w, replacement, ignoreCase = true)
            }
        }
        return result
    }

    data class VyoraCustomRoom(
        val id: String,
        val name: String,
        val thumbnailUrl: String,
        val type: String, // "public" or "country"
        val minRank: Int = 1
    )

    private val defaultBuiltInVyoraRooms = listOf(
        VyoraCustomRoom("room_global", "غرفة نجوم فيورا العامة 🌟", "", "public"),
        VyoraCustomRoom("room_egypt", "غرفة مصر والمحبة 🇪🇬", "", "country"),
        VyoraCustomRoom("room_saudi", "غرفة الخليج العربي 🇸🇦", "", "country"),
        VyoraCustomRoom("room_trends", "غرفة التريند والاستعراض 💃", "", "public")
    )

    private val remoteVyoraChatRooms: StateFlow<List<VyoraChatRoomDoc>> =
        chatRepo.observeVyoraChatRooms()
            .catch { e -> if (e is CancellationException) throw e }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val vyoraCustomRooms: StateFlow<List<VyoraCustomRoom>> = remoteVyoraChatRooms
        .map { remoteDocs ->
            val remoteById = remoteDocs.associateBy { it.id }
            val result = mutableListOf<VyoraCustomRoom>()
            for (def in defaultBuiltInVyoraRooms) {
                val overrideDoc = remoteById[def.id]
                if (overrideDoc == null) {
                    result.add(def)
                } else if (overrideDoc.isActive) {
                    result.add(
                        VyoraCustomRoom(
                            id = overrideDoc.id,
                            name = overrideDoc.name.ifBlank { def.name },
                            thumbnailUrl = overrideDoc.thumbnailUrl,
                            type = overrideDoc.type.ifBlank { def.type },
                            minRank = overrideDoc.minRank.coerceIn(1, 20)
                        )
                    )
                }
            }
            val builtInIds = defaultBuiltInVyoraRooms.map { it.id }.toSet()
            for (doc in remoteDocs) {
                if (doc.id !in builtInIds && doc.isActive && doc.name.isNotBlank()) {
                    result.add(
                        VyoraCustomRoom(
                            id = doc.id,
                            name = doc.name,
                            thumbnailUrl = doc.thumbnailUrl,
                            type = doc.type.ifBlank { "public" },
                            minRank = doc.minRank.coerceIn(1, 20)
                        )
                    )
                }
            }
            if (result.isEmpty()) defaultBuiltInVyoraRooms else result
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), defaultBuiltInVyoraRooms)

    val notificationSoundToggles: StateFlow<NotificationSoundToggles> = (
        prefsRepo?.preferencesFlow?.map { it.toSoundToggles() } ?: flowOf(NotificationSoundToggles())
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), NotificationSoundToggles())

    fun setNotificationSoundEnabled(categoryKey: String, enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo?.setNotificationSoundEnabled(categoryKey, enabled)
            appContext?.let { LocalNotificationHelper.ensureChannel(it) }
        }
    }

    val vyoraRankConfigs: StateFlow<List<VyoraRankConfig>> =
        chatRepo.observeVyoraRankConfigs()
            .catch { e -> if (e is CancellationException) throw e }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), VyoraRankDefaults.defaultConfigs())

    val vyoraChatProfilesMap: StateFlow<Map<String, VyoraChatUserProfile>> =
        chatRepo.observeVyoraChatProfiles()
            .map { list -> list.associateBy { it.resolvedUserId() } }
            .catch { e -> if (e is CancellationException) throw e }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyMap())

    val vyoraPrivateChats: StateFlow<List<VyoraPrivateChat>> =
        chatRepo.observeVyoraPrivateChats(currentUserId)
            .catch { e -> if (e is CancellationException) throw e }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val vyoraChatUnreadCount: StateFlow<Int> = combine(
        vyoraPrivateChats,
        blockedIds
    ) { chats, blocked ->
        VyoraRankDefaults.computeVyoraPrivateUnreadCount(chats, currentUserId, blocked)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    val vyoraChatReports: StateFlow<List<VyoraChatReport>> = _isAdmin
        .flatMapLatest { admin ->
            if (admin) chatRepo.observeVyoraChatReports() else flowOf(emptyList())
        }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    fun createVyoraRoom(name: String, thumbnailUrl: String, type: String, minRank: Int = 1) {
        if (name.isBlank()) return
        val roomId = "room_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(4)}"
        viewModelScope.launch {
            chatRepo.createVyoraRoom(
                roomId = roomId,
                name = name.trim(),
                thumbnailUrl = thumbnailUrl.trim(),
                type = type,
                minRank = minRank
            ).onSuccess {
                _toastMessage.value = appContext?.getString(R.string.vyora_chat_room_created_toast)
                    ?: "تمت إضافة الغرفة وظهورها لجميع الأعضاء"
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "Failed to create room"
            }
        }
    }

    fun deleteVyoraRoom(roomId: String) {
        val builtIn = defaultBuiltInVyoraRooms.firstOrNull { it.id == roomId }
        viewModelScope.launch {
            val res = if (builtIn != null) {
                chatRepo.hideBuiltInVyoraRoom(builtIn.id, builtIn.name, builtIn.type)
            } else {
                chatRepo.deleteVyoraRoom(roomId)
            }
            res.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "Failed to delete room"
            }
        }
    }

    val bookmarkedIds: StateFlow<Set<String>> = videoRepo.observeBookmarkedIds(currentUserId)
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val bookmarkedVideos: StateFlow<List<VideoPost>> = combine(bookmarkedIds, feedVideos, _optimisticLikes) { ids, feedState, overrides ->
        val feedList = (feedState as? UiState.Success)?.data ?: emptyList()
        val fromFeed = feedList.filter { it.id in ids }
        val missingIds = ids - fromFeed.map { it.id }.toSet()
        val merged = if (missingIds.isEmpty()) {
            fromFeed
        } else {
            val fetched = videoRepo.fetchVideosByIds(missingIds)
            (fromFeed + fetched).distinctBy { it.id }
        }
        FeedInteractionReducer.applyOptimisticLikesToVideos(merged, overrides)
    }.catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val repostedIds: StateFlow<Set<String>> = videoRepo.observeRepostedIds(currentUserId)
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val repostedVideos: StateFlow<List<VideoPost>> = combine(repostedIds, feedVideos, _optimisticLikes) { ids, feedState, overrides ->
        val feedList = (feedState as? UiState.Success)?.data ?: emptyList()
        val fromFeed = feedList.filter { it.id in ids }
        val missingIds = ids - fromFeed.map { it.id }.toSet()
        val merged = if (missingIds.isEmpty()) {
            fromFeed
        } else {
            val fetched = videoRepo.fetchVideosByIds(missingIds)
            (fromFeed + fetched).distinctBy { it.id }
        }
        FeedInteractionReducer.applyOptimisticLikesToVideos(merged, overrides)
    }.catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val followRequests: StateFlow<List<FollowRequest>> = userRepo.observeIncomingFollowRequests(currentUserId)
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val friendIds: StateFlow<Set<String>> = userRepo.observeFriendIds(currentUserId)
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val friendsList: StateFlow<List<FriendEdge>> = userRepo.observeFriends(currentUserId)
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val incomingFriendRequests: StateFlow<List<FriendRequest>> = userRepo.observeIncomingFriendRequests(currentUserId)
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val outgoingFriendRequests: StateFlow<List<FriendRequest>> = userRepo.observeOutgoingFriendRequests(currentUserId)
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val conversations: StateFlow<List<Conversation>> = chatRepo.observeConversations(currentUserId)
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val notifications: StateFlow<List<AppNotification>> = notifRepo.observeNotifications(currentUserId)
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val activeLiveStreams: StateFlow<List<LiveStream>> = liveRepo.observeActiveStreams()
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activeStories: StateFlow<List<UserStory>> = combine(
        videoRepo.observeActiveStories(),
        feedVideos
    ) { stories, feedState ->
        val feedVideosById = ((feedState as? UiState.Success)?.data ?: emptyList())
            .associateBy { it.id }
        com.example.ui.feed.enrichStoriesWithVideos(stories, feedVideosById)
    }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val sounds: StateFlow<List<SoundTrack>> = videoRepo.observeSounds()
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val trendingSongs: StateFlow<List<TrendingSong>> = _isAdmin
        .flatMapLatest { admin -> videoRepo.observeTrendingSongs(includeInactive = admin) }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val giftCatalogEntries: StateFlow<List<GiftCatalogEntry>> = _isAdmin
        .flatMapLatest { admin -> walletAdminRepo.observeGiftCatalog(includeInactive = admin) }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val giftCatalog: StateFlow<List<LiveGiftItem>> = walletAdminRepo.observeGiftCatalog(includeInactive = false)
        .combine(flowOf(LiveGiftCatalog.items)) { remote, fallback ->
            if (remote.isNotEmpty()) remote.map { it.toLiveGiftItem() } else fallback
        }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), LiveGiftCatalog.items)

    val hashtags: StateFlow<List<HashtagItem>> = videoRepo.observeHashtags()
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val wallet: StateFlow<Wallet?> = walletAdminRepo.observeWallet(currentUserId)
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val transactions: StateFlow<List<WalletTransaction>> = walletAdminRepo.observeTransactions(currentUserId)
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val myWithdrawals: StateFlow<List<WithdrawalRequest>> = walletAdminRepo.observeMyWithdrawals(currentUserId)
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val myTopUpRequests: StateFlow<List<TopUpRequest>> = walletAdminRepo.observeMyTopUpRequests(currentUserId)
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _adminSettingsLoaded = MutableStateFlow(false)
    val adminSettingsLoaded: StateFlow<Boolean> = _adminSettingsLoaded.asStateFlow()

    val adminSettings: StateFlow<AdminSettings> = walletAdminRepo.observeAdminSettings()
        .onEach { _adminSettingsLoaded.value = true }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AdminSettings())

    val adminUsers: StateFlow<List<UserProfile>> = _isAdmin
        .flatMapLatest { admin -> if (admin) walletAdminRepo.observeAllUsersAdmin() else flowOf(emptyList()) }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val adminVideos: StateFlow<List<VideoPost>> = _isAdmin
        .flatMapLatest { admin -> if (admin) walletAdminRepo.observeAllVideosAdmin() else flowOf(emptyList()) }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val adminReports: StateFlow<List<ModerationReport>> = _isAdmin
        .flatMapLatest { admin -> if (admin) walletAdminRepo.observeReportsAdmin() else flowOf(emptyList()) }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val adminWithdrawals: StateFlow<List<WithdrawalRequest>> = _isAdmin
        .flatMapLatest { admin -> if (admin) walletAdminRepo.observeWithdrawalsAdmin() else flowOf(emptyList()) }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val adminTopUpRequests: StateFlow<List<TopUpRequest>> = _isAdmin
        .flatMapLatest { admin -> if (admin) walletAdminRepo.observeTopUpRequestsAdmin() else flowOf(emptyList()) }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val appRevenueEntries: StateFlow<List<AppRevenueEntry>> = _isAdmin
        .flatMapLatest { admin -> if (admin) walletAdminRepo.observeAppRevenueAdmin() else flowOf(emptyList()) }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val adminRoles: StateFlow<List<AdminRole>> = _isAdmin
        .flatMapLatest { admin -> if (admin) walletAdminRepo.observeAdmins() else flowOf(emptyList()) }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val adminLiveStreams: StateFlow<List<LiveStream>> = _isAdmin
        .flatMapLatest { admin -> if (admin) walletAdminRepo.observeLiveStreamsAdmin() else flowOf(emptyList()) }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val mySupportTickets: StateFlow<List<SupportTicket>> =
        (supportRepo?.observeMyTickets(currentUserId) ?: flowOf(emptyList()))
            .catch { e -> if (e is CancellationException) throw e }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val adminSupportTickets: StateFlow<List<SupportTicket>> = _isAdmin
        .flatMapLatest { admin ->
            if (admin && supportRepo != null) supportRepo.observeAllTicketsAdmin()
            else flowOf(emptyList())
        }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val supportFaqs: StateFlow<List<SupportFaqEntry>> =
        (supportRepo?.observeActiveFaqs() ?: flowOf(SupportLibraryDefaults.items))
            .catch { e -> if (e is CancellationException) throw e }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), SupportLibraryDefaults.items)

    val adminSupportFaqs: StateFlow<List<SupportFaqEntry>> = _isAdmin
        .flatMapLatest { admin ->
            if (admin && supportRepo != null) supportRepo.observeAllFaqsAdmin()
            else flowOf(emptyList())
        }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val adminPrivateWhatsappTarget: StateFlow<String> = _isAdmin
        .flatMapLatest { admin ->
            if (admin && supportRepo != null) supportRepo.observePrivateWhatsappTarget()
            else flowOf("")
        }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "")

    val activeAds: StateFlow<List<AdCampaign>> = walletAdminRepo.observeActiveAds()
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val myAds: StateFlow<List<AdCampaign>> = walletAdminRepo.observeMyAds(currentUserId)
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val adminAds: StateFlow<List<AdCampaign>> = _isAdmin
        .flatMapLatest { admin -> if (admin) walletAdminRepo.observeAllAdsAdmin() else flowOf(emptyList()) }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val storagePools: StateFlow<List<CloudStoragePool>> = walletAdminRepo.observeStoragePools()
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val smartStorageRepo: SmartCloudStorageRepository? =
        appContext?.let { SmartCloudStorageRepository(it.applicationContext, storageRepo, walletAdminRepo) }

    val smartStorageAssets: StateFlow<List<CloudMediaAsset>> = _isAdmin
        .flatMapLatest { admin ->
            smartStorageRepo?.observeAssets(isAdmin = admin, ownerUid = currentUserId) ?: flowOf(emptyList())
        }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val smartStorageCleanupLogs: StateFlow<List<StorageCleanupLog>> = _isAdmin
        .flatMapLatest { admin ->
            smartStorageRepo?.observeCleanupLogs(isAdmin = admin, ownerUid = currentUserId) ?: flowOf(emptyList())
        }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val storageHealthSummary: StateFlow<StorageHealthSummary> = combine(
        storagePools,
        smartStorageAssets,
        smartStorageCleanupLogs
    ) { pools, assets, logs ->
        StorageGovernancePolicy.computeStorageHealthSummary(
            pools = pools,
            assets = assets,
            logs = logs
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), StorageHealthSummary())

    private val _isRunningSmartCleanup = MutableStateFlow(false)
    val isRunningSmartCleanup: StateFlow<Boolean> = _isRunningSmartCleanup.asStateFlow()

    val storageOperationLogs: StateFlow<List<StorageOperationLog>> = _isAdmin
        .flatMapLatest { admin ->
            walletAdminRepo.observeStorageOperationLogs(isAdmin = admin, actorUid = currentUserId)
        }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _backupHealthSnapshots = MutableStateFlow<Map<String, BackupStorageHealthSnapshot>>(emptyMap())
    val backupHealthSnapshots: StateFlow<Map<String, BackupStorageHealthSnapshot>> = _backupHealthSnapshots.asStateFlow()

    private val _backupRemoteFiles = MutableStateFlow<List<BackupRemoteFileItem>>(emptyList())
    val backupRemoteFiles: StateFlow<List<BackupRemoteFileItem>> = _backupRemoteFiles.asStateFlow()

    private val _backupRemoteFilesByPool = MutableStateFlow<Map<String, List<BackupRemoteFileItem>>>(emptyMap())
    val backupRemoteFilesByPool: StateFlow<Map<String, List<BackupRemoteFileItem>>> = _backupRemoteFilesByPool.asStateFlow()

    private val _selectedBackupPoolId = MutableStateFlow("")
    val selectedBackupPoolId: StateFlow<String> = _selectedBackupPoolId.asStateFlow()

    private val _isRefreshingBackupHealth = MutableStateFlow(false)
    val isRefreshingBackupHealth: StateFlow<Boolean> = _isRefreshingBackupHealth.asStateFlow()

    // --- Agencies System Flows ---
    val myManagedAgencies: StateFlow<List<Agency>> =
        (agencyRepo?.observeManagedAgencies(currentUserId) ?: flowOf(emptyList()))
            .catch { e -> if (e is CancellationException) throw e }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val myAgencyMembership: StateFlow<AgencyMember?> =
        (agencyRepo?.observeMyAgencyMembership(currentUserId) ?: flowOf(null))
            .catch { e -> if (e is CancellationException) throw e }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val myAgencyJoinRequests: StateFlow<List<AgencyJoinRequest>> =
        (agencyRepo?.observeMyJoinRequests(currentUserId) ?: flowOf(emptyList()))
            .catch { e -> if (e is CancellationException) throw e }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val managedAgencyMembers: StateFlow<List<AgencyMember>> =
        (agencyRepo?.observeManagedMembers(currentUserId) ?: flowOf(emptyList()))
            .catch { e -> if (e is CancellationException) throw e }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val managedAgencyJoinRequests: StateFlow<List<AgencyJoinRequest>> =
        (agencyRepo?.observeManagedJoinRequests(currentUserId) ?: flowOf(emptyList()))
            .catch { e -> if (e is CancellationException) throw e }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val managedAgencyLedger: StateFlow<List<AgencyLedgerEntry>> =
        (agencyRepo?.observeManagedLedger(currentUserId) ?: flowOf(emptyList()))
            .catch { e -> if (e is CancellationException) throw e }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val managedAgencyPayouts: StateFlow<List<AgencyPayoutRequest>> =
        (agencyRepo?.observeManagedPayouts(currentUserId) ?: flowOf(emptyList()))
            .catch { e -> if (e is CancellationException) throw e }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val adminAgencies: StateFlow<List<Agency>> = _isAdmin
        .flatMapLatest { admin -> if (admin && agencyRepo != null) agencyRepo.observeAllAgenciesAdmin() else flowOf(emptyList()) }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val adminAgencyMembers: StateFlow<List<AgencyMember>> = _isAdmin
        .flatMapLatest { admin -> if (admin && agencyRepo != null) agencyRepo.observeAllMembersAdmin() else flowOf(emptyList()) }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val adminAgencyJoinRequests: StateFlow<List<AgencyJoinRequest>> = _isAdmin
        .flatMapLatest { admin -> if (admin && agencyRepo != null) agencyRepo.observeAllJoinRequestsAdmin() else flowOf(emptyList()) }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val adminAgencyLedger: StateFlow<List<AgencyLedgerEntry>> = _isAdmin
        .flatMapLatest { admin -> if (admin && agencyRepo != null) agencyRepo.observeAllLedgerAdmin() else flowOf(emptyList()) }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val adminAgencyPayouts: StateFlow<List<AgencyPayoutRequest>> = _isAdmin
        .flatMapLatest { admin -> if (admin && agencyRepo != null) agencyRepo.observeAllPayoutsAdmin() else flowOf(emptyList()) }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // --- VYORA TV & Quran Radio System Flows ---
    private val _pendingChannelPurchase = MutableStateFlow<PendingChannelPurchaseDraft?>(null)
    val pendingChannelPurchase: StateFlow<PendingChannelPurchaseDraft?> = _pendingChannelPurchase.asStateFlow()

    private val _isChannelBusy = MutableStateFlow(false)
    val isChannelBusy: StateFlow<Boolean> = _isChannelBusy.asStateFlow()

    private val freeCinemaService = FreeCinemaCatalogService()
    private val _freeCinemaCatalog = MutableStateFlow(freeCinemaService.curatedCatalog())
    val freeCinemaCatalog: StateFlow<List<LicensedMovieItem>> = _freeCinemaCatalog.asStateFlow()

    private val _isSearchingCinema = MutableStateFlow(false)
    val isSearchingCinema: StateFlow<Boolean> = _isSearchingCinema.asStateFlow()

    private val _channelVideoUploadProgress = MutableStateFlow(0)
    val channelVideoUploadProgress: StateFlow<Int> = _channelVideoUploadProgress.asStateFlow()

    private val _isTvMediaUploading = MutableStateFlow(false)
    val isTvMediaUploading: StateFlow<Boolean> = _isTvMediaUploading.asStateFlow()

    private val _adminChannelPayoutRequests = MutableStateFlow<List<ChannelPayoutRequest>>(emptyList())
    val adminChannelPayoutRequests: StateFlow<List<ChannelPayoutRequest>> = _adminChannelPayoutRequests.asStateFlow()

    private val recordedChannelAdImpressions = mutableSetOf<String>()

    val serverClockOffsetMs: StateFlow<Long> =
        channelRepo?.tv?.clockSync?.serverOffsetFlow ?: MutableStateFlow(0L).asStateFlow()

    val myOwnedChannels: StateFlow<List<VyoraChannel>> = (
        channelRepo?.tv?.observeOwnerChannels(currentUserId) ?: flowOf(emptyList())
    )
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val myProducerChannels: StateFlow<List<VyoraChannel>> = (
        channelRepo?.tv?.observeProducerChannelsForUser(currentUserId) ?: flowOf(emptyList())
    )
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val globalTvNews: StateFlow<List<ChannelNewsItem>> = (
        channelRepo?.tv?.observeGlobalNews() ?: flowOf(emptyList())
    )
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val rawVisibleChannels: Flow<List<VyoraChannel>> =
        channelRepo?.observeVisibleChannels() ?: flowOf(emptyList())

    val channels: StateFlow<List<VyoraChannel>> = combine(
        rawVisibleChannels,
        adminSettings
    ) { remote, settings ->
        QuranRadioDefaults.resolveEffectiveChannels(remote, settings, includeHiddenForAdmin = false)
            .filter { ch -> ch.isQuranRadio || (ch.isVisible && ch.isActive) }
            .map { ch ->
                if (!ch.isQuranRadio && ch.hasActiveExternalStream() && !ch.isLive) {
                    ch.copy(isLive = true)
                } else {
                    ch
                }
            }
    }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000L),
            QuranRadioDefaults.resolveEffectiveChannels(emptyList(), AdminSettings(), includeHiddenForAdmin = false)
        )

    private val rawAdminChannels: Flow<List<VyoraChannel>> = _isAdmin
        .flatMapLatest { admin ->
            if (admin && channelRepo != null) channelRepo.observeAllChannelsAdmin() else flowOf(emptyList())
        }

    val adminChannels: StateFlow<List<VyoraChannel>> = combine(
        rawAdminChannels,
        adminSettings
    ) { remote, settings ->
        QuranRadioDefaults.resolveEffectiveChannels(remote, settings, includeHiddenForAdmin = true)
    }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val rawChannelPackages: Flow<List<ChannelPackage>> =
        channelRepo?.observeActivePackages() ?: flowOf(emptyList())

    val channelPackages: StateFlow<List<ChannelPackage>> = combine(
        rawChannelPackages,
        adminSettings
    ) { remote, settings ->
        remote.ifEmpty { QuranRadioDefaults.defaultPackages(settings.defaultChannelPricePoints) }
    }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000L),
            QuranRadioDefaults.defaultPackages()
        )

    val adminChannelPackages: StateFlow<List<ChannelPackage>> = _isAdmin
        .flatMapLatest { admin ->
            if (admin && channelRepo != null) channelRepo.observeAllPackagesAdmin() else flowOf(emptyList())
        }
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        storageRepo.setPoolTelemetryCallback { poolId, bytesAdded, markFull ->
            viewModelScope.launch {
                walletAdminRepo.reportPoolUploadOutcome(
                    poolId = poolId,
                    bytesAdded = bytesAdded,
                    markFull = markFull
                )
            }
        }
        storageRepo.setOperationLogCallback { event ->
            viewModelScope.launch {
                walletAdminRepo.appendStorageOperationLog(event)
            }
        }
        storageRepo.setAssetDeduplicationHooks(
            lookup = { hash, size, uid ->
                smartStorageRepo?.findReusableAssetByHash(hash, size, uid)
            },
            onDedupHit = { assetId ->
                smartStorageRepo?.incrementDedupHit(assetId)
            }
        )
        userRepo.setMediaPurgeHandler { ownerUid, urls ->
            viewModelScope.launch {
                smartStorageRepo?.purgeMediaUrlsImmediately(
                    urls = urls,
                    ownerUid = ownerUid,
                    isAdminActor = _isAdmin.value
                )
            }
        }
        appContext?.let { ctx ->
            viewModelScope.launch(Dispatchers.IO) {
                VyoraVideoCompressor.purgeStaleLocalTempFiles(ctx)
            }
        }
        refreshDrafts()
        if (prefsRepo != null) {
            viewModelScope.launch {
                prefsRepo.preferencesFlow.collect { prefs ->
                    if (prefs.hiddenVideoIds.isNotEmpty()) {
                        _hiddenVideoIds.value = _hiddenVideoIds.value + prefs.hiddenVideoIds
                    }
                    if (prefs.wordBlacklist.isNotEmpty()) {
                        _wordBlacklist.value = _wordBlacklist.value + prefs.wordBlacklist
                    }
                    appContext?.let { ctx ->
                        ctx.getSharedPreferences(AppPreferencesRepository.SOUND_PREFS_NAME, Context.MODE_PRIVATE)
                            .edit()
                            .putBoolean(AppPreferencesRepository.SOUND_KEY_MESSAGES, prefs.soundMessagesEnabled)
                            .putBoolean(AppPreferencesRepository.SOUND_KEY_VIDEOS, prefs.soundVideosEnabled)
                            .putBoolean(AppPreferencesRepository.SOUND_KEY_LIVE, prefs.soundLiveEnabled)
                            .putBoolean(AppPreferencesRepository.SOUND_KEY_FOLLOWERS, prefs.soundFollowersEnabled)
                            .putBoolean(AppPreferencesRepository.SOUND_KEY_INTERACTIONS, prefs.soundInteractionsEnabled)
                            .putBoolean(AppPreferencesRepository.SOUND_KEY_GIFTS, prefs.soundGiftsEnabled)
                            .putBoolean(AppPreferencesRepository.SOUND_KEY_VYORA_CHAT_TICK, prefs.soundVyoraChatPrivateTickEnabled)
                            .apply()
                    }
                }
            }
        }
        // Observe incoming Vyora Chat private messages to play a single soft short tick (independent of platform sounds)
        viewModelScope.launch {
            var initialized = false
            val seenMsgIds = mutableSetOf<String>()
            vyoraPrivateChats.collect { chats ->
                if (!initialized) {
                    initialized = true
                    chats.forEach { c ->
                        if (c.lastMessageId.isNotBlank()) seenMsgIds.add(c.lastMessageId)
                    }
                    return@collect
                }
                val blocked = blockedIds.value
                val newestIncoming = chats.firstOrNull { chat ->
                    val peer = chat.peerIdFor(currentUserId)
                    chat.unreadCountFor(currentUserId) > 0 &&
                        chat.lastSenderId.isNotBlank() &&
                        chat.lastSenderId != currentUserId &&
                        chat.lastMessageId.isNotBlank() &&
                        chat.lastMessageId !in seenMsgIds &&
                        peer !in blocked
                }
                chats.forEach { c ->
                    if (c.lastMessageId.isNotBlank()) seenMsgIds.add(c.lastMessageId)
                }
                if (newestIncoming != null) {
                    appContext?.let { ctx ->
                        VyoraChatSoundPlayer.playPrivateTickIfAllowed(ctx, newestIncoming.lastMessageId)
                    }
                }
            }
        }
        viewModelScope.launch {
            val user = auth.currentUser
            if (user != null) {
                val pendingSignOutUid = runCatching {
                    prefsRepo?.preferencesFlow?.first()?.pendingAccountSignOutUid.orEmpty()
                }.getOrDefault("")
                if (pendingSignOutUid == user.uid) {
                    runCatching { prefsRepo?.clearPendingAccountSignOutUid() }
                    runCatching { prefsRepo?.markExplicitSignOut() }
                    auth.signOut()
                    return@launch
                }

                val ensureResult = userRepo.ensureUserProfile(
                    uid = user.uid,
                    email = user.email.orEmpty(),
                    displayName = user.displayName,
                    avatarUrl = user.photoUrl?.toString()
                )
                if (ensureResult.exceptionOrNull() is AccountPermanentlyDeletedException) {
                    _toastMessage.value = appContext?.getString(R.string.account_permanently_deleted_toast)
                        ?: "تم حذف الحساب نهائياً بعد انقضاء مهلة الـ 7 أيام."
                    runCatching { prefsRepo?.markExplicitSignOut() }
                    auth.signOut()
                    return@launch
                }
                runCatching {
                    prefsRepo?.saveAuthSession(
                        uid = user.uid,
                        email = user.email.orEmpty()
                    )
                }
                val accessState = walletAdminRepo.checkAdminAccess(user.uid, user.email)
                _adminAccess.value = accessState
                val adminStatus = accessState.hasAccess
                _isAdmin.value = adminStatus
                refreshAccountingSync()
                runCatching {
                    FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                        val clean = token?.trim().orEmpty()
                        if (clean.isNotEmpty()) {
                            viewModelScope.launch {
                                prefsRepo?.saveFcmToken(clean)
                                notifRepo.registerFcmToken(user.uid, clean)
                            }
                        }
                    }
                }

                val device = resolveDeviceIntegrity()
                earnRepo.registerDeviceAndCode(device)

                val pendingCode = runCatching {
                    prefsRepo?.preferencesFlow?.first()?.pendingReferralCode.orEmpty()
                }.getOrDefault("")
                if (pendingCode.isNotBlank()) {
                    applyIncomingReferralCode(pendingCode)
                }

                val todayDate = EarnLogic.cairoToday().toString()
                val persistedRewarded = runCatching {
                    val p = prefsRepo?.preferencesFlow?.first()
                    if (p != null && p.rewardedWatchDate == todayDate) p.rewardedWatchVideoIds else emptySet()
                }.getOrDefault(emptySet())
                if (persistedRewarded.isNotEmpty()) {
                    _watchWheelState.value = _watchWheelState.value.copy(
                        rewardedVideoIds = _watchWheelState.value.rewardedVideoIds + persistedRewarded
                    )
                }

                refreshEarnDashboard()
                refreshWatchWheelStatus()
                searchCloudAudioLibrary("")
                if (adminStatus) {
                    refreshAdminEarnOverview()
                    refreshR2Usage()
                }
            }
        }
        viewModelScope.launch {
            rawFeedVideos.collect { state ->
                val list = (state as? UiState.Success)?.data ?: return@collect
                if (list.isNotEmpty()) {
                    // Clean up optimistic like overrides whose server likesCount has caught up
                    val currentOverrides = _optimisticLikes.value
                    if (currentOverrides.isNotEmpty()) {
                        val serverMap = list.associateBy { it.id }
                        val remaining = currentOverrides.filter { (vid, entry) ->
                            val serverVid = serverMap[vid]
                            vid in likingInFlightIds || (serverVid != null && serverVid.likesCount == entry.baseServerCount)
                        }
                        if (remaining.size != currentOverrides.size) {
                            _optimisticLikes.value = remaining
                        }
                    }

                    val fetchedIds = list.map { it.id }.filter { it.isNotBlank() }.distinct()
                    val likedInFeed = videoRepo.fetchLikedVideoIds(fetchedIds)
                    _likedVideoIds.update { current ->
                        FeedInteractionReducer.syncLikedVideoIds(
                            currentIds = current,
                            fetchedIds = fetchedIds,
                            likedInFeed = likedInFeed,
                            inFlightIds = likingInFlightIds
                        )
                    }
                }
            }
        }
        viewModelScope.launch {
            serverFollowingIds.collect { serverSet ->
                val currentOverrides = _optimisticFollows.value
                if (currentOverrides.isNotEmpty()) {
                    val remaining = currentOverrides.filter { (uid, expected) ->
                        uid in followingInFlightIds || (uid in serverSet) != expected
                    }
                    if (remaining.size != currentOverrides.size) {
                        _optimisticFollows.value = remaining
                    }
                }
            }
        }
        viewModelScope.launch {
            earnRepo.observeInvitedFriendsCount(currentUserId)
                .distinctUntilChanged()
                .collect {
                    val device = resolveDeviceIntegrity()
                    earnRepo.fetchDashboard(device).onSuccess { _earnDashboard.value = it }
                }
        }
        viewModelScope.launch {
            combine(storagePools, adminSettings) { pools, cfg -> pools to cfg }
                .collect { (pools, cfg) ->
                    runCatching {
                        storageRepo.updateStorageConfig(
                            backend = cfg.storageBackend,
                            workerUrl = cfg.r2SignerBaseUrl,
                            cloudName = cfg.cloudinaryCloudName,
                            uploadPreset = cfg.cloudinaryUploadPreset
                        )
                        storageRepo.updateStoragePools(pools, cfg.autoFailoverEnabled)
                    }
                    _watchWheelState.value = _watchWheelState.value.copy(
                        enabled = cfg.watchWheelEnabled,
                        cycleSec = cfg.watchWheelCycleSec,
                        pointsPerCycle = cfg.watchWheelPointsPerCycle,
                        dailyCapCycles = cfg.watchWheelDailyCapCycles,
                        elapsedMillis = if (cfg.watchWheelEnabled) _watchWheelState.value.elapsedMillis else 0L
                    )
                }
        }
        viewModelScope.launch {
            notifications.collect { list ->
                val ctx = appContext ?: return@collect
                if (list.isEmpty()) {
                    if (seenNotificationIds == null) seenNotificationIds = mutableSetOf()
                    return@collect
                }
                val persistedIds = runCatching {
                    prefsRepo?.preferencesFlow?.first()?.notifiedNotificationIds
                }.getOrNull() ?: emptySet()
                val currentIds = list.mapTo(mutableSetOf()) { it.id }
                val maxEpochMs = list.mapNotNull { it.createdAt?.toDate()?.time }.maxOrNull() ?: 0L
                val seen = seenNotificationIds
                val nowMs = System.currentTimeMillis()
                if (seen == null) {
                    val initialSet = currentIds.toMutableSet()
                    seenNotificationIds = initialSet
                    val recentUnread = list.filter { item ->
                        !item.isRead &&
                            item.id !in persistedIds &&
                            item.createdAt != null &&
                            (nowMs - item.createdAt.toDate().time) in 0L..45_000L
                    }
                    recentUnread.take(1).forEach { notif ->
                        dispatchPhoneNotification(ctx, notif)
                    }
                } else {
                    val newlyArrived = list.filter {
                        it.id !in seen &&
                            it.id !in persistedIds &&
                            !it.isRead
                    }
                    newlyArrived.take(3).forEach { notif ->
                        val suppressForActiveChat = notif.type == "message" &&
                            notif.targetId.isNotBlank() &&
                            notif.targetId == activeChatConversationId &&
                            isAppInForeground
                        if (!suppressForActiveChat) {
                            dispatchPhoneNotification(ctx, notif)
                        }
                    }
                    seen.addAll(currentIds)
                }
                runCatching {
                    prefsRepo?.markNotificationsNotified(currentIds, maxEpochMs)
                }
            }
        }
    }

    private fun dispatchPhoneNotification(ctx: Context, notif: AppNotification) {
        LocalNotificationHelper.dispatchAppNotification(ctx, notif)
    }

    fun setActiveChatConversation(convId: String?) {
        activeChatConversationId = convId
    }

    private suspend fun resolveDeviceIntegrity(): DeviceIntegrityInfo {
        cachedDeviceIntegrity?.let { return it }
        val collected = deviceIntegrityHelper?.collectDeviceIntegrity(currentUserId)
            ?: DeviceIntegrityInfo(
                deviceFingerprint = DeviceIntegrityHelper.sha256Hex("fallback:$currentUserId"),
                appSetId = "",
                hardwareId = "",
                playIntegrityStatus = "unavailable",
                playIntegrityTokenHash = ""
            )
        cachedDeviceIntegrity = collected
        return collected
    }

    fun applyIncomingReferralCode(rawCode: String) {
        if (rawCode.isBlank()) return
        viewModelScope.launch {
            val device = resolveDeviceIntegrity()
            earnRepo.redeemReferralCode(rawCode, device)
                .onSuccess { underReview ->
                    prefsRepo?.clearPendingReferralCode()
                    _toastMessage.value = if (underReview) {
                        "تم تسجيل الدعوة والجهاز قيد المراجعة الإدارية"
                    } else {
                        "تم تفعيل رابط الدعوة بنجاح!"
                    }
                    earnRepo.fetchDashboard(device).onSuccess { _earnDashboard.value = it }
                }
                .onFailure { err ->
                    prefsRepo?.clearPendingReferralCode()
                    _toastMessage.value = err.localizedMessage
                }
        }
    }

    fun onAppForegroundChanged(inForeground: Boolean) {
        isAppInForeground = inForeground
        if (!inForeground) {
            heartbeatJob?.cancel()
            heartbeatJob = null
            return
        }
        if (heartbeatJob?.isActive == true) return
        heartbeatJob = viewModelScope.launch {
            while (isActive) {
                delay(30_000L)
                val device = resolveDeviceIntegrity()
                earnRepo.sendHeartbeat(30L, device)
                earnRepo.fetchDashboard(device).onSuccess {
                    _earnDashboard.value = it
                }
            }
        }
    }

    fun refreshEarnDashboard() {
        viewModelScope.launch {
            _isEarnBusy.value = true
            val device = resolveDeviceIntegrity()
            earnRepo.fetchDashboard(device)
                .onSuccess { _earnDashboard.value = it }
                .onFailure { e ->
                    Log.w(TAG, "Earn dashboard load error", e)
                }
            _isEarnBusy.value = false
        }
    }

    fun refreshAdminEarnOverview() {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            _isEarnBusy.value = true
            earnRepo.fetchAdminOverview()
                .onSuccess { _earnAdminOverview.value = it }
                .onFailure { e -> _toastMessage.value = e.localizedMessage }
            _isEarnBusy.value = false
        }
    }

    fun adminUpdateEarnConfig(config: EarnProgramConfig) {
        viewModelScope.launch {
            _isEarnBusy.value = true
            earnRepo.adminUpdateConfig(config)
                .onSuccess {
                    _toastMessage.value = "تم تحديث إعدادات برنامج اربح معنا"
                    earnRepo.fetchAdminOverview().onSuccess { _earnAdminOverview.value = it }
                    refreshEarnDashboard()
                }
                .onFailure { _toastMessage.value = it.localizedMessage }
            _isEarnBusy.value = false
        }
    }

    fun adminReviewEarnDevice(deviceFingerprint: String, decision: String, note: String) {
        viewModelScope.launch {
            _isEarnBusy.value = true
            earnRepo.adminReviewDevice(deviceFingerprint, decision, note)
                .onSuccess {
                    _toastMessage.value = "تم تحديث حالة الجهاز بنجاح"
                    earnRepo.fetchAdminOverview().onSuccess { _earnAdminOverview.value = it }
                    refreshEarnDashboard()
                }
                .onFailure { _toastMessage.value = it.localizedMessage }
            _isEarnBusy.value = false
        }
    }

    fun adminReviewEarnPayout(targetUid: String, approve: Boolean, note: String) {
        viewModelScope.launch {
            _isEarnBusy.value = true
            earnRepo.adminReviewPayout(targetUid, approve, note)
                .onSuccess {
                    _toastMessage.value = if (approve) {
                        "تم اعتماد المكافأة وإضافة النقاط إلى محفظة المستخدم"
                    } else {
                        "تم رفض طلب المكافأة وتسجيل السبب"
                    }
                    earnRepo.fetchAdminOverview().onSuccess { _earnAdminOverview.value = it }
                    refreshAccountingSync()
                    refreshEarnDashboard()
                }
                .onFailure { _toastMessage.value = it.localizedMessage }
            _isEarnBusy.value = false
        }
    }

    fun refreshAccountingSync() {
        viewModelScope.launch {
            _ledgerSyncState.value = LedgerSyncState.Checking
            backendRepo.fetchWalletAccountingSummary()
                .onSuccess { summary ->
                    _ledgerSyncState.value = LedgerSyncState.Synced(summary)
                }
                .onFailure { err ->
                    _ledgerSyncState.value = LedgerSyncState.Error(
                        err.localizedMessage ?: "Unable to sync Firebase ledger"
                    )
                }
        }
    }

    fun retryFeed() {
        _feedRefreshTrigger.value += 1
        refreshAccountingSync()
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    private fun resolveCurrentProfile(): UserProfile? {
        currentUserProfile.value?.let { return it }
        val authUser = auth.currentUser ?: return null
        val fallbackUsername = (authUser.email ?: "")
            .substringBefore("@")
            .lowercase()
            .replace(Regex("[^a-z0-9_]"), "_")
            .trim('_')
            .ifBlank { "creator_${authUser.uid.take(6)}" }
        return UserProfile(
            id = authUser.uid,
            userId = authUser.uid,
            username = fallbackUsername,
            displayName = authUser.displayName?.ifBlank { fallbackUsername } ?: fallbackUsername,
            avatarUrl = authUser.photoUrl?.toString().orEmpty()
        )
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun clearUploadState() {
        _uploadState.value = null
        _videoPrepLabel.value = null
    }

    fun setPreselectedStudioSound(sound: SoundTrack?) {
        _preselectedStudioSound.value = sound
    }

    fun consumePreselectedStudioSound() {
        _preselectedStudioSound.value = null
    }

    fun extractAndUseVideoSound(
        context: Context,
        video: VideoPost,
        customTitle: String = "",
        onReady: (SoundTrack) -> Unit
    ) {
        if (_soundExtractionProgress.value != null) return
        val appCtx = context.applicationContext
        viewModelScope.launch {
            _soundExtractionProgress.value = 2
            try {
                // 1. Reuse existing standalone sound if this video already uses one
                if (video.soundId.isNotBlank()) {
                    val existingInMemory = sounds.value.firstOrNull { it.id == video.soundId && it.audioUrl.isNotBlank() }
                    if (existingInMemory != null) {
                        _preselectedStudioSound.value = existingInMemory
                        _soundExtractionProgress.value = null
                        onReady(existingInMemory)
                        return@launch
                    }
                }

                // 2. Reuse previously extracted trend sound for the same source video
                val existingExtracted = videoRepo.findSoundForVideo(video.id)
                if (existingExtracted != null && existingExtracted.audioUrl.isNotBlank()) {
                    _preselectedStudioSound.value = existingExtracted
                    _soundExtractionProgress.value = null
                    onReady(existingExtracted)
                    return@launch
                }

                // 3. Extract AAC (.m4a) audio on-device from the published video via Media3
                val extractedRes = VyoraAudioExtractor.extractAudioFromVideoUrl(
                    context = appCtx,
                    videoId = video.id,
                    videoUrl = video.videoUrl,
                    onProgress = { pct ->
                        _soundExtractionProgress.value = (pct * 0.72).toInt().coerceIn(2, 72)
                    }
                )
                if (extractedRes.isFailure) {
                    val reason = extractedRes.exceptionOrNull()?.localizedMessage ?: "Error"
                    _toastMessage.value = appCtx.getString(R.string.sound_extract_failed_toast, reason)
                    return@launch
                }

                val extracted = extractedRes.getOrThrow()
                try {
                    _soundExtractionProgress.value = 80
                    val uploadedAudioUrl = storageRepo.uploadMediaFile(
                        userId = currentUserId,
                        folder = "sounds",
                        uri = extracted.audioUri,
                        extension = "m4a"
                    ).getOrElse { err ->
                        val reason = err.localizedMessage ?: "Upload failed"
                        _toastMessage.value = appCtx.getString(R.string.sound_extract_failed_toast, reason)
                        return@launch
                    }

                    _soundExtractionProgress.value = 92
                    val creatorTag = video.creatorUsername.ifBlank { "vyora" }
                    val fallbackTitle = video.soundTitle
                        .takeIf { it.isNotBlank() && !it.startsWith("Original Sound", ignoreCase = true) }
                        ?: "صوت @$creatorTag"
                    val finalTitle = customTitle.trim().ifBlank { fallbackTitle }.take(150)
                    val artistName = "@$creatorTag".take(120)

                    videoRepo.createSoundTrack(
                        title = finalTitle,
                        artist = artistName,
                        audioUrl = uploadedAudioUrl,
                        durationSec = extracted.durationSec,
                        isLicensed = true,
                        coverUrl = video.thumbnailUrl,
                        sourceVideoId = video.id,
                        sourceCreatorUsername = creatorTag,
                        initialUsesCount = 1L
                    ).onSuccess { newSoundId ->
                        val createdTrack = SoundTrack(
                            id = newSoundId,
                            title = finalTitle,
                            artist = artistName,
                            audioUrl = uploadedAudioUrl,
                            coverUrl = video.thumbnailUrl,
                            sourceVideoId = video.id,
                            sourceCreatorUsername = creatorTag,
                            durationSec = extracted.durationSec,
                            isLicensed = true,
                            creatorId = currentUserId,
                            usesCount = 1L
                        )
                        _preselectedStudioSound.value = createdTrack
                        _toastMessage.value = appCtx.getString(R.string.sound_extracted_ready_toast)
                        onReady(createdTrack)
                    }.onFailure { err ->
                        viewModelScope.launch {
                            smartStorageRepo?.purgeMediaUrlsImmediately(
                                urls = listOf(uploadedAudioUrl),
                                ownerUid = currentUserId,
                                isAdminActor = _isAdmin.value
                            )
                        }
                        val reason = err.localizedMessage ?: "Firestore error"
                        _toastMessage.value = appCtx.getString(R.string.sound_extract_failed_toast, reason)
                    }
                } finally {
                    runCatching { extracted.audioFile.delete() }
                }
            } finally {
                _soundExtractionProgress.value = null
            }
        }
    }

    private fun VideoComment.reactionSignature(): String =
        "$likeCount|$heartCount|$angryCount|$supportCount"

    fun observeComments(videoId: String): Flow<List<VideoComment>> =
        combine(videoRepo.observeComments(videoId), _optimisticCommentReactions) { list, overrides ->
            if (overrides.isEmpty()) list
            else list.map { c ->
                val ov = overrides[c.id]
                if (ov != null && (c.id in commentReactionInFlightIds || c.reactionSignature() == ov.first)) {
                    ov.second
                } else {
                    c
                }
            }
        }

    fun syncCommentReactions(videoId: String, commentIds: List<String>) {
        val cleanVideoId = videoId.trim()
        val distinct = commentIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanVideoId.isEmpty() || distinct.isEmpty()) return
        viewModelScope.launch {
            val fetched = videoRepo.fetchMyCommentReactions(cleanVideoId, distinct)
            _myCommentReactions.update { current ->
                val next = HashMap(current)
                for (cid in distinct) {
                    if (cid in commentReactionInFlightIds) continue
                    val value = fetched[cid]
                    if (value != null) next[cid] = value else next.remove(cid)
                }
                next
            }
        }
    }

    fun toggleCommentReaction(videoId: String, comment: VideoComment, reaction: CommentReactionType) {
        val cleanVideoId = videoId.trim()
        val cleanCommentId = comment.id.trim()
        if (cleanVideoId.isEmpty() || cleanCommentId.isEmpty()) return
        if (!commentReactionInFlightIds.add(cleanCommentId)) return
        val actor = resolveCurrentProfile() ?: run {
            commentReactionInFlightIds.remove(cleanCommentId)
            return
        }

        val previousReaction = _myCommentReactions.value[cleanCommentId]
        val (optimisticComment, optimisticReaction) = FeedInteractionReducer.computeCommentReactionCounts(
            comment = comment,
            previousReaction = previousReaction,
            clickedReaction = reaction
        )
        val baseSig = comment.reactionSignature()
        _myCommentReactions.update { current ->
            val next = HashMap(current)
            if (optimisticReaction != null) next[cleanCommentId] = optimisticReaction else next.remove(cleanCommentId)
            next
        }
        _optimisticCommentReactions.update { current ->
            current + (cleanCommentId to (baseSig to optimisticComment))
        }

        viewModelScope.launch {
            try {
                videoRepo.toggleCommentReaction(cleanVideoId, comment, reaction, actor)
                    .onSuccess { serverReaction ->
                        _myCommentReactions.update { current ->
                            val next = HashMap(current)
                            if (serverReaction != null) next[cleanCommentId] = serverReaction else next.remove(cleanCommentId)
                            next
                        }
                    }
                    .onFailure { err ->
                        _myCommentReactions.update { current ->
                            val next = HashMap(current)
                            if (previousReaction != null) next[cleanCommentId] = previousReaction else next.remove(cleanCommentId)
                            next
                        }
                        _optimisticCommentReactions.update { it - cleanCommentId }
                        _toastMessage.value = err.localizedMessage
                    }
            } finally {
                commentReactionInFlightIds.remove(cleanCommentId)
            }
        }
    }

    fun observeFollowers(userId: String): Flow<List<FollowEdge>> =
        if (userId.isBlank()) flowOf(emptyList()) else userRepo.observeFollowers(userId)

    fun observeFollowing(userId: String): Flow<List<FollowEdge>> =
        if (userId.isBlank()) flowOf(emptyList()) else userRepo.observeFollowing(userId)

    fun observeUserReposts(userId: String): Flow<List<VideoPost>> =
        if (userId.isBlank()) flowOf(emptyList())
        else combine(videoRepo.observeUserRepostedVideos(userId), _optimisticLikes) { videos, overrides ->
            FeedInteractionReducer.applyOptimisticLikesToVideos(videos, overrides)
        }

    val vyoraChatPresences: StateFlow<List<VyoraChatPresence>> = chatRepo.observeVyoraChatPresences()
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    fun observeMessages(conversationId: String) = chatRepo.observeMessages(conversationId, currentUserId)
    fun observePublicRoomMessages(roomId: String): Flow<List<VyoraPublicRoomMessage>> =
        chatRepo.observePublicRoomMessages(roomId)

    fun sendPublicRoomMessage(
        roomId: String,
        senderName: String,
        senderAvatarUrl: String,
        text: String,
        replyToMessageId: String = "",
        replyToSenderName: String = "",
        replyToText: String = "",
        replyToType: String = "text",
        mentionedUserIds: List<String> = emptyList(),
        mentionedNames: List<String> = emptyList()
    ) {
        val actor = resolveCurrentProfile()
        val resolvedName = senderName.trim()
            .ifBlank { actor?.displayName.orEmpty() }
            .ifBlank { actor?.username.orEmpty() }
            .ifBlank { "عضو فيورا" }
        val resolvedAvatar = senderAvatarUrl.trim().let { raw ->
            if (raw.startsWith("https://")) raw else actor?.avatarUrl.orEmpty()
        }
        val filtered = filterProfanity(text.trim())
        if (filtered.isBlank()) return
        val filteredReplyText = filterProfanity(replyToText.trim())
        viewModelScope.launch {
            chatRepo.sendPublicRoomMessage(
                roomId = roomId,
                senderName = resolvedName,
                senderAvatarUrl = resolvedAvatar,
                text = filtered,
                replyToMessageId = replyToMessageId,
                replyToSenderName = replyToSenderName,
                replyToText = filteredReplyText,
                replyToType = replyToType,
                mentionedUserIds = mentionedUserIds,
                mentionedNames = mentionedNames
            ).onFailure { err ->
                _toastMessage.value = err.localizedMessage
            }
        }
    }

    fun togglePublicRoomMessageLike(roomId: String, messageId: String) {
        viewModelScope.launch {
            chatRepo.togglePublicRoomMessageLike(roomId, messageId).onFailure { err ->
                _toastMessage.value = err.localizedMessage
            }
        }
    }

    suspend fun uploadVyoraChatAvatarIfNeeded(rawUri: String): String {
        val clean = rawUri.trim()
        if (clean.startsWith("https://")) return clean
        if (clean.startsWith("content://") || clean.startsWith("file://")) {
            val uid = currentUserId
            if (uid.isNotBlank()) {
                val uploaded = storageRepo.uploadMediaFile(uid, "chat_avatars", Uri.parse(clean), "jpg")
                if (uploaded.isSuccess) {
                    val url = uploaded.getOrNull().orEmpty().trim()
                    if (url.startsWith("https://")) return url
                }
            }
        }
        return currentUserProfile.value?.avatarUrl.orEmpty().trim().takeIf { it.startsWith("https://") } ?: ""
    }

    suspend fun updateVyoraChatPresence(
        roomId: String,
        displayName: String,
        avatarUrl: String,
        inChat: Boolean
    ) {
        if (currentUserId.isBlank()) return
        val profile = resolveCurrentProfile()
        val resolvedName = displayName.trim()
            .ifBlank { profile?.displayName.orEmpty() }
            .ifBlank { profile?.username.orEmpty() }
            .ifBlank { "عضو فيورا" }
        val resolvedAvatar = avatarUrl.trim().let { raw ->
            if (raw.startsWith("https://")) raw else profile?.avatarUrl.orEmpty()
        }
        chatRepo.updateVyoraChatPresence(
            displayName = resolvedName,
            username = profile?.username.orEmpty(),
            avatarUrl = resolvedAvatar,
            isVerified = profile?.isVerified == true,
            inChat = inChat,
            currentRoomId = roomId
        )
    }

    fun leaveVyoraChatPresence(roomId: String, displayName: String, avatarUrl: String) {
        if (currentUserId.isBlank()) return
        val profile = resolveCurrentProfile()
        val resolvedName = displayName.trim()
            .ifBlank { profile?.displayName.orEmpty() }
            .ifBlank { "عضو فيورا" }
        val resolvedAvatar = avatarUrl.trim().let { raw ->
            if (raw.startsWith("https://")) raw else profile?.avatarUrl.orEmpty()
        }
        viewModelScope.launch(kotlinx.coroutines.NonCancellable) {
            chatRepo.updateVyoraChatPresence(
                displayName = resolvedName,
                username = profile?.username.orEmpty(),
                avatarUrl = resolvedAvatar,
                isVerified = profile?.isVerified == true,
                inChat = false,
                currentRoomId = roomId
            )
        }
    }

    fun syncVyoraChatProfileToCloud(
        name: String,
        pseudonym: String,
        birthdate: String,
        age: Int,
        country: String,
        avatarUri: String,
        selectedRoomId: String
    ) {
        viewModelScope.launch {
            chatRepo.upsertVyoraChatUserProfile(
                name = name,
                pseudonym = pseudonym,
                birthdate = birthdate,
                age = age,
                country = country,
                avatarUri = avatarUri,
                selectedRoomId = selectedRoomId
            ).onSuccess {
                _toastMessage.value = appContext?.getString(R.string.vyora_chat_profile_saved_toast)
                    ?: "تم حفظ بيانات ملفك الشخصي في شات فيورا ✓"
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "تعذر حفظ الملف الشخصي"
            }
        }
    }

    fun observeVyoraPrivateMessages(chatId: String): Flow<List<VyoraPrivateMessage>> =
        chatRepo.observeVyoraPrivateMessages(chatId, currentUserId)

    suspend fun openVyoraPrivateChat(
        peerId: String,
        peerName: String,
        peerAvatarUrl: String,
        selfName: String,
        selfAvatarUrl: String
    ): String? {
        val cleanPeerId = peerId.trim()
        if (cleanPeerId.isBlank() || cleanPeerId == currentUserId) return null
        if (cleanPeerId in blockedIds.value) {
            _toastMessage.value = appContext?.getString(R.string.cannot_message_blocked_user)
                ?: "لا يمكن مراسلة مستخدم محظور"
            return null
        }
        return chatRepo.openVyoraPrivateChatWith(
            peerId = cleanPeerId,
            selfName = selfName,
            selfAvatarUrl = selfAvatarUrl,
            peerName = peerName,
            peerAvatarUrl = peerAvatarUrl
        ).onFailure { err ->
            _toastMessage.value = err.localizedMessage
        }.getOrNull()
    }

    fun sendVyoraPrivateMessage(
        chatId: String,
        participantIds: List<String>,
        senderName: String,
        senderAvatarUrl: String,
        type: String,
        text: String = "",
        mediaUri: Uri? = null,
        audioDurationMs: Long = 0L,
        replyToMessageId: String = "",
        replyToSenderName: String = "",
        replyToText: String = "",
        replyToType: String = "text",
        mentionedUserIds: List<String> = emptyList(),
        mentionedNames: List<String> = emptyList()
    ) {
        viewModelScope.launch {
            var mediaUrl = ""
            var tempVideoFile: File? = null
            try {
                if (mediaUri != null) {
                    val ext = when (type) {
                        "video" -> "mp4"
                        "audio" -> "m4a"
                        else -> "jpg"
                    }
                    val uploadSourceUri = if (type == "video" && appContext != null) {
                        val compressed = VyoraVideoCompressor.compressForUpload(
                            context = appContext,
                            inputUri = mediaUri,
                            targetShortSide = VyoraVideoCompressor.CHAT_SHORT_SIDE_PX,
                            targetBitrateBps = VyoraVideoCompressor.CHAT_TARGET_BITRATE_BPS
                        ).getOrNull()
                        tempVideoFile = compressed?.tempFile
                        compressed?.outputUri ?: mediaUri
                    } else {
                        mediaUri
                    }
                    val uploaded = storageRepo.uploadMediaFile(currentUserId, "vyora_chat_media", uploadSourceUri, ext)
                    if (uploaded.isFailure) {
                        _toastMessage.value = uploaded.exceptionOrNull()?.localizedMessage ?: "Media upload failed"
                        return@launch
                    }
                    mediaUrl = uploaded.getOrThrow()
                }
                chatRepo.sendVyoraPrivateMessage(
                    chatId = chatId,
                    participantIds = participantIds,
                    senderName = senderName,
                    senderAvatarUrl = senderAvatarUrl,
                    type = type,
                    text = if (type == "text") filterProfanity(text) else text,
                    mediaUrl = mediaUrl,
                    audioDurationMs = audioDurationMs,
                    replyToMessageId = replyToMessageId,
                    replyToSenderName = replyToSenderName,
                    replyToText = filterProfanity(replyToText),
                    replyToType = replyToType,
                    mentionedUserIds = mentionedUserIds,
                    mentionedNames = mentionedNames
                ).onFailure { err ->
                    if (mediaUrl.isNotBlank()) {
                        smartStorageRepo?.purgeMediaUrlsImmediately(
                            urls = listOf(mediaUrl),
                            ownerUid = currentUserId,
                            isAdminActor = _isAdmin.value
                        )
                    }
                    _toastMessage.value = err.localizedMessage
                }
            } finally {
                runCatching { tempVideoFile?.delete() }
            }
        }
    }

    fun toggleVyoraPrivateMessageLike(chatId: String, messageId: String) {
        viewModelScope.launch {
            chatRepo.toggleVyoraPrivateMessageLike(chatId, messageId).onFailure { err ->
                _toastMessage.value = err.localizedMessage
            }
        }
    }

    fun markVyoraPrivateChatRead(chatId: String) {
        viewModelScope.launch {
            chatRepo.markVyoraPrivateChatRead(chatId)
        }
    }

    fun clearVyoraPrivateChat(chatId: String) {
        viewModelScope.launch {
            chatRepo.clearVyoraPrivateChatForMe(chatId)
                .onSuccess {
                    _toastMessage.value = appContext?.getString(R.string.vyora_chat_cleared_toast)
                        ?: "تم مسح محتوى الشات لديك"
                }
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage
                }
        }
    }

    fun submitVyoraChatReport(
        reportedUserId: String,
        reportedUsername: String,
        reason: String,
        details: String = "",
        chatId: String = ""
    ) {
        val actorName = currentUserProfile.value?.username?.ifBlank { currentUserProfile.value?.displayName.orEmpty() }
            ?: "عضو فيورا"
        viewModelScope.launch {
            chatRepo.submitVyoraChatReport(
                reporterUsername = actorName,
                reportedUserId = reportedUserId,
                reportedUsername = reportedUsername,
                reason = reason,
                details = details,
                chatId = chatId
            ).onSuccess {
                _toastMessage.value = appContext?.getString(R.string.report_submitted)
                    ?: "تم إرسال البلاغ بنجاح"
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage
            }
        }
    }

    fun adminSetUserVyoraRank(targetUserId: String, rank: Int) {
        viewModelScope.launch {
            chatRepo.adminUpdateUserRank(targetUserId, rank)
                .onSuccess {
                    _toastMessage.value = appContext?.getString(R.string.admin_rank_updated_toast, VyoraRankDefaults.normalizeRank(rank))
                        ?: "تم تحديث الرتبة بنجاح"
                }
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage
                }
        }
    }

    fun adminSaveVyoraRankConfigs(configs: List<VyoraRankConfig>) {
        viewModelScope.launch {
            chatRepo.adminSaveVyoraRankConfigs(configs)
                .onSuccess {
                    _toastMessage.value = appContext?.getString(R.string.admin_ranks_config_saved_toast)
                        ?: "تم حفظ صلاحيات الرتب (1-20)"
                }
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage
                }
        }
    }

    fun adminUpdateChatMessageEditWindow(minutes: Long) {
        viewModelScope.launch {
            walletAdminRepo.adminUpdateChatMessageEditWindow(minutes)
                .onSuccess {
                    _toastMessage.value = "تم تحديث مهلة تعديل رسائل الشات إلى $minutes دقيقة ✓"
                }
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage
                }
        }
    }

    fun editPublicRoomMessage(roomId: String, messageId: String, newText: String, allowedWindowMinutes: Long = 15L) {
        viewModelScope.launch {
            chatRepo.editPublicRoomMessage(roomId, messageId, newText, allowedWindowMinutes)
                .onSuccess {
                    _toastMessage.value = "تم تعديل الرسالة بنجاح ✓"
                }
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "فشل تعديل الرسالة"
                }
        }
    }

    fun editVyoraPrivateMessage(chatId: String, messageId: String, newText: String, allowedWindowMinutes: Long = 15L) {
        viewModelScope.launch {
            chatRepo.editVyoraPrivateMessage(chatId, messageId, newText, allowedWindowMinutes)
                .onSuccess {
                    _toastMessage.value = "تم تعديل الرسالة الخاصة بنجاح ✓"
                }
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "فشل تعديل الرسالة"
                }
        }
    }

    fun adminResolveVyoraChatReport(
        reportId: String,
        newStatus: String,
        banUser: Boolean = false,
        reportedUserId: String = ""
    ) {
        viewModelScope.launch {
            chatRepo.adminResolveVyoraChatReport(reportId, newStatus)
                .onSuccess {
                    if (banUser && reportedUserId.isNotBlank()) {
                        adminSetUserBanned(reportedUserId, true)
                    }
                    _toastMessage.value = "تم تحديث حالة البلاغ ✓"
                }
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage
                }
        }
    }

    fun observeLiveComments(streamId: String) = liveRepo.observeLiveComments(streamId)
    fun observeLiveGifts(streamId: String): Flow<List<LiveGift>> = liveRepo.observeLiveGifts(streamId)
    fun observeLiveStream(streamId: String) = liveRepo.observeStream(streamId)
    fun observeActiveBattle(streamId: String) = liveRepo.observeActiveBattle(streamId)

    fun observeIncomingBattleInvites(): Flow<List<LiveBattleInvite>> =
        if (currentUserId.isBlank()) flowOf(emptyList())
        else liveRepo.observeIncomingBattleInvites(currentUserId)

    fun observeAcceptedSentBattleInvites(): Flow<List<LiveBattleInvite>> =
        if (currentUserId.isBlank()) flowOf(emptyList())
        else liveRepo.observeAcceptedSentBattleInvites(currentUserId)

    fun startLiveBattle(
        streamId: String,
        host2Id: String,
        host2Username: String,
        host2AvatarUrl: String,
        durationSec: Long = LiveBattle.DEFAULT_DURATION_SEC,
        host2StreamId: String = ""
    ) {
        viewModelScope.launch {
            val user = resolveCurrentProfile() ?: return@launch
            settledBattleIds.clear()
            battleTapBatcher.reset()
            _battlePendingTaps.value = emptyMap()
            liveRepo.startBattle(
                streamId = streamId,
                host1 = user,
                host2Id = host2Id,
                host2Username = host2Username,
                host2AvatarUrl = host2AvatarUrl,
                durationSec = durationSec,
                host2StreamId = host2StreamId
            ).onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "تعذر بدء التحدي"
            }
        }
    }

    fun sendLiveBattleInvite(
        battleStreamId: String,
        toUserId: String,
        toUsername: String,
        toAvatarUrl: String,
        toStreamId: String = "",
        durationSec: Long = LiveBattle.DEFAULT_DURATION_SEC
    ) {
        viewModelScope.launch {
            val user = resolveCurrentProfile() ?: return@launch
            liveRepo.sendBattleInvite(
                battleStreamId = battleStreamId,
                fromHost = user,
                toUserId = toUserId,
                toUsername = toUsername,
                toAvatarUrl = toAvatarUrl,
                toStreamId = toStreamId,
                durationSec = durationSec
            ).onSuccess {
                _toastMessage.value = appContext?.getString(R.string.pk_battle_invite_sent, toUsername)
                    ?: "تم إرسال دعوة التحدي إلى @$toUsername"
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "تعذر إرسال دعوة التحدي"
            }
        }
    }

    fun respondToLiveBattleInvite(
        invite: LiveBattleInvite,
        accept: Boolean,
        myCurrentStreamId: String = "",
        onJoinHostRoom: ((String) -> Unit)? = null
    ) {
        viewModelScope.launch {
            liveRepo.respondToBattleInvite(
                invite = invite,
                accept = accept,
                myCurrentStreamId = myCurrentStreamId
            ).onSuccess {
                if (accept && myCurrentStreamId.isBlank() && invite.toStreamId.isBlank()) {
                    onJoinHostRoom?.invoke(invite.battleStreamId)
                }
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "تعذر الرد على دعوة التحدي"
            }
        }
    }

    private val handlingInviteIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    fun handleAcceptedSentBattleInvite(invite: LiveBattleInvite, activeStream: LiveStream?) {
        if (!handlingInviteIds.add(invite.id)) return
        viewModelScope.launch {
            try {
                val user = resolveCurrentProfile() ?: return@launch
                if (invite.toStreamId.isBlank() && activeStream != null &&
                    invite.toUserId !in activeStream.coHostIds &&
                    activeStream.coHostIds.size < LiveStream.MAX_CO_HOSTS
                ) {
                    liveRepo.approveCoHost(
                        streamId = invite.battleStreamId,
                        targetUserId = invite.toUserId,
                        targetUsername = invite.toUsername,
                        targetAvatarUrl = invite.toAvatarUrl,
                        hostActor = user,
                        audioOnly = false
                    )
                }
                liveRepo.startBattle(
                    streamId = invite.battleStreamId,
                    host1 = user,
                    host2Id = invite.toUserId,
                    host2Username = invite.toUsername,
                    host2AvatarUrl = invite.toAvatarUrl,
                    durationSec = invite.durationSec,
                    host2StreamId = invite.toStreamId
                )
                liveRepo.clearAcceptedBattleInvite(invite.id)
            } finally {
                handlingInviteIds.remove(invite.id)
            }
        }
    }

    private val battleTapBatcher = BattleTapBatcher(minTapGapMs = 35L, maxBatchSize = 50)
    private val _battlePendingTaps = MutableStateFlow<Map<String, Pair<Long, Long>>>(emptyMap())
    val battlePendingTaps: StateFlow<Map<String, Pair<Long, Long>>> = _battlePendingTaps.asStateFlow()
    private var tapFlushJob: Job? = null
    private var tapFlushBattleKey: String = ""

    fun sendBattleTap(streamId: String, battleId: String, isHost1: Boolean) {
        if (streamId.isBlank() || battleId.isBlank()) return
        val accepted = battleTapBatcher.recordTap(isHost1 = isHost1)
        if (!accepted) return

        val pending1 = battleTapBatcher.pendingTotal(true)
        val pending2 = battleTapBatcher.pendingTotal(false)
        _battlePendingTaps.update { current ->
            current + (battleId to (pending1 to pending2))
        }

        val key = "$streamId|$battleId"
        if (tapFlushBattleKey != key || tapFlushJob?.isActive != true) {
            tapFlushBattleKey = key
            tapFlushJob?.cancel()
            tapFlushJob = viewModelScope.launch {
                while (true) {
                    kotlinx.coroutines.delay(220L)
                    val batch1 = battleTapBatcher.drainBatch(true)
                    val batch2 = battleTapBatcher.drainBatch(false)
                    if (batch1 == 0L && batch2 == 0L) {
                        _battlePendingTaps.update { it - battleId }
                        break
                    }
                    if (batch1 > 0L) {
                        liveRepo.sendTapBatch(streamId, battleId, isHost1 = true, tapCount = batch1)
                    }
                    if (batch2 > 0L) {
                        liveRepo.sendTapBatch(streamId, battleId, isHost1 = false, tapCount = batch2)
                    }
                    val rem1 = battleTapBatcher.pendingTotal(true)
                    val rem2 = battleTapBatcher.pendingTotal(false)
                    _battlePendingTaps.update { current ->
                        if (rem1 == 0L && rem2 == 0L) current - battleId
                        else current + (battleId to (rem1 to rem2))
                    }
                }
            }
        }
    }

    private val settledBattleIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    fun settleLiveBattleResult(streamId: String, battle: LiveBattle) {
        if (streamId.isBlank() || battle.id.isBlank()) return
        if (!settledBattleIds.add(battle.id)) return
        viewModelScope.launch {
            liveRepo.settleBattleResult(streamId, battle)
                .onFailure { settledBattleIds.remove(battle.id) }
        }
    }

    fun endLiveBattle(
        streamId: String,
        battleId: String,
        winnerId: String,
        host2StreamId: String = ""
    ) {
        viewModelScope.launch {
            battleTapBatcher.reset()
            _battlePendingTaps.update { it - battleId }
            liveRepo.endBattle(
                streamId = streamId,
                battleId = battleId,
                winnerId = winnerId,
                host2StreamId = host2StreamId
            )
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> =
        if (userId.isBlank()) flowOf(null) else userRepo.observeUser(userId)

    suspend fun fetchVideoByIdCached(videoId: String): VideoPost? {
        val cleanId = videoId.trim()
        if (cleanId.isEmpty()) return null
        val inFeed = (feedVideos.value as? UiState.Success)?.data?.firstOrNull { it.id == cleanId }
        if (inFeed != null) return inFeed
        val inBookmarks = bookmarkedVideos.value.firstOrNull { it.id == cleanId }
        if (inBookmarks != null) return inBookmarks
        val inAdmin = adminVideos.value.firstOrNull { it.id == cleanId }
        if (inAdmin != null) return inAdmin
        return videoRepo.fetchVideoByIdAnyStatus(cleanId).getOrNull()
    }

    fun observeProfileVideos(userId: String): Flow<List<VideoPost>> =
        combine(videoRepo.observeUserVideos(userId), feedVideos, _optimisticLikes) { userDocs, feedState, overrides ->
            val feedMatches = ((feedState as? UiState.Success)?.data ?: emptyList())
                .filter { it.userId == userId }
            val merged = (userDocs + feedMatches)
                .distinctBy { it.id }
                .sortedByDescending { it.createdAt?.seconds ?: 0L }
            FeedInteractionReducer.applyOptimisticLikesToVideos(merged, overrides)
        }.catch { err ->
            if (err is CancellationException) throw err
            emit(emptyList())
        }

    fun searchCloudAudioLibrary(
        query: String,
        category: CloudSongCategory = _selectedAudioCategory.value
    ) {
        _selectedAudioCategory.value = category
        cloudAudioSearchJob?.cancel()
        cloudAudioSearchJob = viewModelScope.launch {
            _isLoadingCloudAudio.value = true
            _cloudAudioError.value = null
            CloudAudioRepository.fetchTrendingCloudAudio(query = query, category = category)
                .onSuccess { list ->
                    _cloudAudioTracks.value = list
                }
                .onFailure { err ->
                    _cloudAudioError.value = err.localizedMessage ?: "تعذر تحميل مكتبة الأغاني السحابية"
                }
            _isLoadingCloudAudio.value = false
        }
    }

    suspend fun isVideoLiked(videoId: String): Boolean = videoRepo.isVideoLikedByMe(videoId)

    fun syncLikesForVideos(videoIds: List<String>) {
        val cleanIds = videoIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanIds.isEmpty()) return
        viewModelScope.launch {
            val liked = videoRepo.fetchLikedVideoIds(cleanIds)
            _likedVideoIds.update { current ->
                FeedInteractionReducer.syncLikedVideoIds(
                    currentIds = current,
                    fetchedIds = cleanIds,
                    likedInFeed = liked,
                    inFlightIds = likingInFlightIds
                )
            }
        }
    }

    fun toggleLike(video: VideoPost, likeOnly: Boolean = false) {
        val actor = resolveCurrentProfile() ?: return
        val vid = video.id.trim()
        if (vid.isEmpty() || vid in likingInFlightIds) return
        val currentlyLiked = vid in _likedVideoIds.value
        if (likeOnly && currentlyLiked) return

        val rawServerCount = ((rawFeedVideos.value as? UiState.Success)?.data?.firstOrNull { it.id == vid }?.likesCount)
            ?: _optimisticLikes.value[vid]?.baseServerCount
            ?: video.likesCount
        val optimistic = FeedInteractionReducer.computeOptimisticLike(
            currentDisplayedCount = video.likesCount,
            baseServerCount = rawServerCount,
            currentlyLiked = currentlyLiked,
            likeOnly = likeOnly
        ) ?: return

        likingInFlightIds.add(vid)
        _likedVideoIds.update { current ->
            if (optimistic.liked) current + vid else current - vid
        }
        _optimisticLikes.update { current ->
            current + (vid to optimistic)
        }

        viewModelScope.launch {
            try {
                videoRepo.toggleLike(video, actor)
                    .onSuccess { confirmedLiked ->
                        _likedVideoIds.update { current ->
                            if (confirmedLiked) current + vid else current - vid
                        }
                        if (confirmedLiked != optimistic.liked) {
                            val reconciledTarget = if (confirmedLiked) {
                                (rawServerCount + 1L)
                            } else {
                                (rawServerCount - 1L).coerceAtLeast(0L)
                            }
                            _optimisticLikes.update { current ->
                                current + (vid to OptimisticLikeState(confirmedLiked, rawServerCount, reconciledTarget))
                            }
                        }
                    }
                    .onFailure { err ->
                        _likedVideoIds.update { current ->
                            if (currentlyLiked) current + vid else current - vid
                        }
                        _optimisticLikes.update { current -> current - vid }
                        _toastMessage.value = err.localizedMessage
                    }
            } finally {
                likingInFlightIds.remove(vid)
            }
        }
    }

    fun toggleBookmark(videoId: String) {
        viewModelScope.launch {
            videoRepo.toggleBookmark(videoId).onFailure {
                _toastMessage.value = it.localizedMessage
            }
        }
    }

    fun toggleRepost(video: VideoPost) {
        val actor = resolveCurrentProfile() ?: run {
            _toastMessage.value = "Please sign in first."
            return
        }
        viewModelScope.launch {
            videoRepo.toggleRepost(video, actor).onSuccess { nowReposted ->
                val msg = appContext?.let { ctx ->
                    ctx.getString(if (nowReposted) R.string.repost_added_toast else R.string.repost_removed_toast)
                } ?: if (nowReposted) "Video reposted" else "Repost removed"
                _toastMessage.value = msg
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage
            }
        }
    }

    fun consumeCompletedDownload() {
        _completedDownloadResult.value = null
    }

    fun downloadWatermarkedVideo(context: Context, video: VideoPost) {
        if (_downloadProgress.value != null) return
        val appCtx = context.applicationContext
        _activeDownloadVideoId.value = video.id
        _downloadProgress.value = 1
        viewModelScope.launch {
            try {
                VideoWatermarkDownloader.downloadWithWatermark(
                    context = appCtx,
                    video = video,
                    onProgress = { pct -> _downloadProgress.value = pct }
                ).onSuccess { result ->
                    val successMsg = appCtx.getString(R.string.watermark_saved_success)
                    _toastMessage.value = successMsg
                    _completedDownloadResult.value = result
                    LocalNotificationHelper.showNotification(
                        context = appCtx,
                        id = ("wm_${video.id}").hashCode(),
                        title = "VYORA",
                        body = successMsg
                    )
                }.onFailure { err ->
                    _toastMessage.value = appCtx.getString(
                        R.string.watermark_download_failed,
                        err.localizedMessage ?: "Error"
                    )
                }
            } finally {
                _activeDownloadVideoId.value = null
                _downloadProgress.value = null
            }
        }
    }

    fun publishStoryFromVideo(
        context: Context,
        video: VideoPost,
        onComplete: (Boolean) -> Unit = {}
    ) {
        val actor = resolveCurrentProfile() ?: run {
            _toastMessage.value = "Please sign in first."
            onComplete(false)
            return
        }
        val appCtx = context.applicationContext
        val mediaUrl = video.videoUrl.trim()
        if (mediaUrl.isBlank()) {
            _toastMessage.value = appCtx.getString(R.string.story_video_load_error)
            onComplete(false)
            return
        }
        viewModelScope.launch {
            _isPublishingStory.value = true
            val result = videoRepo.publishStory(
                actor = actor,
                mediaUrl = mediaUrl,
                thumbnailUrl = video.thumbnailUrl,
                caption = video.caption,
                sourceVideoId = video.id,
                durationSec = video.durationSec,
                mediaType = "video"
            )
            _isPublishingStory.value = false
            result.onSuccess {
                _toastMessage.value = appCtx.getString(R.string.story_published_toast)
                onComplete(true)
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "Failed to share story"
                onComplete(false)
            }
        }
    }

    fun markStoryViewed(storyId: String) {
        viewModelScope.launch {
            videoRepo.markStoryViewed(storyId)
        }
    }

    fun deleteStory(storyId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            videoRepo.deleteStory(storyId)
                .onSuccess { deletedStory ->
                    if (deletedStory != null) {
                        smartStorageRepo?.purgeMediaUrlsImmediately(
                            urls = listOf(deletedStory.mediaUrl, deletedStory.thumbnailUrl),
                            ownerUid = deletedStory.userId.ifBlank { currentUserId },
                            isAdminActor = _isAdmin.value
                        )
                    }
                    _toastMessage.value = appContext?.getString(R.string.story_deleted_toast)
                        ?: "تم حذف القصة نهائياً ✓"
                    onDeleted()
                }
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "تعذر حذف القصة"
                }
        }
    }

    suspend fun fetchAgoraLiveSession(streamId: String): Result<AgoraLiveSession> =
        backendRepo.fetchAgoraLiveSession(streamId)

    fun observeOutboundLivePeers(streamId: String, broadcasterId: String): Flow<List<LivePeerSignaling>> =
        liveRepo.observeOutboundPeers(streamId, broadcasterId)

    fun observeInboundLivePeers(streamId: String, receiverId: String): Flow<List<LivePeerSignaling>> =
        liveRepo.observeInboundPeers(streamId, receiverId)

    suspend fun ensureLiveSpeakerReceiverSlot(
        streamId: String,
        broadcasterId: String,
        forceReset: Boolean = false
    ) {
        val uname = resolveCurrentProfile()?.username ?: "viewer_${currentUserId.take(6)}"
        val first = liveRepo.ensureSpeakerReceiverSlot(streamId, broadcasterId, uname, forceReset = forceReset)
        if (first.isFailure) {
            kotlinx.coroutines.delay(300L)
            liveRepo.ensureSpeakerReceiverSlot(streamId, broadcasterId, uname, forceReset = forceReset)
        }
    }

    suspend fun publishLiveHostOffer(
        streamId: String,
        peerDocId: String,
        offerSdp: String,
        sessionNonce: String = ""
    ) {
        val first = liveRepo.publishHostOffer(streamId, peerDocId, offerSdp, sessionNonce)
        if (first.isFailure) {
            kotlinx.coroutines.delay(250L)
            liveRepo.publishHostOffer(streamId, peerDocId, offerSdp, sessionNonce)
        }
    }

    suspend fun publishLiveViewerAnswer(
        streamId: String,
        peerDocId: String,
        answerSdp: String,
        sessionNonce: String = ""
    ) {
        val first = liveRepo.publishViewerAnswer(streamId, peerDocId, answerSdp, sessionNonce)
        if (first.isFailure) {
            kotlinx.coroutines.delay(250L)
            liveRepo.publishViewerAnswer(streamId, peerDocId, answerSdp, sessionNonce)
        }
    }

    suspend fun appendLiveIceCandidate(
        streamId: String,
        peerDocId: String,
        fromHost: Boolean,
        candidate: IceCandidatePayload
    ) {
        val first = liveRepo.appendIceCandidate(streamId, peerDocId, fromHost, candidate)
        if (first.isFailure) {
            kotlinx.coroutines.delay(200L)
            liveRepo.appendIceCandidate(streamId, peerDocId, fromHost, candidate)
        }
    }

    fun removeLivePeerSlot(streamId: String, peerDocId: String) {
        viewModelScope.launch {
            liveRepo.removePeerSlot(streamId, peerDocId)
        }
    }

    fun removeAllInboundLivePeersForMe(streamId: String) {
        viewModelScope.launch {
            liveRepo.removeAllInboundPeersForReceiver(streamId, currentUserId)
        }
    }

    fun removeAllOutboundLivePeersForMe(streamId: String) {
        viewModelScope.launch {
            liveRepo.removeAllOutboundPeersForBroadcaster(streamId, currentUserId)
        }
    }

    fun requestJoinLiveAsSpeaker(streamId: String) {
        val actor = resolveCurrentProfile() ?: return
        viewModelScope.launch {
            liveRepo.requestToJoinAsSpeaker(streamId, actor, audioOnly = false)
                .onSuccess {
                    _toastMessage.value = appContext?.getString(R.string.live_request_sent_toast)
                        ?: "تم إرسال طلب الانضمام للمضيف"
                }
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "تعذر إرسال طلب الانضمام"
                }
        }
    }

    fun requestJoinLiveAsAudioCaller(streamId: String) {
        val actor = resolveCurrentProfile() ?: return
        viewModelScope.launch {
            liveRepo.requestToJoinAsAudioCaller(streamId, actor)
                .onSuccess {
                    _toastMessage.value = appContext?.getString(R.string.live_audio_request_sent_toast)
                        ?: "تم إرسال طلب المداخلة الصوتية للمذيع"
                }
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "تعذر إرسال طلب المداخلة الصوتية"
                }
        }
    }

    fun setLiveAudioCallInSettings(
        streamId: String,
        allowAudioCallIns: Boolean,
        hostAskingAudioInput: Boolean
    ) {
        viewModelScope.launch {
            liveRepo.setAudioCallInSettings(streamId, allowAudioCallIns, hostAskingAudioInput)
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "تعذر تحديث إعدادات المداخلات الصوتية"
                }
        }
    }

    fun cancelLiveSpeakerRequest(streamId: String) {
        viewModelScope.launch {
            liveRepo.cancelSpeakerRequest(streamId)
        }
    }

    fun declineLiveSpeakerRequest(streamId: String, targetUserId: String) {
        viewModelScope.launch {
            liveRepo.declineSpeakerRequest(streamId, targetUserId)
        }
    }

    fun approveLiveCoHost(
        streamId: String,
        targetUserId: String,
        targetUsername: String,
        asAudioOnly: Boolean? = null
    ) {
        val targetAvatar = activeUsers.value.firstOrNull { it.resolvedUserId() == targetUserId }?.avatarUrl.orEmpty()
        viewModelScope.launch {
            liveRepo.approveCoHost(
                streamId = streamId,
                targetUserId = targetUserId,
                targetUsername = targetUsername,
                targetAvatarUrl = targetAvatar,
                hostActor = resolveCurrentProfile(),
                audioOnly = asAudioOnly
            ).onFailure { err ->
                val msg = if (err.message == "MAX_SPEAKERS_REACHED") {
                    appContext?.getString(R.string.live_max_speakers_reached) ?: "الحد الأقصى ٤ متحدثين"
                } else {
                    err.localizedMessage ?: "تعذر قبول المشارك"
                }
                _toastMessage.value = msg
            }
        }
    }

    fun removeLiveCoHost(streamId: String, targetUserId: String) {
        viewModelScope.launch {
            liveRepo.removeCoHost(streamId, targetUserId)
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage
                }
        }
    }

    fun recordView(videoId: String) {
        viewModelScope.launch {
            backendRepo.recordVideoViewServer(videoId).onFailure {
                videoRepo.recordViewIfNew(videoId)
            }
        }
    }

    fun recordShare(video: VideoPost) {
        val actor = resolveCurrentProfile() ?: return
        viewModelScope.launch {
            videoRepo.recordShare(video, actor)
        }
    }

    fun addComment(
        video: VideoPost,
        text: String,
        parentCommentId: String = "",
        replyToUsername: String = ""
    ) {
        val actor = resolveCurrentProfile() ?: return
        val cleanText = filterProfanity(text.trim())
        viewModelScope.launch {
            videoRepo.addComment(video, actor, cleanText, parentCommentId, replyToUsername).onFailure {
                _toastMessage.value = it.localizedMessage
            }
        }
    }

    fun followOrUnfollowCreator(userId: String, username: String = "", avatarUrl: String = "") {
        val cleanId = userId.trim()
        if (cleanId.isEmpty() || cleanId == currentUserId) return
        val resolvedTarget = activeUsers.value.firstOrNull { it.resolvedUserId() == cleanId }
            ?: UserProfile(id = cleanId, userId = cleanId, username = username, avatarUrl = avatarUrl)
        followOrUnfollow(resolvedTarget)
    }

    fun followOrUnfollow(targetUser: UserProfile) {
        val actor = resolveCurrentProfile() ?: return
        val targetId = targetUser.resolvedUserId()
        if (targetId.isEmpty() || targetId == currentUserId || targetId in followingInFlightIds) return
        val currentlyFollowing = targetId in followingIds.value
        val optimisticFollowing = !currentlyFollowing

        followingInFlightIds.add(targetId)
        _optimisticFollows.update { current -> current + (targetId to optimisticFollowing) }

        viewModelScope.launch {
            try {
                val actionRes = if (currentlyFollowing) {
                    userRepo.unfollowUser(targetId).map { "unfollowed" }
                } else {
                    userRepo.followOrRequestUser(actor, targetUser)
                }
                actionRes.onSuccess { result ->
                    if (result == "requested") {
                        _optimisticFollows.update { current -> current - targetId }
                        _toastMessage.value = "Follow request sent"
                    }
                }.onFailure { err ->
                    _optimisticFollows.update { current -> current - targetId }
                    _toastMessage.value = err.localizedMessage
                }
            } finally {
                followingInFlightIds.remove(targetId)
            }
        }
    }

    fun respondToFollowRequest(request: FollowRequest, accept: Boolean) {
        val me = resolveCurrentProfile() ?: return
        viewModelScope.launch {
            userRepo.respondToFollowRequest(request, me, accept).onFailure {
                _toastMessage.value = it.localizedMessage
            }
        }
    }

    fun sendFriendRequest(targetUser: UserProfile) {
        val actor = resolveCurrentProfile() ?: return
        val targetId = targetUser.resolvedUserId().trim()
        if (targetId.isEmpty() || targetId == currentUserId || targetId in friendActionInFlightIds) return
        if (targetId in blockedIds.value) {
            _toastMessage.value = appContext?.getString(R.string.cannot_message_blocked_user)
                ?: "لا يمكن تنفيذ هذا الإجراء لمستخدم محظور"
            return
        }
        friendActionInFlightIds.add(targetId)
        viewModelScope.launch {
            try {
                userRepo.sendFriendRequest(actor, targetUser)
                    .onSuccess { status ->
                        _toastMessage.value = when (status) {
                            "accepted" -> appContext?.getString(R.string.friend_accepted_toast) ?: "أصبحتما أصدقاء الآن!"
                            "already_friends" -> appContext?.getString(R.string.friends_status_badge) ?: "أصدقاء ✓"
                            else -> appContext?.getString(R.string.friend_request_sent_toast) ?: "تم إرسال طلب الصداقة بنجاح"
                        }
                    }
                    .onFailure { err ->
                        _toastMessage.value = err.localizedMessage
                    }
            } finally {
                friendActionInFlightIds.remove(targetId)
            }
        }
    }

    fun cancelFriendRequest(targetUserId: String) {
        val cleanId = targetUserId.trim()
        if (cleanId.isEmpty() || cleanId == currentUserId || cleanId in friendActionInFlightIds) return
        friendActionInFlightIds.add(cleanId)
        viewModelScope.launch {
            try {
                userRepo.cancelFriendRequest(cleanId)
                    .onSuccess {
                        _toastMessage.value = appContext?.getString(R.string.friend_request_cancelled_toast)
                            ?: "تم إلغاء طلب الصداقة"
                    }
                    .onFailure { err ->
                        _toastMessage.value = err.localizedMessage
                    }
            } finally {
                friendActionInFlightIds.remove(cleanId)
            }
        }
    }

    fun respondToFriendRequest(request: FriendRequest, accept: Boolean) {
        val me = resolveCurrentProfile() ?: return
        val keyId = request.requesterId.ifBlank { request.id }
        if (keyId.isEmpty() || keyId in friendActionInFlightIds) return
        friendActionInFlightIds.add(keyId)
        viewModelScope.launch {
            try {
                userRepo.respondToFriendRequest(request, me, accept)
                    .onSuccess {
                        _toastMessage.value = if (accept) {
                            appContext?.getString(R.string.friend_accepted_toast) ?: "أصبحتما أصدقاء الآن!"
                        } else {
                            appContext?.getString(R.string.friend_rejected_toast) ?: "تم رفض طلب الصداقة"
                        }
                    }
                    .onFailure { err ->
                        _toastMessage.value = err.localizedMessage
                    }
            } finally {
                friendActionInFlightIds.remove(keyId)
            }
        }
    }

    fun removeFriend(targetUserId: String) {
        val cleanId = targetUserId.trim()
        if (cleanId.isEmpty() || cleanId == currentUserId || cleanId in friendActionInFlightIds) return
        friendActionInFlightIds.add(cleanId)
        viewModelScope.launch {
            try {
                userRepo.removeFriend(cleanId)
                    .onSuccess {
                        _toastMessage.value = appContext?.getString(R.string.friend_removed_toast)
                            ?: "تمت الإزالة من قائمة الأصدقاء"
                    }
                    .onFailure { err ->
                        _toastMessage.value = err.localizedMessage
                    }
            } finally {
                friendActionInFlightIds.remove(cleanId)
            }
        }
    }

    fun toggleBlockUser(targetUserId: String) {
        val blocked = targetUserId in blockedIds.value
        viewModelScope.launch {
            userRepo.toggleBlockUser(targetUserId, blocked).onFailure {
                _toastMessage.value = it.localizedMessage
            }
        }
    }

    fun refreshDrafts() {
        val store = draftStore ?: return
        viewModelScope.launch {
            _drafts.value = store.loadDrafts(currentUserId)
        }
    }

    fun openDraftInStudio(draft: VideoDraft) {
        _pendingDraftToEdit.value = draft
    }

    fun consumePendingDraftToEdit() {
        _pendingDraftToEdit.value = null
    }

    fun setStudioVideoUri(uri: Uri?) {
        _studioEditorState.update {
            it.copy(
                selectedVideoUri = uri,
                videoDurationMs = 0L,
                videoSegments = emptyList(),
                isExportingSegments = false,
                segmentExportProgress = 0
            )
        }
    }

    fun initStudioSegments(durationMs: Long) {
        if (durationMs <= 0L) return
        _studioEditorState.update { state ->
            val segments = if (state.videoSegments.isEmpty()) {
                VideoSegmentMath.initialSegment(durationMs)
            } else {
                state.videoSegments
            }
            val selectedDurMs = VideoSegmentMath.totalSelectedDurationMs(segments).takeIf { it > 0L } ?: durationMs
            state.copy(
                videoDurationMs = durationMs,
                videoSegments = segments,
                durationSec = (selectedDurMs / 1000L).coerceIn(1L, 300L)
            )
        }
    }

    fun updateStudioSegments(segments: List<VideoSegmentClip>) {
        _studioEditorState.update { state ->
            val selectedMs = VideoSegmentMath.totalSelectedDurationMs(segments)
            val resolvedSec = if (selectedMs > 0L) (selectedMs / 1000L).coerceIn(1L, 300L) else state.durationSec
            state.copy(
                videoSegments = segments,
                durationSec = resolvedSec
            )
        }
    }

    fun applyEditedSegmentsToStudio(context: Context) {
        val snapshot = _studioEditorState.value
        val sourceUri = snapshot.selectedVideoUri ?: return
        if (snapshot.isExportingSegments) return
        if (!VideoSegmentMath.needsSegmentExport(snapshot.videoSegments, snapshot.videoDurationMs)) return
        val appCtx = context.applicationContext
        _studioEditorState.update { it.copy(isExportingSegments = true, segmentExportProgress = 2) }
        viewModelScope.launch {
            val exportRes = VideoSegmentEditor.exportSelectedSegments(
                context = appCtx,
                sourceUri = sourceUri,
                segments = snapshot.videoSegments,
                onProgress = { pct ->
                    _studioEditorState.update { it.copy(segmentExportProgress = pct) }
                }
            )
            exportRes.onSuccess { exportedFile ->
                val newUri = Uri.fromFile(exportedFile)
                val newDurMs = VideoSegmentEditor.extractDurationMs(appCtx, newUri)
                    .takeIf { it > 0L }
                    ?: VideoSegmentMath.totalSelectedDurationMs(snapshot.videoSegments)
                _studioEditorState.update {
                    it.copy(
                        selectedVideoUri = newUri,
                        videoDurationMs = newDurMs,
                        videoSegments = VideoSegmentMath.initialSegment(newDurMs),
                        durationSec = (newDurMs / 1000L).coerceIn(1L, 300L),
                        isExportingSegments = false,
                        segmentExportProgress = 100
                    )
                }
                _toastMessage.value = appCtx.getString(R.string.studio_segment_applied_toast)
            }.onFailure { err ->
                _studioEditorState.update { it.copy(isExportingSegments = false, segmentExportProgress = 0) }
                _toastMessage.value = err.localizedMessage ?: "Failed to merge video segments"
            }
        }
    }

    fun setStudioCoverUri(uri: Uri?) {
        _studioEditorState.update { it.copy(selectedCoverUri = uri) }
    }

    fun setStudioSlideshowPhotos(uris: List<Uri>) {
        _studioEditorState.update { it.copy(selectedSlideshowPhotos = uris) }
    }

    fun setStudioSound(sound: SoundTrack?) {
        _studioEditorState.update { it.copy(selectedSound = sound) }
    }

    fun startDuetForVideo(video: VideoPost) {
        _uploadState.value = null
        _videoPrepLabel.value = null
        val linkedSound = if (video.soundTitle.isNotBlank() && video.soundId.isNotBlank()) {
            SoundTrack(
                id = video.soundId,
                title = video.soundTitle,
                artist = video.creatorUsername.ifBlank { "Creator" },
                audioUrl = "",
                durationSec = video.durationSec.coerceAtLeast(15L)
            )
        } else null
        _studioEditorState.value = StudioEditorUiState(
            duetSourceVideo = video,
            duetLayoutMode = DuetLayoutMode.SIDE_BY_SIDE,
            selectedSound = linkedSound,
            durationSec = video.durationSec.coerceIn(15L, 180L),
            caption = if (video.creatorUsername.isNotBlank()) "#duet @${video.creatorUsername} " else "#duet "
        )
    }

    fun setStudioDuetLayout(mode: DuetLayoutMode, context: Context? = null) {
        val snapshot = _studioEditorState.value
        if (snapshot.duetLayoutMode == mode && (snapshot.duetRawRecordedUri == null || snapshot.duetComposedLayout == mode)) {
            return
        }
        val rawUri = snapshot.duetRawRecordedUri
        val duetSource = snapshot.duetSourceVideo
        _studioEditorState.update { it.copy(duetLayoutMode = mode) }
        if (context != null && rawUri != null && duetSource != null && !snapshot.isDraftPreComposed) {
            prepareDuetRecordedVideo(
                context = context,
                recordedUri = rawUri,
                guestTimeline = snapshot.duetGuestTimeline,
                layoutOverride = mode
            )
        }
    }

    fun prepareDuetRecordedVideo(
        context: Context,
        recordedUri: Uri,
        guestTimeline: List<DuetGuestTimelineEvent> = emptyList(),
        layoutOverride: DuetLayoutMode? = null
    ) {
        val snapshot = _studioEditorState.value
        val duetSource = snapshot.duetSourceVideo
        if (duetSource == null || duetSource.videoUrl.isBlank()) {
            _studioEditorState.update {
                it.copy(
                    selectedVideoUri = recordedUri,
                    isComposingDuet = false,
                    duetComposeError = null
                )
            }
            return
        }
        val targetLayout = layoutOverride ?: snapshot.duetLayoutMode
        val appCtx = context.applicationContext
        _studioEditorState.update {
            it.copy(
                duetRawRecordedUri = recordedUri,
                duetGuestTimeline = guestTimeline,
                duetLayoutMode = targetLayout,
                isComposingDuet = true,
                duetComposeProgress = 2,
                duetComposeError = null,
                isDraftPreComposed = false
            )
        }
        viewModelScope.launch {
            val result = DuetVideoCompositor.composeSplitScreen(
                context = appCtx,
                recordedVideoUri = recordedUri,
                sourceVideoUrl = duetSource.videoUrl,
                layoutMode = targetLayout,
                recordedVolume = snapshot.originalVolume,
                sourceVolume = snapshot.musicVolume.coerceAtLeast(0.55f),
                guestTimeline = guestTimeline,
                onProgress = { pct ->
                    _studioEditorState.update { cur ->
                        if (cur.isComposingDuet) cur.copy(duetComposeProgress = pct) else cur
                    }
                }
            )
            result.onSuccess { composedUri ->
                _studioEditorState.update { cur ->
                    cur.copy(
                        selectedVideoUri = composedUri,
                        duetComposedUri = composedUri,
                        duetComposedLayout = targetLayout,
                        isComposingDuet = false,
                        duetComposeProgress = 100,
                        duetComposeError = null
                    )
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to prepare split-screen duet"
                _studioEditorState.update { cur ->
                    cur.copy(
                        isComposingDuet = false,
                        duetComposeProgress = 0,
                        duetComposeError = msg
                    )
                }
            }
        }
    }

    fun retryDuetCompose(context: Context) {
        val snapshot = _studioEditorState.value
        val rawUri = snapshot.duetRawRecordedUri ?: return
        if (snapshot.isComposingDuet) return
        prepareDuetRecordedVideo(
            context = context,
            recordedUri = rawUri,
            guestTimeline = snapshot.duetGuestTimeline
        )
    }

    fun retakeDuetRecording() {
        _uploadState.value = null
        _videoPrepLabel.value = null
        _studioEditorState.update { cur ->
            cur.copy(
                selectedVideoUri = null,
                selectedCoverUri = null,
                videoDurationMs = 0L,
                videoSegments = emptyList(),
                isExportingSegments = false,
                segmentExportProgress = 0,
                duetRawRecordedUri = null,
                duetGuestTimeline = emptyList(),
                duetComposedUri = null,
                duetComposedLayout = null,
                isComposingDuet = false,
                duetComposeProgress = 0,
                duetComposeError = null,
                isDraftPreComposed = false
            )
        }
    }

    fun clearStudioDuet() {
        _studioEditorState.update { it.copy(duetSourceVideo = null) }
    }

    fun setStudioFilter(preset: FaceFilterPreset) {
        _studioEditorState.update { it.copy(selectedFilter = preset) }
    }

    fun setStudioBeautyIntensity(intensity: Float) {
        _studioEditorState.update { it.copy(beautyIntensity = intensity.coerceIn(0.1f, 1f)) }
    }

    fun setStudioDurationSec(durationSec: Long) {
        _studioEditorState.update { it.copy(durationSec = durationSec.coerceIn(1L, 300L)) }
    }

    fun setStudioCaption(caption: String) {
        _studioEditorState.update { it.copy(caption = caption) }
    }

    fun setStudioOriginalVolume(vol: Float) {
        _studioEditorState.update { it.copy(originalVolume = vol.coerceIn(0f, 1f)) }
    }

    fun setStudioMusicVolume(vol: Float) {
        _studioEditorState.update { it.copy(musicVolume = vol.coerceIn(0f, 1f)) }
    }

    fun setSlideshowTransition(transition: SlideshowTransition) {
        _studioEditorState.update { it.copy(slideshowTransition = transition, slideshowRenderError = null) }
    }

    fun setSlideshowSecondsPerPhoto(seconds: Float) {
        _studioEditorState.update { it.copy(secondsPerPhoto = seconds.coerceIn(1.0f, 8.0f), slideshowRenderError = null) }
    }

    fun setSlideshowMusicVolume(vol: Float) {
        _studioEditorState.update { it.copy(slideshowMusicVolume = vol.coerceIn(0.05f, 1f)) }
    }

    fun loadDraftIntoStudio(draft: VideoDraft): Boolean {
        val videoFile = File(draft.videoFilePath)
        if (!videoFile.exists()) {
            deleteVideoDraft(draft.id)
            return false
        }
        val fileUri = Uri.fromFile(videoFile)
        val coverUri = draft.coverFilePath.takeIf { it.isNotBlank() && File(it).exists() }?.let { Uri.fromFile(File(it)) }
        val sound = if (draft.soundTitle.isNotBlank() || draft.soundAudioUrl.isNotBlank()) {
            SoundTrack(
                id = draft.soundId,
                title = draft.soundTitle,
                artist = draft.soundArtist,
                audioUrl = draft.soundAudioUrl,
                durationSec = draft.durationSec
            )
        } else null
        val draftDuetMode = DuetLayoutMode.fromKey(draft.duetLayout)
        val restoredDuetSource = if (draft.duetSourceVideoId.isNotBlank() || draft.isDuetComposed) {
            VideoPost(
                id = draft.duetSourceVideoId,
                creatorUsername = draft.duetSourceUsername.ifBlank { "creator" },
                durationSec = draft.durationSec,
                duetLayout = draftDuetMode.key
            )
        } else null

        _studioEditorState.value = StudioEditorUiState(
            selectedVideoUri = fileUri,
            selectedCoverUri = coverUri,
            selectedSlideshowPhotos = emptyList(),
            selectedSound = sound,
            selectedFilter = draft.resolvedFilterPreset(),
            beautyIntensity = draft.beautyIntensity,
            durationSec = draft.durationSec.coerceIn(1L, 300L),
            caption = draft.caption,
            originalVolume = draft.originalVolume,
            musicVolume = draft.musicVolume,
            editingDraftId = draft.id,
            duetSourceVideo = restoredDuetSource,
            duetLayoutMode = draftDuetMode,
            duetComposedUri = if (draft.isDuetComposed) fileUri else null,
            duetComposedLayout = if (draft.isDuetComposed) draftDuetMode else null,
            isDraftPreComposed = draft.isDuetComposed
        )
        return true
    }

    fun resetStudioEditor() {
        _uploadState.value = null
        _videoPrepLabel.value = null
        _studioEditorState.value = StudioEditorUiState()
    }

    fun generateSlideshowFromPhotos(context: Context) {
        val snapshot = _studioEditorState.value
        if (snapshot.isRenderingSlideshow) return
        val appCtx = context.applicationContext
        if (snapshot.selectedSlideshowPhotos.size < 2) {
            _toastMessage.value = appCtx.getString(R.string.slideshow_pick_min_error)
            return
        }
        val totalDurationMs = PhotoSlideshowMaker.computeTotalDurationMs(
            snapshot.selectedSlideshowPhotos.size,
            snapshot.secondsPerPhoto
        ).coerceAtLeast(1000L)

        _studioEditorState.update {
            it.copy(isRenderingSlideshow = true, slideshowRenderProgress = 2, slideshowRenderError = null)
        }
        viewModelScope.launch {
            val result = PhotoSlideshowMaker.generateSlideshowVideo(
                context = appCtx,
                photoUris = snapshot.selectedSlideshowPhotos,
                secondsPerPhoto = snapshot.secondsPerPhoto,
                transition = snapshot.slideshowTransition,
                audioUrl = snapshot.selectedSound?.audioUrl.orEmpty(),
                musicVolume = snapshot.slideshowMusicVolume,
                onProgress = { pct ->
                    _studioEditorState.update { it.copy(slideshowRenderProgress = pct) }
                }
            )
            result.onSuccess { outputUri ->
                _toastMessage.value = appCtx.getString(R.string.slideshow_render_success)
                val durSec = (totalDurationMs / 1000L).coerceIn(1L, 300L)
                _studioEditorState.update {
                    it.copy(
                        isRenderingSlideshow = false,
                        slideshowRenderProgress = 100,
                        slideshowRenderError = null,
                        selectedSlideshowPhotos = emptyList(),
                        durationSec = durSec,
                        selectedVideoUri = outputUri
                    )
                }
            }.onFailure { err ->
                val msg = appCtx.getString(R.string.slideshow_render_failed, err.localizedMessage ?: "error")
                _studioEditorState.update {
                    it.copy(isRenderingSlideshow = false, slideshowRenderError = msg)
                }
            }
        }
    }

    fun saveVideoDraft(
        context: Context,
        existingDraftId: String?,
        videoUri: Uri,
        customCoverUri: Uri?,
        caption: String,
        sound: SoundTrack?,
        durationSec: Long,
        originalVolume: Float,
        musicVolume: Float,
        filterPreset: FaceFilterPreset,
        beautyIntensity: Float,
        onSaved: (VideoDraft) -> Unit
    ) {
        val appCtx = context.applicationContext
        val store = draftStore ?: VideoDraftStore(appCtx)
        val snapshot = _studioEditorState.value
        val needsSegmentBake = snapshot.selectedVideoUri == videoUri &&
            VideoSegmentMath.needsSegmentExport(snapshot.videoSegments, snapshot.videoDurationMs)

        viewModelScope.launch {
            _isSavingDraft.value = true
            var tempSegmentFile: File? = null
            try {
                var effectiveUri = videoUri
                var effectiveDurationSec = durationSec
                val duetSource = snapshot.duetSourceVideo
                val alreadyComposedDuet = snapshot.isDraftPreComposed ||
                    (snapshot.duetComposedUri == videoUri && snapshot.duetComposedLayout == snapshot.duetLayoutMode)

                if (duetSource != null && !alreadyComposedDuet && duetSource.videoUrl.isNotBlank()) {
                    _studioEditorState.update { it.copy(isComposingDuet = true, duetComposeProgress = 4) }
                    val sourceInput = snapshot.duetRawRecordedUri ?: videoUri
                    val duetResult = DuetVideoCompositor.composeSplitScreen(
                        context = appCtx,
                        recordedVideoUri = sourceInput,
                        sourceVideoUrl = duetSource.videoUrl,
                        layoutMode = snapshot.duetLayoutMode,
                        recordedVolume = originalVolume,
                        sourceVolume = musicVolume.coerceAtLeast(0.55f),
                        guestTimeline = snapshot.duetGuestTimeline,
                        onProgress = { pct ->
                            _studioEditorState.update { it.copy(duetComposeProgress = pct) }
                        }
                    )
                    _studioEditorState.update { it.copy(isComposingDuet = false, duetComposeProgress = 0) }
                    if (duetResult.isFailure) {
                        _toastMessage.value = duetResult.exceptionOrNull()?.localizedMessage ?: "Unable to compose duet video"
                        return@launch
                    }
                    val duetUri = duetResult.getOrThrow()
                    duetUri.path?.let { path -> tempSegmentFile = File(path) }
                    effectiveUri = duetUri
                } else if (needsSegmentBake) {
                    _studioEditorState.update { it.copy(isExportingSegments = true, segmentExportProgress = 2) }
                    val segResult = VideoSegmentEditor.exportSelectedSegments(
                        context = appCtx,
                        sourceUri = videoUri,
                        segments = snapshot.videoSegments,
                        onProgress = { pct ->
                            _studioEditorState.update { it.copy(segmentExportProgress = pct) }
                        }
                    )
                    _studioEditorState.update { it.copy(isExportingSegments = false, segmentExportProgress = 0) }
                    if (segResult.isFailure) {
                        _toastMessage.value = segResult.exceptionOrNull()?.localizedMessage ?: "Unable to trim video"
                        return@launch
                    }
                    tempSegmentFile = segResult.getOrThrow()
                    effectiveUri = Uri.fromFile(tempSegmentFile)
                    val selMs = VideoSegmentMath.totalSelectedDurationMs(snapshot.videoSegments)
                    if (selMs > 0L) {
                        effectiveDurationSec = (selMs / 1000L).coerceIn(1L, 300L)
                    }
                }

                val isSplitDuet = duetSource != null && (alreadyComposedDuet || duetSource.videoUrl.isNotBlank())
                store.saveDraft(
                    existingDraftId = existingDraftId,
                    userId = currentUserId,
                    sourceVideoUri = effectiveUri,
                    sourceCoverUri = customCoverUri,
                    caption = caption,
                    soundId = sound?.id.orEmpty(),
                    soundTitle = sound?.title.orEmpty(),
                    soundArtist = sound?.artist.orEmpty(),
                    soundAudioUrl = sound?.audioUrl.orEmpty(),
                    filterPreset = filterPreset,
                    beautyIntensity = beautyIntensity,
                    originalVolume = originalVolume,
                    musicVolume = musicVolume,
                    durationSec = effectiveDurationSec,
                    duetSourceVideoId = duetSource?.id.orEmpty(),
                    duetSourceUsername = duetSource?.creatorUsername.orEmpty(),
                    duetLayout = if (duetSource != null) snapshot.duetLayoutMode.key else "",
                    isDuetComposed = isSplitDuet
                ).onSuccess { savedDraft ->
                    _drafts.value = store.loadDrafts(currentUserId)
                    _toastMessage.value = appCtx.getString(R.string.drafts_saved_toast)
                    resetStudioEditor()
                    onSaved(savedDraft)
                }.onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "Unable to save draft"
                }
            } finally {
                tempSegmentFile?.let { file -> runCatching { file.delete() } }
                _isSavingDraft.value = false
            }
        }
    }

    fun deleteVideoDraft(draftId: String) {
        val store = draftStore ?: appContext?.let { VideoDraftStore(it) } ?: return
        viewModelScope.launch {
            store.deleteDraft(draftId)
            _drafts.value = store.loadDrafts(currentUserId)
            _toastMessage.value = appContext?.getString(R.string.drafts_deleted_toast) ?: "Draft deleted"
        }
    }

    fun uploadAndPublishVideo(
        context: Context,
        videoUri: Uri,
        customCoverUri: Uri?,
        caption: String,
        soundId: String,
        soundTitle: String,
        durationSec: Long,
        soundUrl: String = "",
        originalVolume: Float = 1.0f,
        musicVolume: Float = 1.0f,
        filterPreset: FaceFilterPreset = FaceFilterPreset.NONE,
        beautyIntensity: Float = 0.72f,
        sourceDraftId: String? = null,
        onPublished: () -> Unit
    ) {
        val creator = resolveCurrentProfile() ?: run {
            _toastMessage.value = "Please sign in first."
            return
        }
        val appCtx = context.applicationContext
        val snapshot = _studioEditorState.value
        val needsSegmentBake = snapshot.selectedVideoUri == videoUri &&
            VideoSegmentMath.needsSegmentExport(snapshot.videoSegments, snapshot.videoDurationMs)

        viewModelScope.launch {
            val tempFilesToClean = mutableListOf<File>()
            val originalVideoBytes = withContext(Dispatchers.IO) { readUriByteSize(appCtx, videoUri) }
            try {
                val authUser = auth.currentUser
                if (currentUserProfile.value == null && authUser != null) {
                    userRepo.ensureUserProfile(
                        uid = authUser.uid,
                        email = authUser.email.orEmpty(),
                        displayName = authUser.displayName,
                        avatarUrl = authUser.photoUrl?.toString()
                    )
                }

                var effectiveVideoUri = videoUri
                var effectiveDurationSec = durationSec
                val duetSource = snapshot.duetSourceVideo
                val alreadyComposedDuet = snapshot.isDraftPreComposed ||
                    (snapshot.duetComposedUri == effectiveVideoUri && snapshot.duetComposedLayout == snapshot.duetLayoutMode)

                if (duetSource != null && !alreadyComposedDuet && duetSource.videoUrl.isNotBlank()) {
                    _uploadState.value = UploadStatus.Progress(2)
                    _videoPrepLabel.value = appCtx.getString(R.string.duet_rendering_progress, 2)
                    val duetInput = snapshot.duetRawRecordedUri ?: effectiveVideoUri
                    val duetResult = DuetVideoCompositor.composeSplitScreen(
                        context = appCtx,
                        recordedVideoUri = duetInput,
                        sourceVideoUrl = duetSource.videoUrl,
                        layoutMode = snapshot.duetLayoutMode,
                        recordedVolume = originalVolume,
                        sourceVolume = musicVolume.coerceAtLeast(0.55f),
                        guestTimeline = snapshot.duetGuestTimeline,
                        onProgress = { pct ->
                            val scaled = (2 + pct * 0.22).toInt().coerceIn(2, 24)
                            _uploadState.value = UploadStatus.Progress(scaled)
                            _videoPrepLabel.value = appCtx.getString(R.string.duet_rendering_progress, pct)
                        }
                    )
                    if (duetResult.isFailure) {
                        val msg = duetResult.exceptionOrNull()?.localizedMessage ?: "Failed to compose split-screen duet video"
                        _toastMessage.value = msg
                        _videoPrepLabel.value = null
                        _uploadState.value = UploadStatus.Failed(msg)
                        return@launch
                    }
                    val duetUri = duetResult.getOrThrow()
                    duetUri.path?.let { tempFilesToClean.add(File(it)) }
                    effectiveVideoUri = duetUri
                } else if (needsSegmentBake) {
                    _uploadState.value = UploadStatus.Progress(2)
                    _videoPrepLabel.value = appCtx.getString(R.string.studio_segment_exporting, 2)
                    _studioEditorState.update { it.copy(isExportingSegments = true, segmentExportProgress = 2) }
                    val segResult = VideoSegmentEditor.exportSelectedSegments(
                        context = appCtx,
                        sourceUri = videoUri,
                        segments = snapshot.videoSegments,
                        onProgress = { pct ->
                            val scaled = (2 + pct * 0.14).toInt().coerceIn(2, 16)
                            _uploadState.value = UploadStatus.Progress(scaled)
                            _videoPrepLabel.value = appCtx.getString(R.string.studio_segment_exporting, pct)
                            _studioEditorState.update { it.copy(segmentExportProgress = pct) }
                        }
                    )
                    _studioEditorState.update { it.copy(isExportingSegments = false, segmentExportProgress = 0) }
                    if (segResult.isFailure) {
                        val msg = segResult.exceptionOrNull()?.localizedMessage ?: "Failed to trim video segments"
                        _toastMessage.value = msg
                        _videoPrepLabel.value = null
                        _uploadState.value = UploadStatus.Failed(msg)
                        return@launch
                    }
                    val exportedFile = segResult.getOrThrow()
                    tempFilesToClean.add(exportedFile)
                    effectiveVideoUri = Uri.fromFile(exportedFile)
                    val selectedMs = VideoSegmentMath.totalSelectedDurationMs(snapshot.videoSegments)
                    if (selectedMs > 0L) {
                        effectiveDurationSec = (selectedMs / 1000L).coerceIn(1L, 300L)
                    }
                }

                _uploadState.value = UploadStatus.Progress(16)
                _videoPrepLabel.value = appCtx.getString(R.string.video_compressing_progress, 2)
                val composedUriResult = if (duetSource != null) {
                    Result.success(effectiveVideoUri)
                } else {
                    VideoAudioMixer.composeVideoIfNeeded(
                        context = appCtx,
                        inputVideoUri = effectiveVideoUri,
                        filterPreset = filterPreset,
                        audioUrl = soundUrl,
                        originalVolume = originalVolume,
                        musicVolume = musicVolume,
                        beautyIntensity = beautyIntensity,
                        onProgress = { mixPct ->
                            val overall = (16 + mixPct * 0.16).toInt().coerceIn(16, 32)
                            _uploadState.value = UploadStatus.Progress(overall)
                            _videoPrepLabel.value = appCtx.getString(R.string.video_compressing_progress, mixPct)
                        }
                    )
                }
                if (composedUriResult.isFailure) {
                    val msg = composedUriResult.exceptionOrNull()?.localizedMessage
                        ?: "تعذر دمج الصوت أو الفلتر مع الفيديو"
                    _toastMessage.value = msg
                    _videoPrepLabel.value = null
                    _uploadState.value = UploadStatus.Failed(msg)
                    return@launch
                }
                val composedUri = composedUriResult.getOrThrow()
                var finalVideoUri = composedUri
                if (composedUri != effectiveVideoUri && composedUri.scheme == "file") {
                    composedUri.path?.let { tempFilesToClean.add(File(it)) }
                } else if (duetSource == null) {
                    val compressionRes = VyoraVideoCompressor.compressForUpload(
                        context = appCtx,
                        inputUri = effectiveVideoUri,
                        onProgress = { cmpPct ->
                            val overall = (16 + cmpPct * 0.16).toInt().coerceIn(16, 32)
                            _uploadState.value = UploadStatus.Progress(overall)
                            _videoPrepLabel.value = appCtx.getString(R.string.video_compressing_progress, cmpPct)
                        }
                    )
                    compressionRes.onSuccess { report ->
                        finalVideoUri = report.outputUri
                        report.tempFile?.let { tempFilesToClean.add(it) }
                        if (report.wasCompressed && report.savedPercent() > 0) {
                            _videoPrepLabel.value = appCtx.getString(
                                R.string.video_compression_saved,
                                VideoCompressionReport.formatBytesCompact(report.originalBytes),
                                VideoCompressionReport.formatBytesCompact(report.compressedBytes),
                                report.savedPercent()
                            )
                        }
                    }
                }

                storageRepo.uploadVideoWithThumbnail(appCtx, currentUserId, finalVideoUri, customCoverUri)
                    .collect { status ->
                        when (status) {
                            is UploadStatus.Progress -> {
                                val scaled = (32 + (status.percent * 0.68).toInt()).coerceIn(32, 99)
                                _uploadState.value = UploadStatus.Progress(scaled)
                            }
                            is UploadStatus.Completed -> {
                                _uploadState.value = UploadStatus.Progress(100)
                                videoRepo.publishVideo(
                                    creator = creator,
                                    videoUrl = status.downloadUrl,
                                    thumbnailUrl = status.thumbnailUrl,
                                    caption = caption,
                                    soundId = soundId,
                                    soundTitle = soundTitle,
                                    durationSec = effectiveDurationSec,
                                    contentHash = status.contentHash,
                                    fileSizeBytes = status.fileSizeBytes,
                                    isLiveReplay = false,
                                    duetSourceVideoId = duetSource?.id.orEmpty(),
                                    duetSourceUsername = duetSource?.creatorUsername.orEmpty(),
                                    duetLayout = if (duetSource != null) snapshot.duetLayoutMode.key else ""
                                ).onSuccess { newVideoId ->
                                    if (!status.wasDeduplicated) {
                                        smartStorageRepo?.registerUploadedAsset(
                                            classification = CloudFileClassification.PUBLISHED_CONTENT,
                                            mediaUrl = status.downloadUrl,
                                            thumbnailUrl = status.thumbnailUrl,
                                            objectKey = status.objectKey,
                                            thumbnailObjectKey = status.thumbnailObjectKey,
                                            provider = status.provider,
                                            poolId = status.poolId,
                                            contentHash = status.contentHash,
                                            originalBytes = maxOf(originalVideoBytes, status.fileSizeBytes),
                                            compressedBytes = status.fileSizeBytes,
                                            linkedEntityType = "video",
                                            linkedEntityId = newVideoId
                                        )
                                    }
                                    if (!sourceDraftId.isNullOrBlank()) {
                                        val store = draftStore ?: VideoDraftStore(appCtx)
                                        store.deleteDraft(sourceDraftId)
                                        _drafts.value = store.loadDrafts(currentUserId)
                                    }
                                    _toastMessage.value = appCtx.getString(R.string.video_published_toast)
                                    resetStudioEditor()
                                    retryFeed()
                                    refreshEarnDashboard()
                                    onPublished()
                                }.onFailure { e ->
                                    if (!status.wasDeduplicated) {
                                        viewModelScope.launch {
                                            runCatching {
                                                storageRepo.deleteCloudObject(
                                                    url = status.downloadUrl,
                                                    objectKey = status.objectKey,
                                                    providerHint = status.provider,
                                                    poolId = status.poolId,
                                                    deleteToken = status.deleteToken
                                                )
                                            }
                                            if (status.thumbnailUrl.isNotBlank() && status.thumbnailUrl != status.downloadUrl) {
                                                runCatching {
                                                    storageRepo.deleteCloudObject(
                                                        url = status.thumbnailUrl,
                                                        objectKey = status.thumbnailObjectKey,
                                                        providerHint = status.provider,
                                                        poolId = status.poolId,
                                                        deleteToken = status.thumbnailDeleteToken
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    val msg = e.localizedMessage ?: "Failed to save video"
                                    _toastMessage.value = msg
                                    _videoPrepLabel.value = null
                                    _uploadState.value = UploadStatus.Failed(msg)
                                }
                            }
                            is UploadStatus.Failed -> {
                                _videoPrepLabel.value = null
                                _uploadState.value = status
                            }
                        }
                    }
            } finally {
                tempFilesToClean.forEach { file -> runCatching { file.delete() } }
            }
        }
    }

    fun updateVideoCaption(videoId: String, caption: String) {
        viewModelScope.launch {
            videoRepo.updateVideoCaption(videoId, caption).onSuccess {
                _toastMessage.value = "Updated"
            }.onFailure {
                _toastMessage.value = it.localizedMessage
            }
        }
    }

    fun deleteVideo(videoId: String) {
        viewModelScope.launch {
            val targetVideo = (rawFeedVideos.value as? UiState.Success)?.data
                ?.firstOrNull { it.id == videoId }
                ?: videoRepo.fetchVideoByIdAnyStatus(videoId).getOrNull()
            videoRepo.deleteVideo(videoId).onSuccess {
                if (targetVideo != null) {
                    smartStorageRepo?.trashOrDeleteRemovedVideo(
                        video = targetVideo,
                        isAdminActor = _isAdmin.value
                    )
                }
                _toastMessage.value = "Deleted"
                refreshEarnDashboard()
            }.onFailure {
                _toastMessage.value = it.localizedMessage
            }
        }
    }

    fun updateProfileAvatar(avatarUri: Uri) {
        viewModelScope.launch {
            _isUpdatingAvatar.value = true
            val previousAvatarUrl = currentUserProfile.value?.avatarUrl.orEmpty().trim()
            val uploaded = storageRepo.uploadImage(currentUserId, "avatars", avatarUri)
            if (uploaded.isFailure) {
                _isUpdatingAvatar.value = false
                _toastMessage.value = uploaded.exceptionOrNull()?.localizedMessage
                    ?: "Failed to upload profile photo"
                return@launch
            }
            val avatarUrl = uploaded.getOrThrow()
            userRepo.updateAvatar(avatarUrl)
                .onSuccess {
                    if (previousAvatarUrl.isNotBlank() && previousAvatarUrl != avatarUrl) {
                        smartStorageRepo?.purgeMediaUrlsImmediately(
                            urls = listOf(previousAvatarUrl),
                            ownerUid = currentUserId,
                            isAdminActor = _isAdmin.value
                        )
                    }
                    _toastMessage.value = "Profile photo updated"
                }
                .onFailure {
                    smartStorageRepo?.purgeMediaUrlsImmediately(
                        urls = listOf(avatarUrl),
                        ownerUid = currentUserId,
                        isAdminActor = _isAdmin.value
                    )
                    _toastMessage.value = it.localizedMessage ?: "Failed to save profile photo"
                }
            _isUpdatingAvatar.value = false
        }
    }

    fun updateProfile(
        username: String,
        displayName: String,
        bio: String,
        avatarUri: Uri?,
        currentAvatarUrl: String,
        isPrivate: Boolean,
        interests: List<String>? = null
    ) {
        viewModelScope.launch {
            _isUpdatingAvatar.value = avatarUri != null
            val previousAvatarUrl = currentAvatarUrl.trim().ifBlank {
                currentUserProfile.value?.avatarUrl.orEmpty().trim()
            }
            val uploadedAvatarUrl = if (avatarUri != null) {
                val uploaded = storageRepo.uploadImage(currentUserId, "avatars", avatarUri)
                if (uploaded.isFailure) {
                    _isUpdatingAvatar.value = false
                    _toastMessage.value = uploaded.exceptionOrNull()?.localizedMessage
                        ?: "Failed to upload profile photo"
                    return@launch
                }
                uploaded.getOrThrow()
            } else {
                null
            }
            val finalAvatar = uploadedAvatarUrl ?: currentAvatarUrl
            userRepo.updateProfile(username, displayName, bio, finalAvatar, isPrivate, interests)
                .onSuccess {
                    if (uploadedAvatarUrl != null &&
                        previousAvatarUrl.isNotBlank() &&
                        previousAvatarUrl != uploadedAvatarUrl
                    ) {
                        smartStorageRepo?.purgeMediaUrlsImmediately(
                            urls = listOf(previousAvatarUrl),
                            ownerUid = currentUserId,
                            isAdminActor = _isAdmin.value
                        )
                    }
                    _toastMessage.value = "Profile saved"
                }
                .onFailure {
                    if (uploadedAvatarUrl != null) {
                        smartStorageRepo?.purgeMediaUrlsImmediately(
                            urls = listOf(uploadedAvatarUrl),
                            ownerUid = currentUserId,
                            isAdminActor = _isAdmin.value
                        )
                    }
                    _toastMessage.value = it.localizedMessage ?: "Failed to save profile"
                }
            _isUpdatingAvatar.value = false
        }
    }

    fun updateUserPreferences(language: String, themeMode: String) {
        viewModelScope.launch {
            userRepo.updatePreferences(language, themeMode)
        }
    }

    fun updateInterests(interests: List<String>) {
        viewModelScope.launch {
            prefsRepo?.markInterestsPrompted(currentUserId)
            userRepo.updateInterests(interests)
                .onSuccess {
                    _toastMessage.value = appContext?.getString(R.string.interests_saved_toast)
                        ?: "Your interests have been saved"
                }
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "Failed to save interests"
                }
        }
    }

    fun dismissInterestsOnboarding() {
        viewModelScope.launch {
            prefsRepo?.markInterestsPrompted(currentUserId)
        }
    }

    suspend fun openConversationWith(peerId: String): String? {
        val cleanPeerId = peerId.trim()
        if (cleanPeerId.isBlank() || cleanPeerId == currentUserId) return null
        if (cleanPeerId in blockedIds.value) {
            _toastMessage.value = appContext?.getString(R.string.cannot_message_blocked_user)
                ?: "لا يمكن مراسلة مستخدم محظور"
            return null
        }
        return chatRepo.getOrCreateConversation(cleanPeerId).onFailure {
            _toastMessage.value = it.localizedMessage
        }.getOrNull()
    }

    fun sendChatMessage(
        conversationId: String,
        participantIds: List<String>,
        type: String,
        text: String = "",
        mediaUri: Uri? = null,
        audioDurationMs: Long = 0L
    ) {
        val actor = resolveCurrentProfile() ?: return
        viewModelScope.launch {
            var mediaUrl = ""
            var tempChatVideoFile: File? = null
            try {
                if (mediaUri != null) {
                    val ext = when (type) {
                        "video" -> "mp4"
                        "audio" -> "m4a"
                        else -> "jpg"
                    }
                    val uploadSourceUri = if (type == "video" && appContext != null) {
                        val compressed = VyoraVideoCompressor.compressForUpload(
                            context = appContext,
                            inputUri = mediaUri,
                            targetShortSide = VyoraVideoCompressor.CHAT_SHORT_SIDE_PX,
                            targetBitrateBps = VyoraVideoCompressor.CHAT_TARGET_BITRATE_BPS
                        ).getOrNull()
                        tempChatVideoFile = compressed?.tempFile
                        compressed?.outputUri ?: mediaUri
                    } else {
                        mediaUri
                    }
                    val uploaded = storageRepo.uploadMediaFile(currentUserId, "chat_media", uploadSourceUri, ext)
                    if (uploaded.isFailure) {
                        _toastMessage.value = uploaded.exceptionOrNull()?.localizedMessage ?: "Media upload failed"
                        return@launch
                    }
                    mediaUrl = uploaded.getOrThrow()
                }
                chatRepo.sendMessage(conversationId, participantIds, actor, type, text, mediaUrl, audioDurationMs)
                    .onFailure { err ->
                        if (mediaUrl.isNotBlank()) {
                            smartStorageRepo?.purgeMediaUrlsImmediately(
                                urls = listOf(mediaUrl),
                                ownerUid = currentUserId,
                                isAdminActor = _isAdmin.value
                            )
                        }
                        _toastMessage.value = err.localizedMessage
                    }
            } finally {
                runCatching { tempChatVideoFile?.delete() }
            }
        }
    }

    fun markMessageRead(conversationId: String, message: ChatMessage) {
        viewModelScope.launch {
            chatRepo.markMessageRead(conversationId, message)
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            chatRepo.deleteConversationAndCollectMediaUrls(conversationId)
                .onSuccess { mediaUrls ->
                    if (mediaUrls.isNotEmpty()) {
                        smartStorageRepo?.purgeMediaUrlsImmediately(
                            urls = mediaUrls,
                            ownerUid = currentUserId,
                            isAdminActor = _isAdmin.value
                        )
                    }
                }
                .onFailure {
                    _toastMessage.value = it.localizedMessage
                }
        }
    }

    suspend fun startLiveStream(title: String): LiveStream? {
        val host = resolveCurrentProfile() ?: run {
            _toastMessage.value = "Please sign in first."
            return null
        }
        val authUser = auth.currentUser
        if (currentUserProfile.value == null && authUser != null) {
            userRepo.ensureUserProfile(
                uid = authUser.uid,
                email = authUser.email.orEmpty(),
                displayName = authUser.displayName,
                avatarUrl = authUser.photoUrl?.toString()
            )
        }
        return liveRepo.startStream(host, title).onFailure {
            _toastMessage.value = it.localizedMessage ?: "Failed to start live broadcast"
        }.getOrNull()
    }

    fun endLiveStream(streamId: String) {
        viewModelScope.launch {
            liveRepo.endStream(streamId)
            channelRepo?.clearLiveStreamFromChannels(streamId)
        }
    }

    fun endAndDiscardLiveStream(
        streamId: String,
        recordedFilePath: String?
    ) {
        viewModelScope.launch {
            liveRepo.endStream(streamId)
            channelRepo?.clearLiveStreamFromChannels(streamId)
            smartStorageRepo?.discardLiveStreamRecording(
                streamId = streamId,
                localReplayFile = recordedFilePath?.let { File(it) }
            )
            _toastMessage.value = appContext?.getString(R.string.live_recording_discarded_toast)
                ?: "تم حذف البث المباشر وملفاته نهائياً من المنصة والتخزين السحابي."
        }
    }

    fun endAndSaveLiveStream(
        context: Context,
        streamId: String,
        streamTitle: String,
        recordedFilePath: String?
    ) {
        val appCtx = context.applicationContext
        val creator = resolveCurrentProfile()
        viewModelScope.launch {
            liveRepo.endStream(streamId)
            channelRepo?.clearLiveStreamFromChannels(streamId)
            val replayFile = recordedFilePath?.let { File(it) }
            if (creator == null || replayFile == null || !replayFile.exists() || replayFile.length() < 16_384L) {
                runCatching { replayFile?.delete() }
                return@launch
            }
            val rawOriginalBytes = replayFile.length()
            _toastMessage.value = appCtx.getString(R.string.live_saving_replay_toast)
            try {
                val durationSec = runCatching {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(replayFile.absolutePath)
                        val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 5000L
                        (ms / 1000L).coerceIn(2L, 300L)
                    } finally {
                        retriever.release()
                    }
                }.getOrDefault(10L)

                val rawReplayUri = Uri.fromFile(replayFile)
                val compressedReport = VyoraVideoCompressor.compressForUpload(appCtx, rawReplayUri).getOrNull()
                val uploadReplayUri = compressedReport?.outputUri ?: rawReplayUri
                val tempCompressedFile = compressedReport?.tempFile
                val cleanTitle = streamTitle.trim().ifBlank { appCtx.getString(R.string.live_replay_default_caption) }
                val caption = "$cleanTitle #live"
                val nowMs = System.currentTimeMillis()
                val replayExpiresAtMs = StorageGovernancePolicy.resolveLiveRecordingExpiresAtMs(nowMs)

                try {
                    storageRepo.uploadVideoWithThumbnail(appCtx, currentUserId, uploadReplayUri, null)
                        .collect { status ->
                            if (status is UploadStatus.Completed) {
                                videoRepo.publishVideo(
                                    creator = creator,
                                    videoUrl = status.downloadUrl,
                                    thumbnailUrl = status.thumbnailUrl,
                                    caption = caption,
                                    soundId = "",
                                    soundTitle = "Live Broadcast - @${creator.username}",
                                    durationSec = durationSec,
                                    contentHash = status.contentHash,
                                    fileSizeBytes = status.fileSizeBytes,
                                    isLiveReplay = true,
                                    replayExpiresAtMs = replayExpiresAtMs
                                ).onSuccess { newVideoId ->
                                    if (!status.wasDeduplicated) {
                                        smartStorageRepo?.registerUploadedAsset(
                                            classification = CloudFileClassification.LIVE_RECORDING,
                                            mediaUrl = status.downloadUrl,
                                            thumbnailUrl = status.thumbnailUrl,
                                            objectKey = status.objectKey,
                                            thumbnailObjectKey = status.thumbnailObjectKey,
                                            provider = status.provider,
                                            poolId = status.poolId,
                                            contentHash = status.contentHash,
                                            originalBytes = maxOf(rawOriginalBytes, status.fileSizeBytes),
                                            compressedBytes = status.fileSizeBytes,
                                            linkedEntityType = "live_replay",
                                            linkedEntityId = newVideoId,
                                            retainUntilMs = replayExpiresAtMs,
                                            expiresAtMs = replayExpiresAtMs
                                        )
                                    }
                                    _toastMessage.value = appCtx.getString(R.string.live_replay_saved_7_days_toast)
                                    retryFeed()
                                    refreshEarnDashboard()
                                }.onFailure { err ->
                                    if (!status.wasDeduplicated) {
                                        runCatching {
                                            storageRepo.deleteCloudObject(
                                                url = status.downloadUrl,
                                                objectKey = status.objectKey,
                                                providerHint = status.provider,
                                                poolId = status.poolId,
                                                deleteToken = status.deleteToken
                                            )
                                        }
                                        if (status.thumbnailUrl.isNotBlank() && status.thumbnailUrl != status.downloadUrl) {
                                            runCatching {
                                                storageRepo.deleteCloudObject(
                                                    url = status.thumbnailUrl,
                                                    objectKey = status.thumbnailObjectKey,
                                                    providerHint = status.provider,
                                                    poolId = status.poolId,
                                                    deleteToken = status.thumbnailDeleteToken
                                                )
                                            }
                                        }
                                    }
                                    _toastMessage.value = err.localizedMessage
                                }
                            } else if (status is UploadStatus.Failed) {
                                _toastMessage.value = status.message
                            }
                        }
                } finally {
                    runCatching { tempCompressedFile?.delete() }
                }
            } finally {
                runCatching { replayFile.delete() }
            }
        }
    }

    suspend fun sendLiveGift(
        stream: LiveStream,
        gift: LiveGiftItem,
        activeBattleStreamId: String = "",
        activeBattleId: String = "",
        battleTargetIsHost1: Boolean = true
    ): Result<LiveGift> {
        val sender = resolveCurrentProfile()
            ?: return Result.failure(IllegalStateException("يرجى تسجيل الدخول أولاً"))
        val settings = adminSettings.value
        val result = liveRepo.sendLiveGift(
            stream = stream,
            sender = sender,
            gift = gift,
            pointValueUsd = settings.pointValueUsd,
            hostSharePercent = settings.hostGiftSharePercent,
            activeBattleStreamId = activeBattleStreamId,
            activeBattleId = activeBattleId,
            battleTargetIsHost1 = battleTargetIsHost1
        )
        result.onSuccess {
            refreshAccountingSync()
        }.onFailure { err ->
            val rawMsg = err.localizedMessage.orEmpty()
            if (!rawMsg.startsWith("INSUFFICIENT_BALANCE")) {
                _toastMessage.value = rawMsg.ifBlank { "تعذر إرسال الهدية" }
            }
        }
        return result
    }

    fun joinOrLeaveLiveViewer(streamId: String, delta: Long) {
        viewModelScope.launch {
            liveRepo.updateViewerCount(streamId, delta)
        }
    }

    fun sendLiveLike(streamId: String) {
        viewModelScope.launch {
            liveRepo.sendLiveLike(streamId)
        }
    }

    fun sendLiveComment(streamId: String, text: String) {
        val actor = resolveCurrentProfile() ?: return
        val cleanText = filterProfanity(text.trim())
        viewModelScope.launch {
            liveRepo.sendLiveComment(streamId, actor, cleanText)
        }
    }

    fun kickLiveViewer(streamId: String, targetUserId: String, targetUsername: String) {
        val actor = resolveCurrentProfile() ?: return
        viewModelScope.launch {
            liveRepo.kickViewer(streamId, targetUserId, targetUsername, actor)
                .onSuccess {
                    _toastMessage.value = appContext?.getString(R.string.live_kick_success, targetUsername)
                        ?: "تم طرد @$targetUsername من البث"
                }
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage
                        ?: appContext?.getString(R.string.live_kick_failed)
                        ?: "تعذر طرد المشاهد"
                }
        }
    }

    fun createSoundTrack(
        context: Context,
        title: String,
        artist: String,
        audioUri: Uri?,
        durationSec: Long,
        onCreated: ((SoundTrack) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val appCtx = context.applicationContext
            val url = if (audioUri != null) {
                storageRepo.uploadMediaFile(currentUserId, "sounds", audioUri, "mp3").getOrElse {
                    _toastMessage.value = it.localizedMessage
                    return@launch
                }
            } else {
                ""
            }
            val probedDur = if (audioUri != null) {
                runCatching {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(appCtx, audioUri)
                        val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                        (ms / 1000L).coerceIn(1L, 300L)
                    } finally {
                        retriever.release()
                    }
                }.getOrDefault(durationSec)
            } else durationSec

            videoRepo.createSoundTrack(title, artist, url, probedDur, isLicensed = true)
                .onSuccess { soundId ->
                    _toastMessage.value = appCtx.getString(R.string.sound_added_toast)
                    onCreated?.invoke(
                        SoundTrack(
                            id = soundId,
                            title = title,
                            artist = artist,
                            audioUrl = url,
                            durationSec = probedDur,
                            isLicensed = true,
                            creatorId = currentUserId
                        )
                    )
                }
                .onFailure { err ->
                    if (url.isNotBlank()) {
                        smartStorageRepo?.purgeMediaUrlsImmediately(
                            urls = listOf(url),
                            ownerUid = currentUserId,
                            isAdminActor = _isAdmin.value
                        )
                    }
                    _toastMessage.value = err.localizedMessage
                }
        }
    }

    fun markNotificationsRead(list: List<AppNotification>) {
        viewModelScope.launch {
            notifRepo.markAllRead(list)
        }
    }

    fun submitReport(
        targetType: String,
        targetId: String,
        reason: String,
        details: String,
        videoId: String = "",
        targetUserId: String = "",
        targetUsername: String = "",
        commentText: String = ""
    ) {
        viewModelScope.launch {
            walletAdminRepo.submitReport(
                targetType = targetType,
                targetId = targetId,
                reason = reason,
                details = details,
                videoId = videoId,
                targetUserId = targetUserId,
                targetUsername = targetUsername,
                commentText = commentText
            )
                .onSuccess { _toastMessage.value = "Report submitted" }
                .onFailure { _toastMessage.value = it.localizedMessage }
        }
    }

    fun requestWithdrawal(amountUsd: Double, method: String, accountDetails: String) {
        val settings = adminSettings.value
        val myWallet = wallet.value
        if (amountUsd < settings.minWithdrawalUsd) {
            _toastMessage.value = "Minimum withdrawal is $${settings.minWithdrawalUsd}"
            return
        }
        if (myWallet == null || myWallet.balanceUsd < amountUsd) {
            _toastMessage.value = "Insufficient balance"
            return
        }
        viewModelScope.launch {
            backendRepo.submitWithdrawalServer(amountUsd, method, accountDetails)
                .onSuccess {
                    _toastMessage.value = "Withdrawal request submitted"
                    refreshAccountingSync()
                }
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage
                }
        }
    }

    fun adminSetUserBanned(targetUid: String, banned: Boolean) {
        viewModelScope.launch {
            walletAdminRepo.setUserBanned(targetUid, banned).onFailure { _toastMessage.value = it.localizedMessage }
        }
    }

    fun adminSetUserVerified(targetUid: String, verified: Boolean) {
        viewModelScope.launch {
            walletAdminRepo.setUserVerified(targetUid, verified)
                .onSuccess {
                    _toastMessage.value = appContext?.getString(
                        if (verified) R.string.admin_user_verified_toast else R.string.admin_user_unverified_toast
                    ) ?: if (verified) "Blue verification badge granted" else "Blue verification badge removed"
                }
                .onFailure { _toastMessage.value = it.localizedMessage }
        }
    }

    fun adminRemoveVideo(videoId: String) {
        viewModelScope.launch {
            walletAdminRepo.removeVideoAdminAndSnapshot(videoId)
                .onSuccess { removedVideo ->
                    if (removedVideo != null) {
                        smartStorageRepo?.trashOrDeleteRemovedVideo(
                            video = removedVideo,
                            isAdminActor = true
                        )
                    }
                    _toastMessage.value = "تم حذف الفيديو نهائياً"
                }
                .onFailure { _toastMessage.value = it.localizedMessage }
        }
    }

    fun adminResolveReport(reportId: String, status: String) {
        viewModelScope.launch {
            walletAdminRepo.updateReportStatus(reportId, status).onFailure { _toastMessage.value = it.localizedMessage }
        }
    }

    suspend fun fetchReportedComment(videoId: String, commentId: String): VideoComment? =
        walletAdminRepo.fetchReportedComment(videoId, commentId)

    fun adminDeleteReportedComment(report: ModerationReport) {
        val resolvedVideoId = FeedInteractionReducer.extractReportTargetVideoId(report)
        viewModelScope.launch {
            walletAdminRepo.deleteReportedCommentAndApprove(report, resolvedVideoId)
                .onSuccess { deleted ->
                    _toastMessage.value = appContext?.getString(
                        if (deleted) R.string.admin_comment_deleted_toast
                        else R.string.admin_comment_already_removed
                    ) ?: if (deleted) "Comment deleted" else "Comment already removed"
                }
                .onFailure { _toastMessage.value = it.localizedMessage }
        }
    }

    fun adminReviewWithdrawal(request: WithdrawalRequest, approve: Boolean) {
        viewModelScope.launch {
            backendRepo.adminReviewWithdrawalServer(request.id, approve)
                .onSuccess { refreshAccountingSync() }
                .onFailure { err -> _toastMessage.value = err.localizedMessage }
        }
    }

    fun adminGrantPoints(targetUid: String, points: Long, reason: String) {
        viewModelScope.launch {
            backendRepo.adminGrantPointsServer(targetUid, points, reason)
                .onSuccess {
                    _toastMessage.value = "Points updated"
                    refreshAccountingSync()
                }
                .onFailure { err -> _toastMessage.value = err.localizedMessage }
        }
    }

    fun adminSaveSettings(pointValueUsd: Double, minWithdrawalUsd: Double, rewardsEnabled: Boolean, maxVideoDurationSec: Long) {
        viewModelScope.launch {
            walletAdminRepo.saveAdminSettings(pointValueUsd, minWithdrawalUsd, rewardsEnabled, maxVideoDurationSec)
                .onSuccess { _toastMessage.value = "Settings saved" }
                .onFailure { _toastMessage.value = it.localizedMessage }
        }
    }

    fun updateAdminTheme(themeId: String, themeLabel: String = "") {
        viewModelScope.launch {
            walletAdminRepo.updateActiveTheme(themeId)
                .onSuccess {
                    prefsRepo?.setActiveThemeId(themeId)
                    val msg = if (themeLabel.isNotBlank()) {
                        appContext?.getString(R.string.admin_theme_updated_toast, themeLabel)
                            ?: "Theme updated: $themeLabel"
                    } else {
                        appContext?.getString(R.string.admin_theme_updated_generic_toast)
                            ?: "App theme updated"
                    }
                    _toastMessage.value = msg
                }
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage
                }
        }
    }

    fun adminSavePaymentSettings(
        vodafoneCashNumber: String,
        instaPayHandle: String,
        instaPayPaymentLink: String,
        autoPaymentGatewayUrl: String
    ) {
        viewModelScope.launch {
            walletAdminRepo.savePaymentSettings(
                vodafoneCashNumber = vodafoneCashNumber,
                instaPayHandle = instaPayHandle,
                instaPayPaymentLink = instaPayPaymentLink,
                autoPaymentGatewayUrl = autoPaymentGatewayUrl
            ).onSuccess {
                _toastMessage.value = appContext?.getString(R.string.admin_payment_saved_toast)
                    ?: "تم حفظ بيانات الدفع بنجاح"
            }.onFailure {
                _toastMessage.value = it.localizedMessage
            }
        }
    }

    fun adminSaveEconomyAndPayments(
        pointValueUsd: Double,
        usdToEgpRate: Double,
        minWithdrawalUsd: Double,
        hostGiftSharePercent: Long,
        verificationFeePoints: Long = 500L,
        rewardsEnabled: Boolean,
        maxVideoDurationSec: Long,
        vodafoneCashNumber: String,
        instaPayHandle: String,
        instaPayPaymentLink: String,
        autoPaymentGatewayUrl: String
    ) {
        viewModelScope.launch {
            walletAdminRepo.saveEconomyAndPaymentSettings(
                pointValueUsd = pointValueUsd,
                usdToEgpRate = usdToEgpRate,
                minWithdrawalUsd = minWithdrawalUsd,
                hostGiftSharePercent = hostGiftSharePercent,
                verificationFeePoints = verificationFeePoints,
                rewardsEnabled = rewardsEnabled,
                maxVideoDurationSec = maxVideoDurationSec,
                vodafoneCashNumber = vodafoneCashNumber,
                instaPayHandle = instaPayHandle,
                instaPayPaymentLink = instaPayPaymentLink,
                autoPaymentGatewayUrl = autoPaymentGatewayUrl
            ).onSuccess {
                _toastMessage.value = "تم حفظ إعدادات الأسعار والنسب وبوابات الدفع"
            }.onFailure {
                _toastMessage.value = it.localizedMessage
            }
        }
    }

    fun adminSaveGatewayAndPaymentSettings(
        vodafoneCashNumber: String,
        instaPayHandle: String,
        instaPayPaymentLink: String,
        autoPaymentGatewayUrl: String,
        paymentGatewayProvider: String,
        paymentGatewayEnabled: Boolean,
        paymentGatewayWorkerBaseUrl: String,
        gatewayMerchantId: String,
        gatewayPublicKey: String,
        gatewayCardIntegrationId: String,
        gatewayWalletIntegrationId: String,
        gatewaySettlementAccount: String,
        gatewaySettlementWallet: String
    ) {
        val current = adminSettings.value
        viewModelScope.launch {
            _isGatewayBusy.value = true
            try {
                walletAdminRepo.saveGatewayAndPaymentSettings(
                    pointValueUsd = current.pointValueUsd,
                    usdToEgpRate = current.usdToEgpRate,
                    minWithdrawalUsd = current.minWithdrawalUsd,
                    hostGiftSharePercent = current.hostGiftSharePercent,
                    verificationFeePoints = current.verificationFeePoints,
                    rewardsEnabled = current.rewardsEnabled,
                    maxVideoDurationSec = current.maxVideoDurationSec,
                    vodafoneCashNumber = vodafoneCashNumber,
                    instaPayHandle = instaPayHandle,
                    instaPayPaymentLink = instaPayPaymentLink,
                    autoPaymentGatewayUrl = autoPaymentGatewayUrl,
                    paymentGatewayProvider = paymentGatewayProvider,
                    paymentGatewayEnabled = paymentGatewayEnabled,
                    paymentGatewayWorkerBaseUrl = paymentGatewayWorkerBaseUrl,
                    gatewayMerchantId = gatewayMerchantId,
                    gatewayPublicKey = gatewayPublicKey,
                    gatewayCardIntegrationId = gatewayCardIntegrationId,
                    gatewayWalletIntegrationId = gatewayWalletIntegrationId,
                    gatewaySettlementAccount = gatewaySettlementAccount,
                    gatewaySettlementWallet = gatewaySettlementWallet
                ).onSuccess {
                    _toastMessage.value = appContext?.getString(R.string.admin_gateway_saved_toast)
                        ?: "تم حفظ بيانات بوابة الدفع وحسابات التحصيل"
                }.onFailure { err ->
                    _toastMessage.value = err.localizedMessage
                }
            } finally {
                _isGatewayBusy.value = false
            }
        }
    }

    fun adminFetchGatewayConfigStatus(customWorkerUrl: String = "") {
        val repo = paymentGatewayRepo ?: return
        val workerBase = customWorkerUrl.trim().ifBlank {
            adminSettings.value.resolvedPaymentWorkerBaseUrl()
        }
        if (!workerBase.startsWith("https://")) return
        viewModelScope.launch {
            repo.adminGetPaymentConfig(workerBase)
                .onSuccess { status -> _gatewayConfigStatus.value = status }
        }
    }

    fun adminSyncGatewaySecretsAndWebhook(
        workerBaseUrl: String,
        provider: String,
        merchantId: String,
        publicKey: String,
        cardIntegrationId: String,
        walletIntegrationId: String,
        apiKey: String,
        secretKey: String,
        hmacSecret: String,
        serviceAccountJson: String,
        onSuccess: () -> Unit = {}
    ) {
        val repo = paymentGatewayRepo ?: return
        val effectiveBase = workerBaseUrl.trim().ifBlank { adminSettings.value.resolvedPaymentWorkerBaseUrl() }
        if (!effectiveBase.startsWith("https://")) {
            _toastMessage.value = "أدخل رابط خادم بوابة الدفع والـ Webhook (https://...)"
            return
        }
        viewModelScope.launch {
            _isGatewayBusy.value = true
            try {
                repo.adminSavePaymentConfig(
                    workerBaseUrl = effectiveBase,
                    provider = provider,
                    merchantId = merchantId,
                    publicKey = publicKey,
                    cardIntegrationId = cardIntegrationId,
                    walletIntegrationId = walletIntegrationId,
                    apiKey = apiKey,
                    secretKey = secretKey,
                    hmacSecret = hmacSecret,
                    serviceAccountJson = serviceAccountJson
                ).onSuccess { status ->
                    _gatewayConfigStatus.value = status
                    val current = adminSettings.value
                    walletAdminRepo.saveGatewayAndPaymentSettings(
                        pointValueUsd = current.pointValueUsd,
                        usdToEgpRate = current.usdToEgpRate,
                        minWithdrawalUsd = current.minWithdrawalUsd,
                        hostGiftSharePercent = current.hostGiftSharePercent,
                        verificationFeePoints = current.verificationFeePoints,
                        rewardsEnabled = current.rewardsEnabled,
                        maxVideoDurationSec = current.maxVideoDurationSec,
                        vodafoneCashNumber = current.vodafoneCashNumber,
                        instaPayHandle = current.instaPayHandle,
                        instaPayPaymentLink = current.instaPayPaymentLink,
                        autoPaymentGatewayUrl = current.autoPaymentGatewayUrl,
                        paymentGatewayProvider = provider,
                        paymentGatewayEnabled = current.paymentGatewayEnabled,
                        paymentGatewayWorkerBaseUrl = effectiveBase,
                        gatewayMerchantId = merchantId,
                        gatewayPublicKey = publicKey,
                        gatewayCardIntegrationId = cardIntegrationId,
                        gatewayWalletIntegrationId = walletIntegrationId,
                        gatewaySettlementAccount = current.gatewaySettlementAccount,
                        gatewaySettlementWallet = current.gatewaySettlementWallet,
                        gatewaySecretsConfigured = status.readyForAutoWebhooks
                    )
                    _toastMessage.value = appContext?.getString(R.string.admin_gateway_secrets_saved_toast)
                        ?: "تم حفظ مفاتيح البوابة والتحقق التلقائي على الخادم ✓"
                    onSuccess()
                }.onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "تعذر حفظ مفاتيح البوابة"
                }
            } finally {
                _isGatewayBusy.value = false
            }
        }
    }

    fun startProgrammaticGatewayTopUp(
        context: Context,
        channel: String,
        amountEgp: Double
    ) {
        val repo = paymentGatewayRepo ?: return
        val settings = adminSettings.value
        val workerBase = settings.resolvedPaymentWorkerBaseUrl()
        if (!settings.paymentGatewayEnabled || !workerBase.startsWith("https://")) {
            _toastMessage.value = "بوابة الدفع الفوري غير مفعّلة بعد من لوحة التحكم"
            return
        }
        val cleanEgp = amountEgp.coerceAtLeast(0.0)
        if (cleanEgp < 5.0) {
            _toastMessage.value = "الحد الأدنى للشحن الفوري هو 5 جنيه"
            return
        }
        val amountUsd = settings.usdForEgp(cleanEgp)
        val pointsRequested = settings.pointsForEgp(cleanEgp)
        if (pointsRequested <= 0L) {
            _toastMessage.value = "المبلغ غير كافٍ لإضافة نقاط"
            return
        }
        val username = currentUserProfile.value?.username.orEmpty().ifBlank { "user_${currentUserId.take(6)}" }
        viewModelScope.launch {
            _isGatewayBusy.value = true
            try {
                repo.createCheckout(
                    workerBaseUrl = workerBase,
                    provider = settings.paymentGatewayProvider.ifBlank { "paymob" },
                    channel = channel,
                    amountEgp = cleanEgp,
                    amountUsd = amountUsd,
                    pointsRequested = pointsRequested,
                    username = username
                ).onSuccess { session ->
                    _activeGatewayOrder.value = GatewayOrderStatus(
                        orderId = session.orderId,
                        status = "pending",
                        webhookVerified = false,
                        provider = session.provider,
                        gatewayTransactionId = "",
                        pointsRequested = pointsRequested
                    )
                    EarnLogic.openExternalUrl(context, session.checkoutUrl)
                }.onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "تعذر بدء جلسة الدفع"
                }
            } finally {
                _isGatewayBusy.value = false
            }
        }
    }

    fun refreshGatewayOrderStatus(orderId: String, silent: Boolean = false) {
        val repo = paymentGatewayRepo ?: return
        val cleanOrderId = orderId.trim().ifBlank { _activeGatewayOrder.value?.orderId.orEmpty() }
        if (cleanOrderId.isBlank()) return
        val workerBase = adminSettings.value.resolvedPaymentWorkerBaseUrl()
        if (!workerBase.startsWith("https://")) return
        viewModelScope.launch {
            if (!silent) _isGatewayBusy.value = true
            try {
                repo.getOrderStatus(workerBase, cleanOrderId)
                    .onSuccess { status ->
                        _activeGatewayOrder.value = status
                        if (status.status == "approved" && status.webhookVerified) {
                            refreshAccountingSync()
                            _toastMessage.value = appContext?.getString(R.string.wallet_gateway_verified_toast)
                                ?: "تم التحقق التلقائي من الدفع عبر Webhook وإضافة الرصيد لمحفظتك ✓"
                        } else if (!silent && status.status == "pending") {
                            _toastMessage.value = "بانتظار إخطار التأكيد (Webhook) من بوابة الدفع..."
                        } else if (!silent && status.status == "rejected") {
                            _toastMessage.value = "لم تكتمل عملية الدفع أو تم رفضها من البوابة"
                        }
                    }
                    .onFailure { err ->
                        if (!silent) {
                            _toastMessage.value = err.localizedMessage ?: "تعذر فحص حالة الطلب"
                        }
                    }
            } finally {
                if (!silent) _isGatewayBusy.value = false
            }
        }
    }

    fun clearActiveGatewayOrder() {
        _activeGatewayOrder.value = null
    }

    fun purchaseAccountVerification(
        onInsufficientBalance: (Long) -> Unit = {},
        onSuccess: () -> Unit = {}
    ) {
        if (_isAccountActionBusy.value) return
        viewModelScope.launch {
            _isAccountActionBusy.value = true
            try {
                walletAdminRepo.purchaseAccountVerification()
                    .onSuccess {
                        _toastMessage.value = appContext?.getString(R.string.wallet_verify_success_toast)
                            ?: "تم دفع الرسوم وتوثيق حسابك بنجاح ✓"
                        refreshAccountingSync()
                        onSuccess()
                    }
                    .onFailure { err ->
                        when (err) {
                            is InsufficientWalletBalanceException -> {
                                val missing = (err.requiredPoints - err.availablePoints).coerceAtLeast(1L)
                                _toastMessage.value = appContext?.getString(R.string.wallet_verify_insufficient, missing)
                                    ?: "ينقصك $missing نقطة لإتمام التوثيق"
                                onInsufficientBalance(missing)
                            }
                            else -> {
                                val msg = if (err.message == "ACCOUNT_ALREADY_VERIFIED") {
                                    appContext?.getString(R.string.account_verify_already_done)
                                        ?: "حسابك موثق بالفعل ✓"
                                } else {
                                    err.localizedMessage ?: "تعذر إتمام التوثيق"
                                }
                                _toastMessage.value = msg
                            }
                        }
                    }
            } finally {
                _isAccountActionBusy.value = false
            }
        }
    }

    fun deactivateAccount(reason: String, onSuccess: () -> Unit) {
        if (_isAccountActionBusy.value) return
        val cleanReason = reason.trim()
        if (cleanReason.isEmpty()) {
            _toastMessage.value = appContext?.getString(R.string.account_reason_required)
                ?: "يرجى كتابة السبب أولاً"
            return
        }
        viewModelScope.launch {
            _isAccountActionBusy.value = true
            try {
                prefsRepo?.setPendingAccountSignOutUid(currentUserId)
                userRepo.deactivateAccount(cleanReason)
                    .onSuccess {
                        _toastMessage.value = appContext?.getString(R.string.account_deactivated_toast)
                            ?: "تم تعطيل الحساب وإخفاء البيانات بنجاح"
                        onSuccess()
                    }
                    .onFailure { err ->
                        prefsRepo?.clearPendingAccountSignOutUid()
                        _toastMessage.value = err.localizedMessage ?: "تعذر تعطيل الحساب"
                    }
            } finally {
                _isAccountActionBusy.value = false
            }
        }
    }

    fun requestDeleteAccount(reason: String, onSuccess: () -> Unit) {
        if (_isAccountActionBusy.value) return
        val cleanReason = reason.trim()
        if (cleanReason.isEmpty()) {
            _toastMessage.value = appContext?.getString(R.string.account_reason_required)
                ?: "يرجى كتابة السبب أولاً"
            return
        }
        viewModelScope.launch {
            _isAccountActionBusy.value = true
            try {
                prefsRepo?.setPendingAccountSignOutUid(currentUserId)
                userRepo.requestDeleteAccount7Days(cleanReason)
                    .onSuccess {
                        onSuccess()
                    }
                    .onFailure { err ->
                        prefsRepo?.clearPendingAccountSignOutUid()
                        _toastMessage.value = err.localizedMessage ?: "تعذر تنفيذ طلب حذف الحساب"
                    }
            } finally {
                _isAccountActionBusy.value = false
            }
        }
    }

    fun clearPendingAccountSignOut() {
        viewModelScope.launch {
            prefsRepo?.clearPendingAccountSignOutUid()
        }
    }

    fun submitTopUpRequest(
        amountEgp: Double,
        method: String,
        senderReference: String,
        onSubmitted: () -> Unit = {}
    ) {
        val cfg = adminSettings.value
        val usd = cfg.usdForEgp(amountEgp)
        val pts = cfg.pointsForEgp(amountEgp)
        if (amountEgp <= 0.0 || usd <= 0.0 || pts <= 0L) {
            _toastMessage.value = "أدخل مبلغ شحن صحيح"
            return
        }
        val profile = resolveCurrentProfile()
        viewModelScope.launch {
            walletAdminRepo.submitTopUpRequest(
                username = profile?.username.orEmpty(),
                method = method,
                amountEgp = amountEgp,
                amountUsd = usd,
                pointsRequested = pts,
                senderReference = senderReference
            ).onSuccess {
                _toastMessage.value = "تم إرسال طلب شحن $pts نقطة ($amountEgp EGP) وجارٍ المراجعة"
                onSubmitted()
            }.onFailure {
                _toastMessage.value = it.localizedMessage ?: "تعذر إرسال طلب الشحن"
            }
        }
    }

    fun adminReviewTopUpRequest(requestId: String, approve: Boolean, note: String = "") {
        viewModelScope.launch {
            walletAdminRepo.adminReviewTopUpRequest(requestId, approve, note)
                .onSuccess {
                    _toastMessage.value = if (approve) {
                        "تم اعتماد الشحن وإضافة النقاط إلى محفظة المستخدم"
                    } else {
                        "تم رفض طلب الشحن"
                    }
                    refreshAccountingSync()
                }
                .onFailure { _toastMessage.value = it.localizedMessage }
        }
    }

    fun adminSaveGiftItem(
        giftId: String,
        nameAr: String,
        nameEn: String,
        emoji: String,
        pointsCost: Long,
        sortOrder: Long
    ) {
        viewModelScope.launch {
            walletAdminRepo.saveGiftCatalogEntry(
                giftId = giftId,
                nameAr = nameAr,
                nameEn = nameEn,
                emoji = emoji,
                pointsCost = pointsCost,
                sortOrder = sortOrder
            ).onSuccess {
                _toastMessage.value = "تم حفظ الهدية وتحديث الأسعار"
            }.onFailure {
                _toastMessage.value = it.localizedMessage
            }
        }
    }

    fun adminDeleteGiftItem(giftId: String) {
        viewModelScope.launch {
            walletAdminRepo.deleteGiftCatalogEntry(giftId)
                .onSuccess { _toastMessage.value = "تم حذف الهدية" }
                .onFailure { _toastMessage.value = it.localizedMessage }
        }
    }

    fun adminSeedDefaultGifts() {
        viewModelScope.launch {
            walletAdminRepo.seedDefaultGiftCatalog()
                .onSuccess { _toastMessage.value = "تمت استعادة كتالوج الهدايا الافتراضي" }
                .onFailure { _toastMessage.value = it.localizedMessage }
        }
    }

    fun adminSaveTrendingSong(
        songId: String = "",
        title: String,
        artist: String,
        audioUrl: String,
        genre: String = "Trending",
        durationSec: Long = 30L,
        trendRank: Long = 1L,
        isFeatured: Boolean = true
    ) {
        viewModelScope.launch {
            videoRepo.saveTrendingSong(
                songId = songId,
                title = title,
                artist = artist,
                audioUrl = audioUrl,
                genre = genre,
                durationSec = durationSec,
                trendRank = trendRank,
                isFeatured = isFeatured
            ).onSuccess {
                _toastMessage.value = "تم نشر الأغنية في مكتبة الترند السحابية!"
            }.onFailure {
                _toastMessage.value = it.localizedMessage
            }
        }
    }

    fun adminDeleteTrendingSong(songId: String) {
        viewModelScope.launch {
            videoRepo.deleteTrendingSongAndSnapshot(songId)
                .onSuccess { song ->
                    if (song != null) {
                        smartStorageRepo?.purgeMediaUrlsImmediately(
                            urls = listOf(song.audioUrl, song.coverUrl),
                            ownerUid = song.addedBy.ifBlank { currentUserId },
                            isAdminActor = true
                        )
                    }
                    _toastMessage.value = "تم حذف الأغنية من الترند"
                }
                .onFailure { _toastMessage.value = it.localizedMessage }
        }
    }

    fun adminAssignRole(
        targetUid: String,
        email: String,
        role: String,
        username: String = "",
        displayName: String = "",
        permissions: List<String> = emptyList()
    ) {
        viewModelScope.launch {
            walletAdminRepo.assignAdminRole(
                targetUid = targetUid,
                email = email,
                role = role,
                username = username,
                displayName = displayName,
                permissions = permissions
            ).onSuccess {
                _toastMessage.value = appContext?.getString(R.string.admin_role_updated)
                    ?: "تم حفظ المشرف والاختصاصات بنجاح"
            }.onFailure {
                _toastMessage.value = it.localizedMessage
            }
        }
    }

    fun adminRemoveRole(targetUid: String) {
        viewModelScope.launch {
            walletAdminRepo.removeAdminRole(targetUid).onFailure { _toastMessage.value = it.localizedMessage }
        }
    }

    fun adminEndLiveStream(streamId: String) {
        viewModelScope.launch {
            liveRepo.endStream(streamId)
        }
    }

    fun refreshWatchWheelStatus() {
        viewModelScope.launch {
            backendRepo.fetchWatchWheelStatus().onSuccess { status ->
                _watchWheelState.value = _watchWheelState.value.copy(
                    enabled = status.enabled,
                    cycleSec = status.cycleSec,
                    pointsPerCycle = status.pointsPerCycle,
                    dailyCapCycles = status.dailyCapCycles,
                    todayCycles = status.todayCycles
                )
            }
        }
    }

    fun onFeedPlaybackTick(
        videoId: String,
        deltaMillis: Long,
        isScreenActive: Boolean,
        isVideoPlaying: Boolean
    ) {
        val current = _watchWheelState.value
        val settings = adminSettings.value
        val effectiveEnabled = settings.watchWheelEnabled && current.enabled
        val cycleMillis = settings.watchWheelCycleSec.coerceIn(10L, 180L) * 1000L
        val switchedVideo = videoId.isNotBlank() && videoId != current.currentVideoId
        val isVideoAlreadyRewarded = videoId.isNotBlank() && videoId in current.rewardedVideoIds
        val startElapsedMillis = when {
            isVideoAlreadyRewarded -> cycleMillis
            switchedVideo -> 0L
            else -> current.elapsedMillis
        }

        val outcome = WatchWheelLogic.advanceTick(
            currentElapsedMillis = startElapsedMillis,
            deltaMillis = deltaMillis,
            cycleSec = settings.watchWheelCycleSec,
            isEnabled = effectiveEnabled,
            isScreenActive = isScreenActive,
            isVideoPlaying = isVideoPlaying,
            isClaiming = current.isClaiming,
            isDailyCapReached = current.dailyCapReached,
            isVideoAlreadyRewarded = isVideoAlreadyRewarded
        )
        val updatedRewardedSet = if (outcome.cycleCompleted && videoId.isNotBlank()) {
            current.rewardedVideoIds + videoId
        } else {
            current.rewardedVideoIds
        }
        _watchWheelState.value = current.copy(
            enabled = effectiveEnabled,
            currentVideoId = if (videoId.isNotBlank()) videoId else current.currentVideoId,
            rewardedVideoIds = updatedRewardedSet,
            cycleSec = settings.watchWheelCycleSec,
            pointsPerCycle = settings.watchWheelPointsPerCycle,
            dailyCapCycles = settings.watchWheelDailyCapCycles,
            elapsedMillis = outcome.nextElapsedMillis,
            isActivelyPlaying = effectiveEnabled && isScreenActive && isVideoPlaying && !isVideoAlreadyRewarded && !outcome.cycleCompleted
        )
        if (outcome.cycleCompleted && videoId.isNotBlank()) {
            viewModelScope.launch {
                prefsRepo?.addRewardedWatchVideo(EarnLogic.cairoToday().toString(), videoId)
            }
            claimWatchWheelCycle(videoId, outcome.completedWatchSeconds)
        }
    }

    private fun claimWatchWheelCycle(videoId: String, watchedSec: Long) {
        if (_watchWheelState.value.isClaiming) return
        viewModelScope.launch {
            _watchWheelState.value = _watchWheelState.value.copy(isClaiming = true)
            backendRepo.claimWatchWheelReward(videoId = videoId, watchedSec = watchedSec)
                .onSuccess { res ->
                    _watchWheelState.value = _watchWheelState.value.copy(
                        isClaiming = false,
                        rewardedVideoIds = _watchWheelState.value.rewardedVideoIds + videoId,
                        todayCycles = res.todayCycles,
                        dailyCapCycles = res.dailyCapCycles,
                        lastAwardedPoints = if (res.awarded && res.pointsDelta > 0L) res.pointsDelta else null,
                        statusNotice = when {
                            res.reason == "daily_cap_reached" -> "تم الوصول للحد اليومي لعجلة المشاهدة"
                            res.reason == "disabled" -> "تم إيقاف عجلة الربح من الإدارة"
                            else -> ""
                        }
                    )
                    if (res.awarded && res.pointsDelta > 0L) {
                        delay(2400L)
                        _watchWheelState.value = _watchWheelState.value.copy(lastAwardedPoints = null)
                    }
                }
                .onFailure { err ->
                    Log.w(TAG, "Watch wheel claim error", err)
                    _watchWheelState.value = _watchWheelState.value.copy(
                        isClaiming = false,
                        statusNotice = err.localizedMessage.orEmpty()
                    )
                }
        }
    }

    fun adminUpdateWatchWheelSettings(
        enabled: Boolean,
        cycleSec: Long = adminSettings.value.watchWheelCycleSec,
        pointsPerCycle: Long = adminSettings.value.watchWheelPointsPerCycle,
        dailyCapCycles: Long = adminSettings.value.watchWheelDailyCapCycles
    ) {
        viewModelScope.launch {
            walletAdminRepo.updateWatchWheelSettings(
                enabled = enabled,
                cycleSec = cycleSec,
                pointsPerCycle = pointsPerCycle,
                dailyCapCycles = dailyCapCycles
            ).onSuccess {
                _watchWheelState.value = _watchWheelState.value.copy(
                    enabled = enabled,
                    cycleSec = cycleSec.coerceIn(10L, 180L),
                    pointsPerCycle = pointsPerCycle.coerceIn(1L, 500L),
                    dailyCapCycles = dailyCapCycles.coerceIn(1L, 500L),
                    elapsedMillis = if (enabled) _watchWheelState.value.elapsedMillis else 0L
                )
                _toastMessage.value = if (enabled) {
                    "تم تشغيل عجلة الربح من المشاهدات"
                } else {
                    "تم إيقاف عجلة الربح من المشاهدات"
                }
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "تعذر تحديث إعدادات عجلة الربح"
            }
        }
    }

    fun adminUpdateContentSafetyFilter(
        enabled: Boolean,
        allowSwimwear: Boolean = true
    ) {
        viewModelScope.launch {
            walletAdminRepo.updateContentSafetyFilterSettings(
                enabled = enabled,
                allowSwimwear = allowSwimwear
            ).onSuccess {
                _toastMessage.value = appContext?.getString(
                    if (enabled) R.string.admin_safety_filter_enabled_toast else R.string.admin_safety_filter_disabled_toast
                ) ?: if (enabled) "Safety filter enabled" else "Safety filter disabled"
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "Unable to update safety filter"
            }
        }
    }

    fun refreshR2Usage() {
        viewModelScope.launch {
            val cfg = adminSettings.value
            val usingCloudinaryOnly = (cfg.storageBackend == "cloudinary" || cfg.r2SignerBaseUrl.isBlank()) &&
                cfg.cloudinaryCloudName.isNotBlank() && cfg.cloudinaryUploadPreset.isNotBlank()
            if (usingCloudinaryOnly) {
                _r2UsageError.value = null
                _isLoadingR2Usage.value = false
                return@launch
            }
            _isLoadingR2Usage.value = true
            storageRepo.fetchR2UsageSummary()
                .onSuccess { summary ->
                    _r2QuotaSummary.value = summary
                    _r2UsageError.value = null
                }
                .onFailure { err ->
                    _r2UsageError.value = err.localizedMessage ?: "Unable to fetch storage usage"
                }
            _isLoadingR2Usage.value = false
        }
    }

    fun adminUpdateR2SignerBaseUrl(url: String) {
        viewModelScope.launch {
            walletAdminRepo.updateR2SignerBaseUrl(url)
                .onSuccess {
                    runCatching { storageRepo.updateSignerBaseUrl(url) }
                    _toastMessage.value = "S3 Worker endpoint saved"
                    if (url.isNotBlank()) {
                        refreshR2Usage()
                    } else {
                        _r2QuotaSummary.value = null
                        _r2UsageError.value = null
                    }
                }
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "Invalid S3 Worker URL"
                }
        }
    }

    fun adminUpdateCloudinaryConfig(cloudName: String, uploadPreset: String) {
        viewModelScope.launch {
            walletAdminRepo.updateCloudinaryConfig(cloudName, uploadPreset)
                .onSuccess {
                    val cfg = adminSettings.value
                    runCatching {
                        storageRepo.updateStorageConfig(
                            backend = "cloudinary",
                            workerUrl = cfg.r2SignerBaseUrl,
                            cloudName = cloudName.trim(),
                            uploadPreset = uploadPreset.trim()
                        )
                    }
                    _r2UsageError.value = null
                    _toastMessage.value = "Cloudinary activated (Free, No Card)"
                }
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "Invalid Cloudinary configuration"
                }
        }
    }

    fun adminRunSmartStorageCleanup() {
        val repo = smartStorageRepo ?: return
        val ctx = appContext ?: return
        if (_isRunningSmartCleanup.value) return
        viewModelScope.launch {
            _isRunningSmartCleanup.value = true
            try {
                val log = repo.executeCleanupCycle(
                    context = ctx,
                    triggeredBy = "manual_admin",
                    isAdminScan = _isAdmin.value
                )
                refreshR2Usage()
                val freedLabel = VideoCompressionReport.formatBytesCompact(log.freedBytes + log.localCacheFreedBytes)
                _toastMessage.value = ctx.getString(
                    R.string.admin_smart_cleanup_done_toast,
                    log.deletedCount.toInt(),
                    freedLabel
                )
            } finally {
                _isRunningSmartCleanup.value = false
            }
        }
    }

    fun adminSetAutoFailover(enabled: Boolean) {
        viewModelScope.launch {
            walletAdminRepo.saveAutoFailoverEnabled(enabled)
                .onSuccess {
                    _toastMessage.value = if (enabled) {
                        appContext?.getString(R.string.storage_failover_enabled_toast)
                            ?: "تم تفعيل التنقل التلقائي بين قواعد التخزين السحابية"
                    } else {
                        appContext?.getString(R.string.storage_failover_disabled_toast)
                            ?: "تم إيقاف التنقل التلقائي بين قواعد التخزين"
                    }
                }
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "Unable to update auto-failover"
                }
        }
    }

    fun selectBackupPoolForFiles(poolId: String) {
        _selectedBackupPoolId.value = poolId
        val cached = _backupRemoteFilesByPool.value[poolId]
        if (cached != null) {
            _backupRemoteFiles.value = cached
        } else {
            val targetPool = storagePools.value.firstOrNull { it.id == poolId && it.provider == "vyora_backup" && it.isConfigured() }
            if (targetPool != null) {
                adminRefreshBackupPoolHealth(targetPool)
            } else {
                _backupRemoteFiles.value = emptyList()
            }
        }
    }

    fun adminSaveStoragePool(
        poolId: String = "",
        label: String,
        provider: String,
        cloudName: String = "",
        uploadPreset: String = "",
        endpointUrl: String = "",
        anonKey: String = "",
        bucketName: String = "vyora-media",
        capacityGb: Double = 25.0,
        priority: Int = 1,
        alertThresholdPercent: Int = 85,
        serviceUrl: String = "",
        securityKey: String = "",
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val resolvedId = poolId.trim().takeIf { it.isNotEmpty() }
                ?: ("pool_" + UUID.randomUUID().toString().replace("-", "").take(14))
            val existingPool = storagePools.value.firstOrNull { it.id == resolvedId }
            val cleanWorker = endpointUrl.trim().trimEnd('/')
            val cleanServiceInput = serviceUrl.trim()
            val cleanSecurityInput = securityKey.trim()

            var resolvedEncServiceUrl = ""
            var resolvedEncApiKey = ""
            var resolvedMaskedServiceUrl = ""
            var resolvedMaskedApiKey = ""
            var resolvedMode = ""

            if (provider.trim().lowercase() == "vyora_backup") {
                val validatedServiceUrl = if (cleanServiceInput.isNotEmpty()) {
                    val v = runCatching { StorageCredentialCipher.normalizeAndValidateServiceUrl(cleanServiceInput) }
                    if (v.isFailure) {
                        _toastMessage.value = v.exceptionOrNull()?.localizedMessage ?: "رابط الخدمة غير صالح"
                        return@launch
                    }
                    v.getOrThrow()
                } else ""

                if (cleanSecurityInput.isNotEmpty() && cleanSecurityInput.length !in 4..512) {
                    _toastMessage.value = "مفتاح الأمان يجب أن يكون بين 4 و 512 حرفاً"
                    return@launch
                }

                resolvedEncServiceUrl = if (validatedServiceUrl.isNotEmpty()) {
                    StorageCredentialCipher.encrypt(validatedServiceUrl, resolvedId, context = appContext)
                } else {
                    existingPool?.encryptedServiceUrl.orEmpty()
                }
                resolvedMaskedServiceUrl = if (validatedServiceUrl.isNotEmpty()) {
                    StorageCredentialCipher.maskServiceUrl(validatedServiceUrl)
                } else {
                    existingPool?.maskedServiceUrl.orEmpty()
                }
                resolvedEncApiKey = if (cleanSecurityInput.isNotEmpty()) {
                    StorageCredentialCipher.encrypt(cleanSecurityInput, resolvedId, context = appContext)
                } else {
                    existingPool?.encryptedApiKey.orEmpty()
                }
                resolvedMaskedApiKey = if (cleanSecurityInput.isNotEmpty()) {
                    StorageCredentialCipher.maskApiKey(cleanSecurityInput)
                } else {
                    existingPool?.maskedApiKey.orEmpty()
                }

                val hasCustomEncrypted = resolvedEncServiceUrl.isNotBlank() && resolvedEncApiKey.isNotBlank()
                if (hasCustomEncrypted) {
                    if (cleanWorker.startsWith("https://")) {
                        val plainServiceForWorker = validatedServiceUrl.ifBlank {
                            runCatching {
                                StorageCredentialCipher.decrypt(resolvedEncServiceUrl, resolvedId, context = appContext)
                            }.getOrDefault("")
                        }
                        val plainKeyForWorker = cleanSecurityInput.ifBlank {
                            runCatching {
                                StorageCredentialCipher.decrypt(resolvedEncApiKey, resolvedId, context = appContext)
                            }.getOrDefault("")
                        }
                        if (plainServiceForWorker.isNotEmpty() || plainKeyForWorker.isNotEmpty()) {
                            val syncRes = storageRepo.syncBackupPoolCredentialsToWorker(
                                workerBaseUrl = cleanWorker,
                                poolId = resolvedId,
                                serviceUrl = plainServiceForWorker,
                                securityKey = plainKeyForWorker
                            )
                            if (syncRes.isFailure) {
                                _toastMessage.value = syncRes.exceptionOrNull()?.localizedMessage
                                    ?: "تعذر مزامنة بيانات الخادم المشفرة"
                                return@launch
                            }
                            resolvedMode = if (syncRes.getOrDefault(false)) "worker_proxy" else "direct_encrypted"
                        } else {
                            resolvedMode = "worker_proxy"
                        }
                    } else {
                        resolvedMode = "direct_encrypted"
                    }
                } else {
                    resolvedMode = "legacy_env"
                }
            }

            val savedEndpointUrl = if (provider.trim().lowercase() == "vyora_backup" && resolvedMode == "direct_encrypted") {
                ""
            } else {
                cleanWorker
            }

            walletAdminRepo.saveStoragePool(
                poolId = resolvedId,
                label = label,
                provider = provider,
                cloudName = cloudName,
                uploadPreset = uploadPreset,
                endpointUrl = savedEndpointUrl,
                anonKey = anonKey,
                bucketName = bucketName,
                capacityGb = capacityGb,
                priority = priority,
                alertThresholdPercent = alertThresholdPercent,
                serviceUrl = cleanServiceInput,
                securityKey = cleanSecurityInput,
                encryptedServiceUrl = resolvedEncServiceUrl,
                encryptedApiKey = resolvedEncApiKey,
                maskedServiceUrl = resolvedMaskedServiceUrl,
                maskedApiKey = resolvedMaskedApiKey,
                credentialMode = resolvedMode
            ).onSuccess { savedId ->
                _toastMessage.value = appContext?.getString(R.string.storage_pool_saved_toast)
                    ?: "تم حفظ قاعدة التخزين السحابية المجانية"
                if (provider.trim().lowercase() == "vyora_backup") {
                    val refreshPool = CloudStoragePool(
                        id = savedId,
                        label = label,
                        provider = "vyora_backup",
                        endpointUrl = savedEndpointUrl,
                        encryptedServiceUrl = resolvedEncServiceUrl,
                        encryptedApiKey = resolvedEncApiKey,
                        maskedServiceUrl = resolvedMaskedServiceUrl,
                        maskedApiKey = resolvedMaskedApiKey,
                        credentialsEncrypted = resolvedEncServiceUrl.isNotBlank() && resolvedEncApiKey.isNotBlank(),
                        credentialMode = resolvedMode,
                        priority = priority,
                        alertThresholdPercent = alertThresholdPercent
                    )
                    if (refreshPool.isConfigured()) {
                        adminRefreshBackupPoolHealth(refreshPool)
                    }
                }
                onSaved()
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "Unable to save storage pool"
            }
        }
    }

    fun adminUpdatePoolPriorityAndThreshold(
        poolId: String,
        priority: Int,
        alertThresholdPercent: Int
    ) {
        viewModelScope.launch {
            walletAdminRepo.updateStoragePoolPriorityAndThreshold(poolId, priority, alertThresholdPercent)
                .onSuccess {
                    _toastMessage.value = appContext?.getString(R.string.storage_pool_saved_toast)
                        ?: "تم تحديث أولوية وحد التنبيه لقاعدة التخزين"
                }
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "Unable to update pool settings"
                }
        }
    }

    fun adminRefreshBackupPoolHealth(pool: CloudStoragePool) {
        if (pool.provider != "vyora_backup" || !pool.isConfigured()) return
        viewModelScope.launch {
            _isRefreshingBackupHealth.value = true
            _selectedBackupPoolId.value = pool.id
            try {
                val health = storageRepo.fetchBackupPoolHealth(pool)
                _backupHealthSnapshots.value = _backupHealthSnapshots.value + (pool.id to health)
                walletAdminRepo.updateStoragePoolHealthStats(pool.id, health)
                walletAdminRepo.appendStorageOperationLog(
                    StorageOperationEvent(
                        eventType = "health_check",
                        severity = if (health.reachable) "info" else "error",
                        poolId = pool.id,
                        poolLabel = pool.label,
                        provider = pool.provider,
                        httpCode = health.httpStatus,
                        message = if (health.reachable) {
                            "Backup server reachable (${health.latencyMs}ms, files=${health.filesCount ?: 0})"
                        } else {
                            health.error.ifBlank { "Backup server unreachable (HTTP ${health.httpStatus})" }
                        }
                    )
                )
                if (health.reachable) {
                    storageRepo.listBackupPoolFiles(pool)
                        .onSuccess { (items, _) ->
                            _backupRemoteFilesByPool.value = _backupRemoteFilesByPool.value + (pool.id to items)
                            if (_selectedBackupPoolId.value == pool.id) {
                                _backupRemoteFiles.value = items
                            }
                        }
                } else {
                    _backupRemoteFilesByPool.value = _backupRemoteFilesByPool.value + (pool.id to emptyList())
                    if (_selectedBackupPoolId.value == pool.id) {
                        _backupRemoteFiles.value = emptyList()
                    }
                }
            } finally {
                _isRefreshingBackupHealth.value = false
            }
        }
    }

    fun adminDeleteBackupRemoteFile(pool: CloudStoragePool, fileId: String) {
        viewModelScope.launch {
            val res = storageRepo.deleteBackupPoolFile(pool, fileId)
            if (res.deleted) {
                walletAdminRepo.appendStorageOperationLog(
                    StorageOperationEvent(
                        eventType = "remote_delete",
                        severity = "info",
                        poolId = pool.id,
                        poolLabel = pool.label,
                        provider = pool.provider,
                        fileId = fileId,
                        httpCode = res.httpCode,
                        message = "Deleted remote backup file $fileId"
                    )
                )
                adminRefreshBackupPoolHealth(pool)
                _toastMessage.value = appContext?.getString(R.string.backup_remote_file_deleted_toast)
                    ?: "تم حذف الملف من التخزين الاحتياطي"
            } else {
                _toastMessage.value = res.errorMessage.ifBlank { "تعذر حذف الملف من الخادم" }
            }
        }
    }

    fun adminToggleStoragePool(poolId: String, nextStatus: String) {
        viewModelScope.launch {
            walletAdminRepo.toggleStoragePoolStatus(poolId, nextStatus)
                .onFailure { err -> _toastMessage.value = err.localizedMessage }
        }
    }

    fun adminDeleteStoragePool(poolId: String) {
        viewModelScope.launch {
            val existing = storagePools.value.firstOrNull { it.id == poolId }
            if (existing?.provider == "vyora_backup" &&
                existing.credentialMode == "worker_proxy" &&
                existing.endpointUrl.startsWith("https://")
            ) {
                storageRepo.deleteBackupPoolCredentialsFromWorker(existing.endpointUrl, poolId)
            }
            walletAdminRepo.deleteStoragePool(poolId)
                .onSuccess {
                    _backupHealthSnapshots.value = _backupHealthSnapshots.value - poolId
                    _backupRemoteFilesByPool.value = _backupRemoteFilesByPool.value - poolId
                    if (_selectedBackupPoolId.value == poolId) {
                        _selectedBackupPoolId.value = ""
                        _backupRemoteFiles.value = emptyList()
                    }
                    _toastMessage.value = appContext?.getString(R.string.storage_pool_deleted_toast)
                        ?: "تم حذف قاعدة التخزين"
                }
                .onFailure { err -> _toastMessage.value = err.localizedMessage }
        }
    }

    fun adminUpdateApkDownloadUrl(
        rawUrl: String,
        latestVersion: String = "",
        minSupportedVersion: String = "",
        promptEnabled: Boolean = true,
        updateMessage: String = "",
        forceMandatory: Boolean = false
    ) {
        val trimmed = com.example.data.model.AppUpdateUrlComparator.normalizeUrl(rawUrl)
        if (trimmed.isNotEmpty() && !com.example.data.model.AppUpdateUrlComparator.isValidHttpsUrl(trimmed)) {
            _toastMessage.value = "رابط التحميل يجب أن يكون رابط https:// صحيح"
            return
        }
        val cleanVersion = com.example.data.model.AppVersionComparator.normalize(latestVersion)
        val cleanMinVersion = com.example.data.model.AppVersionComparator.normalize(minSupportedVersion)
        viewModelScope.launch {
            walletAdminRepo.updateApkDownloadUrl(
                rawUrl = trimmed,
                latestVersion = cleanVersion,
                minSupportedVersion = cleanMinVersion,
                promptEnabled = promptEnabled,
                updateMessage = updateMessage,
                forceMandatory = forceMandatory
            ).onSuccess {
                val workerUrl = adminSettings.value.resolvedAppUpdateWorkerBaseUrl()
                var workerSyncWarning = false
                if (workerUrl.isNotBlank()) {
                    val syncRes = appVersionRepo.syncWorkerVersionConfig(
                        workerBaseUrl = workerUrl,
                        latestVersion = cleanVersion,
                        minSupportedVersion = cleanMinVersion,
                        downloadUrl = trimmed,
                        forceMandatory = forceMandatory,
                        promptEnabled = promptEnabled,
                        message = updateMessage
                    )
                    if (syncRes.isFailure) {
                        workerSyncWarning = true
                    }
                }
                _toastMessage.value = when {
                    workerSyncWarning -> "تم الحفظ في قاعدة البيانات، تعذرت مزامنة الخادم مؤقتاً"
                    trimmed.isEmpty() -> "تمت استعادة رابط التحديث الافتراضي"
                    else -> "تم حفظ رابط التحديث وإعدادات الرسالة بنجاح ✓"
                }
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "تعذر حفظ إعدادات التحديث"
            }
        }
    }

    fun checkAppVersionViaApi(
        currentDownloadUrl: String,
        installedVersion: String = ""
    ) {
        viewModelScope.launch {
            _isCheckingAppVersion.value = true
            try {
                val workerUrl = adminSettings.value.resolvedAppUpdateWorkerBaseUrl()
                val result = appVersionRepo.checkAppVersionApi(
                    workerBaseUrl = workerUrl,
                    currentDownloadUrl = currentDownloadUrl,
                    currentVersion = installedVersion,
                    fallbackSettings = adminSettings.value
                )
                _appVersionCheckResult.value = result
            } catch (e: Exception) {
                val settings = adminSettings.value
                val cleanUrl = com.example.data.model.AppUpdateUrlComparator.normalizeUrl(currentDownloadUrl)
                    .ifBlank { AdminSettings.DEFAULT_APK_DOWNLOAD_URL }
                val hasAvailable = settings.hasAvailableUpdate(cleanUrl, installedVersion)
                val updateReq = settings.appUpdatePromptEnabled && hasAvailable
                val isMandatory = updateReq && settings.isMandatoryUpdate(installedVersion)
                _appVersionCheckResult.value = AppVersionCheckResponse(
                    ok = true,
                    updateRequired = updateReq,
                    isMandatory = isMandatory,
                    latestVersion = settings.resolvedAppLatestVersion(),
                    minSupportedVersion = settings.resolvedMinSupportedVersion(),
                    currentVersion = com.example.data.model.AppVersionComparator.normalize(installedVersion),
                    currentDownloadUrl = cleanUrl,
                    downloadUrl = settings.resolvedApkDownloadUrl(),
                    message = settings.appUpdateMessage,
                    promptEnabled = settings.appUpdatePromptEnabled,
                    policy = if (isMandatory) "mandatory" else if (updateReq) "optional" else "up_to_date",
                    checkedViaApi = false
                )
            } finally {
                _isCheckingAppVersion.value = false
            }
        }
    }

    fun syncAdminInstalledVersionIfNewer(installedVersion: String) {
        if (!_isAdmin.value || !_adminSettingsLoaded.value) return
        val cleanInstalled = com.example.data.model.AppVersionComparator.normalize(installedVersion)
        if (!com.example.data.model.AppVersionComparator.isValidVersionFormat(cleanInstalled)) return
        if (lastAutoSyncedInstalledVersion == cleanInstalled) return

        val settings = adminSettings.value
        val currentTarget = settings.resolvedLatestVersion()
        val isNewerThanStored = currentTarget.isBlank() ||
            com.example.data.model.AppVersionComparator.compareVersions(cleanInstalled, currentTarget) > 0
        if (!isNewerThanStored) {
            lastAutoSyncedInstalledVersion = cleanInstalled
            return
        }

        lastAutoSyncedInstalledVersion = cleanInstalled
        viewModelScope.launch {
            val workerUrl = settings.resolvedAppUpdateWorkerBaseUrl()
            val preservedUrl = settings.apkDownloadUrl.trim()
            val promptOn = if (currentTarget.isBlank()) settings.appUpdatePromptEnabled else true
            walletAdminRepo.updateApkDownloadUrl(
                rawUrl = preservedUrl,
                latestVersion = cleanInstalled,
                minSupportedVersion = settings.resolvedMinSupportedVersion(),
                promptEnabled = promptOn,
                updateMessage = settings.appUpdateMessage,
                forceMandatory = settings.appUpdateForceMandatory
            ).onSuccess {
                if (workerUrl.isNotBlank()) {
                    appVersionRepo.syncWorkerVersionConfig(
                        workerBaseUrl = workerUrl,
                        latestVersion = cleanInstalled,
                        minSupportedVersion = settings.resolvedMinSupportedVersion(),
                        downloadUrl = preservedUrl,
                        forceMandatory = settings.appUpdateForceMandatory,
                        promptEnabled = promptOn,
                        message = settings.appUpdateMessage
                    )
                }
            }
        }
    }

    fun testAppVersionCheckApi(
        currentDownloadUrl: String,
        installedVersion: String = "",
        onResult: ((AppVersionCheckResponse) -> Unit)? = null
    ) {
        viewModelScope.launch {
            _isCheckingAppVersion.value = true
            try {
                val workerUrl = adminSettings.value.resolvedAppUpdateWorkerBaseUrl()
                val result = appVersionRepo.checkAppVersionApi(
                    workerBaseUrl = workerUrl,
                    currentDownloadUrl = currentDownloadUrl,
                    currentVersion = installedVersion,
                    fallbackSettings = adminSettings.value
                )
                _appVersionCheckResult.value = result
                val source = if (result.checkedViaApi) "السيرفر (API)" else "البيانات المحلية"
                val policyDesc = when (result.policy) {
                    "mandatory" -> "تحديث إجباري بدون تخطي"
                    "optional" -> "تحديث اختياري مع تخطي"
                    else -> if (!result.promptEnabled) "الرسالة متوقفة من الإعدادات" else "الرابط مطابق للنسخة الحالية"
                }
                _toastMessage.value = "استجابة الفحص ($source): $policyDesc"
                onResult?.invoke(result)
            } catch (e: Exception) {
                _toastMessage.value = "فشل الاتصال بنقطة التحقق: ${e.localizedMessage}"
            } finally {
                _isCheckingAppVersion.value = false
            }
        }
    }

    fun toggleInlineReportedVideo(reportId: String, videoId: String) {
        if (_inlineReportedReportId.value == reportId && _inlineReportedVideo.value != null) {
            closeInlineReportedVideo()
            return
        }
        val cleanId = videoId.trim().removePrefix("video:").trim()
        if (cleanId.isEmpty()) return
        val cached = adminVideos.value.firstOrNull { it.id == cleanId }
            ?: (feedVideos.value as? UiState.Success)?.data?.firstOrNull { it.id == cleanId }
        if (cached != null) {
            _inlineReportedReportId.value = reportId
            _inlineReportedVideo.value = cached
            return
        }
        viewModelScope.launch {
            _isLoadingReportedVideo.value = true
            _inlineReportedReportId.value = reportId
            videoRepo.fetchVideoByIdAnyStatus(cleanId)
                .onSuccess { video ->
                    if (video != null) {
                        _inlineReportedVideo.value = video
                    } else {
                        _inlineReportedReportId.value = null
                        _inlineReportedVideo.value = null
                        _toastMessage.value = appContext?.getString(R.string.report_video_not_found)
                            ?: "Reported video no longer exists."
                    }
                }
                .onFailure { err ->
                    _inlineReportedReportId.value = null
                    _inlineReportedVideo.value = null
                    _toastMessage.value = err.localizedMessage ?: "Unable to load reported video"
                }
            _isLoadingReportedVideo.value = false
        }
    }

    fun closeInlineReportedVideo() {
        _inlineReportedReportId.value = null
        _inlineReportedVideo.value = null
    }

    fun openReportedVideoPreview(videoId: String, reportId: String = "") {
        val cleanId = videoId.trim().removePrefix("video:").trim()
        if (cleanId.isEmpty()) {
            val missingMsg = appContext?.getString(R.string.report_video_not_found)
                ?: "Reported video no longer exists."
            _toastMessage.value = missingMsg
            _reportedVideoPreviewState.value = ReportedVideoPreviewUiState.Error(
                videoId = cleanId,
                reportId = reportId,
                message = missingMsg
            )
            return
        }

        val cached = adminVideos.value.firstOrNull { it.id == cleanId }
            ?: (rawFeedVideos.value as? UiState.Success)?.data?.firstOrNull { it.id == cleanId }
            ?: bookmarkedVideos.value.firstOrNull { it.id == cleanId }

        if (cached != null && cached.videoUrl.isNotBlank()) {
            _inspectingReportedVideo.value = cached
            _reportedVideoPreviewState.value = ReportedVideoPreviewUiState.Ready(cached, reportId)
            return
        }

        _reportedVideoPreviewState.value = ReportedVideoPreviewUiState.Loading(cleanId, reportId)
        viewModelScope.launch {
            _isLoadingReportedVideo.value = true
            videoRepo.fetchVideoByIdAnyStatus(cleanId)
                .onSuccess { video ->
                    if (video != null) {
                        _inspectingReportedVideo.value = video
                        _reportedVideoPreviewState.value = ReportedVideoPreviewUiState.Ready(video, reportId)
                    } else if (cached != null) {
                        _inspectingReportedVideo.value = cached
                        _reportedVideoPreviewState.value = ReportedVideoPreviewUiState.Ready(cached, reportId)
                    } else {
                        val notFoundMsg = appContext?.getString(R.string.report_video_not_found)
                            ?: "Reported video no longer exists."
                        _toastMessage.value = notFoundMsg
                        _reportedVideoPreviewState.value = ReportedVideoPreviewUiState.Error(cleanId, reportId, notFoundMsg)
                    }
                }
                .onFailure { err ->
                    if (cached != null) {
                        _inspectingReportedVideo.value = cached
                        _reportedVideoPreviewState.value = ReportedVideoPreviewUiState.Ready(cached, reportId)
                    } else {
                        val errMsg = err.localizedMessage ?: "Unable to load reported video"
                        _toastMessage.value = errMsg
                        _reportedVideoPreviewState.value = ReportedVideoPreviewUiState.Error(cleanId, reportId, errMsg)
                    }
                }
            _isLoadingReportedVideo.value = false
        }
    }

    fun closeReportedVideoPreview() {
        _inspectingReportedVideo.value = null
        _reportedVideoPreviewState.value = ReportedVideoPreviewUiState.Hidden
    }

    fun observeSupportMessages(ticketId: String): Flow<List<SupportMessage>> =
        supportRepo?.observeTicketMessages(ticketId) ?: flowOf(emptyList())

    fun clearSupportAiError() {
        _supportAiError.value = null
    }

    fun createSupportTicket(
        subject: String,
        message: String,
        onCreated: (String) -> Unit
    ) {
        val repo = supportRepo ?: return
        viewModelScope.launch {
            _isSupportBusy.value = true
            _supportAiError.value = null
            val settings = adminSettings.value
            repo.createTicketAndReply(
                senderProfile = currentUserProfile.value,
                subject = subject,
                initialMessage = message,
                aiAutoReplyEnabled = settings.supportAiAutoReplyEnabled,
                welcomeContext = settings.supportWelcomeMessage
            ).onSuccess { outcome ->
                if (!outcome.aiError.isNullOrBlank()) {
                    _supportAiError.value = outcome.aiError
                }
                onCreated(outcome.ticketId)
            }.onFailure { err ->
                _supportAiError.value = err.localizedMessage
                _toastMessage.value = err.localizedMessage ?: "Unable to send inquiry"
            }
            _isSupportBusy.value = false
        }
    }

    fun sendSupportMessage(ticketId: String, message: String) {
        val repo = supportRepo ?: return
        viewModelScope.launch {
            _isSupportBusy.value = true
            _supportAiError.value = null
            val settings = adminSettings.value
            repo.sendUserMessageAndMaybeAiReply(
                ticketId = ticketId,
                senderProfile = currentUserProfile.value,
                text = message,
                aiAutoReplyEnabled = settings.supportAiAutoReplyEnabled,
                welcomeContext = settings.supportWelcomeMessage
            ).onSuccess { outcome ->
                if (!outcome.aiError.isNullOrBlank()) {
                    _supportAiError.value = outcome.aiError
                }
            }.onFailure { err ->
                _supportAiError.value = err.localizedMessage
                _toastMessage.value = err.localizedMessage ?: "Unable to send message"
            }
            _isSupportBusy.value = false
        }
    }

    fun retrySupportAiReply(ticketId: String) {
        val repo = supportRepo ?: return
        viewModelScope.launch {
            _isSupportBusy.value = true
            _supportAiError.value = null
            val settings = adminSettings.value
            repo.retryAiReplyForTicket(
                ticketId = ticketId,
                welcomeContext = settings.supportWelcomeMessage
            ).onSuccess { outcome ->
                if (!outcome.aiError.isNullOrBlank()) {
                    _supportAiError.value = outcome.aiError
                }
            }.onFailure { err ->
                _supportAiError.value = err.localizedMessage
            }
            _isSupportBusy.value = false
        }
    }

    fun testSupportAiConnection(sampleQuestion: String) {
        val repo = supportRepo ?: return
        viewModelScope.launch {
            _supportAiTestState.value = UiState.Loading
            repo.testLibraryMatch(sampleQuestion)
                .onSuccess { reply ->
                    _supportAiTestState.value = UiState.Success(reply)
                }
                .onFailure { err ->
                    _supportAiTestState.value = UiState.Error(
                        err.localizedMessage ?: "تعذر اختبار مطابقة مكتبة الردود."
                    )
                }
        }
    }

    fun clearSupportAiTestState() {
        _supportAiTestState.value = null
    }

    fun upsertSupportFaq(
        faqId: String,
        category: String,
        questionAr: String,
        questionEn: String,
        answerAr: String,
        answerEn: String,
        keywordsCsv: String,
        isActive: Boolean,
        sortOrder: Long,
        onDone: () -> Unit = {}
    ) {
        val repo = supportRepo ?: return
        val keywords = keywordsCsv
            .split(',', '،', '\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        viewModelScope.launch {
            _isSupportBusy.value = true
            try {
                repo.upsertFaq(
                    faqId = faqId,
                    category = category,
                    questionAr = questionAr,
                    questionEn = questionEn,
                    answerAr = answerAr,
                    answerEn = answerEn,
                    keywords = keywords,
                    isActive = isActive,
                    sortOrder = sortOrder
                ).onSuccess {
                    _toastMessage.value = appContext?.getString(R.string.admin_faq_saved_toast)
                        ?: "تم حفظ السؤال والإجابة في المكتبة ✓"
                    onDone()
                }.onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "تعذر حفظ السؤال"
                }
            } finally {
                _isSupportBusy.value = false
            }
        }
    }

    fun deleteSupportFaq(faqId: String) {
        val repo = supportRepo ?: return
        viewModelScope.launch {
            repo.deleteFaq(faqId)
                .onSuccess {
                    _toastMessage.value = appContext?.getString(R.string.admin_faq_deleted_toast)
                        ?: "تم حذف السؤال من المكتبة"
                }
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "تعذر حذف السؤال"
                }
        }
    }

    fun seedDefaultSupportFaqs() {
        val repo = supportRepo ?: return
        viewModelScope.launch {
            _isSupportBusy.value = true
            try {
                repo.seedDefaultFaqs()
                    .onSuccess { count ->
                        _toastMessage.value = appContext?.getString(R.string.admin_faq_seeded_toast, count)
                            ?: "تمت مزامنة الردود الافتراضية ($count)"
                    }
                    .onFailure { err ->
                        _toastMessage.value = err.localizedMessage ?: "تعذر استعادة الردود الافتراضية"
                    }
            } finally {
                _isSupportBusy.value = false
            }
        }
    }

    fun savePrivateSupportWhatsapp(rawTarget: String, onDone: () -> Unit = {}) {
        val repo = supportRepo ?: return
        viewModelScope.launch {
            _isSupportBusy.value = true
            try {
                repo.savePrivateWhatsappConfig(rawTarget)
                    .onSuccess { (maskedLabel, obfuscatedToken) ->
                        val workerBase = adminSettings.value.resolvedPaymentWorkerBaseUrl()
                        var syncedWorker = false
                        if (workerBase.startsWith("https://") && paymentGatewayRepo != null) {
                            paymentGatewayRepo.adminSaveSupportWhatsapp(workerBase, rawTarget)
                                .onSuccess { res -> syncedWorker = res.configured }
                        }
                        val current = adminSettings.value
                        walletAdminRepo.saveSupportSettings(
                            supportEnabled = current.supportEnabled,
                            supportAiAutoReplyEnabled = current.supportAiAutoReplyEnabled,
                            supportWelcomeMessage = current.supportWelcomeMessage,
                            whatsappHandoffEnabled = current.whatsappHandoffEnabled,
                            whatsappMaskLabel = maskedLabel,
                            whatsappProtectedRouteToken = if (syncedWorker) "" else obfuscatedToken,
                            whatsappWorkerConfigured = syncedWorker
                        )
                        _toastMessage.value = appContext?.getString(R.string.admin_whatsapp_saved_toast)
                            ?: "تم حفظ مسار واتساب المحمي بأمان ✓"
                        onDone()
                    }
                    .onFailure { err ->
                        _toastMessage.value = err.localizedMessage ?: "تعذر حفظ بيانات واتساب"
                    }
            } finally {
                _isSupportBusy.value = false
            }
        }
    }

    fun openSmartWhatsappSupport(context: Context, ticket: SupportTicket?) {
        val settings = adminSettings.value
        val username = currentUserProfile.value?.username.orEmpty().ifBlank { "user_${currentUserId.take(6)}" }
        val url = WhatsappPrivacyHelper.buildProtectedHandoffUrl(
            settings = settings,
            ticketId = ticket?.id.orEmpty(),
            username = username,
            topic = ticket?.subject.orEmpty().ifBlank { ticket?.lastMessage.orEmpty() }
        )
        if (url.isNullOrBlank()) {
            _toastMessage.value = appContext?.getString(R.string.support_whatsapp_not_configured)
                ?: "لم تقم الإدارة بتفعيل مسار واتساب للدعم بعد."
            return
        }
        EarnLogic.openExternalUrl(context, url)
    }

    fun moderatorJoinAndReplySupport(ticketId: String, replyText: String) {
        val repo = supportRepo ?: return
        viewModelScope.launch {
            _isSupportBusy.value = true
            repo.moderatorJoinAndReply(
                ticketId = ticketId,
                moderatorProfile = currentUserProfile.value,
                replyText = replyText
            ).onSuccess {
                _toastMessage.value = appContext?.getString(R.string.support_mod_joined_toast)
                    ?: "تم الانضمام للتذكرة والرد كمُشرف وإيقاف الرد التلقائي"
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "تعذر إرسال رد المشرف"
            }
            _isSupportBusy.value = false
        }
    }

    fun resolveSupportTicket(ticketId: String) {
        val repo = supportRepo ?: return
        viewModelScope.launch {
            repo.resolveTicket(ticketId)
                .onSuccess {
                    _toastMessage.value = appContext?.getString(R.string.support_resolved_toast)
                        ?: "تم إغلاق التذكرة"
                }
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage
                }
        }
    }

    fun adminSaveSupportSettings(
        supportEnabled: Boolean,
        aiAutoReplyEnabled: Boolean,
        welcomeMessage: String,
        whatsappHandoffEnabled: Boolean = adminSettings.value.whatsappHandoffEnabled
    ) {
        viewModelScope.launch {
            walletAdminRepo.saveSupportSettings(
                supportEnabled = supportEnabled,
                supportAiAutoReplyEnabled = aiAutoReplyEnabled,
                supportWelcomeMessage = welcomeMessage,
                whatsappHandoffEnabled = whatsappHandoffEnabled
            ).onSuccess {
                _toastMessage.value = appContext?.getString(R.string.support_settings_saved_toast)
                    ?: "تم حفظ إعدادات الدعم الفني ومكتبة الردود"
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage
            }
        }
    }

    fun adminSaveAdSettings(
        adsEnabled: Boolean,
        interstitialAdPricePoints: Long,
        bannerAdPricePoints: Long,
        bannerImpressionCostPoints: Long,
        interstitialImpressionCostPoints: Long,
        interstitialCooldownSec: Long,
        interstitialMaxPerDayPerUser: Long = 5L,
        interstitialMinVideosGap: Long = 3L,
        interstitialMaxVideosGap: Long = 6L
    ) {
        viewModelScope.launch {
            walletAdminRepo.saveAdSettings(
                adsEnabled = adsEnabled,
                interstitialAdPricePoints = interstitialAdPricePoints,
                bannerAdPricePoints = bannerAdPricePoints,
                bannerImpressionCostPoints = bannerImpressionCostPoints,
                interstitialImpressionCostPoints = interstitialImpressionCostPoints,
                interstitialCooldownSec = interstitialCooldownSec,
                interstitialMaxPerDayPerUser = interstitialMaxPerDayPerUser,
                interstitialMinVideosGap = interstitialMinVideosGap,
                interstitialMaxVideosGap = interstitialMaxVideosGap
            ).onSuccess {
                targetSwipeGap = 0
                _toastMessage.value = appContext?.getString(R.string.ad_settings_saved_toast)
                    ?: "تم حفظ أسعار وإعدادات الإعلانات"
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage
            }
        }
    }

    fun clearAdUploadState() {
        _adUploadState.value = null
    }

    private suspend fun resolveAdMediaUrlForSave(
        context: Context,
        mediaType: String,
        videoUri: Uri?,
        imageUri: Uri?,
        existingMediaUrl: String,
        templateId: String
    ): String? {
        return when (mediaType) {
            "video" -> {
                if (videoUri != null) {
                    _adUploadState.value = UploadStatus.Progress(2)
                    val compressed = VyoraVideoCompressor.compressForUpload(
                        context = context,
                        inputUri = videoUri,
                        onProgress = { cmpPct ->
                            _adUploadState.value = UploadStatus.Progress((2 + cmpPct * 0.22).toInt().coerceIn(2, 24))
                        }
                    ).getOrNull()
                    val uploadUri = compressed?.outputUri ?: videoUri
                    val tempCompressed = compressed?.tempFile
                    var uploadedUrl = ""
                    try {
                        storageRepo.uploadVideoWithThumbnail(
                            context = context,
                            userId = currentUserId,
                            videoUri = uploadUri
                        ).collect { status ->
                            when (status) {
                                is UploadStatus.Progress -> {
                                    val scaled = (24 + (status.percent * 0.76).toInt()).coerceIn(24, 99)
                                    _adUploadState.value = UploadStatus.Progress(scaled)
                                }
                                is UploadStatus.Completed -> {
                                    _adUploadState.value = status
                                    uploadedUrl = status.downloadUrl
                                }
                                is UploadStatus.Failed -> {
                                    _adUploadState.value = status
                                    _toastMessage.value = status.message
                                }
                            }
                        }
                    } finally {
                        runCatching { tempCompressed?.delete() }
                    }
                    uploadedUrl.takeIf { it.isNotBlank() }
                } else {
                    existingMediaUrl.takeIf { it.startsWith("https://") }
                        ?: run {
                            _toastMessage.value = appContext?.getString(R.string.ad_pick_video_error)
                                ?: "يرجى اختيار فيديو للإعلان أولاً."
                            null
                        }
                }
            }
            "image" -> {
                if (imageUri != null) {
                    storageRepo.uploadImage(
                        userId = currentUserId,
                        folder = "ads",
                        uri = imageUri
                    ).onFailure { err ->
                        _toastMessage.value = err.localizedMessage ?: "تعذر رفع صورة الإعلان"
                    }.getOrNull()?.takeIf { it.startsWith("https://") }
                } else {
                    existingMediaUrl.takeIf { it.startsWith("https://") }
                        ?: run {
                            _toastMessage.value = appContext?.getString(R.string.ad_pick_image_error)
                                ?: "يرجى اختيار صورة للإعلان أولاً."
                            null
                        }
                }
            }
            else -> "template://$templateId"
        }
    }

    fun publishUserAd(
        context: Context,
        title: String,
        details: String,
        adType: String,
        mediaType: String,
        videoUri: Uri?,
        imageUri: Uri?,
        templateId: String,
        ctaUrl: String,
        budgetMode: String,
        durationDays: Long,
        allocatedBudgetPoints: Long,
        onSuccess: () -> Unit,
        onInsufficientBalance: () -> Unit
    ) {
        viewModelScope.launch {
            val settings = adminSettings.value
            val basePrice = if (adType == "interstitial") {
                settings.interstitialAdPricePoints.coerceIn(1L, 100_000L)
            } else {
                settings.bannerAdPricePoints.coerceIn(1L, 100_000L)
            }
            val cpi = if (adType == "interstitial") {
                settings.interstitialImpressionCostPoints.coerceIn(1L, 1000L)
            } else {
                settings.bannerImpressionCostPoints.coerceIn(1L, 1000L)
            }
            val safeBudgetMode = if (budgetMode == "until_balance_depleted") "until_balance_depleted" else "fixed_duration"
            val safeDays = durationDays.coerceIn(1L, 365L)
            val safeCost = if (safeBudgetMode == "until_balance_depleted") {
                allocatedBudgetPoints.coerceIn(cpi, 1_000_000L)
            } else {
                (basePrice * safeDays).coerceIn(1L, 1_000_000L)
            }
            val currentPoints = (wallet.value?.points ?: 0L).coerceAtLeast(0L)
            if (currentPoints < safeCost) {
                _toastMessage.value = appContext?.getString(
                    R.string.ad_insufficient_balance_toast,
                    safeCost.toInt(),
                    currentPoints.toInt()
                ) ?: "رصيد المحفظة لا يكفي، سيتم تحويلك لشحن المحفظة"
                onInsufficientBalance()
                return@launch
            }

            _isPublishingAd.value = true
            try {
                val resolvedMediaUrl = resolveAdMediaUrlForSave(
                    context = context,
                    mediaType = mediaType,
                    videoUri = videoUri,
                    imageUri = imageUri,
                    existingMediaUrl = "",
                    templateId = templateId
                ) ?: return@launch

                val username = currentUserProfile.value?.username.orEmpty()
                walletAdminRepo.createAdCampaignWithWalletDebit(
                    username = username,
                    title = title,
                    details = details,
                    mediaType = mediaType,
                    mediaUrl = resolvedMediaUrl,
                    templateId = templateId,
                    adType = adType,
                    ctaUrl = ctaUrl,
                    budgetMode = safeBudgetMode,
                    durationDays = safeDays,
                    costPerImpression = cpi,
                    pointsCost = safeCost,
                    pointValueUsd = settings.pointValueUsd
                ).onSuccess {
                    _adUploadState.value = null
                    _toastMessage.value = appContext?.getString(R.string.ad_published_toast, safeCost.toInt())
                        ?: "تم خصم $safeCost نقطة ونشر إعلانك بنجاح!"
                    refreshAccountingSync()
                    onSuccess()
                }.onFailure { err ->
                    if (videoUri != null || imageUri != null) {
                        smartStorageRepo?.purgeMediaUrlsImmediately(
                            urls = listOf(resolvedMediaUrl),
                            ownerUid = currentUserId,
                            isAdminActor = _isAdmin.value
                        )
                    }
                    if (err is InsufficientWalletBalanceException) {
                        _toastMessage.value = appContext?.getString(
                            R.string.ad_insufficient_balance_toast,
                            err.requiredPoints.toInt(),
                            err.availablePoints.toInt()
                        ) ?: "رصيد المحفظة غير كافٍ"
                        onInsufficientBalance()
                    } else {
                        _toastMessage.value = err.localizedMessage ?: "تعذر نشر الإعلان"
                    }
                }
            } finally {
                _isPublishingAd.value = false
            }
        }
    }

    fun editUserAd(
        context: Context,
        ad: AdCampaign,
        title: String,
        details: String,
        adType: String,
        mediaType: String,
        videoUri: Uri?,
        imageUri: Uri?,
        existingMediaUrl: String,
        templateId: String,
        ctaUrl: String,
        budgetMode: String,
        durationDays: Long,
        status: String,
        onSuccess: () -> Unit
    ) {
        if (ad.status == "rejected") return
        viewModelScope.launch {
            _isPublishingAd.value = true
            try {
                val resolvedMediaUrl = resolveAdMediaUrlForSave(
                    context = context,
                    mediaType = mediaType,
                    videoUri = videoUri,
                    imageUri = imageUri,
                    existingMediaUrl = existingMediaUrl,
                    templateId = templateId
                ) ?: return@launch

                val safeDays = if (budgetMode == "fixed_duration") durationDays.coerceIn(1L, 365L) else 0L
                val updatedExpiresAt = if (budgetMode == "fixed_duration") {
                    if (ad.budgetMode != "fixed_duration" || safeDays != ad.durationDays || ad.expiresAtMs <= 0L) {
                        System.currentTimeMillis() + safeDays * 86_400_000L
                    } else {
                        ad.expiresAtMs
                    }
                } else 0L

                walletAdminRepo.updateUserAdCampaign(
                    adId = ad.id,
                    title = title,
                    details = details,
                    mediaType = mediaType,
                    mediaUrl = resolvedMediaUrl,
                    templateId = templateId,
                    adType = adType,
                    ctaUrl = ctaUrl,
                    budgetMode = budgetMode,
                    durationDays = safeDays,
                    expiresAtMs = updatedExpiresAt,
                    status = status
                ).onSuccess {
                    if (existingMediaUrl.isNotBlank() && existingMediaUrl != resolvedMediaUrl) {
                        smartStorageRepo?.purgeMediaUrlsImmediately(
                            urls = listOf(existingMediaUrl),
                            ownerUid = ad.userId.ifBlank { currentUserId },
                            isAdminActor = _isAdmin.value
                        )
                    }
                    _adUploadState.value = null
                    _toastMessage.value = appContext?.getString(R.string.ad_updated_toast)
                        ?: "تم تعديل الإعلان بنجاح"
                    onSuccess()
                }.onFailure { err ->
                    if ((videoUri != null || imageUri != null) && resolvedMediaUrl != existingMediaUrl) {
                        smartStorageRepo?.purgeMediaUrlsImmediately(
                            urls = listOf(resolvedMediaUrl),
                            ownerUid = currentUserId,
                            isAdminActor = _isAdmin.value
                        )
                    }
                    _toastMessage.value = err.localizedMessage ?: "تعذر تعديل الإعلان"
                }
            } finally {
                _isPublishingAd.value = false
            }
        }
    }

    fun topUpUserAdBudget(
        ad: AdCampaign,
        additionalPoints: Long,
        onSuccess: () -> Unit = {},
        onInsufficientBalance: () -> Unit
    ) {
        viewModelScope.launch {
            val safeAdd = additionalPoints.coerceIn(1L, 500_000L)
            val currentPoints = (wallet.value?.points ?: 0L).coerceAtLeast(0L)
            if (currentPoints < safeAdd) {
                _toastMessage.value = appContext?.getString(
                    R.string.ad_insufficient_balance_toast,
                    safeAdd.toInt(),
                    currentPoints.toInt()
                ) ?: "رصيد المحفظة لا يكفي"
                onInsufficientBalance()
                return@launch
            }
            walletAdminRepo.topUpAdBudgetFromWallet(
                adId = ad.id,
                additionalPoints = safeAdd,
                pointValueUsd = adminSettings.value.pointValueUsd
            ).onSuccess {
                _toastMessage.value = appContext?.getString(R.string.ad_refilled_toast, safeAdd.toInt())
                    ?: "تمت إضافة +$safeAdd نقطة إلى رصيد الإعلان!"
                refreshAccountingSync()
                onSuccess()
            }.onFailure { err ->
                if (err is InsufficientWalletBalanceException) {
                    onInsufficientBalance()
                } else {
                    _toastMessage.value = err.localizedMessage
                }
            }
        }
    }

    fun deleteAdCampaign(adId: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            walletAdminRepo.deleteAdCampaignAndSnapshot(adId)
                .onSuccess { ad ->
                    if (ad != null && ad.mediaType != "template_image") {
                        smartStorageRepo?.purgeMediaUrlsImmediately(
                            urls = listOf(ad.mediaUrl),
                            ownerUid = ad.userId.ifBlank { currentUserId },
                            isAdminActor = _isAdmin.value
                        )
                    }
                    _toastMessage.value = appContext?.getString(R.string.ad_deleted_toast)
                        ?: "تم حذف الإعلان بنجاح"
                    onSuccess()
                }
                .onFailure { _toastMessage.value = it.localizedMessage }
        }
    }

    fun adminCreateAd(
        context: Context,
        title: String,
        details: String,
        adType: String,
        mediaType: String,
        videoUri: Uri?,
        imageUri: Uri?,
        templateId: String,
        ctaUrl: String,
        budgetMode: String,
        durationDays: Long,
        pointsRemaining: Long,
        costPerImpression: Long,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _isPublishingAd.value = true
            try {
                val resolvedMediaUrl = resolveAdMediaUrlForSave(
                    context = context,
                    mediaType = mediaType,
                    videoUri = videoUri,
                    imageUri = imageUri,
                    existingMediaUrl = "",
                    templateId = templateId
                ) ?: return@launch

                val username = currentUserProfile.value?.username.orEmpty().ifBlank { "vyora_admin" }
                walletAdminRepo.adminCreateAdCampaign(
                    username = username,
                    title = title,
                    details = details,
                    mediaType = mediaType,
                    mediaUrl = resolvedMediaUrl,
                    templateId = templateId,
                    adType = adType,
                    ctaUrl = ctaUrl,
                    budgetMode = budgetMode,
                    durationDays = durationDays,
                    pointsRemaining = pointsRemaining,
                    costPerImpression = costPerImpression,
                    pointValueUsd = adminSettings.value.pointValueUsd
                ).onSuccess {
                    _adUploadState.value = null
                    _toastMessage.value = appContext?.getString(R.string.ad_admin_created_toast)
                        ?: "تم إنشاء وتفعيل الإعلان من الإدارة!"
                    onSuccess()
                }.onFailure { err ->
                    if (videoUri != null || imageUri != null) {
                        smartStorageRepo?.purgeMediaUrlsImmediately(
                            urls = listOf(resolvedMediaUrl),
                            ownerUid = currentUserId,
                            isAdminActor = true
                        )
                    }
                    _toastMessage.value = err.localizedMessage ?: "تعذر إنشاء الإعلان"
                }
            } finally {
                _isPublishingAd.value = false
            }
        }
    }

    fun adminEditAdFull(
        context: Context,
        ad: AdCampaign,
        title: String,
        details: String,
        adType: String,
        mediaType: String,
        videoUri: Uri?,
        imageUri: Uri?,
        existingMediaUrl: String,
        templateId: String,
        ctaUrl: String,
        budgetMode: String,
        durationDays: Long,
        pointsRemaining: Long,
        costPerImpression: Long,
        status: String,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _isPublishingAd.value = true
            try {
                val resolvedMediaUrl = resolveAdMediaUrlForSave(
                    context = context,
                    mediaType = mediaType,
                    videoUri = videoUri,
                    imageUri = imageUri,
                    existingMediaUrl = existingMediaUrl,
                    templateId = templateId
                ) ?: return@launch

                val safeDays = if (budgetMode == "fixed_duration") durationDays.coerceIn(1L, 365L) else 0L
                val updatedExpiresAt = if (budgetMode == "fixed_duration") {
                    if (ad.budgetMode != "fixed_duration" || safeDays != ad.durationDays || ad.expiresAtMs <= 0L) {
                        System.currentTimeMillis() + safeDays * 86_400_000L
                    } else ad.expiresAtMs
                } else 0L

                walletAdminRepo.adminUpdateAdCampaignFull(
                    adId = ad.id,
                    title = title,
                    details = details,
                    mediaType = mediaType,
                    mediaUrl = resolvedMediaUrl,
                    templateId = templateId,
                    adType = adType,
                    ctaUrl = ctaUrl,
                    budgetMode = budgetMode,
                    durationDays = safeDays,
                    expiresAtMs = updatedExpiresAt,
                    pointsRemaining = pointsRemaining,
                    costPerImpression = costPerImpression,
                    pointsCost = maxOf(ad.pointsCost, pointsRemaining),
                    status = status,
                    pointValueUsd = adminSettings.value.pointValueUsd
                ).onSuccess {
                    if (existingMediaUrl.isNotBlank() && existingMediaUrl != resolvedMediaUrl) {
                        smartStorageRepo?.purgeMediaUrlsImmediately(
                            urls = listOf(existingMediaUrl),
                            ownerUid = ad.userId.ifBlank { currentUserId },
                            isAdminActor = true
                        )
                    }
                    _adUploadState.value = null
                    _toastMessage.value = appContext?.getString(R.string.ad_updated_toast)
                        ?: "تم تعديل الإعلان بنجاح"
                    onSuccess()
                }.onFailure { err ->
                    if ((videoUri != null || imageUri != null) && resolvedMediaUrl != existingMediaUrl) {
                        smartStorageRepo?.purgeMediaUrlsImmediately(
                            urls = listOf(resolvedMediaUrl),
                            ownerUid = currentUserId,
                            isAdminActor = true
                        )
                    }
                    _toastMessage.value = err.localizedMessage ?: "تعذر حفظ التعديلات"
                }
            } finally {
                _isPublishingAd.value = false
            }
        }
    }

    fun toggleMyAdStatus(ad: AdCampaign) {
        if (ad.status == "rejected") return
        val next = if (ad.status == "active") "paused" else "active"
        viewModelScope.launch {
            walletAdminRepo.updateAdStatus(ad.id, next)
                .onFailure { _toastMessage.value = it.localizedMessage }
        }
    }

    fun adminUpdateAdStatus(adId: String, nextStatus: String) {
        viewModelScope.launch {
            walletAdminRepo.updateAdStatus(adId, nextStatus)
                .onSuccess {
                    _toastMessage.value = appContext?.getString(R.string.ad_status_updated_toast)
                        ?: "تم تحديث حالة الإعلان"
                }
                .onFailure { _toastMessage.value = it.localizedMessage }
        }
    }

    fun recordAdImpression(adId: String) {
        if (adId.isBlank()) return
        val now = System.currentTimeMillis()
        val lastAt = recordedAdImpressionsAtMs[adId] ?: 0L
        if (now - lastAt < 15_000L) return
        recordedAdImpressionsAtMs[adId] = now
        viewModelScope.launch {
            walletAdminRepo.recordAdMetric(adId, isClick = false)
        }
    }

    fun recordAdClick(adId: String) {
        if (adId.isBlank()) return
        viewModelScope.launch {
            walletAdminRepo.recordAdMetric(adId, isClick = true)
        }
    }

    fun onFeedVideoSwiped() {
        if (_activeInterstitialAd.value != null || _pendingAdMobInterstitial.value || _isAdMobInterstitialActive.value) return
        val cfg = adminSettings.value
        if (!cfg.adsEnabled) return

        swipesSinceLastAd += 1
        if (targetSwipeGap <= 0) {
            targetSwipeGap = AdFrequencyScheduler.pickRandomGap(
                minGap = cfg.interstitialMinVideosGap,
                maxGap = cfg.interstitialMaxVideosGap
            )
        }

        viewModelScope.launch {
            if (_activeInterstitialAd.value != null || _pendingAdMobInterstitial.value || _isAdMobInterstitialActive.value) return@launch
            val prefs = runCatching { prefsRepo?.preferencesFlow?.first() }.getOrNull()
            val todayDate = EarnLogic.cairoToday().toString()
            val todayCount = if (prefs?.adImpressionsDate == todayDate) prefs.adImpressionsTodayCount else 0
            val lastShownAt = maxOf(sessionLastAdAtMs, prefs?.lastInterstitialShownAtMs ?: 0L)
            val nowMs = System.currentTimeMillis()

            val shouldShow = AdFrequencyScheduler.shouldShowInterstitial(
                adsEnabled = cfg.adsEnabled,
                lastShownAtMs = lastShownAt,
                cooldownSec = cfg.interstitialCooldownSec,
                todayShownCount = todayCount,
                maxPerDayPerUser = cfg.interstitialMaxPerDayPerUser,
                swipesSinceLastAd = swipesSinceLastAd,
                targetSwipeGap = targetSwipeGap,
                nowMs = nowMs
            )
            if (!shouldShow) return@launch

            val pickedPair = AdFrequencyScheduler.pickRandomInterstitialAd(
                ads = activeAds.value,
                shownIdsInCycle = interstitialShownCycleIds,
                nowMs = nowMs
            )

            swipesSinceLastAd = 0
            targetSwipeGap = AdFrequencyScheduler.pickRandomGap(
                minGap = cfg.interstitialMinVideosGap,
                maxGap = cfg.interstitialMaxVideosGap
            )

            if (pickedPair == null || preferAdMobNext) {
                preferAdMobNext = false
                _pendingAdMobInterstitial.value = true
                return@launch
            }

            preferAdMobNext = true
            val (pickedAd, nextCycleIds) = pickedPair
            interstitialShownCycleIds = nextCycleIds
            sessionLastAdAtMs = nowMs
            _activeInterstitialAd.value = pickedAd
            prefsRepo?.recordInterstitialImpression(todayDate, nowMs)
        }
    }

    fun setAdMobInterstitialShowing(showing: Boolean) {
        _isAdMobInterstitialActive.value = showing
        if (showing) {
            _pendingAdMobInterstitial.value = false
            val nowMs = System.currentTimeMillis()
            val todayDate = EarnLogic.cairoToday().toString()
            sessionLastAdAtMs = nowMs
            viewModelScope.launch {
                prefsRepo?.recordInterstitialImpression(todayDate, nowMs)
            }
        }
    }

    fun onAdMobInterstitialFinished(wasShown: Boolean, allowSponsoredFallback: Boolean = true) {
        _pendingAdMobInterstitial.value = false
        _isAdMobInterstitialActive.value = false
        if (!wasShown && allowSponsoredFallback) {
            val nowMs = System.currentTimeMillis()
            val pickedPair = AdFrequencyScheduler.pickRandomInterstitialAd(
                ads = activeAds.value,
                shownIdsInCycle = interstitialShownCycleIds,
                nowMs = nowMs
            )
            if (pickedPair != null) {
                val (pickedAd, nextCycleIds) = pickedPair
                interstitialShownCycleIds = nextCycleIds
                sessionLastAdAtMs = nowMs
                _activeInterstitialAd.value = pickedAd
                val todayDate = EarnLogic.cairoToday().toString()
                viewModelScope.launch {
                    prefsRepo?.recordInterstitialImpression(todayDate, nowMs)
                }
            }
        }
    }

    fun dismissInterstitialAd() {
        _activeInterstitialAd.value = null
    }

    // --- Agencies System Actions ---

    fun clearLookedUpAgency() {
        _lookedUpAgency.value = null
    }

    fun lookupAgencyByCode(rawCode: String) {
        val repo = agencyRepo ?: return
        viewModelScope.launch {
            _isAgencyBusy.value = true
            repo.lookupAgencyByCode(rawCode)
                .onSuccess { agency ->
                    _lookedUpAgency.value = agency
                    if (agency == null) {
                        _toastMessage.value = "لم يتم العثور على وكالة بهذا الكود"
                    }
                }
                .onFailure { err ->
                    _lookedUpAgency.value = null
                    _toastMessage.value = if (err.message == "INVALID_CODE") {
                        "أدخل كود وكالة صحيح (4 أحرف على الأقل)"
                    } else {
                        err.localizedMessage ?: "تعذر التحقق من الكود"
                    }
                }
            _isAgencyBusy.value = false
        }
    }

    fun submitAgencyJoinRequest(rawCode: String, note: String, onSubmitted: () -> Unit = {}) {
        val repo = agencyRepo ?: return
        val profile = currentUserProfile.value ?: run {
            _toastMessage.value = "جاري تحميل الملف الشخصي..."
            return
        }
        viewModelScope.launch {
            _isAgencyBusy.value = true
            repo.submitJoinRequest(profile, rawCode, note)
                .onSuccess { req ->
                    _toastMessage.value = "تم إرسال طلب الانضمام إلى ${req.agencyName} وبانتظار موافقة الإدارة"
                    _lookedUpAgency.value = null
                    onSubmitted()
                }
                .onFailure { err ->
                    _toastMessage.value = when (err.message) {
                        "INVALID_CODE" -> "كود الوكالة غير صالح"
                        "AGENCY_NOT_FOUND" -> "كود الوكالة غير موجود"
                        "AGENCY_PAUSED" -> "هذه الوكالة موقوفة حالياً"
                        "ALREADY_IN_AGENCY" -> "حسابك مرتبط بالفعل بوكالة حالية"
                        "REQUEST_ALREADY_PENDING" -> "لديك طلب قيد المراجعة لهذه الوكالة بالفعل"
                        "MANAGER_CANNOT_JOIN_AS_HOST" -> "لا يمكن لمدير الوكالة إرسال طلب كمذيع لنفس وكالته"
                        else -> err.localizedMessage ?: "تعذر إرسال طلب الانضمام"
                    }
                }
            _isAgencyBusy.value = false
        }
    }

    fun submitAgencyPayoutRequest(
        agency: Agency,
        pointsRequested: Long,
        method: String,
        accountDetails: String,
        onSubmitted: () -> Unit = {}
    ) {
        val repo = agencyRepo ?: return
        val pointValueUsd = adminSettings.value.pointValueUsd
        viewModelScope.launch {
            _isAgencyBusy.value = true
            repo.submitPayoutRequest(
                agency = agency,
                pointsRequested = pointsRequested,
                method = method,
                accountDetails = accountDetails,
                pointValueUsd = pointValueUsd
            ).onSuccess {
                _toastMessage.value = "تم إرسال طلب صرف $pointsRequested نقطة للمراجعة من الإدارة"
                onSubmitted()
            }.onFailure { err ->
                _toastMessage.value = when (err.message) {
                    "AGENCY_PAUSED" -> "الوكالة موقوفة حالياً من الإدارة"
                    "INSUFFICIENT_AGENCY_BALANCE" -> "الرصيد المتاح في الوكالة غير كافٍ"
                    "INVALID_AMOUNT" -> "أدخل عدد نقاط صحيحاً"
                    else -> err.localizedMessage ?: "تعذر إرسال طلب الصرف"
                }
            }
            _isAgencyBusy.value = false
        }
    }

    fun adminSaveAgencyBonusSettings(
        bonusEnabled: Boolean,
        minMonthlyHours: Long,
        minActiveHosts: Long,
        minMonthlyGiftPoints: Long,
        defaultBonusPercent: Long,
        defaultFlatBonusPoints: Long
    ) {
        viewModelScope.launch {
            _isAgencyBusy.value = true
            walletAdminRepo.saveAgencyBonusSettings(
                bonusEnabled = bonusEnabled,
                minMonthlyHours = minMonthlyHours,
                minActiveHosts = minActiveHosts,
                minMonthlyGiftPoints = minMonthlyGiftPoints,
                defaultBonusPercent = defaultBonusPercent,
                defaultFlatBonusPoints = defaultFlatBonusPoints
            ).onSuccess {
                _toastMessage.value = "تم حفظ إعدادات المكافآت والأهداف الشهرية للوكالات ✓"
            }.onFailure {
                _toastMessage.value = it.localizedMessage ?: "تعذر حفظ إعدادات المكافآت"
            }
            _isAgencyBusy.value = false
        }
    }

    fun adminCreateOrUpdateAgency(
        existingAgencyId: String?,
        name: String,
        description: String,
        manager: UserProfile,
        commissionPercent: Long,
        useCustomBonusRules: Boolean,
        bonusPercent: Long,
        flatBonusPoints: Long,
        minMonthlyHours: Long,
        minActiveHosts: Long,
        minMonthlyGiftPoints: Long,
        customInviteCode: String? = null,
        onSaved: (Agency) -> Unit = {}
    ) {
        val repo = agencyRepo ?: return
        viewModelScope.launch {
            _isAgencyBusy.value = true
            repo.createOrUpdateAgency(
                existingAgencyId = existingAgencyId,
                name = name,
                description = description,
                manager = manager,
                commissionPercent = commissionPercent,
                useCustomBonusRules = useCustomBonusRules,
                bonusPercent = bonusPercent,
                flatBonusPoints = flatBonusPoints,
                minMonthlyHours = minMonthlyHours,
                minActiveHosts = minActiveHosts,
                minMonthlyGiftPoints = minMonthlyGiftPoints,
                customInviteCode = customInviteCode
            ).onSuccess { saved ->
                _toastMessage.value = if (existingAgencyId.isNullOrBlank()) {
                    "تم إنشاء وكالة ${saved.name} بكود دعوة: ${saved.inviteCode}"
                } else {
                    "تم تحديث بيانات وكالة ${saved.name} ✓"
                }
                onSaved(saved)
            }.onFailure { err ->
                _toastMessage.value = if (err.message == "INVITE_CODE_TAKEN") {
                    "كود الدعوة مستخدم لوكالة أخرى — اختر كوداً مختلفاً"
                } else {
                    err.localizedMessage ?: "تعذر حفظ الوكالة"
                }
            }
            _isAgencyBusy.value = false
        }
    }

    fun adminToggleAgencyStatus(agency: Agency) {
        val repo = agencyRepo ?: return
        viewModelScope.launch {
            repo.toggleAgencyStatus(agency)
                .onSuccess { next ->
                    _toastMessage.value = if (next == Agency.STATUS_ACTIVE) {
                        "تم تفعيل وكالة ${agency.name}"
                    } else {
                        "تم إيقاف وكالة ${agency.name}"
                    }
                }
                .onFailure { _toastMessage.value = it.localizedMessage }
        }
    }

    fun adminRegenerateAgencyCode(agency: Agency) {
        val repo = agencyRepo ?: return
        viewModelScope.launch {
            repo.regenerateInviteCode(agency)
                .onSuccess { newCode ->
                    _toastMessage.value = "تم تحديث كود دعوة الوكالة إلى: $newCode"
                }
                .onFailure { _toastMessage.value = it.localizedMessage }
        }
    }

    fun adminReviewAgencyJoinRequest(request: AgencyJoinRequest, approve: Boolean, reviewNote: String = "") {
        val repo = agencyRepo ?: return
        viewModelScope.launch {
            _isAgencyBusy.value = true
            repo.reviewJoinRequest(request, approve, reviewNote)
                .onSuccess {
                    _toastMessage.value = if (approve) {
                        "تمت الموافقة على انضمام @${request.hostUsername} إلى ${request.agencyName} ✓"
                    } else {
                        "تم رفض طلب انضمام @${request.hostUsername}"
                    }
                }
                .onFailure { err ->
                    _toastMessage.value = if (err.message == "HOST_ALREADY_IN_OTHER_AGENCY") {
                        "المذيع مرتبط بالفعل بوكالة أخرى"
                    } else {
                        err.localizedMessage ?: "تعذر معالجة الطلب"
                    }
                }
            _isAgencyBusy.value = false
        }
    }

    fun adminRemoveAgencyMember(member: AgencyMember) {
        val repo = agencyRepo ?: return
        viewModelScope.launch {
            repo.removeMemberFromAgency(member)
                .onSuccess {
                    _toastMessage.value = "تم فك ارتباط @${member.hostUsername} من الوكالة"
                }
                .onFailure { _toastMessage.value = it.localizedMessage }
        }
    }

    fun adminAwardAgencyMonthlyBonus(
        agency: Agency,
        monthKey: String = AgencyCalculator.currentMonthKey()
    ) {
        val repo = agencyRepo ?: return
        val members = adminAgencyMembers.value.filter { it.agencyId == agency.id }
        val settings = adminSettings.value
        viewModelScope.launch {
            _isAgencyBusy.value = true
            repo.awardMonthlyBonus(agency, members, settings, monthKey)
                .onSuccess { claim ->
                    _toastMessage.value = "تم صرف مكافأة الشهر (${claim.bonusPoints} نقطة) لوكالة ${agency.name} ✓"
                }
                .onFailure { err ->
                    _toastMessage.value = when (err.message) {
                        "BONUS_ALREADY_AWARDED" -> "تم صرف مكافأة هذا الشهر لهذه الوكالة بالفعل"
                        "BONUS_TARGET_NOT_MET" -> "لم تكتمل شروط المكافأة الشهرية بعد"
                        "AGENCY_NOT_ACTIVE" -> "الوكالة غير مفعّلة"
                        else -> err.localizedMessage ?: "تعذر صرف المكافأة"
                    }
                }
            _isAgencyBusy.value = false
        }
    }

    fun adminReviewAgencyPayout(payout: AgencyPayoutRequest, approve: Boolean, reviewNote: String = "") {
        val repo = agencyRepo ?: return
        viewModelScope.launch {
            _isAgencyBusy.value = true
            repo.reviewPayoutRequest(payout, approve, reviewNote)
                .onSuccess {
                    _toastMessage.value = if (approve) {
                        "تم اعتماد وصرف ${payout.pointsRequested} نقطة لوكالة ${payout.agencyName} ✓"
                    } else {
                        "تم رفض طلب الصرف وإعادة ${payout.pointsRequested} نقطة لرصيد الوكالة"
                    }
                    refreshAccountingSync()
                }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "تعذر مراجعة طلب الصرف" }
            _isAgencyBusy.value = false
        }
    }

    // --- VYORA Channels & Holy Quran Radio Actions ---

    fun observeChannel(channelId: String): Flow<VyoraChannel?> {
        if (channelId == QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID) {
            return combine(
                channelRepo?.observeChannel(channelId) ?: flowOf(null),
                adminSettings
            ) { remote, settings ->
                QuranRadioDefaults.buildChannel(settings, remote)
            }
        }
        if (channelId == VyoraNewsDefaults.VYORA_NEWS_CHANNEL_ID) {
            return (channelRepo?.observeChannel(channelId) ?: flowOf(null))
                .map { remote -> VyoraNewsDefaults.buildChannel(remote) }
        }
        return channelRepo?.observeChannel(channelId) ?: flowOf(null)
    }

    fun resolveChannelForLiveStream(streamId: String): VyoraChannel? {
        if (streamId.isBlank()) return null
        return channels.value.firstOrNull { !it.isQuranRadio && it.activeLiveStreamId == streamId }
    }

    private fun resolveChannelSmartOrigin(): String {
        val resourceWorker = runCatching {
            appContext?.getString(R.string.r2_signer_base_url)?.trim().orEmpty()
        }.getOrDefault("")
        return com.example.util.ChannelShareLinkBuilder.resolveChannelOrigin(
            settings = adminSettings.value,
            storagePools = storagePools.value,
            fallbackWorkerUrl = resourceWorker
        )
    }

    fun resolveChannelSmartUrl(channel: VyoraChannel): String {
        val resourceWorker = runCatching {
            appContext?.getString(R.string.r2_signer_base_url)?.trim().orEmpty()
        }.getOrDefault("")
        return com.example.util.ChannelShareLinkBuilder.resolveDirectChannelLink(
            channel = channel,
            settings = adminSettings.value,
            storagePools = storagePools.value,
            fallbackWorkerUrl = resourceWorker
        )
    }

    fun buildShareChannelMessage(channel: VyoraChannel, isArabic: Boolean): String {
        val resourceWorker = runCatching {
            appContext?.getString(R.string.r2_signer_base_url)?.trim().orEmpty()
        }.getOrDefault("")
        return com.example.util.ChannelShareLinkBuilder.buildShareMessage(
            channel = channel,
            settings = adminSettings.value,
            storagePools = storagePools.value,
            fallbackWorkerUrl = resourceWorker,
            isArabic = isArabic
        )
    }

    fun ensureChannelSmartLinkPersisted(channel: VyoraChannel) {
        val repo = channelRepo ?: return
        if (channel.id.isBlank() || channel.isQuranRadio) return
        val expectedSlug = channel.resolvedSmartSlug()
        val expectedUrl = resolveChannelSmartUrl(channel)
        val storedUrl = channel.smartLinkUrl.trim()
        val storedSlug = channel.smartSlug.trim()
        val needsPersist = storedSlug.isBlank() || storedUrl.isBlank() || storedUrl != expectedUrl
        if (!needsPersist) return
        viewModelScope.launch {
            repo.updateChannelSmartLink(
                channelId = channel.id,
                smartSlug = expectedSlug,
                smartLinkUrl = expectedUrl
            )
        }
    }

    fun resolveDeepLinkedChannelId(target: com.example.util.SharedChannelDeepLink): String {
        val cleanId = target.channelId.trim()
        if (cleanId.isNotBlank()) return cleanId
        val cleanSlug = target.slug.trim().lowercase()
        if (cleanSlug.isBlank()) return ""
        if (cleanSlug == "quran-radio") return QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID
        if (cleanSlug == "vyora-news") return VyoraNewsDefaults.VYORA_NEWS_CHANNEL_ID
        return channels.value.firstOrNull { ch ->
            ch.resolvedSmartSlug().equals(cleanSlug, ignoreCase = true) ||
                ch.smartSlug.trim().equals(cleanSlug, ignoreCase = true) ||
                ch.id.trim().equals(cleanSlug, ignoreCase = true)
        }?.id.orEmpty()
    }

    fun adminEnsureVyoraNewsChannel() {
        val tv = channelRepo?.tv ?: return
        viewModelScope.launch {
            tv.ensureVyoraNewsChannelDocument()
        }
    }

    fun observeChannelGifts(channelId: String): Flow<List<ChannelGift>> =
        channelRepo?.observeChannelGifts(channelId) ?: flowOf(emptyList())

    fun setPendingChannelPurchase(draft: PendingChannelPurchaseDraft) {
        _pendingChannelPurchase.value = draft
    }

    fun clearPendingChannelPurchase() {
        _pendingChannelPurchase.value = null
    }

    fun completePendingChannelPurchase(
        onSuccess: (String) -> Unit,
        onInsufficientBalance: (Long) -> Unit
    ) {
        val draft = _pendingChannelPurchase.value ?: return
        val repo = channelRepo ?: return
        val owner = resolveCurrentProfile() ?: run {
            _toastMessage.value = "يرجى تسجيل الدخول أولاً"
            return
        }
        val settings = adminSettings.value
        if (!settings.channelPurchaseEnabled) {
            _toastMessage.value = appContext?.getString(R.string.channels_purchase_disabled)
                ?: "شراء القنوات متوقف حالياً من قِبل الإدارة"
            return
        }
        val currentPoints = (wallet.value?.points ?: 0L).coerceAtLeast(0L)
        if (currentPoints < draft.pricePoints) {
            onInsufficientBalance((draft.pricePoints - currentPoints).coerceAtLeast(1L))
            return
        }
        viewModelScope.launch {
            _isChannelBusy.value = true
            val origin = resolveChannelSmartOrigin()
            val dlUrl = settings.resolvedApkDownloadUrl()
            repo.purchaseAndCreateChannel(
                owner = owner,
                name = draft.channelName,
                description = draft.description,
                category = draft.category,
                operatingHours = draft.operatingHours,
                packageId = draft.packageId,
                pricePoints = draft.pricePoints,
                pointValueUsd = settings.pointValueUsd,
                subscriptionMonths = draft.durationMonths,
                smartLinkBaseUrl = origin,
                fallbackDownloadUrl = dlUrl
            ).onSuccess { created ->
                _pendingChannelPurchase.value = null
                refreshAccountingSync()
                _toastMessage.value = appContext?.getString(R.string.channels_purchase_success_toast)
                    ?: "تم شراء وتفعيل قناتك في VYORA TV بنجاح ✓"
                onSuccess(created.id)
            }.onFailure { err ->
                val raw = err.localizedMessage.orEmpty()
                if (raw.startsWith("INSUFFICIENT_BALANCE:")) {
                    val missing = (draft.pricePoints - currentPoints).coerceAtLeast(1L)
                    onInsufficientBalance(missing)
                } else {
                    _toastMessage.value = raw.ifBlank { "تعذر إتمام شراء القناة" }
                }
            }
            _isChannelBusy.value = false
        }
    }

    suspend fun startLiveBroadcastForChannel(channel: VyoraChannel): LiveStream? {
        if (channel.isQuranRadio) return null
        val host = resolveCurrentProfile() ?: run {
            _toastMessage.value = "Please sign in first."
            return null
        }
        val title = "${channel.name} — بث مباشر"
        val created = liveRepo.startStream(host, title, channelId = channel.id).onFailure {
            _toastMessage.value = it.localizedMessage ?: "تعذر بدء البث المباشر"
        }.getOrNull() ?: return null
        channelRepo?.linkLiveStreamToChannel(channel.id, created.id)
        return created
    }

    fun saveChannelSchedule(
        channelId: String,
        name: String,
        description: String,
        category: String,
        operatingHours: String,
        upcomingBroadcastNote: String,
        upcomingStartAtLabel: String,
        programs: List<ChannelProgram>,
        externalStreamEnabled: Boolean = false,
        externalStreamType: String = "none",
        externalStreamLabel: String = "",
        streamUrl: String = "",
        onDone: () -> Unit = {}
    ) {
        val repo = channelRepo ?: return
        viewModelScope.launch {
            _isChannelBusy.value = true
            repo.updateChannelScheduleAndHours(
                channelId = channelId,
                name = name,
                description = description,
                category = category,
                operatingHours = operatingHours,
                upcomingBroadcastNote = upcomingBroadcastNote,
                upcomingStartAtLabel = upcomingStartAtLabel,
                programs = programs,
                externalStreamEnabled = externalStreamEnabled,
                externalStreamType = externalStreamType,
                externalStreamLabel = externalStreamLabel,
                streamUrl = streamUrl
            ).onSuccess {
                _toastMessage.value = appContext?.getString(R.string.channels_schedule_saved_toast)
                    ?: "تم حفظ جدول البرامج وساعات العمل ✓"
                onDone()
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "تعذر حفظ تعديلات القناة"
            }
            _isChannelBusy.value = false
        }
    }

    fun saveChannelProgramsSchedule(
        channelId: String,
        programs: List<ChannelProgram>,
        bumperDurationSec: Long,
        onDone: () -> Unit = {}
    ) {
        val repo = channelRepo ?: return
        viewModelScope.launch {
            _isChannelBusy.value = true
            repo.updateChannelProgramsSchedule(
                channelId = channelId,
                programs = programs,
                bumperDurationSec = bumperDurationSec
            ).onSuccess {
                _toastMessage.value = appContext?.getString(R.string.vyora_tv_program_saved_toast)
                    ?: "تم حفظ جدول البرامج ومدة الفاصل التلقائي ✓"
                onDone()
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "تعذر حفظ جدول البرامج"
            }
            _isChannelBusy.value = false
        }
    }

    fun saveUnifiedChannelSchedule(
        channel: VyoraChannel,
        orderedMovies: List<ChannelMovie>,
        bumperDurationSec: Long,
        recalculateSequentialTimes: Boolean,
        anchorStartAtMs: Long = System.currentTimeMillis() + serverClockOffsetMs.value,
        onDone: () -> Unit = {}
    ) {
        val tv = channelRepo?.tv ?: return
        viewModelScope.launch {
            _isChannelBusy.value = true
            tv.reorderAndRescheduleChannelMovies(
                channel = channel,
                orderedMovies = orderedMovies,
                bumperDurationSec = bumperDurationSec,
                recalculateSequentialTimes = recalculateSequentialTimes,
                anchorStartAtMs = anchorStartAtMs
            ).onSuccess {
                _toastMessage.value = appContext?.getString(R.string.vyora_tv_unified_schedule_saved_toast)
                    ?: "تم حفظ ترتيب الجدول والمواعيد الموحدة بنجاح ✓"
                onDone()
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "تعذر حفظ الجدول الموحد"
            }
            _isChannelBusy.value = false
        }
    }

    suspend fun uploadProgramPosterImage(uri: Uri): Result<String> {
        _isTvMediaUploading.value = true
        return try {
            storageRepo.uploadImage(currentUserId, "channel_program_posters", uri)
        } finally {
            _isTvMediaUploading.value = false
        }
    }

    fun updateChannelViewerPresence(channelId: String, delta: Long) {
        val repo = channelRepo ?: return
        viewModelScope.launch {
            repo.updateChannelViewerPresence(channelId, delta)
        }
    }

    suspend fun sendChannelGift(channel: VyoraChannel, gift: LiveGiftItem): Result<ChannelGift> {
        val repo = channelRepo ?: return Result.failure(IllegalStateException("Channel service unavailable"))
        val sender = resolveCurrentProfile()
            ?: return Result.failure(IllegalStateException("يرجى تسجيل الدخول أولاً"))
        val settings = adminSettings.value
        val result = repo.sendChannelGift(
            channel = channel,
            sender = sender,
            gift = gift,
            pointValueUsd = settings.pointValueUsd,
            hostSharePercent = settings.hostGiftSharePercent
        )
        result.onSuccess {
            refreshAccountingSync()
            _toastMessage.value = "تم إرسال ${gift.emoji} ${gift.nameAr} إلى ${channel.name} ✓"
        }.onFailure { err ->
            val rawMsg = err.localizedMessage.orEmpty()
            if (!rawMsg.startsWith("INSUFFICIENT_BALANCE")) {
                _toastMessage.value = rawMsg.ifBlank { "تعذر إرسال الهدية" }
            }
        }
        return result
    }

    fun adminSaveChannelSettings(
        channelPurchaseEnabled: Boolean,
        defaultChannelPricePoints: Long,
        defaultChannelFeatures: List<String>,
        quranRadioEnabled: Boolean,
        quranRadioTitle: String,
        quranRadioStreamUrl: String,
        channelPaymentNotes: String,
        channelPrice6MonthsPoints: Long? = null,
        channelPrice12MonthsPoints: Long? = null,
        channelAdMinSharePercent: Long? = null,
        channelAdMaxSharePercent: Long? = null,
        channelAdDefaultSharePercent: Long? = null,
        channelAdImpressionRewardPoints: Long? = null,
        channelAdClickRewardPoints: Long? = null,
        channelSubMinPricePoints: Long? = null,
        channelSubMaxPricePoints: Long? = null,
        channelSubPlatformPercent: Long? = null,
        globalNewsTickerEnabled: Boolean? = null,
        globalNewsTickerSpeed: String? = null
    ) {
        viewModelScope.launch {
            _isChannelBusy.value = true
            walletAdminRepo.saveChannelAdminSettings(
                channelPurchaseEnabled = channelPurchaseEnabled,
                defaultChannelPricePoints = defaultChannelPricePoints,
                defaultChannelFeatures = defaultChannelFeatures,
                quranRadioEnabled = quranRadioEnabled,
                quranRadioTitle = quranRadioTitle,
                quranRadioStreamUrl = quranRadioStreamUrl,
                channelPaymentNotes = channelPaymentNotes,
                channelPrice6MonthsPoints = channelPrice6MonthsPoints,
                channelPrice12MonthsPoints = channelPrice12MonthsPoints,
                channelAdMinSharePercent = channelAdMinSharePercent,
                channelAdMaxSharePercent = channelAdMaxSharePercent,
                channelAdDefaultSharePercent = channelAdDefaultSharePercent,
                channelAdImpressionRewardPoints = channelAdImpressionRewardPoints,
                channelAdClickRewardPoints = channelAdClickRewardPoints,
                channelSubMinPricePoints = channelSubMinPricePoints,
                channelSubMaxPricePoints = channelSubMaxPricePoints,
                channelSubPlatformPercent = channelSubPlatformPercent,
                globalNewsTickerEnabled = globalNewsTickerEnabled,
                globalNewsTickerSpeed = globalNewsTickerSpeed
            ).onSuccess {
                channelRepo?.adminSaveQuranRadioChannel(
                    enabled = quranRadioEnabled,
                    title = quranRadioTitle,
                    streamUrl = quranRadioStreamUrl,
                    smartLinkBaseUrl = resolveChannelSmartOrigin(),
                    fallbackDownloadUrl = adminSettings.value.resolvedApkDownloadUrl()
                )
                _toastMessage.value = "تم حفظ إعدادات VYORA TV وإذاعة القرآن الكريم ✓"
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "تعذر حفظ إعدادات VYORA TV"
            }
            _isChannelBusy.value = false
        }
    }

    fun adminUpsertChannel(
        channelId: String?,
        name: String,
        description: String,
        category: String,
        ownerUserId: String,
        ownerUsername: String,
        ownerDisplayName: String,
        operatingHours: String,
        upcomingBroadcastNote: String,
        upcomingStartAtLabel: String,
        isActive: Boolean,
        isVisible: Boolean,
        pricePointsPaid: Long,
        externalStreamEnabled: Boolean = false,
        externalStreamType: String = "none",
        externalStreamLabel: String = "",
        streamUrl: String = "",
        onDone: () -> Unit = {}
    ) {
        val repo = channelRepo ?: return
        viewModelScope.launch {
            _isChannelBusy.value = true
            repo.adminUpsertChannel(
                channelId = channelId,
                name = name,
                description = description,
                category = category,
                ownerUserId = ownerUserId,
                ownerUsername = ownerUsername,
                ownerDisplayName = ownerDisplayName,
                operatingHours = operatingHours,
                upcomingBroadcastNote = upcomingBroadcastNote,
                upcomingStartAtLabel = upcomingStartAtLabel,
                isActive = isActive,
                isVisible = isVisible,
                pricePointsPaid = pricePointsPaid,
                externalStreamEnabled = externalStreamEnabled,
                externalStreamType = externalStreamType,
                externalStreamLabel = externalStreamLabel,
                streamUrl = streamUrl,
                smartLinkBaseUrl = resolveChannelSmartOrigin(),
                fallbackDownloadUrl = adminSettings.value.resolvedApkDownloadUrl()
            ).onSuccess {
                _toastMessage.value = "تم حفظ بيانات القناة ✓"
                onDone()
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "تعذر حفظ القناة"
            }
            _isChannelBusy.value = false
        }
    }

    fun adminToggleChannelState(
        channelId: String,
        isActive: Boolean? = null,
        isVisible: Boolean? = null
    ) {
        val repo = channelRepo ?: return
        viewModelScope.launch {
            repo.adminToggleChannelState(channelId, isActive, isVisible)
                .onFailure { _toastMessage.value = it.localizedMessage }
        }
    }

    fun adminDeleteChannel(channelId: String) {
        val repo = channelRepo ?: return
        viewModelScope.launch {
            repo.adminDeleteChannelAndCollectMediaUrls(channelId)
                .onSuccess { mediaUrls ->
                    if (mediaUrls.isNotEmpty()) {
                        smartStorageRepo?.purgeMediaUrlsImmediately(
                            urls = mediaUrls,
                            ownerUid = currentUserId,
                            isAdminActor = true
                        )
                    }
                    _toastMessage.value = "تم حذف القناة وجميع ملفاتها السحابية"
                }
                .onFailure { _toastMessage.value = it.localizedMessage }
        }
    }

    fun adminUpsertChannelPackage(
        packageId: String?,
        nameAr: String,
        nameEn: String,
        descriptionAr: String,
        pricePoints: Long,
        features: List<String>,
        services: List<String>,
        benefits: List<String>,
        isActive: Boolean,
        sortOrder: Long,
        onDone: () -> Unit = {}
    ) {
        val repo = channelRepo ?: return
        viewModelScope.launch {
            _isChannelBusy.value = true
            repo.adminUpsertChannelPackage(
                packageId = packageId,
                nameAr = nameAr,
                nameEn = nameEn,
                descriptionAr = descriptionAr,
                pricePoints = pricePoints,
                features = features,
                services = services,
                benefits = benefits,
                isActive = isActive,
                sortOrder = sortOrder
            ).onSuccess {
                _toastMessage.value = "تم حفظ باقة القناة ✓"
                onDone()
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "تعذر حفظ الباقة"
            }
            _isChannelBusy.value = false
        }
    }

    fun adminDeleteChannelPackage(packageId: String) {
        val repo = channelRepo ?: return
        viewModelScope.launch {
            repo.adminDeleteChannelPackage(packageId)
                .onSuccess { _toastMessage.value = "تم حذف الباقة" }
                .onFailure { _toastMessage.value = it.localizedMessage }
        }
    }

    // --- VYORA TV Comprehensive Owner, Cinema, Ads, Ticker, Encryption & Admin Governance Actions ---

    fun serverNowMs(): Long =
        channelRepo?.tv?.clockSync?.serverNowMs() ?: System.currentTimeMillis()

    fun refreshServerClock() {
        val tv = channelRepo?.tv ?: return
        viewModelScope.launch {
            tv.clockSync.refreshOffset()
        }
    }

    fun observeChannelProtectedConfig(channelId: String): Flow<ChannelProtectedStreamConfig?> =
        channelRepo?.tv?.observeProtectedStreamConfig(channelId) ?: flowOf(null)

    fun observeChannelMovies(channelId: String): Flow<List<ChannelMovie>> =
        channelRepo?.tv?.observeChannelMovies(channelId) ?: flowOf(emptyList())

    fun observeChannelAds(channelId: String, includeInactive: Boolean): Flow<List<ChannelAd>> =
        channelRepo?.tv?.observeChannelAds(channelId, includeInactive) ?: flowOf(emptyList())

    fun observeChannelNews(channelId: String): Flow<List<ChannelNewsItem>> =
        channelRepo?.tv?.observeChannelNews(channelId) ?: flowOf(emptyList())

    fun observeMyChannelSubscription(channelId: String): Flow<ChannelSubscription?> =
        channelRepo?.tv?.observeMySubscription(channelId, currentUserId) ?: flowOf(null)

    fun observeChannelSubscribers(channelId: String): Flow<List<ChannelSubscription>> =
        channelRepo?.tv?.observeChannelSubscribers(channelId) ?: flowOf(emptyList())

    fun observeChannelLedger(channelId: String): Flow<List<ChannelLedgerEntry>> =
        channelRepo?.tv?.observeChannelLedger(channelId) ?: flowOf(emptyList())

    fun observeChannelPayoutRequests(channelId: String): Flow<List<ChannelPayoutRequest>> =
        channelRepo?.tv?.observeChannelPayoutRequests(channelId) ?: flowOf(emptyList())

    fun searchFreeCinemaLibrary(query: String, mediaKindFilter: String? = null) {
        viewModelScope.launch {
            _isSearchingCinema.value = true
            freeCinemaService.searchPublicDomainMovies(query, mediaKindFilter)
                .onSuccess { list -> _freeCinemaCatalog.value = list }
            _isSearchingCinema.value = false
        }
    }

    fun uploadAndSetChannelLogo(
        channelId: String,
        uri: Uri,
        logoPosition: String,
        logoSize: String
    ) {
        val tv = channelRepo?.tv ?: return
        viewModelScope.launch {
            _isTvMediaUploading.value = true
            val existingChannel = (channels.value + adminChannels.value).firstOrNull { it.id == channelId }
            val previousLogoUrl = existingChannel?.logoUrl.orEmpty().trim()
            val ownerUid = existingChannel?.ownerUserId.orEmpty().ifBlank { currentUserId }
            storageRepo.uploadImage(currentUserId, "channel_logos", uri)
                .onSuccess { uploadedUrl ->
                    tv.updateChannelLogo(channelId, uploadedUrl, logoPosition, logoSize)
                        .onSuccess {
                            if (previousLogoUrl.isNotBlank() && previousLogoUrl != uploadedUrl) {
                                smartStorageRepo?.purgeMediaUrlsImmediately(
                                    urls = listOf(previousLogoUrl),
                                    ownerUid = ownerUid,
                                    isAdminActor = _isAdmin.value
                                )
                            }
                            _toastMessage.value = "تم تحديث شعار القناة بنجاح ✓"
                        }
                        .onFailure {
                            smartStorageRepo?.purgeMediaUrlsImmediately(
                                urls = listOf(uploadedUrl),
                                ownerUid = currentUserId,
                                isAdminActor = _isAdmin.value
                            )
                            _toastMessage.value = it.localizedMessage ?: "تعذر حفظ الشعار"
                        }
                }
                .onFailure {
                    _toastMessage.value = it.localizedMessage ?: "تعذر رفع صورة الشعار"
                }
            _isTvMediaUploading.value = false
        }
    }

    fun updateChannelLogoPlacement(
        channelId: String,
        logoUrl: String,
        logoPosition: String,
        logoSize: String
    ) {
        val tv = channelRepo?.tv ?: return
        viewModelScope.launch {
            _isChannelBusy.value = true
            tv.updateChannelLogo(channelId, logoUrl, logoPosition, logoSize)
                .onSuccess { _toastMessage.value = "تم تحديث موضع وحجم الشعار ✓" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "تعذر تحديث الشعار" }
            _isChannelBusy.value = false
        }
    }

    fun deleteChannelLogo(channelId: String, logoPosition: String, logoSize: String) {
        val tv = channelRepo?.tv ?: return
        viewModelScope.launch {
            _isChannelBusy.value = true
            val existingChannel = (channels.value + adminChannels.value).firstOrNull { it.id == channelId }
            val previousLogoUrl = existingChannel?.logoUrl.orEmpty().trim()
            val ownerUid = existingChannel?.ownerUserId.orEmpty().ifBlank { currentUserId }
            tv.updateChannelLogo(channelId, "", logoPosition, logoSize)
                .onSuccess {
                    if (previousLogoUrl.isNotBlank()) {
                        smartStorageRepo?.purgeMediaUrlsImmediately(
                            urls = listOf(previousLogoUrl),
                            ownerUid = ownerUid,
                            isAdminActor = _isAdmin.value
                        )
                    }
                    _toastMessage.value = "تم حذف شعار القناة"
                }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "تعذر حذف الشعار" }
            _isChannelBusy.value = false
        }
    }

    fun saveOwnerChannelTvConfig(
        channel: VyoraChannel,
        name: String,
        description: String,
        category: String,
        operatingHours: String,
        externalStreamEnabled: Boolean,
        externalStreamType: String,
        externalStreamLabel: String,
        streamUrl: String,
        backupStreamUrl: String,
        isEncrypted: Boolean,
        subscriptionPricePoints: Long,
        subscriptionDurationDays: Long,
        adRevenueSharePercent: Long,
        newsTickerEnabled: Boolean,
        newsTickerSpeed: String,
        onDone: () -> Unit = {}
    ) {
        val tv = channelRepo?.tv ?: return
        viewModelScope.launch {
            _isChannelBusy.value = true
            tv.updateOwnerChannelTvConfig(
                channel = channel,
                settings = adminSettings.value,
                name = name,
                description = description,
                category = category,
                operatingHours = operatingHours,
                externalStreamEnabled = externalStreamEnabled,
                externalStreamType = externalStreamType,
                externalStreamLabel = externalStreamLabel,
                streamUrl = streamUrl,
                backupStreamUrl = backupStreamUrl,
                isEncrypted = isEncrypted,
                subscriptionPricePoints = subscriptionPricePoints,
                subscriptionDurationDays = subscriptionDurationDays,
                adRevenueSharePercent = adRevenueSharePercent,
                newsTickerEnabled = newsTickerEnabled,
                newsTickerSpeed = newsTickerSpeed
            ).onSuccess {
                _toastMessage.value = "تم حفظ إعدادات قناة VYORA TV ✓"
                onDone()
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "تعذر حفظ إعدادات القناة"
            }
            _isChannelBusy.value = false
        }
    }

    fun scheduleLicensedMovie(
        channel: VyoraChannel,
        item: LicensedMovieItem,
        scheduledStartAtMs: Long,
        allowConflictOverride: Boolean = false,
        onDone: () -> Unit = {}
    ) {
        upsertChannelMovie(
            channel = channel,
            existingMovieId = null,
            title = item.title,
            description = item.description,
            posterUrl = item.posterUrl,
            mediaUrl = item.mediaUrl,
            mediaKind = item.mediaKind,
            sourceType = ChannelMovieSourceType.EXTERNAL_LICENSED.key,
            licenseAttribution = item.licenseAttribution,
            durationSec = item.durationSec,
            scheduledStartAtMs = scheduledStartAtMs,
            allowConflictOverride = allowConflictOverride,
            onDone = onDone
        )
    }

    fun upsertChannelMovie(
        channel: VyoraChannel,
        existingMovieId: String?,
        title: String,
        description: String,
        posterUrl: String,
        mediaUrl: String,
        backupMediaUrl: String = "",
        mediaKind: String = "movie",
        sourceType: String,
        licenseAttribution: String,
        durationSec: Long,
        scheduledStartAtMs: Long,
        scheduledEndAtMs: Long = 0L,
        allowConflictOverride: Boolean = false,
        onDone: () -> Unit = {}
    ) {
        val tv = channelRepo?.tv ?: return
        viewModelScope.launch {
            _isChannelBusy.value = true
            val existingMovie = if (!existingMovieId.isNullOrBlank()) {
                runCatching {
                    tv.observeChannelMovies(channel.id).first().firstOrNull { it.id == existingMovieId }
                }.getOrNull()
            } else null
            tv.upsertChannelMovie(
                channel = channel,
                existingMovieId = existingMovieId,
                title = title,
                description = description,
                posterUrl = posterUrl,
                mediaUrl = mediaUrl,
                backupMediaUrl = backupMediaUrl,
                mediaKind = mediaKind,
                sourceType = sourceType,
                licenseAttribution = licenseAttribution,
                durationSec = durationSec,
                scheduledStartAtMs = scheduledStartAtMs,
                scheduledEndAtMs = scheduledEndAtMs,
                isAdminActor = _isAdmin.value,
                allowConflictOverride = allowConflictOverride
            ).onSuccess {
                if (existingMovie != null) {
                    val replacedUrls = buildList {
                        val oldMedia = existingMovie.mediaUrl.trim()
                        val oldPoster = existingMovie.posterUrl.trim()
                        if (oldMedia.isNotBlank() && oldMedia != mediaUrl.trim()) add(oldMedia)
                        if (oldPoster.isNotBlank() && oldPoster != posterUrl.trim()) add(oldPoster)
                    }
                    if (replacedUrls.isNotEmpty()) {
                        smartStorageRepo?.purgeMediaUrlsImmediately(
                            urls = replacedUrls,
                            ownerUid = existingMovie.ownerUserId.ifBlank { currentUserId },
                            isAdminActor = _isAdmin.value
                        )
                    }
                }
                _toastMessage.value = "تمت جدولة العرض في القناة بنجاح ✓"
                onDone()
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "تعذر جدولة العرض"
            }
            _isChannelBusy.value = false
        }
    }

    fun uploadCloudVideoAndScheduleMovie(
        context: Context,
        channel: VyoraChannel,
        title: String,
        description: String,
        videoUri: Uri,
        coverUri: Uri?,
        sourceType: String,
        scheduledStartAtMs: Long,
        allowConflictOverride: Boolean = false,
        onDone: () -> Unit = {}
    ) {
        val tv = channelRepo?.tv ?: return
        val adminActor = _isAdmin.value
        if (!channel.canUploadMovies && !adminActor) {
            _toastMessage.value = "رفع الأفلام والفيديوهات مقيد من الإدارة لهذه القناة"
            return
        }
        val appCtx = context.applicationContext
        viewModelScope.launch {
            _isTvMediaUploading.value = true
            _channelVideoUploadProgress.value = 0

            val measuredDurationSec = withContext(Dispatchers.IO) {
                runCatching {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(appCtx, videoUri)
                        val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                        (ms / 1000L).coerceAtLeast(1L)
                    } finally {
                        retriever.release()
                    }
                }.getOrDefault(0L)
            }

            if (measuredDurationSec <= 0L) {
                _isTvMediaUploading.value = false
                _toastMessage.value = "تعذر قراءة مدة الفيديو المختار"
                return@launch
            }
            if (!ChannelRevenueCalculator.isValidShortVideoDuration(sourceType, measuredDurationSec)) {
                _isTvMediaUploading.value = false
                _toastMessage.value = if (sourceType == ChannelMovieSourceType.SHORT_VIDEO.key) {
                    "الفيديو القصير يجب ألا تتجاوز مدته 20 دقيقة (1200 ثانية)"
                } else {
                    "مدة الفيلم غير صالحة"
                }
                return@launch
            }

            val rawOriginalBytes = withContext(Dispatchers.IO) { readUriByteSize(appCtx, videoUri) }
            var compressedTempFile: File? = null
            try {
                val compressedReport = VyoraVideoCompressor.compressForUpload(
                    context = appCtx,
                    inputUri = videoUri,
                    targetShortSide = VyoraVideoCompressor.CHANNEL_SHORT_SIDE_PX,
                    targetBitrateBps = VyoraVideoCompressor.CHANNEL_TARGET_BITRATE_BPS,
                    onProgress = { pct ->
                        _channelVideoUploadProgress.value = (pct * 0.25).toInt().coerceIn(0, 25)
                    }
                ).getOrNull()
                compressedTempFile = compressedReport?.tempFile
                val uploadUri = compressedReport?.outputUri ?: videoUri

                var uploadedResult: UploadStatus.Completed? = null
                var failMsg: String? = null
                storageRepo.uploadVideoWithThumbnail(appCtx, currentUserId, uploadUri, coverUri)
                    .collect { st ->
                        when (st) {
                            is UploadStatus.Progress -> {
                                _channelVideoUploadProgress.value = (25 + st.percent * 0.75).toInt().coerceIn(25, 99)
                            }
                            is UploadStatus.Completed -> uploadedResult = st
                            is UploadStatus.Failed -> failMsg = st.message
                        }
                    }

                val completed = uploadedResult
                if (completed == null) {
                    _toastMessage.value = failMsg ?: "تعذر رفع الفيديو السحابي"
                    return@launch
                }

                val nowMs = System.currentTimeMillis()
                val predictedEndMs = scheduledStartAtMs + measuredDurationSec * 1000L
                val retainUntilMs = StorageGovernancePolicy.resolveChannelTempRetainUntilMs(nowMs, predictedEndMs)
                val registeredAssetId = if (!completed.wasDeduplicated) {
                    smartStorageRepo?.registerUploadedAsset(
                        classification = CloudFileClassification.CHANNEL_SCHEDULE_TEMP,
                        mediaUrl = completed.downloadUrl,
                        thumbnailUrl = completed.thumbnailUrl,
                        objectKey = completed.objectKey,
                        thumbnailObjectKey = completed.thumbnailObjectKey,
                        provider = completed.provider,
                        poolId = completed.poolId,
                        contentHash = completed.contentHash,
                        originalBytes = maxOf(rawOriginalBytes, completed.fileSizeBytes),
                        compressedBytes = completed.fileSizeBytes,
                        linkedEntityType = "channel_movie",
                        linkedChannelId = channel.id,
                        retainUntilMs = retainUntilMs,
                        expiresAtMs = nowMs + StorageGovernancePolicy.CHANNEL_SCHEDULE_MAX_RETENTION_MS
                    )?.getOrNull().orEmpty()
                } else {
                    ""
                }

                tv.upsertChannelMovie(
                    channel = channel,
                    existingMovieId = null,
                    title = title,
                    description = description,
                    posterUrl = completed.thumbnailUrl,
                    mediaUrl = completed.downloadUrl,
                    backupMediaUrl = "",
                    mediaKind = "movie",
                    sourceType = sourceType,
                    licenseAttribution = "VYORA TV Owner Upload",
                    durationSec = measuredDurationSec,
                    scheduledStartAtMs = scheduledStartAtMs,
                    scheduledEndAtMs = 0L,
                    isAdminActor = adminActor,
                    allowConflictOverride = allowConflictOverride,
                    assetId = registeredAssetId,
                    retainUntilMs = retainUntilMs
                ).onSuccess { newMovieId ->
                    if (registeredAssetId.isNotBlank()) {
                        smartStorageRepo?.let { repo ->
                            runCatching {
                                com.google.firebase.firestore.FirebaseFirestore
                                    .getInstance(appCtx.getString(R.string.firestore_database_id))
                                    .collection("cloud_media_assets")
                                    .document(registeredAssetId)
                                    .update("linkedEntityId", newMovieId)
                            }
                        }
                    }
                    _toastMessage.value = "تم رفع وجدولة الفيديو على القناة بنجاح ✓"
                    onDone()
                }.onFailure { err ->
                    if (!completed.wasDeduplicated) {
                        runCatching {
                            storageRepo.deleteCloudObject(
                                url = completed.downloadUrl,
                                objectKey = completed.objectKey,
                                providerHint = completed.provider,
                                poolId = completed.poolId,
                                deleteToken = completed.deleteToken
                            )
                        }
                        if (completed.thumbnailUrl.isNotBlank() && completed.thumbnailUrl != completed.downloadUrl) {
                            runCatching {
                                storageRepo.deleteCloudObject(
                                    url = completed.thumbnailUrl,
                                    objectKey = completed.thumbnailObjectKey,
                                    providerHint = completed.provider,
                                    poolId = completed.poolId,
                                    deleteToken = completed.thumbnailDeleteToken
                                )
                            }
                        }
                    }
                    _toastMessage.value = err.localizedMessage ?: "تعذر حفظ العرض بعد الرفع"
                }
            } finally {
                runCatching { compressedTempFile?.delete() }
                _isTvMediaUploading.value = false
                _channelVideoUploadProgress.value = 0
            }
        }
    }

    fun reportChannelMoviePlaybackCompleted(channelId: String, movieId: String) {
        viewModelScope.launch {
            smartStorageRepo?.markChannelMoviePlaybackCompleted(channelId, movieId)
        }
    }

    fun reportChannelMoviePlaybackFailed(channelId: String, movieId: String, errorDetail: String) {
        viewModelScope.launch {
            smartStorageRepo?.recordChannelMoviePlaybackFailure(channelId, movieId, errorDetail)
        }
    }

    fun cancelOrDeleteChannelMovie(channelId: String, movieId: String, deletePermanently: Boolean) {
        val tv = channelRepo?.tv ?: return
        viewModelScope.launch {
            _isChannelBusy.value = true
            val cachedSnapshot = if (deletePermanently) {
                runCatching { tv.observeChannelMovies(channelId).first().firstOrNull { it.id == movieId } }.getOrNull()
            } else null
            tv.cancelOrDeleteMovieAndSnapshot(channelId, movieId, deletePermanently)
                .onSuccess { deletedMovie ->
                    val effectiveSnapshot = deletedMovie ?: cachedSnapshot
                    if (deletePermanently && effectiveSnapshot != null) {
                        smartStorageRepo?.trashOrDeleteRemovedChannelMovie(
                            movie = effectiveSnapshot,
                            isAdminActor = _isAdmin.value
                        )
                    }
                    _toastMessage.value = if (deletePermanently) "تم حذف العرض وملفاته نهائياً" else "تم إلغاء العرض المجدول"
                }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "تعذر تعديل العرض" }
            _isChannelBusy.value = false
        }
    }

    suspend fun triggerChannelLiveOverride(channel: VyoraChannel, startInAppBroadcast: Boolean): LiveStream? {
        val tv = channelRepo?.tv ?: return null
        _isChannelBusy.value = true
        val createdStream = if (startInAppBroadcast) {
            startLiveBroadcastForChannel(channel)
        } else {
            null
        }
        val streamIdToLink = createdStream?.id ?: channel.activeLiveStreamId
        tv.triggerInstantLiveOverride(channel, streamIdToLink)
            .onSuccess { _toastMessage.value = "تم إيقاف السينما وتفعيل البث المباشر الفوري ✓" }
            .onFailure { _toastMessage.value = it.localizedMessage ?: "تعذر تفعيل البث المباشر الفوري" }
        _isChannelBusy.value = false
        return createdStream
    }

    fun resumeChannelAutoCinema(channel: VyoraChannel) {
        val tv = channelRepo?.tv ?: return
        viewModelScope.launch {
            _isChannelBusy.value = true
            tv.resumeAutoCinemaMode(channel)
                .onSuccess { _toastMessage.value = "تمت العودة إلى جدول السينما التلقائي ✓" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "تعذر استئناف السينما" }
            _isChannelBusy.value = false
        }
    }

    fun endChannelLiveBroadcast(channel: VyoraChannel) {
        viewModelScope.launch {
            _isChannelBusy.value = true
            val streamId = channel.activeLiveStreamId
            if (streamId.isNotBlank()) {
                runCatching { liveRepo.endStream(streamId) }
                runCatching { channelRepo?.clearLiveStreamFromChannels(streamId) }
            }
            channelRepo?.tv?.resumeAutoCinemaMode(channel)
                ?.onSuccess {
                    _toastMessage.value = appContext?.getString(R.string.vyora_tv_channel_live_closed_toast)
                        ?: "تم إغلاق البث المباشر للقناة والعودة لجدول البث ✓"
                }
                ?.onFailure { _toastMessage.value = it.localizedMessage ?: "تعذر إغلاق البث المباشر" }
            _isChannelBusy.value = false
        }
    }

    fun upsertTvNewsItem(
        channelId: String,
        existingId: String?,
        text: String,
        startAtMs: Long,
        endAtMs: Long,
        isActive: Boolean,
        priority: Long = 10L,
        onDone: () -> Unit = {}
    ) {
        val tv = channelRepo?.tv ?: return
        viewModelScope.launch {
            _isChannelBusy.value = true
            tv.upsertNewsItem(channelId, existingId, text, startAtMs, endAtMs, isActive, priority)
                .onSuccess {
                    _toastMessage.value = "تم حفظ شريط الأخبار ✓"
                    onDone()
                }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "تعذر حفظ الخبر" }
            _isChannelBusy.value = false
        }
    }

    fun deleteTvNewsItem(newsId: String) {
        val tv = channelRepo?.tv ?: return
        viewModelScope.launch {
            tv.deleteNewsItem(newsId)
                .onSuccess { _toastMessage.value = "تم حذف الخبر" }
                .onFailure { _toastMessage.value = it.localizedMessage }
        }
    }

    fun uploadChannelAdMediaAndSave(
        channel: VyoraChannel,
        existingAd: ChannelAd?,
        title: String,
        bodyText: String,
        mediaType: String,
        mediaUri: Uri?,
        existingMediaUrl: String,
        placement: String,
        ctaUrl: String,
        startAtMs: Long,
        endAtMs: Long,
        displayDurationSec: Long,
        maxRepeats: Long,
        repeatIntervalSec: Long,
        isActive: Boolean,
        ownerSharePercent: Long,
        onDone: () -> Unit = {}
    ) {
        val tv = channelRepo?.tv ?: return
        viewModelScope.launch {
            _isTvMediaUploading.value = true
            var resolvedUrl = existingMediaUrl.trim()
            if (mediaUri != null) {
                val uploadRes = if (mediaType == ChannelAdMediaType.VIDEO.key) {
                    storageRepo.uploadMediaFile(currentUserId, "channel_ads", mediaUri, "mp4")
                } else {
                    storageRepo.uploadImage(currentUserId, "channel_ads", mediaUri)
                }
                val uploaded = uploadRes.onFailure {
                    _toastMessage.value = it.localizedMessage ?: "تعذر رفع وسائط الإعلان"
                }.getOrNull()
                if (uploaded == null) {
                    _isTvMediaUploading.value = false
                    return@launch
                }
                resolvedUrl = uploaded
            }

            val effectiveStartMs = if (existingAd == null) {
                minOf(startAtMs, serverNowMs()).coerceAtLeast(0L)
            } else {
                minOf(startAtMs, serverNowMs()).takeIf { startAtMs > 0L } ?: startAtMs
            }

            tv.upsertChannelAd(
                channel = channel,
                existingAd = existingAd,
                title = title,
                bodyText = bodyText,
                mediaType = mediaType,
                mediaUrl = resolvedUrl,
                placement = placement,
                ctaUrl = ctaUrl,
                startAtMs = effectiveStartMs,
                endAtMs = endAtMs,
                displayDurationSec = displayDurationSec,
                maxRepeats = maxRepeats,
                repeatIntervalSec = repeatIntervalSec,
                isActive = isActive,
                ownerSharePercent = ownerSharePercent
            ).onSuccess {
                val previousMediaUrl = existingMediaUrl.trim()
                if (mediaUri != null && previousMediaUrl.isNotBlank() && previousMediaUrl != resolvedUrl) {
                    smartStorageRepo?.purgeMediaUrlsImmediately(
                        urls = listOf(previousMediaUrl),
                        ownerUid = existingAd?.ownerUserId?.ifBlank { currentUserId } ?: currentUserId,
                        isAdminActor = _isAdmin.value
                    )
                }
                _toastMessage.value = "تم حفظ إعلان القناة المستقل ✓"
                onDone()
            }.onFailure { err ->
                if (mediaUri != null && resolvedUrl.isNotBlank() && resolvedUrl != existingMediaUrl.trim()) {
                    smartStorageRepo?.purgeMediaUrlsImmediately(
                        urls = listOf(resolvedUrl),
                        ownerUid = currentUserId,
                        isAdminActor = _isAdmin.value
                    )
                }
                _toastMessage.value = err.localizedMessage ?: "تعذر حفظ إعلان القناة"
            }
            _isTvMediaUploading.value = false
        }
    }

    fun deleteChannelAd(channelId: String, adId: String) {
        val tv = channelRepo?.tv ?: return
        viewModelScope.launch {
            tv.deleteChannelAdAndSnapshot(channelId, adId)
                .onSuccess { ad ->
                    if (ad != null && ad.mediaUrl.isNotBlank()) {
                        smartStorageRepo?.purgeMediaUrlsImmediately(
                            urls = listOf(ad.mediaUrl),
                            ownerUid = ad.ownerUserId.ifBlank { currentUserId },
                            isAdminActor = _isAdmin.value
                        )
                    }
                    _toastMessage.value = "تم حذف الإعلان وملفاته السحابية"
                }
                .onFailure { _toastMessage.value = it.localizedMessage }
        }
    }

    fun recordChannelAdMetric(channelId: String, adId: String, isClick: Boolean, cycleKey: Int = 0) {
        val tv = channelRepo?.tv ?: return
        if (!isClick) {
            val dedupeKey = "$channelId:$adId:$cycleKey"
            if (!recordedChannelAdImpressions.add(dedupeKey)) return
        }
        viewModelScope.launch {
            tv.recordChannelAdMetric(channelId, adId, isClick, adminSettings.value)
        }
    }

    fun subscribeToChannel(
        channel: VyoraChannel,
        onInsufficientBalance: (Long) -> Unit,
        onSuccess: () -> Unit = {}
    ) {
        val tv = channelRepo?.tv ?: return
        val subscriber = resolveCurrentProfile() ?: run {
            _toastMessage.value = "يرجى تسجيل الدخول أولاً"
            return
        }
        val currentPoints = (wallet.value?.points ?: 0L).coerceAtLeast(0L)
        if (currentPoints < channel.subscriptionPricePoints) {
            onInsufficientBalance((channel.subscriptionPricePoints - currentPoints).coerceAtLeast(1L))
            return
        }
        viewModelScope.launch {
            _isChannelBusy.value = true
            tv.subscribeToChannel(channel, subscriber, adminSettings.value, serverNowMs())
                .onSuccess {
                    refreshAccountingSync()
                    _toastMessage.value = "تم الاشتراك في ${channel.name} بنجاح ✓"
                    onSuccess()
                }
                .onFailure { err ->
                    val raw = err.localizedMessage.orEmpty()
                    if (raw.startsWith("INSUFFICIENT_BALANCE:")) {
                        onInsufficientBalance((channel.subscriptionPricePoints - currentPoints).coerceAtLeast(1L))
                    } else {
                        _toastMessage.value = raw.ifBlank { "تعذر إتمام الاشتراك" }
                    }
                }
            _isChannelBusy.value = false
        }
    }

    fun transferChannelEarningsToWallet(channelId: String, points: Long, onDone: () -> Unit = {}) {
        val tv = channelRepo?.tv ?: return
        viewModelScope.launch {
            _isChannelBusy.value = true
            tv.transferEarningsToWallet(channelId, points, adminSettings.value.pointValueUsd)
                .onSuccess {
                    refreshAccountingSync()
                    _toastMessage.value = "تم تحويل الأرباح إلى محفظتك بنجاح ✓"
                    onDone()
                }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "تعذر تحويل الأرباح" }
            _isChannelBusy.value = false
        }
    }

    fun requestChannelExternalPayout(
        channelId: String,
        points: Long,
        method: String,
        accountDetails: String,
        onDone: () -> Unit = {}
    ) {
        val tv = channelRepo?.tv ?: return
        viewModelScope.launch {
            _isChannelBusy.value = true
            tv.requestExternalPayout(channelId, points, method, accountDetails, adminSettings.value.pointValueUsd)
                .onSuccess {
                    _toastMessage.value = "تم إرسال طلب صرف أرباح القناة للمراجعة ✓"
                    onDone()
                }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "تعذر إرسال طلب الصرف" }
            _isChannelBusy.value = false
        }
    }

    fun sendChannelFollowerAlert(channel: VyoraChannel, message: String, onDone: () -> Unit = {}) {
        val tv = channelRepo?.tv ?: return
        val actor = resolveCurrentProfile() ?: return
        viewModelScope.launch {
            _isChannelBusy.value = true
            tv.pinAndBroadcastChannelAlert(channel, actor, message)
                .onSuccess {
                    _toastMessage.value = "تم تثبيت التنبيه وإرسال الإشعار للمتابعين ✓"
                    onDone()
                }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "تعذر إرسال الإشعار" }
            _isChannelBusy.value = false
        }
    }

    fun adminUpdateChannelGovernance(
        channelId: String,
        canManageNewsTicker: Boolean,
        tickerBlockedByAdmin: Boolean,
        canUseEncryption: Boolean,
        canRunAds: Boolean,
        canUploadMovies: Boolean,
        isSuspendedByAdmin: Boolean,
        suspensionReason: String,
        onDone: () -> Unit = {}
    ) {
        val tv = channelRepo?.tv ?: return
        viewModelScope.launch {
            _isChannelBusy.value = true
            tv.adminUpdateChannelGovernance(
                channelId = channelId,
                canManageNewsTicker = canManageNewsTicker,
                tickerBlockedByAdmin = tickerBlockedByAdmin,
                canUseEncryption = canUseEncryption,
                canRunAds = canRunAds,
                canUploadMovies = canUploadMovies,
                isSuspendedByAdmin = isSuspendedByAdmin,
                suspensionReason = suspensionReason
            ).onSuccess {
                _toastMessage.value = "تم تحديث صلاحيات القناة ✓"
                onDone()
            }.onFailure { _toastMessage.value = it.localizedMessage ?: "تعذر تحديث الصلاحيات" }
            _isChannelBusy.value = false
        }
    }

    fun refreshAdminChannelPayouts() {
        val tv = channelRepo?.tv ?: return
        val ids = adminChannels.value.map { it.id }
        viewModelScope.launch {
            tv.fetchAllPendingPayoutRequestsAdmin(ids)
                .onSuccess { _adminChannelPayoutRequests.value = it }
        }
    }

    fun adminReviewChannelPayout(
        payout: ChannelPayoutRequest,
        approve: Boolean,
        reviewNote: String
    ) {
        val tv = channelRepo?.tv ?: return
        viewModelScope.launch {
            _isChannelBusy.value = true
            tv.adminReviewChannelPayout(payout, approve, reviewNote)
                .onSuccess {
                    _toastMessage.value = if (approve) "تمت الموافقة على الصرف ✓" else "تم رفض الطلب وإرجاع النقاط للقناة"
                    refreshAdminChannelPayouts()
                }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "تعذر مراجعة الطلب" }
            _isChannelBusy.value = false
        }
    }

    // --- Channel Producers & Content Preparation Studio (7-Day Retention) ---

    fun observeChannelProducers(channelId: String): Flow<List<ChannelProducer>> =
        channelRepo?.tv?.observeChannelProducers(channelId) ?: flowOf(emptyList())

    fun observeChannelContentDrafts(channelId: String): Flow<List<ChannelContentDraft>> =
        channelRepo?.tv?.observeChannelContentDrafts(channelId) ?: flowOf(emptyList())

    fun upsertChannelProducer(
        channel: VyoraChannel,
        targetUser: UserProfile,
        roleTitle: String,
        specialty: String,
        canAddPrograms: Boolean,
        canEditSchedule: Boolean,
        canStartLive: Boolean,
        onDone: () -> Unit = {}
    ) {
        val tv = channelRepo?.tv ?: return
        viewModelScope.launch {
            _isChannelBusy.value = true
            tv.upsertChannelProducer(
                channel = channel,
                targetUser = targetUser,
                roleTitle = roleTitle,
                specialty = specialty,
                canAddPrograms = canAddPrograms,
                canEditSchedule = canEditSchedule,
                canStartLive = canStartLive
            ).onSuccess {
                _toastMessage.value = "تم حفظ صلاحيات معد البرامج ✓"
                onDone()
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "تعذر حفظ بيانات المعد"
            }
            _isChannelBusy.value = false
        }
    }

    fun removeChannelProducer(channelId: String, targetUserId: String) {
        val tv = channelRepo?.tv ?: return
        viewModelScope.launch {
            _isChannelBusy.value = true
            tv.removeChannelProducer(channelId, targetUserId)
                .onSuccess { _toastMessage.value = "تم حذف معد البرامج" }
                .onFailure { err -> _toastMessage.value = err.localizedMessage ?: "تعذر حذف المعد" }
            _isChannelBusy.value = false
        }
    }

    fun saveChannelPreparedContentDraft(
        context: Context,
        channel: VyoraChannel,
        title: String,
        draftType: String,
        sourceVideoUri: Uri?,
        sourcePhotoUris: List<Uri> = emptyList(),
        videoSegments: List<VideoSegmentClip> = emptyList(),
        videoDurationMs: Long = 0L,
        audioSourceUri: String = "",
        audioTitle: String = "",
        originalVolume: Float = 1f,
        musicVolume: Float = 0.88f,
        secondsPerPhoto: Float = 2.8f,
        transition: SlideshowTransition = SlideshowTransition.CROSSFADE,
        onDone: () -> Unit = {}
    ) {
        val tv = channelRepo?.tv ?: return
        val actor = resolveCurrentProfile() ?: run {
            _toastMessage.value = "يرجى تسجيل الدخول أولاً"
            return
        }
        val appCtx = context.applicationContext
        viewModelScope.launch {
            _isTvMediaUploading.value = true
            _channelVideoUploadProgress.value = 0
            val tempFilesToClean = mutableListOf<File>()
            try {
                var workingVideoUri: Uri? = sourceVideoUri
                var workingDurationSec: Long = (videoDurationMs / 1000L).coerceAtLeast(1L)

                if (workingVideoUri == null && sourcePhotoUris.isNotEmpty()) {
                    val slideshowUris = if (sourcePhotoUris.size == 1) {
                        listOf(sourcePhotoUris.first(), sourcePhotoUris.first())
                    } else {
                        sourcePhotoUris
                    }
                    _channelVideoUploadProgress.value = 5
                    val slideshowRes = PhotoSlideshowMaker.generateSlideshowVideo(
                        context = appCtx,
                        photoUris = slideshowUris,
                        secondsPerPhoto = secondsPerPhoto.coerceIn(1.5f, 8f),
                        transition = transition,
                        audioUrl = audioSourceUri,
                        musicVolume = musicVolume,
                        onProgress = { pct ->
                            _channelVideoUploadProgress.value = (5 + pct * 0.30).toInt().coerceIn(5, 35)
                        }
                    )
                    if (slideshowRes.isFailure) {
                        _toastMessage.value = slideshowRes.exceptionOrNull()?.localizedMessage ?: "تعذر إنشاء مونتاج الصور"
                        return@launch
                    }
                    val renderedUri = slideshowRes.getOrThrow()
                    renderedUri.path?.let { p -> tempFilesToClean.add(File(p)) }
                    workingVideoUri = renderedUri
                    workingDurationSec = (slideshowUris.size * secondsPerPhoto).toLong().coerceIn(4L, 180L)
                } else if (workingVideoUri != null && videoSegments.isNotEmpty() && VideoSegmentMath.needsSegmentExport(videoSegments, videoDurationMs)) {
                    val segRes = VideoSegmentEditor.exportSelectedSegments(
                        context = appCtx,
                        sourceUri = workingVideoUri,
                        segments = videoSegments,
                        onProgress = { pct ->
                            _channelVideoUploadProgress.value = (3 + pct * 0.18).toInt().coerceIn(3, 21)
                        }
                    )
                    if (segRes.isFailure) {
                        _toastMessage.value = segRes.exceptionOrNull()?.localizedMessage ?: "تعذر قص أجزاء الفيديو"
                        return@launch
                    }
                    val segFile = segRes.getOrThrow()
                    tempFilesToClean.add(segFile)
                    workingVideoUri = Uri.fromFile(segFile)
                    val selDurMs = VideoSegmentMath.totalSelectedDurationMs(videoSegments).takeIf { it > 0L } ?: videoDurationMs
                    workingDurationSec = (selDurMs / 1000L).coerceAtLeast(3L)
                }

                val targetVideoUri = workingVideoUri ?: run {
                    _toastMessage.value = "يرجى اختيار فيديو أو صور للتجهيز"
                    return@launch
                }

                if (sourcePhotoUris.isEmpty() && audioSourceUri.isNotBlank()) {
                    val mixedRes = VideoAudioMixer.composeVideoIfNeeded(
                        context = appCtx,
                        inputVideoUri = targetVideoUri,
                        filterPreset = FaceFilterPreset.NONE,
                        audioUrl = audioSourceUri,
                        originalVolume = originalVolume,
                        musicVolume = musicVolume,
                        onProgress = { pct ->
                            _channelVideoUploadProgress.value = (22 + pct * 0.22).toInt().coerceIn(22, 44)
                        }
                    )
                    if (mixedRes.isSuccess) {
                        val mixedUri = mixedRes.getOrThrow()
                        if (mixedUri != targetVideoUri) {
                            mixedUri.path?.let { p -> tempFilesToClean.add(File(p)) }
                            workingVideoUri = mixedUri
                        }
                    }
                }

                val finalInputUri = workingVideoUri ?: targetVideoUri
                val measuredDurationSec = withContext(Dispatchers.IO) {
                    runCatching {
                        val retriever = MediaMetadataRetriever()
                        try {
                            retriever.setDataSource(appCtx, finalInputUri)
                            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                            (ms / 1000L).coerceAtLeast(1L)
                        } finally {
                            retriever.release()
                        }
                    }.getOrDefault(workingDurationSec)
                }
                val rawBytes = withContext(Dispatchers.IO) { readUriByteSize(appCtx, finalInputUri) }
                val compressedReport = VyoraVideoCompressor.compressForUpload(
                    context = appCtx,
                    inputUri = finalInputUri,
                    targetShortSide = VyoraVideoCompressor.CHANNEL_SHORT_SIDE_PX,
                    targetBitrateBps = VyoraVideoCompressor.CHANNEL_TARGET_BITRATE_BPS,
                    onProgress = { pct ->
                        _channelVideoUploadProgress.value = (45 + pct * 0.20).toInt().coerceIn(45, 65)
                    }
                ).getOrNull()
                compressedReport?.tempFile?.let { tempFilesToClean.add(it) }
                val uploadUri = compressedReport?.outputUri ?: finalInputUri

                var uploadedResult: UploadStatus.Completed? = null
                var failMsg: String? = null
                storageRepo.uploadVideoWithThumbnail(appCtx, currentUserId, uploadUri, null)
                    .collect { st ->
                        when (st) {
                            is UploadStatus.Progress -> {
                                _channelVideoUploadProgress.value = (65 + st.percent * 0.34).toInt().coerceIn(65, 99)
                            }
                            is UploadStatus.Completed -> uploadedResult = st
                            is UploadStatus.Failed -> failMsg = st.message
                        }
                    }

                val completed = uploadedResult
                if (completed == null) {
                    _toastMessage.value = failMsg ?: "تعذر رفع مشروع التجهيز"
                    return@launch
                }

                val nowMs = System.currentTimeMillis()
                val expiresAtMs = StorageGovernancePolicy.resolveContentDraftExpiresAtMs(nowMs)
                val registeredAssetId = if (!completed.wasDeduplicated) {
                    smartStorageRepo?.registerUploadedAsset(
                        classification = CloudFileClassification.CHANNEL_CONTENT_DRAFT_7D,
                        mediaUrl = completed.downloadUrl,
                        thumbnailUrl = completed.thumbnailUrl,
                        objectKey = completed.objectKey,
                        thumbnailObjectKey = completed.thumbnailObjectKey,
                        provider = completed.provider,
                        poolId = completed.poolId,
                        contentHash = completed.contentHash,
                        originalBytes = maxOf(rawBytes, completed.fileSizeBytes),
                        compressedBytes = completed.fileSizeBytes,
                        linkedEntityType = "channel_content_draft",
                        linkedChannelId = channel.id,
                        retainUntilMs = expiresAtMs,
                        expiresAtMs = expiresAtMs
                    )?.getOrNull().orEmpty()
                } else ""

                tv.saveChannelContentDraft(
                    channel = channel,
                    actor = actor,
                    title = title,
                    draftType = draftType,
                    mediaUrl = completed.downloadUrl,
                    thumbnailUrl = completed.thumbnailUrl,
                    audioUrl = audioSourceUri.takeIf { it.startsWith("https://") }.orEmpty(),
                    audioTitle = audioTitle,
                    durationSec = measuredDurationSec,
                    assetId = registeredAssetId
                ).onSuccess { savedDraft ->
                    if (registeredAssetId.isNotBlank()) {
                        runCatching {
                            com.google.firebase.firestore.FirebaseFirestore
                                .getInstance(appCtx.getString(R.string.firestore_database_id))
                                .collection("cloud_media_assets")
                                .document(registeredAssetId)
                                .update("linkedEntityId", savedDraft.id)
                        }
                    }
                    _toastMessage.value = "تم حفظ المشروع في تجهيز المحتوى لمدة 7 أيام ✓"
                    onDone()
                }.onFailure { err ->
                    if (!completed.wasDeduplicated) {
                        smartStorageRepo?.purgeMediaUrlsImmediately(
                            urls = listOf(completed.downloadUrl, completed.thumbnailUrl),
                            ownerUid = currentUserId,
                            isAdminActor = _isAdmin.value,
                            skipReferenceCheck = true
                        )
                    }
                    _toastMessage.value = err.localizedMessage ?: "تعذر حفظ المسودة"
                }
            } finally {
                tempFilesToClean.forEach { runCatching { it.delete() } }
                _isTvMediaUploading.value = false
                _channelVideoUploadProgress.value = 0
            }
        }
    }

    fun deleteChannelContentDraft(channelId: String, draftId: String) {
        val tv = channelRepo?.tv ?: return
        viewModelScope.launch {
            _isChannelBusy.value = true
            tv.deleteChannelContentDraftAndSnapshot(channelId, draftId)
                .onSuccess { deleted ->
                    if (deleted != null) {
                        smartStorageRepo?.purgeMediaUrlsImmediately(
                            urls = listOfNotNull(
                                deleted.mediaUrl.takeIf { it.startsWith("https://") },
                                deleted.thumbnailUrl.takeIf { it.startsWith("https://") }
                            ),
                            ownerUid = deleted.ownerUserId.ifBlank { currentUserId },
                            isAdminActor = _isAdmin.value
                        )
                    }
                    _toastMessage.value = "تم حذف المشروع وملفاته السحابية نهائياً ✓"
                }
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "تعذر حذف المسودة"
                }
            _isChannelBusy.value = false
        }
    }

    fun publishChannelContentDraftToChannel(
        channel: VyoraChannel,
        draft: ChannelContentDraft,
        scheduledStartAtMs: Long,
        allowConflictOverride: Boolean = false,
        onDone: () -> Unit = {}
    ) {
        val srcType = if (draft.durationSec <= ChannelMovieSourceType.SHORT_VIDEO_MAX_DURATION_SEC) {
            ChannelMovieSourceType.SHORT_VIDEO.key
        } else {
            ChannelMovieSourceType.CLOUD_UPLOADED.key
        }
        upsertChannelMovie(
            channel = channel,
            existingMovieId = null,
            title = draft.title,
            description = if (draft.audioTitle.isNotBlank()) "مونتاج القناة • صوت: ${draft.audioTitle}" else "مونتاج استوديو القناة",
            posterUrl = draft.thumbnailUrl,
            mediaUrl = draft.mediaUrl,
            backupMediaUrl = "",
            mediaKind = "program",
            sourceType = srcType,
            licenseAttribution = "VYORA Channel Content Studio",
            durationSec = draft.durationSec,
            scheduledStartAtMs = scheduledStartAtMs,
            scheduledEndAtMs = 0L,
            allowConflictOverride = allowConflictOverride,
            onDone = onDone
        )
    }

    fun clearAssembledMontage() {
        val oldFile = _assembledMontageResult.value?.outputFile
        _assembledMontageResult.value = null
        _montageRenderProgress.value = 0
        if (oldFile != null) {
            runCatching { if (oldFile.exists()) oldFile.delete() }
        }
    }

    fun assembleChannelMontage(
        context: Context,
        scenes: List<MontageSceneInput>,
        template: MontageStyleTemplate,
        credits: MontageCredits
    ) {
        if (_isMontageRendering.value) return
        if (scenes.isEmpty()) {
            _toastMessage.value = "يرجى إضافة مشهد واحد على الأقل للتجميع والمونتاج"
            return
        }
        val appCtx = context.applicationContext
        viewModelScope.launch {
            val previousFile = _assembledMontageResult.value?.outputFile
            _assembledMontageResult.value = null
            _isMontageRendering.value = true
            _montageRenderProgress.value = 0
            try {
                ChannelMontageRenderer.assembleAndExportMontage(
                    context = appCtx,
                    scenes = scenes,
                    template = template,
                    credits = credits,
                    onProgress = { pct -> _montageRenderProgress.value = pct }
                ).onSuccess { result ->
                    if (previousFile != null && previousFile.absolutePath != result.outputFile.absolutePath) {
                        runCatching { if (previousFile.exists()) previousFile.delete() }
                    }
                    _assembledMontageResult.value = result
                    _toastMessage.value = "تم إخراج وتجميع المونتاج الكامل بنجاح ✓"
                }.onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "تعذر تجميع فيديو المونتاج"
                }
            } finally {
                _isMontageRendering.value = false
            }
        }
    }

    fun saveAssembledMontageToPhone(
        context: Context,
        result: MontageRenderResult
    ) {
        val appCtx = context.applicationContext
        val creatorHandle = resolveCurrentProfile()?.username?.ifBlank { "vyora" } ?: "vyora"
        viewModelScope.launch {
            _isChannelBusy.value = true
            ChannelMontageRenderer.saveMontageFileToPhone(
                context = appCtx,
                sourceFile = result.outputFile,
                displayTitle = result.credits.resolvedTitle(),
                creatorUsername = creatorHandle
            ).onSuccess {
                _toastMessage.value = "تم حفظ الفيلم الممنتج بالعلامة المائية في معرض الهاتف (Movies/VYORA) ✓"
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "تعذر حفظ الفيلم على الهاتف"
            }
            _isChannelBusy.value = false
        }
    }

    fun saveDraftToPhone(
        context: Context,
        draft: ChannelContentDraft
    ) {
        val appCtx = context.applicationContext
        val creatorHandle = resolveCurrentProfile()?.username
            ?.takeIf { it.isNotBlank() }
            ?: draft.createdByName.ifBlank { "vyora" }
        viewModelScope.launch {
            _isChannelBusy.value = true
            ChannelMontageRenderer.downloadRemoteVideoAndSaveToPhone(
                context = appCtx,
                videoUrl = draft.mediaUrl,
                displayTitle = draft.title,
                creatorUsername = creatorHandle
            ).onSuccess {
                _toastMessage.value = "تم تنزيل وحفظ المشروع بالعلامة المائية في معرض الهاتف (Movies/VYORA) ✓"
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "تعذر حفظ المشروع على الهاتف"
            }
            _isChannelBusy.value = false
        }
    }

    fun keepAssembledMontageAsDraft(
        context: Context,
        channel: VyoraChannel,
        result: MontageRenderResult,
        onDone: () -> Unit = {}
    ) {
        val tv = channelRepo?.tv ?: return
        val actor = resolveCurrentProfile() ?: run {
            _toastMessage.value = "يرجى تسجيل الدخول أولاً"
            return
        }
        val appCtx = context.applicationContext
        viewModelScope.launch {
            _isTvMediaUploading.value = true
            _channelVideoUploadProgress.value = 0
            val tempFilesToClean = mutableListOf<File>()
            try {
                val rawUri = Uri.fromFile(result.outputFile)
                val rawBytes = withContext(Dispatchers.IO) { readUriByteSize(appCtx, rawUri) }
                val compressedReport = VyoraVideoCompressor.compressForUpload(
                    context = appCtx,
                    inputUri = rawUri,
                    targetShortSide = VyoraVideoCompressor.CHANNEL_SHORT_SIDE_PX,
                    targetBitrateBps = VyoraVideoCompressor.CHANNEL_TARGET_BITRATE_BPS,
                    onProgress = { pct ->
                        _channelVideoUploadProgress.value = (pct * 0.25).toInt().coerceIn(0, 25)
                    }
                ).getOrNull()
                compressedReport?.tempFile?.let { tempFilesToClean.add(it) }
                val uploadUri = compressedReport?.outputUri ?: rawUri

                var uploadedResult: UploadStatus.Completed? = null
                var failMsg: String? = null
                storageRepo.uploadVideoWithThumbnail(appCtx, currentUserId, uploadUri, null)
                    .collect { st ->
                        when (st) {
                            is UploadStatus.Progress -> {
                                _channelVideoUploadProgress.value = (25 + st.percent * 0.74).toInt().coerceIn(25, 99)
                            }
                            is UploadStatus.Completed -> uploadedResult = st
                            is UploadStatus.Failed -> failMsg = st.message
                        }
                    }

                val completed = uploadedResult
                if (completed == null) {
                    _toastMessage.value = failMsg ?: "تعذر رفع المونتاج إلى قسم المونتاج"
                    return@launch
                }

                val nowMs = System.currentTimeMillis()
                val expiresAtMs = StorageGovernancePolicy.resolveContentDraftExpiresAtMs(nowMs)
                val registeredAssetId = if (!completed.wasDeduplicated) {
                    smartStorageRepo?.registerUploadedAsset(
                        classification = CloudFileClassification.CHANNEL_CONTENT_DRAFT_7D,
                        mediaUrl = completed.downloadUrl,
                        thumbnailUrl = completed.thumbnailUrl,
                        objectKey = completed.objectKey,
                        thumbnailObjectKey = completed.thumbnailObjectKey,
                        provider = completed.provider,
                        poolId = completed.poolId,
                        contentHash = completed.contentHash,
                        originalBytes = maxOf(rawBytes, completed.fileSizeBytes),
                        compressedBytes = completed.fileSizeBytes,
                        linkedEntityType = "channel_content_draft",
                        linkedChannelId = channel.id,
                        retainUntilMs = expiresAtMs,
                        expiresAtMs = expiresAtMs
                    )?.getOrNull().orEmpty()
                } else ""

                tv.saveChannelContentDraft(
                    channel = channel,
                    actor = actor,
                    title = result.credits.resolvedTitle(),
                    draftType = "assembled_montage",
                    mediaUrl = completed.downloadUrl,
                    thumbnailUrl = completed.thumbnailUrl,
                    audioUrl = "",
                    audioTitle = result.template.localizedLabel(true),
                    durationSec = result.durationSec,
                    assetId = registeredAssetId
                ).onSuccess { savedDraft ->
                    if (registeredAssetId.isNotBlank()) {
                        runCatching {
                            com.google.firebase.firestore.FirebaseFirestore
                                .getInstance(appCtx.getString(R.string.firestore_database_id))
                                .collection("cloud_media_assets")
                                .document(registeredAssetId)
                                .update("linkedEntityId", savedDraft.id)
                        }
                    }
                    _toastMessage.value = "تم الاحتفاظ بالفيلم في قسم المونتاج لمدة 7 أيام قبل الحذف ✓"
                    onDone()
                }.onFailure { err ->
                    if (!completed.wasDeduplicated) {
                        smartStorageRepo?.purgeMediaUrlsImmediately(
                            urls = listOf(completed.downloadUrl, completed.thumbnailUrl),
                            ownerUid = currentUserId,
                            isAdminActor = _isAdmin.value,
                            skipReferenceCheck = true
                        )
                    }
                    _toastMessage.value = err.localizedMessage ?: "تعذر حفظ الفيلم في قسم المونتاج"
                }
            } finally {
                tempFilesToClean.forEach { runCatching { it.delete() } }
                _isTvMediaUploading.value = false
                _channelVideoUploadProgress.value = 0
            }
        }
    }

    fun publishAssembledMontageToBroadcast(
        context: Context,
        channel: VyoraChannel,
        result: MontageRenderResult,
        scheduledStartAtMs: Long,
        allowConflictOverride: Boolean = false,
        onDone: () -> Unit = {}
    ) {
        val creditsSummary = buildString {
            append("${result.template.localizedLabel(true)} • ${MontageCredits.MANDATORY_INTRO_OPENING}")
            val lines = result.credits.buildIntroCreditLines()
            if (lines.isNotEmpty()) {
                append("\n")
                append(lines.joinToString(" • ") { "${it.first}: ${it.second}" })
            }
        }.take(600)

        uploadCloudVideoAndScheduleMovie(
            context = context,
            channel = channel,
            title = result.credits.resolvedTitle(),
            description = creditsSummary,
            videoUri = Uri.fromFile(result.outputFile),
            coverUri = null,
            sourceType = ChannelMovieSourceType.CLOUD_UPLOADED.key,
            scheduledStartAtMs = scheduledStartAtMs,
            allowConflictOverride = allowConflictOverride,
            onDone = onDone
        )
    }

    private fun readUriByteSize(context: Context, uri: Uri): Long {
        if (uri.scheme == "file") {
            return uri.path?.let { File(it).takeIf(File::exists)?.length() } ?: 0L
        }
        return runCatching {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)?.use { c ->
                val idx = c.getColumnIndex(android.provider.OpenableColumns.SIZE)
                if (idx >= 0 && c.moveToFirst()) c.getLong(idx) else null
            } ?: context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
            ?: 0L
        }.getOrDefault(0L).coerceAtLeast(0L)
    }

    fun adminSeedDemoContent(
        selectedCategories: Set<String>,
        videosPerCategory: Int = 3,
        includeUsers: Boolean = true
    ) {
        if (!_isAdmin.value && !_adminAccess.value.hasAccess) return
        if (_isDemoSeedBusy.value) return
        if (selectedCategories.isEmpty()) {
            _toastMessage.value = appContext?.getString(R.string.admin_demo_seed_pick_category_toast)
                ?: "اختر قسم محتوى واحداً على الأقل"
            return
        }
        viewModelScope.launch {
            _isDemoSeedBusy.value = true
            try {
                walletAdminRepo.seedDemoContent(
                    selectedCategories = selectedCategories,
                    videosPerCategory = videosPerCategory,
                    includeUsers = includeUsers
                ).onSuccess { report ->
                    _feedRefreshTrigger.value += 1
                    val msg = appContext?.getString(
                        R.string.admin_demo_seed_success_summary,
                        report.videosWritten,
                        report.usersWritten
                    ) ?: "تم ضخ ${report.videosWritten} فيديو و ${report.usersWritten} حساب تجريبي بنجاح (بدون استهلاك التخزين) ✓"
                    _lastDemoSeedSummary.value = msg
                    _toastMessage.value = msg
                }.onFailure { err ->
                    val errMsg = err.localizedMessage ?: "تعذر ضخ البيانات التجريبية"
                    _lastDemoSeedSummary.value = errMsg
                    _toastMessage.value = errMsg
                }
            } finally {
                _isDemoSeedBusy.value = false
            }
        }
    }

    fun adminClearDemoContent() {
        if (!_isAdmin.value && !_adminAccess.value.hasAccess) return
        if (_isDemoSeedBusy.value) return
        viewModelScope.launch {
            _isDemoSeedBusy.value = true
            try {
                walletAdminRepo.clearSeededDemoContent().onSuccess { report ->
                    _feedRefreshTrigger.value += 1
                    val msg = appContext?.getString(
                        R.string.admin_demo_clear_success_summary,
                        report.videosDeleted,
                        report.usersDeleted
                    ) ?: "تمت إزالة ${report.videosDeleted} فيديو و ${report.usersDeleted} حساب تجريبي ✓"
                    _lastDemoSeedSummary.value = msg
                    _toastMessage.value = msg
                }.onFailure { err ->
                    val errMsg = err.localizedMessage ?: "تعذر حذف البيانات التجريبية"
                    _lastDemoSeedSummary.value = errMsg
                    _toastMessage.value = errMsg
                }
            } finally {
                _isDemoSeedBusy.value = false
            }
        }
    }

    companion object {
        const val TAG = "VyoraAppVM"
    }
}
