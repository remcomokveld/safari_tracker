package dev.mokveld.safari

import android.app.Application
import androidx.startup.AppInitializer
import dev.mokveld.safari.overview.SafariGraph

class SafariApplication : Application(), SafariGraph.Owner {
    override val safariGraph: SafariGraph by lazy {
        AppInitializer.getInstance(this)
            .initializeComponent(AppGraphInitializer::class.java)
            .safariGraph
    }
}
