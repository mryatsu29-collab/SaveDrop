package com.angel.savedrop.data

import com.angel.savedrop.performance.DevicePerformance
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicReference
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.nio.charset.StandardCharsets

internal object NetworkDefaults {
    const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 SaveDrop/4.1"
    const val MAX_REDIRECTS = 6

    val dispatcher: CoroutineDispatcher
        get() = DevicePerformance.networkDispatcher

    fun requirePublicHttps(uri: URI): URI {
        val host = uri.host?.lowercase().orEmpty()
        require(uri.scheme.equals("https", ignoreCase = true) && host.isNotBlank()) {
            "El servidor intentó usar una conexión no segura."
        }
        require(uri.userInfo == null) { "La dirección contiene credenciales no permitidas." }
        require(uri.port == -1 || uri.port == 443) { "La dirección utiliza un puerto no permitido." }
        require(
            host != "localhost" &&
                !host.endsWith(".localhost") &&
                !host.endsWith(".local") &&
                !host.endsWith(".internal"),
        ) { "La dirección apunta a una red local no permitida." }

        if (IPV4_LITERAL.matches(host) || host.contains(':')) {
            val address = try {
                InetAddress.getByName(host)
            } catch (_: Exception) {
                throw IllegalArgumentException("La dirección IP del servidor no es válida.")
            }
            require(
                !address.isAnyLocalAddress &&
                    !address.isLoopbackAddress &&
                    !address.isLinkLocalAddress &&
                    !address.isSiteLocalAddress &&
                    !address.isMulticastAddress,
            ) { "La dirección apunta a una red local no permitida." }
        }
        return uri.normalize()
    }

    fun openHttpsConnection(
        endpoint: URL,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        headers: Map<String, String> = emptyMap(),
        requestMethod: String = "GET",
        onOpen: (HttpURLConnection) -> Unit = {},
    ): HttpURLConnection {
        var current = requirePublicHttps(endpoint.toURI()).toURL()
        repeat(MAX_REDIRECTS + 1) { redirectIndex ->
            val connection = current.openConnection() as HttpURLConnection
            connection.requestMethod = requestMethod
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = readTimeoutMs
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("User-Agent", USER_AGENT)
            headers.forEach { key, value -> connection.setRequestProperty(key, value) }

            val status = try {
                onOpen(connection)
                connection.responseCode
            } catch (error: Exception) {
                connection.disconnect()
                throw error
            }
            if (status !in REDIRECT_CODES) return connection

            val location = connection.getHeaderField("Location")
            connection.disconnect()
            if (location.isNullOrBlank()) {
                throw IllegalStateException("El servidor devolvió una redirección sin destino.")
            }
            if (redirectIndex >= MAX_REDIRECTS) {
                throw IllegalStateException("El servidor realizó demasiadas redirecciones.")
            }

            val next = URI(current.toString()).resolve(location)
            current = requirePublicHttps(next).toURL()
        }
        throw IllegalStateException("No se pudo completar la conexión segura.")
    }

    /** Cancelling an analysis closes the socket, not just its awaiting coroutine. This also
     * releases the losing X resolver before its timeout. Disconnect never runs on the UI thread. */
    suspend fun <T> withHttpsConnection(
        endpoint: URL,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        headers: Map<String, String> = emptyMap(),
        dispatcher: CoroutineDispatcher = this.dispatcher,
        block: suspend (HttpURLConnection) -> T,
    ): T = executeCancellableHttp(
        dispatcher = dispatcher,
        open = { onOpen ->
            openHttpsConnection(endpoint, connectTimeoutMs, readTimeoutMs, headers, onOpen = onOpen)
        },
        block = block,
    )

    internal suspend fun <T> executeCancellableHttp(
        dispatcher: CoroutineDispatcher,
        open: ((HttpURLConnection) -> Unit) -> HttpURLConnection,
        block: suspend (HttpURLConnection) -> T,
    ): T = withContext(Dispatchers.IO) {
      // Coordination must not use the limited pool occupied by blocking socket reads.
      // Otherwise cancellation would wait for a free worker before it could close the socket.
      coroutineScope {
        val activeConnection = AtomicReference<HttpURLConnection?>()
        val request = async(dispatcher) {
            val connection = open {
                activeConnection.set(it)
                coroutineContext.ensureActive()
            }
            try { block(connection) } finally {
                activeConnection.compareAndSet(connection, null)
                connection.disconnect()
            }
        }
        try {
            request.await()
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable + Dispatchers.IO) {
                activeConnection.getAndSet(null)?.disconnect()
            }
            throw cancelled
        }
      }
    }

    fun InputStream.readUtf8Limited(maxBytes: Int): String {
        val output = ByteArrayOutputStream(minOf(maxBytes, 32 * 1024))
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            total += count
            if (total > maxBytes) {
                throw IllegalStateException("La respuesta del servicio es demasiado grande.")
            }
            output.write(buffer, 0, count)
        }
        return output.toString(StandardCharsets.UTF_8.name())
    }

    private val REDIRECT_CODES = setOf(
        HttpURLConnection.HTTP_MOVED_PERM,
        HttpURLConnection.HTTP_MOVED_TEMP,
        HttpURLConnection.HTTP_SEE_OTHER,
        307,
        308,
    )
    private val IPV4_LITERAL = Regex("(?:\\d{1,3}\\.){3}\\d{1,3}")
}
