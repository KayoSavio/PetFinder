package io.github.kayosavio.petfinder.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class Species(val db: String, val label: String, val emoji: String) {
    CAO("cao", "Cão", "🐶"),
    GATO("gato", "Gato", "🐱"),
    OUTRO("outro", "Outro", "🐾");

    companion object {
        fun fromDb(v: String) = entries.firstOrNull { it.db == v } ?: OUTRO
    }
}

enum class Condition(val db: String, val label: String) {
    BEM("bem", "Parece bem"),
    MAGRO("magro", "Magro"),
    MACHUCADO("machucado", "Machucado"),
    DOENTE("doente", "Doente");

    val isAlert get() = this == MACHUCADO || this == DOENTE

    companion object {
        fun fromDb(v: String) = entries.firstOrNull { it.db == v } ?: BEM
    }
}

@Serializable
data class Profile(
    val id: String,
    val nickname: String,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val xp: Int = 0,
    @SerialName("sightings_count") val sightingsCount: Int = 0,
)

@Serializable
data class SightingPin(
    val id: String,
    val species: String,
    val condition: String,
    val lat: Double,
    val lng: Double,
    @SerialName("photo_path") val photoPath: String,
    @SerialName("taken_at") val takenAt: String,
    @SerialName("animal_id") val animalId: String? = null,
    val nickname: String? = null,
)

@Serializable
data class NearbyAnimal(
    val id: String,
    val species: String,
    val name: String? = null,
    @SerialName("cover_photo_path") val coverPhotoPath: String? = null,
    @SerialName("last_seen_at") val lastSeenAt: String? = null,
    @SerialName("sightings_count") val sightingsCount: Int = 0,
    @SerialName("distance_m") val distanceM: Double = 0.0,
)

@Serializable
data class CreateSightingResult(
    @SerialName("sighting_id") val sightingId: String,
    @SerialName("animal_id") val animalId: String? = null,
    @SerialName("xp_awarded") val xpAwarded: Int,
    @SerialName("total_xp") val totalXp: Int,
    val level: Int,
    @SerialName("cooldown_until") val cooldownUntil: String? = null,
    @SerialName("new_medals") val newMedals: List<String> = emptyList(),
)

@Serializable
data class Medal(
    val code: String,
    val name: String,
    val description: String,
    val icon: String,
    @SerialName("awarded_at") val awardedAt: String? = null,
)

@Serializable
data class RankingEntry(
    val id: String,
    val nickname: String,
    val xp: Int,
    val level: Int,
    @SerialName("sightings_count") val sightingsCount: Int,
)

/** Mesma fórmula do banco (level_for_xp): nível N exige 50*(N-1)^2 XP. */
object Levels {
    fun levelFor(xp: Int): Int = kotlin.math.floor(kotlin.math.sqrt(xp.coerceAtLeast(0) / 50.0)).toInt() + 1
    fun xpForLevel(level: Int): Int = 50 * (level - 1) * (level - 1)
}
