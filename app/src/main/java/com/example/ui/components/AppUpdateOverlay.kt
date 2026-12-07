package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AdminSettings
import com.example.data.model.AppVersionCheckResponse
import com.example.ui.theme.vString

private val UpdateActionBlue = Color(0xFF1976D2)
private val SkipActionBlueDarkBg = Color(0xFF4DA6FF)
private val SkipActionBlueLightBg = Color(0xFF0D5BD9)

@Composable
fun AppUpdateFullScreenOverlay(
    settings: AdminSettings,
    installedVersion: String,
    apiResult: AppVersionCheckResponse? = null,
    isCheckingInternalUpdate: Boolean = false,
    inAppDownloadProgress: Int? = null,
    isInAppUpdateDownloaded: Boolean = false,
    onRestartToApplyUpdate: () -> Unit = {},
    onUpdateNow: () -> Unit,
    onSkip: () -> Unit
) {
    val bodyMessage = (apiResult?.message?.takeIf { it.isNotBlank() } ?: settings.appUpdateMessage.trim())
    val isMandatory = apiResult?.isActuallyMandatory(installedVersion)
        ?: settings.isMandatoryUpdate(installedVersion)
    val isDarkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val skipBlueText = if (isDarkSurface) SkipActionBlueDarkBg else SkipActionBlueLightBg
    val skipBlueBg = UpdateActionBlue.copy(alpha = if (isDarkSurface) 0.18f else 0.10f)
    val skipBlueBorder = if (isDarkSurface) SkipActionBlueDarkBg else UpdateActionBlue

    BackHandler(enabled = true) {
        if (!isMandatory) {
            onSkip()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .systemBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .testTag("app_update_fullscreen_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.5.dp, UpdateActionBlue.copy(alpha = 0.65f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = UpdateActionBlue.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, UpdateActionBlue.copy(alpha = 0.5f)),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.SystemUpdate,
                                contentDescription = vString(R.string.app_update_overlay_title),
                                tint = skipBlueText,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = vString(R.string.app_update_overlay_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = UpdateActionBlue.copy(alpha = 0.14f),
                            modifier = Modifier.testTag("app_update_version_comparison_badge")
                        ) {
                            val latestV = apiResult?.latestVersion?.takeIf { it.isNotBlank() } ?: settings.resolvedAppLatestVersion()
                            val displayVersionText = if (latestV.isNotBlank() && installedVersion.isNotBlank()) {
                                vString(R.string.app_update_version_compare_badge, installedVersion, latestV)
                            } else if (latestV.isNotBlank()) {
                                "Latest v$latestV"
                            } else {
                                vString(R.string.app_update_new_link_badge)
                            }
                            Text(
                                text = displayVersionText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = skipBlueText,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        if (isMandatory) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFE53935).copy(alpha = 0.15f),
                                border = BorderStroke(1.dp, Color(0xFFE53935).copy(alpha = 0.4f)),
                                modifier = Modifier.testTag("app_update_mandatory_badge")
                            ) {
                                Text(
                                    text = vString(R.string.app_update_mandatory_badge_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFE53935),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                Text(
                    text = bodyMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis
                )

                if (isInAppUpdateDownloaded) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF10B981).copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_update_ready_banner")
                    ) {
                        Text(
                            text = vString(R.string.app_update_ready_banner),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF10B981),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                } else if (inAppDownloadProgress != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_update_progress_box"),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = vString(R.string.app_update_downloading_in_app, inAppDownloadProgress.coerceIn(0, 100)),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = skipBlueText
                        )
                        LinearProgressIndicator(
                            progress = { (inAppDownloadProgress.coerceIn(0, 100) / 100f) },
                            color = UpdateActionBlue,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = if (isInAppUpdateDownloaded) onRestartToApplyUpdate else onUpdateNow,
                        enabled = !isCheckingInternalUpdate && (isInAppUpdateDownloaded || inAppDownloadProgress == null),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = UpdateActionBlue,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(if (isMandatory) 1f else 1.25f)
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("app_update_now_button")
                    ) {
                        if (isCheckingInternalUpdate) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = vString(R.string.app_update_internal_checking),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isInAppUpdateDownloaded) {
                                    vString(R.string.app_update_ready_restart_btn)
                                } else {
                                    vString(R.string.app_update_now_btn)
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (!isMandatory) {
                        OutlinedButton(
                            onClick = onSkip,
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = skipBlueBg,
                                contentColor = skipBlueText
                            ),
                            border = BorderStroke(1.5.dp, skipBlueBorder),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("app_update_skip_button")
                        ) {
                            Text(
                                text = vString(R.string.app_update_skip_btn),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
