package com.example.ui.theme

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal enum class SeasonalMotif {
    FANOUS_LANTERN,
    CRESCENT_STAR,
    MOSQUE_DOME,
    RAMADAN_BOY,
    RAMADAN_PUPPET,
    RAMADAN_DRUM,
    EID_CONFETTI_CRESCENT,
    EID_BALLOONS,
    EID_SWEETS,
    EID_SHEEP,
    SACRED_KAABA,
    OCT6_EAGLE_SHIELD,
    OCT6_CANNONS,
    OCT6_FLAG_BANNER,
    OCT6_MEDAL_STAR,
    MAWLID_GREEN_DOME,
    MAWLID_ROSETTE,
    MAWLID_AROUSA_DOLL,
    XMAS_TREE,
    XMAS_SANTA,
    XMAS_GIFT,
    XMAS_SNOWFLAKE,
    XMAS_BELL,
    HALLOWEEN_PUMPKIN,
    HALLOWEEN_GHOST,
    HALLOWEEN_BAT,
    HALLOWEEN_WITCH_HAT
}

internal fun DrawScope.drawSeasonalMotif(
    motif: SeasonalMotif,
    primary: Color,
    secondary: Color,
    tertiary: Color,
    onDark: Color,
    isSelected: Boolean
) {
    val scaleFactor = size.minDimension / 24f
    scale(scaleX = scaleFactor, scaleY = scaleFactor, pivot = Offset.Zero) {
        if (isSelected) {
            drawCircle(
                color = secondary.copy(alpha = 0.16f),
                radius = 11.4f,
                center = Offset(12f, 12f)
            )
        }
        when (motif) {
            SeasonalMotif.FANOUS_LANTERN -> drawFanousLantern(primary, secondary, tertiary, onDark)
            SeasonalMotif.CRESCENT_STAR -> drawCrescentAndStar(primary, secondary, tertiary)
            SeasonalMotif.MOSQUE_DOME -> drawMosqueDome(primary, secondary, tertiary, onDark)
            SeasonalMotif.RAMADAN_BOY -> drawRamadanBoyCharacter(primary, secondary, tertiary, onDark)
            SeasonalMotif.RAMADAN_PUPPET -> drawRamadanPuppetCharacter(primary, secondary, tertiary, onDark)
            SeasonalMotif.RAMADAN_DRUM -> drawRamadanDrum(primary, secondary, tertiary, onDark)
            SeasonalMotif.EID_CONFETTI_CRESCENT -> drawEidConfettiCrescent(primary, secondary, tertiary)
            SeasonalMotif.EID_BALLOONS -> drawEidBalloons(primary, secondary, tertiary, onDark)
            SeasonalMotif.EID_SWEETS -> drawEidSweetsPlate(primary, secondary, tertiary, onDark)
            SeasonalMotif.EID_SHEEP -> drawEidSheep(primary, secondary, tertiary, onDark)
            SeasonalMotif.SACRED_KAABA -> drawSacredKaaba(primary, secondary, tertiary, onDark)
            SeasonalMotif.OCT6_EAGLE_SHIELD -> drawOct6EagleShield(primary, secondary, tertiary, onDark)
            SeasonalMotif.OCT6_CANNONS -> drawOct6VictoryCannons(primary, secondary, tertiary, onDark)
            SeasonalMotif.OCT6_FLAG_BANNER -> drawOct6FlagBanner(primary, secondary, tertiary, onDark)
            SeasonalMotif.OCT6_MEDAL_STAR -> drawOct6MedalStar(primary, secondary, tertiary, onDark)
            SeasonalMotif.MAWLID_GREEN_DOME -> drawMawlidGreenDome(primary, secondary, tertiary, onDark)
            SeasonalMotif.MAWLID_ROSETTE -> drawMawlidRosette(primary, secondary, tertiary)
            SeasonalMotif.MAWLID_AROUSA_DOLL -> drawMawlidArousaDoll(primary, secondary, tertiary, onDark)
            SeasonalMotif.XMAS_TREE -> drawChristmasTree(primary, secondary, tertiary, onDark)
            SeasonalMotif.XMAS_SANTA -> drawChristmasSanta(primary, secondary, tertiary, onDark)
            SeasonalMotif.XMAS_GIFT -> drawChristmasGift(primary, secondary, tertiary, onDark)
            SeasonalMotif.XMAS_SNOWFLAKE -> drawChristmasSnowflake(secondary, onDark)
            SeasonalMotif.XMAS_BELL -> drawChristmasBell(primary, secondary, tertiary)
            SeasonalMotif.HALLOWEEN_PUMPKIN -> drawHalloweenPumpkin(primary, secondary, tertiary)
            SeasonalMotif.HALLOWEEN_GHOST -> drawHalloweenGhost(primary, secondary, onDark)
            SeasonalMotif.HALLOWEEN_BAT -> drawHalloweenBat(primary, secondary, tertiary)
            SeasonalMotif.HALLOWEEN_WITCH_HAT -> drawHalloweenWitchHat(primary, secondary, tertiary)
        }
    }
}

