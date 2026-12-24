package com.angel.savedrop.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SharedIntentSelectionTest {
    @Test
    fun skipsBlankValuesAndUsesLaterLink() {
        assertEquals(
            "Mira https://vm.tiktok.com/ZM123/",
            selectSharedTextCandidate(
                listOf(
                    "",
                    "   ",
                    "Mira https://vm.tiktok.com/ZM123/",
                    "Texto posterior",
                ),
            ),
        )
    }

    @Test
    fun prefersAUrlOverAPlainSubject() {
        assertEquals(
            "https://x.com/usuario/status/1234567890123456789",
            selectSharedTextCandidate(
                listOf(
                    "Publicación compartida",
                    "https://x.com/usuario/status/1234567890123456789",
                ),
            ),
        )
    }

    @Test
    fun rejectsEmptyCollections() {
        assertNull(selectSharedTextCandidate(listOf(null, "", "  ")))
    }
}
