package dev.mokveld.safari.sightings.add

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import dev.mokveld.safari.overview.LocalSafariGraph

@Composable
fun AddSightingScreen(close: () -> Unit) {
    val safariGraph = LocalSafariGraph.current
    val animals by produceState(emptyMap()) {
        value = safariGraph.animalDataSource.loadAnimals().groupBy { it.animalType }
    }
    Scaffold {
        LazyColumn(
            Modifier
                .padding(it)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            items(animals.keys.sorted()) { animalType ->
                Text(animalType.name)
                LazyRow(Modifier.fillMaxWidth()) {
                    items(animals.getValue(animalType)) {
                        Card {
                            Text(it.commonName)
                        }
                    }
                }
            }
        }
    }
}
