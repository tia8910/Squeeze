package com.squeeze.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** What the user chose in Settings. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * Whether the app is currently rendering dark.
 *
 * Exposed as a composition local because several brand surfaces need the answer and must
 * not each re-derive it from the system setting, which would ignore an explicit override.
 */
val LocalIsDarkTheme = staticCompositionLocalOf { false }

private val LightColors = lightColorScheme(
    primary = Brand.Blue,
    onPrimary = Color.White,
    primaryContainer = Brand.Ice,
    onPrimaryContainer = Brand.BlueDeep,

    secondary = Brand.Navy,
    onSecondary = Color.White,
    secondaryContainer = Brand.Sunken,
    onSecondaryContainer = Brand.Navy,

    tertiary = Brand.BlueDeep,
    onTertiary = Color.White,

    background = Brand.Ground,
    onBackground = Brand.Navy,
    surface = Brand.Card,
    onSurface = Brand.Navy,

    // The pale disc behind the full-colour mark, and any inset that should read as
    // "recessed but still white-ish".
    surfaceVariant = Brand.Ice,
    onSurfaceVariant = Brand.Muted,

    // Material derives these from the primary when they are left unset, which tints every
    // default Card a pale lavender — visibly off-brand against the flat white the design is
    // built on. Pinning them to the real neutrals is what keeps a stock Card looking like
    // the rest of the app.
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Brand.Sunken,
    surfaceContainerHigh = Brand.Sunken,
    surfaceContainerHighest = Brand.Ice,
    surfaceBright = Color.White,
    surfaceDim = Brand.Sunken,

    // Elevation overlay colour. Left at its default, a raised surface picks up a blue wash.
    surfaceTint = Color.Transparent,

    error = Brand.Danger,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),

    outline = Brand.Line,
    outlineVariant = Brand.Line,
)

private val DarkColors = darkColorScheme(
    primary = Brand.DarkBlue,
    onPrimary = Color(0xFF04122B),
    primaryContainer = Brand.DarkIce,
    onPrimaryContainer = Color(0xFFCFE0FF),

    secondary = Color(0xFFCFE0FF),
    onSecondary = Brand.Navy,
    secondaryContainer = Brand.DarkSunken,
    onSecondaryContainer = Color(0xFFCFE0FF),

    tertiary = Brand.DarkBlue,
    onTertiary = Color(0xFF04122B),

    background = Brand.DarkGround,
    onBackground = Brand.DarkInk,
    surface = Brand.DarkCard,
    onSurface = Brand.DarkInk,

    surfaceVariant = Brand.DarkIce,
    onSurfaceVariant = Brand.DarkMuted,

    surfaceContainerLowest = Brand.DarkGround,
    surfaceContainerLow = Brand.DarkCard,
    surfaceContainer = Brand.DarkCard,
    surfaceContainerHigh = Brand.DarkSunken,
    surfaceContainerHighest = Brand.DarkSunken,
    surfaceBright = Brand.DarkSunken,
    surfaceDim = Brand.DarkGround,
    surfaceTint = Color.Transparent,

    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF4A1414),
    onErrorContainer = Color(0xFFFFDAD6),

    outline = Brand.DarkLine,
    outlineVariant = Brand.DarkLine,
)

/**
 * The brand sheet's type scale.
 *
 * Sizes are the design's own, taken from its phone frame rather than its desktop hero: the
 * mockup's 355px phone is close to a real handset, so `.metric` at 68px maps to 68sp and
 * `.stat b` at 18px maps to 18sp directly. The one exception is the hero wordmark, where the
 * design's own `max-width:720px` breakpoint drops 74px to 48px — that is the design telling
 * us what it wants at phone width, so [Typography.displayMedium] uses 48sp.
 *
 * Tracking is scaled with the size rather than copied, since -5px at 74px and -5px at 48px
 * are very different tightnesses. The ratio (about -0.068em) is what stays constant.
 */
