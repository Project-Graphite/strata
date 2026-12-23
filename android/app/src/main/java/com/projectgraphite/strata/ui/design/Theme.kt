package com.projectgraphite.strata.ui.design

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

object Tone {
    val paper = Color(0xFF0C0C0E)
    val surface = Color(0xFF131316)
    val raised = Color(0xFF1B1B20)
    val line = Color(0xFF26262C)
    val lineSoft = Color(0xFF1C1C21)
    val ink = Color(0xFFE8E8EA)
    val soft = Color(0xFFB9B9C0)
    val muted = Color(0xFF8B8B95)
    val faint = Color(0xFF6A6A74)
    val danger = Color(0xFFF2A09A)
    val live = Color(0xFF46B97A)
    val warn = Color(0xFFD7A54A)

    private val named = mapOf(
        "gray" to Color(0xFF8B8B95),
        "red" to Color(0xFFE5847C),
        "orange" to Color(0xFFE09A5B),
        "yellow" to Color(0xFFD7B24A),
        "green" to Color(0xFF5DBB84),
        "teal" to Color(0xFF4FB3AE),
        "blue" to Color(0xFF6C9FEA),
        "purple" to Color(0xFFA98BE8),
        "pink" to Color(0xFFDD86B4),
        "brown" to Color(0xFFB08968),
    )

    fun of(name: String?): Color = named[name] ?: muted

    fun kind(kind: String): Color = of(
        when (kind) {
            "event" -> "blue"
            "task" -> "yellow"
            "renewal" -> "green"
            "birthday" -> "pink"
            "payment" -> "orange"
            else -> "gray"
        },
    )
}

object Type {
    private val base = TextStyle(
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        color = Tone.ink,
    )
    val display = base.copy(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.025).em, fontFeatureSettings = "tnum")
    val title = base.copy(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.02).em)
    val heading = base.copy(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.01).em)
    val body = base.copy(fontSize = 16.sp, lineHeight = 22.sp)
    val strong = body.copy(fontWeight = FontWeight.Medium)
    val small = base.copy(fontSize = 13.5.sp, lineHeight = 18.sp, color = Tone.muted)
    val label = base.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = Tone.muted)
    val tiny = base.copy(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, color = Tone.muted)
    val number = body.copy(fontFeatureSettings = "tnum")
}

object Corner {
    val small = RoundedCornerShape(8.dp)
    val field = RoundedCornerShape(12.dp)
    val card = RoundedCornerShape(18.dp)
    val sheet = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    val pill = CircleShape
}

val Settle = CubicBezierEasing(.2f, .8f, .2f, 1f)

val LocalReducedMotion = staticCompositionLocalOf { false }

@Composable
fun StrataTheme(content: @Composable () -> Unit) {
    val resolver = LocalContext.current.contentResolver
    val still = remember { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Tone.ink,
            onPrimary = Tone.paper,
            secondaryContainer = Tone.line,
            onSecondaryContainer = Tone.ink,
            background = Tone.paper,
            onBackground = Tone.ink,
            surface = Tone.surface,
            onSurface = Tone.ink,
            surfaceVariant = Tone.raised,
            onSurfaceVariant = Tone.muted,
            surfaceContainerLow = Tone.surface,
            surfaceContainer = Tone.surface,
            surfaceContainerHigh = Tone.raised,
            surfaceContainerHighest = Tone.raised,
            outline = Tone.line,
            outlineVariant = Tone.lineSoft,
            error = Tone.danger,
            onError = Tone.paper,
        ),
    ) {
        CompositionLocalProvider(
            LocalContentColor provides Tone.ink,
            LocalTextStyle provides Type.body,
            LocalReducedMotion provides still,
            LocalIndication provides ripple(color = Tone.ink),
            LocalTextSelectionColors provides TextSelectionColors(handleColor = Tone.ink, backgroundColor = Tone.ink.copy(alpha = .22f)),
            content = content,
        )
    }
}
