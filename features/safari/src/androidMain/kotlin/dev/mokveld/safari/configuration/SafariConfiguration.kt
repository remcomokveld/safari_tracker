package dev.mokveld.safari.configuration

import android.app.Activity
import android.content.Context
import androidx.activity.ComponentActivity
import dev.mokveld.safari.data.SafariState
import dev.mokveld.safari.data.Waypoint

/** Values supplied by the application for its current build variant. */
interface SafariConfiguration {
    val developmentMode: Boolean
    val mapTilerKey: String
    val communityEndpoint: String
}

/** Variant behavior is supplied by the application graph. */
interface DevelopmentFeatures {
    val communityEndpoint: String
        get() = ""

    fun openCommunityAccess(context: Context)

    fun safariState(activity: ComponentActivity, normal: SafariState): SafariState = normal

    fun resume(activity: ComponentActivity) = Unit

    fun idleWaypoint(): Waypoint? = null

    fun stop(context: Context) = Unit

    fun launchMapStyle(activity: Activity?, styleUrl: String): String = styleUrl
}
