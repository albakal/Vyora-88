package com.example.ui.admin

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.ChannelAd
import com.example.data.model.ChannelMovie
import com.example.data.model.ChannelMovieSourceType
import com.example.data.model.ChannelMovieStatus
import com.example.data.model.ChannelPayoutRequest
import com.example.data.model.ChannelRevenueCalculator
import com.example.data.model.VyoraChannel
import com.example.data.remote.FreeCinemaCatalogService
import com.example.data.remote.LicensedMovieItem
import com.example.ui.VyoraAppViewModel
import com.example.ui.channels.ChannelAdEditorDialog
import com.example.ui.channels.ChannelMovieScheduleDialog
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminChannelGovernanceDialog(
    channel: VyoraChannel,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        canManageNewsTicker: Boolean,
        tickerBlockedByAdmin: Boolean,
        canUseEncryption: Boolean,
        canRunAds: Boolean,
        canUploadMovies: Boolean,
        isSuspendedByAdmin: Boolean,
        suspensionReason: String
    ) -> Unit
) {
    val tokens = VyoraTheme.tokens
    var canTicker by remember { mutableStateOf(channel.canManageNewsTicker) }
    var blockTicker by remember { mutableStateOf(channel.tickerBlockedByAdmin) }
    var canEncrypt by remember { mutableStateOf(channel.canUseEncryption) }
    var canAds by remember { mutableStateOf(channel.canRunAds) }
    var canMovies by remember { mutableStateOf(channel.canUploadMovies) }
    var suspended by remember { mutableStateOf(channel.isSuspendedByAdmin) }
    var reason by remember { mutableStateOf(channel.suspensionReason) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = { Text("صلاحيات وإشراف: ${channel.name}", fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn(
                modifier = Modifier.height(340.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    GovernanceSwitchRow("السماح بإدارة شريط الأخبار", canTicker) { canTicker = it }
                    GovernanceSwitchRow("حجب شريط الأخبار إجبارياً", blockTicker) { blockTicker = it }
                    GovernanceSwitchRow("السماح بتشفير القناة واشتراكاتها", canEncrypt) { canEncrypt = it }
                    GovernanceSwitchRow("السماح بإعلانات القناة", canAds) { canAds = it }
                    GovernanceSwitchRow("السماح برفع أفلام وفيديوهات", canMovies) { canMovies = it }
                    GovernanceSwitchRow("إيقاف / تعليق القناة إدارياً", suspended) { suspended = it }
                    if (suspended || reason.isNotBlank()) {
                        OutlinedTextField(
                            value = reason,
                            onValueChange = { reason = it },
                            label = { Text("سبب الإيقاف (يظهر لصاحب القناة والمشاهدين)") },
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                onClick = {
                    onSave(canTicker, blockTicker, canEncrypt, canAds, canMovies, suspended, reason)
                },
                colors = ButtonDefaults.buttonColors(containerColor = tokens.primary, contentColor = tokens.onPrimary),
                modifier = Modifier.height(48.dp).testTag("admin_governance_save_btn")
            ) {
                Text(vString(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(vString(R.string.dismiss)) }
        }
    )
}

@Composable
private fun GovernanceSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun AdminChannelPayoutReviewDialog(
    payout: ChannelPayoutRequest,
    approve: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (note: String) -> Unit
) {
    val tokens = VyoraTheme.tokens
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = {
            Text(
                text = if (approve) "تأكيد صرف أرباح القناة" else "رفض طلب الصرف",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${payout.pointsRequested} نقطة ($${payout.amountUsd}) عبر ${payout.method}")
                Text("البيانات: ${payout.accountDetails}", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("ملاحظة الإدارة (اختياري)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                onClick = { onConfirm(note) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (approve) tokens.primary else CrimsonError,
                    contentColor = if (approve) tokens.onPrimary else MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.height(48.dp)
            ) {
                Text(if (approve) "اعتماد الصرف" else "رفض وإرجاع النقاط")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(vString(R.string.dismiss)) }
        }
    )
}

@Composable
fun AdminChannelScheduleManagerDialog(
    channel: VyoraChannel,
    viewModel: VyoraAppViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val tokens = VyoraTheme.tokens
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl

    val movies by remember(channel.id) { viewModel.observeChannelMovies(channel.id) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val channelAds by remember(channel.id) { viewModel.observeChannelAds(channel.id, includeInactive = true) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val adminSettings by viewModel.adminSettings.collectAsStateWithLifecycle()
    val cinemaCatalog by viewModel.freeCinemaCatalog.collectAsStateWithLifecycle()
    val isSearchingCinema by viewModel.isSearchingCinema.collectAsStateWithLifecycle()
    val isUploading by viewModel.isTvMediaUploading.collectAsStateWithLifecycle()
    val uploadProgress by viewModel.channelVideoUploadProgress.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var kindFilter by remember { mutableStateOf("all") }
    var pendingLicensedPick by remember { mutableStateOf<LicensedMovieItem?>(null) }
    var pendingCustomSlotType by remember { mutableStateOf<String?>(null) }
    var pendingLocalVideoUri by remember { mutableStateOf<Uri?>(null) }
    var editingMovie by remember { mutableStateOf<ChannelMovie?>(null) }
    var showChannelAdsSection by remember { mutableStateOf(false) }
    var showCreateChannelAdDialog by remember { mutableStateOf(false) }
    var editingChannelAd by remember { mutableStateOf<ChannelAd?>(null) }

    val conflictsMap = remember(movies) {
        ChannelRevenueCalculator.findConflictingItemsMap(movies)
    }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pendingLocalVideoUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = vString(R.string.admin_channel_schedule_dialog_title, channel.name),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            LazyColumn(
                modifier = Modifier.height(470.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = { pendingCustomSlotType = ChannelMovieSourceType.LIVE_STREAM_LINK.key },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = MaterialTheme.colorScheme.onPrimary),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("admin_sched_add_live_link_btn")
                        ) {
                            Icon(Icons.Filled.LiveTv, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(vString(R.string.vyora_tv_add_live_link_slot_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { pendingCustomSlotType = ChannelMovieSourceType.PROGRAM.key },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("admin_sched_add_program_btn")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(vString(R.string.vyora_tv_add_program_slot_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        enabled = !isUploading,
                        onClick = {
                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_sched_upload_video_btn")
                    ) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(vString(R.string.admin_upload_cloud_video_btn))
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { showChannelAdsSection = !showChannelAdsSection },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_sched_channel_ads_toggle_btn")
                    ) {
                        Icon(Icons.Filled.Campaign, contentDescription = null, tint = AmberGold, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(vString(R.string.admin_channel_ads_btn, channelAds.size), fontWeight = FontWeight.Bold)
                    }
                }

                if (showChannelAdsSection) {
                    item {
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = AmberGold.copy(alpha = 0.08f)),
                            border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.4f))
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { showCreateChannelAdDialog = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primary, contentColor = tokens.onPrimary),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_add_channel_ad_btn")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("إضافة إعلان للقناة", fontWeight = FontWeight.Bold)
                                }
                                if (channelAds.isEmpty()) {
                                    Text(
                                        text = vString(R.string.vyora_tv_channel_ads_empty),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    channelAds.forEach { ad ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(ad.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(
                                                    text = "${ad.resolvedPlacement().label(isArabic)} • ${if (ad.isActive) "نشط" else "موقوف"}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (ad.isActive) EmeraldLive else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            IconButton(onClick = { editingChannelAd = ad }, modifier = Modifier.size(44.dp)) {
                                                Icon(Icons.Filled.Edit, contentDescription = "Edit ad")
                                            }
                                            IconButton(
                                                onClick = { viewModel.deleteChannelAd(channel.id, ad.id) },
                                                modifier = Modifier.size(44.dp)
                                            ) {
                                                Icon(Icons.Filled.Delete, contentDescription = vString(R.string.delete), tint = CrimsonError)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Text(vString(R.string.vyora_tv_free_library_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                        val filters = listOf(
                            "all" to R.string.vyora_tv_library_filter_all,
                            "arabic_movie" to R.string.vyora_tv_library_filter_ar_movies,
                            "foreign_movie" to R.string.vyora_tv_library_filter_en_movies,
                            "arabic_series" to R.string.vyora_tv_library_filter_ar_series,
                            "foreign_series" to R.string.vyora_tv_library_filter_en_series
                        )
                        items(filters, key = { it.first }) { (key, labelRes) ->
                            FilterChip(
                                selected = kindFilter == key,
                                onClick = {
                                    kindFilter = key
                                    viewModel.searchFreeCinemaLibrary(searchQuery, key)
                                },
                                label = { Text(vString(labelRes)) }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = { Text(vString(R.string.vyora_tv_library_search_hint)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { viewModel.searchFreeCinemaLibrary(searchQuery, kindFilter) },
                            modifier = Modifier.height(48.dp)
                        ) {
                            if (isSearchingCinema) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            else Icon(Icons.Filled.Search, contentDescription = vString(R.string.search_hint))
                        }
                    }
                }

                val filteredCatalog = cinemaCatalog.filter {
                    FreeCinemaCatalogService.matchesCategoryOrKindFilter(it, kindFilter)
                }
                items(filteredCatalog.take(14), key = { "adm_lib_${it.id}" }) { item ->
                    Card(shape = MaterialTheme.shapes.medium, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AsyncImage(
                                model = FreeCinemaCatalogService.resolveWorkingPosterUrl(item.posterUrl),
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${if (item.mediaKind == "series") vString(R.string.vyora_tv_library_filter_series) else vString(R.string.vyora_tv_library_filter_movies)} • ${item.durationSec / 60} د",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = { pendingLicensedPick = item },
                                modifier = Modifier.height(44.dp).testTag("admin_sched_pick_${item.id}")
                            ) {
                                Text(vString(R.string.vyora_tv_schedule_action))
                            }
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = vString(R.string.vyora_tv_organized_schedule_title, movies.size),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (conflictsMap.isNotEmpty()) {
                            Text(
                                text = vString(R.string.vyora_tv_conflicts_badge, conflictsMap.size),
                                style = MaterialTheme.typography.labelMedium,
                                color = CrimsonError,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                items(movies, key = { "adm_mov_${it.id}" }) { mov ->
                    val itemConflicts = conflictsMap[mov.id].orEmpty()
                    val hasConflict = itemConflicts.isNotEmpty()
                    val dayFmt = remember(mov.scheduledStartAtMs) {
                        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(mov.scheduledStartAtMs))
                    }
                    val rangeFmt = remember(mov.scheduledStartAtMs, mov.scheduledEndAtMs, mov.durationSec) {
                        val f = SimpleDateFormat("HH:mm", Locale.getDefault())
                        "${f.format(Date(mov.scheduledStartAtMs))} → ${f.format(Date(mov.effectiveEndAtMs()))}"
                    }
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = if (hasConflict) CrimsonError.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface
                        ),
                        border = if (hasConflict) BorderStroke(1.2.dp, CrimsonError) else null
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (mov.posterUrl.startsWith("https://")) {
                                    AsyncImage(
                                        model = FreeCinemaCatalogService.resolveWorkingPosterUrl(mov.posterUrl),
                                        contentDescription = mov.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp))
                                    )
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (hasConflict) CrimsonError.copy(alpha = 0.15f) else tokens.primary.copy(alpha = 0.14f),
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (mov.resolvedSourceType() == ChannelMovieSourceType.LIVE_STREAM_LINK ||
                                                    mov.resolvedSourceType() == ChannelMovieSourceType.LIVE_INAPP
                                                ) Icons.Filled.LiveTv else Icons.Filled.Movie,
                                                contentDescription = null,
                                                tint = if (hasConflict) CrimsonError else tokens.secondary
                                            )
                                        }
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mov.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = "$dayFmt • $rangeFmt",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.secondary
                                    )
                                    Text(
                                        text = "${mov.resolvedSourceType().label(isArabic)} • ${mov.resolvedStatus().label(isArabic)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (hasConflict || mov.resolvedStatus() == ChannelMovieStatus.STOPPED_FOR_LIVE) {
                                            CrimsonError
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                                IconButton(onClick = { editingMovie = mov }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Edit schedule")
                                }
                                IconButton(
                                    onClick = { viewModel.cancelOrDeleteChannelMovie(channel.id, mov.id, deletePermanently = true) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = vString(R.string.delete), tint = CrimsonError)
                                }
                            }
                            if (hasConflict) {
                                val firstConf = itemConflicts.first()
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Filled.Warning, contentDescription = null, tint = CrimsonError, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = "تداخل مع «${firstConf.existingItem.title}» (${firstConf.overlapMinutes} د)" +
                                            if (mov.adminConflictOverride) " • تجاوز إداري" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CrimsonError,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(vString(R.string.dismiss))
            }
        }
    )

    pendingLicensedPick?.let { pick ->
        val suggestedStart = remember(movies) {
            movies.maxOfOrNull { it.effectiveEndAtMs() }
                ?.coerceAtLeast(System.currentTimeMillis() + 5_000L)
                ?: (System.currentTimeMillis() + 5_000L)
        }
        ChannelMovieScheduleDialog(
            initialTitle = pick.title,
            initialDescription = pick.description,
            initialDurationSec = pick.durationSec,
            initialStartMs = suggestedStart,
            initialSourceType = ChannelMovieSourceType.EXTERNAL_LICENSED.key,
            initialMediaUrl = pick.mediaUrl,
            initialMediaKind = pick.mediaKind,
            existingSchedule = movies,
            isAdminActor = true,
            allowTypeSelection = false,
            isShortVideoOnly = false,
            hasLocalVideoUri = false,
            isUploading = false,
            uploadProgress = 0,
            onDismiss = { pendingLicensedPick = null },
            onConfirm = { payload ->
                viewModel.upsertChannelMovie(
                    channel = channel,
                    existingMovieId = null,
                    title = payload.title,
                    description = payload.description,
                    posterUrl = pick.posterUrl,
                    mediaUrl = pick.mediaUrl,
                    backupMediaUrl = payload.backupMediaUrl,
                    mediaKind = pick.mediaKind,
                    sourceType = ChannelMovieSourceType.EXTERNAL_LICENSED.key,
                    licenseAttribution = pick.licenseAttribution,
                    durationSec = payload.durationSec,
                    scheduledStartAtMs = payload.startAtMs,
                    scheduledEndAtMs = payload.endAtMs,
                    allowConflictOverride = payload.allowConflictOverride,
                    onDone = { pendingLicensedPick = null }
                )
            }
        )
    }

    pendingCustomSlotType?.let { slotType ->
        val suggestedStart = remember(movies) {
            movies.maxOfOrNull { it.effectiveEndAtMs() }
                ?.coerceAtLeast(System.currentTimeMillis() + 10_000L)
                ?: (System.currentTimeMillis() + 10_000L)
        }
        ChannelMovieScheduleDialog(
            initialTitle = "",
            initialDescription = "",
            initialDurationSec = 3600L,
            initialStartMs = suggestedStart,
            initialSourceType = slotType,
            initialMediaKind = if (slotType == ChannelMovieSourceType.PROGRAM.key) "program" else "live",
            existingSchedule = movies,
            isAdminActor = true,
            allowTypeSelection = true,
            isShortVideoOnly = false,
            hasLocalVideoUri = false,
            isUploading = false,
            uploadProgress = 0,
            onDismiss = { pendingCustomSlotType = null },
            onConfirm = { payload ->
                viewModel.upsertChannelMovie(
                    channel = channel,
                    existingMovieId = null,
                    title = payload.title,
                    description = payload.description,
                    posterUrl = "",
                    mediaUrl = payload.mediaUrl,
                    backupMediaUrl = payload.backupMediaUrl,
                    mediaKind = payload.mediaKind,
                    sourceType = payload.sourceType,
                    licenseAttribution = "VYORA TV Admin Schedule",
                    durationSec = payload.durationSec,
                    scheduledStartAtMs = payload.startAtMs,
                    scheduledEndAtMs = payload.endAtMs,
                    allowConflictOverride = payload.allowConflictOverride,
                    onDone = { pendingCustomSlotType = null }
                )
            }
        )
    }

    pendingLocalVideoUri?.let { uri ->
        val suggestedStart = remember(movies) {
            movies.maxOfOrNull { it.effectiveEndAtMs() }
                ?.coerceAtLeast(System.currentTimeMillis() + 15_000L)
                ?: (System.currentTimeMillis() + 15_000L)
        }
        ChannelMovieScheduleDialog(
            initialTitle = "",
            initialDescription = "",
            initialDurationSec = 900L,
            initialStartMs = suggestedStart,
            initialSourceType = ChannelMovieSourceType.CLOUD_UPLOADED.key,
            existingSchedule = movies,
            isAdminActor = true,
            allowTypeSelection = false,
            isShortVideoOnly = false,
            hasLocalVideoUri = true,
            isUploading = isUploading,
            uploadProgress = uploadProgress,
            onDismiss = { if (!isUploading) pendingLocalVideoUri = null },
            onConfirm = { payload ->
                viewModel.uploadCloudVideoAndScheduleMovie(
                    context = context,
                    channel = channel,
                    title = payload.title,
                    description = payload.description,
                    videoUri = uri,
                    coverUri = null,
                    sourceType = payload.sourceType,
                    scheduledStartAtMs = payload.startAtMs,
                    allowConflictOverride = payload.allowConflictOverride,
                    onDone = { pendingLocalVideoUri = null }
                )
            }
        )
    }

    editingMovie?.let { targetMov ->
        ChannelMovieScheduleDialog(
            initialTitle = targetMov.title,
            initialDescription = targetMov.description,
            initialDurationSec = targetMov.durationSec,
            initialStartMs = targetMov.scheduledStartAtMs,
            initialEndMs = targetMov.effectiveEndAtMs(),
            initialSourceType = targetMov.sourceType,
            initialMediaUrl = targetMov.mediaUrl,
            initialBackupMediaUrl = targetMov.backupMediaUrl,
            initialMediaKind = targetMov.mediaKind,
            editingItemId = targetMov.id,
            existingSchedule = movies,
            isAdminActor = true,
            allowTypeSelection = true,
            isShortVideoOnly = false,
            hasLocalVideoUri = false,
            isUploading = false,
            uploadProgress = 0,
            onDismiss = { editingMovie = null },
            onConfirm = { payload ->
                viewModel.upsertChannelMovie(
                    channel = channel,
                    existingMovieId = targetMov.id,
                    title = payload.title,
                    description = payload.description,
                    posterUrl = targetMov.posterUrl,
                    mediaUrl = payload.mediaUrl.ifBlank { targetMov.mediaUrl },
                    backupMediaUrl = payload.backupMediaUrl,
                    mediaKind = payload.mediaKind,
                    sourceType = payload.sourceType,
                    licenseAttribution = targetMov.licenseAttribution,
                    durationSec = payload.durationSec,
                    scheduledStartAtMs = payload.startAtMs,
                    scheduledEndAtMs = payload.endAtMs,
                    allowConflictOverride = payload.allowConflictOverride,
                    onDone = { editingMovie = null }
                )
            }
        )
    }

    if (showCreateChannelAdDialog || editingChannelAd != null) {
        ChannelAdEditorDialog(
            initial = editingChannelAd,
            settings = adminSettings,
            isArabic = isArabic,
            isUploading = isUploading,
            onDismiss = {
                showCreateChannelAdDialog = false
                editingChannelAd = null
            },
            onSave = { t, body, mType, mUri, existUrl, plc, cta, sMs, eMs, dispSec, maxRep, intSec, act, share ->
                viewModel.uploadChannelAdMediaAndSave(
                    channel = channel,
                    existingAd = editingChannelAd,
                    title = t,
                    bodyText = body,
                    mediaType = mType,
                    mediaUri = mUri,
                    existingMediaUrl = existUrl,
                    placement = plc,
                    ctaUrl = cta,
                    startAtMs = sMs,
                    endAtMs = eMs,
                    displayDurationSec = dispSec,
                    maxRepeats = maxRep,
                    repeatIntervalSec = intSec,
                    isActive = act,
                    ownerSharePercent = share,
                    onDone = {
                        showCreateChannelAdDialog = false
                        editingChannelAd = null
                    }
                )
            }
        )
    }
}