private fun DrawScope.drawFanousLantern(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    onDark: Color
) {
    // Top ring
    drawCircle(
        color = secondary,
        radius = 1.6f,
        center = Offset(12f, 2.8f),
        style = Stroke(width = 1.4f)
    )
    // Crown dome
    val dome = Path().apply {
        moveTo(8.5f, 7f)
        quadraticTo(12f, 3.6f, 15.5f, 7f)
        close()
    }
    drawPath(dome, color = primary)
    // Glass lantern body
    val body = Path().apply {
        moveTo(7.2f, 7.2f)
        lineTo(16.8f, 7.2f)
        lineTo(15.2f, 17f)
        lineTo(8.8f, 17f)
        close()
    }
    drawPath(body, color = secondary)
    drawPath(body, color = primary, style = Stroke(width = 1.3f, join = StrokeJoin.Round))
    // Inner candle glow
    drawCircle(color = onDark.copy(alpha = 0.9f), radius = 2.2f, center = Offset(12f, 12.1f))
    drawCircle(color = tertiary, radius = 1.1f, center = Offset(12f, 11.7f))
    // Lattice ribs
    drawLine(primary, Offset(12f, 7.2f), Offset(12f, 17f), strokeWidth = 1.0f)
    // Base pedestal
    val base = Path().apply {
        moveTo(8.5f, 17.2f)
        lineTo(15.5f, 17.2f)
        lineTo(17f, 21f)
        lineTo(7f, 21f)
        close()
    }
    drawPath(base, color = primary)
    drawLine(secondary, Offset(7.8f, 19.2f), Offset(16.2f, 19.2f), strokeWidth = 1.1f)
}

private fun DrawScope.drawCrescentAndStar(
    primary: Color,
    secondary: Color,
    tertiary: Color
) {
    drawCircle(color = secondary, radius = 8.4f, center = Offset(10.8f, 12f))
    drawCircle(color = primary.copy(alpha = 0.96f), radius = 6.7f, center = Offset(13.6f, 10.6f))
    drawStar(center = Offset(17.2f, 8.2f), outerRadius = 2.7f, innerRadius = 1.1f, color = tertiary)
    drawCircle(color = secondary, radius = 0.9f, center = Offset(18.5f, 15.2f))
}

private fun DrawScope.drawMosqueDome(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    onDark: Color
) {
    // Minaret left
    drawRoundRect(
        color = secondary.copy(alpha = 0.9f),
        topLeft = Offset(3.2f, 8.5f),
        size = Size(2.8f, 12.5f),
        cornerRadius = CornerRadius(1f, 1f)
    )
    drawCircle(color = tertiary, radius = 1.4f, center = Offset(4.6f, 7.2f))
    // Central dome
    val dome = Path().apply {
        moveTo(7.2f, 13.2f)
        cubicTo(7.2f, 7.2f, 11f, 6.2f, 13.5f, 4.4f)
        cubicTo(16f, 6.2f, 19.8f, 7.2f, 19.8f, 13.2f)
        close()
    }
    drawPath(dome, color = primary)
    drawPath(dome, color = secondary, style = Stroke(width = 1.2f))
    // Mosque hall
    drawRoundRect(
        color = secondary,
        topLeft = Offset(6.8f, 13.2f),
        size = Size(13.4f, 7.8f),
        cornerRadius = CornerRadius(1.2f, 1.2f)
    )
    // Arch door
    val door = Path().apply {
        moveTo(11.3f, 21f)
        lineTo(11.3f, 16.5f)
        quadraticTo(13.5f, 14.3f, 15.7f, 16.5f)
        lineTo(15.7f, 21f)
        close()
    }
    drawPath(door, color = onDark)
    // Tiny crescent above dome
    drawCircle(color = tertiary, radius = 1.1f, center = Offset(13.5f, 3.0f))
}

