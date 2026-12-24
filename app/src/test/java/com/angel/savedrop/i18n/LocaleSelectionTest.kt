package com.angel.savedrop.i18n

import org.junit.Assert.*
import org.junit.Test

class LocaleSelectionTest {
    @Test fun manualChoiceOverridesDevice() {
        assertEquals("de", resolveLocale("de", listOf("es-MX")).language)
    }
    @Test fun automaticKeepsSupportedRegion() {
        assertEquals("pt-BR", resolveLocale("", listOf("pt-BR")).toLanguageTag())
    }
    @Test fun automaticSelectsFirstSupportedDeviceLanguage() {
        assertEquals("fr-CA", resolveLocale("", listOf("ja-JP", "fr-CA", "es")).toLanguageTag())
    }
    @Test fun unsupportedAndEmptyDeviceListsUseEnglish() {
        assertEquals("en", resolveLocale("", listOf("zh-CN")).language)
        assertEquals("en", resolveLocale("", emptyList()).language)
    }
    @Test fun allFiveLanguagesAreSelectable() {
        listOf("es", "en", "fr", "pt", "de").forEach {
            assertEquals(it, resolveLocale(it, listOf("es-MX")).language)
        }
    }
    @Test fun unknownSavedPreferenceFallsBackToDevice() {
        assertEquals("fr", resolveLocale("invalid", listOf("fr-FR")).language)
    }
    @Test fun sourceMessagesPreserveUserArguments() {
        // Without Android resources the source catalog is used; filenames are never translated.
        assertEquals("Inicio se guardó en Descargas/SaveDrop.", localizedMessage("Inicio se guardó en Descargas/SaveDrop."))
        assertEquals("", localizedMessage(""))
    }
    @Test fun placeholdersAreNotInterpretedAsFormatInstructions() {
        assertEquals("Compartir 100%\$video.mp4", tr("Compartir %1\$s", "100%\$video.mp4"))
    }
    @Test fun creatorsNamesAreNotTranslated() {
        assertEquals("Inicio", com.angel.savedrop.data.Author(nickname = "Inicio").displayName)
        assertEquals("@Inicio", com.angel.savedrop.data.Author(uniqueId = "Inicio").displayHandle)
    }
    @Test fun missingCreatorHasLocalizedPlaceholder() {
        assertEquals(tr("Creador"), com.angel.savedrop.data.Author().displayName)
    }
    @Test fun countersUseLanguageSpecificDecimalAndUnit() {
        assertEquals("1.5K", formatCompactCount(1500, java.util.Locale.ENGLISH))
        assertEquals("1,5 Tsd.", formatCompactCount(1500, java.util.Locale.GERMAN))
        assertEquals("1,5 mil", formatCompactCount(1500, java.util.Locale.forLanguageTag("es")))
        assertEquals("1 Md", formatCompactCount(1_000_000_000, java.util.Locale.FRENCH))
    }
}
