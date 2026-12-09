package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

data class LargeGiftAnimationModel(
    val giftId: String,
    val title: String,
    val emoji: String,
    val senderName: String,
    val receiverName: String = ""
)

@Composable
fun LargeGiftImmersiveAnimationOverlay(
    animationModel: LargeGiftAnimationModel?,
    onDismiss: () -> Unit
) {
    if (animationModel == null) return

    val scaleAnim = remember { Animatable(0.2f) }
    val rotationAnim = remember { Animatable(0f) }

    LaunchedEffect(animationModel.giftId) {
        scaleAnim.animateTo(
            targetValue = 1.15f,
            animationSpec = tween(durationMillis = 600, easing = LinearEasing)
        )
        scaleAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 300)
        )
        delay(2600L)
        onDismiss()
    }

    LaunchedEffect(Unit) {
        rotationAnim.animateTo(
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.85f))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        // Glowing Background Rays / Circle
        Box(
            modifier = Modifier
                .size(320.dp)
                .rotate(rotationAnim.value)
                .background(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color(0xFFFFD700).copy(alpha = 0.4f),
                            Color(0xFFFF4500).copy(alpha = 0.4f),
                            Color(0xFFFF1493).copy(alpha = 0.4f),
                            Color(0xFFFFD700).copy(alpha = 0.4f)
                        )
                    ),
                    shape = MaterialTheme.shapes.extraLarge
                )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.scale(scaleAnim.value)
        ) {
            Text(
                text = animationModel.emoji,
                fontSize = 110.sp
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = animationModel.title,
                style = MaterialTheme.typography.headlineLarge,
                color = Color(0xFFFFD700),
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "أرسل هدية فاخرة بواسطة @${animationModel.senderName}",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )
            if (animationModel.receiverName.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "إلى المبدع: ${animationModel.receiverName}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.LightGray
                )
            }
        }
    }
}