private fun DrawScope.drawRamadanBoyCharacter(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    onDark: Color
) {
    // Stylized Nubian cap boy (cultural Ramadan emblem)
    val skin = Color(0xFFD18E5C)
    // Round face
    drawCircle(color = skin, radius = 6.2f, center = Offset(12f, 13.4f))
    // Nubian Taqiyah cap with colorful bands
    val cap = Path().apply {
        moveTo(6.0f, 10.6f)
        quadraticTo(12f, 3.0f, 18.0f, 10.6f)
        close()
    }
    drawPath(cap, color = secondary)
    drawLine(tertiary, Offset(7.2f, 9.2f), Offset(16.8f, 9.2f), strokeWidth = 1.7f)
    drawLine(primary, Offset(8.5f, 7.1f), Offset(15.5f, 7.1f), strokeWidth = 1.4f)
    // Eyes & smile
    drawCircle(color = Color(0xFF1A120B), radius = 0.9f, center = Offset(9.8f, 13.0f))
    drawCircle(color = Color(0xFF1A120B), radius = 0.9f, center = Offset(14.2f, 13.0f))
    drawArc(
        color = Color(0xFF1A120B),
        startAngle = 15f,
        sweepAngle = 150f,
        useCenter = false,
        topLeft = Offset(9.6f, 14.0f),
        size = Size(4.8f, 3.0f),
        style = Stroke(width = 1.3f, cap = StrokeCap.Round)
    )
    // Small hand drum bottom corner accent
    drawCircle(color = tertiary, radius = 2.6f, center = Offset(18.5f, 19.2f))
    drawCircle(color = onDark, radius = 1.4f, center = Offset(18.5f, 19.2f))
}

private fun DrawScope.drawRamadanPuppetCharacter(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    onDark: Color
) {
    // Classic playful puppet character silhouette with long ears & bow tie
    // Left & right puppet ears
    drawOval(color = secondary, topLeft = Offset(6.4f, 2.2f), size = Size(3.8f, 8.2f))
    drawOval(color = tertiary.copy(alpha = 0.8f), topLeft = Offset(7.3f, 3.5f), size = Size(2.0f, 5.5f))
    drawOval(color = secondary, topLeft = Offset(13.8f, 2.2f), size = Size(3.8f, 8.2f))
    drawOval(color = tertiary.copy(alpha = 0.8f), topLeft = Offset(14.7f, 3.5f), size = Size(2.0f, 5.5f))
    // Head
    drawOval(color = primary, topLeft = Offset(6.2f, 8.0f), size = Size(11.6f, 10.2f))
    drawOval(color = onDark.copy(alpha = 0.9f), topLeft = Offset(7.8f, 11.4f), size = Size(8.4f, 5.6f))
    // Eyes & nose
    drawCircle(color = Color(0xFF1A120B), radius = 0.95f, center = Offset(10.0f, 12.2f))
    drawCircle(color = Color(0xFF1A120B), radius = 0.95f, center = Offset(14.0f, 12.2f))
    drawCircle(color = tertiary, radius = 1.1f, center = Offset(12f, 14.0f))
    // Bow tie
    val tie = Path().apply {
        moveTo(8.5f, 18.4f)
        lineTo(12f, 20.0f)
        lineTo(8.5f, 21.6f)
        close()
        moveTo(15.5f, 18.4f)
        lineTo(12f, 20.0f)
        lineTo(15.5f, 21.6f)
        close()
    }
    drawPath(tie, color = secondary)
}

private fun DrawScope.drawRamadanDrum(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    onDark: Color
) {
    // Drum body
    drawOval(color = primary, topLeft = Offset(4.5f, 9.0f), size = Size(15.0f, 9.5f))
    drawOval(color = secondary, topLeft = Offset(5.4f, 8.2f), size = Size(13.2f, 4.6f))
    drawOval(color = onDark.copy(alpha = 0.85f), topLeft = Offset(6.6f, 9.0f), size = Size(10.8f, 3.0f))
    // Zigzag lacing
    drawLine(tertiary, Offset(6.5f, 12.5f), Offset(9.5f, 17.5f), strokeWidth = 1.4f)
    drawLine(tertiary, Offset(9.5f, 17.5f), Offset(12.5f, 12.5f), strokeWidth = 1.4f)
    drawLine(tertiary, Offset(12.5f, 12.5f), Offset(15.5f, 17.5f), strokeWidth = 1.4f)
    // Drumstick
    drawLine(secondary, Offset(4.5f, 4.2f), Offset(11.5f, 9.5f), strokeWidth = 1.6f, cap = StrokeCap.Round)
    drawCircle(color = tertiary, radius = 1.3f, center = Offset(11.8f, 9.6f))
}

