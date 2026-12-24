package com.platter.music.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddToQueue
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HeadsetOff
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Reply
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlatterIconsTest {
    @Test
    fun allExtractedMaterialIconsBuildNonEmptyVectors() {
        val icons = listOf(
            Icons.Rounded.AddToQueue,
            Icons.Rounded.Album,
            Icons.Rounded.AutoAwesome,
            Icons.Rounded.BookmarkAdd,
            Icons.Rounded.ChatBubbleOutline,
            Icons.Rounded.Computer,
            Icons.Rounded.ContentCopy,
            Icons.Rounded.ContentPaste,
            Icons.Rounded.DeleteOutline,
            Icons.Rounded.Download,
            Icons.Rounded.DragHandle,
            Icons.Rounded.ExpandLess,
            Icons.Rounded.ExpandMore,
            Icons.Rounded.GraphicEq,
            Icons.Rounded.Groups,
            Icons.Rounded.Headphones,
            Icons.Rounded.HeadsetOff,
            Icons.Rounded.History,
            Icons.Rounded.Image,
            Icons.Rounded.Key,
            Icons.Rounded.LibraryMusic,
            Icons.Rounded.Lyrics,
            Icons.Rounded.MoreHoriz,
            Icons.Rounded.MusicNote,
            Icons.Rounded.OpenInBrowser,
            Icons.Rounded.Pause,
            Icons.Rounded.PersonAdd,
            Icons.Rounded.PhoneAndroid,
            Icons.Rounded.PhotoLibrary,
            Icons.Rounded.QrCode2,
            Icons.Rounded.QrCodeScanner,
            Icons.Rounded.Repeat,
            Icons.Rounded.RepeatOne,
            Icons.Rounded.Reply,
            Icons.Rounded.RestartAlt,
            Icons.Rounded.Schedule,
            Icons.Rounded.Shuffle,
            Icons.Rounded.SkipNext,
            Icons.Rounded.SkipPrevious,
            Icons.Rounded.Smartphone,
            Icons.Rounded.SwapHoriz,
            Icons.Rounded.SwapVert,
            Icons.Rounded.Tune,
            Icons.AutoMirrored.Rounded.FormatListBulleted,
            Icons.AutoMirrored.Rounded.Login,
            Icons.AutoMirrored.Rounded.PlaylistAdd,
            Icons.AutoMirrored.Rounded.PlaylistPlay,
            Icons.AutoMirrored.Rounded.Send,
            Icons.AutoMirrored.Rounded.VolumeDown,
            Icons.AutoMirrored.Rounded.VolumeOff,
            Icons.AutoMirrored.Rounded.VolumeUp,
        )
        for (icon in icons) {
            assertEquals(24.dp, icon.defaultWidth, "Expected 24.dp defaultWidth for ${icon.name}")
            assertEquals(24.dp, icon.defaultHeight, "Expected 24.dp defaultHeight for ${icon.name}")
            assertEquals(24f, icon.viewportWidth, "Expected 24f viewportWidth for ${icon.name}")
            assertEquals(24f, icon.viewportHeight, "Expected 24f viewportHeight for ${icon.name}")
            assertTrue(icon.root.size > 0, "Expected non-empty vector paths for ${icon.name}")
        }
    }
}
