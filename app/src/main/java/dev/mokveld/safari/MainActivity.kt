package dev.mokveld.safari

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle.State.STARTED
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import dev.mokveld.safari.features.safari.AddSightingNavKey
import dev.mokveld.safari.features.safari.HomeNavKey
import dev.mokveld.safari.features.safari.WishListNavKey
import dev.mokveld.safari.demo.DemoHost
import dev.mokveld.safari.overview.HomeScreen
import dev.mokveld.safari.overview.SafariTheme
import dev.mokveld.safari.overview.LocalSafariGraph
import dev.mokveld.safari.sightings.add.AddSightingScreen
import dev.mokveld.safari.sightings.add.SightingDraftRecovery
import kotlinx.coroutines.launch


class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Remove at the first app frame: no timed hold, loading gate, or exit animation.
        splash.setOnExitAnimationListener { it.remove() }
        enableEdgeToEdge()
        val safariGraph = appGraph.safariGraph
        val safariState = safariGraph.safariState
        val locationUpdatesRequester = appGraph.locationUpdatesRequesterFactory.create(this)
        lifecycleScope.launch {
            repeatOnLifecycle(STARTED) { locationUpdatesRequester.requestIn(this) }
        }

        setContent {
            CompositionLocalProvider(LocalSafariGraph provides safariGraph) {
                val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
                LifecycleStartEffect(launcher) {
                    if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    onStopOrDispose {  }
                }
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
                            DemoHost(safariState, safariGraph.animalDataSource, safariGraph.exampleRouteDataSource, resetNavigation = {
                                backStack.clear()
                                backStack.add(HomeNavKey)
                            }) {
                                SightingDraftRecovery {
                                    if (backStack.lastOrNull() != AddSightingNavKey) backStack.add(AddSightingNavKey)
                                }
                                NavDisplay(
                                    backStack = backStack,
                                    entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
                                    entryProvider = entryProvider {
                                        entry<HomeNavKey> {
                                            HomeScreen(
                                                openWishList = { backStack.add(WishListNavKey) },
                                                openAddSightingDialog = { backStack.add(AddSightingNavKey) }
                                            )
                                        }
                                        entry<AddSightingNavKey> {
                                            AddSightingScreen(close = { backStack.removeLastOrNull() })
                                        }
                                        entry<WishListNavKey> { }
                                    }
                                )
                            }
                        }
                    }

                }
            }
        }
    }
}


