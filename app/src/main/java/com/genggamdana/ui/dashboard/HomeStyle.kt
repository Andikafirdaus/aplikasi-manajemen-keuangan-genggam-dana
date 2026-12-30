package com.genggamdana.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.genggamdana.data.onboarding.rupiah
import com.genggamdana.ui.theme.DarkBackground
import java.math.BigInteger
import java.text.NumberFormat
import java.util.Locale

internal val homeNavy = Color(0xFF14273E)
private val secondaryNavy = Color(0xFF254161)
internal val homeLocale: Locale = Locale.forLanguageTag("id-ID")
private const val hiddenAmount = "••••••"

internal data class HomeColors(val background: Color, val surface: Color, val text: Color, val secondary: Color,
    val border: Color, val action: Color, val income: Color, val incomeBackground: Color, val expense: Color,
    val expenseBackground: Color, val transferBackground: Color, val track: Color)

@Composable
internal fun homeColors(): HomeColors {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.background == DarkBackground) HomeColors(scheme.background, scheme.surface, scheme.onSurface,
        scheme.onSurfaceVariant, scheme.outlineVariant, scheme.primary, scheme.tertiary, scheme.tertiaryContainer,
        scheme.error, scheme.errorContainer, scheme.secondaryContainer, scheme.surfaceVariant)
    else HomeColors(Color(0xFFF3F5FA), Color.White, homeNavy, Color(0xFF637383), Color(0xFFE1E6ED), secondaryNavy,
        Color(0xFF23865D), Color(0xFFE1F3E9), Color(0xFFC74A54), Color(0xFFFCE8E8), Color(0xFFE6EDF8), Color(0xFFE6EDF8))
}

internal enum class HomeWeight(val font: FontWeight) {
    Normal(FontWeight.Normal), Medium(FontWeight.Medium), Emphasis(FontWeight.SemiBold)
}

@Composable
internal fun homeStyle(size: Int, line: Int, weight: HomeWeight = HomeWeight.Normal) =
    MaterialTheme.typography.bodyMedium.copy(fontSize = size.sp, lineHeight = line.sp, fontWeight = weight.font)

internal fun homeAmount(amount: Long, visible: Boolean) = if (visible) rupiah(amount) else hiddenAmount
internal fun homeAmount(amount: BigInteger, visible: Boolean) =
    if (visible) "Rp " + NumberFormat.getIntegerInstance(homeLocale).format(amount) else hiddenAmount

@Composable
internal fun HomeCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val colors = homeColors()
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = colors.surface,
        contentColor = colors.text, border = BorderStroke(1.dp, colors.border)) { Column { content() } }
}

@Composable
internal fun HomeDivider() = HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = homeColors().border)

@Composable
internal fun HomeSection(title: String, action: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(if (action == null) 10.dp else 0.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f).semantics { heading() }, style = homeStyle(18, 24, HomeWeight.Emphasis), color = homeColors().text)
            action?.invoke()
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

@Composable
internal fun HomeAction(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    TextButton(onClick, modifier, enabled = enabled, colors = ButtonDefaults.textButtonColors(contentColor = homeColors().action),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
        Text(label, style = homeStyle(13, 18, HomeWeight.Medium))
    }
}

/** Reserves extra horizontal room for financial values on narrow screens and with large text. */
@Composable
internal fun compactHomeLayout(width: androidx.compose.ui.unit.Dp): Boolean =
    width < 310.dp || LocalDensity.current.fontScale >= 1.25f