private fun DrawScope.drawEidConfettiCrescent(
    primary: Color,
    secondary: Color,
    tertiary: Color
) {
    drawCrescentAndStar(primary, secondary, tertiary)
    drawCircle(color = tertiary, radius = 1.2f, center = Offset(5.2f, 5.4f))
    drawCircle(color = secondary, radius = 1.1f, center = Offset(19.6f, 4.8f))
    drawStar(center = Offset(18.6f, 18.2f), outerRadius = 2.0f, innerRadius = 0.8f, color = primary)
    drawCircle(color = tertiary, radius = 1.0f, center = Offset(5.8f, 18.8f))
}

private fun DrawScope.drawEidBalloons(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    onDark: Color
) {
    // Back balloon
    drawOval(color = tertiary, topLeft = Offset(11.6f, 2.8f), size = Size(8.2f, 10.4f))
    drawLine(onDark.copy(alpha = 0.8f), Offset(15.7f, 13.2f), Offset(14.5f, 21f), strokeWidth = 1.2f)
    // Front balloon
    drawOval(color = secondary, topLeft = Offset(4.2f, 4.4f), size = Size(9.0f, 11.4f))
    drawOval(color = onDark.copy(alpha = 0.35f), topLeft = Offset(6.0f, 6.2f), size = Size(2.2f, 3.6f))
    drawLine(onDark.copy(alpha = 0.9f), Offset(8.7f, 15.8f), Offset(10.5f, 21.4f), strokeWidth = 1.3f)
    drawCircle(color = primary, radius = 1.1f, center = Offset(12.2f, 19.6f))
}

private fun DrawScope.drawEidSweetsPlate(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    onDark: Color
) {
    // Festive plate
    drawOval(color = primary, topLeft = Offset(3.0f, 14.0f), size = Size(18.0f, 6.2f))
    drawOval(color = secondary, topLeft = Offset(4.4f, 14.8f), size = Size(15.2f, 4.2f))
    // Kahk / sweet cookies dome stack
    drawCircle(color = Color(0xFFE9C46A), radius = 3.2f, center = Offset(8.8f, 13.4f))
    drawCircle(color = Color(0xFFF4A261), radius = 3.2f, center = Offset(15.2f, 13.4f))
    drawCircle(color = onDark, radius = 3.3f, center = Offset(12f, 10.6f))
    drawStar(center = Offset(12f, 5.4f), outerRadius = 2.0f, innerRadius = 0.8f, color = tertiary)
}

private fun DrawScope.drawEidSheep(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    onDark: Color
) {
    val fleece = Color(0xFFFDFBF7)
    // Fluffy wool cloud scallops
    val woolOffsets = listOf(
        Offset(12f, 7.0f) to 4.2f,
        Offset(7.6f, 8.6f) to 3.6f,
        Offset(16.4f, 8.6f) to 3.6f,
        Offset(6.8f, 13.0f) to 3.6f,
        Offset(17.2f, 13.0f) to 3.6f,
        Offset(9.4f, 16.0f) to 3.6f,
        Offset(14.6f, 16.0f) to 3.6f
    )
    woolOffsets.forEach { (center, radius) ->
        drawCircle(color = fleece, radius = radius, center = center)
    }
    // Legs
    drawRoundRect(primary, Offset(8.2f, 17.5f), Size(2.2f, 4.2f), CornerRadius(1f, 1f))
    drawRoundRect(primary, Offset(13.6f, 17.5f), Size(2.2f, 4.2f), CornerRadius(1f, 1f))
    // Curved golden horns
    drawArc(
        color = tertiary,
        startAngle = 150f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(5.2f, 6.2f),
        size = Size(4.6f, 4.4f),
        style = Stroke(width = 1.9f, cap = StrokeCap.Round)
    )
    drawArc(
        color = tertiary,
        startAngle = 210f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(14.2f, 6.2f),
        size = Size(4.6f, 4.4f),
        style = Stroke(width = 1.9f, cap = StrokeCap.Round)
    )
    // Face
    drawOval(color = Color(0xFF3E2F28), topLeft = Offset(8.4f, 9.0f), size = Size(7.2f, 7.6f))
    drawCircle(color = onDark, radius = 0.85f, center = Offset(10.5f, 12.2f))
    drawCircle(color = onDark, radius = 0.85f, center = Offset(13.5f, 12.2f))
    drawCircle(color = secondary, radius = 0.9f, center = Offset(12f, 14.5f))
}

