package dev.mokveld.safari

import android.app.Application
import android.content.Context
import androidx.startup.AppInitializer
import androidx.startup.Initializer
import dev.mokveld.location.LocationUpdatesRequester
import dev.mokveld.safari.overview.SafariGraph
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.createGraphFactory
import logcat.AndroidLogcatLogger
import logcat.LogPriority

@DependencyGraph(scope = AppScope::class)
interface AppGraph {

    val safariGraph: SafariGraph

    val locationUpdatesRequesterFactory: LocationUpdatesRequester.Factory

    @DependencyGraph.Factory
    interface Factory {
        fun create(@Provides context: Application): AppGraph
    }
}

val Context.appGraph: AppGraph
    get() = AppInitializer.getInstance(this).initializeComponent(AppGraphInitializer::class.java)

class AppGraphInitializer : Initializer<AppGraph> {
    override fun create(context: Context): AppGraph {
        return createGraphFactory<AppGraph.Factory>().create(context.applicationContext as Application)
    }

    override fun dependencies(): List<Class<out Initializer<*>?>?> = emptyList()
}

class LogCatInitializer : Initializer<Unit> {
    override fun create(context: Context) {
        AndroidLogcatLogger.installOnDebuggableApp(
            context.applicationContext as Application,
            minPriority = LogPriority.VERBOSE
        )
    }

    override fun dependencies(): List<Class<out Initializer<*>?>?> = emptyList()
}