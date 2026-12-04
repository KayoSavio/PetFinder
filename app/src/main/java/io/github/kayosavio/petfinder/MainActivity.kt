package io.github.kayosavio.petfinder

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.kayosavio.petfinder.data.Supabase
import io.github.kayosavio.petfinder.ui.capture.CaptureScreen
import io.github.kayosavio.petfinder.ui.map.MapScreen
import io.github.kayosavio.petfinder.ui.onboarding.NotConfiguredScreen
import io.github.kayosavio.petfinder.ui.onboarding.OnboardingScreen
import io.github.kayosavio.petfinder.ui.profile.ProfileScreen
import io.github.kayosavio.petfinder.ui.ranking.RankingScreen
import io.github.kayosavio.petfinder.ui.theme.PetFinderTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PetFinderTheme {
                if (!Supabase.isConfigured) {
                    NotConfiguredScreen()
                } else {
                    val status by Supabase.client.auth.sessionStatus.collectAsState()
                    when (status) {
                        is SessionStatus.Authenticated -> MainNav()
                        is SessionStatus.NotAuthenticated -> OnboardingScreen()
                        else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                }
            }
        }
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("map", "Mapa", Icons.Filled.Place),
    Tab("ranking", "Ranking", Icons.Filled.Star),
    Tab("profile", "Perfil", Icons.Filled.Person),
)

@Composable
private fun MainNav() {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    Scaffold(
        bottomBar = {
            if (route != "capture") {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = {
                                nav.navigate(tab.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = "map", modifier = Modifier.padding(padding)) {
            composable("map") { MapScreen(onTakePhoto = { nav.navigate("capture") }) }
            composable("ranking") { RankingScreen() }
            composable("profile") { ProfileScreen() }
            composable("capture") { CaptureScreen(onDone = { nav.popBackStack() }) }
        }
    }
}

