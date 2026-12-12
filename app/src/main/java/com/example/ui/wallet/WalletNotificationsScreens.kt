package com.example.ui.wallet

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCard
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LiveTv
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.earn.EarnLogic
import com.example.media.LocalNotificationHelper
import com.example.ui.LedgerSyncState
import com.example.ui.VyoraAppViewModel
import com.example.ui.components.VyoraAvatar
import com.example.ui.components.VyoraEmptyState
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AppThemeCatalog
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VerifiedBlue
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.VyoraThemeIcon
import com.example.ui.theme.VyoraThemeIconKind
import com.example.ui.theme.vString
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.ceil

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletScreen(
    viewModel: VyoraAppViewModel,
    openTopUpInitially: Boolean = false,
    openVerifyInitially: Boolean = false,
    onBack: () -> Unit,
    onOpenEarnWithUs: () -> Unit = {},
    onOpenChannelDetail: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val tokens = VyoraTheme.tokens
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val wallet by viewModel.wallet.collectAsStateWithLifecycle()
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val withdrawals by viewModel.myWithdrawals.collectAsStateWithLifecycle()
    val myTopUps by viewModel.myTopUpRequests.collectAsStateWithLifecycle()
    val settings by viewModel.adminSettings.collectAsStateWithLifecycle()
    val currentUserProfile by viewModel.currentUserProfile.collectAsStateWithLifecycle()
    val isAccountActionBusy by viewModel.isAccountActionBusy.collectAsStateWithLifecycle()
    val isGatewayBusy by viewModel.isGatewayBusy.collectAsStateWithLifecycle()
    val activeGatewayOrder by viewModel.activeGatewayOrder.collectAsStateWithLifecycle()
    val ledgerSyncState by viewModel.ledgerSyncState.collectAsStateWithLifecycle()
    val pendingChannelPurchase by viewModel.pendingChannelPurchase.collectAsStateWithLifecycle()
    val isChannelBusy by viewModel.isChannelBusy.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    val safePoints = (wallet?.points ?: 0L).coerceAtLeast(0L)
    val safeBalanceUsd = (wallet?.balanceUsd ?: 0.0).coerceAtLeast(0.0)
    val safeTotalEarnedUsd = (wallet?.totalEarnedUsd ?: 0.0).coerceAtLeast(0.0)
    val verifyFeePts = settings.verificationFeePoints.coerceIn(1L, 1_000_000L)
    val verifyFeeUsd = Math.round(verifyFeePts * settings.pointValueUsd.coerceIn(0.0001, 1.0) * 100.0) / 100.0
    val verifyFeeEgp = settings.egpForPoints(verifyFeePts)
    val isVerifiedAccount = currentUserProfile?.isVerified == true
    val showVerifyCard = openVerifyInitially || !isVerifiedAccount
    val isProgrammaticGatewayReady = settings.paymentGatewayEnabled && settings.resolvedPaymentWorkerBaseUrl().isNotBlank()
    val hasPendingChannelCard = pendingChannelPurchase != null

    LaunchedEffect(Unit) {
        viewModel.refreshAccountingSync()
    }
    LaunchedEffect(openTopUpInitially, openVerifyInitially, showVerifyCard, hasPendingChannelCard) {
        val pendingOffset = if (hasPendingChannelCard) 1 else 0
        if (hasPendingChannelCard && !openVerifyInitially) {
            listState.animateScrollToItem(1)
        } else if (openVerifyInitially) {
            listState.animateScrollToItem(1 + pendingOffset)
        } else if (openTopUpInitially) {
            listState.animateScrollToItem((if (showVerifyCard) 2 else 1) + pendingOffset)
        }
    }

    val methods = listOf("PayPal", "Vodafone Cash", "Bank Transfer", "USDT")
    var amountInput by remember { mutableStateOf("") }
    var selectedMethod by remember { mutableStateOf(methods.first()) }
    var accountDetails by remember { mutableStateOf("") }

    var showTopUpCard by remember(openTopUpInitially, openVerifyInitially) { mutableStateOf(true) }
    var topUpMethod by remember(isProgrammaticGatewayReady) {
        mutableStateOf(if (isProgrammaticGatewayReady) "instant_gateway" else "vodafone_cash")
    }
    var gatewayChannel by remember { mutableStateOf("card") }
    var topUpAmountEgp by remember { mutableStateOf("100") }
    var topUpReference by remember { mutableStateOf("") }

    LaunchedEffect(pendingChannelPurchase?.channelName, pendingChannelPurchase?.pricePoints, safePoints) {
        val draft = pendingChannelPurchase ?: return@LaunchedEffect
        val missingPts = (draft.pricePoints - safePoints).coerceAtLeast(0L)
        if (missingPts > 0L) {
            val missingEgp = ceil(settings.egpForPoints(missingPts)).toInt().coerceAtLeast(10)
            topUpAmountEgp = missingEgp.toString()
            showTopUpCard = true
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(vString(R.string.wallet_earnings)) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("wallet_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Brush.linearGradient(tokens.accentGradient))
                        .background(Color.Black.copy(alpha = if (tokens.isDark) 0.28f else 0.18f))
                        .padding(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                VyoraThemeIcon(
                                    kind = VyoraThemeIconKind.WALLET,
                                    contentDescription = null,
                                    size = 24.dp,
                                    isSelected = true,
                                    tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) Color.White else null
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = vString(R.string.wallet_earnings),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.2f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    VyoraThemeIcon(
                                        kind = VyoraThemeIconKind.EARN,
                                        contentDescription = null,
                                        size = 18.dp,
                                        isSelected = true,
                                        tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) AmberGold else null
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "$safePoints ${vString(R.string.points_balance)}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = vString(R.string.usd_balance),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                                Text(
                                    text = String.format(Locale.US, "$%.2f", safeBalanceUsd),
                                    style = MaterialTheme.typography.displaySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Total Earned",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                                Text(
                                    text = String.format(Locale.US, "$%.2f", safeTotalEarnedUsd),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }

                        Text(
                            text = "1 pt = ${String.format(Locale.US, "$%.4f", settings.pointValueUsd)}  •  1 USD = ${String.format(Locale.US, "%.1f", settings.usdToEgpRate)} EGP",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                        Text(
                            text = vString(R.string.min_withdrawal_note, settings.minWithdrawalUsd),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            pendingChannelPurchase?.let { draft ->
                item(key = "pending_channel_purchase_card") {
                    val hasEnoughForChannel = safePoints >= draft.pricePoints
                    val missingChannelPts = (draft.pricePoints - safePoints).coerceAtLeast(0L)
                    val priceEgp = settings.egpForPoints(draft.pricePoints)
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = tokens.secondary.copy(alpha = 0.14f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("wallet_pending_channel_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Radio,
                                        contentDescription = vString(R.string.channels_wallet_pending_title),
                                        tint = tokens.secondary
                                    )
                                    Column {
                                        Text(
                                            text = vString(R.string.channels_wallet_pending_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = draft.channelName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = tokens.secondary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = { viewModel.clearPendingChannelPurchase() },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(vString(R.string.dismiss))
                                }
                            }

                            Text(
                                text = vString(
                                    R.string.channels_wallet_pending_cost,
                                    draft.pricePoints.toInt(),
                                    priceEgp
                                ) + " • " + vString(
                                    if (draft.durationMonths <= 6) R.string.channel_duration_6m_title
                                    else R.string.channel_duration_12m_title
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (!hasEnoughForChannel) {
                                val missingEgp = ceil(settings.egpForPoints(missingChannelPts)).toInt().coerceAtLeast(10)
                                Text(
                                    text = vString(R.string.channels_wallet_insufficient_msg, missingChannelPts.toInt()),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CrimsonError,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Button(
                                    onClick = {
                                        topUpAmountEgp = missingEgp.toString()
                                        showTopUpCard = true
                                        scope.launch {
                                            listState.animateScrollToItem(if (showVerifyCard) 3 else 2)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = tokens.secondary,
                                        contentColor = tokens.onSecondary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("wallet_pending_channel_topup_btn")
                                ) {
                                    Icon(Icons.Filled.AddCard, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(vString(R.string.wallet_topup_title), fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Button(
                                    enabled = !isChannelBusy,
                                    onClick = {
                                        viewModel.completePendingChannelPurchase(
                                            onSuccess = { createdChannelId ->
                                                onOpenChannelDetail(createdChannelId)
                                            },
                                            onInsufficientBalance = { missing ->
                                                val missingEgp = ceil(settings.egpForPoints(missing)).toInt().coerceAtLeast(10)
                                                topUpAmountEgp = missingEgp.toString()
                                                showTopUpCard = true
                                            }
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = EmeraldLive,
                                        contentColor = Color.Black
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("wallet_confirm_channel_purchase_btn")
                                ) {
                                    if (isChannelBusy) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = Color.Black,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = vString(R.string.channels_wallet_confirm_btn),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (showVerifyCard) {
                item {
                    val hasEnoughForVerify = safePoints >= verifyFeePts
                    val missingPts = (verifyFeePts - safePoints).coerceAtLeast(0L)
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = if (openVerifyInitially) VerifiedBlue.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("wallet_verify_account_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Verified,
                                    contentDescription = null,
                                    tint = VerifiedBlue,
                                    modifier = Modifier.size(24.dp)
                                )
                                Text(
                                    text = vString(R.string.wallet_verify_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = vString(
                                    R.string.wallet_verify_fee_note,
                                    verifyFeePts.toInt(),
                                    verifyFeeEgp,
                                    verifyFeeUsd
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (isVerifiedAccount) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = EmeraldLive.copy(alpha = 0.16f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = vString(R.string.account_verify_already_done),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = EmeraldLive,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    )
                                }
                            } else if (hasEnoughForVerify) {
                                Button(
                                    enabled = !isAccountActionBusy,
                                    onClick = {
                                        viewModel.purchaseAccountVerification(
                                            onInsufficientBalance = { missing ->
                                                val neededEgp = ceil(settings.egpForPoints(missing)).toInt().coerceAtLeast(1)
                                                topUpAmountEgp = neededEgp.toString()
                                                showTopUpCard = true
                                            }
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = VerifiedBlue,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("wallet_pay_verify_button")
                                ) {
                                    if (isAccountActionBusy) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = Color.White,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(Icons.Filled.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = vString(R.string.wallet_verify_pay_btn, verifyFeePts.toInt()),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = vString(R.string.wallet_verify_insufficient, missingPts.toInt()),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AmberGold,
                                    fontWeight = FontWeight.SemiBold
                                )
                                OutlinedButton(
                                    onClick = {
                                        val neededEgp = ceil(settings.egpForPoints(missingPts)).toInt().coerceAtLeast(1)
                                        topUpAmountEgp = neededEgp.toString()
                                        showTopUpCard = true
                                        scope.launch { listState.animateScrollToItem(2) }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("wallet_topup_for_verify_button")
                                ) {
                                    Icon(Icons.Filled.AddCard, contentDescription = null, tint = EmeraldLive)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(vString(R.string.wallet_verify_topup_btn), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = if (openTopUpInitially) EmeraldLive.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wallet_topup_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showTopUpCard = !showTopUpCard },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.AddCard, contentDescription = null, tint = EmeraldLive)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = vString(R.string.wallet_topup_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            TextButton(onClick = { showTopUpCard = !showTopUpCard }) {
                                Text(if (showTopUpCard) "−" else "+")
                            }
                        }

                        Text(
                            text = vString(R.string.wallet_topup_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (showTopUpCard) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (isProgrammaticGatewayReady) {
                                    item {
                                        FilterChip(
                                            selected = topUpMethod == "instant_gateway",
                                            onClick = { topUpMethod = "instant_gateway" },
                                            label = { Text(vString(R.string.wallet_topup_method_gateway)) },
                                            modifier = Modifier.testTag("topup_method_gateway")
                                        )
                                    }
                                }
                                item {
                                    FilterChip(
                                        selected = topUpMethod == "vodafone_cash",
                                        onClick = { topUpMethod = "vodafone_cash" },
                                        label = { Text(vString(R.string.wallet_topup_method_vfc)) },
                                        modifier = Modifier.testTag("topup_method_vfc")
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = topUpMethod == "instapay",
                                        onClick = { topUpMethod = "instapay" },
                                        label = { Text(vString(R.string.wallet_topup_method_instapay)) },
                                        modifier = Modifier.testTag("topup_method_instapay")
                                    )
                                }
                                if (settings.autoPaymentGatewayUrl.startsWith("https://")) {
                                    item {
                                        FilterChip(
                                            selected = topUpMethod == "auto_gateway",
                                            onClick = { topUpMethod = "auto_gateway" },
                                            label = { Text(vString(R.string.wallet_topup_method_auto)) },
                                            modifier = Modifier.testTag("topup_method_auto")
                                        )
                                    }
                                }
                            }

                            val copiedMsg = vString(R.string.wallet_topup_copied)
                            when (topUpMethod) {
                                "instant_gateway" -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            FilterChip(
                                                selected = gatewayChannel == "card",
                                                onClick = { gatewayChannel = "card" },
                                                label = { Text(vString(R.string.wallet_gateway_channel_card)) },
                                                modifier = Modifier.testTag("topup_gateway_channel_card")
                                            )
                                            FilterChip(
                                                selected = gatewayChannel == "wallet",
                                                onClick = { gatewayChannel = "wallet" },
                                                label = { Text(vString(R.string.wallet_gateway_channel_wallet)) },
                                                modifier = Modifier.testTag("topup_gateway_channel_wallet")
                                            )
                                        }
                                        Text(
                                            text = vString(R.string.wallet_gateway_pending_notice),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                "vodafone_cash" -> {
                                    val vfcNum = settings.vodafoneCashNumber.trim()
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(vString(R.string.wallet_topup_transfer_to), style = MaterialTheme.typography.labelSmall)
                                                Text(
                                                    text = vfcNum.ifBlank { vString(R.string.wallet_topup_no_config) },
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (vfcNum.isNotBlank()) tokens.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (vfcNum.isNotBlank()) {
                                                OutlinedButton(onClick = {
                                                    clipboard.setText(AnnotatedString(vfcNum))
                                                    viewModel.showToast(copiedMsg)
                                                }) {
                                                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(vString(R.string.wallet_topup_copy))
                                                }
                                            }
                                        }
                                    }
                                }
                                "instapay" -> {
                                    val ipa = settings.instaPayHandle.trim()
                                    val ipaLink = settings.instaPayPaymentLink.trim()
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(vString(R.string.wallet_topup_transfer_to), style = MaterialTheme.typography.labelSmall)
                                                    Text(
                                                        text = ipa.ifBlank { vString(R.string.wallet_topup_no_config) },
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (ipa.isNotBlank()) tokens.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                if (ipa.isNotBlank()) {
                                                    OutlinedButton(onClick = {
                                                        clipboard.setText(AnnotatedString(ipa))
                                                        viewModel.showToast(copiedMsg)
                                                    }) {
                                                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text(vString(R.string.wallet_topup_copy))
                                                    }
                                                }
                                            }
                                            if (ipaLink.startsWith("https://")) {
                                                OutlinedButton(
                                                    onClick = { EarnLogic.openExternalUrl(context, ipaLink) },
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(vString(R.string.wallet_topup_open_link))
                                                }
                                            }
                                        }
                                    }
                                }
                                "auto_gateway" -> {
                                    val gwUrl = settings.autoPaymentGatewayUrl.trim()
                                    if (gwUrl.startsWith("https://")) {
                                        OutlinedButton(
                                            onClick = { EarnLogic.openExternalUrl(context, gwUrl) },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(vString(R.string.wallet_topup_open_link))
                                        }
                                    }
                                }
                            }

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(listOf("50", "100", "200", "500", "1000")) { preset ->
                                    FilterChip(
                                        selected = topUpAmountEgp == preset,
                                        onClick = { topUpAmountEgp = preset },
                                        label = { Text("$preset EGP") }
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = topUpAmountEgp,
                                onValueChange = { topUpAmountEgp = it },
                                label = { Text(vString(R.string.wallet_topup_amount_egp_label)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("topup_amount_egp_input")
                            )

                            val parsedEgp = topUpAmountEgp.toDoubleOrNull() ?: 0.0
                            val previewUsd = settings.usdForEgp(parsedEgp)
                            val previewPts = settings.pointsForEgp(parsedEgp)
                            if (parsedEgp > 0.0) {
                                Text(
                                    text = vString(R.string.wallet_topup_converted, previewUsd, previewPts.toInt()),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = EmeraldLive,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            if (topUpMethod == "instant_gateway") {
                                Button(
                                    enabled = !isGatewayBusy && parsedEgp >= 5.0,
                                    onClick = {
                                        viewModel.startProgrammaticGatewayTopUp(
                                            context = context,
                                            channel = gatewayChannel,
                                            amountEgp = parsedEgp
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = Color.Black),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("topup_gateway_pay_button")
                                ) {
                                    if (isGatewayBusy) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = Color.Black,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(Icons.Filled.AddCard, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(vString(R.string.wallet_gateway_pay_now_btn), fontWeight = FontWeight.Bold)
                                    }
                                }

                                activeGatewayOrder?.let { order ->
                                    val orderStatusColor = when (order.status) {
                                        "approved" -> EmeraldLive
                                        "rejected" -> CrimsonError
                                        else -> AmberGold
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = orderStatusColor.copy(alpha = 0.14f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("wallet_active_gateway_order_card")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "${order.provider.uppercase()} • ${order.orderId}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = if (order.webhookVerified) vString(R.string.wallet_gateway_webhook_badge) else order.status.uppercase(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = orderStatusColor,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            OutlinedButton(
                                                enabled = !isGatewayBusy,
                                                onClick = { viewModel.refreshGatewayOrderStatus(order.orderId, silent = false) },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(48.dp)
                                                    .testTag("wallet_gateway_refresh_btn")
                                            ) {
                                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(vString(R.string.wallet_gateway_refresh_btn))
                                            }
                                        }
                                    }
                                }
                            } else {
                                OutlinedTextField(
                                    value = topUpReference,
                                    onValueChange = { topUpReference = it },
                                    label = { Text(vString(R.string.wallet_topup_reference_label)) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("topup_reference_input")
                                )

                                Button(
                                    onClick = {
                                        val egp = topUpAmountEgp.toDoubleOrNull() ?: 0.0
                                        if (egp <= 0.0 || topUpReference.isBlank()) {
                                            viewModel.showToast("أدخل المبلغ ورقم المحفظة أو مرجع التحويل")
                                        } else {
                                            viewModel.submitTopUpRequest(
                                                amountEgp = egp,
                                                method = topUpMethod,
                                                senderReference = topUpReference.trim()
                                            ) {
                                                topUpReference = ""
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = Color.Black),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("topup_submit_button")
                                ) {
                                    Text(vString(R.string.wallet_topup_submit), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            if (myTopUps.isNotEmpty()) {
                item {
                    Text(
                        text = vString(R.string.wallet_topup_my_requests),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(myTopUps, key = { "tu_${it.id}" }) { req ->
                    val statusColor = when (req.status) {
                        "approved" -> EmeraldLive
                        "rejected" -> CrimsonError
                        else -> AmberGold
                    }
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "${req.method} • ${req.senderReference}",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = String.format(Locale.US, "%.0f EGP -> +%d pts ($%.2f)", req.amountEgp, req.pointsRequested, req.amountUsd),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (req.webhookVerified) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Filled.Verified, contentDescription = null, tint = EmeraldLive, modifier = Modifier.size(14.dp))
                                        Text(
                                            text = vString(R.string.wallet_gateway_webhook_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = EmeraldLive,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = statusColor.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = req.status.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = tokens.tertiary.copy(alpha = 0.14f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenEarnWithUs() }
                        .testTag("wallet_earn_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.CardGiftcard, contentDescription = null, tint = tokens.tertiary)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = vString(R.string.earn_program_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = vString(R.string.earn_program_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = onOpenEarnWithUs) {
                            Text(vString(R.string.earn_open_cta))
                        }
                    }
                }
            }

            item {
                val (badgeColor, badgeIcon, subtitleText) = when (val st = ledgerSyncState) {
                    is LedgerSyncState.Checking -> Triple(
                        tokens.secondary,
                        Icons.Filled.CloudSync,
                        vString(R.string.firebase_ledger_checking)
                    )
                    is LedgerSyncState.Synced -> Triple(
                        EmeraldLive,
                        Icons.Filled.CloudDone,
                        vString(
                            R.string.firebase_ledger_synced,
                            st.summary.transactionsCount,
                            st.summary.videosCount
                        )
                    )
                    is LedgerSyncState.Error -> Triple(
                        AmberGold,
                        Icons.Filled.CloudSync,
                        st.message
                    )
                }

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = badgeColor.copy(alpha = 0.16f),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(badgeIcon, contentDescription = null, tint = badgeColor, modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = vString(R.string.firebase_ledger_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { viewModel.refreshAccountingSync() },
                            modifier = Modifier.testTag("wallet_sync_firebase_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = vString(R.string.sync_now),
                                tint = badgeColor
                            )
                        }
                    }
                }
            }

            if (!settings.rewardsEnabled) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Creator view rewards are currently paused by the platform admin.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = vString(R.string.request_withdrawal),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(methods) { method ->
                                FilterChip(
                                    selected = selectedMethod == method,
                                    onClick = { selectedMethod = method },
                                    label = { Text(method) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = amountInput,
                            onValueChange = { amountInput = it },
                            label = { Text("Amount (USD)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wallet_amount_input")
                        )

                        OutlinedTextField(
                            value = accountDetails,
                            onValueChange = { accountDetails = it },
                            label = { Text("$selectedMethod Account / Wallet / IBAN") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wallet_account_input")
                        )

                        Button(
                            onClick = {
                                val amt = amountInput.toDoubleOrNull() ?: 0.0
                                if (amt > 0 && accountDetails.isNotBlank()) {
                                    viewModel.requestWithdrawal(amt, selectedMethod, accountDetails.trim())
                                    amountInput = ""
                                    accountDetails = ""
                                } else {
                                    viewModel.showToast("Enter valid amount and payout details")
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("wallet_withdraw_button")
                        ) {
                            Text(vString(R.string.request_withdrawal))
                        }
                    }
                }
            }

            if (withdrawals.isNotEmpty()) {
                item {
                    Text(
                        text = vString(R.string.admin_withdrawals),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(withdrawals, key = { it.id }) { req ->
                    val statusColor = when (req.status) {
                        "approved" -> EmeraldLive
                        "rejected" -> CrimsonError
                        else -> AmberGold
                    }
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${req.method} • ${req.accountDetails}",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = String.format(Locale.US, "$%.2f (%d pts)", req.amountUsd, req.pointsSpent),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = statusColor.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = req.status.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = vString(R.string.transactions_history),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            if (transactions.isEmpty()) {
                item {
                    VyoraEmptyState(
                        iconKind = VyoraThemeIconKind.WALLET,
                        title = vString(R.string.transactions_history),
                        subtitle = "Publish videos and receive views or creator rewards to grow your balance."
                    )
                }
            } else {
                items(transactions, key = { it.id }) { tx ->
                    val isPositive = tx.amountDelta >= 0 && tx.pointsDelta >= 0
                    val deltaColor = if (isPositive) EmeraldLive else CrimsonError
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tx.description.ifBlank { tx.type },
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = tx.type,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                val sign = if (isPositive) "+" else ""
                                Text(
                                    text = "$sign${tx.pointsDelta} pts",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = deltaColor,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = String.format(Locale.US, "%s$%.2f", sign, tx.amountDelta),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    viewModel: VyoraAppViewModel,
    onBack: () -> Unit,
    onOpenUserProfile: (String) -> Unit,
    onOpenLiveStream: (String) -> Unit = {},
    onOpenChat: (String, String) -> Unit = { _, _ -> },
    onOpenChannel: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val tokens = VyoraTheme.tokens
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    var notifEnabled by remember { mutableStateOf(LocalNotificationHelper.areNotificationsEnabled(context)) }
    var promptedThisScreen by remember { mutableStateOf(false) }
    var showSoundSettingsDialog by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                notifEnabled = LocalNotificationHelper.areNotificationsEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        promptedThisScreen = true
        notifEnabled = granted && LocalNotificationHelper.areNotificationsEnabled(context)
        if (!notifEnabled && !LocalNotificationHelper.shouldShowNotificationRationale(context)) {
            LocalNotificationHelper.openAppNotificationSettings(context)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(vString(R.string.notifications_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("notifications_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showSoundSettingsDialog = true },
                        modifier = Modifier.testTag("notifications_sound_settings_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = vString(R.string.notif_sound_settings_title)
                        )
                    }
                    if (notifications.any { !it.isRead }) {
                        TextButton(
                            onClick = { viewModel.markNotificationsRead(notifications) },
                            modifier = Modifier.testTag("notifications_mark_all_read")
                        ) {
                            Icon(Icons.Filled.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(vString(R.string.mark_all_read))
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
        ) {
            if (!notifEnabled) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = tokens.primary.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VyoraThemeIcon(
                            kind = VyoraThemeIconKind.NOTIFICATIONS,
                            contentDescription = null,
                            size = 26.dp,
                            isSelected = true,
                            tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) tokens.secondary else null
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = vString(R.string.notif_permission_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = vString(R.string.notif_banner_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                LocalNotificationHelper.requestNotificationPermissionOrOpenSettings(
                                    context = context,
                                    alreadyPrompted = promptedThisScreen,
                                    launchSystemRequest = {
                                        permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                )
                            },
                            modifier = Modifier.testTag("notifications_enable_banner_btn")
                        ) {
                            Text(vString(R.string.notif_permission_allow))
                        }
                    }
                }
            }

            if (notifications.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    VyoraEmptyState(
                        iconKind = VyoraThemeIconKind.NOTIFICATIONS,
                        title = vString(R.string.notifications_title),
                        subtitle = vString(R.string.notifications_empty_subtitle)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(notifications, key = { it.id }) { notif ->
                        val typeIcon = when (notif.type) {
                            "like" -> Icons.Filled.Favorite to tokens.tertiary
                            "comment" -> Icons.AutoMirrored.Filled.Chat to tokens.secondary
                            "message" -> Icons.AutoMirrored.Filled.Chat to tokens.secondary
                            "follow", "follow_request", "friend_request", "friend_accept" -> Icons.Filled.PersonAdd to tokens.primary
                            "share" -> Icons.Filled.Share to AmberGold
                            "live" -> Icons.Filled.LiveTv to tokens.tertiary
                            "vyora_tv_channel" -> Icons.Filled.LiveTv to tokens.primary
                            "video" -> Icons.Filled.Videocam to tokens.secondary
                            else -> Icons.Filled.CheckCircle to EmeraldLive
                        }
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (!notif.isRead) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            tonalElevation = if (!notif.isRead) 3.dp else 1.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    when (notif.type) {
                                        "live" -> if (notif.targetId.isNotBlank()) {
                                            onOpenLiveStream(notif.targetId)
                                        } else if (notif.actorId.isNotBlank()) {
                                            onOpenUserProfile(notif.actorId)
                                        }
                                        "vyora_tv_channel" -> if (notif.targetId.isNotBlank()) {
                                            onOpenChannel(notif.targetId)
                                        }
                                        "message" -> if (notif.targetId.isNotBlank() && notif.actorId.isNotBlank()) {
                                            onOpenChat(notif.targetId, notif.actorId)
                                        } else if (notif.actorId.isNotBlank()) {
                                            onOpenUserProfile(notif.actorId)
                                        }
                                        else -> if (notif.actorId.isNotBlank()) {
                                            onOpenUserProfile(notif.actorId)
                                        }
                                    }
                                }
                                .testTag("notification_card_${notif.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                VyoraAvatar(
                                    avatarUrl = notif.actorAvatarUrl,
                                    name = notif.actorUsername,
                                    size = 46.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "@${notif.actorUsername}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = notif.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                val typeKind = when (notif.type) {
                                    "like" -> VyoraThemeIconKind.LIKE
                                    "comment", "message" -> VyoraThemeIconKind.COMMENT
                                    "follow", "follow_request" -> VyoraThemeIconKind.FRIENDS
                                    "share" -> VyoraThemeIconKind.SHARE
                                    "live", "vyora_tv_channel" -> VyoraThemeIconKind.LIVE
                                    "video" -> VyoraThemeIconKind.VIDEO_CLIP
                                    else -> VyoraThemeIconKind.NOTIFICATIONS
                                }
                                VyoraThemeIcon(
                                    kind = typeKind,
                                    contentDescription = notif.type,
                                    size = 24.dp,
                                    isSelected = !notif.isRead,
                                    tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) typeIcon.second else null
                                )
                                if (!notif.isRead) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(tokens.secondary)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSoundSettingsDialog) {
        NotificationSoundSettingsDialog(
            viewModel = viewModel,
            onDismiss = { showSoundSettingsDialog = false }
        )
    }
}
