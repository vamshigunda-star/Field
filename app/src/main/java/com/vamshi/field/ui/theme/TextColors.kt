package com.vamshi.field.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/**
 * Blue for TEXT. Use this, not [ColorScheme.primary], whenever blue colours letters: names,
 * labels, counts, links, text buttons.
 *
 * Electric Blue (#0052FF) is a fill colour. On the dark surface it reads at about 2.5:1 (1.8:1 on
 * a dialog), well under the 4.5:1 text needs, so in dark mode it's lifted toward white — the same
 * lift the Home mini-radar already used. Light mode returns [ColorScheme.primary] unchanged.
 * Fills, borders, icon tints and indicators keep `primary`: at that size the vivid blue reads fine.
 */
val ColorScheme.primaryText: Color
    get() = readableAccentText(primary)

/**
 * [accent] as a text colour on this scheme's surfaces: unchanged in light mode or when it's
 * already light, lifted toward white when it's a dark colour on a dark surface (#0052FF → #99BAFF,
 * ~7.5:1 on the dark card).
 */
fun ColorScheme.readableAccentText(accent: Color): Color =
    if (surface.luminance() < 0.5f && accent.luminance() < 0.3f) {
        lerp(accent, Color.White, 0.60f)
    } else {
        accent
    }
