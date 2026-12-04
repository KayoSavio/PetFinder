package io.github.kayosavio.petfinder.ui.ranking

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.kayosavio.petfinder.data.RankingEntry
import io.github.kayosavio.petfinder.data.Repository

@Composable
fun RankingScreen() {
    var list by remember { mutableStateOf<List<RankingEntry>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val me = Repository.currentUserId

    LaunchedEffect(Unit) {
        runCatching { Repository.leaderboard() }
            .onSuccess { list = it }
            .onFailure { error = "Não foi possível carregar o ranking." }
    }

    val entries = list
    if (entries == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (error != null) Text(error!!) else CircularProgressIndicator()
        }
        return
    }

    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item { Text("Ranking de anjos 🐾", style = MaterialTheme.typography.headlineSmall) }
        itemsIndexed(entries, key = { _, e -> e.id }) { i, e ->
            val medal = when (i) { 0 -> "🥇"; 1 -> "🥈"; 2 -> "🥉"; else -> "${i + 1}º" }
            Row(
                Modifier.fillMaxWidth()
                    .background(if (e.id == me) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
                    .padding(vertical = 10.dp, horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(medal, modifier = Modifier.width(40.dp), fontWeight = FontWeight.Bold)
                Column(Modifier.weight(1f)) {
                    Text(e.nickname, fontWeight = FontWeight.Medium)
                    Text("Nível ${e.level} · ${e.sightingsCount} fotos", style = MaterialTheme.typography.bodySmall)
                }
                Text("${e.xp} XP", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
        }
    }
}
