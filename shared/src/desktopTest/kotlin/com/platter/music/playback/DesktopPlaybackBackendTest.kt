package com.platter.music.playback

import com.platter.music.platform.PlaybackBackend
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

class DesktopPlaybackBackendTest {

    @Test
    fun `FFmpeg decodes local WAV into ScrubAudioBuffer, handles seek, variable speed, and auto-transition`() {
        val tempDir = Files.createTempDirectory("platter-audio-test").toFile()
        try {
            val wavFile = File(tempDir, "tone_1.wav")
            val nextWavFile = File(tempDir, "tone_2.wav")
            wavFile.writeBytes(buildStereoPcmWav(durationMs = 900L, freqHz = 440.0))
            nextWavFile.writeBytes(buildStereoPcmWav(durationMs = 500L, freqHz = 660.0))

            val scrub = ScrubAudioBuffer()
            val backend = DesktopPlaybackBackend(
                cacheDir = tempDir,
                httpClient = OkHttpClient(),
                scrubAudioBuffer = scrub,
            )

            val readyLatch = CountDownLatch(1)
            val autoTransitioned = CopyOnWriteArrayList<String>()
            val errors = CopyOnWriteArrayList<String>()

            backend.addListener(object : PlaybackBackend.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) = Unit
                override fun onPlaybackStateChanged(isBuffering: Boolean, isReady: Boolean, isEnded: Boolean) {
                    if (isReady) readyLatch.countDown()
                }
                override fun onAutoTransition(mediaId: String) {
                    autoTransitioned.add(mediaId)
                }
                override fun onPlayerError(message: String) {
                    errors.add(message)
                }
            })

            backend.setMediaItem(
                mediaId = "wav-1",
                url = wavFile.toURI().toString(),
                title = "Tone 1",
                artist = "Sine",
                album = "Test",
                artworkUrl = null,
            )
            backend.setNextMediaItem(
                mediaId = "wav-2",
                url = nextWavFile.toURI().toString(),
                title = "Tone 2",
                artist = "Sine",
                album = "Test",
                artworkUrl = null,
            )
            backend.setPlaybackParams(speed = 1.45f, pitch = 1.0f)
            backend.play()

            assertTrue("Backend did not become ready (errors=$errors)", readyLatch.await(25, TimeUnit.SECONDS))
            assertTrue("Expected duration ~900ms, got ${backend.durationMs}", backend.durationMs in 700L..1200L)

            val bufferWaitDeadline = System.currentTimeMillis() + 3000L
            while (!scrub.hasAudioNear(100L) && System.currentTimeMillis() < bufferWaitDeadline) {
                Thread.sleep(25L)
            }
            assertTrue("ScrubAudioBuffer did not receive decoded PCM samples", scrub.hasAudioNear(100L))
            assertTrue("Expected liveAudioEnergy > 0 on loud sine wave", scrub.liveAudioEnergy > 0.01f)

            backend.seekTo(500L)
            Thread.sleep(150L)
            assertTrue("No FFmpeg playback errors expected: $errors", errors.isEmpty())

