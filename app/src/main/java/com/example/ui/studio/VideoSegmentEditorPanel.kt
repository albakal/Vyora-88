package com.example.ui.studio

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.media.VideoSegmentClip
import com.example.media.VideoSegmentEditor
import com.example.media.VideoSegmentMath
import com.example.ui.theme.AppThemeCatalog
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.VyoraThemeIcon
import com.example.ui.theme.VyoraThemeIconKind
import com.example.ui.theme.vString
import kotlin.math.roundToLong

@Composable
fun VideoSegmentEditorPanel(
    videoUri: Uri,
    durationMs: Long,
    currentPositionMs: Long,
    segments: List<VideoSegmentClip>,
    isPreviewingSelected: Boolean,
    isExporting: Boolean,
    exportProgress: Int,
    isBusy: Boolean,
    onSegmentsChange: (List<VideoSegmentClip>) -> Unit,
    onSeekTo: (Long) -> Unit,
    onTogglePreviewSelected: () -> Unit,
    onApplySegments: () -> Unit,
    onShowWarning: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tokens = VyoraTheme.tokens
    var expanded by remember { mutableStateOf(true) }
    var thumbnails by remember(videoUri) { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    var focusedSegmentId by remember(videoUri) { mutableStateOf(segments.firstOrNull()?.id ?: "seg_0") }

    val minOneWarning = vString(R.string.studio_segment_min_one_warning)

    LaunchedEffect(videoUri, durationMs) {
        if (durationMs > 0L) {
            thumbnails = VideoSegmentEditor.extractThumbnails(context, videoUri, durationMs, count = 8)
        }
    }

    LaunchedEffect(segments) {
        if (segments.isNotEmpty() && segments.none { it.id == focusedSegmentId }) {
            focusedSegmentId = segments.first().id
        }
    }

    val safeDurationMs = durationMs.coerceAtLeast(VideoSegmentMath.MIN_SEGMENT_DURATION_MS)
    val selectedCount = segments.count { it.isSelected }
    val totalSelectedMs = VideoSegmentMath.totalSelectedDurationMs(segments)
    val focusedSegment = segments.firstOrNull { it.id == focusedSegmentId } ?: segments.firstOrNull()
    val needsExport = VideoSegmentMath.needsSegmentExport(segments, safeDurationMs)
    val canSplitAtPlayhead = VideoSegmentMath.splitSegmentAt(segments, currentPositionMs, safeDurationMs) != segments

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.28f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_segment_editor_panel")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .testTag("studio_segment_editor_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    VyoraThemeIcon(
                        kind = VyoraThemeIconKind.EDIT,
                        contentDescription = null,
                        size = 20.dp,
                        isSelected = true,
                        tintOverride = if (tokens.id == AppThemeCatalog.THEME_DEFAULT) tokens.primary else null
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = vString(R.string.studio_segment_editor_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (segments.isNotEmpty()) {
                            Text(
                                text = vString(
                                    R.string.studio_segment_selected_summary,
                                    selectedCount,
                                    segments.size,
                                    VideoSegmentMath.formatTimestampMs(totalSelectedMs)
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded && durationMs > 0L) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = vString(R.string.studio_segment_pick_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Visual Filmstrip + Segment Highlight Overlay + Playhead
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(58.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Black)
                                .pointerInput(safeDurationMs, isExporting) {
                                    detectTapGestures { offset ->
                                        if (!isExporting && size.width > 0) {
                                            val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                            onSeekTo((frac * safeDurationMs).roundToLong())
                                        }
                                    }
                                }
                                .testTag("studio_segment_filmstrip")
                        ) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                if (thumbnails.isEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(tokens.primary.copy(alpha = 0.18f))
                                    )
                                } else {
                                    thumbnails.forEach { bmp ->
                                        Image(
                                            bitmap = bmp,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                        )
                                    }
                                }
                            }

                            val primaryColor = tokens.primary
                            val secondaryColor = tokens.secondary
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val totalW = size.width
                                val totalH = size.height
                                if (totalW > 0f && safeDurationMs > 0L) {
                                    segments.forEach { seg ->
                                        val leftX = (seg.startMs.toFloat() / safeDurationMs.toFloat()).coerceIn(0f, 1f) * totalW
                                        val rightX = (seg.endMs.toFloat() / safeDurationMs.toFloat()).coerceIn(0f, 1f) * totalW
                                        val segW = (rightX - leftX).coerceAtLeast(2f)
                                        if (!seg.isSelected) {
                                            drawRect(
                                                color = Color.Black.copy(alpha = 0.68f),
                                                topLeft = Offset(leftX, 0f),
                                                size = Size(segW, totalH)
                                            )
                                        } else {
                                            drawRect(
                                                color = secondaryColor.copy(alpha = 0.22f),
                                                topLeft = Offset(leftX, 0f),
                                                size = Size(segW, totalH)
                                            )
                                        }
                                        val strokeColor = if (seg.id == focusedSegment?.id) primaryColor else Color.White.copy(alpha = 0.55f)
                                        val strokeWidth = if (seg.id == focusedSegment?.id) 3.dp.toPx() else 1.dp.toPx()
                                        drawRect(
                                            color = strokeColor,
                                            topLeft = Offset(leftX, 0f),
                                            size = Size(segW, totalH),
                                            style = Stroke(width = strokeWidth)
                                        )
                                    }

                                    val playX = (currentPositionMs.toFloat() / safeDurationMs.toFloat()).coerceIn(0f, 1f) * totalW
                                    drawLine(
                                        color = Color.White,
                                        start = Offset(playX, 0f),
                                        end = Offset(playX, totalH),
                                        strokeWidth = 2.5.dp.toPx()
                                    )
                                }
                            }
                        }
                    }

                    // Split Presets + Split At Playhead Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = false,
                            enabled = canSplitAtPlayhead && !isExporting && !isBusy,
                            onClick = {
                                val updated = VideoSegmentMath.splitSegmentAt(segments, currentPositionMs, safeDurationMs)
                                onSegmentsChange(updated)
                            },
                            leadingIcon = {
                                Icon(Icons.Filled.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text(vString(R.string.studio_segment_split_at_playhead)) },
                            modifier = Modifier.testTag("studio_split_playhead_btn")
                        )

                        listOf(
                            2 to (R.string.studio_segment_split_2x to "studio_split_2x_btn"),
                            3 to (R.string.studio_segment_split_3x to "studio_split_3x_btn"),
                            4 to (R.string.studio_segment_split_4x to "studio_split_4x_btn")
                        ).forEach { (parts, meta) ->
                            val (labelRes, tag) = meta
                            FilterChip(
                                selected = segments.size == parts,
                                enabled = safeDurationMs >= parts * VideoSegmentMath.MIN_SEGMENT_DURATION_MS && !isExporting && !isBusy,
                                onClick = {
                                    val split = VideoSegmentMath.splitEqually(safeDurationMs, parts)
                                    onSegmentsChange(split)
                                    split.firstOrNull()?.let { focusedSegmentId = it.id }
                                },
                                label = { Text(vString(labelRes)) },
                                modifier = Modifier.testTag(tag)
                            )
                        }

                        FilterChip(
                            selected = false,
                            enabled = (segments.size > 1 || needsExport) && !isExporting && !isBusy,
                            onClick = {
                                val reset = VideoSegmentMath.initialSegment(safeDurationMs)
                                onSegmentsChange(reset)
                                reset.firstOrNull()?.let { focusedSegmentId = it.id }
                            },
                            leadingIcon = {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text(vString(R.string.studio_segment_reset)) },
                            modifier = Modifier.testTag("studio_split_reset_btn")
                        )
                    }

                    // Segment Selector Cards (supports picking scattered / non-contiguous parts)
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp)
                    ) {
                        itemsIndexed(segments, key = { _, item -> item.id }) { index, seg ->
                            val isFocused = seg.id == focusedSegment?.id
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = when {
                                    isFocused -> tokens.primary.copy(alpha = 0.22f)
                                    seg.isSelected -> MaterialTheme.colorScheme.surface
                                    else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
                                },
                                border = BorderStroke(
                                    width = if (isFocused) 1.5.dp else 1.dp,
                                    color = when {
                                        isFocused -> tokens.primary
                                        seg.isSelected -> tokens.secondary.copy(alpha = 0.65f)
                                        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                    }
                                ),
                                modifier = Modifier
                                    .clickable(enabled = !isExporting && !isBusy) {
                                        focusedSegmentId = seg.id
                                        onSeekTo(seg.startMs)
                                    }
                                    .testTag("studio_segment_chip_${seg.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(start = 4.dp, end = 10.dp, top = 4.dp, bottom = 4.dp)
                                ) {
                                    IconButton(
                                        onClick = {
                                            if (seg.isSelected && selectedCount <= 1) {
                                                onShowWarning(minOneWarning)
                                            } else {
                                                onSegmentsChange(VideoSegmentMath.toggleSelection(segments, seg.id))
                                            }
                                        },
                                        enabled = !isExporting && !isBusy,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("studio_segment_toggle_${seg.id}")
                                    ) {
                                        Icon(
                                            imageVector = if (seg.isSelected) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                                            contentDescription = vString(R.string.studio_segment_item_label, index + 1),
                                            tint = if (seg.isSelected) tokens.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = vString(R.string.studio_segment_item_label, index + 1),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${VideoSegmentMath.formatTimestampMs(seg.startMs)} - ${VideoSegmentMath.formatTimestampMs(seg.endMs)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (seg.isSelected) tokens.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Trim Slider + Stepper Buttons for Focused Segment
                    if (focusedSegment != null) {
                        val partIndex = segments.indexOfFirst { it.id == focusedSegment.id }.coerceAtLeast(0)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = vString(R.string.studio_segment_item_label, partIndex + 1),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.primary
                                    )
                                    Text(
                                        text = "${VideoSegmentMath.formatTimestampMs(focusedSegment.startMs)} → ${VideoSegmentMath.formatTimestampMs(focusedSegment.endMs)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = tokens.secondary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    RangeSlider(
                                        value = focusedSegment.startMs.toFloat()..focusedSegment.endMs.toFloat(),
                                        onValueChange = { range ->
                                            val newStart = range.start.roundToLong()
                                            val newEnd = range.endInclusive.roundToLong()
                                            val updated = VideoSegmentMath.updateTrim(
                                                segments = segments,
                                                segmentId = focusedSegment.id,
                                                newStartMs = newStart,
                                                newEndMs = newEnd,
                                                maxDurationMs = safeDurationMs
                                            )
                                            onSegmentsChange(updated)
                                            val updatedSeg = updated.firstOrNull { it.id == focusedSegment.id }
                                            if (updatedSeg != null) {
                                                if (updatedSeg.startMs != focusedSegment.startMs) {
                                                    onSeekTo(updatedSeg.startMs)
                                                } else if (updatedSeg.endMs != focusedSegment.endMs) {
                                                    onSeekTo((updatedSeg.endMs - 300L).coerceAtLeast(updatedSeg.startMs))
                                                }
                                            }
                                        },
                                        valueRange = 0f..safeDurationMs.toFloat(),
                                        enabled = !isExporting && !isBusy,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("studio_segment_trim_slider")
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = vString(
                                            R.string.studio_segment_start_label,
                                            VideoSegmentMath.formatTimestampMs(focusedSegment.startMs)
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        TrimStepButton(
                                            label = "-0.5s",
                                            enabled = focusedSegment.startMs > 0L && !isExporting && !isBusy,
                                            testTag = "studio_trim_start_minus_btn"
                                        ) {
                                            val newStart = (focusedSegment.startMs - 500L).coerceAtLeast(0L)
                                            onSegmentsChange(
                                                VideoSegmentMath.updateTrim(
                                                    segments, focusedSegment.id, newStart, focusedSegment.endMs, safeDurationMs
                                                )
                                            )
                                            onSeekTo(newStart)
                                        }
                                        TrimStepButton(
                                            label = "+0.5s",
                                            enabled = focusedSegment.startMs + 500L + VideoSegmentMath.MIN_SEGMENT_DURATION_MS <= focusedSegment.endMs && !isExporting && !isBusy,
                                            testTag = "studio_trim_start_plus_btn"
                                        ) {
                                            val newStart = focusedSegment.startMs + 500L
                                            onSegmentsChange(
                                                VideoSegmentMath.updateTrim(
                                                    segments, focusedSegment.id, newStart, focusedSegment.endMs, safeDurationMs
                                                )
                                            )
                                            onSeekTo(newStart)
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = vString(
                                            R.string.studio_segment_end_label,
                                            VideoSegmentMath.formatTimestampMs(focusedSegment.endMs)
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        TrimStepButton(
                                            label = "-0.5s",
                                            enabled = focusedSegment.endMs - 500L >= focusedSegment.startMs + VideoSegmentMath.MIN_SEGMENT_DURATION_MS && !isExporting && !isBusy,
                                            testTag = "studio_trim_end_minus_btn"
                                        ) {
                                            val newEnd = focusedSegment.endMs - 500L
                                            onSegmentsChange(
                                                VideoSegmentMath.updateTrim(
                                                    segments, focusedSegment.id, focusedSegment.startMs, newEnd, safeDurationMs
                                                )
                                            )
                                            onSeekTo((newEnd - 300L).coerceAtLeast(focusedSegment.startMs))
                                        }
                                        TrimStepButton(
                                            label = "+0.5s",
                                            enabled = focusedSegment.endMs < safeDurationMs && !isExporting && !isBusy,
                                            testTag = "studio_trim_end_plus_btn"
                                        ) {
                                            val newEnd = (focusedSegment.endMs + 500L).coerceAtMost(safeDurationMs)
                                            onSegmentsChange(
                                                VideoSegmentMath.updateTrim(
                                                    segments, focusedSegment.id, focusedSegment.startMs, newEnd, safeDurationMs
                                                )
                                            )
                                            onSeekTo((newEnd - 300L).coerceAtLeast(focusedSegment.startMs))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (isExporting) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            LinearProgressIndicator(
                                progress = { (exportProgress / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = vString(R.string.studio_segment_exporting, exportProgress),
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.secondary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onTogglePreviewSelected,
                            enabled = !isExporting && !isBusy && selectedCount > 0,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("studio_preview_segments_btn")
                        ) {
                            Icon(
                                imageVector = if (isPreviewingSelected) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = vString(R.string.studio_segment_preview_btn),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Button(
                            onClick = onApplySegments,
                            enabled = needsExport && !isExporting && !isBusy && selectedCount > 0,
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.secondary),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("studio_apply_segments_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.MergeType, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = vString(R.string.studio_segment_apply_btn),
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

@Composable
private fun TrimStepButton(
    label: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (enabled) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = if (enabled) 0.45f else 0.15f)
        ),
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
            )
        }
    }
}
