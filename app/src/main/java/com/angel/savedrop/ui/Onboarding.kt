package com.angel.savedrop.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.angel.savedrop.i18n.tr
import com.angel.savedrop.ui.motion.*

private data class WelcomeStep(val title: String, val body: String, val icon: ImageVector,
    val supportingIcon: ImageVector)

private val welcomeSteps = listOf(
    WelcomeStep("Tus videos, a mano", "Guarda videos de TikTok, X y YouTube con un enlace. Simple, directo y sin complicaciones.", Icons.Rounded.Download, Icons.Rounded.Movie),
    WelcomeStep("Comparte o pega", "Envía un enlace a SaveDrop desde Compartir o pégalo en Inicio. Nosotros lo analizamos.", Icons.Rounded.Share, Icons.Rounded.Link),
    WelcomeStep("Descarga y vuelve a verlo", "Elige descargar. Sigue el progreso y encuentra tus archivos en Historial, incluso después de cerrar la app.", Icons.Rounded.History, Icons.Rounded.PlayArrow),
    WelcomeStep("Simple. Local. A tu manera.", "Tu historial se queda en tu dispositivo. Ajusta idioma, apariencia y movimiento en Configuración. Guarda solo contenido propio o autorizado.", Icons.Rounded.Shield, Icons.Rounded.Settings),
)

/** Completion survives process death. Incoming analysis bypasses the tour without losing work. */
@Composable
internal fun OnboardingHost(bypass: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current.applicationContext
    val prefs = remember(context) { context.getSharedPreferences("welcome", Context.MODE_PRIVATE) }
    var completed by remember { mutableStateOf(prefs.getBoolean("completed", false)) }
    var bypassed by rememberSaveable { mutableStateOf(bypass) }
    LaunchedEffect(bypass) { if (bypass) bypassed = true }
    val show = !completed && !bypassed && !bypass
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (!show) content()
        MotionVisibility(
            visible = show,
            style = MotionVisibilityStyle(
                enterSpec = motionTween(160), exitSpec = motionTween(180),
                enterScale = 1f, exitScale = 1f,
            ),
        ) {
            WelcomeScreen(enabled = show, onFinish = {
                if (!completed) {
                    prefs.edit().putBoolean("completed", true).apply()
                    completed = true
                }
            })
        }
    }
}

@Composable
private fun WelcomeScreen(enabled: Boolean, onFinish: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = enabled && page > 0) { page-- }
    val nextInteraction = remember { MutableInteractionSource() }
    val skipInteraction = remember { MutableInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().background(scheme.background).safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text("SaveDrop", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                color = scheme.onBackground)
            TextButton(onClick = onFinish, enabled = enabled, interactionSource = skipInteraction,
                modifier = Modifier.motionPress(skipInteraction)) { Text(tr("Saltar introducción")) }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            MotionAnimatedContent(page, style = MotionContentStyle(
                spec = motionTween(180), enterScale = 0.99f,
            )) { index ->
                val step = welcomeSteps[index]
                val entry = rememberMotionFloatAsState(1f, motionTween(220), initialValue = 0f)
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
                        Surface(Modifier.size(160.dp).graphicsLayer {
                            val p = entry.value
                            scaleX = 0.95f + p * 0.05f; scaleY = scaleX
                        }, shape = RoundedCornerShape(40.dp), color = scheme.primaryContainer) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(step.icon, null, Modifier.size(72.dp), tint = scheme.onPrimaryContainer)
                            }
                        }
                        Surface(Modifier.align(Alignment.BottomEnd).size(64.dp).graphicsLayer {
                            alpha = entry.value
                            translationY = (1f - entry.value) * 16.dp.toPx()
                        }, shape = RoundedCornerShape(20.dp), color = scheme.secondaryContainer) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(step.supportingIcon, null, Modifier.size(30.dp), tint = scheme.onSecondaryContainer)
                            }
                        }
                    }
                    Text(tr(step.title), Modifier.semantics { heading() }, textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                        color = scheme.onBackground)
                    Text(tr(step.body), Modifier.graphicsLayer {
                        alpha = ((entry.value - 0.15f) / 0.85f).coerceIn(0f, 1f)
                    }, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge,
                        color = scheme.onSurfaceVariant)
                }
            }
        }
        Text(tr("Paso %1\$s de %2\$s", page + 1, welcomeSteps.size),
            style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            welcomeSteps.indices.forEach { index ->
                val emphasis = rememberMotionFloatAsState(if (index == page) 1f else 0f, motionTween(130))
                Box(Modifier.size(8.dp).graphicsLayer {
                    alpha = 0.3f + emphasis.value * 0.7f
                    scaleX = 1f + emphasis.value * 0.2f; scaleY = scaleX
                }.background(scheme.primary, CircleShape))
            }
        }
        Button(onClick = { if (page == welcomeSteps.lastIndex) onFinish() else page++ },
            enabled = enabled, interactionSource = nextInteraction,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).motionPress(nextInteraction),
            shape = RoundedCornerShape(18.dp)) {
            Text(tr(if (page == welcomeSteps.lastIndex) "Empezar a usar SaveDrop" else "Continuar"))
        }
    }
}
