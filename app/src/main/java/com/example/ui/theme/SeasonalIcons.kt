package com.example.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class VyoraThemeIconKind {
    HOME,
    FRIENDS,
    CREATE_ADD,
    MESSAGES,
    PROFILE,
    LIKE,
    COMMENT,
    BOOKMARK,
    SHARE,
    DOWNLOAD,
    MUSIC,
    LIVE,
    SEARCH,
    EXPLORE,
    NOTIFICATIONS,
    SETTINGS,
    THEME_PALETTE,
    WALLET,
    GIFT,
    CAMERA,
    VIDEO_CLIP,
    EDIT,
    SUPPORT,
    ADMIN,
    AGENCY,
    EARN,
    VERIFIED_ACCENT
}

fun defaultMaterialIconFor(kind: VyoraThemeIconKind): ImageVector = when (kind) {
    VyoraThemeIconKind.HOME -> Icons.Filled.Home
    VyoraThemeIconKind.FRIENDS -> Icons.Filled.People
    VyoraThemeIconKind.CREATE_ADD -> Icons.Filled.AddCircle
    VyoraThemeIconKind.MESSAGES -> Icons.AutoMirrored.Filled.Chat
    VyoraThemeIconKind.PROFILE -> Icons.Filled.Person
    VyoraThemeIconKind.LIKE -> Icons.Filled.Favorite
    VyoraThemeIconKind.COMMENT -> Icons.AutoMirrored.Filled.Chat
    VyoraThemeIconKind.BOOKMARK -> Icons.Filled.Bookmark
    VyoraThemeIconKind.SHARE -> Icons.Filled.Share
    VyoraThemeIconKind.DOWNLOAD -> Icons.Filled.Download
    VyoraThemeIconKind.MUSIC -> Icons.Filled.MusicNote
    VyoraThemeIconKind.LIVE -> Icons.Filled.LiveTv
    VyoraThemeIconKind.SEARCH -> Icons.Filled.Search
    VyoraThemeIconKind.EXPLORE -> Icons.Filled.Explore
    VyoraThemeIconKind.NOTIFICATIONS -> Icons.Filled.Notifications
    VyoraThemeIconKind.SETTINGS -> Icons.Filled.Settings
    VyoraThemeIconKind.THEME_PALETTE -> Icons.Filled.Palette
    VyoraThemeIconKind.WALLET -> Icons.Filled.AccountBalanceWallet
    VyoraThemeIconKind.GIFT -> Icons.Filled.CardGiftcard
    VyoraThemeIconKind.CAMERA -> Icons.Filled.PhotoCamera
    VyoraThemeIconKind.VIDEO_CLIP -> Icons.Filled.VideoLibrary
    VyoraThemeIconKind.EDIT -> Icons.Filled.Edit
    VyoraThemeIconKind.SUPPORT -> Icons.Filled.SupportAgent
    VyoraThemeIconKind.ADMIN -> Icons.Filled.AdminPanelSettings
    VyoraThemeIconKind.AGENCY -> Icons.Filled.Business
    VyoraThemeIconKind.EARN -> Icons.Filled.MonetizationOn
    VyoraThemeIconKind.VERIFIED_ACCENT -> Icons.Filled.Verified
}

