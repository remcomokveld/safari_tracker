package dev.mokveld.safari

import android.app.Application
import androidx.startup.AppInitializer
import dev.mokveld.safari.overview.SafariGraph

class SafariApplication : Application(), SafariGraph.Owner {
    val configuration: dev.mokveld.safari.configuration.SafariConfiguration =
        object : dev.mokveld.safari.configuration.SafariConfiguration {
            override val developmentMode = BuildConfig.DEBUG
            override val mapTilerKey = BuildConfig.MAPTILER_API_KEY
            override val communityEndpoint = BuildConfig.COMMUNITY_ENDPOINT
        }
    val communityProvisioning: CommunityProvisioning =
        if (BuildConfig.DEBUG) BuildCommunityAccess(BuildConfig.COMMUNITY_TESTER_TOKEN)
        else object : CommunityProvisioning {
            override suspend fun provision(context: android.content.Context, repository: dev.mokveld.safari.community.CommunityAccessRepository) = Unit
        }
    val development: dev.mokveld.safari.configuration.DevelopmentFeatures by lazy {
        if (BuildConfig.DEBUG) dev.mokveld.safari.development.AndroidDevelopmentFeatures()
        else object : dev.mokveld.safari.configuration.DevelopmentFeatures {}
    }

    override val safariGraph: SafariGraph by lazy {
        AppInitializer.getInstance(this)
            .initializeComponent(AppGraphInitializer::class.java).safariGraph
    }
}