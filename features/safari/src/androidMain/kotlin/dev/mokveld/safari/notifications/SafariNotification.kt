package dev.mokveld.safari.notifications

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import dev.mokveld.features.safari.R
import dev.mokveld.safari.SafariId

/** Dismissal never finishes a safari. Only the explicit, session-bound confirmation can do so. */
fun safariNotification(
    context: Context,
    channel: String,
    replay: Boolean,
    sessionId: SafariId? = null,
): Notification {
    val open =
        Intent()
            .setClassName(context.packageName, "dev.mokveld.safari.MainActivity")
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    val title =
        when {
            replay -> R.string.drive_replay_notification
            sessionId != null -> R.string.drive_active_notification
            else -> R.string.drive_locating_notification
        }
    val detail =
        when {
            replay -> R.string.drive_replay_notification_detail
            sessionId != null -> R.string.drive_active_notification_detail
            else -> R.string.drive_waiting_location
        }
    return NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.baseline_location_on_24)
        .setContentTitle(context.getString(title))
        .setContentText(context.getString(detail))
        .setContentIntent(
            PendingIntent.getActivity(
                context,
                0,
                open,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .apply {
            if (sessionId != null) {
                val confirm =
                    Intent(context, FinishSafariActivity::class.java)
                        .setData(
                            Uri.Builder()
                                .scheme("safari")
                                .authority("finish")
                                .appendPath(sessionId.id)
                                .build(),
                        )
                        .putExtra(FinishSafariActivity.SESSION_ID, sessionId.id)
                addAction(
                    0,
                    context.getString(R.string.drive_finish),
                    PendingIntent.getActivity(
                        context,
                        1,
                        confirm,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                )
            }
        }
        .build()
}