internal fun resolveSeasonalMotifForTheme(
    themeId: String,
    kind: VyoraThemeIconKind
): SeasonalMotif? = when (themeId.trim().lowercase()) {
    AppThemeCatalog.THEME_RAMADAN -> when (kind) {
        VyoraThemeIconKind.HOME,
        VyoraThemeIconKind.EXPLORE,
        VyoraThemeIconKind.ADMIN,
        VyoraThemeIconKind.AGENCY -> SeasonalMotif.MOSQUE_DOME

        VyoraThemeIconKind.FRIENDS,
        VyoraThemeIconKind.PROFILE,
        VyoraThemeIconKind.CAMERA -> SeasonalMotif.RAMADAN_BOY

        VyoraThemeIconKind.MESSAGES,
        VyoraThemeIconKind.COMMENT,
        VyoraThemeIconKind.SUPPORT -> SeasonalMotif.RAMADAN_PUPPET

        VyoraThemeIconKind.CREATE_ADD,
        VyoraThemeIconKind.GIFT,
        VyoraThemeIconKind.LIVE,
        VyoraThemeIconKind.THEME_PALETTE,
        VyoraThemeIconKind.SETTINGS -> SeasonalMotif.FANOUS_LANTERN

        VyoraThemeIconKind.LIKE,
        VyoraThemeIconKind.BOOKMARK,
        VyoraThemeIconKind.WALLET,
        VyoraThemeIconKind.EARN,
        VyoraThemeIconKind.VERIFIED_ACCENT,
        VyoraThemeIconKind.SEARCH -> SeasonalMotif.CRESCENT_STAR

        VyoraThemeIconKind.NOTIFICATIONS,
        VyoraThemeIconKind.MUSIC,
        VyoraThemeIconKind.SHARE,
        VyoraThemeIconKind.DOWNLOAD,
        VyoraThemeIconKind.VIDEO_CLIP,
        VyoraThemeIconKind.EDIT -> SeasonalMotif.RAMADAN_DRUM
    }

    AppThemeCatalog.THEME_EID_FITR -> when (kind) {
        VyoraThemeIconKind.HOME,
        VyoraThemeIconKind.LIKE,
        VyoraThemeIconKind.EXPLORE,
        VyoraThemeIconKind.SEARCH,
        VyoraThemeIconKind.VERIFIED_ACCENT -> SeasonalMotif.EID_CONFETTI_CRESCENT

        VyoraThemeIconKind.FRIENDS,
        VyoraThemeIconKind.MESSAGES,
        VyoraThemeIconKind.COMMENT,
        VyoraThemeIconKind.SHARE,
        VyoraThemeIconKind.PROFILE -> SeasonalMotif.EID_BALLOONS

        VyoraThemeIconKind.CREATE_ADD,
        VyoraThemeIconKind.GIFT,
        VyoraThemeIconKind.WALLET,
        VyoraThemeIconKind.EARN,
        VyoraThemeIconKind.CAMERA,
        VyoraThemeIconKind.VIDEO_CLIP -> SeasonalMotif.EID_SWEETS

        VyoraThemeIconKind.LIVE,
        VyoraThemeIconKind.NOTIFICATIONS,
        VyoraThemeIconKind.BOOKMARK,
        VyoraThemeIconKind.DOWNLOAD,
        VyoraThemeIconKind.MUSIC,
        VyoraThemeIconKind.SETTINGS,
        VyoraThemeIconKind.THEME_PALETTE,
        VyoraThemeIconKind.EDIT,
        VyoraThemeIconKind.SUPPORT,
        VyoraThemeIconKind.ADMIN,
        VyoraThemeIconKind.AGENCY -> SeasonalMotif.FANOUS_LANTERN
    }

    AppThemeCatalog.THEME_EID_ADHA -> when (kind) {
        VyoraThemeIconKind.HOME,
        VyoraThemeIconKind.FRIENDS,
        VyoraThemeIconKind.LIKE,
        VyoraThemeIconKind.PROFILE,
        VyoraThemeIconKind.GIFT,
        VyoraThemeIconKind.EARN -> SeasonalMotif.EID_SHEEP

        VyoraThemeIconKind.CREATE_ADD,
        VyoraThemeIconKind.LIVE,
        VyoraThemeIconKind.EXPLORE,
        VyoraThemeIconKind.ADMIN,
        VyoraThemeIconKind.AGENCY,
        VyoraThemeIconKind.VIDEO_CLIP -> SeasonalMotif.SACRED_KAABA

        VyoraThemeIconKind.MESSAGES,
        VyoraThemeIconKind.COMMENT,
        VyoraThemeIconKind.NOTIFICATIONS,
        VyoraThemeIconKind.THEME_PALETTE,
        VyoraThemeIconKind.SETTINGS,
        VyoraThemeIconKind.SUPPORT -> SeasonalMotif.FANOUS_LANTERN

        VyoraThemeIconKind.BOOKMARK,
        VyoraThemeIconKind.SHARE,
        VyoraThemeIconKind.DOWNLOAD,
        VyoraThemeIconKind.MUSIC,
        VyoraThemeIconKind.SEARCH,
        VyoraThemeIconKind.WALLET,
        VyoraThemeIconKind.CAMERA,
        VyoraThemeIconKind.EDIT,
        VyoraThemeIconKind.VERIFIED_ACCENT -> SeasonalMotif.CRESCENT_STAR
    }

    AppThemeCatalog.THEME_OCTOBER_6 -> when (kind) {
        VyoraThemeIconKind.HOME,
        VyoraThemeIconKind.PROFILE,
        VyoraThemeIconKind.ADMIN,
        VyoraThemeIconKind.AGENCY,
        VyoraThemeIconKind.EXPLORE -> SeasonalMotif.OCT6_EAGLE_SHIELD

        VyoraThemeIconKind.CREATE_ADD,
        VyoraThemeIconKind.LIVE,
        VyoraThemeIconKind.LIKE,
        VyoraThemeIconKind.CAMERA,
        VyoraThemeIconKind.VIDEO_CLIP,
        VyoraThemeIconKind.THEME_PALETTE -> SeasonalMotif.OCT6_CANNONS

        VyoraThemeIconKind.FRIENDS,
        VyoraThemeIconKind.MESSAGES,
        VyoraThemeIconKind.COMMENT,
        VyoraThemeIconKind.SHARE,
        VyoraThemeIconKind.SUPPORT,
        VyoraThemeIconKind.MUSIC -> SeasonalMotif.OCT6_FLAG_BANNER

        VyoraThemeIconKind.BOOKMARK,
        VyoraThemeIconKind.DOWNLOAD,
        VyoraThemeIconKind.SEARCH,
        VyoraThemeIconKind.NOTIFICATIONS,
        VyoraThemeIconKind.SETTINGS,
        VyoraThemeIconKind.WALLET,
        VyoraThemeIconKind.GIFT,
        VyoraThemeIconKind.EDIT,
        VyoraThemeIconKind.EARN,
        VyoraThemeIconKind.VERIFIED_ACCENT -> SeasonalMotif.OCT6_MEDAL_STAR
    }

    AppThemeCatalog.THEME_MAWLID -> when (kind) {
        VyoraThemeIconKind.HOME,
        VyoraThemeIconKind.ADMIN,
        VyoraThemeIconKind.AGENCY,
        VyoraThemeIconKind.SETTINGS -> SeasonalMotif.MAWLID_GREEN_DOME

        VyoraThemeIconKind.LIKE,
        VyoraThemeIconKind.BOOKMARK,
        VyoraThemeIconKind.EXPLORE,
        VyoraThemeIconKind.SEARCH,
        VyoraThemeIconKind.THEME_PALETTE,
        VyoraThemeIconKind.VERIFIED_ACCENT,
        VyoraThemeIconKind.WALLET -> SeasonalMotif.MAWLID_ROSETTE

        VyoraThemeIconKind.FRIENDS,
        VyoraThemeIconKind.PROFILE,
        VyoraThemeIconKind.GIFT,
        VyoraThemeIconKind.CREATE_ADD,
        VyoraThemeIconKind.EARN,
        VyoraThemeIconKind.CAMERA -> SeasonalMotif.MAWLID_AROUSA_DOLL

        VyoraThemeIconKind.MESSAGES,
        VyoraThemeIconKind.COMMENT,
        VyoraThemeIconKind.SHARE,
        VyoraThemeIconKind.DOWNLOAD,
        VyoraThemeIconKind.MUSIC,
        VyoraThemeIconKind.LIVE,
        VyoraThemeIconKind.NOTIFICATIONS,
        VyoraThemeIconKind.VIDEO_CLIP,
        VyoraThemeIconKind.EDIT,
        VyoraThemeIconKind.SUPPORT -> SeasonalMotif.FANOUS_LANTERN
    }

    AppThemeCatalog.THEME_CHRISTMAS -> when (kind) {
        VyoraThemeIconKind.HOME,
        VyoraThemeIconKind.EXPLORE,
        VyoraThemeIconKind.LIVE,
        VyoraThemeIconKind.THEME_PALETTE -> SeasonalMotif.XMAS_TREE

        VyoraThemeIconKind.FRIENDS,
        VyoraThemeIconKind.PROFILE,
        VyoraThemeIconKind.ADMIN,
        VyoraThemeIconKind.AGENCY,
        VyoraThemeIconKind.SUPPORT -> SeasonalMotif.XMAS_SANTA

        VyoraThemeIconKind.CREATE_ADD,
        VyoraThemeIconKind.GIFT,
        VyoraThemeIconKind.WALLET,
        VyoraThemeIconKind.EARN,
        VyoraThemeIconKind.BOOKMARK,
        VyoraThemeIconKind.SHARE -> SeasonalMotif.XMAS_GIFT

        VyoraThemeIconKind.LIKE,
        VyoraThemeIconKind.SEARCH,
        VyoraThemeIconKind.SETTINGS,
        VyoraThemeIconKind.DOWNLOAD,
        VyoraThemeIconKind.VERIFIED_ACCENT,
        VyoraThemeIconKind.CAMERA,
        VyoraThemeIconKind.VIDEO_CLIP,
        VyoraThemeIconKind.EDIT -> SeasonalMotif.XMAS_SNOWFLAKE

        VyoraThemeIconKind.MESSAGES,
        VyoraThemeIconKind.COMMENT,
        VyoraThemeIconKind.NOTIFICATIONS,
        VyoraThemeIconKind.MUSIC -> SeasonalMotif.XMAS_BELL
    }

    AppThemeCatalog.THEME_HALLOWEEN -> when (kind) {
        VyoraThemeIconKind.HOME,
        VyoraThemeIconKind.CREATE_ADD,
        VyoraThemeIconKind.LIVE,
        VyoraThemeIconKind.THEME_PALETTE,
        VyoraThemeIconKind.VIDEO_CLIP -> SeasonalMotif.HALLOWEEN_PUMPKIN

        VyoraThemeIconKind.FRIENDS,
        VyoraThemeIconKind.PROFILE,
        VyoraThemeIconKind.MESSAGES,
        VyoraThemeIconKind.COMMENT,
        VyoraThemeIconKind.SUPPORT -> SeasonalMotif.HALLOWEEN_GHOST

        VyoraThemeIconKind.LIKE,
        VyoraThemeIconKind.EXPLORE,
        VyoraThemeIconKind.MUSIC,
        VyoraThemeIconKind.SHARE,
        VyoraThemeIconKind.DOWNLOAD,
        VyoraThemeIconKind.SEARCH -> SeasonalMotif.HALLOWEEN_BAT

        VyoraThemeIconKind.BOOKMARK,
        VyoraThemeIconKind.NOTIFICATIONS,
        VyoraThemeIconKind.SETTINGS,
        VyoraThemeIconKind.WALLET,
        VyoraThemeIconKind.GIFT,
        VyoraThemeIconKind.CAMERA,
        VyoraThemeIconKind.EDIT,
        VyoraThemeIconKind.ADMIN,
        VyoraThemeIconKind.AGENCY,
        VyoraThemeIconKind.EARN,
        VyoraThemeIconKind.VERIFIED_ACCENT -> SeasonalMotif.HALLOWEEN_WITCH_HAT
    }

    else -> null
}

