package com.platter.music.data.update

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class AppUpdaterTest {

    @Test
    fun `isNewerVersion compares semantic version numbers properly`() {
        assertTrue(AppUpdater.isNewerVersion("v1.0.1", "1.0.0"))
        assertTrue(AppUpdater.isNewerVersion("v1.10.0", "1.2.0"))
        assertTrue(AppUpdater.isNewerVersion("2.0.0", "1.9.9"))
        assertFalse(AppUpdater.isNewerVersion("v1.0.0", "1.0.0"))
        assertFalse(AppUpdater.isNewerVersion("v0.9.9", "1.0.0"))
    }

    @Test
    fun `isAllowedDownloadUrl enforces HTTPS and GitHub release hosts`() {
        assertTrue(AppUpdater.isAllowedDownloadUrl("https://github.com/SnipDev1/platter-yandex-music-client/releases/download/v1.10.0/app.apk"))
        assertTrue(AppUpdater.isAllowedDownloadUrl("https://objects.githubusercontent.com/github-production-release-asset/123.apk"))
        assertFalse(AppUpdater.isAllowedDownloadUrl("http://github.com/SnipDev1/platter/releases/download/v1.0.0/app.apk"))
        assertFalse(AppUpdater.isAllowedDownloadUrl("https://evil-github.com/app.apk"))
        assertFalse(AppUpdater.isAllowedDownloadUrl("https://127.0.0.1/app.apk"))
    }

    @Test
    fun `downloadFile rejects disallowed URLs and path traversal names`() = runTest {
        val tempDir = Files.createTempDirectory("updater-test").toFile()
        try {
            val disallowed = runCatching {
                AppUpdater.downloadFile(tempDir, "app.apk", "https://evil.example/app.apk", {})
            }
            assertTrue(disallowed.isFailure)

            val badName = runCatching {
                AppUpdater.downloadFile(tempDir, "..", "https://github.com/org/repo/releases/download/v1/app.apk", {})
            }
            assertTrue(badName.isFailure)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
