package com.angel.savedrop.data

import android.content.Context
import com.angel.savedrop.R
import com.yausername.youtubedl_android.YoutubeDL
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import org.json.JSONObject
import kotlin.coroutines.coroutineContext

/** Installs the packaged yt-dlp in the path used by youtubedl-android. */
internal object YouTubeEngineBinary {
    private const val BUNDLED_VERSION = "2026.11.23"
    private const val BUNDLED_SHA256 = "e8665ed64d6b9172773e812f891fb707a0cb1ee8d9ef4fc1acb00cabee4c5256"
    private const val MAX_BINARY_BYTES = 12 * 1024 * 1024
    private const val MAX_SHEBANG_BYTES = 256
    private const val MAX_VERSION_BYTES = 2_048
    private val stableVersion = Regex("[0-9]{4}\\.[0-9]{2}\\.[0-9]{2}")
    private val archiveVersion = Regex("""^__version__ = ['"]([0-9]{4}\.[0-9]{2}\.[0-9]{2}(?:\.[0-9]{6})?)['"]$""")
    private val sha256 = Regex("sha256:([a-f0-9]{64})")

    private fun installedFile(context: Context): File = File(
        context.noBackupFilesDir,
        "${YoutubeDL.baseName}/${YoutubeDL.ytdlpDirName}/${YoutubeDL.ytdlpBin}",
    )

    suspend fun installBundledIfNeeded(context: Context) {
        val installed = installedFile(context)
        if (readVersion(installed).orEmpty() >= BUNDLED_VERSION) return
        context.resources.openRawResource(R.raw.ytdlp).use { bundle ->
            install(installed, bundle, BUNDLED_VERSION, BUNDLED_SHA256)
        }
    }

    fun version(context: Context): String? = readVersion(installedFile(context))

    suspend fun updateStable(context: Context): YoutubeDL.UpdateStatus {
        val release = NetworkDefaults.withHttpsConnection(
            endpoint = URL("https://api.github.com/repos/yt-dlp/yt-dlp/releases/latest"),
            connectTimeoutMs = 8_000,
            readTimeoutMs = 15_000,
            headers = mapOf("Accept" to "application/vnd.github+json"),
            dispatcher = Dispatchers.IO,
        ) { connection ->
            requireSuccess(connection)
            val response = connection.inputStream.use { input ->
                with(NetworkDefaults) { input.readUtf8Limited(256 * 1024) }
            }
            JSONObject(response)
        }
        val latest = release.getString("tag_name")
        if (!stableVersion.matches(latest)) throw IOException("Invalid yt-dlp release tag")
        val installed = installedFile(context)
        if (readVersion(installed).orEmpty() >= latest) {
            return YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE
        }

        val assets = release.getJSONArray("assets")
        val asset = (0 until assets.length()).asSequence()
            .map(assets::getJSONObject)
            .firstOrNull { it.optString("name") == YoutubeDL.ytdlpBin }
        val digest = sha256.matchEntire(asset?.optString("digest").orEmpty())?.groupValues?.get(1)
            ?: throw IOException("Missing yt-dlp checksum")

        NetworkDefaults.withHttpsConnection(
            endpoint = URL("https://github.com/yt-dlp/yt-dlp/releases/download/$latest/yt-dlp"),
            connectTimeoutMs = 8_000,
            readTimeoutMs = 15_000,
            dispatcher = Dispatchers.IO,
        ) { connection ->
            requireSuccess(connection)
            connection.inputStream.use { download -> install(installed, download, latest, digest) }
        }
        return YoutubeDL.UpdateStatus.DONE
    }

    private fun requireSuccess(connection: HttpURLConnection) {
        if (connection.responseCode != HttpURLConnection.HTTP_OK) {
            throw IOException("yt-dlp release request returned HTTP ${connection.responseCode}")
        }
    }

    private suspend fun install(
        destination: File,
        source: InputStream,
        expectedVersion: String,
        expectedDigest: String,
    ) {
        val directory = destination.parentFile ?: throw IOException("Missing yt-dlp directory")
        Files.createDirectories(directory.toPath())
        val temporary = Files.createTempFile(directory.toPath(), "yt-dlp-", ".tmp")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            val input = DigestInputStream(source, digest)
            FileOutputStream(temporary.toFile()).use { fileOutput ->
                val output = fileOutput.buffered()
                val buffer = ByteArray(32 * 1024)
                var totalBytes = 0
                while (true) {
                    coroutineContext.ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    totalBytes += count
                    if (totalBytes > MAX_BINARY_BYTES) throw IOException("yt-dlp update is too large")
                    output.write(buffer, 0, count)
                }
                output.flush()
                fileOutput.fd.sync()
            }
            val actualDigest = digest.digest().joinToString("") { "%02x".format(it) }
            if (actualDigest != expectedDigest) {
                throw IOException("Invalid yt-dlp checksum")
            }
            if (readVersion(temporary.toFile()) != expectedVersion) throw IOException("Invalid yt-dlp archive")
            coroutineContext.ensureActive()
            Files.move(
                temporary,
                destination.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    internal fun readVersion(archive: File): String? {
        return try {
            archive.inputStream().buffered().use { input ->
                input.mark(2)
                if (input.read() == '#'.code && input.read() == '!'.code) {
                    if (!skipShebang(input)) return null
                } else {
                    input.reset()
                }
                ZipInputStream(input).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (entry.name == "yt_dlp/version.py") return readVersionEntry(zip)
                        entry = zip.nextEntry
                    }
                    null
                }
            }
        } catch (_: IOException) {
            null
        }
    }

    private fun skipShebang(input: InputStream): Boolean {
        // Android's ZipFile rejects the executable zipapp's script prefix.
        repeat(MAX_SHEBANG_BYTES - 2) {
            when (input.read()) {
                '\n'.code -> return true
                -1 -> return false
            }
        }
        return false
    }

    private fun readVersionEntry(zip: ZipInputStream): String? {
        val buffer = ByteArray(MAX_VERSION_BYTES)
        var size = 0
        while (size < buffer.size) {
            val count = zip.read(buffer, size, buffer.size - size)
            if (count < 0) break
            size += count
        }
        return String(buffer, 0, size, Charsets.UTF_8).lineSequence().take(12)
            .firstNotNullOfOrNull { archiveVersion.matchEntire(it)?.groupValues?.get(1) }
    }
}
