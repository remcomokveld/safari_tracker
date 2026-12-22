package dev.mokveld.safari.map

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.mokveld.safari.data.Animal
import dev.mokveld.safari.data.Sighting
import dev.mokveld.safari.data.icon

@Composable
internal fun AnimalMapIcon(animal: Animal) {
    animal.icon?.let { Icon(painterResource(it), null, Modifier.size(28.dp)) }
        ?: Icon(Icons.Default.Pets, null, Modifier.size(28.dp))
}

@Composable
internal fun SightingGroupMarker(members: List<Sighting>, click: () -> Unit) {
    Surface(
        onClick = click,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shadowElevation = 3.dp,
        modifier =
            Modifier.width(64.dp).heightIn(min = 56.dp).semantics(mergeDescendants = true) {
                contentDescription = "${members.size} sightings. Tap to explore"
            },
    ) {
        Column(
            Modifier.padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (members.all { it.animal.isoId == members.first().animal.isoId })
                AnimalMapIcon(members.first().animal)
            Text(
                members.size.toString(),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SpeciesPicker(
    animals: List<Animal>,
    selected: List<String>,
    choose: (List<String>) -> Unit,
    dismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        SpeciesChoices(animals, selected, choose, dismiss)
    }
}

@Composable
internal fun SpeciesChoices(
    animals: List<Animal>,
    selected: List<String>,
    choose: (List<String>) -> Unit,
    dismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().heightIn(max = 520.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Species", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { choose(emptyList()) }) { Text("All species") }
            TextButton(onClick = dismiss) { Text("Done") }
        }
        Text(
            if (selected.isEmpty()) "Showing all species" else "${selected.size} selected",
            Modifier.padding(horizontal = 16.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            label = { Text("Find a species") },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        LazyColumn(
            Modifier.weight(1f, fill = false),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            val sections = speciesSections(animals, query)
            if (sections.isEmpty()) item { Text("No species found", Modifier.padding(16.dp)) }
            sections.forEach { section ->
                item(key = section.title) {
                    Text(
                        section.title,
                        Modifier.fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .semantics { heading() },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                items(section.animals, key = { it.isoId }) { animal ->
                    val checked = animal.isoId in selected
                    Row(
                        Modifier.fillMaxWidth()
                            .toggleable(
                                value = checked,
                                role = Role.Checkbox,
                                onValueChange = {
                                    choose(
                                        if (checked) selected - animal.isoId
                                        else selected + animal.isoId,
                                    )
                                },
                            )
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AnimalMapIcon(animal)
                        Text(animal.commonName, Modifier.weight(1f))
                        Checkbox(checked = checked, onCheckedChange = null)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GroupSightings(
    members: List<Sighting>,
    zoom: (() -> Unit)?,
    locationHint: String? = null,
    select: (Sighting) -> Unit,
    dismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().heightIn(max = 520.dp)) {
            Row(
                Modifier.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${members.size} sightings",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                )
                if (zoom != null) TextButton(onClick = zoom) { Text("Zoom in") }
                TextButton(onClick = dismiss) { Text("Close") }
            }
            if (locationHint != null)
                Text(
                    locationHint,
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            LazyColumn(
                Modifier.weight(1f, fill = false),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(members) { sighting ->
                    ListItem(
                        headlineContent = { Text(sighting.animal.commonName) },
                        supportingContent = {
                            Text(sightingTimeLabel(sighting.time, kotlin.time.Clock.System.now()))
                        },
                        leadingContent = { AnimalMapIcon(sighting.animal) },
                        modifier = Modifier.clickable { select(sighting) },
                    )
                }
            }
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, widthDp = 360, heightDp = 600)
@Composable
private fun SpeciesChoicesPreview() {
    val catalogue = dev.mokveld.safari.overview.previewParkCatalogue() ?: return
    dev.mokveld.safari.overview.SafariTheme {
        SpeciesChoices(catalogue.species, listOf("ZAF-KNP-MAM-077"), {}, {})
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, widthDp = 640, heightDp = 300)
@Composable
private fun SpeciesChoicesShortPreview() {
    val catalogue = dev.mokveld.safari.overview.previewParkCatalogue() ?: return
    dev.mokveld.safari.overview.SafariTheme {
        SpeciesChoices(catalogue.species, emptyList(), {}, {})
    }
}
