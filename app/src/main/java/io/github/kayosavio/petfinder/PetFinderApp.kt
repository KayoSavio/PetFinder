package io.github.kayosavio.petfinder

import android.app.Application
import org.maplibre.android.MapLibre

class PetFinderApp : Application() {
    override fun onCreate() {
        super.onCreate()
        MapLibre.getInstance(this)
    }
}
