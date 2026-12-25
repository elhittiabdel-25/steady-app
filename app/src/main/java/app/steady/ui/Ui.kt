package app.steady.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

object Pal {
    val ink = Color(0xFF0F1419)
    val panel = Color(0xFF1A2129)
    val line = Color(0xFF2E3A47)
    val track = Color(0xFF2A333D)
    val amber = Color(0xFFF2A541)
    val amberSoft = Color(0xFFF7C27E)
    val amberDim = Color(0x33F2A541)
    val teal = Color(0xFF8FD3C7)
    val tealPanel = Color(0xFF16242B)
    val tealLine = Color(0xFF2B4A52)
    val text = Color(0xFFEEF1F4)
    val text2 = Color(0xFFC8D1DA)
    val quiet = Color(0xFF9AA6B2)
    val onAmber = Color(0xFF1A1206)
}

val Heading = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, color = Pal.text)
val Body = TextStyle(fontSize = 15.sp, lineHeight = 23.sp, color = Pal.text2)

@Composable
fun SteadyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Pal.amber, onPrimary = Pal.onAmber, background = Pal.ink, surface = Pal.panel,
            onSurface = Pal.text, onBackground = Pal.text, secondary = Pal.teal,
        ),
        content = content,
    )
}

@Composable
fun Eyebrow(text: String, color: Color = Pal.quiet, modifier: Modifier = Modifier) {
    Text(text.uppercase(), color = color, fontSize = 12.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Medium, modifier = modifier)
}

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    color: Color = Pal.panel,
    border: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    var m = modifier.fillMaxWidth().clip(shape).background(color)
    if (border != null) m = m.border(BorderStroke(1.dp, border), shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.clip(shape)
            .background(if (selected) Pal.amberDim else Pal.panel)
            .border(1.dp, if (selected) Pal.amber else Pal.line, shape)
            .clickable(onClick = onClick)
            .heightIn(min = 40.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (selected) Pal.amberSoft else Pal.text2, fontSize = 14.sp)
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, color: Color = Pal.amber, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp)).background(color).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Pal.onAmber, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 16.dp)) }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp)).background(Pal.panel).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Pal.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 16.dp)) }
}

/** A 0-10 rating with its label and current value. */
@Composable
fun Rating(label: String, value: Int, onChange: (Int) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Pal.quiet, fontSize = 13.sp)
            Text("$value / 10", color = Pal.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = 0f..10f,
            steps = 9,
            colors = SliderDefaults.colors(
                thumbColor = Pal.amber, activeTrackColor = Pal.amber, inactiveTrackColor = Pal.track,
                activeTickColor = Pal.onAmber, inactiveTickColor = Pal.line,
            ),
        )
    }
}

@Composable
fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Pal.text, unfocusedTextColor = Pal.text, focusedBorderColor = Pal.amber,
    unfocusedBorderColor = Pal.line, cursorColor = Pal.amber, focusedContainerColor = Pal.panel,
    unfocusedContainerColor = Pal.panel, focusedPlaceholderColor = Pal.quiet, unfocusedPlaceholderColor = Pal.quiet,
)

/** A thin progress bar. */
@Composable
fun Bar(fraction: Float, modifier: Modifier = Modifier, color: Color = Pal.amber) {
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Pal.track)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0.02f, 1f)).clip(RoundedCornerShape(4.dp)).background(color).padding(vertical = 4.dp))
    }
}

fun evColor(ev: String): Color = when (ev) {
    "Strong" -> Pal.teal
    "Moderate" -> Pal.amberSoft
    else -> Pal.quiet
}
