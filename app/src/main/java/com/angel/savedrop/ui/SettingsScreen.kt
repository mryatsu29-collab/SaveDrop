package com.angel.savedrop.ui

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.angel.savedrop.R
import com.angel.savedrop.data.ThemeMode
import com.angel.savedrop.i18n.AppLanguage
import com.angel.savedrop.i18n.AppLanguages
import com.angel.savedrop.i18n.tr
import com.angel.savedrop.ui.convx.backdrop.backdrops.LayerBackdrop
import com.angel.savedrop.ui.convx.backdrop.backdrops.layerBackdrop
import com.angel.savedrop.ui.convx.backdrop.catalog.components.LiquidSlider as Slider
import com.angel.savedrop.ui.convx.backdrop.catalog.components.LiquidToggle
import com.angel.savedrop.ui.motion.MotionPreference
import com.angel.savedrop.ui.theme.LiquidGlassQuality
import com.angel.savedrop.ui.theme.LocalBackdropBlurState
import com.angel.savedrop.ui.theme.LocalGlassQuality
import com.angel.savedrop.ui.theme.LocalVisualSettings
import com.angel.savedrop.ui.theme.VisualSettings
import com.angel.savedrop.ui.theme.backdropBlur
import com.angel.savedrop.ui.theme.rememberAppBackdropBlurState
import com.angel.savedrop.ui.theme.backdropBlurSource
import com.angel.savedrop.ui.theme.setVisualSettings
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import kotlin.math.roundToInt