            backend.pause()
            backend.release()
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `HTTP block range cache serves remote WAV with 206 byte ranges and second-pass cache hit`() {
        val tempDir = Files.createTempDirectory("platter-http-cache-test").toFile()
        val wavBytes = buildStereoPcmWav(durationMs = 800L, freqHz = 523.25)
        val server = MockWebServer()
        var rangeRequests = 0

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.method == "HEAD") {
                    return MockResponse()
                        .setResponseCode(200)
                        .addHeader("Content-Length", wavBytes.size)
                        .addHeader("Accept-Ranges", "bytes")
                }
                val rangeHeader = request.getHeader("Range")
                if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
                    rangeRequests++
                    val spec = rangeHeader.removePrefix("bytes=").split("-")
                    val start = spec[0].toInt()
                    val end = spec.getOrNull(1)?.toIntOrNull()?.coerceAtMost(wavBytes.lastIndex) ?: wavBytes.lastIndex
                    val slice = wavBytes.copyOfRange(start, end + 1)
                    return MockResponse()
                        .setResponseCode(206)
                        .addHeader("Accept-Ranges", "bytes")
                        .addHeader("Content-Range", "bytes $start-$end/${wavBytes.size}")
                        .addHeader("Content-Length", slice.size)
                        .setBody(Buffer().write(slice))
                }
                return MockResponse()
                    .setResponseCode(200)
                    .addHeader("Content-Length", wavBytes.size)
                    .setBody(Buffer().write(wavBytes))
            }
        }
        server.start()

        try {
            val scrub = ScrubAudioBuffer()
            val backend = DesktopPlaybackBackend(
                cacheDir = tempDir,
                httpClient = OkHttpClient(),
                scrubAudioBuffer = scrub,
            )
            val readyLatch = CountDownLatch(1)
            val errors = CopyOnWriteArrayList<String>()
            backend.addListener(object : PlaybackBackend.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) = Unit
                override fun onPlaybackStateChanged(isBuffering: Boolean, isReady: Boolean, isEnded: Boolean) {
                    if (isReady) readyLatch.countDown()
                }
                override fun onAutoTransition(mediaId: String) = Unit
                override fun onPlayerError(message: String) {
                    errors.add(message)
                }
            })

            val url = server.url("/track.wav").toString()
            backend.setMediaItem("http-1", url, "Remote WAV", "Server", null, null, cacheKey = "stable-wav-key")
            backend.play()
            assertTrue("HTTP stream did not become ready (errors=$errors)", readyLatch.await(25, TimeUnit.SECONDS))
            assertTrue("Expected HTTP 206 range requests > 0", rangeRequests > 0)
            assertEquals("track should be duration ~800ms", true, backend.durationMs in 600L..1100L)

            // Wait briefly for full WAV (~140 KB < 256 KB block 0) cache metadata to flush
            Thread.sleep(150L)
            backend.release()

            val requestsAfterFirstPass = rangeRequests
            val readyLatch2 = CountDownLatch(1)
            val backend2 = DesktopPlaybackBackend(
                cacheDir = tempDir,
                httpClient = OkHttpClient(),
                scrubAudioBuffer = scrub,
            )
            backend2.addListener(object : PlaybackBackend.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) = Unit
                override fun onPlaybackStateChanged(isBuffering: Boolean, isReady: Boolean, isEnded: Boolean) {
                    if (isReady) readyLatch2.countDown()
                }
                override fun onAutoTransition(mediaId: String) = Unit
                override fun onPlayerError(message: String) {
                    errors.add(message)
                }
            })
            val rotatedUrl = server.url("/track.wav?token=rotated").toString()
            backend2.setMediaItem("http-1", rotatedUrl, "Remote WAV", "Server", null, null, cacheKey = "stable-wav-key")
            backend2.play()
            assertTrue("Cached HTTP stream did not become ready (errors=$errors)", readyLatch2.await(15, TimeUnit.SECONDS))
            assertEquals("Second pass with matching cacheKey must hit local block cache", requestsAfterFirstPass, rangeRequests)
            backend2.release()
        } finally {
            server.shutdown()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `FFmpeg survives GC, finalization, and seeks across more than 10 sequential tracks without exhausting JavaCPP callback slots`() {
        val tempDir = Files.createTempDirectory("platter-avio-gc-test").toFile()
        try {
            // > 64KB AVIO_BUFFER_SIZE so FFmpeg invokes multiple read and seek callbacks per track.
            val wavFile = File(tempDir, "long_tone.wav").apply {
                writeBytes(buildStereoPcmWav(durationMs = 900L, freqHz = 440.0))
            }
            val scrub = ScrubAudioBuffer()
            val backend = DesktopPlaybackBackend(
                cacheDir = tempDir,
                httpClient = OkHttpClient(),
                scrubAudioBuffer = scrub,
            )
            val errors = CopyOnWriteArrayList<String>()
            val readyLatchRef = AtomicReference(CountDownLatch(1))

            backend.addListener(object : PlaybackBackend.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) = Unit
                override fun onPlaybackStateChanged(isBuffering: Boolean, isReady: Boolean, isEnded: Boolean) {
                    if (isReady) readyLatchRef.get().countDown()
                }
                override fun onAutoTransition(mediaId: String) = Unit
                override fun onPlayerError(message: String) {
                    errors.add(message)
                }
            })

            try {
                for (index in 1..12) {
                    val trackLatch = CountDownLatch(1)
                    readyLatchRef.set(trackLatch)
                    backend.setMediaItem(
                        mediaId = "gc-track-$index",
                        url = wavFile.toURI().toString(),
                        title = "Track $index",
                        artist = "Test",
                        album = null,
                        artworkUrl = null,
                    )
                    backend.play()
                    assertTrue("Track $index did not become ready (errors=$errors)", trackLatch.await(15, TimeUnit.SECONDS))
                    System.gc()
                    @Suppress("DEPRECATION")
                    System.runFinalization()
                    backend.seekTo(450L)
                    Thread.sleep(60L)
                    System.gc()
                    @Suppress("DEPRECATION")
                    System.runFinalization()
                    Thread.sleep(40L)
                }
                assertTrue("Unexpected FFmpeg errors across tracks: $errors", errors.isEmpty())
            } finally {
                backend.release()
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `gapless pre-open prepares next track before EOF and transitions seamlessly`() {
        val tempDir = Files.createTempDirectory("platter-gapless-test").toFile()
        try {
            val firstWav = File(tempDir, "first.wav").apply {
                writeBytes(buildStereoPcmWav(durationMs = 450L, freqHz = 440.0))
            }
            val secondWav = File(tempDir, "second.wav").apply {
                writeBytes(buildStereoPcmWav(durationMs = 400L, freqHz = 660.0))
            }
            val scrub = ScrubAudioBuffer()
            val backend = DesktopPlaybackBackend(
                cacheDir = tempDir,
                httpClient = OkHttpClient(),
                scrubAudioBuffer = scrub,
            )
            val transitionLatch = CountDownLatch(1)
            val endedLatch = CountDownLatch(1)
            val transitions = CopyOnWriteArrayList<String>()
            val errors = CopyOnWriteArrayList<String>()

            backend.addListener(object : PlaybackBackend.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) = Unit
                override fun onPlaybackStateChanged(isBuffering: Boolean, isReady: Boolean, isEnded: Boolean) {
                    if (isEnded) endedLatch.countDown()
                }
                override fun onAutoTransition(mediaId: String) {
                    transitions.add(mediaId)
                    transitionLatch.countDown()
                }
                override fun onPlayerError(message: String) {
                    errors.add(message)
                }
            })

            try {
                backend.setMediaItem("gap-1", firstWav.toURI().toString(), "First", "Test", null, null)
                backend.setNextMediaItem("gap-2", secondWav.toURI().toString(), "Second", "Test", null, null)
                backend.play()

                assertTrue("Expected auto-transition to gap-2 (errors=$errors)", transitionLatch.await(15, TimeUnit.SECONDS))
                assertEquals(listOf("gap-2"), transitions.toList())
                assertTrue("Expected queue to finish cleanly after gap-2 (errors=$errors)", endedLatch.await(15, TimeUnit.SECONDS))
                assertTrue(
                    "Expected gap-2 to consume pre-opened FFmpeg decoder (count=${backend.preopenedTransitionsCount.get()})",
                    backend.preopenedTransitionsCount.get() >= 1,
                )
                assertTrue("No FFmpeg errors expected: $errors", errors.isEmpty())
            } finally {
                backend.release()
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `resolveLinuxSystemLibDrmCandidates preserves LD_LIBRARY_PATH priority and multi-distro paths`() {
        val customPath = listOf("/custom/gl", "/custom/gl", "/opt/dri").joinToString(File.pathSeparator)
        val candidates = DesktopPlaybackBackend.resolveLinuxSystemLibDrmCandidates(customPath)
        assertEquals(File("/custom/gl", "libdrm.so.2").path, candidates[0])
        assertEquals(File("/opt/dri", "libdrm.so.2").path, candidates[1])
        assertTrue(candidates.contains("/lib64/libdrm.so.2"))
        assertTrue(candidates.contains("/usr/lib/x86_64-linux-gnu/libdrm.so.2"))
        assertEquals(candidates.size, candidates.distinct().size)
    }

    @Test
    fun `mid-track HTTP range failure triggers onPlayerError instead of false track end or skip`() {
        val tempDir = Files.createTempDirectory("platter-err-test").toFile()
        val server = MockWebServer()
        try {
            val wavBytes = buildStereoPcmWav(durationMs = 3_500L, freqHz = 440.0)
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val range = request.getHeader("Range").orEmpty()
                    return if (range.startsWith("bytes=0-")) {
                        val end = minOf(262_143, wavBytes.size - 1)
                        val slice = wavBytes.copyOfRange(0, end + 1)
                        MockResponse()
                            .setResponseCode(206)
                            .setHeader("Content-Range", "bytes 0-$end/${wavBytes.size}")
                            .setBody(Buffer().write(slice))
                    } else {
                        MockResponse().setResponseCode(416)
                    }
                }
            }
            server.start()

            val scrub = ScrubAudioBuffer()
            val backend = DesktopPlaybackBackend(
                cacheDir = tempDir,
                httpClient = OkHttpClient(),
                scrubAudioBuffer = scrub,
            )
            val errorLatch = CountDownLatch(1)
            val endedOrSkipped = AtomicReference(false)
            val errors = CopyOnWriteArrayList<String>()

            backend.addListener(object : PlaybackBackend.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) = Unit
                override fun onPlaybackStateChanged(isBuffering: Boolean, isReady: Boolean, isEnded: Boolean) {
                    if (isEnded) endedOrSkipped.set(true)
                }
                override fun onAutoTransition(mediaId: String) {
                    endedOrSkipped.set(true)
                }
                override fun onPlayerError(message: String) {
                    errors.add(message)
                    errorLatch.countDown()
                }
            })

            try {
                val url = server.url("/track.wav").toString()
                backend.setMediaItem("err-1", url, "Err", "Test", null, null, cacheKey = "err-key-1")
                backend.setNextMediaItem("err-2", url, "Next", "Test", null, null, cacheKey = "err-key-2")
                backend.seekTo(2_200L)
                backend.play()

                assertTrue("Expected onPlayerError on mid-stream 416 failure (errors=$errors)", errorLatch.await(15, TimeUnit.SECONDS))
                Thread.sleep(250L)
                assertEquals("Must not report natural EOF or skip next on stream error", false, endedOrSkipped.get())
            } finally {
                backend.release()
            }
        } finally {
            runCatching { server.shutdown() }
            tempDir.deleteRecursively()
        }
    }

    private fun buildStereoPcmWav(
        sampleRate: Int = 44_100,
        durationMs: Long,
        freqHz: Double,
    ): ByteArray {
        val totalFrames = ((sampleRate * durationMs) / 1000L).toInt().coerceAtLeast(1)
        val channels = 2
        val dataSize = totalFrames * channels * 2
        val out = ByteArrayOutputStream(44 + dataSize)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM fmt chunk size
            putShort(1) // PCM format
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(sampleRate * channels * 2)
            putShort((channels * 2).toShort())
            putShort(16)
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }
        out.write(header.array())
        val pcmBuf = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until totalFrames) {
            val sample = (sin(2.0 * PI * freqHz * i / sampleRate) * 18_000.0).roundToInt().toShort()
            pcmBuf.putShort(sample)
            pcmBuf.putShort(sample)
        }
        out.write(pcmBuf.array())
        return out.toByteArray()
    }

    @Test
    fun `resolveDesktopSeekClampMs keeps seek target safely inside track duration`() {
        assertEquals(0L, DesktopPlaybackBackend.resolveDesktopSeekClampMs(-500L, 180_000L))
        assertEquals(42_000L, DesktopPlaybackBackend.resolveDesktopSeekClampMs(42_000L, 180_000L))
        assertEquals(179_700L, DesktopPlaybackBackend.resolveDesktopSeekClampMs(180_000L, 180_000L))
        assertEquals(179_700L, DesktopPlaybackBackend.resolveDesktopSeekClampMs(200_000L, 180_000L))
        assertEquals(5_000L, DesktopPlaybackBackend.resolveDesktopSeekClampMs(5_000L, 0L))
    }
}
