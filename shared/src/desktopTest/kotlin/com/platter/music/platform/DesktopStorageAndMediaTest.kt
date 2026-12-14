package com.platter.music.platform

import com.platter.music.data.local.AppPreferences
import com.platter.music.data.local.TrackEntity
import com.platter.music.data.local.createDesktopPlatterDatabase
import com.platter.music.domain.ListeningRecap
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.RecapArtistEntry
import com.platter.music.domain.RecapTrackEntry
import com.platter.music.domain.TimeOfDayVibe
import com.platter.music.domain.model.AppLanguage
import com.platter.music.playback.DesktopPlaybackBackend
import com.platter.music.playback.ScrubAudioBuffer
import com.platter.music.ui.theme.resolveStrings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO

class DesktopStorageAndMediaTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun preloadFfmpegBeforeSkiko() {
            DesktopPlaybackBackend.preloadNativeLibs()
        }
    }

    @Test
    fun `DesktopKeyValueStore and AppPreferences persist desktop settings across reloads`() {
        val tempDir = Files.createTempDirectory("platter-kv-test").toFile()
        try {
            val file = File(tempDir, "prefs.json")
            val store1 = DesktopKeyValueStore(file)
            val prefs1 = AppPreferences(store1)
            prefs1.setLocalMusicFolders(listOf("/tmp/music_a", "/tmp/music_b"))
            prefs1.setMinimizeToTrayEnabled(false)
            store1.putLong("sample_ts", 123456789L)

            val store2 = DesktopKeyValueStore(file)
            val prefs2 = AppPreferences(store2)
            assertEquals(listOf("/tmp/music_a", "/tmp/music_b"), prefs2.getLocalMusicFolders())
            assertEquals(false, prefs2.isMinimizeToTrayEnabled())
            assertEquals(123456789L, store2.getLong("sample_ts", 0L))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `DesktopSecureTokenStore encrypts credentials cleanly with owner-only permissions`() {
        val tempDir = Files.createTempDirectory("platter-sec-test").toFile()
        try {
            val store1 = DesktopSecureTokenStore(tempDir, allowOsKeyring = false)
            store1.saveToken("y0_test_secret_token")
            store1.saveStatsSession(uid = 424242L, jwt = "jwt_abc_123")

            val secFile = File(tempDir, "credentials.sec")
            assertTrue(secFile.isFile)
            assertTrue(!secFile.readText(Charsets.ISO_8859_1).contains("y0_test_secret_token"))

            if (DesktopOs.isLinux) {
                val perms = Files.getPosixFilePermissions(secFile.toPath())
                assertEquals(
                    setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
                    perms,
                )
            }

            val store2 = DesktopSecureTokenStore(tempDir, allowOsKeyring = false)
            assertEquals("y0_test_secret_token", store2.getToken())
            assertEquals("jwt_abc_123", store2.getStatsJwt(424242L))
            assertNull(store2.getStatsJwt(999L))

            store2.clearToken()
            assertNull(store2.getToken())
            assertNull(store2.getStatsJwt(424242L))
            store2.saveStatsSession(424242L, "jwt_abc_123")
            assertEquals("jwt_abc_123", store2.getStatsJwt(424242L))
            store2.clearStatsSession()
            assertNull(store2.getStatsJwt(424242L))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `DesktopSingleInstance forwards deep link from secondary invocation`() {
        val tempDir = Files.createTempDirectory("platter-single-test").toFile()
        try {
            val received = CopyOnWriteArrayList<String>()
            val latch = CountDownLatch(1)
            val focusLatch = CountDownLatch(1)

            val primaryResult = DesktopSingleInstance.acquireOrForward(
                configDir = tempDir,
                args = emptyArray(),
                onDeepLink = { link ->
                    received.add(link)
                    latch.countDown()
                },
                onBringToFront = {
                    focusLatch.countDown()
                },
            )
            val primary = (primaryResult as? DesktopSingleInstance.AcquireResult.Acquired)?.instance
            assertNotNull("Primary lock acquisition should succeed", primary)

            val secondary = DesktopSingleInstance.acquireOrForward(
                configDir = tempDir,
                args = arrayOf("--uri", "platter://room/9911"),
                onDeepLink = {},
                onBringToFront = {},
            )
            assertEquals(
                "Secondary instance must forward instead of acquiring primary lock",
                DesktopSingleInstance.AcquireResult.Forwarded,
                secondary,
            )
            assertTrue("Deep link did not arrive", latch.await(2, TimeUnit.SECONDS))
            assertTrue("Focus signal did not arrive", focusLatch.await(2, TimeUnit.SECONDS))
            assertEquals(listOf("platter://room/9911"), received)

            primary?.close()
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `DesktopCoverAccentExtractor and ImageHelper process cover PNG cleanly`() {
        val tempDir = Files.createTempDirectory("platter-art-test").toFile()
        try {
            val img = BufferedImage(120, 80, BufferedImage.TYPE_INT_RGB)
            val g = img.createGraphics()
            g.color = Color(220, 48, 92)
            g.fillRect(0, 0, 120, 48)
            g.color = Color(24, 36, 78)
            g.fillRect(0, 48, 120, 32)
            g.dispose()

            val pngFile = File(tempDir, "cover.png")
            ImageIO.write(img, "png", pngFile)

            val jpeg = DesktopImageHelper.decodeCenteredSquareJpeg(pngFile, maxSizePx = 64)
            val decodedSquare = ImageIO.read(jpeg.inputStream())
            assertEquals(64, decodedSquare.width)
            assertEquals(64, decodedSquare.height)

            val (primary, secondary) = DesktopCoverAccentExtractor.extractPaletteColorsFromImageBytes(
                pngFile.readBytes(),
            )
            assertNotNull("Primary accent color should be extracted", primary)
            assertNotNull("Secondary accent color should be extracted", secondary)

            val brightRgba = ByteArray(16 * 4) { idx -> if (idx % 4 == 3) 0xFF.toByte() else 0xF0.toByte() }
            val brightPalette = DesktopCoverAccentExtractor.extractPaletteFromRgba(brightRgba, 16)
            assertTrue("Bright pastel RGBA cover should be detected as light", brightPalette.isLightCover == true)

            val darkRgba = ByteArray(16 * 4) { idx -> if (idx % 4 == 3) 0xFF.toByte() else 0x16.toByte() }
            val darkPalette = DesktopCoverAccentExtractor.extractPaletteFromRgba(darkRgba, 16)
            assertTrue("Dark RGBA cover should be detected as dark", darkPalette.isLightCover == false)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `DesktopRecapExporter renders valid 1080x1380 PNG poster`() {
        val recap = ListeningRecap(
            period = PlayStatsPeriod.MONTH,
            periodRangeLabel = "2026-11",
            totalPlays = 142,
            estimatedMinutes = 510,
            uniqueTracks = 48,
            uniqueArtists = 19,
            activeDays = 21,
            peakMonth = null,
            monthlyActivity = emptyList(),
            timeOfDayVibe = TimeOfDayVibe.EVENING,
            topTracks = listOf(
                RecapTrackEntry(
                    rank = 1,
                    trackId = "t1",
                    title = "Vinyl Dreams",
                    artists = "Platter Ensemble",
                    coverUrl = null,
                    plays = 28,
                    durationMs = 215_000L,
                    isPersonalTop = true,
                    track = null,
                ),
            ),
            topArtists = listOf(
                RecapArtistEntry(
                    rank = 1,
                    artistId = 101L,
                    name = "Platter Ensemble",
                    coverUrl = null,
                    weightedStreams = 42.5,
                    sharePercent = 30,
                    monthlyBuckets = emptyList(),
                ),
            ),
        )

        val png = DesktopRecapExporter.renderRecapPosterPng(
            recap = recap,
            strings = resolveStrings(AppLanguage.RUSSIAN),
            coverImage = null,
            bgColor = 0xFF121318.toInt(),
            surfaceColor = 0xFF1C1E26.toInt(),
            surfaceVariantColor = 0xFF282B36.toInt(),
            primaryColor = 0xFF4FE3A8.toInt(),
            onPrimaryColor = 0xFF0A1F16.toInt(),
            onSurfaceColor = 0xFFF2F4F8.toInt(),
            mutedColor = 0xFF9AA0AE.toInt(),
            outlineColor = 0xFF3A3F4E.toInt(),
            vinylBodyColor = 0xFF14151A.toInt(),
        )
        assertTrue("Expected substantial PNG output, got ${png.size} bytes", png.size > 10_000)
        // PNG magic bytes: 89 50 4E 47
        assertEquals(0x89.toByte(), png[0])
        assertEquals('P'.code.toByte(), png[1])
        assertEquals('N'.code.toByte(), png[2])
        assertEquals('G'.code.toByte(), png[3])
    }

    @Test
    fun `Room desktop SQLite database reads and writes tracks reliably`() = runBlocking {
        val tempDir = Files.createTempDirectory("platter-db-test").toFile()
        try {
            val db = createDesktopPlatterDatabase(File(tempDir, "platter_cache.db"))
            try {
                val track = TrackEntity(
                    id = "trk_900",
                    albumId = "alb_1",
                    title = "Side A Groove",
                    artists = "Desktop Trio",
                    albumTitle = "Multiplatform LP",
                    durationMs = 198_000L,
                    coverUri = null,
                    isLiked = true,
                    isDisliked = false,
                    available = true,
                    updatedAtMs = System.currentTimeMillis(),
                )
                db.dao().upsertTracks(listOf(track))
                val loaded = db.dao().getTrackById("trk_900")
                assertNotNull(loaded)
                assertEquals("Side A Groove", loaded?.title)
                assertEquals("Desktop Trio", loaded?.artists)
                assertEquals(true, loaded?.isLiked)
            } finally {
                db.close()
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `DesktopLocalAudioProvider scans tagged local audio via jaudiotagger when ffmpeg tool is present`() {
        val ffmpeg = File("/usr/bin/ffmpeg")
        if (!ffmpeg.isFile) return

        val tempDir = Files.createTempDirectory("platter-tag-test").toFile()
        try {
            val musicDir = File(tempDir, "Music").apply { mkdirs() }
            val outMp3 = File(musicDir, "track_test.mp3")
            val proc = ProcessBuilder(
                ffmpeg.absolutePath,
                "-y",
                "-f", "lavfi",
                "-i", "sine=frequency=440:duration=1.2",
                "-metadata", "title=Midnight Platter",
                "-metadata", "artist=The Vinylists",
                "-metadata", "album=Desktop Sessions",
                outMp3.absolutePath,
            ).redirectErrorStream(true).start()
            val exited = proc.waitFor(10, TimeUnit.SECONDS)
            if (!exited || proc.exitValue() != 0 || !outMp3.isFile) return

            val paths = DesktopPlatformPaths(
                configDir = File(tempDir, "cfg"),
                filesDir = File(tempDir, "data"),
                cacheDir = File(tempDir, "cache"),
            )
            val provider = DesktopLocalAudioProvider(
                paths = paths,
                customFoldersProvider = { listOf(musicDir.absolutePath) },
                defaultDirsProvider = { emptyList() },
            )
            val tracks = provider.scanDirectories(minDurationMs = 500L)
            assertEquals(1, tracks.size)
            assertEquals("Midnight Platter", tracks[0].title)
            assertEquals("The Vinylists", tracks[0].artists)
            assertEquals("Desktop Sessions", tracks[0].albumTitle)
            assertTrue(tracks[0].durationMs in 900L..1500L)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `DesktopMprisController exports MPRIS2 properties on Linux session D-Bus when available`() {
        val busAddr = System.getenv("DBUS_SESSION_BUS_ADDRESS")
        val dbusSend = File("/usr/bin/dbus-send")
        if (!DesktopOs.isLinux || busAddr.isNullOrBlank() || !dbusSend.isFile) return

        val tempDir = Files.createTempDirectory("platter-mpris-test").toFile()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val backend = DesktopPlaybackBackend(tempDir, OkHttpClient(), ScrubAudioBuffer())
        val mpris = DesktopMprisController(
            scope = scope,
            backend = backend,
            controllerProvider = { null },
            onRaiseWindow = {},
            onQuitApp = {},
            onOpenUri = {},
        )
        try {
            backend.setMediaItem(
                mediaId = "mpris_1",
                url = "http://localhost/none.mp3",
                title = "MPRIS Test Song",
                artist = "Platter Artist",
                album = "Platter Album",
                artworkUrl = null,
            )
            backend.syncTrackState(isLiked = true, isDisliked = false, hasNext = true, hasPrev = false)
            assertTrue("Expected DesktopMprisController.start() to register on session D-Bus", mpris.start())

            val proc = ProcessBuilder(
                dbusSend.absolutePath,
                "--session",
                "--print-reply",
                "--dest=${DesktopMprisController.BUS_NAME}",
                DesktopMprisController.OBJECT_PATH,
                "org.freedesktop.DBus.Properties.GetAll",
                "string:${DesktopMprisController.IFACE_PLAYER}",
            ).redirectErrorStream(true).start()
            val finished = proc.waitFor(5, TimeUnit.SECONDS)
            val out = proc.inputStream.bufferedReader().readText()
            assertTrue("dbus-send timed out", finished)
            assertEquals("dbus-send failed: $out", 0, proc.exitValue())
            assertTrue("Missing MPRIS title in reply: $out", out.contains("MPRIS Test Song"))
            assertTrue("Missing MPRIS artist in reply: $out", out.contains("Platter Artist"))
        } finally {
            mpris.close()
            backend.release()
            scope.cancel()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `DesktopLinuxTray encodes big-endian ARGB32 icon bytes and registers SNI plus dbusmenu when watcher is live`() {
        val img = BufferedImage(2, 1, BufferedImage.TYPE_INT_ARGB).apply {
            setRGB(0, 0, 0x80112233.toInt())
            setRGB(1, 0, 0xFF445566.toInt())
        }
        val bytes = DesktopLinuxTray.bufferedImageToArgbBytes(img)
        assertEquals(
            listOf(0x80, 0x11, 0x22, 0x33, 0xFF, 0x44, 0x55, 0x66).map { it.toByte() },
            bytes.toList(),
        )

        val dbusSend = File("/usr/bin/dbus-send")
        if (!DesktopOs.isLinux || !dbusSend.canExecute() || System.getenv("DBUS_SESSION_BUS_ADDRESS").isNullOrBlank()) {
            return
        }
        val exitSignal = CountDownLatch(1)
        val activateSignal = CountDownLatch(1)
        val tray = DesktopLinuxTray(
            icons = listOf(BufferedImage(24, 24, BufferedImage.TYPE_INT_ARGB)),
            callbacks = object : LinuxTrayCallbacks {
                override fun onShowOrToggleWindow() { activateSignal.countDown() }
                override fun onTogglePlayPause() = Unit
                override fun onNextTrack() = Unit
                override fun onPrevTrack() = Unit
                override fun onToggleLike() = Unit
                override fun onExit() { exitSignal.countDown() }
            },
        )
        try {
            val watcherCheck = ProcessBuilder(
                dbusSend.absolutePath,
                "--session",
                "--print-reply",
                "--dest=org.freedesktop.DBus",
                "/org/freedesktop/DBus",
                "org.freedesktop.DBus.NameHasOwner",
                "string:org.kde.StatusNotifierWatcher",
            ).redirectErrorStream(true).start()
            watcherCheck.waitFor(3, TimeUnit.SECONDS)
            val watcherLive = watcherCheck.inputStream.bufferedReader().readText().contains("boolean true")
            val started = tray.start()
            if (!watcherLive && !started) return // No StatusNotifierWatcher in headless CI
            assertTrue("DesktopLinuxTray.start() failed despite live watcher: ${tray.lastStartError}", started)
            tray.updateState(LinuxTrayMenuState(windowVisible = false, nowPlayingLabel = "Song — Artist", exitLabel = "Quit"))

            val destName = tray.registeredBusName ?: error("Missing registered SNI bus name")
            // Inspect StatusNotifierItem properties & Menu GetLayout directly over D-Bus
            val propsProc = ProcessBuilder(
                dbusSend.absolutePath,
                "--session",
                "--print-reply",
                "--dest=$destName",
                "/StatusNotifierItem",
                "org.freedesktop.DBus.Properties.GetAll",
                "string:org.kde.StatusNotifierItem",
            ).redirectErrorStream(true).start()
            assertTrue(propsProc.waitFor(5, TimeUnit.SECONDS))
            val propsOut = propsProc.inputStream.bufferedReader().readText()
            assertEquals("SNI GetAll failed: $propsOut", 0, propsProc.exitValue())
            assertTrue("Missing /MenuBar in SNI props: $propsOut", propsOut.contains("/MenuBar"))

            val menuProc = ProcessBuilder(
                dbusSend.absolutePath,
                "--session",
                "--print-reply",
                "--dest=$destName",
                "/MenuBar",
                "com.canonical.dbusmenu.GetLayout",
                "int32:0",
                "int32:-1",
                "array:string:",
            ).redirectErrorStream(true).start()
            assertTrue(menuProc.waitFor(5, TimeUnit.SECONDS))
            val menuOut = menuProc.inputStream.bufferedReader().readText()
            assertEquals("Menu GetLayout failed: $menuOut", 0, menuProc.exitValue())
            assertTrue("Missing Exit label in dbusmenu: $menuOut", menuOut.contains("Quit"))

            val exitProc = ProcessBuilder(
                dbusSend.absolutePath,
                "--session",
                "--print-reply",
                "--dest=$destName",
                "/MenuBar",
                "com.canonical.dbusmenu.Event",
                "int32:9",
                "string:clicked",
                "variant:string:",
                "uint32:0",
            ).redirectErrorStream(true).start()
            assertTrue(exitProc.waitFor(5, TimeUnit.SECONDS))
            assertEquals(0, exitProc.exitValue())
            assertTrue("Expected Exit menu item callback to invoke onExit()", exitSignal.await(2, TimeUnit.SECONDS))
        } finally {
            tray.close()
        }
    }

    @Test
    fun `selectLinuxUpdateCandidates prioritizes native package format matching running install`() {
        assertEquals(
            ".appimage",
            selectLinuxUpdateCandidates(
                appImageEnv = "/home/user/Apps/Platter.AppImage",
                isRpmInstalled = true,
                isDebInstalled = false,
                isFedoraOrRhelHost = true,
                isDebianHost = false,
            ).first(),
        )
        assertEquals(
            ".rpm",
            selectLinuxUpdateCandidates(
                appImageEnv = null,
                isRpmInstalled = true,
                isDebInstalled = false,
                isFedoraOrRhelHost = true,
                isDebianHost = false,
            ).first(),
        )
        assertEquals(
            ".deb",
            selectLinuxUpdateCandidates(
                appImageEnv = null,
                isRpmInstalled = false,
                isDebInstalled = true,
                isFedoraOrRhelHost = false,
                isDebianHost = true,
            ).first(),
        )
        assertEquals(
            ".rpm",
            selectLinuxUpdateCandidates(
                appImageEnv = null,
                isRpmInstalled = false,
                isDebInstalled = false,
                isFedoraOrRhelHost = true,
                isDebianHost = false,
            ).first(),
        )
    }
}
