package com.angel.savedrop.data

import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class NetworkCancellationTest {
    private class Connection : HttpURLConnection(URL("https://example.invalid")) {
        val reading = CountDownLatch(1)
        val disconnected = CountDownLatch(1)
        override fun connect() {}
        override fun usingProxy() = false
        override fun disconnect() { disconnected.countDown() }
        fun readUntilClosed(): Int {
            reading.countDown()
            check(disconnected.await(5, TimeUnit.SECONDS)) { "Socket was not cancelled" }
            return 0
        }
    }

    @Test(timeout = 10_000) fun cancellationClosesSocketEvenWhenPoolIsFullyOccupied() = runBlocking {
        val connection = Connection()
        val pool = Dispatchers.IO.limitedParallelism(1)
        val task = launch(pool) {
            NetworkDefaults.executeCancellableHttp(pool,
                open = { register -> register(connection); connection },
                block = { connection.readUntilClosed() })
        }
        try {
            assertTrue(withContext(Dispatchers.IO) { connection.reading.await(2, TimeUnit.SECONDS) })
            task.cancel()
            withTimeout(2_000) { task.join() }
            assertEquals(0L, connection.disconnected.count)
        } finally {
            connection.disconnect()
            task.cancel()
        }
    }

    @Test fun failureStillReleasesConnection() = runBlocking {
        val connection = Connection()
        val failed = runCatching {
            NetworkDefaults.executeCancellableHttp(Dispatchers.IO,
                open = { register -> register(connection); connection },
                block = { throw IllegalStateException("Invalid response") })
        }
        assertTrue(failed.isFailure)
        assertEquals(0L, connection.disconnected.count)
    }
}
