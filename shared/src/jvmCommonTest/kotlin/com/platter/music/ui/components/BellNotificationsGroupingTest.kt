package com.platter.music.ui.components

import com.platter.music.data.api.FriendInboxItemDto
import org.junit.Assert.assertEquals
import org.junit.Test

class BellNotificationsGroupingTest {
    @Test
    fun `reaction spam from same friend on same track collapses into one entry`() {
        val baseMs = 1_700_000_000_000L
        val items = listOf(
            FriendInboxItemDto(id = 4, kind = "reaction", fromUid = 10L, fromDisplayName = "Alice", emoji = "🔥", trackId = "t1", trackTitle = "Song", createdAtMs = baseMs),
            FriendInboxItemDto(id = 3, kind = "reaction", fromUid = 10L, fromDisplayName = "Alice", emoji = "❤️", trackId = "t1", trackTitle = "Song", createdAtMs = baseMs - 5_000L),
            FriendInboxItemDto(id = 2, kind = "reaction", fromUid = 10L, fromDisplayName = "Alice", emoji = "🔥", trackId = "t1", trackTitle = "Song", createdAtMs = baseMs - 10_000L),
            FriendInboxItemDto(id = 1, kind = "track_comment", fromUid = 10L, fromDisplayName = "Alice", trackId = "t1", trackTitle = "Song", message = "Nice!", createdAtMs = baseMs - 20_000L),
        )
        val grouped = groupBellNotifications(items)
        assertEquals(2, grouped.size)
        assertEquals("reaction", grouped[0].primaryItem.kind)
        assertEquals(3, grouped[0].count)
        assertEquals(listOf("🔥", "❤️"), grouped[0].emojis)
        assertEquals("track_comment", grouped[1].primaryItem.kind)
        assertEquals(1, grouped[1].count)
    }

    @Test
    fun `reactions on different tracks or from different friends stay separate`() {
        val baseMs = 1_700_000_000_000L
        val items = listOf(
            FriendInboxItemDto(id = 3, kind = "reaction", fromUid = 10L, fromDisplayName = "Alice", emoji = "🔥", trackId = "t1", trackTitle = "S1", createdAtMs = baseMs),
            FriendInboxItemDto(id = 2, kind = "reaction", fromUid = 10L, fromDisplayName = "Alice", emoji = "🔥", trackId = "t2", trackTitle = "S2", createdAtMs = baseMs - 1_000L),
            FriendInboxItemDto(id = 1, kind = "reaction", fromUid = 20L, fromDisplayName = "Bob", emoji = "👍", trackId = "t1", trackTitle = "S1", createdAtMs = baseMs - 2_000L),
        )
        val grouped = groupBellNotifications(items)
        assertEquals(3, grouped.size)
    }
}
