package dev.mokveld.safari

import dev.mokveld.safari.community.GeoPoint
import dev.mokveld.safari.community.ParkCatalogue
import dev.mokveld.safari.data.Waypoint

fun Waypoint.isInPark(catalogue: ParkCatalogue): Boolean =
    catalogue.contains(GeoPoint(location.lat, location.long))
