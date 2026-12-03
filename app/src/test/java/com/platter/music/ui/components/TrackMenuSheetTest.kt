package com.platter.music.ui.components

import com.platter.music.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackMenuSheetTest {
    @Test
    fun buildTrackShareTextIncludesAlbumUrlWhenPresentAndOmitsUrlForLocalTracks() {
        val withAlbum = Track(
            id = "12345",
            albumId = "67890",
            title = "Blank Space",
            artists = "Taylor Swift",
            durationMs = 231_000L,
        )
        assertEquals(
            "Taylor Swift — Blank Space\nhttps://music.yandex.ru/album/67890/track/12345",
            buildTrackShareText(withAlbum),
        )

        val local = withAlbum.copy(id = "local_99", albumId = null)
        assertEquals("Taylor Swift — Blank Space", buildTrackShareText(local))
    }
}
