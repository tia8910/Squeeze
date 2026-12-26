package com.squeeze.app.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Squeeze.fit brand tokens, taken verbatim from the brand sheet.
 *
 * The light values are the design's CSS custom properties transcribed one for one, so a
 * screenshot of this app and a screenshot of the brand sheet sample the same pixels. Where
 * the design used a literal instead of a variable — the stat tile's `#fafbfe`, the history
 * row's `#f7f9fd` — that literal is named here rather than approximated with an existing
 * token, because those two greys are deliberately different and collapsing them would flatten
 * the card hierarchy the design is built on.
 *
 * Two colours carry the identity: an electric blue for anything actionable or measured, and
 * a deep navy for text and the mark. Everything else is a neutral. With only one accent, a
 * blue element always means "this is the data" or "this is the action".
 *
 * The brand sheet is light-only. The dark values below are a separate design against a dark
 * ground, not an inversion — inverting would push the blue too dark to still read as the
 * accent, which is the one thing it has to do.
 */
object Brand {

    // --- Light: transcribed from the brand sheet's :root ---

    /** `--navy`. Text and the mark. Never pure black. */
    val Navy = Color(0xFF081C45)

    /** `--blue`. The single accent. */
    val Blue = Color(0xFF1768FF)

    /** `--blue-2`. The far end of every blue gradient, and notice text. */
    val BlueDeep = Color(0xFF0E4BD8)

    // Four grounds, each a clear step from the next, so what can be tapped is seen at a glance:
    // the page, then a white card with an edge, then a fill inside a card, then a chip.

    /** `--ice`. Chips, notice pills, tab tracks: seen both on the page and on a white card. */
    val Ice = Color(0xFFDDE7F9)

    /** `--muted`. Secondary copy. */
    val Muted = Color(0xFF5B6479)

    /** `--line`. Hairline borders. Depth comes from these rather than from elevation. */
    val Line = Color(0xFFCBD7EC)

    val Card = Color(0xFFFFFFFF)

    /** The page: cool and clearly darker than a card, so white cards stand out on it. */
    val Ground = Color(0xFFECF1FB)

    /** A fill inside a white card. On the page itself it needs an edge in [Line]. */
    val Sunken = Color(0xFFF1F5FD)

    /** A row that stands by itself on the page: a small card, always drawn with an edge. */
    val RowFill = Color(0xFFFFFFFF)

    /** `.intro` copy. */
    val Body = Color(0xFF34415C)

    /** `.sub` copy, inside cards. */
    val Sub = Color(0xFF4E5A72)

    /** `.btn.secondary` border. A tinted blue, not the accent at low alpha. */
    val OutlineBlue = Color(0xFF8DB3FF)

    /** `.nav` inactive. */
    val NavIdle = Color(0xFF7A8396)

    // `.app-icon.blue` gradient stops.
    val IconBlueLight = Color(0xFF36A0FF)
    val IconBlueDeep = Color(0xFF0757EA)

    // --- Dark: designed against the dark ground, not derived by inversion ---

    val DarkGround = Color(0xFF050B18)
    val DarkCard = Color(0xFF0F1A31)
    val DarkSunken = Color(0xFF16233F)
    val DarkRowFill = Color(0xFF14203A)
    val DarkLine = Color(0xFF2B3B5E)
    val DarkMuted = Color(0xFF8D9CBC)
    val DarkSub = Color(0xFFA9B8D6)
    val DarkInk = Color(0xFFF2F6FF)

    /** The accent lifted so it still carries against the dark ground. */
    val DarkBlue = Color(0xFF4C8CFF)
    /** The dark counterpart to [Ice]: a blue-tinted sunken fill for notices and chips. */
    val DarkIce = Color(0xFF1A2A4D)

    val Success = Color(0xFF16A34A)
    val Warning = Color(0xFFF59E0B)
    val Danger = Color(0xFFDC2626)

    /** Gold: records and Pro only. [GoldInk] is the same gold dark enough to read on white. */
    val Gold = Color(0xFFF5C55E)
    val GoldInk = Color(0xFF9A6B0E)

    /** The lighter blue that carries links and figures on the dark ground. */
    val BlueLight = Color(0xFF36A0FF)
}
