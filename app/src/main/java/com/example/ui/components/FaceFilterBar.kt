package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.media.FaceFilterCategory
import com.example.media.FaceFilterPreset
import com.example.media.FaceFilterProcessor
import com.example.media.NormalizedFaceLandmarks
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.PulseMagenta
import com.example.ui.theme.vString

@Composable
fun FaceFilterOverlayCanvas(
    preset: FaceFilterPreset,
    faces: List<NormalizedFaceLandmarks>,
    modifier: Modifier = Modifier
) {
    if (preset == FaceFilterPreset.NONE) return
    Canvas(modifier = modifier) {
        drawIntoCanvas { canvas ->
            FaceFilterProcessor.drawFilterOnCanvas(
                canvas = canvas.nativeCanvas,
                width = size.width,
                height = size.height,
                preset = preset,
                faces = faces
            )
        }
    }
}

@Composable
fun FaceFilterBar(
    selectedPreset: FaceFilterPreset,
    onSelectPreset: (FaceFilterPreset) -> Unit,
    modifier: Modifier = Modifier
) {
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    var categoryFilter by remember { mutableStateOf<FaceFilterCategory?>(null) }

    val presets = remember(categoryFilter) {
        when (categoryFilter) {
            null -> FaceFilterPreset.entries
            else -> listOf(FaceFilterPreset.NONE) + FaceFilterPreset.entries.filter { it.category == categoryFilter }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("face_filter_bar"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterCategoryPill(
                label = vString(R.string.filter_category_all),
                selected = categoryFilter == null,
                onClick = { categoryFilter = null }
            )
            FilterCategoryPill(
                label = vString(R.string.filter_category_beauty),
                selected = categoryFilter == FaceFilterCategory.BEAUTY,
                onClick = { categoryFilter = FaceFilterCategory.BEAUTY }
            )
            FilterCategoryPill(
                label = vString(R.string.filter_category_funny),
                selected = categoryFilter == FaceFilterCategory.FUNNY,
                onClick = { categoryFilter = FaceFilterCategory.FUNNY }
            )
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(presets, key = { it.id }) { preset ->
                val isSelected = preset == selectedPreset
                val ringBrush = when (preset.category) {
                    FaceFilterCategory.BEAUTY -> Brush.linearGradient(listOf(NeonCyan, ElectricViolet))
                    FaceFilterCategory.FUNNY -> Brush.linearGradient(listOf(PulseMagenta, Color(0xFFF59E0B)))
                    FaceFilterCategory.NONE -> Brush.linearGradient(listOf(Color.White.copy(alpha = 0.5f), Color.White.copy(alpha = 0.25f)))
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(68.dp)
                        .minimumInteractiveComponentSize()
                        .clickable { onSelectPreset(preset) }
                        .testTag("face_filter_item_${preset.id}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) ElectricViolet.copy(alpha = 0.35f)
                                else Color.Black.copy(alpha = 0.55f)
                            )
                            .border(
                                width = if (isSelected) 2.5.dp else 1.2.dp,
                                brush = ringBrush,
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = preset.badgeEmoji, fontSize = 22.sp)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = preset.localizedLabel(isArabic),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) NeonCyan else Color.White,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterCategoryPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) ElectricViolet else Color.Black.copy(alpha = 0.55f),
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}