/** Plus Jakarta Sans (SIL OFL, third_party/plus-jakarta-sans), bundled so it never fetches. */
val Jakarta = androidx.compose.ui.text.font.FontFamily(
    androidx.compose.ui.text.font.Font(com.squeeze.app.R.font.jakarta_regular, FontWeight.Normal),
    androidx.compose.ui.text.font.Font(com.squeeze.app.R.font.jakarta_medium, FontWeight.Medium),
    androidx.compose.ui.text.font.Font(com.squeeze.app.R.font.jakarta_semibold, FontWeight.SemiBold),
    androidx.compose.ui.text.font.Font(com.squeeze.app.R.font.jakarta_bold, FontWeight.Bold),
    androidx.compose.ui.text.font.Font(com.squeeze.app.R.font.jakarta_extrabold, FontWeight.ExtraBold),
    androidx.compose.ui.text.font.Font(com.squeeze.app.R.font.jakarta_extrabold, FontWeight.Black),
)

private fun TextStyle.jakarta() = copy(fontFamily = Jakarta)

/**
 * Alexandria (SIL OFL, third_party/alexandria), for Arabic. A geometric face drawn by an Egyptian
 * designer, with Latin letters that sit well beside Plus Jakarta Sans, so numbers and the odd
 * English word inside Arabic text still look like the brand.
 */
val Alexandria = androidx.compose.ui.text.font.FontFamily(
    androidx.compose.ui.text.font.Font(com.squeeze.app.R.font.alexandria_regular, FontWeight.Normal),
    androidx.compose.ui.text.font.Font(com.squeeze.app.R.font.alexandria_medium, FontWeight.Medium),
    androidx.compose.ui.text.font.Font(com.squeeze.app.R.font.alexandria_semibold, FontWeight.SemiBold),
    androidx.compose.ui.text.font.Font(com.squeeze.app.R.font.alexandria_bold, FontWeight.Bold),
    androidx.compose.ui.text.font.Font(com.squeeze.app.R.font.alexandria_extrabold, FontWeight.ExtraBold),
    androidx.compose.ui.text.font.Font(com.squeeze.app.R.font.alexandria_extrabold, FontWeight.Black),
)

/**
 * The same scale for Arabic: Alexandria, no letter spacing (it pulls joined letters apart), and
 * line heights left to the font, whose taller marks above and below the line would be clipped by
 * the Latin heights.
 */
private fun TextStyle.arabic() = copy(
    fontFamily = Alexandria,
    letterSpacing = 0.sp,
    lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified,
)

