package com.ipvio.stream

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Design values of the player. Same spacing and sizes everywhere so everything looks calm and even. */
object PT {
    // Colors (base colors Bg/Surf/Accent1/Accent2/Muted come from Ui.kt)
    val T2 = Color(0xFFB8BDCC)          // second text color
    val Live = Color(0xFFFF3B5C)
    val Gold = DS.Gold
    val Ink = Color(0xFF0B0C12)         // dark text on white focus
    val InkSoft = Color(0xFF3C4256)
    val PanelBg = Color(0xF2111320)     // menu surfaces
    val PanelBorder = DS.Overlay1
    val BtnBg = Color(0x24FFFFFF)       // round buttons at rest
    val Track = DS.Overlay3
    val Buffered = Color(0x6BFFFFFF)
    val ScrimTop = Color(0xCC000000)
    val ScrimBottom = Color(0xE6000000)

    // Margins (overscan-safe)
    val MarginX = 56.dp
    val MarginY = 32.dp

    // Buttons
    val BtnSize = 52.dp
    val BtnPrimary = 64.dp
    val BtnGap = 16.dp

    // Menus
    val PanelRadius = 24.dp
    val RowHeight = 52.dp
    val RowGap = 4.dp
}

/** Equal-width digits so clock times do not "jitter". */
val TNUM = TextStyle(fontFeatureSettings = "tnum")

/**
 * T-119: THE button spec of the three player menus — OK dock, quick-guide rail, full-guide rail.
 * One circle, one glass, one idle fill, everywhere. Focus = white circle (the buttons themselves),
 * the applied filter / category = Accent1 red.
 */
val DockCircle = 21.dp   // T-120: halved on the maintainer's device verdict ("crissement trop gros")
val DockIcon = 12.dp
val DockEmoji = 11.sp
val DockIdle = Color(0x1AFFFFFF)
val DockGlass = Color(0x9E0B0E17)
val DockGlassBorder = Color(0x2EFFFFFF)
