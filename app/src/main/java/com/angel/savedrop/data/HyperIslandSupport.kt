package com.angel.savedrop.data

import android.app.Notification
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import com.angel.savedrop.R
import org.json.JSONObject

/**
 * Adds Xiaomi HyperOS 3 Super Island metadata to a normal Android notification.
 *
 * HyperOS silently ignores these extras when the device, application signature or Xiaomi
 * developer permission is not eligible, so the notification remains a normal Android progress
 * notification as a safe fallback.
 */
internal object HyperIslandSupport {
    private const val FOCUS_PROTOCOL_SETTING = "notification_focus_protocol"
    private const val ISLAND_SYSTEM_PROPERTY = "persist.sys.feature.island"
    private const val FOCUS_PARAMS_KEY = "miui.focus.param"
    private const val FOCUS_PICTURES_KEY = "miui.focus.pics"
    private const val DOWNLOAD_PICTURE_KEY = "miui.focus.pic_download"
    private const val DOWNLOAD_BUSINESS = "download"
    private const val ACCENT_COLOR = "#1683FF"

    fun isHyperOs3IslandAvailable(context: Context): Boolean {
        val protocolVersion = runCatching {
            Settings.System.getInt(context.contentResolver, FOCUS_PROTOCOL_SETTING, 0)
        }.getOrDefault(0)

        return protocolVersion >= 3 || readIslandSystemProperty()
    }

    fun attachProgress(
        context: Context,
        notification: Notification,
        progress: Int?,
        mediaLabel: String,
    ) {
        if (!isHyperOs3IslandAvailable(context)) return

        val safeProgress = progress?.coerceIn(0, 100)
        val progressText = safeProgress?.let { "$it%" } ?: "…"
        val statusText = safeProgress?.let { "$it% completado" } ?: "Preparando descarga"

        val pictureBundle = Bundle().apply {
            putParcelable(
                DOWNLOAD_PICTURE_KEY,
                Icon.createWithResource(context, R.drawable.logo_mark),
            )
        }
        notification.extras.putBundle(FOCUS_PICTURES_KEY, pictureBundle)
        notification.extras.putString(
            FOCUS_PARAMS_KEY,
            buildProgressParams(
                progressText = progressText,
                statusText = statusText,
                mediaLabel = mediaLabel,
            ).toString(),
        )
    }

    private fun buildProgressParams(
        progressText: String,
        statusText: String,
        mediaLabel: String,
    ): JSONObject {
        val pictureInfo = JSONObject()
            .put("type", 1)
            .put("pic", DOWNLOAD_PICTURE_KEY)

        val textInfo = JSONObject()
            .put("frontTitle", "SaveDrop")
            .put("title", progressText)
            .put("content", "Descargando $mediaLabel")
            .put("useHighLight", true)

        val imageTextInfo = JSONObject()
            .put("type", 1)
            .put("picInfo", pictureInfo)
            .put("miui.focus.paramtextInfo", textInfo)

        val bigIslandArea = JSONObject()
            .put("imageTextInfoLeft", imageTextInfo)
            .put("picInfo", pictureInfo)

        val smallIslandArea = JSONObject()
            .put("picInfo", pictureInfo)

        val island = JSONObject()
            .put("islandProperty", 1)
            .put("islandTimeout", 3_600)
            .put("highlightColor", ACCENT_COLOR)
            .put("bigIslandArea", bigIslandArea)
            .put("smallIslandArea", smallIslandArea)

        val baseInfo = JSONObject()
            .put("title", "Descargando $mediaLabel")
            .put("content", statusText)
            .put("colorTitle", ACCENT_COLOR)
            .put("type", 2)

        val params = JSONObject()
            .put("protocol", 1)
            .put("business", DOWNLOAD_BUSINESS)
            .put("islandFirstFloat", true)
            .put("enableFloat", false)
            .put("updatable", true)
            .put("timeout", 60)
            .put("filterWhenNoPermission", false)
            .put("ticker", "SaveDrop $progressText")
            .put("aodTitle", "SaveDrop $progressText")
            .put("param_island", island)
            .put("baseInfo", baseInfo)

        return JSONObject().put("param_v2", params)
    }

    private fun readIslandSystemProperty(): Boolean {
        if (!isXiaomiFamilyDevice()) return false
        return runCatching {
            val systemProperties = Class.forName("android.os.SystemProperties")
            val getBoolean = systemProperties.getDeclaredMethod(
                "getBoolean",
                String::class.java,
                Boolean::class.javaPrimitiveType,
            )
            getBoolean.invoke(null, ISLAND_SYSTEM_PROPERTY, false) as? Boolean ?: false
        }.getOrDefault(false)
    }

    private fun isXiaomiFamilyDevice(): Boolean {
        val manufacturer = Build.MANUFACTURER.orEmpty()
        val brand = Build.BRAND.orEmpty()
        return manufacturer.equals("Xiaomi", ignoreCase = true) ||
            brand.equals("Xiaomi", ignoreCase = true) ||
            brand.equals("Redmi", ignoreCase = true) ||
            brand.equals("POCO", ignoreCase = true)
    }
}
