package io.github.kayosavio.petfinder.ui.map

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import io.github.kayosavio.petfinder.data.Condition
import io.github.kayosavio.petfinder.data.Repository
import io.github.kayosavio.petfinder.data.SightingPin
import io.github.kayosavio.petfinder.data.Species
import io.github.kayosavio.petfinder.util.LocationHelper
import io.github.kayosavio.petfinder.util.TimeText
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

// Mapa gratuito (OpenStreetMap via OpenFreeMap): sem chave, sem cartão de crédito.
private const val MAP_STYLE = "https://tiles.openfreemap.org/styles/liberty"
private val VOLTA_REDONDA = LatLng(-22.5231, -44.1042)
private const val SOURCE_ID = "sightings"
private const val LAYER_ID = "sightings-layer"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(onTakePhoto: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var pins by remember { mutableStateOf<Map<String, SightingPin>>(emptyMap()) }
    var selected by remember { mutableStateOf<SightingPin?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loadJob by remember { mutableStateOf<Job?>(null) }

    val mapView = remember {
        MapView(context).apply { onCreate(null) }
    }

    fun reload(m: MapLibreMap) {
        val bounds = m.projection.visibleRegion.latLngBounds
        loadJob?.cancel()
        loadJob = scope.launch {
            delay(300) // evita consultar a cada pequeno movimento
            runCatching {
                Repository.sightingsInArea(
                    bounds.latitudeSouth, bounds.longitudeWest, bounds.latitudeNorth, bounds.longitudeEast,
                )
            }.onSuccess { list ->
                error = null
                pins = list.associateBy { it.id }
                val features = list.map { p ->
                    Feature.fromGeometry(Point.fromLngLat(p.lng, p.lat)).apply {
                        addStringProperty("id", p.id)
                        addBooleanProperty("alert", Condition.fromDb(p.condition).isAlert)
                    }
                }
                m.style?.getSourceAs<GeoJsonSource>(SOURCE_ID)
                    ?.setGeoJson(FeatureCollection.fromFeatures(features))
            }.onFailure { error = "Sem conexão com o servidor" }
        }
    }

    fun centerOnMe() {
        val m = map ?: return
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return
        scope.launch {
            LocationHelper.current(context)?.let {
                m.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(it.latitude, it.longitude), 15.0))
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result -> if (result.values.any { it }) centerOnMe() }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = {
                mapView.also { mv ->
                    mv.getMapAsync { m ->
                        map = m
                        m.cameraPosition = CameraPosition.Builder().target(VOLTA_REDONDA).zoom(13.0).build()
                        m.setStyle(Style.Builder().fromUri(MAP_STYLE)) { style ->
                            style.addSource(GeoJsonSource(SOURCE_ID))
                            style.addLayer(
                                CircleLayer(LAYER_ID, SOURCE_ID).withProperties(
                                    PropertyFactory.circleRadius(9f),
                                    PropertyFactory.circleColor(
                                        Expression.switchCase(
                                            Expression.get("alert"), Expression.color(Color.parseColor("#D32F2F")),
                                            Expression.color(Color.parseColor("#F57C00")),
                                        ),
                                    ),
                                    PropertyFactory.circleStrokeColor(Color.WHITE),
                                    PropertyFactory.circleStrokeWidth(2f),
                                ),
                            )
                            reload(m)
                        }
                        m.addOnCameraIdleListener { reload(m) }
                        m.addOnMapClickListener { latLng ->
                            val screen = m.projection.toScreenLocation(latLng)
                            val feature = m.queryRenderedFeatures(screen, LAYER_ID).firstOrNull()
                            val id = feature?.getStringProperty("id")
                            selected = id?.let { pins[it] }
                            selected != null
                        }
                        // Pede localização para centralizar no usuário
                        permissionLauncher.launch(
                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                        )
                    }
                }
            },
        )

        error?.let {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.align(Alignment.TopCenter).padding(12.dp),
            ) { Text(it, Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) }
        }

        Column(
            Modifier.align(Alignment.BottomEnd).padding(16.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SmallFloatingActionButton(onClick = { centerOnMe() }) {
                Icon(Icons.Filled.LocationOn, contentDescription = "Minha localização")
            }
            ExtendedFloatingActionButton(
                onClick = onTakePhoto,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Fotografar bicho") },
            )
        }
    }

    selected?.let { pin ->
        ModalBottomSheet(onDismissRequest = { selected = null }) {
            SightingDetail(pin)
        }
    }
}

@Composable
private fun SightingDetail(pin: SightingPin) {
    val species = Species.fromDb(pin.species)
    val condition = Condition.fromDb(pin.condition)
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AsyncImage(
            model = Repository.photoUrl(pin.photoPath),
            contentDescription = "Foto do bicho",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(12.dp)),
        )
        Text("${species.emoji} ${species.label}", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(onClick = {}, label = { Text(condition.label) })
            AssistChip(onClick = {}, label = { Text("${TimeText.ago(pin.takenAt)} (${TimeText.localHour(pin.takenAt)})") })
        }
        pin.nickname?.let { Text("Visto por $it", style = MaterialTheme.typography.bodyMedium) }
        if (pin.animalId != null) {
            Text("Este bicho já tem cadastro de rua.", style = MaterialTheme.typography.bodySmall)
        }
    }
}
