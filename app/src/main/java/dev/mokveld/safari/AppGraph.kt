package dev.mokveld.safari

import android.app.Application
import android.content.Context
import androidx.startup.AppInitializer
import androidx.startup.Initializer
import dev.mokveld.foundation.common.datastore.StorageNamespace
import dev.mokveld.location.LocationUpdatesRequester
import dev.mokveld.safari.community.CommunityProvisioning
import dev.mokveld.safari.configuration.DevelopmentFeatures
import dev.mokveld.safari.configuration.SafariConfiguration
import dev.mokveld.safari.data.local.SightingPhotoStore
import dev.mokveld.safari.overview.SafariGraph
import dev.mokveld.safari.storage.StorageSchema
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.OptionalBinding
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.createGraphFactory
import logcat.AndroidLogcatLogger
import logcat.LogPriority

@DependencyGraph(scope = AppScope::class)
interface AppGraph {

    @OptionalBinding
    val communityProvisioning: CommunityProvisioning?
        get() = null

    @Provides
    fun storageNamespace(development: DevelopmentFeatures? = null): StorageNamespace =
        StorageNamespace(if (development != null) StorageSchema.HASH else null)

    @Provides
    fun configuration(development: DevelopmentFeatures? = null): SafariConfiguration =
        object : SafariConfiguration {
            override val developmentMode = development != null
            override val mapTilerKey = BuildConfiguration.mapTilerKey
            override val communityEndpoint = development?.communityEndpoint.orEmpty()
        }

    val photoStore: SightingPhotoStore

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
        val application = context.applicationContext as SafariApplication
        return createGraphFactory<AppGraph.Factory>().create(application)
    }

    override fun dependencies(): List<Class<out Initializer<*>?>?> = emptyList()
}

class LogCatInitializer : Initializer<Unit> {
    override fun create(context: Context) {
        AndroidLogcatLogger.installOnDebuggableApp(
            context.applicationContext as Application,
            minPriority = LogPriority.VERBOSE,
        )
    }

    override fun dependencies(): List<Class<out Initializer<*>?>?> = emptyList()
}
