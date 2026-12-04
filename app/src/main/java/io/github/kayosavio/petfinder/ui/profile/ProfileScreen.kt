package io.github.kayosavio.petfinder.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kayosavio.petfinder.data.Levels
import io.github.kayosavio.petfinder.data.Medal
import io.github.kayosavio.petfinder.data.Profile
import io.github.kayosavio.petfinder.data.Repository
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen() {
    val scope = rememberCoroutineScope()
    var profile by remember { mutableStateOf<Profile?>(null) }
    var medals by remember { mutableStateOf<List<Medal>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }

    suspend fun load() {
        runCatching {
            profile = Repository.myProfile()
            profile?.let { medals = Repository.medals(it.id) }
            error = null
        }.onFailure { error = "Não foi possível carregar o perfil." }
    }

    LaunchedEffect(Unit) { load() }

    val p = profile
    if (p == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (error != null) Text(error!!) else CircularProgressIndicator()
        }
        return
    }

    val level = Levels.levelFor(p.xp)
    val from = Levels.xpForLevel(level)
    val to = Levels.xpForLevel(level + 1)
    val progress = (p.xp - from).toFloat() / (to - from)

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Spacer(Modifier.padding(top = 8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🐾", fontSize = 40.sp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.nickname, style = MaterialTheme.typography.headlineSmall)
                    Text("Nível $level · ${p.xp} XP", color = MaterialTheme.colorScheme.primary)
                }
                TextButton(onClick = { editing = true }) { Text("Editar") }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                Text("Faltam ${to - p.xp} XP para o nível ${level + 1}", style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("${p.sightingsCount}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("bichos fotografados")
                }
            }
        }
        item { Text("Medalhas", style = MaterialTheme.typography.titleMedium) }
        items(medals, key = { it.code }) { m -> MedalRow(m) }
        item {
            TextButton(onClick = { confirmSignOut = true }) { Text("Sair da conta") }
            Spacer(Modifier.padding(bottom = 16.dp))
        }
    }

    if (editing) {
        var name by remember { mutableStateOf(p.nickname) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Seu apelido") },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it.take(30) }, singleLine = true)
            },
            confirmButton = {
                Button(
                    enabled = name.trim().length in 2..30,
                    onClick = {
                        scope.launch {
                            runCatching { Repository.updateNickname(name.trim()) }
                            editing = false
                            load()
                        }
                    },
                ) { Text("Salvar") }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancelar") } },
        )
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("Sair da conta?") },
            text = {
                Text(
                    "Sua conta ainda não tem e-mail ligado. Se sair, você perde o acesso a este perfil " +
                        "e ao seu XP.",
                )
            },
            confirmButton = {
                TextButton(onClick = { scope.launch { runCatching { Repository.signOut() } } }) { Text("Sair mesmo") }
            },
            dismissButton = { Button(onClick = { confirmSignOut = false }) { Text("Ficar") } },
        )
    }
}

@Composable
private fun MedalRow(m: Medal) {
    val unlocked = m.awardedAt != null
    Card(
        Modifier.fillMaxWidth().alpha(if (unlocked) 1f else 0.45f),
        colors = if (unlocked) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (unlocked) m.icon else "🔒", fontSize = 28.sp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(m.name, fontWeight = FontWeight.Bold)
                Text(m.description, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
