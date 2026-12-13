package com.example.ui.admin

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.AdminSettings
import com.example.data.model.ChannelCategory
import com.example.data.model.ChannelNewsItem
import com.example.data.model.ChannelPackage
import com.example.data.model.ChannelPayoutRequest
import com.example.data.model.ExternalStreamContentType
import com.example.data.model.NewsTickerSpeed
import com.example.data.model.QuranRadioDefaults
import com.example.data.model.VyoraChannel
import com.example.data.model.VyoraNewsDefaults
import com.example.ui.VyoraAppViewModel
import com.example.ui.channels.ChannelNewsEditorDialog
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString

@Composable
fun AdminChannelsSection(
    viewModel: VyoraAppViewModel,
    settings: AdminSettings
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val tokens = VyoraTheme.tokens
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    val copiedSmartLinkToast = vString(R.string.channel_smart_link_copied_toast)
    val adminChannels by viewModel.adminChannels.collectAsStateWithLifecycle()
    val adminPackages by viewModel.adminChannelPackages.collectAsStateWithLifecycle()
    val globalNews by viewModel.globalTvNews.collectAsStateWithLifecycle()
    val channelPayouts by viewModel.adminChannelPayoutRequests.collectAsStateWithLifecycle()
    val isChannelBusy by viewModel.isChannelBusy.collectAsStateWithLifecycle()

    LaunchedEffect(adminChannels.size) {
        if (adminChannels.isNotEmpty()) {
            viewModel.refreshAdminChannelPayouts()
        }
    }

    var quranEnabled by remember(settings.quranRadioEnabled) { mutableStateOf(settings.quranRadioEnabled) }
    var quranTitle by remember(settings.quranRadioTitle) {
        mutableStateOf(settings.quranRadioTitle.ifBlank { QuranRadioDefaults.DEFAULT_TITLE_AR })
    }
    var quranStreamUrl by remember(settings.quranRadioStreamUrl) {
        mutableStateOf(settings.quranRadioStreamUrl.ifBlank { QuranRadioDefaults.DEFAULT_STREAM_URL })
    }
    var purchaseEnabled by remember(settings.channelPurchaseEnabled) { mutableStateOf(settings.channelPurchaseEnabled) }
    var defaultPriceStr by remember(settings.defaultChannelPricePoints) {
        mutableStateOf(settings.defaultChannelPricePoints.toString())
    }
    var price6MonthsStr by remember(settings.channelPrice6MonthsPoints) {
        mutableStateOf(settings.channelPrice6MonthsPoints.toString())
    }
    var price12MonthsStr by remember(settings.channelPrice12MonthsPoints) {
        mutableStateOf(settings.channelPrice12MonthsPoints.toString())
    }
    var defaultFeaturesText by remember(settings.defaultChannelFeatures) {
        mutableStateOf(settings.defaultChannelFeatures.joinToString("\n"))
    }
    var paymentNotes by remember(settings.channelPaymentNotes) {
        mutableStateOf(settings.channelPaymentNotes)
    }

    // VYORA TV Global Ad Split, Subscriptions & News Ticker Policy
    var adMinShareStr by remember(settings.channelAdMinSharePercent) { mutableStateOf(settings.channelAdMinSharePercent.toString()) }
    var adMaxShareStr by remember(settings.channelAdMaxSharePercent) { mutableStateOf(settings.channelAdMaxSharePercent.toString()) }
    var adDefaultShareStr by remember(settings.channelAdDefaultSharePercent) { mutableStateOf(settings.channelAdDefaultSharePercent.toString()) }
    var adImpRewardStr by remember(settings.channelAdImpressionRewardPoints) { mutableStateOf(settings.channelAdImpressionRewardPoints.toString()) }
    var adClickRewardStr by remember(settings.channelAdClickRewardPoints) { mutableStateOf(settings.channelAdClickRewardPoints.toString()) }
    var subMinPriceStr by remember(settings.channelSubMinPricePoints) { mutableStateOf(settings.channelSubMinPricePoints.toString()) }
    var subMaxPriceStr by remember(settings.channelSubMaxPricePoints) { mutableStateOf(settings.channelSubMaxPricePoints.toString()) }
    var subPlatformPctStr by remember(settings.channelSubPlatformPercent) { mutableStateOf(settings.channelSubPlatformPercent.toString()) }
    var globalTickerEnabled by remember(settings.globalNewsTickerEnabled) { mutableStateOf(settings.globalNewsTickerEnabled) }
    var globalTickerSpeed by remember(settings.globalNewsTickerSpeed) { mutableStateOf(settings.globalNewsTickerSpeed) }

    var editingChannel by remember { mutableStateOf<VyoraChannel?>(null) }
    var governingChannel by remember { mutableStateOf<VyoraChannel?>(null) }
    var showCreateChannelDialog by remember { mutableStateOf(false) }
    var editingPackage by remember { mutableStateOf<ChannelPackage?>(null) }
    var showCreatePkgDialog by remember { mutableStateOf(false) }
    var editingGlobalNews by remember { mutableStateOf<ChannelNewsItem?>(null) }
    var showAddGlobalNews by remember { mutableStateOf(false) }
    var reviewingPayout by remember { mutableStateOf<Pair<ChannelPayoutRequest, Boolean>?>(null) }
    var schedulingChannel by remember { mutableStateOf<VyoraChannel?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Standalone Holy Quran Radio Config (Free 24/7)
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Radio, contentDescription = null, tint = EmeraldLive)
                        Text(
                            text = vString(R.string.admin_channels_quran_section),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("تفعيل إذاعة القرآن الكريم (مجانية 24 ساعة)")
                        Switch(checked = quranEnabled, onCheckedChange = { quranEnabled = it })
                    }
                    OutlinedTextField(
                        value = quranTitle,
                        onValueChange = { quranTitle = it },
                        label = { Text("اسم قناة القرآن") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = quranStreamUrl,
                        onValueChange = { quranStreamUrl = it },
                        label = { Text("رابط البث الصوتي المباشر (HTTPS)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // 2. Pricing, Purchase Toggle, & Global Features
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = vString(R.string.admin_channels_pricing_section),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("تفعيل خدمة شراء القنوات للمستخدمين")
                        Switch(checked = purchaseEnabled, onCheckedChange = { purchaseEnabled = it })
                    }
                    OutlinedTextField(
                        value = defaultPriceStr,
                        onValueChange = { defaultPriceStr = it },
                        label = { Text("السعر الافتراضي لشراء القناة (نقاط)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = price6MonthsStr,
                            onValueChange = { price6MonthsStr = it },
                            label = { Text(vString(R.string.admin_channel_price_6m_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_channel_price_6m_input")
                        )
                        OutlinedTextField(
                            value = price12MonthsStr,
                            onValueChange = { price12MonthsStr = it },
                            label = { Text(vString(R.string.admin_channel_price_12m_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_channel_price_12m_input")
                        )
                    }
                    OutlinedTextField(
                        value = defaultFeaturesText,
                        onValueChange = { defaultFeaturesText = it },
                        label = { Text("مميزات وخدمات القناة (سطر لكل ميزة)") },
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = paymentNotes,
                        onValueChange = { paymentNotes = it },
                        label = { Text("ملاحظات وإرشادات الدفع لصفحة شراء القناة") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("سياسة أرباح الإعلانات والاشتراكات في VYORA TV", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = adMinShareStr, onValueChange = { adMinShareStr = it }, label = { Text("أدنى حصة إعلان %") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = adMaxShareStr, onValueChange = { adMaxShareStr = it }, label = { Text("أقصى حصة %") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = adDefaultShareStr, onValueChange = { adDefaultShareStr = it }, label = { Text("الافتراضي %") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = adImpRewardStr, onValueChange = { adImpRewardStr = it }, label = { Text("نقاط المشاهدة") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = adClickRewardStr, onValueChange = { adClickRewardStr = it }, label = { Text("نقاط النقرة") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = subMinPriceStr, onValueChange = { subMinPriceStr = it }, label = { Text("أدنى اشتراك (ن)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = subMaxPriceStr, onValueChange = { subMaxPriceStr = it }, label = { Text("أقصى اشتراك (ن)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = subPlatformPctStr, onValueChange = { subPlatformPctStr = it }, label = { Text("عمولة المنصة %") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("تفعيل شريط الأخبار على قنوات VYORA TV")
                        Switch(checked = globalTickerEnabled, onCheckedChange = { globalTickerEnabled = it })
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(NewsTickerSpeed.entries, key = { it.key }) { spd ->
                            FilterChip(selected = globalTickerSpeed == spd.key, onClick = { globalTickerSpeed = spd.key }, label = { Text(spd.label(isArabic)) })
                        }
                    }

                    Button(
                        enabled = !isChannelBusy,
                        onClick = {
                            val parsedPrice = defaultPriceStr.toLongOrNull()?.coerceAtLeast(1L)
                                ?: settings.defaultChannelPricePoints
                            val parsed6mPrice = price6MonthsStr.toLongOrNull()?.coerceAtLeast(1L)
                            val parsed12mPrice = price12MonthsStr.toLongOrNull()?.coerceAtLeast(1L)
                            val features = defaultFeaturesText
                                .lines()
                                .map { it.trim() }
                                .filter { it.isNotBlank() }
                            viewModel.adminSaveChannelSettings(
                                channelPurchaseEnabled = purchaseEnabled,
                                defaultChannelPricePoints = parsedPrice,
                                defaultChannelFeatures = features,
                                quranRadioEnabled = quranEnabled,
                                quranRadioTitle = quranTitle,
                                quranRadioStreamUrl = quranStreamUrl,
                                channelPaymentNotes = paymentNotes,
                                channelPrice6MonthsPoints = parsed6mPrice,
                                channelPrice12MonthsPoints = parsed12mPrice,
                                channelAdMinSharePercent = adMinShareStr.toLongOrNull(),
                                channelAdMaxSharePercent = adMaxShareStr.toLongOrNull(),
                                channelAdDefaultSharePercent = adDefaultShareStr.toLongOrNull(),
                                channelAdImpressionRewardPoints = adImpRewardStr.toLongOrNull(),
                                channelAdClickRewardPoints = adClickRewardStr.toLongOrNull(),
                                channelSubMinPricePoints = subMinPriceStr.toLongOrNull(),
                                channelSubMaxPricePoints = subMaxPriceStr.toLongOrNull(),
                                channelSubPlatformPercent = subPlatformPctStr.toLongOrNull(),
                                globalNewsTickerEnabled = globalTickerEnabled,
                                globalNewsTickerSpeed = globalTickerSpeed
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primary,
                            contentColor = tokens.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("admin_channels_save_settings_btn")
                    ) {
                        Text("حفظ إعدادات VYORA TV والإذاعة", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 2B. Admin Global News Ticker Feed
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Newspaper, contentDescription = null, tint = tokens.secondary)
                    Text("شريط الأخبار العام (${globalNews.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = { showAddGlobalNews = true },
                    modifier = Modifier.height(48.dp).testTag("admin_add_global_news_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("خبر عام")
                }
            }
        }

        items(globalNews, key = { "adm_gnews_${it.id}" }) { newsItem ->
            Card(shape = MaterialTheme.shapes.medium, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(newsItem.text, fontWeight = FontWeight.SemiBold)
                        Text(if (newsItem.isActive) "نشط عام" else "متوقف", style = MaterialTheme.typography.labelSmall, color = tokens.secondary)
                    }
                    IconButton(onClick = { editingGlobalNews = newsItem }) { Icon(Icons.Filled.Edit, contentDescription = "Edit news") }
                    IconButton(onClick = { viewModel.deleteTvNewsItem(newsItem.id) }) { Icon(Icons.Filled.Delete, contentDescription = "Delete news", tint = CrimsonError) }
                }
            }
        }

        // 2C. Channel Payouts Queue
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Payments, contentDescription = null, tint = EmeraldLive)
                    Text("طلبات صرف أرباح VYORA TV (${channelPayouts.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = { viewModel.refreshAdminChannelPayouts() }) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh payouts")
                }
            }
        }

        items(channelPayouts, key = { "adm_pay_${it.id}" }) { pay ->
            Card(shape = MaterialTheme.shapes.medium, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${pay.pointsRequested} نقطة ($${pay.amountUsd}) • ${pay.method} • ${pay.status}", fontWeight = FontWeight.Bold)
                    Text("القناة: ${pay.channelId} • البيانات: ${pay.accountDetails}", style = MaterialTheme.typography.bodySmall)
                    if (pay.status == "pending") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { reviewingPayout = pay to true },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = MaterialTheme.colorScheme.onPrimary),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) { Text("موافقة") }
                            OutlinedButton(
                                onClick = { reviewingPayout = pay to false },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) { Text("رفض", color = CrimsonError) }
                        }
                    }
                }
            }
        }

        // 3. Channel Packages Manager
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = vString(R.string.admin_channels_packages_section),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                OutlinedButton(
                    onClick = { showCreatePkgDialog = true },
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("إضافة باقة")
                }
            }
        }

        items(adminPackages, key = { "pkg_${it.id}" }) { pkg ->
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(pkg.nameAr, fontWeight = FontWeight.Bold)
                        Text("${pkg.pricePoints} نقطة • ${if (pkg.isActive) "مفعّلة" else "موقوفة"}", style = MaterialTheme.typography.labelSmall)
                    }
                    IconButton(onClick = { editingPackage = pkg }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit package")
                    }
                    IconButton(onClick = { viewModel.adminDeleteChannelPackage(pkg.id) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete package", tint = CrimsonError)
                    }
                }
            }
        }

        // 3B. Quick Official VYORA NEWS Broadcast & Schedule Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = tokens.primary.copy(alpha = 0.12f)),
                border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = vString(R.string.admin_manage_vyora_news_btn),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = vString(R.string.admin_manage_vyora_news_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            viewModel.adminEnsureVyoraNewsChannel()
                            val existingNews = adminChannels.firstOrNull {
                                it.id == VyoraNewsDefaults.VYORA_NEWS_CHANNEL_ID
                            } ?: VyoraNewsDefaults.buildChannel(null)
                            schedulingChannel = existingNews
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primary,
                            contentColor = tokens.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("admin_manage_vyora_news_btn")
                    ) {
                        Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(vString(R.string.admin_manage_vyora_news_btn), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 4. All Channels Manager (Add / Rename / Toggle Active-Visible / Delete)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = vString(R.string.admin_channels_list_section, adminChannels.size),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Button(
                    onClick = { showCreateChannelDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primary, contentColor = tokens.onPrimary),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("admin_add_channel_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("إضافة قناة")
                }
            }
        }

        items(adminChannels, key = { "adm_ch_${it.id}" }) { ch ->
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ch.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${ch.resolvedCategory().label(isArabic)} • @${ch.ownerUsername.ifBlank { "VYORA" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (ch.hasActiveExternalStream()) {
                                val typeLabel = ch.resolvedExternalStreamType().label(isArabic)
                                val labelSuffix = ch.externalStreamLabel.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                                Text(
                                    text = "$typeLabel$labelSuffix",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldLive,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (!ch.isQuranRadio && (ch.isEncrypted || ch.isSuspendedByAdmin || ch.tickerBlockedByAdmin)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (ch.isEncrypted) {
                                        Icon(Icons.Filled.Lock, contentDescription = null, tint = AmberGold, modifier = Modifier.size(14.dp))
                                        Text("مشفرة (${ch.subscriptionPricePoints} ن)", style = MaterialTheme.typography.labelSmall, color = AmberGold)
                                    }
                                    if (ch.isSuspendedByAdmin) {
                                        Text("موقوفة إدارياً", style = MaterialTheme.typography.labelSmall, color = CrimsonError, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                        if (!ch.isQuranRadio) {
                            IconButton(
                                onClick = { schedulingChannel = ch },
                                modifier = Modifier.testTag("admin_channel_schedule_btn_${ch.id}")
                            ) {
                                Icon(
                                    Icons.Filled.CalendarMonth,
                                    contentDescription = vString(R.string.admin_channel_schedule_dialog_title, ch.name),
                                    tint = EmeraldLive
                                )
                            }
                            IconButton(
                                onClick = { governingChannel = ch },
                                modifier = Modifier.testTag("admin_channel_governance_btn_${ch.id}")
                            ) {
                                Icon(Icons.Filled.AdminPanelSettings, contentDescription = "Channel Governance", tint = tokens.secondary)
                            }
                            IconButton(onClick = { editingChannel = ch }) {
                                Icon(Icons.Filled.Edit, contentDescription = "Edit channel")
                            }
                            IconButton(onClick = { viewModel.adminDeleteChannel(ch.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete channel", tint = CrimsonError)
                            }
                        } else {
                            Surface(color = EmeraldLive.copy(alpha = 0.18f), shape = MaterialTheme.shapes.small) {
                                Text(
                                    text = "مجانية 24 ساعة",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldLive,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    if (!ch.isQuranRadio) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("مفعّلة", style = MaterialTheme.typography.labelMedium)
                                Spacer(modifier = Modifier.width(6.dp))
                                Switch(
                                    checked = ch.isActive,
                                    onCheckedChange = { checked ->
                                        viewModel.adminToggleChannelState(ch.id, isActive = checked)
                                    }
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("ظاهرة بالقائمة", style = MaterialTheme.typography.labelMedium)
                                Spacer(modifier = Modifier.width(6.dp))
                                Switch(
                                    checked = ch.isVisible,
                                    onCheckedChange = { checked ->
                                        viewModel.adminToggleChannelState(ch.id, isVisible = checked)
                                    }
                                )
                            }
                        }
                    }

                    val chSmartUrl = remember(ch, settings) { viewModel.resolveChannelSmartUrl(ch) }
                    if (chSmartUrl.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = tokens.primary.copy(alpha = 0.08f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Link,
                                    contentDescription = null,
                                    tint = tokens.secondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = chSmartUrl,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.secondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(chSmartUrl))
                                        viewModel.showToast(copiedSmartLinkToast)
                                    },
                                    modifier = Modifier.size(48.dp).testTag("admin_channel_copy_link_${ch.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = vString(R.string.channel_smart_link_copy_btn),
                                        tint = tokens.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val msg = viewModel.buildShareChannelMessage(ch, isArabic)
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, msg)
                                        }
                                        context.startActivity(Intent.createChooser(sendIntent, null))
                                    },
                                    modifier = Modifier.size(48.dp).testTag("admin_channel_share_link_${ch.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Share,
                                        contentDescription = vString(R.string.channel_smart_link_share_cd),
                                        tint = tokens.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateChannelDialog || editingChannel != null) {
        AdminChannelUpsertDialog(
            initial = editingChannel,
            isArabic = isArabic,
            isBusy = isChannelBusy,
            onDismiss = {
                showCreateChannelDialog = false
                editingChannel = null
            },
            onSave = { name, desc, cat, ownerId, ownerUsername, hours, note, startLabel, active, visible, extEnabled, extType, extLabel, streamUrl ->
                viewModel.adminUpsertChannel(
                    channelId = editingChannel?.id,
                    name = name,
                    description = desc,
                    category = cat,
                    ownerUserId = ownerId,
                    ownerUsername = ownerUsername,
                    ownerDisplayName = ownerUsername,
                    operatingHours = hours,
                    upcomingBroadcastNote = note,
                    upcomingStartAtLabel = startLabel,
                    isActive = active,
                    isVisible = visible,
                    pricePointsPaid = editingChannel?.pricePointsPaid ?: 0L,
                    externalStreamEnabled = extEnabled,
                    externalStreamType = extType,
                    externalStreamLabel = extLabel,
                    streamUrl = streamUrl,
                    onDone = {
                        showCreateChannelDialog = false
                        editingChannel = null
                    }
                )
            }
        )
    }

    if (showCreatePkgDialog || editingPackage != null) {
        AdminChannelPackageDialog(
            initial = editingPackage,
            isBusy = isChannelBusy,
            onDismiss = {
                showCreatePkgDialog = false
                editingPackage = null
            },
            onSave = { nameAr, nameEn, descAr, price, featText, srvText, benText, active, sort ->
                viewModel.adminUpsertChannelPackage(
                    packageId = editingPackage?.id,
                    nameAr = nameAr,
                    nameEn = nameEn,
                    descriptionAr = descAr,
                    pricePoints = price,
                    features = featText.lines().map { it.trim() }.filter { it.isNotBlank() },
                    services = srvText.lines().map { it.trim() }.filter { it.isNotBlank() },
                    benefits = benText.lines().map { it.trim() }.filter { it.isNotBlank() },
                    isActive = active,
                    sortOrder = sort,
                    onDone = {
                        showCreatePkgDialog = false
                        editingPackage = null
                    }
                )
            }
        )
    }

    governingChannel?.let { targetCh ->
        AdminChannelGovernanceDialog(
            channel = targetCh,
            isBusy = isChannelBusy,
            onDismiss = { governingChannel = null },
            onSave = { canTicker, blockTicker, canEnc, canAds, canMov, susp, reason ->
                viewModel.adminUpdateChannelGovernance(
                    channelId = targetCh.id,
                    canManageNewsTicker = canTicker,
                    tickerBlockedByAdmin = blockTicker,
                    canUseEncryption = canEnc,
                    canRunAds = canAds,
                    canUploadMovies = canMov,
                    isSuspendedByAdmin = susp,
                    suspensionReason = reason,
                    onDone = { governingChannel = null }
                )
            }
        )
    }

    if (showAddGlobalNews || editingGlobalNews != null) {
        ChannelNewsEditorDialog(
            initial = editingGlobalNews,
            onDismiss = {
                showAddGlobalNews = false
                editingGlobalNews = null
            },
            onSave = { txt, hrs, pri, act ->
                val now = System.currentTimeMillis()
                viewModel.upsertTvNewsItem(
                    channelId = "global",
                    existingId = editingGlobalNews?.id,
                    text = txt,
                    startAtMs = editingGlobalNews?.startAtMs?.takeIf { it > 0L } ?: now,
                    endAtMs = now + hrs * 3600_000L,
                    isActive = act,
                    priority = pri,
                    onDone = {
                        showAddGlobalNews = false
                        editingGlobalNews = null
                    }
                )
            }
        )
    }

    reviewingPayout?.let { (pay, approve) ->
        AdminChannelPayoutReviewDialog(
            payout = pay,
            approve = approve,
            isBusy = isChannelBusy,
            onDismiss = { reviewingPayout = null },
            onConfirm = { note ->
                viewModel.adminReviewChannelPayout(pay, approve, note)
                reviewingPayout = null
            }
        )
    }

    schedulingChannel?.let { targetCh ->
        AdminChannelScheduleManagerDialog(
            channel = targetCh,
            viewModel = viewModel,
            onDismiss = { schedulingChannel = null }
        )
    }
}

@Composable
private fun AdminChannelUpsertDialog(
    initial: VyoraChannel?,
    isArabic: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        desc: String,
        cat: String,
        ownerId: String,
        ownerUsername: String,
        hours: String,
        note: String,
        startLabel: String,
        active: Boolean,
        visible: Boolean,
        extEnabled: Boolean,
        extType: String,
        extLabel: String,
        streamUrl: String
    ) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var desc by remember { mutableStateOf(initial?.description.orEmpty()) }
    var cat by remember { mutableStateOf(initial?.category ?: ChannelCategory.BROADCASTER.key) }
    var ownerId by remember { mutableStateOf(initial?.ownerUserId.orEmpty()) }
    var ownerUsername by remember { mutableStateOf(initial?.ownerUsername.orEmpty()) }
    var hours by remember { mutableStateOf(initial?.operatingHours.orEmpty()) }
    var note by remember { mutableStateOf(initial?.upcomingBroadcastNote.orEmpty()) }
    var startLabel by remember { mutableStateOf(initial?.upcomingStartAtLabel.orEmpty()) }
    var active by remember { mutableStateOf(initial?.isActive ?: true) }
    var visible by remember { mutableStateOf(initial?.isVisible ?: true) }
    var extEnabled by remember { mutableStateOf(initial?.externalStreamEnabled ?: false) }
    var extType by remember {
        mutableStateOf(
            initial?.externalStreamType
                ?.takeIf { it.isNotBlank() && it != ExternalStreamContentType.NONE.key }
                ?: ExternalStreamContentType.FOREIGN_MOVIES.key
        )
    }
    var extLabel by remember { mutableStateOf(initial?.externalStreamLabel.orEmpty()) }
    var streamUrl by remember { mutableStateOf(initial?.streamUrl.orEmpty()) }

    val cleanUrl = streamUrl.trim()
    val urlError = (extEnabled || cleanUrl.isNotBlank()) && !cleanUrl.startsWith("https://")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "إضافة قناة جديدة" else "تعديل القناة") },
        text = {
            LazyColumn(
                modifier = Modifier.height(420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم القناة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("الوصف") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                        items(ChannelCategory.selectableForCreators(), key = { it.key }) { itemCat ->
                            FilterChip(selected = cat == itemCat.key, onClick = { cat = itemCat.key }, label = { Text(itemCat.label(isArabic)) })
                        }
                    }
                    OutlinedTextField(value = ownerId, onValueChange = { ownerId = it }, label = { Text("معرّف المالك (UID)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = ownerUsername, onValueChange = { ownerUsername = it }, label = { Text("اسم المستخدم للمالك") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = hours, onValueChange = { hours = it }, label = { Text("ساعات العمل") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = startLabel, onValueChange = { startLabel = it }, label = { Text("موعد البث القادم") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("ملاحظة البث القادم") }, maxLines = 2, modifier = Modifier.fillMaxWidth())

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = vString(R.string.channels_ext_stream_section),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(vString(R.string.channels_ext_stream_toggle))
                        Switch(checked = extEnabled, onCheckedChange = { extEnabled = it })
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                        items(ExternalStreamContentType.selectableForLinking(), key = { it.key }) { typeItem ->
                            FilterChip(
                                selected = extType == typeItem.key,
                                onClick = { extType = typeItem.key },
                                label = { Text(typeItem.label(isArabic)) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = extLabel,
                        onValueChange = { extLabel = it },
                        label = { Text(vString(R.string.channels_ext_stream_name_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = streamUrl,
                        onValueChange = { streamUrl = it },
                        label = { Text(vString(R.string.channels_ext_stream_url_label)) },
                        isError = urlError,
                        supportingText = {
                            Text(
                                if (urlError) vString(R.string.channels_ext_stream_invalid_url)
                                else vString(R.string.channels_ext_stream_hint)
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("مفعّلة")
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("ظاهرة للمستخدمين")
                        Switch(checked = visible, onCheckedChange = { visible = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy && name.isNotBlank() && !urlError,
                onClick = {
                    val resolvedType = if (extEnabled) extType else ExternalStreamContentType.NONE.key
                    onSave(
                        name, desc, cat, ownerId, ownerUsername, hours, note, startLabel,
                        active, visible, extEnabled, resolvedType, extLabel, cleanUrl
                    )
                }
            ) {
                Text(vString(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(vString(R.string.dismiss)) } }
    )
}

@Composable
private fun AdminChannelPackageDialog(
    initial: ChannelPackage?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        nameAr: String,
        nameEn: String,
        descAr: String,
        pricePoints: Long,
        featuresText: String,
        servicesText: String,
        benefitsText: String,
        isActive: Boolean,
        sortOrder: Long
    ) -> Unit
) {
    var nameAr by remember { mutableStateOf(initial?.nameAr.orEmpty()) }
    var nameEn by remember { mutableStateOf(initial?.nameEn.orEmpty()) }
    var descAr by remember { mutableStateOf(initial?.descriptionAr.orEmpty()) }
    var priceStr by remember { mutableStateOf((initial?.pricePoints ?: 1000L).toString()) }
    var features by remember { mutableStateOf(initial?.features?.joinToString("\n").orEmpty()) }
    var services by remember { mutableStateOf(initial?.services?.joinToString("\n").orEmpty()) }
    var benefits by remember { mutableStateOf(initial?.benefits?.joinToString("\n").orEmpty()) }
    var active by remember { mutableStateOf(initial?.isActive ?: true) }
    var sortStr by remember { mutableStateOf((initial?.sortOrder ?: 1L).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "إضافة باقة قناة" else "تعديل الباقة") },
        text = {
            LazyColumn(
                modifier = Modifier.height(380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    OutlinedTextField(value = nameAr, onValueChange = { nameAr = it }, label = { Text("اسم الباقة (عربي)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = nameEn, onValueChange = { nameEn = it }, label = { Text("Package Name (EN)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = descAr, onValueChange = { descAr = it }, label = { Text("وصف الباقة") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = priceStr,
                            onValueChange = { priceStr = it },
                            label = { Text("السعر (نقاط)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = sortStr,
                            onValueChange = { sortStr = it },
                            label = { Text("الترتيب") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(value = features, onValueChange = { features = it }, label = { Text("المميزات (سطر لكل بند)") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = services, onValueChange = { services = it }, label = { Text("الخدمات (سطر لكل بند)") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = benefits, onValueChange = { benefits = it }, label = { Text("الفوائد (سطر لكل بند)") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("مفعّلة")
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy && nameAr.isNotBlank(),
                onClick = {
                    val p = priceStr.toLongOrNull()?.coerceAtLeast(1L) ?: 1000L
                    val s = sortStr.toLongOrNull()?.coerceAtLeast(0L) ?: 1L
                    onSave(nameAr, nameEn, descAr, p, features, services, benefits, active, s)
                }
            ) {
                Text(vString(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(vString(R.string.dismiss)) } }
    )
}
