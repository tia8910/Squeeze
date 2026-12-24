package com.squeeze.app.ui.i18n

import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import com.squeeze.app.i18n.Translator
import com.squeeze.app.ui.theme.ArabicFont
import com.squeeze.app.ui.theme.LocalArabic

/**
 * The app's Text: Material's, with the words in the app's language.
 *
 * Every screen imports this instead of `androidx.compose.material3.Text`, with the same
 * parameters, so the whole app is translated at the one place text is drawn. In Arabic it also
 * drops letter spacing and fixed line heights tuned for Latin letters, which pull joined Arabic
 * letters apart and clip its marks, and draws in Readex Pro.
 */
@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    style: TextStyle = LocalTextStyle.current,
) {
    val arabic = LocalArabic.current
    if (!arabic) {
        androidx.compose.material3.Text(
            text = text,
            modifier = modifier,
            color = color,
            fontSize = fontSize,
            fontStyle = fontStyle,
            fontWeight = fontWeight,
            fontFamily = fontFamily,
            letterSpacing = letterSpacing,
            textDecoration = textDecoration,
            textAlign = textAlign,
            lineHeight = lineHeight,
            overflow = overflow,
            softWrap = softWrap,
            maxLines = maxLines,
            minLines = minLines,
            onTextLayout = onTextLayout,
            style = style,
        )
        return
    }
    val shown = remember(text) { Translator.tr(text) }
    // Read from the right even inside a row kept left to right, such as a chart or a dial: "3
    // مجموعات" starts with its number either way. Numbers alone keep the direction around them.
    val direction = if (shown.any { it in '\u0621'..'\u064A' }) androidx.compose.ui.text.style.TextDirection.Rtl else style.textDirection
    androidx.compose.material3.Text(
        text = shown,
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontStyle = fontStyle,
        fontWeight = fontWeight,
        fontFamily = ArabicFont,
        letterSpacing = TextUnit.Unspecified,
        textDecoration = textDecoration,
        textAlign = textAlign,
        lineHeight = TextUnit.Unspecified,
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
        minLines = minLines,
        onTextLayout = onTextLayout,
        style = style.copy(textDirection = direction, fontFamily = ArabicFont, letterSpacing = TextUnit.Unspecified, lineHeight = TextUnit.Unspecified),
    )
}

/**
 * For a number with its unit inside a part kept left to right, such as a dial or a chart: in Arabic
 * the number comes first from the right and the unit after it, "150 غ".
 */
@Composable
fun NumberAndUnit(content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalLayoutDirection provides
            if (LocalArabic.current) androidx.compose.ui.unit.LayoutDirection.Rtl else androidx.compose.ui.unit.LayoutDirection.Ltr,
        content = content,
    )
}

/** [text] in the app's language, for strings handed to something other than [Text]. */
@Composable
fun tr(text: String): String {
    val arabic = LocalArabic.current
    return remember(text, arabic) { if (arabic) Translator.tr(text) else text }
}
