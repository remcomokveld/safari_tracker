package dev.mokveld.safari.notifications

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import dev.mokveld.features.safari.R
import dev.mokveld.location.LocationService
import dev.mokveld.safari.SafariId
import dev.mokveld.safari.overview.SafariGraph
import dev.mokveld.safari.overview.SafariTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Notification actions open UI directly; no broadcast or service can silently finish a drive. */
class FinishSafariActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val id =
            intent.getStringExtra(SESSION_ID)?.let(::SafariId)
                ?: run {
                    finish()
                    return
                }
        val graph = (application as SafariGraph.Owner).safariGraph
        setContent {
            SafariTheme {
                val dark = isSystemInDarkTheme()
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !dark
                        isAppearanceLightNavigationBars = !dark
                    }
                }
                var activeId by remember { mutableStateOf<SafariId?>(null) }
                var loaded by remember { mutableStateOf(false) }
                // A null initial Compose value is distinct from the first durable storage result.
                LaunchedEffect(id) {
                    graph.safariDataSource.getActiveSessionStream().collect {
                        activeId = it?.id
                        loaded = true
                        if (it?.id != id) finish()
                    }
                }
                var finishing by remember { mutableStateOf(false) }
                var failed by remember { mutableStateOf(false) }
                val scope = rememberCoroutineScope()
                if (loaded && activeId == id)
                    AlertDialog(
                        onDismissRequest = { if (!finishing) finish() },
                        title = {
                            ConfirmationWindow()
                            Text(stringResource(R.string.drive_finish_confirmation))
                        },
                        text = {
                            Text(
                                stringResource(
                                    if (failed) R.string.drive_finish_failed
                                    else R.string.drive_finish_explanation,
                                ),
                            )
                        },
                        dismissButton = {
                            TextButton(enabled = !finishing, onClick = { finish() }) {
                                Text(stringResource(R.string.drive_keep_recording))
                            }
                        },
                        confirmButton = {
                            TextButton(
                                enabled = !finishing,
                                onClick = {
                                    finishing = true
                                    failed = false
                                    scope.launch {
                                        try {
                                            withContext(NonCancellable) {
                                                if (graph.safariDataSource.finishActiveSafari(id)) {
                                                    graph.development?.stop(
                                                        this@FinishSafariActivity,
                                                    )
                                                    stopService(
                                                        Intent(
                                                            this@FinishSafariActivity,
                                                            LocationService::class.java,
                                                        ),
                                                    )
                                                    // The normal journal is committed; legacy
                                                    // helper cleanup must not
                                                    // turn a successful Finish into a misleading
                                                    // recording error.
                                                    runCatching {
                                                        graph.fakeLocationProvider.reset()
                                                    }
                                                }
                                            }
                                            finish()
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (_: Exception) {
                                            failed = true
                                            finishing = false
                                        }
                                    }
                                },
                            ) {
                                Text(stringResource(R.string.drive_finish))
                            }
                        },
                    )
            }
        }
    }

    companion object {
        const val SESSION_ID = "dev.mokveld.safari.FINISH_SESSION_ID"
    }
}

@Composable
private fun ConfirmationWindow() {
    val view = LocalView.current
    val dark = isSystemInDarkTheme()
    SideEffect {
        // Compose's dialog owns a separate window from the transparent host activity.
        (view.parent as? DialogWindowProvider)?.window?.let { dialog ->
            WindowCompat.getInsetsController(dialog, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
            dialog.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            dialog.attributes = dialog.attributes.apply { dimAmount = 0.32f }
        }
    }
}
