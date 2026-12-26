package com.mohar.app.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Authentic Nepali Tactile Palette:
 * - Light Mode: Handmade Lokta Paper, Bhaktapur Terracotta Brick, Patan Brass & Simrik Vermilion
 * - Dark Mode: Carved Sal Wood Charcoal, Lacquered Bahi-Khata Oxblood & Burnished Temple Brass
 */
object MoharColors {
    // Light Mode — Handmade Lokta Paper & Bhaktapur Clay
    val LightBackground = Color(0xFFF6EFE2)          // Warm Lokta parchment
    val LightSurface = Color(0xFFEDE2CE)             // Pressed Lokta fiber card
    val LightSurfaceElevated = Color(0xFFFAF5EB)     // Bright Lokta sheet
    val LightDivider = Color(0xFFD6C3A5)             // Aged brass-ochre ledger rule
    val LightTextPrimary = Color(0xFF231A14)         // Lampblack ink (Masi)
    val LightTextSecondary = Color(0xFF665647)       // Warm walnut sepia

    // Light Mode Hero — Traditional Red Bahi-Khata (बही खाता) Ledger Cover
    val LightHeroStart = Color(0xFF8E2420)           // Deep Simrik crimson
    val LightHeroEnd = Color(0xFF6B1815)             // Lacquered temple maroon
    val LightHeroBorder = Color(0xFFD4A24E)          // Patan antique brass trim
    val LightHeroText = Color(0xFFFAF4E8)            // Warm Lokta cream on hero
    val LightHeroTextMuted = Color(0xFFE6CEB0)       // Soft brass-cream on hero

    // Dark Mode — Carved Sal Wood & Patan Copper Night
    val DarkBackground = Color(0xFF14110F)           // Warm Sal-wood obsidian (never cold grey)
    val DarkSurface = Color(0xFF1E1916)              // Dark carved wood surface
    val DarkSurfaceElevated = Color(0xFF29221D)      // Warm bronze-charcoal elevated card
    val DarkDivider = Color(0xFF3C3128)              // Burnished brass-umber hairline
    val DarkTextPrimary = Color(0xFFF5ECE0)          // Warm parchment ivory
    val DarkTextSecondary = Color(0xFFB5A492)        // Himalayan sandstone

    // Dark Mode Hero — Lacquered Oxblood & Temple Brass
    val DarkHeroStart = Color(0xFF331715)            // Deep oxblood Bahi-Khata
    val DarkHeroEnd = Color(0xFF211210)              // Dark lacquered teak
    val DarkHeroBorder = Color(0xFFC99746)           // Burnished Patan brass
    val DarkHeroText = Color(0xFFFAF2E4)             // Warm ivory
    val DarkHeroTextMuted = Color(0xFFD6BE9F)        // Antique gold-sand

    // Semantic Accents — Light
    val SimrikCrimsonLight = Color(0xFFB33028)       // Simrik / Expense
    val SimrikCrimsonContainerLight = Color(0xFFF5DDD8)
    val PineMossLight = Color(0xFF1E6B4F)            // Himalayan Juniper / Income
    val PineMossContainerLight = Color(0xFFDCECE4)
    val PatanBrassLight = Color(0xFFB8741C)          // Patan Brass / Sayapatri / Transfer & Pending
    val PatanBrassContainerLight = Color(0xFFF7E9D2)
    val DhakaIndigoLight = Color(0xFF2C4A63)         // Traditional Palpali Dhaka indigo

    // Semantic Accents — Dark
    val SimrikCrimsonDark = Color(0xFFE86C61)        // Glowing Simrik / Expense
    val SimrikCrimsonContainerDark = Color(0xFF3B1D1A)
    val PineMossDark = Color(0xFF56B889)             // Himalayan Jade / Income
    val PineMossContainerDark = Color(0xFF172E23)
    val PatanBrassDark = Color(0xFFE2A748)           // Temple Brass / Transfer & Pending
    val PatanBrassContainerDark = Color(0xFF352614)
    val DhakaIndigoDark = Color(0xFF6B99BD)

    // Earth & Mineral Chart Palette
    val ChartPaletteLight = listOf(
        Color(0xFFB33028), // Simrik Vermilion
        Color(0xFFB8741C), // Patan Brass
        Color(0xFF1E6B4F), // Juniper Moss
        Color(0xFF2C4A63), // Palpali Indigo
        Color(0xFF8A4B32), // Bhaktapur Terracotta
        Color(0xFF6E4B78), // Himalayan Plum
        Color(0xFF47736E), // Glacial Jade
        Color(0xFF9C7B32)  // Antique Mohar Gold
    )

    val ChartPaletteDark = listOf(
        Color(0xFFE86C61),
        Color(0xFFE2A748),
        Color(0xFF56B889),
        Color(0xFF6B99BD),
        Color(0xFFC98063),
        Color(0xFFA883B5),
        Color(0xFF72ABA4),
        Color(0xFFD6B365)
    )
}
