package app.steady.ui

import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import app.steady.R
import app.steady.data.Lang

/** The Arabic letters of the app: IBM Plex Sans Arabic (SIL Open Font License). */
val ArabicFont = FontFamily(Font(R.font.plex_regular, FontWeight.Normal), Font(R.font.plex_regular, FontWeight.Medium), Font(R.font.plex_semibold, FontWeight.SemiBold), Font(R.font.plex_semibold, FontWeight.Bold))

/** How a style looks in the language of the app: Arabic letters are joined (no gaps between them), never slanted, and need a little more height. */
fun TextStyle.local(): TextStyle = if (!Lang.ar) this else copy(
    fontFamily = ArabicFont, fontStyle = FontStyle.Normal, letterSpacing = 0.sp, textDirection = TextDirection.Content,
    lineHeight = if (lineHeight.isSp) lineHeight * 1.1f else lineHeight,
)

/** Straight quotation marks of the stories become the ones Arabic readers know. */
private val quotes = Regex("\"([^\"\n]+)\"")
fun local(s: String): String { val x = Lang.t(s); return if (Lang.ar && x.any { it == '"' || it == '“' }) quotes.replace(x, "«$1»").replace('“', '«').replace('”', '»') else x }

/** Every text of the app goes through here: this is where it becomes Arabic. */
@Composable
fun Text(
    text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified, fontSize: TextUnit = TextUnit.Unspecified, fontStyle: FontStyle? = null, fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null, letterSpacing: TextUnit = TextUnit.Unspecified, textDecoration: TextDecoration? = null, textAlign: TextAlign? = null, lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip, softWrap: Boolean = true, maxLines: Int = Int.MAX_VALUE, minLines: Int = 1, onTextLayout: ((TextLayoutResult) -> Unit)? = null, style: TextStyle = LocalTextStyle.current,
) {
    val ar = Lang.ar
    androidx.compose.material3.Text(
        text = if (ar) local(text) else if (app.steady.data.Hero.on) Lang.t(text) else text, modifier = modifier, color = color, fontSize = fontSize, fontStyle = if (ar) FontStyle.Normal else fontStyle, fontWeight = fontWeight,
        fontFamily = if (ar) ArabicFont else fontFamily, letterSpacing = if (ar) 0.sp else letterSpacing, textDecoration = textDecoration, textAlign = textAlign, lineHeight = if (ar && lineHeight.isSp) lineHeight * 1.1f else lineHeight,
        overflow = overflow, softWrap = softWrap, maxLines = maxLines, minLines = minLines, onTextLayout = onTextLayout, style = style.local(),
    )
}

@Composable
fun Text(
    text: AnnotatedString, modifier: Modifier = Modifier, color: Color = Color.Unspecified, fontSize: TextUnit = TextUnit.Unspecified, fontStyle: FontStyle? = null, fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null, letterSpacing: TextUnit = TextUnit.Unspecified, textDecoration: TextDecoration? = null, textAlign: TextAlign? = null, lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip, softWrap: Boolean = true, maxLines: Int = Int.MAX_VALUE, minLines: Int = 1, onTextLayout: (TextLayoutResult) -> Unit = {}, style: TextStyle = LocalTextStyle.current,
) {
    val ar = Lang.ar
    androidx.compose.material3.Text(
        text = text, modifier = modifier, color = color, fontSize = fontSize, fontStyle = if (ar) FontStyle.Normal else fontStyle, fontWeight = fontWeight,
        fontFamily = if (ar) ArabicFont else fontFamily, letterSpacing = if (ar) 0.sp else letterSpacing, textDecoration = textDecoration, textAlign = textAlign, lineHeight = if (ar && lineHeight.isSp) lineHeight * 1.1f else lineHeight,
        overflow = overflow, softWrap = softWrap, maxLines = maxLines, minLines = minLines, onTextLayout = onTextLayout, style = style.local(),
    )
}
