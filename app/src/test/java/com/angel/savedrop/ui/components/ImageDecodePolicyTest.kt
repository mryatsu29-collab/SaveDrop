package com.angel.savedrop.ui.components

import org.junit.Assert.*
import org.junit.Test

class ImageDecodePolicyTest {
    @Test fun normalThumbnailPreservesRequestedResolution() {
        assertEquals(4, safeImageSampleSize(2048, 1024, 256, 256))
    }
    @Test fun extremeAspectRatioCannotAllocateAnUnboundedBitmap() {
        val sample = safeImageSampleSize(1, 1_000_000, 256, 256)
        assertTrue(1_000_000 / sample <= 4096)
    }
    @Test fun largeSquareStaysWithinDecodedPixelBudget() {
        val sample = safeImageSampleSize(100_000, 100_000, 1024, 1024)
        assertTrue((100_000L / sample) * (100_000L / sample) <= 4_194_304L)
    }
    @Test fun smallImagesAreNotUpscaledBySampling() {
        assertEquals(1, safeImageSampleSize(32, 32, 256, 256))
    }
}