private val SqueezeTypography = Typography().run {
    copy(
        // `.metric` — the hero number, the whole point of the home screen.
        displayLarge = displayLarge.copy(
            fontWeight = FontWeight.ExtraBold,
            fontSize = 64.sp,
            lineHeight = 68.sp,
            letterSpacing = (-2.5).sp,
        ),
        // `.wordmark` at the design's phone breakpoint.
        displayMedium = displayMedium.copy(
            fontWeight = FontWeight.Black,
            fontSize = 48.sp,
            lineHeight = 50.sp,
            letterSpacing = (-3.2).sp,
        ),
        displaySmall = displaySmall.copy(
            fontWeight = FontWeight.ExtraBold,
            fontSize = 34.sp,
            lineHeight = 40.sp,
            letterSpacing = (-1.2).sp,
        ),
        // `.celebrate h2`
        headlineMedium = headlineMedium.copy(
            fontWeight = FontWeight.ExtraBold,
            fontSize = 28.sp,
            lineHeight = 34.sp,
            letterSpacing = (-0.6).sp,
        ),
        // `.panel h3`
        headlineSmall = headlineSmall.copy(
            fontWeight = FontWeight.ExtraBold,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            letterSpacing = (-0.4).sp,
        ),
        // `.metric small` — the unit riding beside the hero number.
        titleLarge = titleLarge.copy(
            fontWeight = FontWeight.ExtraBold,
            fontSize = 22.sp,
            lineHeight = 26.sp,
            letterSpacing = 0.sp,
        ),
        // `.stat b`, `.mini-brand`
        titleMedium = titleMedium.copy(
            fontWeight = FontWeight.ExtraBold,
            fontSize = 18.sp,
            lineHeight = 22.sp,
            letterSpacing = (-0.3).sp,
        ),
        // `.feature h4`, `.history h4`
        titleSmall = titleSmall.copy(
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            lineHeight = 19.sp,
            letterSpacing = (-0.2).sp,
        ),
        // `.eyebrow`, and the label on both buttons.
        labelLarge = labelLarge.copy(
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.sp,
        ),
        bodyLarge = bodyLarge.copy(fontSize = 15.sp, lineHeight = 23.sp),
        bodyMedium = bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
        // `.sub`, `.row`, `.feature p`
        bodySmall = bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
        // `.nav`
        labelMedium = labelMedium.copy(
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = 0.1.sp,
        ),
        // `.stat span`
        labelSmall = TextStyle(
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = 0.4.sp,
        ),
    )
}.let { t ->
    t.copy(
        displayLarge = t.displayLarge.jakarta(),
        displayMedium = t.displayMedium.jakarta(),
        displaySmall = t.displaySmall.jakarta(),
        headlineLarge = t.headlineLarge.jakarta(),
        headlineMedium = t.headlineMedium.jakarta(),
        headlineSmall = t.headlineSmall.jakarta(),
        titleLarge = t.titleLarge.jakarta(),
        titleMedium = t.titleMedium.jakarta(),
        titleSmall = t.titleSmall.jakarta(),
        bodyLarge = t.bodyLarge.jakarta(),
        bodyMedium = t.bodyMedium.jakarta(),
        bodySmall = t.bodySmall.jakarta(),
        labelLarge = t.labelLarge.jakarta(),
        labelMedium = t.labelMedium.jakarta(),
        labelSmall = t.labelSmall.jakarta(),
    )
}

private val ArabicTypography = SqueezeTypography.let { t ->
    t.copy(
        displayLarge = t.displayLarge.arabic(),
        displayMedium = t.displayMedium.arabic(),
        displaySmall = t.displaySmall.arabic(),
        headlineLarge = t.headlineLarge.arabic(),
        headlineMedium = t.headlineMedium.arabic(),
        headlineSmall = t.headlineSmall.arabic(),
        titleLarge = t.titleLarge.arabic(),
        titleMedium = t.titleMedium.arabic(),
        titleSmall = t.titleSmall.arabic(),
        bodyLarge = t.bodyLarge.arabic(),
        bodyMedium = t.bodyMedium.arabic(),
        bodySmall = t.bodySmall.arabic(),
        labelLarge = t.labelLarge.arabic(),
        labelMedium = t.labelMedium.arabic(),
        labelSmall = t.labelSmall.arabic(),
    )
}

/** Whether the app is drawing in Arabic, right to left. */
val LocalArabic = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * Dark and light are separately designed schemes, not one flipped.
 *
 * Material You dynamic colour is deliberately not used. The identity is two specific
 * colours; letting the wallpaper repaint them would mean the same screenshot looks like a
 * different product on every phone.
 */
@Composable
fun SqueezeTheme(
    // Matches the stored default, so a preview shows what a new user actually gets.
    themeMode: ThemeMode = ThemeMode.LIGHT,
    arabic: Boolean = com.squeeze.app.i18n.Translator.arabic,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    // The layout direction is set both ways, so English stays left to right on an Arabic phone.
    CompositionLocalProvider(
        LocalIsDarkTheme provides dark,
        LocalArabic provides arabic,
        androidx.compose.ui.platform.LocalLayoutDirection provides
            if (arabic) androidx.compose.ui.unit.LayoutDirection.Rtl else androidx.compose.ui.unit.LayoutDirection.Ltr,
    ) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = if (arabic) ArabicTypography else SqueezeTypography,
            content = content,
        )
    }
}
