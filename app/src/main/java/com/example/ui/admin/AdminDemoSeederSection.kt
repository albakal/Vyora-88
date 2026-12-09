package com.example.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.remote.DemoCategoryOption
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminDemoSeederSection(
    isBusy: Boolean,
    lastSummary: String?,
    currentSeededUsersCount: Int,
    currentSeededVideosCount: Int,
    enabled: Boolean,
    onSeedDemoData: (selectedCategories: Set<String>, videosPerCategory: Int, includeUsers: Boolean) -> Unit,
    onClearDemoData: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    val allCategoryIds = remember { DemoCategoryOption.entries.map { it.id }.toSet() }
    var selectedCategories by remember { mutableStateOf(allCategoryIds) }
    var videosPerCategory by remember { mutableIntStateOf(3) }
    var includeUsers by remember { mutableStateOf(true) }
    var showClearConfirm by remember { mutableStateOf(false) }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
            .fillMaxWidth()
            .testTag("admin_demo_seed_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Filled.Stars,
                    contentDescription = null,
                    tint = VyoraTheme.tokens.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = vString(R.string.admin_demo_seed_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = vString(R.string.admin_demo_seed_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = EmeraldLive.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Link,
                            contentDescription = null,
                            tint = EmeraldLive,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = vString(R.string.admin_demo_seed_zero_storage_badge),
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldLive,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (currentSeededVideosCount > 0 || currentSeededUsersCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = VyoraTheme.tokens.secondary.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = if (isArabic) {
                                "$currentSeededVideosCount فيديو • $currentSeededUsersCount حساب"
                            } else {
                                "$currentSeededVideosCount videos • $currentSeededUsersCount users"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = VyoraTheme.tokens.secondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = vString(R.string.admin_demo_seed_categories_label, selectedCategories.size),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = { selectedCategories = allCategoryIds },
                    enabled = enabled && !isBusy,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("admin_demo_seed_select_all_btn")
                ) {
                    Text(vString(R.string.admin_demo_seed_select_all))
                }
                TextButton(
                    onClick = { selectedCategories = emptySet() },
                    enabled = enabled && !isBusy && selectedCategories.isNotEmpty(),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("admin_demo_seed_clear_sel_btn")
                ) {
                    Text(vString(R.string.admin_demo_seed_clear_selection))
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                DemoCategoryOption.entries.forEach { option ->
                    val selected = option.id in selectedCategories
                    FilterChip(
                        selected = selected,
                        enabled = enabled && !isBusy,
                        onClick = {
                            selectedCategories = if (selected) {
                                selectedCategories - option.id
                            } else {
                                selectedCategories + option.id
                            }
                        },
                        leadingIcon = if (selected) {
                            {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else null,
                        label = { Text(option.label(isArabic)) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("admin_demo_seed_cat_${option.id}")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = vString(R.string.admin_demo_seed_per_cat_label, videosPerCategory),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 2, 3).forEach { count ->
                        FilterChip(
                            selected = videosPerCategory == count,
                            enabled = enabled && !isBusy,
                            onClick = { videosPerCategory = count },
                            label = { Text(count.toString()) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("admin_demo_seed_count_$count")
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = vString(R.string.admin_demo_seed_include_users),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                )
                Switch(
                    checked = includeUsers,
                    enabled = enabled && !isBusy,
                    onCheckedChange = { includeUsers = it },
                    modifier = Modifier.testTag("admin_demo_seed_include_users_switch")
                )
            }

            if (isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (!lastSummary.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = VyoraTheme.tokens.primary.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = lastSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = VyoraTheme.tokens.primary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        onSeedDemoData(selectedCategories, videosPerCategory, includeUsers)
                    },
                    enabled = enabled && !isBusy && selectedCategories.isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("admin_demo_seed_inject_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(vString(R.string.admin_demo_seed_running_btn))
                    } else {
                        Icon(
                            imageVector = Icons.Filled.PlayCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(vString(R.string.admin_demo_seed_inject_btn))
                    }
                }

                OutlinedButton(
                    onClick = { showClearConfirm = true },
                    enabled = enabled && !isBusy,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonError),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("admin_demo_seed_clear_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = vString(R.string.admin_demo_seed_clear_btn),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(vString(R.string.admin_demo_seed_clear_btn))
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(vString(R.string.admin_demo_seed_clear_dialog_title)) },
            text = { Text(vString(R.string.admin_demo_seed_clear_dialog_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirm = false
                        onClearDemoData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonError),
                    modifier = Modifier.testTag("admin_demo_seed_confirm_delete_button")
                ) {
                    Text(vString(R.string.admin_demo_seed_clear_confirm_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(vString(R.string.cancel_action))
                }
            }
        )
    }
}
