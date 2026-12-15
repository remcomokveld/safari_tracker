package dev.mokveld.safari

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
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
        super.onCreate(savedInstanceState)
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


