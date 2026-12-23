package dev.mokveld.safari.data.local

import app.cash.sqldelight.ColumnAdapter
import dev.mokveld.foundation.common.database.SqlDriverFactory
import dev.mokveld.safari.SafariId
import dev.mokveld.safari.data.Waypoint.Point
import kotlin.time.Duration
import kotlin.time.Instant

fun createSafariDatabase(driverFactory: SqlDriverFactory) =
    SafariDatabase(
        driver = driverFactory.create(SafariDatabase.Schema, "safari"),
        safariSessionAdapter =
            SafariSession.Adapter(
                idAdapter = SafariIdAdapter,
                startTimeAdapter = InstantAdapter,
                endTimeAdapter = InstantAdapter,
            ),
        sightingAdapter =
            Sighting.Adapter(
                safariIdAdapter = SafariIdAdapter,
                timeAdapter = InstantAdapter,
                locationAdapter = PointAdapter,
            ),
        communityOutboxAdapter =
            CommunityOutbox.Adapter(
                observedAtAdapter = InstantAdapter,
            ),
        communitySightingAdapter =
            CommunitySighting.Adapter(
                observedAtAdapter = InstantAdapter,
                receivedAtAdapter = InstantAdapter,
            ),
        confirmationOwnAdapter = ConfirmationOwn.Adapter(observedAtAdapter = InstantAdapter),
        communityConfirmationAdapter =
            CommunityConfirmation.Adapter(
                observedAtAdapter = InstantAdapter,
                receivedAtAdapter = InstantAdapter,
            ),
        confirmationRefreshAdapter =
            ConfirmationRefresh.Adapter(refreshedAtAdapter = InstantAdapter),
        communityRefreshAdapter =
            CommunityRefresh.Adapter(
                refreshedAtAdapter = InstantAdapter,
                visibilityWindowAdapter = DurationAdapter,
            ),
        waypointAdapter =
            Waypoint.Adapter(
                timeAdapter = InstantAdapter,
                safariIdAdapter = SafariIdAdapter,
                locationAdapter = PointAdapter,
            ),
    )

object SafariIdAdapter : ColumnAdapter<SafariId, String> {
    override fun decode(databaseValue: String): SafariId = SafariId(databaseValue)

    override fun encode(value: SafariId): String = value.id
}

object InstantAdapter : ColumnAdapter<Instant, String> {
    override fun decode(databaseValue: String): Instant = Instant.parse(databaseValue)

    override fun encode(value: Instant): String = value.toString()
}

object DurationAdapter : ColumnAdapter<Duration, String> {
    override fun decode(databaseValue: String): Duration = Duration.parseIsoString(databaseValue)

    override fun encode(value: Duration): String = value.toIsoString()
}

object PointAdapter : ColumnAdapter<Point, String> {
    override fun encode(value: Point): String = "${value.lat}:${value.long}"

    override fun decode(databaseValue: String): Point {
        return databaseValue.split(":").let { Point(it.first().toDouble(), it.last().toDouble()) }
    }
}