private fun DrawScope.drawSacredKaaba(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    onDark: Color
) {
    // Kaaba cube silhouette
    val box = Path().apply {
        moveTo(5.0f, 7.0f)
        lineTo(12.0f, 4.2f)
        lineTo(19.0f, 7.0f)
        lineTo(19.0f, 19.6f)
        lineTo(12.0f, 21.4f)
        lineTo(5.0f, 19.6f)
        close()
    }
    drawPath(box, color = Color(0xFF1A1C20))
    drawPath(box, color = primary, style = Stroke(width = 1.1f, join = StrokeJoin.Round))
    // Golden Kiswah embroidery band
    drawLine(tertiary, Offset(5.0f, 10.6f), Offset(12.0f, 8.6f), strokeWidth = 2.0f)
    drawLine(tertiary, Offset(12.0f, 8.6f), Offset(19.0f, 10.6f), strokeWidth = 2.0f)
    // Golden door
    drawRoundRect(
        color = secondary,
        topLeft = Offset(14.0f, 13.0f),
        size = Size(2.6f, 4.8f),
        cornerRadius = CornerRadius(0.6f, 0.6f)
    )
    drawStar(center = Offset(12f, 2.5f), outerRadius = 1.4f, innerRadius = 0.6f, color = onDark)
}

private fun DrawScope.drawOct6EagleShield(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    onDark: Color
) {
    // Shield backdrop
    val shield = Path().apply {
        moveTo(5.0f, 4.5f)
        lineTo(19.0f, 4.5f)
        lineTo(18.2f, 14.6f)
        quadraticTo(12.0f, 21.4f, 12.0f, 21.4f)
        quadraticTo(5.8f, 14.6f, 5.8f, 14.6f)
        close()
    }
    drawPath(shield, color = primary)
    drawPath(shield, color = secondary, style = Stroke(width = 1.4f, join = StrokeJoin.Round))
    // Golden Eagle wings silhouette
    val eagle = Path().apply {
        moveTo(12.0f, 7.2f)
        lineTo(17.0f, 9.2f)
        lineTo(15.2f, 13.8f)
        lineTo(13.2f, 12.2f)
        lineTo(12.0f, 16.5f)
        lineTo(10.8f, 12.2f)
        lineTo(8.8f, 13.8f)
        lineTo(7.0f, 9.2f)
        close()
    }
    drawPath(eagle, color = secondary)
    drawCircle(color = onDark, radius = 1.0f, center = Offset(12f, 10.6f))
    drawCircle(color = tertiary, radius = 0.8f, center = Offset(12f, 6.2f))
}

private fun DrawScope.drawOct6VictoryCannons(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    onDark: Color
) {
    // Crossed victory cannons
    drawLine(secondary, Offset(5.2f, 16.8f), Offset(18.2f, 7.0f), strokeWidth = 3.2f, cap = StrokeCap.Round)
    drawLine(primary, Offset(18.8f, 16.8f), Offset(5.8f, 7.0f), strokeWidth = 3.2f, cap = StrokeCap.Round)
    // Carriage wheels
    drawCircle(color = secondary, radius = 2.6f, center = Offset(7.2f, 17.6f), style = Stroke(width = 1.6f))
    drawCircle(color = secondary, radius = 2.6f, center = Offset(16.8f, 17.6f), style = Stroke(width = 1.6f))
    // Celebratory star burst on top
    drawStar(center = Offset(12f, 5.0f), outerRadius = 2.7f, innerRadius = 1.1f, color = tertiary)
    drawCircle(color = onDark, radius = 0.9f, center = Offset(12f, 5.0f))
}

private fun DrawScope.drawOct6FlagBanner(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    onDark: Color
) {
    // Flagpole
    drawLine(secondary, Offset(4.8f, 3.5f), Offset(4.8f, 21.2f), strokeWidth = 1.8f, cap = StrokeCap.Round)
    // Three horizontal banner stripes (Red / Light / Dark-Olive-Gold accent)
    drawRoundRect(tertiary, Offset(6.2f, 4.5f), Size(13.6f, 4.0f), CornerRadius(0.8f, 0.8f))
    drawRoundRect(onDark, Offset(6.2f, 8.5f), Size(13.6f, 4.0f), CornerRadius(0.8f, 0.8f))
    drawRoundRect(Color(0xFF1A221E), Offset(6.2f, 12.5f), Size(13.6f, 4.0f), CornerRadius(0.8f, 0.8f))
    // Golden eagle emblem center
    drawStar(center = Offset(13.0f, 10.5f), outerRadius = 1.7f, innerRadius = 0.8f, color = secondary)
    drawCircle(color = primary, radius = 0.8f, center = Offset(4.8f, 3.2f))
}