fun themePreviewIconKinds(themeId: String): List<VyoraThemeIconKind> = when (themeId.trim().lowercase()) {
    AppThemeCatalog.THEME_RAMADAN -> listOf(
        VyoraThemeIconKind.CREATE_ADD,
        VyoraThemeIconKind.FRIENDS,
        VyoraThemeIconKind.MESSAGES,
        VyoraThemeIconKind.HOME,
        VyoraThemeIconKind.NOTIFICATIONS
    )
    AppThemeCatalog.THEME_EID_FITR -> listOf(
        VyoraThemeIconKind.HOME,
        VyoraThemeIconKind.FRIENDS,
        VyoraThemeIconKind.GIFT,
        VyoraThemeIconKind.LIVE
    )
    AppThemeCatalog.THEME_EID_ADHA -> listOf(
        VyoraThemeIconKind.HOME,
        VyoraThemeIconKind.LIVE,
        VyoraThemeIconKind.NOTIFICATIONS,
        VyoraThemeIconKind.LIKE
    )
    AppThemeCatalog.THEME_OCTOBER_6 -> listOf(
        VyoraThemeIconKind.HOME,
        VyoraThemeIconKind.LIVE,
        VyoraThemeIconKind.FRIENDS,
        VyoraThemeIconKind.WALLET
    )
    AppThemeCatalog.THEME_MAWLID -> listOf(
        VyoraThemeIconKind.HOME,
        VyoraThemeIconKind.LIKE,
        VyoraThemeIconKind.GIFT,
        VyoraThemeIconKind.LIVE
    )
    AppThemeCatalog.THEME_CHRISTMAS -> listOf(
        VyoraThemeIconKind.HOME,
        VyoraThemeIconKind.PROFILE,
        VyoraThemeIconKind.GIFT,
        VyoraThemeIconKind.NOTIFICATIONS
    )
    AppThemeCatalog.THEME_HALLOWEEN -> listOf(
        VyoraThemeIconKind.HOME,
        VyoraThemeIconKind.FRIENDS,
        VyoraThemeIconKind.LIKE,
        VyoraThemeIconKind.NOTIFICATIONS
    )
    else -> listOf(
        VyoraThemeIconKind.HOME,
        VyoraThemeIconKind.LIVE,
        VyoraThemeIconKind.GIFT,
        VyoraThemeIconKind.WALLET
    )
}

