package com.example.ui.wallet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.preferences.AppPreferencesRepository
import com.example.media.LocalNotificationHelper
import com.example.media.NotificationCategory
import com.example.ui.VyoraAppViewModel
import com.example.ui.theme.vString

@Composable
fun NotificationSoundSettingsDialog(
    viewModel: VyoraAppViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val toggles by viewModel.notificationSoundToggles.collectAsStateWithLifecycle()

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.NotificationsActive,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = vString(R.string.notif_sound_settings_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = vString(R.string.notif_sound_settings_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                SoundToggleRow(
                    icon = Icons.AutoMirrored.Filled.Chat,
                    label = vString(R.string.notif_sound_messages),
                    checked = toggles.messagesEnabled,
                    onCheckedChange = {
                        viewModel.setNotificationSoundEnabled(AppPreferencesRepository.SOUND_KEY_MESSAGES, it)
                    },
                    onOpenSystemChannel = {
                        LocalNotificationHelper.openChannelSettings(context, NotificationCategory.MESSAGES)
                    },
                    testTag = "sound_toggle_messages"
                )
                SoundToggleRow(
                    icon = Icons.Filled.Videocam,
                    label = vString(R.string.notif_sound_videos),
                    checked = toggles.videosEnabled,
                    onCheckedChange = {
                        viewModel.setNotificationSoundEnabled(AppPreferencesRepository.SOUND_KEY_VIDEOS, it)
                    },
                    onOpenSystemChannel = {
                        LocalNotificationHelper.openChannelSettings(context, NotificationCategory.VIDEOS)
                    },
                    testTag = "sound_toggle_videos"
                )
                SoundToggleRow(
                    icon = Icons.Filled.LiveTv,
                    label = vString(R.string.notif_sound_live),
                    checked = toggles.liveEnabled,
                    onCheckedChange = {
                        viewModel.setNotificationSoundEnabled(AppPreferencesRepository.SOUND_KEY_LIVE, it)
                    },
                    onOpenSystemChannel = {
                        LocalNotificationHelper.openChannelSettings(context, NotificationCategory.LIVE)
                    },
                    testTag = "sound_toggle_live"
                )
                SoundToggleRow(
                    icon = Icons.Filled.PersonAdd,
                    label = vString(R.string.notif_sound_followers),
                    checked = toggles.followersEnabled,
                    onCheckedChange = {
                        viewModel.setNotificationSoundEnabled(AppPreferencesRepository.SOUND_KEY_FOLLOWERS, it)
                    },
                    onOpenSystemChannel = {
                        LocalNotificationHelper.openChannelSettings(context, NotificationCategory.FOLLOWERS)
                    },
                    testTag = "sound_toggle_followers"
                )
                SoundToggleRow(
                    icon = Icons.Filled.Favorite,
                    label = vString(R.string.notif_sound_interactions),
                    checked = toggles.interactionsEnabled,
                    onCheckedChange = {
                        viewModel.setNotificationSoundEnabled(AppPreferencesRepository.SOUND_KEY_INTERACTIONS, it)
                    },
                    onOpenSystemChannel = {
                        LocalNotificationHelper.openChannelSettings(context, NotificationCategory.INTERACTIONS)
                    },
                    testTag = "sound_toggle_interactions"
                )
                SoundToggleRow(
                    icon = Icons.Filled.CardGiftcard,
                    label = vString(R.string.notif_sound_gifts),
                    checked = toggles.giftsEnabled,
                    onCheckedChange = {
                        viewModel.setNotificationSoundEnabled(AppPreferencesRepository.SOUND_KEY_GIFTS, it)
                    },
                    onOpenSystemChannel = {
                        LocalNotificationHelper.openChannelSettings(context, NotificationCategory.GIFTS)
                    },
                    testTag = "sound_toggle_gifts"
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                SoundToggleRow(
                    icon = Icons.Filled.Forum,
                    label = vString(R.string.notif_sound_vyora_chat_tick),
                    checked = toggles.vyoraChatPrivateTickEnabled,
                    onCheckedChange = {
                        viewModel.setNotificationSoundEnabled(AppPreferencesRepository.SOUND_KEY_VYORA_CHAT_TICK, it)
                    },
                    onOpenSystemChannel = {
                        LocalNotificationHelper.openChannelSettings(context, NotificationCategory.VYORA_CHAT_PRIVATE)
                    },
                    testTag = "sound_toggle_vyora_chat_tick"
                )

                Spacer(modifier = Modifier.height(4.dp))
                OutlinedButton(
                    onClick = { LocalNotificationHelper.openAppNotificationSettings(context) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_system_notif_settings_btn")
                ) {
                    Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(vString(R.string.notif_sound_system_channels_btn))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("sound_settings_close_btn")) {
                Text(vString(R.string.vyora_chat_close_preview))
            }
        }
    )
}

@Composable
private fun SoundToggleRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onOpenSystemChannel: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onOpenSystemChannel,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = vString(R.string.notif_sound_open_channel_cd),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.testTag(testTag)
            )
        }
    }
}
