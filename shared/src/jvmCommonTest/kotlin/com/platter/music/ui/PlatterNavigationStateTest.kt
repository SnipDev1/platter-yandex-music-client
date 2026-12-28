package com.platter.music.ui

import com.platter.music.data.update.AppUpdater
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.Track
import com.platter.music.ui.collection.distinctAlbumsById
import com.platter.music.ui.components.shouldDismissHorizontalOverlay
import com.platter.music.ui.player.computeDesktopArtistAvatarLayout
import com.platter.music.ui.player.extractAlbumArtistDisplay
import com.platter.music.ui.player.resolveCrateHeaderPrefix
import com.platter.music.ui.player.shouldIgnorePlayerEdgeSwipe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatterNavigationStateTest {
    @Test
    fun resolveIsSearchScreenVisible_requiresSearchOnBareCollectionWithNoOverlays() {
        assertTrue(
            resolveIsSearchScreenVisible(
                showSearch = true,
                isCollectionTabActive = true,
                openedArtistId = null,
                openedCrate = null,
                activeAllAlbumsRequest = null,
            ),
        )
        assertFalse(
            resolveIsSearchScreenVisible(
                showSearch = false,
                isCollectionTabActive = true,
                openedArtistId = null,
                openedCrate = null,
                activeAllAlbumsRequest = null,
            ),
        )
        // Search -> Artist keeps showSearch=true for Back navigation while reporting false for switcher/backdrop/pager lock
        assertFalse(
            resolveIsSearchScreenVisible(
                showSearch = true,
                isCollectionTabActive = true,
                openedArtistId = 12345L,
                openedCrate = null,
                activeAllAlbumsRequest = null,
            ),
        )
        assertFalse(
            resolveIsSearchScreenVisible(
                showSearch = true,
                isCollectionTabActive = true,
                openedArtistId = null,
                openedCrate = Crate(id = "alb_1", type = CrateType.ALBUM, title = "Album"),
                activeAllAlbumsRequest = null,
            ),
        )
        assertFalse(
            resolveIsSearchScreenVisible(
                showSearch = true,
                isCollectionTabActive = true,
                openedArtistId = null,
                openedCrate = null,
                activeAllAlbumsRequest = "all_albums",
            ),
        )
        assertFalse(
            resolveIsSearchScreenVisible(
                showSearch = true,
                isCollectionTabActive = false,
                openedArtistId = null,
                openedCrate = null,
                activeAllAlbumsRequest = null,
            ),
        )
    }

    @Test
    fun extractAlbumArtistDisplay_stripsYearFallsBackToTracksAndHandlesBlank() {
        fun albumCrate(subtitle: String) = Crate(
            id = "alb_1",
            type = CrateType.ALBUM,
            title = "Album Title",
            subtitle = subtitle,
        )

        assertEquals(
            "Daft Punk",
            extractAlbumArtistDisplay(albumCrate("Daft Punk · 2013")),
        )
        assertEquals(
            "Artist A, Artist B",
            extractAlbumArtistDisplay(albumCrate("Artist A, Artist B · 2021")),
        )
        assertEquals(
            "Fallback Artist",
            extractAlbumArtistDisplay(
                crate = albumCrate("2024"),
                fallbackTracks = listOf(Track(id = "t1", title = "Song", artists = "  Fallback Artist  ")),
            ),
        )
        assertEquals(
            "Fallback Artist",
            extractAlbumArtistDisplay(
                crate = albumCrate("   "),
                fallbackTracks = listOf(Track(id = "t1", title = "Song", artists = "Fallback Artist")),
            ),
        )
        assertEquals(
            "",
            extractAlbumArtistDisplay(
                crate = albumCrate("2024"),
                fallbackTracks = listOf(Track(id = "t1", title = "Song", artists = "   ")),
            ),
        )
        assertEquals("", extractAlbumArtistDisplay(albumCrate("")))
    }

    @Test
    fun resolveCrateHeaderPrefix_usesArtistForAlbumsAndTrackCountOtherwise() {
        val album = Crate(id = "alb_1", type = CrateType.ALBUM, title = "RAM", subtitle = "Daft Punk · 2013")
        val albumNoArtist = Crate(id = "alb_2", type = CrateType.ALBUM, title = "Untitled", subtitle = "2024")
        val playlist = Crate(id = "pl_1", type = CrateType.USER_PLAYLIST, title = "Chill", subtitle = "Custom")
        val localPlaylist = Crate(id = "lpl_1", type = CrateType.LOCAL_PLAYLIST, title = "Local", subtitle = "Local")
        val likes = Crate(id = "likes", type = CrateType.LIKES, title = "Likes")

        assertEquals("Daft Punk", resolveCrateHeaderPrefix(album, emptyList(), "13 tracks"))
        assertEquals("8 tracks", resolveCrateHeaderPrefix(albumNoArtist, emptyList(), "8 tracks"))
        assertEquals("24 tracks", resolveCrateHeaderPrefix(playlist, emptyList(), "24 tracks"))
        assertEquals("5 tracks", resolveCrateHeaderPrefix(localPlaylist, emptyList(), "5 tracks"))
        assertEquals("142 tracks", resolveCrateHeaderPrefix(likes, emptyList(), "142 tracks"))
    }

    @Test
    fun distinctAlbumsById_deduplicatesByIdPreservingFirstSeenOrder() {
        val a1 = Crate(id = "alb_1", type = CrateType.ALBUM, title = "First")
        val a2 = Crate(id = "alb_2", type = CrateType.ALBUM, title = "Second")
        val a1Dup = Crate(id = "alb_1", type = CrateType.ALBUM, title = "Duplicate First")
        val a3 = Crate(id = "alb_3", type = CrateType.ALBUM, title = "Third")
        val a2Dup = Crate(id = "alb_2", type = CrateType.ALBUM, title = "Duplicate Second")

        assertTrue(distinctAlbumsById(emptyList()).isEmpty())
        val deduped = distinctAlbumsById(listOf(a1, a2, a1Dup, a3, a2Dup))
        assertEquals(listOf("alb_1", "alb_2", "alb_3"), deduped.map { it.id })
        assertEquals(listOf("First", "Second", "Third"), deduped.map { it.title })
    }

    @Test
    fun shouldStartTabScroll_avoidsRestartingSameActiveScrollAndRecoversUnsettledState() {
        assertFalse(shouldStartTabScroll(currentPage = 0, currentPageOffsetFraction = 0f, isScrollActive = false, activeTargetPage = null, requestedPage = 0))
        assertTrue(shouldStartTabScroll(currentPage = 0, currentPageOffsetFraction = 0f, isScrollActive = false, activeTargetPage = null, requestedPage = 1))
        assertFalse(shouldStartTabScroll(currentPage = 0, currentPageOffsetFraction = 0.35f, isScrollActive = true, activeTargetPage = 1, requestedPage = 1))
        assertTrue(shouldStartTabScroll(currentPage = 0, currentPageOffsetFraction = 0.35f, isScrollActive = true, activeTargetPage = 1, requestedPage = 0))
        assertTrue(shouldStartTabScroll(currentPage = 1, currentPageOffsetFraction = -0.25f, isScrollActive = false, activeTargetPage = null, requestedPage = 1))
        assertFalse(shouldStartTabScroll(currentPage = 1, currentPageOffsetFraction = 0f, isScrollActive = false, activeTargetPage = null, requestedPage = 1))
    }

    @Test
    fun shouldIgnorePlayerEdgeSwipe_guardsTopAndBottomSystemGestureZones() {
        assertTrue(shouldIgnorePlayerEdgeSwipe(startY = 20f, heightPx = 2400f, topGuardPx = 90f, bottomGuardPx = 150f))
        assertTrue(shouldIgnorePlayerEdgeSwipe(startY = 2320f, heightPx = 2400f, topGuardPx = 90f, bottomGuardPx = 150f))
        assertFalse(shouldIgnorePlayerEdgeSwipe(startY = 1200f, heightPx = 2400f, topGuardPx = 90f, bottomGuardPx = 150f))
    }

    @Test
    fun appUpdater_extractsCommitNotesFromAutoCompareBody() {
        val autoBody = "**Full Changelog**: https://github.com/SnipDev1/platter-yandex-music-client/compare/v1.24.20...v1.24.21"
        assertEquals("", AppUpdater.extractMeaningfulReleaseNotes(autoBody))
        assertEquals("v1.24.20" to "v1.24.21", AppUpdater.extractCompareRange(autoBody))
        val compareJson = """{"commits":[{"commit":{"message":"fix: first\ndetails"}},{"commit":{"message":"feat: second"}}]}"""
        assertEquals("• feat: second\n• fix: first", AppUpdater.formatCommitBulletsFromCompareJson(compareJson))
    }

    @Test
    fun shouldDismissHorizontalOverlay_handlesFlickAndDragThresholdBothWays() {
        assertTrue(shouldDismissHorizontalOverlay(progress = 0.70f, velocityX = 0f, swipeLeft = true))
        assertFalse(shouldDismissHorizontalOverlay(progress = 0.78f, velocityX = 0f, swipeLeft = true))
        assertTrue(shouldDismissHorizontalOverlay(progress = 0.94f, velocityX = -600f, swipeLeft = true))
        assertFalse(shouldDismissHorizontalOverlay(progress = 0.94f, velocityX = -400f, swipeLeft = true))
        assertFalse(shouldDismissHorizontalOverlay(progress = 0.92f, velocityX = -100f, swipeLeft = true))
        assertTrue(shouldDismissHorizontalOverlay(progress = 0.94f, velocityX = 600f, swipeLeft = false))
    }

    @Test
    fun computeDesktopArtistAvatarLayout_maximizesSizeAndOverlapsWhenTight() {
        val (singleD, singleGap) = computeDesktopArtistAvatarLayout(artistCount = 1, maxWidthDp = 420f, maxHeightDp = 280f)
        assertEquals(268f, singleD, 0.01f)
        assertEquals(0f, singleGap, 0.01f)

        val (cappedD, _) = computeDesktopArtistAvatarLayout(artistCount = 1, maxWidthDp = 900f, maxHeightDp = 600f)
        assertEquals(340f, cappedD, 0.01f)

        val (pairD, pairGap) = computeDesktopArtistAvatarLayout(artistCount = 2, maxWidthDp = 400f, maxHeightDp = 240f)
        assertEquals(180f, pairD, 0.01f)
        assertEquals(16f, pairGap, 0.01f)

        val (tightD, tightGap) = computeDesktopArtistAvatarLayout(artistCount = 4, maxWidthDp = 300f, maxHeightDp = 200f)
        assertTrue(tightD >= 56f)
        assertTrue(tightGap < 0f)

        val (hiddenD, _) = computeDesktopArtistAvatarLayout(artistCount = 1, maxWidthDp = 320f, maxHeightDp = 48f)
        assertEquals(0f, hiddenD, 0.01f)
    }

    @Test
    fun resolveDesktopSlideDirection_matchesSidebarVerticalOrder() {
        assertEquals(-1, resolveDesktopSlideDirection(DesktopSection.PLAYER, DesktopSection.COLLECTION))
        assertEquals(-1, resolveDesktopSlideDirection(DesktopSection.COLLECTION, DesktopSection.FRIENDS))
        assertEquals(-1, resolveDesktopSlideDirection(DesktopSection.FRIENDS, DesktopSection.SETTINGS))
        assertEquals(1, resolveDesktopSlideDirection(DesktopSection.SETTINGS, DesktopSection.COLLECTION))
        assertEquals(1, resolveDesktopSlideDirection(DesktopSection.FRIENDS, DesktopSection.PLAYER))
    }
}
