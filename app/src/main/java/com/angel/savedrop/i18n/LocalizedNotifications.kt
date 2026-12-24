package com.angel.savedrop.i18n

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Bundle

private const val SOURCE_TITLE = "savedrop.source.title"
private const val SOURCE_TEXT = "savedrop.source.text"
private const val SOURCE_ACTIONS = "savedrop.source.actions"

/** Store source text in extras so already visible notifications can change language too. */
fun localizeNotification(context: Context, notification: Notification): Notification {
    val title = notification.extras.getString(SOURCE_TITLE)
        ?: notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
    val body = notification.extras.getString(SOURCE_TEXT)
        ?: notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
    val actions = notification.extras.getStringArray(SOURCE_ACTIONS)
        ?: notification.actions.orEmpty().map { it.title.toString() }.toTypedArray()
    val builder = Notification.Builder.recoverBuilder(context, notification)
        .setContentTitle(localizedMessage(title))
        .setContentText(localizedMessage(body, unknownError = notification.category == Notification.CATEGORY_STATUS))
        .addExtras(Bundle().apply {
            putString(SOURCE_TITLE, title); putString(SOURCE_TEXT, body); putStringArray(SOURCE_ACTIONS, actions)
        })
    if (notification.extras.containsKey(Notification.EXTRA_BIG_TEXT)) {
        builder.setStyle(Notification.BigTextStyle().bigText(localizedMessage(body, unknownError = true)))
    }
    if (notification.actions?.isNotEmpty() == true) {
        builder.setActions(*notification.actions.mapIndexed { index, action ->
            Notification.Action.Builder(action.getIcon(), localizedMessage(actions.getOrElse(index) { action.title.toString() }), action.actionIntent)
                .addExtras(action.extras)
                .apply { action.remoteInputs?.forEach { addRemoteInput(it) } }
                .build()
        }.toTypedArray())
    }
    return builder.build()
}

internal fun refreshLocalizedNotifications(context: Context) {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    try {
        manager.activeNotifications.filter { it.notification.extras.containsKey(SOURCE_TITLE) }.forEach {
            manager.notify(it.tag, it.id, localizeNotification(context, it.notification))
        }
        manager.notificationChannels.filter { it.id in setOf("savedrop_downloads", "savedrop_quick_downloads_v2") }.forEach { channel ->
            // Stable IDs, never recreate channels or change users' notification preferences.
            val quick = channel.id.contains("quick", ignoreCase = true)
            channel.name = tr(if (quick) "Descargas rápidas" else "Descargas")
            channel.description = tr(if (quick) "Progreso silencioso de descargas iniciadas desde Compartir en TikTok o X"
                else "Progreso y resultado de las descargas iniciadas dentro de SaveDrop")
            manager.createNotificationChannel(channel)
        }
    } catch (error: SecurityException) {
        android.util.Log.w("SaveDropLocale", "Notification access unavailable", error)
    }
}
