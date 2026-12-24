package com.angel.savedrop.data

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class YouTubeEngineBinaryTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun readsVersionFromOfficialZipappLayout() {
        assertEquals("2026.11.23", YouTubeEngineBinary.readVersion(archive("#!/usr/bin/env python3\n")))
    }

    @Test
    fun readsVersionFromPlainZip() {
        assertEquals("2026.11.23", YouTubeEngineBinary.readVersion(archive("")))
    }

    @Test
    fun rejectsUnexpectedLongPrefix() {
        assertNull(YouTubeEngineBinary.readVersion(archive("#!${"a".repeat(256)}\n")))
    }

    private fun archive(prefix: String): File = temporaryFolder.newFile().apply {
        outputStream().use { output ->
            output.write(prefix.toByteArray())
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry("yt_dlp/version.py"))
                zip.write("# Generated\n\n__version__ = '2026.11.23'\n".toByteArray())
                zip.closeEntry()
            }
        }
    }
}
