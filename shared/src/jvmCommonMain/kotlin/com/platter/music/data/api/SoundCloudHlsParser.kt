package com.platter.music.data.api

import java.net.URI

data class HlsPlaylistParsed(
    val isMasterPlaylist: Boolean,
    val variantUrls: List<String>,
    val initSegmentUrl: String?,
    val segmentUrls: List<String>,
)

object SoundCloudHlsParser {
    private val EXT_X_MAP_URI_REGEX = Regex("""#EXT-X-MAP:[^\n]*URI="([^"]+)"""")

    fun parse(playlistText: String, baseUrl: String): HlsPlaylistParsed {
        val baseUri = runCatching { URI(baseUrl) }.getOrNull()
        val lines = playlistText.lineSequence().map { it.trim() }.toList()
        val variantUrls = mutableListOf<String>()
        val segmentUrls = mutableListOf<String>()
        var initUrl: String? = null
        var nextIsVariant = false

        fun resolve(ref: String): String {
            if (ref.startsWith("http://", ignoreCase = true) || ref.startsWith("https://", ignoreCase = true)) {
                return ref
            }
            return if (baseUri != null) {
                runCatching { baseUri.resolve(ref).toString() }.getOrDefault(ref)
            } else {
                ref
            }
        }

        for (line in lines) {
            if (line.isEmpty()) continue
            if (line.startsWith("#")) {
                if (line.startsWith("#EXT-X-STREAM-INF")) {
                    nextIsVariant = true
                } else if (initUrl == null) {
                    EXT_X_MAP_URI_REGEX.find(line)?.groupValues?.getOrNull(1)?.let { raw ->
                        initUrl = resolve(raw)
                    }
                }
                continue
            }
            val resolved = resolve(line)
            if (nextIsVariant) {
                variantUrls += resolved
                nextIsVariant = false
            } else {
                segmentUrls += resolved
            }
        }
        return HlsPlaylistParsed(
            isMasterPlaylist = variantUrls.isNotEmpty() && segmentUrls.isEmpty(),
            variantUrls = variantUrls,
            initSegmentUrl = initUrl,
            segmentUrls = segmentUrls,
        )
    }
}