@Composable
internal fun SettingsScreen(
    themeMode: ThemeMode,
    onThemeModeChanged: (ThemeMode) -> Unit,
    viewModel: SaveDropViewModel? = null,
    onGlassPreview: (VisualSettings?) -> Unit = {},
) {
    val context = LocalContext.current
    val persisted = LocalVisualSettings.current ?: VisualSettings()
    var settings by remember { mutableStateOf(persisted) }
    val latestSettings by rememberUpdatedState(settings)
    val publishPreview by rememberUpdatedState(onGlassPreview)
    LaunchedEffect(persisted) { settings = persisted }
    DisposableEffect(context) {
        onDispose {
            setVisualSettings(context, latestSettings)
            publishPreview(null)
        }
    }
    fun update(next: VisualSettings, persist: Boolean = true) {
        settings = next.normalized()
        publishPreview(settings)
        if (persist) setVisualSettings(context, settings)
    }

    val info = remember(context) { context.packageManager.getPackageInfo(context.packageName, 0) }
    val technicalVersion = remember(info) { info.versionName.orEmpty().ifBlank { "5.1.0" } }
    val cleanVersion = remember(technicalVersion) { technicalVersion.substringBefore('-').ifBlank { "5.1.0" } }
    val previewBackdrop = rememberAppBackdropBlurState()
    val chromeBackdrop = LocalChromeBackdrop.current
    val chromeInMotion = LocalChromeInMotion.current
    val listState = rememberLazyListState()
    val captureModifier = if (chromeBackdrop != null) {
        Modifier.backdropBlurSource(chromeBackdrop, enabled = true) {
            listState.isScrollInProgress || chromeInMotion()
        }
    } else {
        Modifier
    }

    val ytVersion by (viewModel?.ytDlpVersion?.collectAsStateWithLifecycle() ?: remember { mutableStateOf<String?>(null) })
    val updatingYt by (viewModel?.updatingYouTubeEngine?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(false) })
    LaunchedEffect(viewModel) { viewModel?.loadYouTubeVersionIfNeeded() }

    CompositionLocalProvider(
        LocalVisualSettings provides settings,
        LocalBackdropBlurState provides previewBackdrop,
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
        ) { insets ->
            Box(
                Modifier.fillMaxSize()
                    .then(captureModifier)
                    .background(MaterialTheme.colorScheme.background)
                    .padding(insets)
                    .consumeWindowInsets(insets),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxSize().align(Alignment.TopCenter),
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    item(key = "heading") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Settings,
                                contentDescription = null,
                                modifier = Modifier.size(30.dp),
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    tr("Configuración"),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    tr("Apariencia, rendimiento y preferencias"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    item(key = "identity") {
                        SettingsCard {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 64.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                ) {
                                    Image(
                                        painterResource(R.drawable.logo_mark),
                                        contentDescription = null,
                                        modifier = Modifier.size(56.dp).padding(8.dp),
                                    )
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("SaveDrop", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    Text(
                                        tr("Descargas simples"),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        "${tr("Versión")} $cleanVersion",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }

                    item(key = "appearance") {
                        SettingsSection(Icons.Rounded.Palette, tr("Apariencia"), tr("Adapta la interfaz a tu estilo")) {
                            ChoiceSetting(
                                Icons.Rounded.Language,
                                tr("Idioma de la aplicación"),
                                AppLanguage.entries,
                                AppLanguages.selection,
                                { if (it == AppLanguage.SYSTEM) tr("Automático (dispositivo)") else it.nativeName },
                                AppLanguages::select,
                            )
                            SettingsDivider()
                            ChoiceSetting(
                                Icons.Rounded.Palette,
                                tr("Tema"),
                                ThemeMode.entries,
                                themeMode,
                                {
                                    when (it) {
                                        ThemeMode.SYSTEM -> tr("Sistema")
                                        ThemeMode.LIGHT -> tr("Claro")
                                        ThemeMode.DARK -> tr("Oscuro")
                                    }
                                },
                                onThemeModeChanged,
                            )
                            SettingsDivider()
                            SettingHeading(
                                Icons.Rounded.BlurOn,
                                "Liquid Glass",
                                tr("Ajusta el material de cristal y la barra de navegación."),
                            )
                            LiquidGlassPreviewCard(previewBackdrop)
                            Spacer(Modifier.height(12.dp))
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && settings.quality != LiquidGlassQuality.POWER_SAVER) {
                                SettingSlider(
                                    Icons.Rounded.BlurOn,
                                    tr("Desenfoque"),
                                    settings.blur,
                                    "${(settings.blur * 100).roundToInt()} %",
                                    { update(settings.copy(blur = it), persist = false) },
                                    { setVisualSettings(context, settings) },
                                )
                                SettingsDivider()
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && settings.quality != LiquidGlassQuality.POWER_SAVER) {
                                SettingSlider(
                                    Icons.Rounded.Tune,
                                    tr("Refracción y lente"),
                                    settings.refraction,
                                    "${(settings.refraction * 100).roundToInt()} %",
                                    { update(settings.copy(refraction = it), persist = false) },
                                    { setVisualSettings(context, settings) },
                                )
                                SettingsDivider()
                            }
                            SettingSlider(
                                Icons.Rounded.Opacity,
                                tr("Transparencia"),
                                (settings.transparency - 0.50f) / 0.46f,
                                "${(settings.transparency * 100).roundToInt()} %",
                                { update(settings.copy(transparency = 0.50f + it * 0.46f), persist = false) },
                                { setVisualSettings(context, settings) },
                                displayScale = 46f,
                                displayOffset = 50f,
                            )
                            SettingsDivider()
                            SettingSlider(
                                Icons.Rounded.AutoAwesome,
                                tr("Reflejos"),
                                settings.reflections,
                                "${(settings.reflections * 100).roundToInt()} %",
                                { update(settings.copy(reflections = it), persist = false) },
                                { setVisualSettings(context, settings) },
                            )
                            SettingsDivider()
                            SettingSlider(
                                Icons.Rounded.LightMode,
                                tr("Iluminación"),
                                settings.illumination,
                                "${(settings.illumination * 100).roundToInt()} %",
                                { update(settings.copy(illumination = it), persist = false) },
                                { setVisualSettings(context, settings) },
                            )
                            SettingsDivider()
                            SettingSlider(
                                Icons.Rounded.Layers,
                                tr("Sombras"),
                                settings.shadows,
                                "${(settings.shadows * 100).roundToInt()} %",
                                { update(settings.copy(shadows = it), persist = false) },
                                { setVisualSettings(context, settings) },
                            )
                        }
                    }

                    item(key = "performance") {
                        SettingsSection(
                            Icons.Rounded.Speed,
                            tr("Rendimiento y calidad"),
                            tr("El equilibrio que mejor se adapta a tu dispositivo"),
                        ) {
                            ChoiceSetting(
                                Icons.Rounded.HighQuality,
                                tr("Calidad del cristal"),
                                LiquidGlassQuality.entries,
                                settings.quality,
                                {
                                    when (it) {
                                        LiquidGlassQuality.AUTO -> tr("Automático")
                                        LiquidGlassQuality.ULTRA -> "Ultra"
                                        LiquidGlassQuality.HIGH -> tr("Alta")
                                        LiquidGlassQuality.BALANCED -> tr("Media")
                                        LiquidGlassQuality.POWER_SAVER -> tr("Baja")
                                    }
                                },
                                { update(settings.copy(quality = it)) },
                            )
                            Text(
                                tr("El modo automático se adapta al rendimiento, la batería y la temperatura."),
                                Modifier.padding(vertical = 8.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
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
                            SettingsSwitch(
                                Icons.Rounded.AutoAwesome,
                                tr("Reducir efectos visuales"),
                                tr("Disminuye la refracción y el desenfoque sin desactivar el cristal."),
                                settings.reduceEffects,
                                { update(settings.copy(reduceEffects = it)) },
                            )
                            SettingsDivider()
                            ChoiceSetting(
                                Icons.Rounded.Animation,
                                tr("Animaciones"),
                                MotionPreference.entries,
                                settings.motionPreference,
                                {
                                    when (it) {
                                        MotionPreference.FULL -> tr("Completas")
                                        MotionPreference.REDUCED -> tr("Reducidas")
                                        MotionPreference.OFF -> tr("Sin movimiento")
                                    }
                                },
                                { update(settings.copy(motionPreference = it)) },
                            )
                            SettingsDivider()
                            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(Icons.Rounded.Info, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    compatibilityText(settings.copy(quality = LocalGlassQuality.current)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    if (viewModel != null) {
                        item(key = "youtube-engine") {
                            SettingsSection(
                                Icons.Rounded.VideoLibrary,
                                tr("Motor de YouTube"),
                                tr("Extractor local yt-dlp con QuickJS y FFmpeg"),
                            ) {
                                InformationRow(
                                    Icons.Rounded.Code,
                                    "yt-dlp",
                                    ytVersion?.takeIf { it.isNotBlank() } ?: tr("Integrado"),
                                )
                                SettingsDivider()
                                Spacer(Modifier.height(10.dp))
                                Button(
                                    onClick = viewModel::updateYouTubeEngine,
                                    enabled = !updatingYt,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(16.dp),
                                ) {
                                    if (updatingYt) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(tr("Actualizando motor…"))
                                    } else {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(tr("Buscar actualización de yt-dlp"))
                                    }
                                }
                            }
                        }
                    }

                    item(key = "about") {
                        SettingsSection(Icons.Rounded.Info, tr("Acerca de SaveDrop"), tr("Información de la aplicación")) {
                            InformationRow(Icons.Rounded.Apps, tr("Aplicación"), "SaveDrop")
                            SettingsDivider()
                            InformationRow(Icons.Rounded.Info, tr("Versión"), cleanVersion)
                            SettingsDivider()
                            InformationRow(Icons.Rounded.Code, tr("Versión técnica"), technicalVersion)
                            SettingsDivider()
                            InformationRow(Icons.Rounded.Tag, tr("Build"), info.longVersionCode.toString())
                            Text(
                                tr("Descargas simples con reproducción integrada, animaciones iOS y Liquid Glass adaptable."),
                                Modifier.padding(top = 14.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    item(key = "version") {
                        Text(
                            "SaveDrop · $technicalVersion",
                            Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            style = MaterialTheme.typography.labelMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiquidGlassPreviewCard(backdrop: LayerBackdrop) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp)
            .clip(shape)
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.65f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .background(
                    Brush.linearGradient(
                        listOf(
                            scheme.primary,
                            scheme.tertiary,
                            scheme.secondary,
                        ),
                    ),
                ),
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                drawCircle(Color.White.copy(alpha = 0.28f), radius = h * 0.55f, center = Offset(w * 0.20f, h * 0.25f))
                drawCircle(Color.Black.copy(alpha = 0.18f), radius = h * 0.45f, center = Offset(w * 0.80f, h * 0.78f))
                drawLine(Color.White.copy(alpha = 0.35f), Offset(0f, h * 0.75f), Offset(w, h * 0.20f), strokeWidth = 10f)
            }
            Row(
                Modifier.fillMaxSize().padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Aa", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = Color.White)
                Box(Modifier.size(28.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.85f)))
                Text("iOS 26", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }

        Box(
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 14.dp)
                .fillMaxWidth()
                .height(48.dp)
                .backdropBlur(
                    shape = RoundedCornerShape(24.dp),
                    blurRadius = 14.dp,
                    liveContent = true,
                    glassEnabled = true,
                    continuousSurface = true,
                    gesture = { 0.85f },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                tr("Vista previa en vivo"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
    ) {
        Column(Modifier.padding(18.dp), content = content)
    }
}

@Composable
private fun SettingsSection(
    icon: ImageVector,
    title: String,
    description: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    SettingsCard {
        Row(
            Modifier.padding(bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Icon(icon, null, Modifier.padding(10.dp).size(22.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        content()
    }
}

@Composable
private fun SettingsDivider() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))

@Composable
private fun SettingHeading(icon: ImageVector, title: String, description: String) {
    Row(
        Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Values remain right aligned when space permits; large text wraps below the label. */
@Composable
private fun ValueRow(
    icon: ImageVector,
    title: String,
    value: String,
    actionable: Boolean,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth().heightIn(min = 64.dp)) {
        val stacked = maxWidth < 260.dp || LocalDensity.current.fontScale > 1.25f
        Row(
            Modifier.fillMaxWidth().padding(vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (stacked) Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
            if (!stacked) {
                Text(
                    value,
                    Modifier.widthIn(max = 128.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (actionable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (actionable) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    null,
                    Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun <T> ChoiceSetting(
    icon: ImageVector,
    title: String,
    choices: List<T>,
    selected: T,
    label: (T) -> String,
    onSelected: (T) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    ValueRow(icon, title, label(selected), true, Modifier.clickable(role = Role.Button) { open = true })
    val actions = remember {
        persistentListOf(
            MochiDialogAction(
                label = tr("Cerrar"),
                role = MochiDialogActionRole.Cancel,
                onClick = { open = false },
            ),
        )
    }
    MochiDialog(
        visible = open,
        onDismissRequest = { open = false },
        title = title,
        actions = actions,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).selectableGroup(),
        ) {
            choices.forEach { choice ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .selectable(
                            choice == selected,
                            role = Role.RadioButton,
                            onClick = { onSelected(choice); open = false },
                        )
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RadioButton(selected = choice == selected, onClick = null)
                    Text(label(choice), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
private fun SettingSlider(
    icon: ImageVector,
    title: String,
    value: Float,
    displayValue: String,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    displayScale: Float = 100f,
    displayOffset: Float = 0f,
) {
    var draft by remember(value) { mutableFloatStateOf(value) }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        ValueRow(
            icon,
            title,
            if (draft == value) displayValue else "${(displayOffset + draft * displayScale).roundToInt()} %",
            false,
        )
        Slider(
            value = draft.coerceIn(0f, 1f),
            onValueChange = {
                draft = it
                onValueChange(it)
            },
            onValueChangeFinished = onValueChangeFinished,
            colors = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics { contentDescription = title },
        )
    }
}

@Composable
private fun SettingsSwitch(
    icon: ImageVector,
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 80.dp)
            .toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LiquidToggle(
            selected = checked,
            onSelect = onCheckedChange,
            toggleSemantics = false,
            modifier = Modifier.semantics { contentDescription = title },
        )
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
