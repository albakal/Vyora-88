package com.example.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ChannelPayoutRequest
import com.example.data.model.VyoraChannel
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString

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