private fun DrawScope.drawOct6MedalStar(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    onDark: Color
) {
    // Ribbon
    val ribbon = Path().apply {
        moveTo(7.5f, 3.0f)
        lineTo(16.5f, 3.0f)
        lineTo(14.0f, 10.2f)
        lineTo(10.0f, 10.2f)
        close()
    }
    drawPath(ribbon, color = tertiary)
    drawCircle(color = secondary, radius = 6.2f, center = Offset(12f, 15.2f))
    drawCircle(color = primary, radius = 4.6f, center = Offset(12f, 15.2f))
    drawStar(center = Offset(12f, 15.2f), outerRadius = 3.0f, innerRadius = 1.2f, color = onDark)
}

private fun DrawScope.drawMawlidGreenDome(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    onDark: Color
) {
    // Green prophetic dome + gold finial
    drawRoundRect(secondary, Offset(17.2f, 6.2f), Size(2.4f, 14.8f), CornerRadius(1f, 1f))
    drawCircle(color = tertiary, radius = 1.2f, center = Offset(18.4f, 5.0f))
    val dome = Path().apply {
        moveTo(4.2f, 14.2f)
        cubicTo(4.2f, 7.6f, 8.6f, 6.4f, 10.8f, 4.2f)
        cubicTo(13.0f, 6.4f, 17.0f, 7.6f, 17.0f, 14.2f)
        close()
    }
    drawPath(dome, color = primary)
    drawPath(dome, color = secondary, style = Stroke(width = 1.2f))
    drawRoundRect(secondary.copy(alpha = 0.92f), Offset(4.2f, 14.2f), Size(12.8f, 6.8f), CornerRadius(1f, 1f))
    drawCircle(color = onDark, radius = 1.6f, center = Offset(10.6f, 17.6f))
    drawStar(center = Offset(10.8f, 2.7f), outerRadius = 1.4f, innerRadius = 0.6f, color = tertiary)
}

private fun DrawScope.drawMawlidRosette(
    primary: Color,
    secondary: Color,
    tertiary: Color
) {
    // 8-point Islamic geometric star rosette
    drawStar(center = Offset(12f, 12f), outerRadius = 9.4f, innerRadius = 5.4f, color = primary, points = 8)
    drawStar(center = Offset(12f, 12f), outerRadius = 6.2f, innerRadius = 3.4f, color = secondary, points = 8)
    drawCircle(color = tertiary, radius = 2.0f, center = Offset(12f, 12f))
}

private fun DrawScope.drawMawlidArousaDoll(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    onDark: Color
) {
    // Heritage Mawlid Arousa fan crown & triangular ornate dress
    val fanCrown = Path().apply {
        moveTo(5.0f, 8.8f)
        quadraticTo(12.0f, 1.8f, 19.0f, 8.8f)
        lineTo(15.2f, 9.4f)
        lineTo(8.8f, 9.4f)
        close()
    }
    drawPath(fanCrown, color = secondary)
    // Head
    drawCircle(color = onDark, radius = 2.6f, center = Offset(12f, 8.4f))
    // Dress triangle
    val dress = Path().apply {
        moveTo(9.4f, 11.4f)
        lineTo(14.6f, 11.4f)
        lineTo(18.2f, 21.0f)
        lineTo(5.8f, 21.0f)
        close()
    }
    drawPath(dress, color = primary)
    drawPath(dress, color = tertiary, style = Stroke(width = 1.3f, join = StrokeJoin.Round))
    drawCircle(color = tertiary, radius = 1.2f, center = Offset(12f, 15.8f))
}

private fun DrawScope.drawChristmasTree(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    onDark: Color
) {
    // Trunk
    drawRoundRect(Color(0xFF7A4B2A), Offset(10.3f, 18.2f), Size(3.4f, 3.6f), CornerRadius(0.6f, 0.6f))
    // 3 layered pine tiers
    val bottomTier = Path().apply {
        moveTo(4.0f, 18.4f)
        lineTo(12.0f, 11.4f)
        lineTo(20.0f, 18.4f)
        close()
    }
    val midTier = Path().apply {
        moveTo(5.8f, 13.8f)
        lineTo(12.0f, 7.6f)
        lineTo(18.2f, 13.8f)
        close()
    }
    val topTier = Path().apply {
        moveTo(7.8f, 9.6f)
        lineTo(12.0f, 4.6f)
        lineTo(16.2f, 9.6f)
        close()
    }
    drawPath(bottomTier, color = secondary)
    drawPath(midTier, color = secondary.copy(alpha = 0.92f))
    drawPath(topTier, color = secondary)
    // Baubles
    drawCircle(color = primary, radius = 1.1f, center = Offset(9.5f, 15.8f))
    drawCircle(color = tertiary, radius = 1.1f, center = Offset(14.4f, 16.0f))
    drawCircle(color = onDark, radius = 1.0f, center = Offset(12.2f, 11.6f))
    // Top star
    drawStar(center = Offset(12f, 3.6f), outerRadius = 2.1f, innerRadius = 0.9f, color = tertiary)
}

