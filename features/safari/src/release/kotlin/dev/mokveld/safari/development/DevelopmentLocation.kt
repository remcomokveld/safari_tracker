package dev.mokveld.safari.development

import androidx.activity.ComponentActivity
import dev.mokveld.safari.data.SafariState
import dev.mokveld.safari.data.Waypoint

fun developmentSafariState(activity: ComponentActivity, normal: SafariState): SafariState = normal
fun resumeDevelopmentDrive(activity: ComponentActivity) = Unit
fun developmentIdleWaypoint(): Waypoint? = null
fun stopDevelopmentDrive(context: android.content.Context) = Unit
fun developmentLaunchMapStyle(activity: android.app.Activity?, styleUrl: String): String = styleUrl
