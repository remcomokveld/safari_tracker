package dev.mokveld.safari

import android.os.Bundle
import android.util.Log
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle.State.STARTED
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import dev.mokveld.safari.community.BundledParkCatalogue
import dev.mokveld.safari.demo.DemoHost
import dev.mokveld.safari.features.safari.AddSightingNavKey
import dev.mokveld.safari.features.safari.HomeNavKey
import dev.mokveld.safari.features.safari.WishListNavKey
import dev.mokveld.safari.offline.PreparedSafariState
import dev.mokveld.safari.offline.RequiredOfflineMaps
import dev.mokveld.safari.overview.HomeScreen
import dev.mokveld.safari.overview.LocalSafariGraph
import dev.mokveld.safari.overview.SafariTheme
import dev.mokveld.safari.sightings.add.AddSightingScreen
import dev.mokveld.safari.sightings.add.LocalSightingPhotoStore
import dev.mokveld.safari.sightings.add.SightingDraftRecovery
import dev.mokveld.safari.startup.LaunchReadyReason
import dev.mokveld.safari.startup.LaunchSplashGate
import dev.mokveld.safari.startup.LocalLaunchReady
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private val launchSplash by lazy {
        LaunchSplashGate(
            lifecycleScope,
            onReleased = { reason ->
                if (appGraph.safariGraph.configuration.developmentMode)
                    Log.d("SafariSplash", "Released: $reason")
            },
        )
    }

    override fun onDestroy() {
        launchSplash.release(LaunchReadyReason.Destroyed)
        super.onDestroy()
    }

    override fun onStart() {
        super.onStart()
        appGraph.safariGraph.development?.resume(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Keep only the native overlay: the app and map must draw to produce Full events.
        // Never use a pre-draw keep condition for map readiness.
        splash.setOnExitAnimationListener { provider -> launchSplash.attach(provider::remove) }
        enableEdgeToEdge()
        val safariGraph = appGraph.safariGraph
        val prepared =
            PreparedSafariState(
                safariGraph.safariState,
                RequiredOfflineMaps.get(application)::verifyReady,
            )
        val safariState = safariGraph.development?.safariState(this, prepared) ?: prepared
        if (!safariGraph.configuration.developmentMode) {
            val locationUpdatesRequester = appGraph.locationUpdatesRequesterFactory.create(this)
            lifecycleScope.launch {
                repeatOnLifecycle(STARTED) { locationUpdatesRequester.requestIn(this) }
            }
        }

        setContent {
            val catalogueReady by
                produceState(false) {
                    BundledParkCatalogue.load()
                    value = true
                }
            if (!catalogueReady) return@setContent
            CompositionLocalProvider(
                LocalSightingPhotoStore provides appGraph.photoStore,
                LocalSafariGraph provides safariGraph,
                LocalLaunchReady provides launchSplash::release,
            ) {
                context(safariState, appGraph) {
                    SafariTheme {
                        val darkTheme = isSystemInDarkTheme()
                        SideEffect {
                            // Configuration changes are handled in place, so update icon
                            // contrast when Compose observes a system theme change too.
                            WindowCompat.getInsetsController(window, window.decorView).apply {
                                isAppearanceLightStatusBars = !darkTheme
                                isAppearanceLightNavigationBars = !darkTheme
                            }
                        }
                        // Paint the inset areas behind transparent system bars and supply
                        // the matching text color to screens that use plain containers.
                        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                            val backStack = rememberNavBackStack(HomeNavKey)
                            DemoHost(
                                safariState,
                                safariGraph.animalDataSource,
                                safariGraph.exampleRouteDataSource,
                                resetNavigation = {
                                    backStack.clear()
                                    backStack.add(HomeNavKey)
                                },
                            ) {
                                SightingDraftRecovery {
                                    if (backStack.lastOrNull() != AddSightingNavKey)
                                        backStack.add(AddSightingNavKey)
                                }
                                NavDisplay(
                                    backStack = backStack,
                                    entryDecorators =
                                        listOf(rememberSaveableStateHolderNavEntryDecorator()),
                                    entryProvider =
                                        entryProvider {
                                            entry<HomeNavKey> {
                                                HomeScreen(
                                                    openWishList = {
                                                        backStack.add(WishListNavKey)
                                                    },
                                                    openAddSightingDialog = {
                                                        backStack.add(AddSightingNavKey)
                                                    },
                                                )
                                            }
                                            entry<AddSightingNavKey> {
                                                LaunchedEffect(Unit) {
                                                    launchSplash.release(
                                                        LaunchReadyReason.NonMap,
                                                    )
                                                }
                                                AddSightingScreen(
                                                    close = { backStack.removeLastOrNull() },
                                                )
                                            }
                                            entry<WishListNavKey> {
                                                LaunchedEffect(Unit) {
                                                    launchSplash.release(
                                                        LaunchReadyReason.NonMap,
                                                    )
                                                }
                                            }
                                        },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