private fun DrawScope.drawChristmasSanta(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    onDark: Color
) {
    val skin = Color(0xFFFFD1BA)
    // Beard
    drawCircle(color = onDark, radius = 6.2f, center = Offset(12f, 15.4f))
    // Face
    drawCircle(color = skin, radius = 4.2f, center = Offset(12f, 11.4f))
    // Red Santa hat
    val hat = Path().apply {
        moveTo(7.4f, 9.8f)
        quadraticTo(12.0f, 2.5f, 18.0f, 6.2f)
        lineTo(16.6f, 9.8f)
        close()
    }
    drawPath(hat, color = primary)
    drawRoundRect(onDark, Offset(6.8f, 9.0f), Size(10.4f, 2.2f), CornerRadius(1.1f, 1.1f))
    drawCircle(color = onDark, radius = 1.4f, center = Offset(18.2f, 6.6f))
    // Eyes & rosy nose
    drawCircle(color = Color(0xFF1F1D2B), radius = 0.75f, center = Offset(10.5f, 11.4f))
    drawCircle(color = Color(0xFF1F1D2B), radius = 0.75f, center = Offset(13.5f, 11.4f))
    drawCircle(color = tertiary, radius = 1.0f, center = Offset(12f, 12.8f))
    // Secondary sparkle accent
    drawCircle(color = secondary, radius = 0.9f, center = Offset(5.2f, 6.0f))
}

private fun DrawScope.drawChristmasGift(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    onDark: Color
) {
    // Box & lid
    drawRoundRect(primary, Offset(4.8f, 9.6f), Size(14.4f, 11.2f), CornerRadius(1.6f, 1.6f))
    drawRoundRect(secondary, Offset(3.8f, 7.2f), Size(16.4f, 3.4f), CornerRadius(1.2f, 1.2f))
    // Ribbons
    drawLine(tertiary, Offset(12f, 7.2f), Offset(12f, 20.8f), strokeWidth = 2.2f)
    drawLine(onDark.copy(alpha = 0.85f), Offset(4.8f, 15.0f), Offset(19.2f, 15.0f), strokeWidth = 1.8f)
    // Ribbon bow loops
    drawCircle(color = tertiary, radius = 2.0f, center = Offset(9.5f, 5.4f), style = Stroke(width = 1.4f))
    drawCircle(color = tertiary, radius = 2.0f, center = Offset(14.5f, 5.4f), style = Stroke(width = 1.4f))
}

private fun DrawScope.drawChristmasSnowflake(color: Color, glow: Color) {
    for (i in 0 until 6) {
        val angle = (i * 60.0) * PI / 180.0
        val dx = (cos(angle) * 8.6f).toFloat()
        val dy = (sin(angle) * 8.6f).toFloat()
        drawLine(color, Offset(12f, 12f), Offset(12f + dx, 12f + dy), strokeWidth = 1.6f, cap = StrokeCap.Round)
    }
    drawCircle(color = glow, radius = 2.2f, center = Offset(12f, 12f))
}

private fun DrawScope.drawChristmasBell(
    primary: Color,
    secondary: Color,
    tertiary: Color
) {
    val bell = Path().apply {
        moveTo(12f, 4.4f)
        cubicTo(7.4f, 4.8f, 6.2f, 9.8f, 5.2f, 16.4f)
        lineTo(18.8f, 16.4f)
        cubicTo(17.8f, 9.8f, 16.6f, 4.8f, 12f, 4.4f)
        close()
    }
    drawPath(bell, color = tertiary)
    drawCircle(color = primary, radius = 2.0f, center = Offset(12f, 18.2f))
    drawCircle(color = secondary, radius = 1.4f, center = Offset(12f, 3.8f))
}

