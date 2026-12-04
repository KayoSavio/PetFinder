package io.github.kayosavio.petfinder.data

import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.UUID

object Repository {
    private val client get() = Supabase.client

    val currentUserId: String? get() = client.auth.currentUserOrNull()?.id

    suspend fun signInAnonymously(nickname: String) {
        client.auth.signInAnonymously(data = buildJsonObject { put("nickname", nickname) })
    }

    suspend fun signOut() = client.auth.signOut()

    suspend fun myProfile(): Profile? {
        val uid = currentUserId ?: return null
        return client.from("profiles").select { filter { eq("id", uid) } }.decodeSingleOrNull<Profile>()
    }

    suspend fun updateNickname(nickname: String) {
        val uid = currentUserId ?: return
        client.from("profiles").update({ set("nickname", nickname) }) { filter { eq("id", uid) } }
    }

    fun photoUrl(path: String): String = client.storage.from(Supabase.PHOTO_BUCKET).publicUrl(path)

    /** Envia a foto (já comprimida) e devolve o caminho no bucket. */
    suspend fun uploadPhoto(jpeg: ByteArray): String {
        val uid = currentUserId ?: error("Não autenticado")
        val path = "$uid/${UUID.randomUUID()}.jpg"
        client.storage.from(Supabase.PHOTO_BUCKET).upload(path, jpeg) {
            upsert = false
            contentType = ContentType.Image.JPEG
        }
        return path
    }

    suspend fun createSighting(
        lat: Double,
        lng: Double,
        accuracyM: Float?,
        species: Species,
        condition: Condition,
        photoPath: String,
        animalId: String?,
        newAnimal: Boolean,
        note: String?,
    ): CreateSightingResult {
        val params = buildJsonObject {
            put("p_lat", lat)
            put("p_lng", lng)
            put("p_species", species.db)
            put("p_photo_path", photoPath)
            put("p_condition", condition.db)
            put("p_animal_id", animalId)
            put("p_new_animal", newAnimal)
            put("p_note", note)
            put("p_accuracy_m", accuracyM)
        }
        return client.postgrest.rpc("create_sighting", params).decodeList<CreateSightingResult>().first()
    }

    suspend fun sightingsInArea(minLat: Double, minLng: Double, maxLat: Double, maxLng: Double): List<SightingPin> {
        val params = buildJsonObject {
            put("p_min_lat", minLat)
            put("p_min_lng", minLng)
            put("p_max_lat", maxLat)
            put("p_max_lng", maxLng)
        }
        return client.postgrest.rpc("sightings_in_area", params).decodeList()
    }

    suspend fun nearbyAnimals(lat: Double, lng: Double): List<NearbyAnimal> {
        val params = buildJsonObject {
            put("p_lat", lat)
            put("p_lng", lng)
        }
        return client.postgrest.rpc("nearby_animals", params).decodeList()
    }

    suspend fun medals(userId: String): List<Medal> =
        client.postgrest.rpc("medals_for", buildJsonObject { put("p_user", userId) }).decodeList()

    suspend fun leaderboard(): List<RankingEntry> =
        client.postgrest.rpc("leaderboard", buildJsonObject { put("p_limit", 50) }).decodeList()
}
