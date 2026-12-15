package dev.mokveld.safari

import dev.mokveld.safari.data.Waypoint

fun Waypoint.isInKruger(): Boolean {
    return location.long in 26.8779..37.6445 && location.lat in -26.7754..-21.2898
}