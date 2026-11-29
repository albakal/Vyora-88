package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.data.model.AdminSettings

@Immutable
data class VyoraThemeTokens(
    val themeId: String,
    val isDark: Boolean,
    val primary: Color,
    val onPrimary: Color,
    val secondary: Color,
    val onSecondary: Color,
    val tertiary: Color,
    val onTertiary: Color,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val onBackground: Color,
    val onSurfaceVariant: Color,
    val accentGradient: List<Color>,
    val overlayBarBg: Color,
    val cardBannerTint: Color,
    val badgeEmoji: String
) {
    val id: String get() = themeId
}

@Immutable
data class AppThemePreset(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    val descriptionAr: String,
    val descriptionEn: String,
    val badgeEmoji: String,
    val darkColorScheme: ColorScheme,
    val lightColorScheme: ColorScheme,
    val darkTokens: VyoraThemeTokens,
    val lightTokens: VyoraThemeTokens
) {
    fun localizedName(isArabic: Boolean): String = if (isArabic) nameAr else nameEn
    fun localizedDescription(isArabic: Boolean): String = if (isArabic) descriptionAr else descriptionEn
    fun previewSwatches(isDark: Boolean = true): List<Color> = if (isDark) {
        listOf(darkTokens.background, darkTokens.primary, darkTokens.secondary, darkTokens.tertiary)
    } else {
        listOf(lightTokens.background, lightTokens.primary, lightTokens.secondary, lightTokens.tertiary)
    }
}

private fun buildPreset(
    id: String,
    nameAr: String,
    nameEn: String,
    descriptionAr: String,
    descriptionEn: String,
    badgeEmoji: String,
    // Dark palette
    darkPrimary: Color,
    darkOnPrimary: Color,
    darkPrimaryContainer: Color,
    darkOnPrimaryContainer: Color,
    darkSecondary: Color,
    darkOnSecondary: Color,
    darkSecondaryContainer: Color,
    darkOnSecondaryContainer: Color,
    darkTertiary: Color,
    darkBg: Color,
    darkSurface: Color,
    darkElevated: Color,
    darkBorder: Color,
    darkOnBg: Color = Color(0xFFF8FAFC),
    darkOnSurfaceVariant: Color = Color(0xFF94A3B8),
    // Light palette
    lightPrimary: Color,
    lightPrimaryContainer: Color,
    lightOnPrimaryContainer: Color,
    lightSecondary: Color,
    lightSecondaryContainer: Color,
    lightOnSecondaryContainer: Color,
    lightTertiary: Color,
    lightBg: Color,
    lightSurface: Color = Color(0xFFFFFFFF),
    lightElevated: Color,
    lightBorder: Color,
    lightOnBg: Color = Color(0xFF0F172A),
    lightOnSurfaceVariant: Color = Color(0xFF475569)
): AppThemePreset {
    val darkScheme = darkColorScheme(
        primary = darkPrimary,
        onPrimary = darkOnPrimary,
        primaryContainer = darkPrimaryContainer,
        onPrimaryContainer = darkOnPrimaryContainer,
        secondary = darkSecondary,
        onSecondary = darkOnSecondary,
        secondaryContainer = darkSecondaryContainer,
        onSecondaryContainer = darkOnSecondaryContainer,
        tertiary = darkTertiary,
        onTertiary = Color.White,
        background = darkBg,
        onBackground = darkOnBg,
        surface = darkSurface,
        onSurface = darkOnBg,
        surfaceVariant = darkElevated,
        onSurfaceVariant = darkOnSurfaceVariant,
        outline = darkBorder,
        error = CrimsonError,
        onError = Color.White
    )
    val lightScheme = lightColorScheme(
        primary = lightPrimary,
        onPrimary = Color.White,
        primaryContainer = lightPrimaryContainer,
        onPrimaryContainer = lightOnPrimaryContainer,
        secondary = lightSecondary,
        onSecondary = Color.White,
        secondaryContainer = lightSecondaryContainer,
        onSecondaryContainer = lightOnSecondaryContainer,
        tertiary = lightTertiary,
        onTertiary = Color.White,
        background = lightBg,
        onBackground = lightOnBg,
        surface = lightSurface,
        onSurface = lightOnBg,
        surfaceVariant = lightElevated,
        onSurfaceVariant = lightOnSurfaceVariant,
        outline = lightBorder,
        error = CrimsonError,
        onError = Color.White
    )
    val darkTokens = VyoraThemeTokens(
        themeId = id,
        isDark = true,
        primary = darkPrimary,
        onPrimary = darkOnPrimary,
        secondary = darkSecondary,
        onSecondary = darkOnSecondary,
        tertiary = darkTertiary,
        onTertiary = Color.White,
        background = darkBg,
        surface = darkSurface,
        surfaceElevated = darkElevated,
        border = darkBorder,
        onBackground = darkOnBg,
        onSurfaceVariant = darkOnSurfaceVariant,
        accentGradient = listOf(darkPrimary, darkTertiary, darkSecondary),
        overlayBarBg = darkBg.copy(alpha = 0.94f),
        cardBannerTint = darkPrimary.copy(alpha = 0.16f),
        badgeEmoji = badgeEmoji
    )
    val lightTokens = VyoraThemeTokens(
        themeId = id,
        isDark = false,
        primary = lightPrimary,
        onPrimary = Color.White,
        secondary = lightSecondary,
        onSecondary = Color.White,
        tertiary = lightTertiary,
        onTertiary = Color.White,
        background = lightBg,
        surface = lightSurface,
        surfaceElevated = lightElevated,
        border = lightBorder,
        onBackground = lightOnBg,
        onSurfaceVariant = lightOnSurfaceVariant,
        accentGradient = listOf(lightPrimary, lightTertiary, lightSecondary),
        overlayBarBg = darkBg.copy(alpha = 0.94f),
        cardBannerTint = lightPrimary.copy(alpha = 0.12f),
        badgeEmoji = badgeEmoji
    )
    return AppThemePreset(
        id = id,
        nameAr = nameAr,
        nameEn = nameEn,
        descriptionAr = descriptionAr,
        descriptionEn = descriptionEn,
        badgeEmoji = badgeEmoji,
        darkColorScheme = darkScheme,
        lightColorScheme = lightScheme,
        darkTokens = darkTokens,
        lightTokens = lightTokens
    )
}