@Composable
fun VyoraThemeIcon(
    kind: VyoraThemeIconKind,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    isSelected: Boolean = false,
    tintOverride: Color? = null,
    themeIdOverride: String? = null
) {
    val activeTokens = VyoraTheme.tokens
    val resolvedTokens = if (themeIdOverride != null) {
        AppThemeCatalog.tokensFor(themeIdOverride, isDark = true)
    } else {
        activeTokens
    }
    val motif = resolveSeasonalMotifForTheme(resolvedTokens.id, kind)

    if (motif == null) {
        val tint = tintOverride ?: if (isSelected) resolvedTokens.secondary else Color.Unspecified
        val finalTint = if (tint == Color.Unspecified) MaterialTheme.colorScheme.onSurface else tint
        Icon(
            imageVector = defaultMaterialIconFor(kind),
            contentDescription = contentDescription,
            tint = finalTint,
            modifier = modifier.size(size)
        )
    } else {
        val primary = tintOverride ?: resolvedTokens.primary
        val secondary = resolvedTokens.secondary
        val tertiary = resolvedTokens.tertiary
        val onDark = Color(0xFFFDFBF7)
        val semanticsMod = if (contentDescription != null) {
            modifier
                .size(size)
                .semantics {
                    this.contentDescription = contentDescription
                    this.role = Role.Image
                }
        } else {
            modifier.size(size)
        }
        Canvas(modifier = semanticsMod) {
            drawSeasonalMotif(
                motif = motif,
                primary = primary,
                secondary = secondary,
                tertiary = tertiary,
                onDark = onDark,
                isSelected = isSelected
            )
        }
    }
}

@Composable
fun VyoraLiveBadge(
    label: String = "LIVE",
    modifier: Modifier = Modifier,
    containerColor: Color = VyoraTheme.tokens.tertiary,
    contentColor: Color = VyoraTheme.tokens.onTertiary
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            VyoraThemeIcon(
                kind = VyoraThemeIconKind.LIVE,
                contentDescription = null,
                size = 15.dp,
                isSelected = true,
                tintOverride = if (VyoraTheme.tokens.id == AppThemeCatalog.THEME_DEFAULT) contentColor else null
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}