private fun DrawScope.drawHalloweenPumpkin(
    primary: Color,
    secondary: Color,
    tertiary: Color
) {
    // Stem
    drawRoundRect(tertiary, Offset(10.8f, 3.0f), Size(2.4f, 3.6f), CornerRadius(0.8f, 0.8f))
    // Pumpkin ribs
    drawOval(color = primary, topLeft = Offset(3.4f, 6.4f), size = Size(17.2f, 14.4f))
    drawOval(color = secondary.copy(alpha = 0.55f), topLeft = Offset(7.2f, 6.4f), size = Size(9.6f, 14.4f))
    // Glowing triangle eyes & grin
    val darkCut = Color(0xFF180C24)
    val leftEye = Path().apply {
        moveTo(7.6f, 12.2f)
        lineTo(9.4f, 9.4f)
        lineTo(10.8f, 12.2f)
        close()
    }
    val rightEye = Path().apply {
        moveTo(13.2f, 12.2f)
        lineTo(14.6f, 9.4f)
        lineTo(16.4f, 12.2f)
        close()
    }
    val mouth = Path().apply {
        moveTo(7.2f, 15.2f)
        lineTo(9.2f, 17.6f)
        lineTo(12.0f, 15.8f)
        lineTo(14.8f, 17.6f)
        lineTo(16.8f, 15.2f)
        quadraticTo(12.0f, 19.6f, 7.2f, 15.2f)
        close()
    }
    drawPath(leftEye, color = darkCut)
    drawPath(rightEye, color = darkCut)
    drawPath(mouth, color = darkCut)
}

private fun DrawScope.drawHalloweenGhost(
    primary: Color,
    secondary: Color,
    onDark: Color
) {
    val ghost = Path().apply {
        moveTo(5.6f, 19.6f)
        lineTo(5.6f, 10.8f)
        cubicTo(5.6f, 4.4f, 18.4f, 4.4f, 18.4f, 10.8f)
        lineTo(18.4f, 19.6f)
        lineTo(15.2f, 17.6f)
        lineTo(12.0f, 19.8f)
        lineTo(8.8f, 17.6f)
        close()
    }
    drawPath(ghost, color = onDark)
    drawPath(ghost, color = secondary, style = Stroke(width = 1.2f, join = StrokeJoin.Round))
    drawCircle(color = primary, radius = 1.2f, center = Offset(9.6f, 10.8f))
    drawCircle(color = primary, radius = 1.2f, center = Offset(14.4f, 10.8f))
    drawOval(color = secondary, topLeft = Offset(10.8f, 13.2f), size = Size(2.4f, 2.8f))
}

private fun DrawScope.drawHalloweenBat(
    primary: Color,
    secondary: Color,
    tertiary: Color
) {
    val bat = Path().apply {
        moveTo(12.0f, 8.6f)
        lineTo(13.8f, 6.2f)
        lineTo(14.2f, 9.2f)
        cubicTo(17.4f, 6.4f, 20.6f, 8.0f, 21.8f, 11.4f)
        quadraticTo(18.0f, 13.0f, 17.4f, 16.0f)
        quadraticTo(14.8f, 14.0f, 12.0f, 17.8f)
        quadraticTo(9.2f, 14.0f, 6.6f, 16.0f)
        quadraticTo(6.0f, 13.0f, 2.2f, 11.4f)
        cubicTo(3.4f, 8.0f, 6.6f, 6.4f, 9.8f, 9.2f)
        lineTo(10.2f, 6.2f)
        close()
    }
    drawPath(bat, color = secondary)
    drawPath(bat, color = primary, style = Stroke(width = 1.0f, join = StrokeJoin.Round))
    drawCircle(color = tertiary, radius = 0.9f, center = Offset(10.8f, 11.0f))
    drawCircle(color = tertiary, radius = 0.9f, center = Offset(13.2f, 11.0f))
}

private fun DrawScope.drawHalloweenWitchHat(
    primary: Color,
    secondary: Color,
    tertiary: Color
) {
    val cone = Path().apply {
        moveTo(6.2f, 16.6f)
        lineTo(11.4f, 3.2f)
        lineTo(16.6f, 7.6f)
        lineTo(17.8f, 16.6f)
        close()
    }
    drawPath(cone, color = secondary)
    // Hat band + buckle
    drawLine(primary, Offset(6.8f, 14.8f), Offset(17.2f, 14.8f), strokeWidth = 2.2f)
    drawRoundRect(tertiary, Offset(10.2f, 13.4f), Size(3.6f, 2.8f), CornerRadius(0.6f, 0.6f))
    // Brim
    drawOval(color = secondary, topLeft = Offset(2.6f, 15.8f), size = Size(18.8f, 4.4f))
}

private fun DrawScope.drawStar(
    center: Offset,
    outerRadius: Float,
    innerRadius: Float,
    color: Color,
    points: Int = 5
) {
    val path = Path()
    val angleStep = PI / points
    for (i in 0 until points * 2) {
        val r = if (i % 2 == 0) outerRadius else innerRadius
        val angle = i * angleStep - PI / 2.0
        val x = center.x + (cos(angle) * r).toFloat()
        val y = center.y + (sin(angle) * r).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color = color)
}
