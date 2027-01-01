package com.platter.music.domain.model

import androidx.compose.runtime.Immutable
import com.platter.music.playback.AudioRhythmSnapshot
import kotlinx.serialization.Serializable

@Immutable
@Serializable
enum class TrackMood(val id: String, val index: Int) {
    MELANCHOLIC_RAIN("melancholic_rain", 0),
    GOLDEN_HOUR("golden_hour", 1),
    EUPHORIC_ELECTRIC("euphoric_electric", 2),
    DARK_RAGE("dark_rage", 3),
    COSMIC_AMBIENT("cosmic_ambient", 4),
    CITY_BOKEH("city_bokeh", 5),
    TENDER_BLOSSOM("tender_blossom", 6),
    STORMY_DRAMA("stormy_drama", 7),
    COZY_HEARTH("cozy_hearth", 8),
    MYSTIC_AURORA("mystic_aurora", 9),
    ;

    companion object {
        fun fromId(raw: String?): TrackMood? = entries.firstOrNull { it.id == raw?.trim()?.lowercase() }
    }
}

@Immutable
data class TrackMoodResult(
    val mood: TrackMood,
    val valence: Float,
    val arousal: Float,
    val confidence: Float,
    val source: String,
)

@Immutable
data class MoodTrackContribution(
    val track: Track,
    val plays: Int,
    val source: String,
)

@Immutable
data class MoodStatEntry(
    val mood: TrackMood,
    val plays: Int,
    val sharePercent: Int,
    val tracks: List<MoodTrackContribution> = emptyList(),
    val groqTrackCount: Int = 0,
    val heuristicTrackCount: Int = 0,
)

/**
 * Aggregates play-count-weighted listening mood breakdown using cached Groq moods first
 * and deterministic title/artist classification fallback when uncached.
 */
fun computeTopMoods(
    tracksById: Map<String, Track>,
    playCounts: Map<String, Int>,
    cachedMoods: Map<String, TrackMood>,
    limit: Int = 10,
): List<MoodStatEntry> {
    if (playCounts.isEmpty()) return emptyList()
    val totals = IntArray(TrackMood.entries.size)
    val contributions = Array(TrackMood.entries.size) { mutableListOf<MoodTrackContribution>() }
    val groqCounts = IntArray(TrackMood.entries.size)
    val heuristicCounts = IntArray(TrackMood.entries.size)
    var totalPlays = 0
    for ((trackId, rawCount) in playCounts) {
        if (rawCount <= 0) continue
        val track = tracksById[trackId] ?: continue
        val cached = cachedMoods[trackId]
        val mood = cached ?: MoodClassifier.classify(title = track.title, artists = track.artists).mood
        val source = if (cached != null) "groq" else "heuristic"
        totals[mood.index] += rawCount
        contributions[mood.index].add(MoodTrackContribution(track, rawCount, source))
        if (cached != null) groqCounts[mood.index]++ else heuristicCounts[mood.index]++
        totalPlays += rawCount
    }
    if (totalPlays <= 0) return emptyList()
    return TrackMood.entries
        .mapNotNull { mood ->
            val plays = totals[mood.index]
            if (plays <= 0) {
                null
            } else {
                MoodStatEntry(
                    mood = mood,
                    plays = plays,
                    sharePercent = ((plays * 100f) / totalPlays).toInt().coerceIn(1, 100),
                    tracks = contributions[mood.index].sortedByDescending { it.plays },
                    groqTrackCount = groqCounts[mood.index],
                    heuristicTrackCount = heuristicCounts[mood.index],
                )
            }
        }
        .sortedByDescending { it.plays }
        .take(limit.coerceAtLeast(1))
}

/**
 * Deterministic multilingual keyword + DSP Russell-plane fallback classifier used whenever
 * Groq is unreachable, rate-limited, or lyrics are unavailable.
 */
