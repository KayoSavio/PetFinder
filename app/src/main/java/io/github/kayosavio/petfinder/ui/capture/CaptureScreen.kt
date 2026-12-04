package io.github.kayosavio.petfinder.ui.capture

import android.Manifest
import android.content.Context
import android.location.Location
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.kayosavio.petfinder.data.Condition
import io.github.kayosavio.petfinder.data.CreateSightingResult
import io.github.kayosavio.petfinder.data.NearbyAnimal
import io.github.kayosavio.petfinder.data.Repository
import io.github.kayosavio.petfinder.data.Species
import io.github.kayosavio.petfinder.util.Images
import io.github.kayosavio.petfinder.util.LocationHelper
import io.github.kayosavio.petfinder.util.TimeText
import io.github.kayosavio.petfinder.ui.theme.AlertRed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Qual bicho é: um já cadastrado perto, um novo, ou "não sei". */
private sealed interface AnimalChoice {
    data object Unknown : AnimalChoice
    data object New : AnimalChoice
    data class Existing(val id: String) : AnimalChoice
}

private val MEDAL_NAMES = mapOf(
    "primeira_foto" to "📸 Primeiro clique",
    "dez_fotos" to "👀 Olheiro",
    "cinquenta_fotos" to "🚶 Patrulha",
    "cem_fotos" to "🛡️ Guardião do bairro",
    "descobridor" to "🔎 Descobridor",
    "olho_de_anjo" to "❤️‍🩹 Olho de anjo",
    "heroi" to "🦸 Herói",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CaptureScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var captureUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var photoUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var location by remember { mutableStateOf<Location?>(null) }
    var locationError by remember { mutableStateOf<String?>(null) }
    var species by rememberSaveable { mutableStateOf(Species.CAO) }
    var condition by rememberSaveable { mutableStateOf(Condition.BEM) }
    var note by rememberSaveable { mutableStateOf("") }
    var nearby by remember { mutableStateOf<List<NearbyAnimal>>(emptyList()) }
    var choice by remember { mutableStateOf<AnimalChoice>(AnimalChoice.Unknown) }
    var sending by remember { mutableStateOf(false) }
    var sendError by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<CreateSightingResult?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) photoUri = captureUri else if (photoUri == null) onDone()
    }

    fun openCamera() {
        val uri = Images.newCaptureUri(context)
        captureUri = uri
        cameraLauncher.launch(uri)
    }

    suspend fun fetchLocation(ctx: Context) {
        locationError = null
        val loc = LocationHelper.current(ctx)
        if (loc == null) {
            locationError = "Não consegui pegar sua localização. Ligue o GPS e tente de novo."
        } else {
            location = loc
            nearby = runCatching { Repository.nearbyAnimals(loc.latitude, loc.longitude) }.getOrDefault(emptyList())
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        if (granted.values.any { it }) {
            scope.launch { fetchLocation(context) }
            if (photoUri == null) openCamera()
        } else {
            locationError = "O PetFinder precisa da localização para marcar onde o bicho foi visto."
        }
    }

    LaunchedEffect(Unit) {
        permissionLauncher.launch(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
        )
    }

    BackHandler(enabled = !sending) { onDone() }

    fun send() {
        val uri = photoUri ?: return
        val loc = location ?: return
        sending = true
        sendError = null
        scope.launch {
            runCatching {
                val jpeg = withContext(Dispatchers.IO) { Images.compress(context, uri) }
                val path = Repository.uploadPhoto(jpeg)
                Repository.createSighting(
                    lat = loc.latitude,
                    lng = loc.longitude,
                    accuracyM = if (loc.hasAccuracy()) loc.accuracy else null,
                    species = species,
                    condition = condition,
                    photoPath = path,
                    animalId = (choice as? AnimalChoice.Existing)?.id,
                    newAnimal = choice == AnimalChoice.New,
                    note = note.ifBlank { null },
                )
            }.onSuccess { result = it }
                .onFailure { sendError = it.message ?: "Erro ao enviar" }
            sending = false
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Novo avistamento", style = MaterialTheme.typography.headlineSmall)

        if (photoUri != null) {
            AsyncImage(
                model = photoUri,
                contentDescription = "Foto tirada",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(12.dp))
                    .clickable { openCamera() },
            )
            Text("Toque na foto para tirar outra.", style = MaterialTheme.typography.bodySmall)
        } else {
            OutlinedButton(onClick = { openCamera() }, modifier = Modifier.fillMaxWidth()) { Text("Abrir câmera") }
        }

        when {
            location != null -> Text(
                "📍 Localização ok (±${location!!.accuracy.toInt()} m)",
                style = MaterialTheme.typography.bodyMedium,
            )
            locationError != null -> {
                Text(locationError!!, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { scope.launch { fetchLocation(context) } }) { Text("Tentar de novo") }
            }
            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Pegando localização…")
            }
        }

        Text("Que bicho é?", fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Species.entries.forEach { s ->
                FilterChip(
                    selected = species == s,
                    onClick = { species = s; choice = AnimalChoice.Unknown },
                    label = { Text("${s.emoji} ${s.label}") },
                )
            }
        }

        Text("Como ele está?", fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Condition.entries.forEach { c ->
                FilterChip(
                    selected = condition == c,
                    onClick = { condition = c },
                    label = { Text(c.label, color = if (c.isAlert && condition == c) AlertRed else MaterialTheme.colorScheme.onSurface) },
                )
            }
        }
        if (condition.isAlert) {
            Text(
                "Obrigado pelo alerta! Em breve o app vai avisar quem está perto para ajudar.",
                style = MaterialTheme.typography.bodySmall,
                color = AlertRed,
            )
        }

        if (species != Species.OUTRO) {
            Text("Já foi visto por aqui?", fontWeight = FontWeight.Bold)
            val sameSpecies = nearby.filter { it.species == species.db }
            if (sameSpecies.isNotEmpty()) {
                Text("Bichos cadastrados perto de você. Toque se for um destes:", style = MaterialTheme.typography.bodySmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(sameSpecies, key = { it.id }) { a ->
                        val sel = choice == AnimalChoice.Existing(a.id)
                        Card(
                            modifier = Modifier.width(110.dp).clickable {
                                choice = if (sel) AnimalChoice.Unknown else AnimalChoice.Existing(a.id)
                            },
                            border = if (sel) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null,
                        ) {
                            AsyncImage(
                                model = a.coverPhotoPath?.let { Repository.photoUrl(it) },
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().height(90.dp),
                            )
                            Text(
                                a.name ?: "${a.distanceM.toInt()} m daqui",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(6.dp),
                            )
                            a.lastSeenAt?.let {
                                Text(
                                    TimeText.ago(it),
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(start = 6.dp, bottom = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = choice == AnimalChoice.New,
                    onClick = { choice = if (choice == AnimalChoice.New) AnimalChoice.Unknown else AnimalChoice.New },
                    label = { Text("É um bicho novo (cadastrar)") },
                )
                FilterChip(
                    selected = choice == AnimalChoice.Unknown,
                    onClick = { choice = AnimalChoice.Unknown },
                    label = { Text("Não sei") },
                )
            }
        }

        OutlinedTextField(
            value = note,
            onValueChange = { note = it.take(280) },
            label = { Text("Observação (opcional)") },
            placeholder = { Text("Ex.: caramelo, coleira azul, mancando") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
        )

        sendError?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        Button(
            onClick = { send() },
            enabled = photoUri != null && location != null && !sending,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            if (sending) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) else Text("Enviar")
        }
        TextButton(onClick = onDone, enabled = !sending, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Cancelar")
        }
    }

    result?.let { r ->
        AlertDialog(
            onDismissRequest = onDone,
            confirmButton = { Button(onClick = onDone) { Text("Beleza!") } },
            title = { Text(if (r.xpAwarded > 0) "+${r.xpAwarded} XP 🎉" else "Foto registrada 👍") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (r.xpAwarded == 0) {
                        val until = r.cooldownUntil?.let { TimeText.localHour(it) }
                        Text(
                            if (until != null) {
                                "Você já fotografou esse bicho aqui há pouco. A foto conta para o mapa, " +
                                    "mas XP de novo só depois das $until."
                            } else {
                                "Você chegou no limite de XP de hoje. A foto conta para o mapa mesmo assim!"
                            },
                        )
                    }
                    Text("Total: ${r.totalXp} XP · Nível ${r.level}", fontWeight = FontWeight.Bold)
                    if (r.newMedals.isNotEmpty()) {
                        Text("Medalha nova!", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        r.newMedals.forEach { Text(MEDAL_NAMES[it] ?: it) }
                    }
                }
            },
        )
    }
}
