package com.angel.savedrop.sandbox

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.angel.savedrop.ui.motion.motionPress
import com.angel.savedrop.ui.theme.backdropBlur
import com.angel.savedrop.ui.theme.backdropBlurSource
import com.angel.savedrop.ui.theme.LocalBackdropBlurState
import com.angel.savedrop.ui.theme.rememberAppBackdropBlurState
import java.text.DateFormat
import java.util.Date

internal fun friendlyDate(value: Long) = if (value <= 0) "Sin vencimiento" else DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(value))
internal fun label(plan: Plan) = plan.name.lowercase().replaceFirstChar(Char::uppercase)

@Composable internal fun PageHeading(eyebrow: String, title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(eyebrow.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable internal fun Panel(title: String? = null, glass: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val body: @Composable () -> Unit = {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
    if (glass) {
        // Local sibling capture avoids recursively sampling the enclosing scrolling page.
        val material = rememberAppBackdropBlurState()
        val accent = MaterialTheme.colorScheme.primaryContainer
        val neutral = MaterialTheme.colorScheme.surface
        val backing = remember(accent, neutral) { Brush.linearGradient(listOf(accent.copy(alpha=.5f), neutral, accent.copy(alpha=.2f))) }
        Box(Modifier.fillMaxWidth()) {
            Box(Modifier.matchParentSize().clip(shape).backdropBlurSource(material, enabled=true).background(backing))
            CompositionLocalProvider(LocalBackdropBlurState provides material) {
                Surface(Modifier.fillMaxWidth().backdropBlur(shape, liveContent=true, glassEnabled=true, continuousSurface=true), shape=shape, color=Color.Transparent) { body() }
            }
        }
    } else Surface(Modifier.fillMaxWidth(), shape=shape, color=MaterialTheme.colorScheme.surfaceVariant.copy(alpha=.42f), border=BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha=.65f))) { body() }
}
@Composable internal fun ActionRow(icon: ImageVector, title: String, subtitle: String = "", value: String = "", onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Row(Modifier.fillMaxWidth().motionPress(interaction, pressedScale = .985f).clickable(interactionSource = interaction, indication = ripple(), onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if(value.isNotBlank()) Text(value, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable internal fun StatusPill(text: String, positive: Boolean = true) {
    Surface(shape = CircleShape, color = (if(positive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error).copy(alpha=.12f)) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.labelSmall, color = if(positive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun ToolButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    TooltipBox(positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(), tooltip = { PlainTooltip { Text(description) } }, state = rememberTooltipState()) {
        IconButton(onClick) { Icon(icon, description) }
    }
}
