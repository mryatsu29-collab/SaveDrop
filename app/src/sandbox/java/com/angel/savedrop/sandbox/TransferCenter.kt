package com.angel.savedrop.sandbox

import android.content.Context
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

data class TransferSample(val bytes: Long, val total: Long?, val speed: Long, val at: Long, val paused: Boolean = false)
data class TransferEntry(val id: String, val base: String, val title: String, val source: String, val created: Long)

/** Live metrics are sampled at 2 Hz, not on every UI frame. Bytes are from the real stream. */
object TransferCenter {
    private val paused = ConcurrentHashMap.newKeySet<String>()
    private val mutable = MutableStateFlow<Map<String, TransferSample>>(emptyMap())
    val samples = mutable.asStateFlow()
    @Synchronized fun progress(base: String, bytes: Long, total: Long?) {
        val now = android.os.SystemClock.elapsedRealtime()
        val old = mutable.value[base]
        if (old != null && bytes > 0 && bytes != total && now - old.at < 500) return
        val speed = if (old == null || bytes < old.bytes || old.paused) 0 else ((bytes - old.bytes) * 1000 / (now - old.at).coerceAtLeast(1))
        mutable.value = (mutable.value + (base to TransferSample(bytes, total, speed, now, base in paused))).entries.toList().takeLast(64).associate { it.toPair() }
    }
    @Synchronized fun toggle(base: String) {
        if (!paused.add(base)) paused.remove(base)
        mutable.value[base]?.let { mutable.value = mutable.value + (base to it.copy(paused = base in paused, speed = 0, at = android.os.SystemClock.elapsedRealtime())) }
    }
    fun resume(base: String) { paused.remove(base) }
    suspend fun awaitTransfer(base: String) { while (base in paused) delay(100) }
    @Synchronized fun queued(context: Context, id: String, base: String, title: String, source: String) {
        paused.remove(base)
        mutable.value = mutable.value - base
        val entries = listOf(TransferEntry(id, base, title, source, System.currentTimeMillis())) + entries(context)
        val json = JSONArray()
        entries.distinctBy { it.id }.take(200).forEach { json.put(JSONObject().put("id", it.id).put("base", it.base).put("title", it.title).put("source", it.source).put("created", it.created)) }
        context.getSharedPreferences("sandbox_transfers", Context.MODE_PRIVATE).edit().putString("entries", json.toString()).apply()
    }
    fun entries(context: Context): List<TransferEntry> = runCatching {
        val array = JSONArray(context.getSharedPreferences("sandbox_transfers", Context.MODE_PRIVATE).getString("entries", "[]"))
        List(array.length()) { i -> array.getJSONObject(i).let { TransferEntry(it.getString("id"), it.getString("base"), it.getString("title"), it.getString("source"), it.getLong("created")) } }
    }.getOrDefault(emptyList())
}
