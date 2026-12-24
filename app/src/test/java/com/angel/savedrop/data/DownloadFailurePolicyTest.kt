package com.angel.savedrop.data

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class DownloadFailurePolicyTest {
    @Test fun transientHttpFailuresRetry() {
        listOf(408, 429, 500, 502, 503, 504).forEach { assertTrue(shouldRetryDownload(DownloadHttpException(it))) }
    }
    @Test fun unavailableOrForbiddenContentDoesNotRetryBlindly() {
        listOf(400, 401, 403, 404, 410).forEach { assertFalse(shouldRetryDownload(DownloadHttpException(it))) }
    }
    @Test fun storageFailureDoesNotRestartAnEntireTransfer() {
        assertFalse(shouldRetryDownload(DownloadStorageException(IOException("No space"))))
    }
    @Test fun interruptedNetworkTransferRetries() {
        assertTrue(shouldRetryDownload(IOException("Connection reset")))
    }
}
