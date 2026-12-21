package dev.mokveld.safari.overview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.mokveld.safari.community.BundledParkCatalogue
import dev.mokveld.safari.community.ParkCatalogue
import dev.mokveld.safari.demo.LocalDemoControls

/** Real mode observes cached updates; demonstrations keep the reproducible bundled catalogue. */
@Composable
internal fun currentParkCatalogue(): ParkCatalogue {
    val catalogue by LocalSafariGraph.current.parkCatalogueRepository.catalogue.collectAsStateWithLifecycle()
    return if (LocalDemoControls.current?.state != null) BundledParkCatalogue.value else catalogue
}
