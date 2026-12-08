package app.huntersystem.ui.trackers

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.huntersystem.domain.Food
import app.huntersystem.ui.components.EmptyNote
import app.huntersystem.ui.components.Fmt
import app.huntersystem.ui.components.SectionHeader
import app.huntersystem.ui.theme.HunterColors

/** All foods (tap = log one serving), per-food protein editing, custom foods, and the day's protein log. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodScreen(day: Long, onBack: () -> Unit) {
    val vm = trackersViewModel(day)
    val foods by vm.foods.collectAsStateWithLifecycle()
    val protein by vm.protein.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Food?>(null) }
    var creating by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Protein") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                actions = { TextButton(onClick = { creating = true }) { Text("Add food") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val p = protein
            item {
                SectionHeader(if (p == null) "Logged" else "Logged · ${Fmt.num(Math.round(p.totalG).toDouble())} / ${p.targetG} g")
            }
            if (p == null || p.entries.isEmpty()) item { EmptyNote("Nothing logged yet. Tap a food below to add one serving.") }
            if (p != null) {
                items(p.entries, key = { "log_${it.id}" }) { e ->
                    val servings = if (e.servings == 1.0) "" else " × ${Fmt.num(e.servings)}"
                    LogRow("${e.name}$servings", "${Fmt.num(e.proteinG)} g") { vm.deleteFood(e.id) }
                }
            }
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search foods") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
            }
            val q = query.trim().lowercase()
            val list = foods.all.filter { q.isEmpty() || it.name.lowercase().contains(q) }
                .sortedWith(compareByDescending<Food> { it.id in foods.favourites }.thenBy { it.name })
            item { SectionHeader("Tap to log one serving") }
            items(list, key = { "food_${it.id}" }) { f ->
                FoodRow(
                    food = f,
                    favourite = f.id in foods.favourites,
                    onLog = { vm.logFood(f) },
                    onFavourite = { vm.setFoodFavourite(f.id, f.id !in foods.favourites) },
                    onEdit = { editing = f },
                )
            }
        }
    }

    editing?.let { f ->
        FoodEditDialog(
            food = f,
            onDismiss = { editing = null },
            onSave = { g ->
                vm.setFoodProtein(f, g)
                editing = null
            },
            onHide = {
                vm.hideFood(f)
                editing = null
            },
        )
    }
    if (creating) {
        NewFoodDialog(
            onDismiss = { creating = false },
            onCreate = { name, unit, g ->
                vm.addCustomFood(name, unit, g)
                creating = false
            },
        )
    }
}

@Composable
private fun FoodRow(food: Food, favourite: Boolean, onLog: () -> Unit, onFavourite: () -> Unit, onEdit: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onLog).padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Text(food.name, style = MaterialTheme.typography.titleMedium)
            Text("per ${food.unit} · ${Fmt.num(food.proteinG)} g protein", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "Edit protein value", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        IconButton(onClick = onFavourite) {
            Icon(
                if (favourite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = if (favourite) "Remove from favourites" else "Add to favourites",
                tint = if (favourite) HunterColors.Danger else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FoodEditDialog(food: Food, onDismiss: () -> Unit, onSave: (Double) -> Unit, onHide: () -> Unit) {
    var text by remember { mutableStateOf(Fmt.num(food.proteinG)) }
    val g = text.replace(',', '.').toDoubleOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(food.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(6) },
                    label = { Text("Protein per ${food.unit} (g)") },
                    singleLine = true,
                    isError = g == null || g < 0,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Text("Changes apply to new entries; past entries keep their values.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = onHide) { Text("Remove from list", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(enabled = g != null && g >= 0, onClick = { g?.let(onSave) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun NewFoodDialog(onDismiss: () -> Unit, onCreate: (String, String, Double) -> Unit) {
    var name by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("serving") }
    var text by remember { mutableStateOf("") }
    val g = text.replace(',', '.').toDoubleOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add food") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it.take(40) }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(value = unit, onValueChange = { unit = it.take(20) }, label = { Text("Serving (e.g. plate, 100 g)") }, singleLine = true)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(6) },
                    label = { Text("Protein per serving (g)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && g != null && g >= 0, onClick = { if (g != null) onCreate(name, unit, g) }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
