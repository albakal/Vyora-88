package com.example.ui.messages

import android.content.Context
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class VyoraChatProfile(
    val name: String = "",
    val pseudonym: String = "",
    val birthdate: String = "",
    val age: Int = 0,
    val country: String = "",
    val avatarUri: String = "",
    val isRegistered: Boolean = false,
    val selectedRoomId: String = "room_global",
    val vyoraRank: Int = 1
)

object VyoraChatPrefs {
    private const val PREFS_NAME = "vyora_chat_user_profile"
    private const val KEY_REGISTERED = "registered"
    private const val KEY_NAME = "name"
    private const val KEY_PSEUDONYM = "pseudonym"
    private const val KEY_BIRTHDATE = "birthdate"
    private const val KEY_AGE = "age"
    private const val KEY_COUNTRY = "country"
    private const val KEY_AVATAR = "avatar_uri"
    private const val KEY_SELECTED_ROOM = "selected_room"
    private const val KEY_RANK = "vyora_rank"

    fun isRegistered(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_REGISTERED, false)
    }

    fun getProfile(context: Context): VyoraChatProfile {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return VyoraChatProfile(
            name = sp.getString(KEY_NAME, "").orEmpty(),
            pseudonym = sp.getString(KEY_PSEUDONYM, "").orEmpty(),
            birthdate = sp.getString(KEY_BIRTHDATE, "").orEmpty(),
            age = sp.getInt(KEY_AGE, 0).coerceIn(0, 120),
            country = sp.getString(KEY_COUNTRY, "").orEmpty(),
            avatarUri = sp.getString(KEY_AVATAR, "").orEmpty(),
            isRegistered = sp.getBoolean(KEY_REGISTERED, false),
            selectedRoomId = sp.getString(KEY_SELECTED_ROOM, "room_global").orEmpty().ifBlank { "room_global" },
            vyoraRank = sp.getInt(KEY_RANK, 1).coerceIn(1, 20)
        )
    }

    fun saveProfile(context: Context, profile: VyoraChatProfile) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_REGISTERED, true)
            .putString(KEY_NAME, profile.name)
            .putString(KEY_PSEUDONYM, profile.pseudonym)
            .putString(KEY_BIRTHDATE, profile.birthdate)
            .putInt(KEY_AGE, profile.age.coerceIn(0, 120))
            .putString(KEY_COUNTRY, profile.country)
            .putString(KEY_AVATAR, profile.avatarUri)
            .putString(KEY_SELECTED_ROOM, profile.selectedRoomId)
            .putInt(KEY_RANK, profile.vyoraRank.coerceIn(1, 20))
            .apply()
    }
}

enum class VyoraChatSectionTab {
    ROOMS,
    FRIENDS,
    AVAILABLE_USERS
}

@Composable
fun GreenOnlineLamp(
    modifier: Modifier = Modifier,
    size: Dp = 9.dp,
    showLabel: Boolean = false,
    label: String = "متصل"
) {
    val infiniteTransition = rememberInfiniteTransition(label = "green_lamp_anim")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "lamp_glow"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(Color(0xFF00E676).copy(alpha = alpha))
        )
        if (showLabel) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF00E676),
                fontWeight = FontWeight.Bold
            )
        }
    }
}