/**
 * Central extensible registry of all VYORA app themes.
 * Adding a new theme in the future only requires appending one entry to [presets].
 */
object AppThemeCatalog {
    const val DEFAULT_THEME_ID = AdminSettings.DEFAULT_THEME_ID
    const val THEME_DEFAULT = DEFAULT_THEME_ID
    const val THEME_RAMADAN = "ramadan"
    const val THEME_EID_FITR = "eid_fitr"
    const val THEME_EID_ADHA = "eid_adha"
    const val THEME_MAWLID = "mawlid"
    const val THEME_HALLOWEEN = "halloween"
    const val THEME_CHRISTMAS = "christmas"
    const val THEME_OCTOBER_6 = "october_6"

    val presets: List<AppThemePreset> = listOf(
        // 1. سمة فيورا (Default Modern Blue)
        buildPreset(
            id = DEFAULT_THEME_ID,
            nameAr = "سمة فيورا",
            nameEn = "VYORA Default",
            descriptionAr = "السمة الافتراضية بألوان زرقاء عصرية وهوية بصرية مميزة",
            descriptionEn = "Modern electric sapphire & sky blue VYORA signature look",
            badgeEmoji = "💠",
            darkPrimary = Color(0xFF3B82F6),
            darkOnPrimary = Color.White,
            darkPrimaryContainer = Color(0xFF172D5E),
            darkOnPrimaryContainer = Color(0xFFBFDBFE),
            darkSecondary = Color(0xFF06B6D4),
            darkOnSecondary = Color(0xFF04262E),
            darkSecondaryContainer = Color(0xFF0B3548),
            darkOnSecondaryContainer = Color(0xFFA5F3FC),
            darkTertiary = Color(0xFF6366F1),
            darkBg = Color(0xFF060B17),
            darkSurface = Color(0xFF0E172A),
            darkElevated = Color(0xFF17243F),
            darkBorder = Color(0xFF273A63),
            darkOnSurfaceVariant = Color(0xFF9FB2D4),
            lightPrimary = Color(0xFF1D4ED8),
            lightPrimaryContainer = Color(0xFFDBEAFE),
            lightOnPrimaryContainer = Color(0xFF1E3A8A),
            lightSecondary = Color(0xFF0284C7),
            lightSecondaryContainer = Color(0xFFE0F2FE),
            lightOnSecondaryContainer = Color(0xFF0C4A6E),
            lightTertiary = Color(0xFF4F46E5),
            lightBg = Color(0xFFF1F6FF),
            lightElevated = Color(0xFFE3EEFF),
            lightBorder = Color(0xFFBFD4F8)
        ),
        // 2. السمة الرمضانية
        buildPreset(
            id = "ramadan",
            nameAr = "السمة الرمضانية",
            nameEn = "Ramadan Nights",
            descriptionAr = "تصميم روحاني بألوان ذهبية وفوانيس ليلية بطابع شهر رمضان المبارك",
            descriptionEn = "Warm lantern gold & deep royal indigo inspired by Ramadan nights",
            badgeEmoji = "🌙",
            darkPrimary = Color(0xFFF59E0B),
            darkOnPrimary = Color(0xFF1F1200),
            darkPrimaryContainer = Color(0xFF4A3106),
            darkOnPrimaryContainer = Color(0xFFFDE68A),
            darkSecondary = Color(0xFF10B981),
            darkOnSecondary = Color(0xFF032318),
            darkSecondaryContainer = Color(0xFF0A3B2D),
            darkOnSecondaryContainer = Color(0xFFA7F3D0),
            darkTertiary = Color(0xFFFB923C),
            darkBg = Color(0xFF080D1F),
            darkSurface = Color(0xFF111A36),
            darkElevated = Color(0xFF1B274D),
            darkBorder = Color(0xFF3A3656),
            darkOnSurfaceVariant = Color(0xFFCBB994),
            lightPrimary = Color(0xFFB45309),
            lightPrimaryContainer = Color(0xFFFEF3C7),
            lightOnPrimaryContainer = Color(0xFF78350F),
            lightSecondary = Color(0xFF047857),
            lightSecondaryContainer = Color(0xFFD1FAE5),
            lightOnSecondaryContainer = Color(0xFF064E3B),
            lightTertiary = Color(0xFF1E3A8A),
            lightBg = Color(0xFFFFFBEB),
            lightElevated = Color(0xFFFEF3C7),
            lightBorder = Color(0xFFF3D590)
        ),
        // 3. سمة عيد الفطر
        buildPreset(
            id = "eid_fitr",
            nameAr = "سمة عيد الفطر",
            nameEn = "Eid al-Fitr",
            descriptionAr = "تصميم احتفالي مبهج بالفيروزي والذهبي خاص بعيد الفطر السعيد",
            descriptionEn = "Joyful turquoise, emerald, and celebration gold for Eid al-Fitr",
            badgeEmoji = "🎉",
            darkPrimary = Color(0xFF14B8A6),
            darkOnPrimary = Color(0xFF022320),
            darkPrimaryContainer = Color(0xFF0C4641),
            darkOnPrimaryContainer = Color(0xFF99F6E4),
            darkSecondary = Color(0xFFFBBF24),
            darkOnSecondary = Color(0xFF261800),
            darkSecondaryContainer = Color(0xFF4A3508),
            darkOnSecondaryContainer = Color(0xFFFEF08A),
            darkTertiary = Color(0xFFF472B6),
            darkBg = Color(0xFF051414),
            darkSurface = Color(0xFF0B2424),
            darkElevated = Color(0xFF133434),
            darkBorder = Color(0xFF235252),
            darkOnSurfaceVariant = Color(0xFF9BD4CD),
            lightPrimary = Color(0xFF0D9488),
            lightPrimaryContainer = Color(0xFFCCFBF1),
            lightOnPrimaryContainer = Color(0xFF134E4A),
            lightSecondary = Color(0xFFD97706),
            lightSecondaryContainer = Color(0xFFFEF3C7),
            lightOnSecondaryContainer = Color(0xFF78350F),
            lightTertiary = Color(0xFFDB2777),
            lightBg = Color(0xFFF0FDFA),
            lightElevated = Color(0xFFCCFBF1),
            lightBorder = Color(0xFF99E2D8)
        ),
        // 4. سمة عيد الأضحى
        buildPreset(
            id = "eid_adha",
            nameAr = "سمة عيد الأضحى",
            nameEn = "Eid al-Adha",
            descriptionAr = "تصميم وقور بالزمردي والذهبي مستوحى من أجواء عيد الأضحى المبارك",
            descriptionEn = "Noble emerald green & sacred gold honoring Eid al-Adha",
            badgeEmoji = "🕌",
            darkPrimary = Color(0xFF22C55E),
            darkOnPrimary = Color(0xFF03210E),
            darkPrimaryContainer = Color(0xFF0F4423),
            darkOnPrimaryContainer = Color(0xFFBBF7D0),
            darkSecondary = Color(0xFFEAB308),
            darkOnSecondary = Color(0xFF231900),
            darkSecondaryContainer = Color(0xFF473706),
            darkOnSecondaryContainer = Color(0xFFFEF08A),
            darkTertiary = Color(0xFFF59E0B),
            darkBg = Color(0xFF06120B),
            darkSurface = Color(0xFF0E2116),
            darkElevated = Color(0xFF173122),
            darkBorder = Color(0xFF29513A),
            darkOnSurfaceVariant = Color(0xFFA7CEB5),
            lightPrimary = Color(0xFF15803D),
            lightPrimaryContainer = Color(0xFFDCFCE7),
            lightOnPrimaryContainer = Color(0xFF14532D),
            lightSecondary = Color(0xFFB45309),
            lightSecondaryContainer = Color(0xFFFEF3C7),
            lightOnSecondaryContainer = Color(0xFF78350F),
            lightTertiary = Color(0xFF047857),
            lightBg = Color(0xFFF4FDF7),
            lightElevated = Color(0xFFE2F9EB),
            lightBorder = Color(0xFFB5E8C8)
        ),
        // 5. سمة المولد النبوي
        buildPreset(
            id = "mawlid",
            nameAr = "سمة المولد النبوي",
            nameEn = "Prophetic Mawlid",
            descriptionAr = "تصميم إسلامي مميز بالذهب التراثي والأخضر الهادئ والورد الدمشقي",
            descriptionEn = "Islamic heritage sage emerald, antique gold & soft rose accents",
            badgeEmoji = "✨",
            darkPrimary = Color(0xFF10B981),
            darkOnPrimary = Color(0xFF022218),
            darkPrimaryContainer = Color(0xFF0B4230),
            darkOnPrimaryContainer = Color(0xFFA7F3D0),
            darkSecondary = Color(0xFFD4AF37),
            darkOnSecondary = Color(0xFF201800),
            darkSecondaryContainer = Color(0xFF42360A),
            darkOnSecondaryContainer = Color(0xFFFAF0C1),
            darkTertiary = Color(0xFFFB7185),
            darkBg = Color(0xFF071410),
            darkSurface = Color(0xFF0E241C),
            darkElevated = Color(0xFF163529),
            darkBorder = Color(0xFF2C5644),
            darkOnSurfaceVariant = Color(0xFFAECBBF),
            lightPrimary = Color(0xFF047857),
            lightPrimaryContainer = Color(0xFFD1FAE5),
            lightOnPrimaryContainer = Color(0xFF064E3B),
            lightSecondary = Color(0xFFA16207),
            lightSecondaryContainer = Color(0xFFFEF9C3),
            lightOnSecondaryContainer = Color(0xFF713F12),
            lightTertiary = Color(0xFFE11D48),
            lightBg = Color(0xFFF2FBF6),
            lightElevated = Color(0xFFE1F6EC),
            lightBorder = Color(0xFFB7E3CE)
        ),
        // 6. سمة الهالوين
        buildPreset(
            id = "halloween",
            nameAr = "سمة الهالوين",
            nameEn = "Halloween",
            descriptionAr = "تصميم خاص بالهالوين بدرجات البرتقالي اليقطيني والبنفسجي الغامض",
            descriptionEn = "Vibrant pumpkin orange, witching violet & haunted midnight tones",
            badgeEmoji = "🎃",
            darkPrimary = Color(0xFFF97316),
            darkOnPrimary = Color(0xFF250E00),
            darkPrimaryContainer = Color(0xFF542407),
            darkOnPrimaryContainer = Color(0xFFFED7AA),
            darkSecondary = Color(0xFFA855F7),
            darkOnSecondary = Color.White,
            darkSecondaryContainer = Color(0xFF3E1866),
            darkOnSecondaryContainer = Color(0xFFE9D5FF),
            darkTertiary = Color(0xFF84CC16),
            darkBg = Color(0xFF0E0616),
            darkSurface = Color(0xFF1B0D29),
            darkElevated = Color(0xFF2A163D),
            darkBorder = Color(0xFF4C286B),
            darkOnSurfaceVariant = Color(0xFFCBB4DE),
            lightPrimary = Color(0xFFEA580C),
            lightPrimaryContainer = Color(0xFFFFEDD5),
            lightOnPrimaryContainer = Color(0xFF7C2D12),
            lightSecondary = Color(0xFF7E22CE),
            lightSecondaryContainer = Color(0xFFF3E8FF),
            lightOnSecondaryContainer = Color(0xFF581C87),
            lightTertiary = Color(0xFF65A30D),
            lightBg = Color(0xFFFFF7ED),
            lightElevated = Color(0xFFFFEDD5),
            lightBorder = Color(0xFFFDC89E)
        ),
        // 7. سمة الكريسماس
        buildPreset(
            id = "christmas",
            nameAr = "سمة الكريسماس",
            nameEn = "Christmas",
            descriptionAr = "تصميم احتفالي بالكريسماس بالأحمر الدافئ وأخضر الصنوبر ونجمة الذهب",
            descriptionEn = "Festive crimson red, evergreen holly & starlight gold for Christmas",
            badgeEmoji = "🎄",
            darkPrimary = Color(0xFFEF4444),
            darkOnPrimary = Color.White,
            darkPrimaryContainer = Color(0xFF5C1414),
            darkOnPrimaryContainer = Color(0xFFFECACA),
            darkSecondary = Color(0xFF22C55E),
            darkOnSecondary = Color(0xFF03210E),
            darkSecondaryContainer = Color(0xFF0E4422),
            darkOnSecondaryContainer = Color(0xFFBBF7D0),
            darkTertiary = Color(0xFFFACC15),
            darkBg = Color(0xFF07130C),
            darkSurface = Color(0xFF0F2417),
            darkElevated = Color(0xFF183524),
            darkBorder = Color(0xFF2D593D),
            darkOnSurfaceVariant = Color(0xFFB3D3BE),
            lightPrimary = Color(0xFFDC2626),
            lightPrimaryContainer = Color(0xFFFEE2E2),
            lightOnPrimaryContainer = Color(0xFF7F1D1D),
            lightSecondary = Color(0xFF15803D),
            lightSecondaryContainer = Color(0xFFDCFCE7),
            lightOnSecondaryContainer = Color(0xFF14532D),
            lightTertiary = Color(0xFFCA8A04),
            lightBg = Color(0xFFFEF5F5),
            lightElevated = Color(0xFFFDE8E8),
            lightBorder = Color(0xFFF5C2C2)
        ),
        // 8. سمة 6 أكتوبر
        buildPreset(
            id = "october_6",
            nameAr = "سمة 6 أكتوبر",
            nameEn = "October 6 Victory",
            descriptionAr = "تصميم وطني احتفالي مستوحى من ألوان النصر الذهبية والراية الوطنية",
            descriptionEn = "Patriotic golden eagle, crimson banner & Nile steel honoring October 6",
            badgeEmoji = "🦅",
            darkPrimary = Color(0xFFEAB308),
            darkOnPrimary = Color(0xFF211700),
            darkPrimaryContainer = Color(0xFF4F3B05),
            darkOnPrimaryContainer = Color(0xFFFEF08A),
            darkSecondary = Color(0xFFEF4444),
            darkOnSecondary = Color.White,
            darkSecondaryContainer = Color(0xFF5A1616),
            darkOnSecondaryContainer = Color(0xFFFECACA),
            darkTertiary = Color(0xFF38BDF8),
            darkBg = Color(0xFF0C0B0F),
            darkSurface = Color(0xFF18161C),
            darkElevated = Color(0xFF26232C),
            darkBorder = Color(0xFF48403A),
            darkOnSurfaceVariant = Color(0xFFCFC7BE),
            lightPrimary = Color(0xFFB45309),
            lightPrimaryContainer = Color(0xFFFEF3C7),
            lightOnPrimaryContainer = Color(0xFF78350F),
            lightSecondary = Color(0xFFB91C1C),
            lightSecondaryContainer = Color(0xFFFEE2E2),
            lightOnSecondaryContainer = Color(0xFF7F1D1D),
            lightTertiary = Color(0xFF0284C7),
            lightBg = Color(0xFFFFFCF3),
            lightElevated = Color(0xFFFEF5DC),
            lightBorder = Color(0xFFEBD299)
        )
    )

    fun findById(themeId: String?): AppThemePreset {
        val clean = themeId?.trim()?.lowercase().orEmpty()
        return presets.firstOrNull { it.id == clean } ?: presets.first()
    }

    fun tokensFor(themeId: String?, isDark: Boolean = true): VyoraThemeTokens {
        val preset = findById(themeId)
        return if (isDark) preset.darkTokens else preset.lightTokens
    }
}

val LocalVyoraThemeTokens = staticCompositionLocalOf {
    AppThemeCatalog.presets.first().darkTokens
}