object MoodClassifier {
    private val moodKeywords: Map<TrackMood, List<String>> = mapOf(
        TrackMood.MELANCHOLIC_RAIN to listOf(
            "дожд", "слез", "слёз", "груст", "один", "тоск", "окн", "боль", "холодн", "уход", "пуст",
            "rain", "tear", "sad", "alone", "lonely", "cry", "window", "empty", "miss", "cold", "grief",
        ),
        TrackMood.GOLDEN_HOUR to listOf(
            "закат", "память", "вспомн", "лето", "тепл", "солнц", "прошл", "юност", "пленк", "вчера",
            "sunset", "memory", "remember", "summer", "gold", "warm", "yesterday", "nostalg", "youth",
        ),
        TrackMood.EUPHORIC_ELECTRIC to listOf(
            "танц", "ритм", "свобод", "счаст", "эйфор", "сияй", "вверх", "клуб", "свет", "пульс", "лети",
            "dance", "free", "party", "euphor", "electric", "alive", "tonight", "jump", "club", "glow", "high",
        ),
        TrackMood.DARK_RAGE to listOf(
            "ярост", "гнев", "огон", "пепл", "крик", "удар", "кров", "хаос", "ад", "войн", "злост", "рвать",
            "rage", "anger", "fire", "burn", "ash", "scream", "blood", "chaos", "hell", "war", "hate", "kill", "riot",
        ),
        TrackMood.COSMIC_AMBIENT to listOf(
            "космос", "звезд", "звёзд", "орбит", "тишин", "бесконеч", "луна", "небо", "сон", "вселен",
            "space", "star", "orbit", "silence", "infinit", "moon", "galaxy", "cosmos", "float", "drift", "universe",
        ),
        TrackMood.CITY_BOKEH to listOf(
            "город", "неон", "ночь", "машин", "дорог", "улиц", "трасс", "фар", "такси", "крыш", "фонар",
            "city", "neon", "midnight", "street", "drive", "car", "highway", "taxi", "lights", "traffic", "downtown",
        ),
        TrackMood.TENDER_BLOSSOM to listOf(
            "любов", "нежно", "сердц", "цвет", "весн", "обним", "поцелу", "родн", "дыш", "рассвет", "сакура",
            "love", "tender", "heart", "bloom", "flower", "spring", "kiss", "hold", "sweet", "gentle", "petal",
        ),
        TrackMood.STORMY_DRAMA to listOf(
            "гроз", "гром", "молни", "буря", "шторм", "преда", "битв", "страх", "разрыв", "ветер", "туч",
            "storm", "thunder", "lightning", "tempest", "betray", "fight", "fear", "hurricane", "crash", "dark sky",
        ),
        TrackMood.COZY_HEARTH to listOf(
            "дом", "костер", "костёр", "уют", "камин", "чай", "вечер", "рядом", "покой", "тихий", "мягк",
            "home", "cozy", "hearth", "campfire", "tea", "warmth", "peace", "cabin", "safe", "fireplace", "coffee",
        ),
        TrackMood.MYSTIC_AURORA to listOf(
            "туман", "тайн", "эхо", "призрак", "лес", "тень", "мист", "зеркал", "северн", "сияни", "шепот",
            "fog", "mist", "mystery", "echo", "ghost", "forest", "shadow", "magic", "aurora", "whisper", "haunt",
        ),
    )

    private val defaultValence = mapOf(
        TrackMood.MELANCHOLIC_RAIN to -0.65f,
        TrackMood.GOLDEN_HOUR to 0.38f,
        TrackMood.EUPHORIC_ELECTRIC to 0.82f,
        TrackMood.DARK_RAGE to -0.78f,
        TrackMood.COSMIC_AMBIENT to 0.12f,
        TrackMood.CITY_BOKEH to -0.10f,
        TrackMood.TENDER_BLOSSOM to 0.74f,
        TrackMood.STORMY_DRAMA to -0.60f,
        TrackMood.COZY_HEARTH to 0.60f,
        TrackMood.MYSTIC_AURORA to -0.22f,
    )

    private val defaultArousal = mapOf(
        TrackMood.MELANCHOLIC_RAIN to -0.35f,
        TrackMood.GOLDEN_HOUR to -0.40f,
        TrackMood.EUPHORIC_ELECTRIC to 0.85f,
        TrackMood.DARK_RAGE to 0.90f,
        TrackMood.COSMIC_AMBIENT to -0.72f,
        TrackMood.CITY_BOKEH to -0.22f,
        TrackMood.TENDER_BLOSSOM to -0.50f,
        TrackMood.STORMY_DRAMA to 0.65f,
        TrackMood.COZY_HEARTH to -0.18f,
        TrackMood.MYSTIC_AURORA to 0.10f,
    )

