package com.platter.music

import com.platter.music.data.api.toCloudPlaybackDto
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.RepeatMode
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.WaveTuning
import com.platter.music.domain.model.formatYandexCoverUrl
import com.platter.music.domain.model.normalizeYandexCoverSize
import com.platter.music.playback.AudioRhythmAnalyzer
import com.platter.music.playback.AudioRhythmSnapshot
import com.platter.music.playback.PlayerState
import com.platter.music.playback.QueueOrderAction
import com.platter.music.playback.buildWavePlayedIds
import com.platter.music.playback.buildWaveRecoveryAttempts
import com.platter.music.playback.computeQueueOrderTransition
import com.platter.music.playback.computeQueueWithAddToQueue
import com.platter.music.playback.computeQueueWithMovedIndex
import com.platter.music.playback.computeQueueWithPlayNext
import com.platter.music.playback.computeReversedQueue
import com.platter.music.playback.computeShuffledQueueKeepingCurrent
import com.platter.music.playback.filterFreshWaveTracks
import com.platter.music.playback.resolveWaveContinuationSpec
import com.platter.music.ui.components.DiscMedalStyle
import com.platter.music.ui.components.buildEngravingRingText
import com.platter.music.ui.components.buildEngravingRingUnit
import com.platter.music.ui.components.resolveDiscMedalStyle
import com.platter.music.ui.components.resolveEngravingPalette
import com.platter.music.ui.components.sampleOrbitalRibbonDisplacement
import com.platter.music.ui.resolveSwipeTransitionPhase
import com.platter.music.ui.player.TonearmGeometry
import com.platter.music.ui.player.VisibleDragSlot
import com.platter.music.ui.player.buildQueueDragEntries
import com.platter.music.ui.components.computeCardStackTransform
import com.platter.music.ui.player.buildQueueStripItems
import com.platter.music.ui.player.computeCenteredQueueStripScrollTarget
import com.platter.music.ui.player.computeEdgeAutoScrollSpeedPx
import com.platter.music.ui.player.isTrackRowCurrent
import com.platter.music.ui.player.resolveDragSwapTargetIndex
import com.platter.music.ui.player.resolveUpcomingQueueMoveIndices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueModesTest {
    private fun sampleQueue(): List<Track> = listOf(
        Track(id = "1", title = "T1", artists = "A1"),
        Track(id = "2", title = "T2", artists = "A2"),
        Track(id = "3", title = "T3", artists = "A3"),
    )

    @Test
    fun `upcomingTracks stops at queue end when repeat is OFF`() {
        val state = PlayerState(
            queue = sampleQueue(),
            currentIndex = 1,
            repeatMode = RepeatMode.OFF,
        )
        assertTrue(state.hasNextTrack)
        assertTrue(state.hasPrevTrack)
        assertEquals(listOf(2 to "3"), state.upcomingTracks(5).map { it.first to it.second.id })

        val atEnd = state.copy(currentIndex = 2)
        assertTrue(atEnd.hasNextTrack)
        assertEquals(null, atEnd.nextTrackIndex())
        assertTrue(atEnd.upcomingTracks(5).isEmpty())
    }

    @Test
    fun `upcomingTracks wraps around when repeat is ALL without duplicating current`() {
        val state = PlayerState(
            queue = sampleQueue(),
            currentIndex = 2,
            repeatMode = RepeatMode.ALL,
        )
        assertTrue(state.hasNextTrack)
        assertTrue(state.hasPrevTrack)
        assertEquals(0, state.nextTrackIndex())
        assertEquals(1, state.prevTrackIndex())
        assertEquals(
            listOf(0 to "1", 1 to "2"),
            state.upcomingTracks(5).map { it.first to it.second.id },
        )
    }

    @Test
    fun `playNext inserts directly after currentIndex and addToQueue appends at end`() {
        val inserted = Track(id = "99", title = "Next", artists = "A99")
        val (nextQ, idx1) = computeQueueWithPlayNext(sampleQueue(), currentIndex = 0, track = inserted)
        assertEquals(0, idx1)
        assertEquals(listOf("1", "99", "2", "3"), nextQ.map { it.id })

        val appended = Track(id = "100", title = "Last", artists = "A100")
        val (appendedQ, idx2) = computeQueueWithAddToQueue(nextQ, currentIndex = 1, track = appended)
        assertEquals(1, idx2)
        assertEquals(listOf("1", "99", "2", "3", "100"), appendedQ.map { it.id })
    }

    @Test
    fun `normalizeYandexCoverSize snaps invalid sizes to CDN-supported dimensions`() {
        assertEquals(300, normalizeYandexCoverSize(240))
        assertEquals(200, normalizeYandexCoverSize(160))
        assertEquals(
            "https://avatars.yandex.net/get-music-content/1/2/300x300",
            formatYandexCoverUrl("avatars.yandex.net/get-music-content/1/2/%%", 240),
        )
        assertEquals(
            "content://media/external/audio/albumart/9",
            formatYandexCoverUrl("content://media/external/audio/albumart/9", 240),
        )
    }

    @Test
    fun `wave mode always exposes hasNextTrack at end of batch and caps played ids`() {
        val waveCrate = Crate(id = "crate_my_wave", type = CrateType.MY_WAVE, title = "My Wave")
        val waveAtEnd = PlayerState(
            activeCrate = waveCrate,
            queue = sampleQueue(),
            currentIndex = 2,
        )
        assertTrue(waveAtEnd.hasNextTrack)

        val largeQueue = (1..45).map { idx -> Track(id = "t$idx", albumId = "a$idx", title = "T$idx", artists = "A") }
        val playedIds = buildWavePlayedIds(largeQueue, setOf("ex1:1", "ex2:2"), maxCount = 30)
        assertEquals(30, playedIds.size)
        assertEquals("t45:a45", playedIds.last())

        val incoming = listOf(
            Track(id = "2", title = "DupExisting", artists = "A"),
            Track(id = "9", albumId = "99", title = "Excluded", artists = "A"),
            Track(id = "10", albumId = "100", title = "Fresh", artists = "A"),
            Track(id = "10", albumId = "100", title = "FreshDup", artists = "A"),
        )
        val fresh = filterFreshWaveTracks(incoming, sampleQueue(), setOf("9:99"))
        assertEquals(listOf("10"), fresh.map { it.id })
    }

    @Test
    fun `computeQueueWithMovedIndex reorders tracks and updates currentIndex accurately`() {
        val q = sampleQueue() + Track(id = "4", title = "T4", artists = "A4")

        val (q1, idx1) = computeQueueWithMovedIndex(q, currentIndex = 1, fromIndex = 1, toIndex = 3)
        assertEquals(listOf("1", "3", "4", "2"), q1.map { it.id })
        assertEquals(3, idx1)

        val (q2, idx2) = computeQueueWithMovedIndex(q1, currentIndex = 3, fromIndex = 0, toIndex = 3)
        assertEquals(listOf("3", "4", "2", "1"), q2.map { it.id })
        assertEquals(2, idx2)

        val (q3, idx3) = computeQueueWithMovedIndex(q2, currentIndex = 2, fromIndex = 3, toIndex = 1)
        assertEquals(listOf("3", "1", "4", "2"), q3.map { it.id })
        assertEquals(3, idx3)
    }

    @Test
    fun `buildWaveRecoveryAttempts cascades through clean queue, track seed, and default wave`() {
        val attempts = buildWaveRecoveryAttempts(
            primarySeeds = listOf("album:555"),
            playedIds = listOf("1:555", "2:555"),
            currentTrackCompositeId = "99:777",
            fallbackWaveSeeds = listOf("user:onyourwave"),
        )
        assertEquals(
            listOf(
                listOf("album:555") to listOf("1:555", "2:555"),
                listOf("album:555") to emptyList(),
                listOf("track:99") to listOf("1:555", "2:555"),
                listOf("track:99") to emptyList(),
                listOf("user:onyourwave") to listOf("1:555", "2:555"),
                listOf("user:onyourwave") to emptyList(),
            ),
            attempts,
        )
    }

    @Test
    fun `resolveDiscMedalStyle distinguishes gold, silver, diamond, and plain discs`() {
        assertEquals(DiscMedalStyle.GOLD, resolveDiscMedalStyle(isPopular = true, isPersonalTop = false))
        assertEquals(DiscMedalStyle.SILVER, resolveDiscMedalStyle(isPopular = false, isPersonalTop = true))
        assertEquals(DiscMedalStyle.DIAMOND, resolveDiscMedalStyle(isPopular = true, isPersonalTop = true))
        assertEquals(null, resolveDiscMedalStyle(isPopular = false, isPersonalTop = false))
    }

    @Test
    fun `resolveEngravingPalette uses white text on dark diamond and black text on light diamond`() {
        val (darkInk, _) = resolveEngravingPalette(
            medalStyle = DiscMedalStyle.DIAMOND,
            isDark = true,
        )
        val darkLuma = darkInk.red * 0.299f + darkInk.green * 0.587f + darkInk.blue * 0.114f
        assertTrue("Expected white diamond engraving on dark background, got luma=$darkLuma", darkLuma > 0.85f)

        val (lightInk, _) = resolveEngravingPalette(
            medalStyle = DiscMedalStyle.DIAMOND,
            isDark = false,
        )
        val lightLuma = lightInk.red * 0.299f + lightInk.green * 0.587f + lightInk.blue * 0.114f
        assertTrue("Expected black diamond engraving on light background, got luma=$lightLuma", lightLuma < 0.15f)
    }

    @Test
    fun `buildEngravingRingText formats only uppercase artist, track, and optional play count separated by stars`() {
        val text = buildEngravingRingText(artist = "Монеточка", title = "Атараксия")
        assertTrue(text.contains("МОНЕТОЧКА ★ АТАРАКСИЯ"))
        assertFalse(text.contains("♪"))
        assertFalse(text.contains("33"))
        assertFalse(text.contains("RPM", ignoreCase = true))
        assertFalse(text.contains("SPECIAL EDITION", ignoreCase = true))
        assertFalse(text.contains("TRACK 5", ignoreCase = true))

        assertEquals(
            "МОНЕТОЧКА ★ АТАРАКСИЯ ★ ♪ 42",
            buildEngravingRingUnit(artist = "Монеточка", title = "Атараксия", playCount = 42),
        )
        assertEquals(
            "РУДОЛЬФ СТРАУСОВ ★ НАВЕРНЯКА ★ ♪ 1.2K",
            buildEngravingRingUnit(artist = "Рудольф Страусов", title = "наверняка", playCount = 1234),
        )

        val truncated = buildEngravingRingText(
            artist = "Very Long Artist Name Exceeding Limit",
            title = "Also A Very Long Track Title Exceeding Limit",
        )
        assertTrue(truncated.contains("… ★ "))
        assertEquals("", buildEngravingRingText(artist = "   ", title = ""))
    }

    @Test
    fun `resolveDragSwapTargetIndex swaps across single or multiple visible midpoints and recovers offscreen items`() {
        val slots = listOf(
            VisibleDragSlot(index = 0, offset = 0, size = 100),
            VisibleDragSlot(index = 1, offset = 108, size = 100),
            VisibleDragSlot(index = 2, offset = 216, size = 100),
        )
        assertEquals(0, resolveDragSwapTargetIndex(currentIndex = 1, draggedMidY = 49f, itemCount = 3, visibleSlots = slots))
        assertEquals(2, resolveDragSwapTargetIndex(currentIndex = 1, draggedMidY = 267f, itemCount = 3, visibleSlots = slots))
        assertEquals(2, resolveDragSwapTargetIndex(currentIndex = 0, draggedMidY = 270f, itemCount = 3, visibleSlots = slots))
        assertEquals(null, resolveDragSwapTargetIndex(currentIndex = 1, draggedMidY = 158f, itemCount = 3, visibleSlots = slots))
        assertEquals(null, resolveDragSwapTargetIndex(currentIndex = 0, draggedMidY = -30f, itemCount = 3, visibleSlots = slots))
        assertEquals(null, resolveDragSwapTargetIndex(currentIndex = 2, draggedMidY = 350f, itemCount = 3, visibleSlots = slots))
        assertEquals(2, resolveDragSwapTargetIndex(currentIndex = 5, draggedMidY = 300f, itemCount = 6, visibleSlots = slots))
        assertEquals(0, resolveDragSwapTargetIndex(currentIndex = 5, draggedMidY = 20f, itemCount = 6, visibleSlots = slots))
    }

    @Test
    fun `computeEdgeAutoScrollSpeedPx and buildQueueDragEntries handle boundaries and duplicates`() {
        assertEquals(0f, computeEdgeAutoScrollSpeedPx(pointerY = 300f, viewportHeight = 600f, edgeZonePx = 80f, maxStepPx = 14f), 1e-4f)
        assertTrue(computeEdgeAutoScrollSpeedPx(pointerY = 20f, viewportHeight = 600f, edgeZonePx = 80f, maxStepPx = 14f) < 0f)
        assertTrue(computeEdgeAutoScrollSpeedPx(pointerY = 660f, viewportHeight = 600f, edgeZonePx = 80f, maxStepPx = 14f) > 14f)

        val entries = buildQueueDragEntries(
            sampleQueue() + Track(id = "1", title = "T1-dup", artists = "A1"),
        )
        assertEquals(listOf("1#0", "2#0", "3#0", "1#1"), entries.map { it.key })
    }

    @Test
    fun `hasNextTrack remains enabled at end of album or single track and resolves contextual wave seeds`() {
        val lastIdxState = PlayerState(
            activeCrate = Crate(id = "alb_55", type = CrateType.ALBUM, title = "Dawn", ownerUid = 55L),
            queue = sampleQueue(),
            currentIndex = 2,
            repeatMode = RepeatMode.OFF,
        )
        assertTrue(lastIdxState.hasNextTrack)

        val albumSpec = resolveWaveContinuationSpec(
            crate = lastIdxState.activeCrate,
            queue = lastIdxState.queue,
            currentTrack = lastIdxState.queue.last(),
            waveTuning = WaveTuning(),
            waveTitlePrefix = "Волна: ",
            waveSubtitle = "Персональная подборка",
        )!!
        assertEquals(listOf("album:55"), albumSpec.seeds)
        assertEquals(CrateType.CUSTOM_WAVE, albumSpec.waveCrate.type)
        assertFalse(albumSpec.keepExistingSession)

        val singleSpec = resolveWaveContinuationSpec(
            crate = Crate(id = "crate_single_9", type = CrateType.SEARCH, title = "Solo"),
            queue = listOf(Track(id = "9", albumId = "77", title = "Solo", artists = "Artist")),
            currentTrack = Track(id = "9", albumId = "77", title = "Solo", artists = "Artist"),
            waveTuning = WaveTuning(),
            waveTitlePrefix = "Волна: ",
            waveSubtitle = "",
        )!!
        assertEquals(listOf("track:9"), singleSpec.seeds)
        assertEquals(CrateType.CUSTOM_WAVE, singleSpec.waveCrate.type)

        val attempts = buildWaveRecoveryAttempts(
            primarySeeds = listOf("album:55"),
            playedIds = listOf("1", "local_2"),
            currentTrackCompositeId = "9:77",
            fallbackWaveSeeds = listOf("user:onyourwave"),
        )
        assertTrue(attempts.any { it.first == listOf("track:9") })
        assertEquals(listOf("1"), buildWavePlayedIds(listOf(Track("1", title = "A", artists = "B"), Track("local_2", title = "L", artists = "B")), setOf("local_3")))
    }

    @Test
    fun `toCloudPlaybackDto safely bounds oversized track and crate titles`() {
        val track = Track(
            id = "42",
            title = "X".repeat(700),
            artists = "Y".repeat(700),
            albumTitle = "Z".repeat(700),
        )
        val dto = track.toCloudPlaybackDto()
        assertEquals(512, dto.title.length)
        assertEquals(512, dto.artists.length)
        assertEquals(512, dto.albumTitle?.length)
    }

    @Test
    fun `remote mirror visual flags drive turntable visually without requiring local audio playback`() {
        val idle = PlayerState()
        assertFalse(idle.isVisuallyPlaying)
        assertFalse(idle.isVisuallyTonearmOnRecord)

        val remotePlaying = idle.copy(
            isPlaying = false,
            isTonearmOnRecord = false,
            isRemoteMirror = true,
            isRemotePlaying = true,
            remoteDeviceName = "Pixel 9",
        )
        assertTrue(remotePlaying.isVisuallyPlaying)
        assertTrue(remotePlaying.isVisuallyTonearmOnRecord)

        val remotePaused = remotePlaying.copy(isRemotePlaying = false)
        assertFalse(remotePaused.isVisuallyPlaying)
        assertFalse(remotePaused.isVisuallyTonearmOnRecord)
    }

    @Test
    fun `reverseQueue and shuffleQueue keep current track position valid`() {
        val q = sampleQueue()
        val (rev, revIdx) = computeReversedQueue(q, currentIndex = 0)
        assertEquals(listOf("3", "2", "1"), rev.map { it.id })
        assertEquals(2, revIdx)
        assertEquals("1", rev[revIdx].id)

        val (shuf, shufIdx) = computeShuffledQueueKeepingCurrent(q, currentIndex = 1, shuffledRest = listOf(q[2], q[0]))
        assertEquals(0, shufIdx)
        assertEquals(listOf("2", "3", "1"), shuf.map { it.id })
    }

    @Test
    fun `queue shuffle and reverse are toggleable, reversible, and mutually exclusive`() {
        val orig = sampleQueue()

        // Turn on Shuffle -> Turn off Shuffle restores original order
        val shuffled = computeQueueOrderTransition(
            queue = orig,
            originalQueue = orig,
            currentIndex = 1,
            isShuffleEnabled = false,
            isReverseOrderEnabled = false,
            action = QueueOrderAction.TOGGLE_SHUFFLE,
            shuffledRest = listOf(orig[2], orig[0]),
        )
        assertTrue(shuffled.isShuffleEnabled)
        assertFalse(shuffled.isReverseOrderEnabled)
        assertEquals(listOf("2", "3", "1"), shuffled.queue.map { it.id })
        assertEquals(0, shuffled.currentIndex)

        val restoredFromShuffle = computeQueueOrderTransition(
            queue = shuffled.queue,
            originalQueue = shuffled.originalQueue,
            currentIndex = shuffled.currentIndex,
            isShuffleEnabled = shuffled.isShuffleEnabled,
            isReverseOrderEnabled = shuffled.isReverseOrderEnabled,
            action = QueueOrderAction.TOGGLE_SHUFFLE,
        )
        assertFalse(restoredFromShuffle.isShuffleEnabled)
        assertFalse(restoredFromShuffle.isReverseOrderEnabled)
        assertEquals(listOf("1", "2", "3"), restoredFromShuffle.queue.map { it.id })
        assertEquals(1, restoredFromShuffle.currentIndex)

        // With Shuffle ON, selecting Reverse switches strictly to Reverse (of original order)
        val switchedToReverse = computeQueueOrderTransition(
            queue = shuffled.queue,
            originalQueue = shuffled.originalQueue,
            currentIndex = shuffled.currentIndex,
            isShuffleEnabled = shuffled.isShuffleEnabled,
            isReverseOrderEnabled = shuffled.isReverseOrderEnabled,
            action = QueueOrderAction.TOGGLE_REVERSE,
        )
        assertFalse(switchedToReverse.isShuffleEnabled)
        assertTrue(switchedToReverse.isReverseOrderEnabled)
        assertEquals(listOf("3", "2", "1"), switchedToReverse.queue.map { it.id })
        assertEquals(1, switchedToReverse.currentIndex)

        // Turning Reverse OFF restores original order
        val restoredFromReverse = computeQueueOrderTransition(
            queue = switchedToReverse.queue,
            originalQueue = switchedToReverse.originalQueue,
            currentIndex = switchedToReverse.currentIndex,
            isShuffleEnabled = switchedToReverse.isShuffleEnabled,
            isReverseOrderEnabled = switchedToReverse.isReverseOrderEnabled,
            action = QueueOrderAction.TOGGLE_REVERSE,
        )
        assertFalse(restoredFromReverse.isShuffleEnabled)
        assertFalse(restoredFromReverse.isReverseOrderEnabled)
        assertEquals(listOf("1", "2", "3"), restoredFromReverse.queue.map { it.id })
        assertEquals(1, restoredFromReverse.currentIndex)

        // With Reverse ON, selecting Shuffle switches strictly to Shuffle
        val switchedToShuffle = computeQueueOrderTransition(
            queue = switchedToReverse.queue,
            originalQueue = switchedToReverse.originalQueue,
            currentIndex = switchedToReverse.currentIndex,
            isShuffleEnabled = switchedToReverse.isShuffleEnabled,
            isReverseOrderEnabled = switchedToReverse.isReverseOrderEnabled,
            action = QueueOrderAction.TOGGLE_SHUFFLE,
            shuffledRest = listOf(orig[0], orig[2]),
        )
        assertTrue(switchedToShuffle.isShuffleEnabled)
        assertFalse(switchedToShuffle.isReverseOrderEnabled)
        assertEquals(listOf("2", "1", "3"), switchedToShuffle.queue.map { it.id })
        assertEquals(0, switchedToShuffle.currentIndex)
    }

    @Test
    fun `duplicate track in queue highlights only activeQueueIndex`() {
        val dupTrack = Track(id = "77", title = "Same", artists = "Artist")
        assertFalse(
            isTrackRowCurrent(
                origIndex = 0,
                track = dupTrack,
                isQueueMode = true,
                activeTrackId = "77",
                activeQueueIndex = 2,
            ),
        )
        assertTrue(
            isTrackRowCurrent(
                origIndex = 2,
                track = dupTrack,
                isQueueMode = true,
                activeTrackId = "77",
                activeQueueIndex = 2,
            ),
        )
        assertTrue(
            isTrackRowCurrent(
                origIndex = 0,
                track = dupTrack,
                isQueueMode = false,
                activeTrackId = "77",
                activeQueueIndex = null,
            ),
        )
    }

    @Test
    fun `resolveUpcomingQueueMoveIndices maps strip indices 1-to-1 including dragging current disc`() {
        // Queue: [A(0), B(1), C(2=cur), D(3)], strip now includes C(2) directly.
        val q = listOf(
            Track("A", title = "A", artists = "A"),
            Track("B", title = "B", artists = "B"),
            Track("C", title = "C", artists = "C"),
            Track("D", title = "D", artists = "D"),
        )
        // Dragging playing track C(2) before A(0) keeps C playing at index 0.
        val (fromCur, toCur) = resolveUpcomingQueueMoveIndices(
            currentIndex = 2,
            origFromQueueIndex = 2,
            origDestQueueIndex = 0,
            queueSize = 4,
        )
        assertEquals(2 to 0, fromCur to toCur)
        val (movedCurQ, movedCurIdx) = computeQueueWithMovedIndex(q, currentIndex = 2, fromIndex = fromCur, toIndex = toCur)
        assertEquals(listOf("C", "A", "B", "D"), movedCurQ.map { it.id })
        assertEquals(0, movedCurIdx)

        // Dragging D(3) onto B(1) moves D to index 1 and shifts current track C to index 3.
        val (fromOther, toOther) = resolveUpcomingQueueMoveIndices(
            currentIndex = 2,
            origFromQueueIndex = 3,
            origDestQueueIndex = 1,
            queueSize = 4,
        )
        val (movedQ, movedCur) = computeQueueWithMovedIndex(q, currentIndex = 2, fromIndex = fromOther, toIndex = toOther)
        assertEquals(listOf("A", "D", "B", "C"), movedQ.map { it.id })
        assertEquals(3, movedCur)
    }

    @Test
    fun `TonearmGeometry bpmToPlatterDegPerSec scales monotonically and falls back when confidence is low`() {
        assertEquals(TonearmGeometry.RPM_33_DEG_PER_SEC, TonearmGeometry.bpmToPlatterDegPerSec(140f, 0.10f), 1e-3f)
        val slow = TonearmGeometry.bpmToPlatterDegPerSec(60f, 0.90f)
        val mid = TonearmGeometry.bpmToPlatterDegPerSec(120f, 0.90f)
        val fast = TonearmGeometry.bpmToPlatterDegPerSec(180f, 0.90f)
        assertTrue("Expected slow < mid < fast ($slow, $mid, $fast)", slow < mid && mid < fast)
        assertEquals(TonearmGeometry.MIN_BPM_PLATTER_DEG_PER_SEC, slow, 1e-3f)
        assertEquals(TonearmGeometry.MAX_BPM_PLATTER_DEG_PER_SEC, fast, 1e-3f)

        val quietSlow = TonearmGeometry.rhythmToPlatterDegPerSec(
            bpm = 72f,
            confidence = 0.85f,
            energy = 0.08f,
            dynamism = 0.08f,
            beatPulse = 0f,
        )
        val energeticFast = TonearmGeometry.rhythmToPlatterDegPerSec(
            bpm = 152f,
            confidence = 0.85f,
            energy = 0.85f,
            dynamism = 0.85f,
            beatPulse = 0.65f,
        )
        assertTrue(
            "Expected energeticFast ($energeticFast) >> quietSlow ($quietSlow)",
            energeticFast >= quietSlow * 2.2f,
        )
    }

    @Test
    fun `AudioRhythmAnalyzer detects silence, 120 BPM kick pulse train, and high-frequency tone`() {
        val sr = 44_100
        val analyzer = AudioRhythmAnalyzer()
        val silence = FloatArray(882)
        val silentSnap = analyzer.analyzeMono(silence, silence.size, sr)
        assertEquals(0f, silentSnap.energy, 1e-4f)
        assertEquals(0f, silentSnap.bpmConfidence, 1e-4f)
        assertEquals(0f, silentSnap.dynamism, 1e-4f)

        // Feed 4 seconds of 120 BPM (0.5s period) 80 Hz kick bursts in 20ms chunks
        val hop = 882
        val chunk = FloatArray(hop)
        var lastSnap = silentSnap
        var maxBassPulse = 0f
        var maxDynamism = 0f
        for (h in 0 until 200) {
            val beatPhaseSamples = (h * hop) % (sr / 2)
            val isKick = beatPhaseSamples < (hop * 3)
            for (i in 0 until hop) {
                val t = (h * hop + i) / sr.toDouble()
                chunk[i] = if (isKick) {
                    (kotlin.math.sin(2.0 * kotlin.math.PI * 80.0 * t) * 0.75).toFloat()
                } else {
                    0f
                }
            }
            lastSnap = analyzer.analyzeMono(chunk, hop, sr)
            if (lastSnap.bassPulse > maxBassPulse) maxBassPulse = lastSnap.bassPulse
            if (lastSnap.dynamism > maxDynamism) maxDynamism = lastSnap.dynamism
        }
        assertTrue("Expected bass pulse on kick train ($maxBassPulse)", maxBassPulse > 0.5f)
        assertTrue("Expected peak dynamism ($maxDynamism) on kick train", maxDynamism > 0.25f)
        assertTrue("Expected sustained dynamism (${lastSnap.dynamism}) across bar", lastSnap.dynamism > 0.15f)
        assertTrue("Expected confident tempo lock (${lastSnap.bpmConfidence})", lastSnap.bpmConfidence > 0.30f)
        assertTrue("Expected ~120 BPM, got ${lastSnap.estimatedBpm}", kotlin.math.abs(lastSnap.estimatedBpm - 120f) <= 10f)

        // Feed continuous 6 kHz tone -> highEnergy should dominate bassEnergy
        analyzer.reset(sr)
        for (h in 0 until 20) {
            for (i in 0 until hop) {
                val t = (h * hop + i) / sr.toDouble()
                chunk[i] = (kotlin.math.sin(2.0 * kotlin.math.PI * 6000.0 * t) * 0.45).toFloat()
            }
            lastSnap = analyzer.analyzeMono(chunk, hop, sr)
        }
        assertTrue(
            "Expected highEnergy (${lastSnap.highEnergy}) > bassEnergy (${lastSnap.bassEnergy})",
            lastSnap.highEnergy > lastSnap.bassEnergy,
        )
    }

    @Test
    fun `AudioRhythmAnalyzer 24-band FFT spectrum isolates bass, mid, and high frequencies`() {
        val sr = 44_100
        val hop = 882
        val analyzer = AudioRhythmAnalyzer()
        val silence = FloatArray(hop)
        val silent = analyzer.analyzeMono(silence, silence.size, sr)
        assertEquals(AudioRhythmSnapshot.SPECTRUM_BAND_COUNT, silent.spectrum.size)
        assertTrue("Expected silence spectrum to be all zeros", silent.spectrum.all { it == 0f })

        fun measureBandsForFreq(freqHz: Double): Array<Float> {
            analyzer.reset(sr)
            val chunk = FloatArray(hop)
            var snap = AudioRhythmSnapshot.ZERO
            for (h in 0 until 15) {
                for (i in 0 until hop) {
                    val t = (h * hop + i) / sr.toDouble()
                    chunk[i] = (kotlin.math.sin(2.0 * kotlin.math.PI * freqHz * t) * 0.55).toFloat()
                }
                snap = analyzer.analyzeMono(chunk, hop, sr)
            }
            val lowSlice = snap.spectrum.slice(0..5)
            val midSlice = snap.spectrum.slice(8..15)
            val highSlice = snap.spectrum.slice(18..23)
            return arrayOf(
                lowSlice.average().toFloat(),
                midSlice.average().toFloat(),
                highSlice.average().toFloat(),
                lowSlice.maxOrNull() ?: 0f,
                midSlice.maxOrNull() ?: 0f,
                highSlice.maxOrNull() ?: 0f,
            )
        }

        val b = measureBandsForFreq(85.0)
        assertTrue("85 Hz bass bands (avg=${b[0]}, max=${b[3]}) should dominate mid (${b[1]}) and high (${b[2]})", b[0] > b[1] && b[0] > b[2] && b[3] > 0.4f)

        val m = measureBandsForFreq(1000.0)
        assertTrue("1000 Hz mid bands (avg=${m[1]}, max=${m[4]}) should dominate low (${m[0]}) and high (${m[2]})", m[1] > m[0] && m[1] > m[2] && m[4] > 0.4f)

        val h = measureBandsForFreq(6500.0)
        assertTrue("6500 Hz high bands (avg=${h[2]}, max=${h[5]}) should dominate low (${h[0]}) and mid (${h[1]})", h[2] > h[0] && h[2] > h[1] && h[5] > 0.4f)
    }

    @Test
    fun `sampleOrbitalRibbonDisplacement returns zero on silence and stays seam-free across 2pi`() {
        val silent = FloatArray(AudioRhythmSnapshot.SPECTRUM_BAND_COUNT)
        assertEquals(0f, sampleOrbitalRibbonDisplacement(silent, 0f, 0f, 0, 8, 0.8f), 1e-6f)

        val active = FloatArray(AudioRhythmSnapshot.SPECTRUM_BAND_COUNT) { i ->
            (i + 1) / AudioRhythmSnapshot.SPECTRUM_BAND_COUNT.toFloat()
        }
        val d0 = sampleOrbitalRibbonDisplacement(active, 0f, 0.73f, 2, 14, 0.45f)
        val d2Pi = sampleOrbitalRibbonDisplacement(active, (2.0 * kotlin.math.PI).toFloat(), 0.73f, 2, 14, 0.45f)
        assertTrue("Expected positive displacement on active spectrum ($d0)", d0 > 0.05f)
        assertEquals("Expected seam-free circular continuity between 0 and 2pi", d0, d2Pi, 1e-4f)
    }

    @Test
    fun `buildQueueStripItems includes previous tracks and current disc without duplicates`() {
        val base = sampleQueue().first()
        val bigQueue = List(25) { idx -> base.copy(id = "t$idx") }

        val (itemsOff, anchorOff) = buildQueueStripItems(bigQueue, currentIndex = 19, repeatMode = RepeatMode.OFF, maxSide = 60)
        assertEquals(25, itemsOff.size)
        assertEquals(19, anchorOff)
        assertEquals(0, itemsOff.first().first)
        assertEquals(18, itemsOff[18].first)
        assertEquals(19, itemsOff[anchorOff].first)
        assertEquals(20, itemsOff[anchorOff + 1].first)
        assertEquals(itemsOff.size, itemsOff.map { it.first }.toSet().size)

        val (itemsEnd, anchorEnd) = buildQueueStripItems(bigQueue, currentIndex = 24, repeatMode = RepeatMode.OFF, maxSide = 60)
        assertEquals(25, itemsEnd.size)
        assertEquals(24, anchorEnd)
        assertEquals(24, itemsEnd[anchorEnd].first)

        val (itemsAll, anchorAll) = buildQueueStripItems(bigQueue.take(10), currentIndex = 2, repeatMode = RepeatMode.ALL, maxSide = 60)
        assertEquals(10, itemsAll.size)
        assertEquals(2, anchorAll)
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9), itemsAll.map { it.first })
        assertEquals(itemsAll.size, itemsAll.map { it.first }.toSet().size)
    }

    @Test
    fun `computeCenteredQueueStripScrollTarget clamps at edges and centers middle items`() {
        // itemWidth=100, spacing=10 (stride=110), pad=10, viewport=400, 20 items
        val start = computeCenteredQueueStripScrollTarget(
            targetIndex = 0, itemCount = 20, viewportWidthPx = 400,
            beforeContentPaddingPx = 10, afterContentPaddingPx = 10, itemWidthPx = 100, itemSpacingPx = 10,
        )
        assertEquals(0 to 0, start)

        // Track 1 center is at 10 + 110 + 50 = 170 < 200 (half viewport) -> stays pinned to left edge
        val nearStart = computeCenteredQueueStripScrollTarget(
            targetIndex = 1, itemCount = 20, viewportWidthPx = 400,
            beforeContentPaddingPx = 10, afterContentPaddingPx = 10, itemWidthPx = 100, itemSpacingPx = 10,
        )
        assertEquals(0 to 0, nearStart)

        // Middle track 10 center is at 10 + 1100 + 50 = 1160 -> scrollX = 960
        val (midIdx, midOff) = computeCenteredQueueStripScrollTarget(
            targetIndex = 10, itemCount = 20, viewportWidthPx = 400,
            beforeContentPaddingPx = 10, afterContentPaddingPx = 10, itemWidthPx = 100, itemSpacingPx = 10,
        )
        assertTrue("Expected non-negative scrollOffset, got $midOff", midOff >= 0)
        val midScrollPx = midIdx * 110 + midOff
        assertEquals(960, midScrollPx)

        // Last track 19 clamps at maxScroll = (10 + 20*100 + 19*10 + 10) - 400 = 1810
        val (endIdx, endOff) = computeCenteredQueueStripScrollTarget(
            targetIndex = 19, itemCount = 20, viewportWidthPx = 400,
            beforeContentPaddingPx = 10, afterContentPaddingPx = 10, itemWidthPx = 100, itemSpacingPx = 10,
        )
        assertEquals(1810, endIdx * 110 + endOff)

        // Short queue fits completely inside viewport -> stays at (0, 0)
        val shortQueue = computeCenteredQueueStripScrollTarget(
            targetIndex = 1, itemCount = 2, viewportWidthPx = 400,
            beforeContentPaddingPx = 10, afterContentPaddingPx = 10, itemWidthPx = 100, itemSpacingPx = 10,
        )
        assertEquals(0 to 0, shortQueue)

        // Jacket-only centering: itemWidth=146 (jacket 100 + emerging disc 46), anchorOffset=50 (jacket center).
        // Middle track 10 jacket center = 10 + 10*(146+10) + 50 = 1620 -> scrollX = 1420 (not 1443 from full width).
        val (jacketIdx, jacketOff) = computeCenteredQueueStripScrollTarget(
            targetIndex = 10, itemCount = 20, viewportWidthPx = 400,
            beforeContentPaddingPx = 10, afterContentPaddingPx = 10, itemWidthPx = 146, itemSpacingPx = 10,
            anchorCenterOffsetPx = 50,
        )
        assertEquals(1420, jacketIdx * 156 + jacketOff)
    }

    @Test
    fun `computeCardStackTransform layers incoming card over receding source in both directions`() {
        // Player (0) -> Collection (1) at midpoint 0.5
        val incomingCol = computeCardStackTransform(page = 1, sourcePage = 0, scrollPos = 0.5f, viewportSpanPx = 1000f)
        val outgoingPla = computeCardStackTransform(page = 0, sourcePage = 0, scrollPos = 0.5f, viewportSpanPx = 1000f)
        assertTrue("Collection should sit above Player", incomingCol.zIndex > outgoingPla.zIndex)
        assertEquals(0f, incomingCol.translationPx, 1e-3f)
        assertEquals(1f, incomingCol.scale, 1e-3f)
        assertTrue(incomingCol.cornerRadiusDp > 10f)
        assertEquals(440f, outgoingPla.translationPx, 1e-3f) // cancels 88% of -500px
        assertEquals(0.97f, outgoingPla.scale, 1e-3f)
        assertEquals(0.175f, outgoingPla.scrimAlpha, 1e-3f)

        // Collection (1) -> Player (0) at scrollPos = 0.5 (progress = 0.5)
        val incomingPla = computeCardStackTransform(page = 0, sourcePage = 1, scrollPos = 0.5f, viewportSpanPx = 1000f)
        val outgoingCol = computeCardStackTransform(page = 1, sourcePage = 1, scrollPos = 0.5f, viewportSpanPx = 1000f)
        assertTrue("Player should sit above Collection", incomingPla.zIndex > outgoingCol.zIndex)
        assertEquals(0f, incomingPla.translationPx, 1e-3f)
        assertEquals(-440f, outgoingCol.translationPx, 1e-3f) // cancels 88% of +500px

        // Settled state clears clips, shadows, scrims, and translations
        val settled = computeCardStackTransform(page = 1, sourcePage = 0, scrollPos = 1f, viewportSpanPx = 1000f)
        assertEquals(0f, settled.translationPx, 1e-3f)
        assertEquals(1f, settled.scale, 1e-3f)
        assertEquals(0f, settled.scrimAlpha, 1e-3f)
        assertEquals(0f, settled.cornerRadiusDp, 1e-3f)
    }

    @Test
    fun `resolveEngravingPalette preserves crisp silver contrast in dark mode and diamond contrast on bright covers`() {
        val (silverInkDark, _) = resolveEngravingPalette(
            medalStyle = DiscMedalStyle.SILVER,
            isDark = true,
            envColor = androidx.compose.ui.graphics.Color(0xFF8899AA),
            envSecondaryColor = androidx.compose.ui.graphics.Color(0xFF445566),
            coverWhiteness = 0.8f,
        )
        val lumaSilver = silverInkDark.red * 0.299f + silverInkDark.green * 0.587f + silverInkDark.blue * 0.114f
        assertTrue("Expected deep dark silver engraving ink in dark mode, got luma=$lumaSilver", lumaSilver < 0.25f)

        val (diamondWhiteInkDark, _) = resolveEngravingPalette(
            medalStyle = DiscMedalStyle.DIAMOND,
            isDark = true,
            envColor = androidx.compose.ui.graphics.Color(0xFFF5F5F7),
            envSecondaryColor = androidx.compose.ui.graphics.Color(0xFFE5E6EB),
            coverWhiteness = 0.92f,
        )
        assertTrue("Expected opaque diamond ink even on white covers in dark mode", diamondWhiteInkDark.alpha >= 0.80f)

        val withSurrogateEmoji = buildEngravingRingText(
            artist = "Artist 🎧🔥✨💎🤯⚡",
            title = "Track Name Very Long Title Exceeding Max Length 🎵🎶",
        )
        assertTrue(
            "Clipped engraving text must never contain dangling UTF-16 surrogates: $withSurrogateEmoji",
            withSurrogateEmoji.indices.none { idx ->
                val ch = withSurrogateEmoji[idx]
                (Character.isHighSurrogate(ch) && (idx + 1 >= withSurrogateEmoji.length || !Character.isLowSurrogate(withSurrogateEmoji[idx + 1]))) ||
                    (Character.isLowSurrogate(ch) && (idx == 0 || !Character.isHighSurrogate(withSurrogateEmoji[idx - 1])))
            },
        )
    }

    @Test
    fun `resolveSwipeTransitionPhase preserves exact color blend across commit boundary`() {
        // Active drag 35% toward next track
        val dragging = resolveSwipeTransitionPhase(
            rawFrac = -0.35f,
            pendingSnap = false,
            pendingCommitDir = 0,
            hasCommittedTrackChanged = false,
        )
        assertEquals(-0.35f, dragging.effectiveRawFrac, 1e-5f)
        assertFalse(dragging.useTargetValues)

        // Finger released: disc shifted to +0.65 (from new track B toward prev track A)
        // Before recomposition updates state index, remaps back to -0.35 on old track A -> next B
        val preRecomp = resolveSwipeTransitionPhase(
            rawFrac = 0.65f,
            pendingSnap = true,
            pendingCommitDir = 1,
            hasCommittedTrackChanged = false,
        )
        assertEquals(-0.35f, preRecomp.effectiveRawFrac, 1e-5f)
        assertFalse(preRecomp.useTargetValues)

        // After recomposition switches state to track B before LaunchedEffect snaps animatables:
        // uses Track B target values with +0.65 pointing back toward Track A (= exact same 0.35 blend!)
        val postRecompPreSnap = resolveSwipeTransitionPhase(
            rawFrac = 0.65f,
            pendingSnap = true,
            pendingCommitDir = 1,
            hasCommittedTrackChanged = true,
        )
        assertEquals(0.65f, postRecompPreSnap.effectiveRawFrac, 1e-5f)
        assertTrue(postRecompPreSnap.useTargetValues)
    }
}
