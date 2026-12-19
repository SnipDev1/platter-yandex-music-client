package com.platter.music.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class ScUserDto(
    val id: Long = 0L,
    val username: String? = null,
    @SerialName("full_name") val fullName: String? = null,
    val permalink: String? = null,
    @SerialName("permalink_url") val permalinkUrl: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val description: String? = null,
    @SerialName("followers_count") val followersCount: Int? = null,
    @SerialName("track_count") val trackCount: Int? = null,
    @SerialName("product") val product: ScProductDto? = null,
    val subscriptions: List<ScSubscriptionDto> = emptyList(),
)

@Serializable
data class ScProductDto(
    val id: String? = null,
)

@Serializable
data class ScSubscriptionDto(
    val product: ScProductDto? = null,
)

@Serializable
data class ScTranscodingFormatDto(
    val protocol: String? = null,
    @SerialName("mime_type") val mimeType: String? = null,
)

@Serializable
data class ScTranscodingDto(
    val url: String? = null,
    val preset: String? = null,
    val duration: Long? = null,
    val snipped: Boolean? = null,
    val format: ScTranscodingFormatDto? = null,
    val quality: String? = null,
)

@Serializable
data class ScMediaDto(
    val transcodings: List<ScTranscodingDto> = emptyList(),
)

@Serializable
data class ScTrackDto(
    val id: Long = 0L,
    val title: String? = null,
    val duration: Long = 0L,
    @SerialName("full_duration") val fullDuration: Long = 0L,
    @SerialName("artwork_url") val artworkUrl: String? = null,
    @SerialName("permalink_url") val permalinkUrl: String? = null,
    val genre: String? = null,
    val policy: String? = null,
    val streamable: Boolean? = true,
    @SerialName("track_authorization") val trackAuthorization: String? = null,
    @SerialName("playback_count") val playbackCount: Long? = null,
    @SerialName("likes_count") val likesCount: Long? = null,
    val user: ScUserDto? = null,
    val media: ScMediaDto? = null,
    val kind: String? = null,
)

@Serializable
data class ScPlaylistDto(
    val id: Long = 0L,
    val title: String? = null,
    @SerialName("artwork_url") val artworkUrl: String? = null,
    @SerialName("track_count") val trackCount: Int = 0,
    @SerialName("is_album") val isAlbum: Boolean = false,
    @SerialName("permalink_url") val permalinkUrl: String? = null,
    @SerialName("user_id") val userId: Long? = null,
    val user: ScUserDto? = null,
    val tracks: List<ScTrackDto> = emptyList(),
    @SerialName("release_date") val releaseDate: String? = null,
    val kind: String? = null,
)

@Serializable
data class ScLikesCollectionItemDto(
    val track: ScTrackDto? = null,
    val playlist: ScPlaylistDto? = null,
    val user: ScUserDto? = null,
    val type: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class ScCollectionPageDto(
    val collection: List<JsonElement> = emptyList(),
    @SerialName("next_href") val nextHref: String? = null,
)

@Serializable
data class ScStreamUrlResponseDto(
    val url: String? = null,
)