    fun extractLyricsSnippet(lyrics: LyricsResult, maxChars: Int = 1200): String = when (lyrics) {
        is LyricsResult.Synced -> lyrics.lines.joinToString(" ") { it.text.trim() }.replace(Regex("\\s+"), " ").trim().take(maxChars)
        is LyricsResult.Plain -> lyrics.text.replace(Regex("\\s+"), " ").trim().take(maxChars)
        LyricsResult.Unavailable -> ""
    }

    fun classify(
        title: String,
        artists: String,
        lyricsSnippet: String = "",
        rhythm: AudioRhythmSnapshot? = null,
    ): TrackMoodResult {
        val haystack = "$title $artists $lyricsSnippet".lowercase()
        val scores = FloatArray(TrackMood.entries.size)
        if (haystack.isNotBlank()) {
            for (mood in TrackMood.entries) {
                val hits = moodKeywords[mood].orEmpty().count { haystack.contains(it) }
                if (hits > 0) {
                    scores[mood.index] += minOf(3.6f, hits * 1.15f)
                }
            }
        }

        val hasDsp = rhythm != null && (rhythm.energy > 0.02f || rhythm.estimatedBpm > 30f)
        var computedArousal = 0f
        if (hasDsp) {
            val eNorm = rhythm.energy * 2f - 1f
            val bpm = if (rhythm.estimatedBpm > 30f) rhythm.estimatedBpm else 100f
            val bNorm = ((bpm - 96f) / 48f).coerceIn(-1f, 1f)
            val dNorm = rhythm.dynamism * 2f - 1f
            computedArousal = (eNorm * 0.48f + bNorm * 0.34f + dNorm * 0.18f).coerceIn(-1f, 1f)
            when {
                computedArousal > 0.45f -> {
                    scores[TrackMood.EUPHORIC_ELECTRIC.index] += 1.4f
                    scores[TrackMood.DARK_RAGE.index] += 1.1f + if (rhythm.bassEnergy > 0.62f) 0.9f else 0f
                    scores[TrackMood.STORMY_DRAMA.index] += if (rhythm.dynamism > 0.60f) 0.9f else 0.4f
                }
                computedArousal < -0.45f -> {
                    scores[TrackMood.COSMIC_AMBIENT.index] += 1.3f
                    scores[TrackMood.MELANCHOLIC_RAIN.index] += 1.0f
                    scores[TrackMood.TENDER_BLOSSOM.index] += 0.9f
                    scores[TrackMood.GOLDEN_HOUR.index] += 0.7f
                }
                else -> {
                    scores[TrackMood.CITY_BOKEH.index] += 0.9f
                    scores[TrackMood.COZY_HEARTH.index] += 0.8f
                    scores[TrackMood.MYSTIC_AURORA.index] += 0.75f
                }
            }
            if (rhythm.highEnergy > 0.45f && bpm >= 115f) {
                scores[TrackMood.EUPHORIC_ELECTRIC.index] += 0.8f
            }
            if (rhythm.bassEnergy > 0.68f && rhythm.energy > 0.68f) {
                scores[TrackMood.DARK_RAGE.index] += 1.2f
            }
        }

        var bestIdx = TrackMood.CITY_BOKEH.index
        var bestScore = -1f
        for (i in scores.indices) {
            if (scores[i] > bestScore) {
                bestScore = scores[i]
                bestIdx = i
            }
        }
        val mood = if (bestScore <= 0.05f) TrackMood.CITY_BOKEH else TrackMood.entries[bestIdx]
        return TrackMoodResult(
            mood = mood,
            valence = defaultValence[mood] ?: 0f,
            arousal = if (hasDsp) computedArousal else (defaultArousal[mood] ?: 0f),
            confidence = (0.42f + maxOf(0f, bestScore) * 0.14f).coerceIn(0.35f, 0.82f),
            source = "heuristic",
        )
    }
}
