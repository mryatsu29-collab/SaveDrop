package com.angel.savedrop.i18n

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

enum class AppLanguage(val tag: String, val nativeName: String) {
    SYSTEM("", ""), SPANISH("es", "Español"), ENGLISH("en", "English"),
    FRENCH("fr", "Français"), PORTUGUESE("pt", "Português"), GERMAN("de", "Deutsch");
}

/** Pure selection logic, shared by JVM tests and the runtime. */
internal fun resolveLocale(preference: String, deviceTags: List<String>): Locale {
    val supported = setOf("es", "en", "fr", "pt", "de")
    if (preference in supported) return Locale.forLanguageTag(preference)
    return deviceTags.map(Locale::forLanguageTag).firstOrNull { it.language in supported } ?: Locale.ENGLISH
}

object AppLanguages {
    private val notificationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private var refreshJob: Job? = null
    private var app: Context? = null
    var selection by mutableStateOf(AppLanguage.SYSTEM)
        private set
    var locale by mutableStateOf(Locale.ENGLISH)
        private set
    @Volatile private var localizedResources: Resources? = null

    fun initialize(context: Context) {
        app = context.applicationContext
        val tag = context.getSharedPreferences("language", Context.MODE_PRIVATE).getString("tag", "")
        selection = AppLanguage.entries.firstOrNull { it.tag == tag } ?: AppLanguage.SYSTEM
        updateResources(context.resources.configuration)
    }

    fun select(language: AppLanguage) {
        val context = app ?: return
        context.getSharedPreferences("language", Context.MODE_PRIVATE).edit().putString("tag", language.tag).apply()
        selection = language
        updateResources(context.resources.configuration)
        refreshNotifications(context)
    }

    fun configurationChanged(configuration: Configuration) {
        updateResources(configuration)
        app?.let(::refreshNotifications)
    }

    private fun refreshNotifications(context: Context) {
        refreshJob?.cancel()
        refreshJob = notificationScope.launch { refreshLocalizedNotifications(context) }
    }

    private fun updateResources(configuration: Configuration) {
        val context = app ?: return
        val device = (0 until configuration.locales.size()).map { configuration.locales[it].toLanguageTag() }
        val resolved = resolveLocale(selection.tag, device)
        val config = Configuration(configuration).apply { setLocales(LocaleList(resolved)) }
        localizedResources = context.createConfigurationContext(config).resources
        locale = resolved
    }

    internal fun template(source: String): String {
        // Reading snapshot state makes calls from Compose react without Activity recreation.
        val activeLocale = locale
        val id = translationIds[source] ?: return source
        return localizedResources?.getString(id) ?: source
    }
}

private val placeholder = Regex("%([0-9]+)\\\$s")

/** Catalog keys are app-owned Spanish source strings, never video titles or filenames. */
fun tr(source: String, vararg arguments: Any?): String {
    val template = AppLanguages.template(source)
    if (arguments.isEmpty()) return template
    return placeholder.replace(template) { match ->
        val argument = arguments.getOrNull(match.groupValues[1].toInt() - 1)
        when (argument) {
            is Number -> NumberFormat.getNumberInstance(AppLanguages.locale).format(argument)
            null -> ""
            else -> argument.toString()
        }
    }
}

// Compatibility boundary for existing stored worker/ViewModel messages. App data remains
// language-neutral and retry policies continue to see their original error messages.
private val messagePatterns by lazy {
    translationIds.keys.filter { placeholder.containsMatchIn(it) }.map { source ->
        var offset = 0
        val parts = StringBuilder("^")
        placeholder.findAll(source).forEach {
            parts.append(Regex.escape(source.substring(offset, it.range.first))).append("(.*?)")
            offset = it.range.last + 1
        }
        parts.append(Regex.escape(source.substring(offset))).append('$')
        source to Regex(parts.toString(), RegexOption.DOT_MATCHES_ALL)
    }
}

/** Only call for app status/error messages, never third-party content. */
fun localizedMessage(message: String, unknownError: Boolean = false): String = resolveMessage(message, unknownError, 0)

private fun resolveMessage(message: String, unknownError: Boolean, depth: Int): String {
    if (message.isBlank()) return message
    if (translationIds.containsKey(message)) return tr(message)
    if (depth < 3) messagePatterns.forEach { (source, regex) ->
        val match = regex.matchEntire(message) ?: return@forEach
        val nestedMessage = source == "Una descarga falló: %1\$s" || source == "Descargando %1\$s"
        // Filenames and other arguments must never be translated even if they equal a UI word.
        val args = match.groupValues.drop(1).map {
            if (nestedMessage) resolveMessage(it, source.startsWith("Una descarga"), depth + 1) else it
        }
        return tr(source, *args.toTypedArray())
    }
    return if (unknownError) tr("No se pudo completar la operación. Comprueba tu conexión e inténtalo de nuevo.") else message
}

/** Also updates platform/Material text, preserving the Activity in the ContextWrapper chain. */
@Composable
fun AppLocaleHost(content: @Composable () -> Unit) {
    val base = LocalContext.current
    val configuration = LocalConfiguration.current
    val locale = AppLanguages.locale
    val config = remember(configuration, locale) { Configuration(configuration).apply { setLocales(LocaleList(locale)) } }
    val localized = remember(base, config) {
        val resources = base.createConfigurationContext(config).resources
        object : ContextWrapper(base) {
            override fun getResources(): Resources = resources
        }
    }
    CompositionLocalProvider(LocalContext provides localized, LocalConfiguration provides config, content = content)
}
