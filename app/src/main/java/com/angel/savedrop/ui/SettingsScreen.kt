package com.angel.savedrop.ui

import com.angel.savedrop.i18n.tr
import com.angel.savedrop.i18n.AppLanguages
import com.angel.savedrop.i18n.AppLanguage

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.angel.savedrop.R
import com.angel.savedrop.data.ThemeMode
import com.angel.savedrop.ui.motion.MotionPreference
import com.angel.savedrop.ui.theme.*
import com.angel.savedrop.ui.convx.backdrop.catalog.components.LiquidSlider as Slider
import com.angel.savedrop.ui.convx.backdrop.catalog.components.LiquidToggle
import kotlin.math.roundToInt

@Composable
internal fun SettingsScreen(themeMode: ThemeMode, onThemeModeChanged: (ThemeMode) -> Unit) {
    val context = LocalContext.current
    val persisted = LocalVisualSettings.current ?: VisualSettings()
    var settings by remember { mutableStateOf(persisted) }
    val latestSettings by rememberUpdatedState(settings)
    LaunchedEffect(persisted) { settings = persisted }
    DisposableEffect(context) {
        onDispose { setVisualSettings(context, latestSettings) }
    }
    fun update(next: VisualSettings, persist: Boolean = true) {
        settings = next.normalized()
        if (persist) setVisualSettings(context, settings)
    }
    val info = remember(context) { context.packageManager.getPackageInfo(context.packageName, 0) }

    CompositionLocalProvider(LocalVisualSettings provides settings, LocalBackdropBlurState provides null) {
        // One naturally scrolling surface. Safe drawing insets are consumed exactly once;
        // the separate bottom navigation keeps its existing placement and animation.
        Scaffold(containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing) { insets ->
            Box(Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets)) {
                LazyColumn(
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxSize().align(Alignment.TopCenter),
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 110.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    item(key = "heading") {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Icon(Icons.Rounded.Settings, null, Modifier.size(30.dp),
                                tint = MaterialTheme.colorScheme.onBackground)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(tr("Configuración"), style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold)
                                Text(tr("Apariencia, rendimiento y preferencias"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    item(key = "identity") {
                        SettingsCard {
                            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                                    Image(painterResource(R.drawable.logo_mark), null,
                                        Modifier.size(56.dp).padding(8.dp))
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("SaveDrop", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    Text(tr("Descargas simples"), style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("${tr("Versión")} ${info.versionName.orEmpty().substringBefore('-')}", style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                    item(key = "appearance") {
                        SettingsSection(Icons.Rounded.Palette, tr("Apariencia"), tr("Adapta la interfaz a tu estilo")) {
                            ChoiceSetting(Icons.Rounded.Language, tr("Idioma de la aplicación"),
                                AppLanguage.entries, AppLanguages.selection,
                                { if (it == AppLanguage.SYSTEM) tr("Automático (dispositivo)") else it.nativeName },
                                AppLanguages::select)
                            SettingsDivider()
                            ChoiceSetting(Icons.Rounded.Palette, tr("Tema"), ThemeMode.entries, themeMode,
                                { when (it) {
                                    ThemeMode.SYSTEM -> tr("Sistema")
                                    ThemeMode.LIGHT -> tr("Claro")
                                    ThemeMode.DARK -> tr("Oscuro")
                                } }, onThemeModeChanged)
                            SettingsDivider()
                            SettingHeading(Icons.Rounded.BlurOn, "Liquid Glass",
                                tr("Ajusta el material de cristal y la barra de navegación."))
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && settings.quality != LiquidGlassQuality.POWER_SAVER) {
                                SettingSlider(Icons.Rounded.BlurOn, tr("Desenfoque"), settings.blur,
                                    "${(settings.blur * 100).roundToInt()} %",
                                    { update(settings.copy(blur = it), false) },
                                    { setVisualSettings(context, settings) })
                                SettingsDivider()
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && settings.quality != LiquidGlassQuality.POWER_SAVER) {
                                SettingSlider(Icons.Rounded.Tune, tr("Refracción y lente"), settings.refraction,
                                    "${(settings.refraction * 100).roundToInt()} %",
                                    { update(settings.copy(refraction = it), false) },
                                    { setVisualSettings(context, settings) })
                                SettingsDivider()
                            }
                            SettingSlider(Icons.Rounded.Opacity, tr("Transparencia"),
                                (settings.transparency - 0.50f) / 0.46f,
                                "${(settings.transparency * 100).roundToInt()} %",
                                { update(settings.copy(transparency = 0.50f + it * 0.46f), false) },
                                { setVisualSettings(context, settings) }, displayScale = 46f, displayOffset = 50f)
                            SettingsDivider()
                            SettingSlider(Icons.Rounded.AutoAwesome, tr("Reflejos"), settings.reflections,
                                "${(settings.reflections * 100).roundToInt()} %",
                                { update(settings.copy(reflections = it), false) }, { setVisualSettings(context, settings) })
                            SettingsDivider()
                            SettingSlider(Icons.Rounded.LightMode, tr("Iluminación"), settings.illumination,
                                "${(settings.illumination * 100).roundToInt()} %",
                                { update(settings.copy(illumination = it), false) }, { setVisualSettings(context, settings) })
                            SettingsDivider()
                            SettingSlider(Icons.Rounded.Layers, tr("Sombras"), settings.shadows,
                                "${(settings.shadows * 100).roundToInt()} %",
                                { update(settings.copy(shadows = it), false) }, { setVisualSettings(context, settings) })
                        }
                    }
                    item(key = "performance") {
                        SettingsSection(Icons.Rounded.Speed, tr("Rendimiento y calidad"), tr("El equilibrio que mejor se adapta a tu dispositivo")) {
                            ChoiceSetting(Icons.Rounded.HighQuality, tr("Calidad del cristal"),
                                LiquidGlassQuality.entries, settings.quality,
                                { when (it) {
                                    LiquidGlassQuality.AUTO -> tr("Automático")
                                    LiquidGlassQuality.ULTRA -> "Ultra"
                                    LiquidGlassQuality.HIGH -> tr("Alta")
                                    LiquidGlassQuality.BALANCED -> tr("Media")
                                    LiquidGlassQuality.POWER_SAVER -> tr("Baja")
                                } }, { update(settings.copy(quality = it)) })
                            Text(tr("El modo automático se adapta al rendimiento, la batería y la temperatura."),
                                Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            val effective = LocalGlassQuality.current
                            val effectiveLabel = when (effective) {
                                LiquidGlassQuality.POWER_SAVER -> tr("Baja")
                                LiquidGlassQuality.BALANCED -> tr("Media")
                                LiquidGlassQuality.HIGH -> tr("Alta")
                                LiquidGlassQuality.ULTRA -> "Ultra"
                                LiquidGlassQuality.AUTO -> tr("Automático")
                            }
                            InformationRow(Icons.Rounded.Speed, tr("Calidad activa"), effectiveLabel)
                            SettingsDivider()
                            SettingsSwitch(Icons.Rounded.AutoAwesome, tr("Reducir efectos visuales"),
                                tr("Disminuye la refracción y el desenfoque sin desactivar el cristal."),
                                settings.reduceEffects, { update(settings.copy(reduceEffects = it)) })
                            SettingsDivider()
                            ChoiceSetting(Icons.Rounded.Animation, tr("Animaciones"),
                                MotionPreference.entries, settings.motionPreference,
                                { when (it) {
                                    MotionPreference.FULL -> tr("Completas")
                                    MotionPreference.REDUCED -> tr("Reducidas")
                                    MotionPreference.OFF -> tr("Sin movimiento")
                                } }, { update(settings.copy(motionPreference = it)) })
                            SettingsDivider()
                            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(Icons.Rounded.Info, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(compatibilityText(settings.copy(quality = LocalGlassQuality.current)), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    item(key = "about") {
                        SettingsSection(Icons.Rounded.Info, tr("Acerca de SaveDrop"), tr("Información de la aplicación")) {
                            InformationRow(Icons.Rounded.Apps, tr("Aplicación"), "SaveDrop")
                            SettingsDivider()
                            InformationRow(Icons.Rounded.Info, tr("Versión"), "4")
                            SettingsDivider()
                            InformationRow(Icons.Rounded.Code, tr("Versión técnica"), info.versionName ?: "4")
                            SettingsDivider()
                            InformationRow(Icons.Rounded.Tag, tr("Build"), info.longVersionCode.toString())
                            Text(tr("Descargas simples con reproducción integrada, animaciones físicas y Liquid Glass adaptable."),
                                Modifier.padding(top = 14.dp), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    item(key = "version") {
                        Text("SaveDrop · ${info.versionName ?: "4"}",
                            Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            style = MaterialTheme.typography.labelMedium,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

@Composable
private fun SettingsSection(icon: ImageVector, title: String, description: String,
    content: @Composable ColumnScope.() -> Unit) {
    SettingsCard {
        Row(Modifier.padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(42.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(23.dp), tint = MaterialTheme.colorScheme.primary)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        content()
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(Modifier.padding(start = 36.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
}

@Composable
private fun SettingHeading(icon: ImageVector, title: String, description: String) {
    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Values remain right aligned when space permits; large text wraps below the label. */
@Composable
private fun ValueRow(icon: ImageVector, title: String, value: String, actionable: Boolean,
    modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth().heightIn(min = 64.dp)) {
        val stacked = maxWidth < 260.dp || LocalDensity.current.fontScale > 1.25f
        Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (stacked) Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
            if (!stacked) Text(value, Modifier.widthIn(max = 112.dp),
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                color = if (actionable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            if (actionable) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun <T> ChoiceSetting(icon: ImageVector, title: String, choices: List<T>, selected: T,
    label: (T) -> String, onSelected: (T) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    ValueRow(icon, title, label(selected), true, Modifier.clickable(role = Role.Button) { open = true })
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = { Text(title) },
            text = {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).selectableGroup()) {
                    choices.forEach { choice ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            .selectable(choice == selected, role = Role.RadioButton,
                                onClick = { onSelected(choice); open = false })
                            .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            RadioButton(selected = choice == selected, onClick = null)
                            Text(label(choice), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text(tr("Cerrar")) } },
        )
    }
}

@Composable
private fun SettingSlider(icon: ImageVector, title: String, value: Float, displayValue: String,
    onValueChange: (Float) -> Unit, onValueChangeFinished: () -> Unit,
    displayScale: Float = 100f, displayOffset: Float = 0f) {
    var draft by remember(value) { mutableFloatStateOf(value) }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        ValueRow(icon, title, if (draft == value) displayValue else "${(displayOffset + draft * displayScale).roundToInt()} %", false)
        Slider(value = draft.coerceIn(0f, 1f), onValueChange = { draft = it },
            onValueChangeFinished = { onValueChange(draft); onValueChangeFinished() },
            colors = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .semantics { contentDescription = title })
    }
}

@Composable
private fun SettingsSwitch(icon: ImageVector, title: String, description: String,
    checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 80.dp)
        .toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange).padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LiquidToggle(selected = checked, onSelect = onCheckedChange,
            modifier = Modifier.semantics { contentDescription = title })
    }
}

@Composable
private fun InformationRow(icon: ImageVector, label: String, value: String) = ValueRow(icon, label, value, false)

private fun compatibilityText(settings: VisualSettings): String = when {
    settings.quality == LiquidGlassQuality.POWER_SAVER ->
        tr("Modo compatible: transparencia y borde, sin captura GPU continua.")
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
        tr("Motor completo activo: shader AGSL con refracción, lente y dispersión.")
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
        tr("Modo compatible: captura GPU, frost y borde. La refracción AGSL requiere Android 13.")
    else ->
        tr("Este dispositivo utiliza el acabado visual compatible sin shader en tiempo real.")
}
