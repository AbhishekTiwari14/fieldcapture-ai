package com.conzo.fieldcapture.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val light = lightColorScheme(
    primary = Color(0xFF005A53), onPrimary = Color.White,
    primaryContainer = Color(0xFFD9F1EB), onPrimaryContainer = Color(0xFF06463D),
    secondary = Color(0xFF425D56), secondaryContainer = Color(0xFFE0EBE7),
    onSecondaryContainer = Color(0xFF24423B),
    tertiary = Color(0xFF6E4904), tertiaryContainer = Color(0xFFFFEAC0),
    onTertiaryContainer = Color(0xFF523500),
    background = Color(0xFFF3F6F5), onBackground = Color(0xFF142421),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF142421),
    surfaceVariant = Color(0xFFE6ECE9), onSurfaceVariant = Color(0xFF425650),
    outline = Color(0xFF657C74), outlineVariant = Color(0xFFD0DCD7),
    error = Color(0xFF9B2929), errorContainer = Color(0xFFFFE2DE),
    onErrorContainer = Color(0xFF741916),
)

private val dark = darkColorScheme(
    primary = Color(0xFF8DD8C8), onPrimary = Color(0xFF003731),
    primaryContainer = Color(0xFF164D43), onPrimaryContainer = Color(0xFFC1F1E5),
    secondary = Color(0xFFB2CDC4), secondaryContainer = Color(0xFF263C36),
    onSecondaryContainer = Color(0xFFD4E9E2),
    tertiary = Color(0xFFF1C56E), tertiaryContainer = Color(0xFF503400),
    onTertiaryContainer = Color(0xFFFFE2A3),
    background = Color(0xFF111A17), onBackground = Color(0xFFE5EFEA),
    surface = Color(0xFF192521), onSurface = Color(0xFFE5EFEA),
    surfaceVariant = Color(0xFF283832), onSurfaceVariant = Color(0xFFC1D3CB),
    outline = Color(0xFF9FBAAF), outlineVariant = Color(0xFF425951),
    error = Color(0xFFFFB4AB), errorContainer = Color(0xFF5B2020),
    onErrorContainer = Color(0xFFFFDAD4),
)

private val type = Typography().let {
    it.copy(
        headlineSmall = it.headlineSmall.copy(fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
        titleLarge = it.titleLarge.copy(fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = it.titleMedium.copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold),
        bodyMedium = it.bodyMedium.copy(fontSize = 14.sp, lineHeight = 19.sp),
        bodySmall = it.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
    )
}

@Composable
internal fun FieldTheme(content: @Composable () -> Unit) {
    MaterialTheme(if (isSystemInDarkTheme()) dark else light, typography = type,
        shapes = Shapes(medium = RoundedCornerShape(12.dp), large = RoundedCornerShape(16.dp)),
        content = content)
}

internal enum class Tone { NEUTRAL, ACTIVE, WARNING, ERROR }

@Composable
internal fun StatusTag(label: String, tone: Tone = Tone.NEUTRAL) {
    val colors = MaterialTheme.colorScheme
    val (background, foreground) = when (tone) {
        Tone.NEUTRAL -> colors.surfaceVariant to colors.onSurfaceVariant
        Tone.ACTIVE -> colors.primaryContainer to colors.onPrimaryContainer
        Tone.WARNING -> colors.tertiaryContainer to colors.onTertiaryContainer
        Tone.ERROR -> colors.errorContainer to colors.onErrorContainer
    }
    Surface(shape = CircleShape, color = background, contentColor = foreground) {
        Row(Modifier.padding(horizontal = 9.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(6.dp).background(foreground, CircleShape))
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
internal fun Disclosure(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    subtitle: String? = null,
    content: @Composable () -> Unit,
) {
    Surface(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface) {
        Column {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
                    .clickable(role = Role.Button, onClick = onToggle)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(if (expanded) "−" else "+", color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleLarge, modifier = Modifier.clearAndSetSemantics {})
            }
            if (expanded) Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
        }
    }
}

@Composable
internal fun Disclosure(title: String, subtitle: String? = null, content: @Composable () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Disclosure(title, expanded, { expanded = !expanded }, subtitle, content)
}
