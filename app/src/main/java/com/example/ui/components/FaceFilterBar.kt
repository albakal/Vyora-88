package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.example.media.ViewportScaleMode
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun FaceFilterOverlayCanvas(
    preset: FaceFilterPreset,
    faces: List<NormalizedFaceLandmarks>,
    modifier: Modifier = Modifier,
    scaleMode: ViewportScaleMode = ViewportScaleMode.FILL_CENTER,
    beautyIntensity: Float = 0.72f
) {
    if (preset == FaceFilterPreset.NONE) return
    var animTimeSec by remember(preset) { mutableFloatStateOf(0f) }

    LaunchedEffect(preset) {
        if (preset.category == FaceFilterCategory.FUNNY) {
            val startNs = System.nanoTime()
            while (true) {
                withFrameNanos { nowNs ->
                    animTimeSec = ((nowNs - startNs) / 1_000_000_000.0).toFloat()
                }
            }
        } else {
            animTimeSec = 0f
        }
    }

    Canvas(modifier = modifier) {
        drawIntoCanvas { canvas ->
            FaceFilterProcessor.drawFilterOnCanvas(
                canvas = canvas.nativeCanvas,
                width = size.width,
                height = size.height,
                preset = preset,
                faces = faces,
                scaleMode = scaleMode,
                beautyIntensity = beautyIntensity,
                animTimeSec = animTimeSec
            )
        }
    }
}

/**
 * Snapchat-style smooth snap-scrolling bottom lens carousel with centered reticle ring,
 * spring scale magnification, category switcher, and live Beauty intensity calibration.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FaceFilterBar(
    selectedPreset: FaceFilterPreset,
    onSelectPreset: (FaceFilterPreset) -> Unit,
    modifier: Modifier = Modifier,
    beautyIntensity: Float = 0.72f,
    onBeautyIntensityChange: ((Float) -> Unit)? = null
) {
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var categoryFilter by remember { mutableStateOf<FaceFilterCategory?>(null) }

    val presets = remember(categoryFilter) {
        when (categoryFilter) {
            null -> FaceFilterPreset.entries
            else -> listOf(FaceFilterPreset.NONE) + FaceFilterPreset.entries.filter { it.category == categoryFilter }
        }
    }

    val listState = rememberLazyListState()
    val snapBehavior = rememberSnapFlingBehavior(lazyListState = listState)

    // Determine which lens is closest to the horizontal center reticle
    val centeredIndex by remember(presets) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val visible = layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) 0
            else {
                val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                visible.minByOrNull { item ->
                    abs((item.offset + item.size / 2) - viewportCenter)
                }?.index ?: 0
            }
        }
    }

    // Snap carousel smoothly whenever scroll fling settles, just like Snapchat Lenses
    LaunchedEffect(presets) {
        snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
            .filter { scrolling -> !scrolling }
            .map { centeredIndex }
            .collect { centerIdx ->
                val target = presets.getOrNull(centerIdx)
                if (target != null && target != selectedPreset) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectPreset(target)
                }
            }
    }

    // Keep carousel aligned when preset changes programmatically or category switches
    LaunchedEffect(selectedPreset, presets) {
        val targetIdx = presets.indexOf(selectedPreset)
        if (targetIdx >= 0 && !listState.isScrollInProgress && targetIdx != centeredIndex) {
            listState.animateScrollToItem(targetIdx)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("face_filter_bar"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Optional cohesive beauty calibration slider when a Beauty lens is active
        AnimatedVisibility(
            visible = selectedPreset.category == FaceFilterCategory.BEAUTY && onBeautyIntensityChange != null
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.Black.copy(alpha = 0.56f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = vString(R.string.ar_beauty_intensity_label, (beautyIntensity * 100).toInt()),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Slider(
                        value = beautyIntensity,
                        onValueChange = { onBeautyIntensityChange?.invoke(it.coerceIn(0.1f, 1f)) },
                        valueRange = 0.1f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = VyoraTheme.tokens.secondary,
                            activeTrackColor = VyoraTheme.tokens.secondary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("beauty_intensity_slider")
                    )
                }
            }
        }

        // Category pills centered sleekly above the lens wheel
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterCategoryPill(
                label = vString(R.string.filter_category_all),
                selected = categoryFilter == null,
                onClick = { categoryFilter = null }
            )
            Spacer(modifier = Modifier.width(8.dp))
            FilterCategoryPill(
                label = vString(R.string.filter_category_beauty),
                selected = categoryFilter == FaceFilterCategory.BEAUTY,
                onClick = { categoryFilter = FaceFilterCategory.BEAUTY }
            )
            Spacer(modifier = Modifier.width(8.dp))
            FilterCategoryPill(
                label = vString(R.string.filter_category_funny),
                selected = categoryFilter == FaceFilterCategory.FUNNY,
                onClick = { categoryFilter = FaceFilterCategory.FUNNY }
            )
        }

        // Snapchat-style horizontal snap lens carousel with central reticle ring
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val itemWidth = 72.dp
            val edgePadding = ((maxWidth - itemWidth) / 2).coerceAtLeast(16.dp)

            LazyRow(
                state = listState,
                flingBehavior = snapBehavior,
                contentPadding = PaddingValues(horizontal = edgePadding),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(presets, key = { _, p -> p.id }) { index, preset ->
                    val isSelected = preset == selectedPreset
                    val isCentered = index == centeredIndex
                    val targetScale = when {
                        isSelected -> 1.18f
                        isCentered -> 1.06f
                        else -> 0.88f
                    }
                    val scale by animateFloatAsState(
                        targetValue = targetScale,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        label = "lensScale"
                    )
                    val tokens = VyoraTheme.tokens
                    val ringBrush = when (preset.category) {
                        FaceFilterCategory.BEAUTY -> Brush.linearGradient(listOf(tokens.secondary, tokens.primary))
                        FaceFilterCategory.FUNNY -> Brush.linearGradient(listOf(tokens.tertiary, Color(0xFFF59E0B)))
                        FaceFilterCategory.NONE -> Brush.linearGradient(
                            listOf(Color.White.copy(alpha = 0.65f), Color.White.copy(alpha = 0.28f))
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(itemWidth)
                            .minimumInteractiveComponentSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                alpha = if (isSelected || isCentered) 1f else 0.78f
                            }
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectPreset(preset)
                                scope.launch {
                                    listState.animateScrollToItem(index)
                                }
                            }
                            .testTag("face_filter_item_${preset.id}")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) tokens.primary.copy(alpha = 0.42f)
                                    else Color.Black.copy(alpha = 0.56f)
                                )
                                .border(
                                    width = if (isSelected) 3.dp else 1.4.dp,
                                    brush = ringBrush,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = preset.badgeEmoji, fontSize = 24.sp)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = preset.localizedLabel(isArabic),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) tokens.secondary else Color.White,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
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
        color = if (selected) VyoraTheme.tokens.primary else Color.Black.copy(alpha = 0.52f),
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
