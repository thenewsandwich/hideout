package com.hideout.app.ui

import android.app.Activity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.hideout.app.model.GameRecord
import com.hideout.app.model.LaunchProfile

private val scheme = darkColorScheme(
    primary = Color(0xFFF2C14E),
    background = Color(0xFF10232E),
    surface = Color(0xFF1B3A4B),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HideoutApp(viewModel: HideoutViewModel, activity: Activity) {
    val nav = rememberNavController()
    val status by viewModel.status.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val message by viewModel.message.collectAsState()
    MaterialTheme(colorScheme = scheme) {
        Scaffold(
            topBar = { TopAppBar(title = { Text("Hideout") }) },
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(selected = false, onClick = { nav.navigate("library") }, icon = { Icon(Icons.Default.SportsEsports, null) }, label = { Text("Library") })
                    NavigationBarItem(selected = false, onClick = { nav.navigate("saves") }, icon = { Icon(Icons.Default.Save, null) }, label = { Text("Saves") })
                    NavigationBarItem(selected = false, onClick = { nav.navigate("lists") }, icon = { Icon(Icons.AutoMirrored.Filled.List, null) }, label = { Text("Lists") })
                    NavigationBarItem(selected = false, onClick = { nav.navigate("launchers") }, icon = { Icon(Icons.Default.PlayArrow, null) }, label = { Text("Launch") })
                    NavigationBarItem(selected = false, onClick = { nav.navigate("settings") }, icon = { Icon(Icons.Default.Settings, null) }, label = { Text("Settings") })
                }
            },
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                if (busy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Text(
                    status,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = if (busy) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                    color = if (busy) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                )
                if (!message.isNullOrBlank()) {
                    Text(message ?: "", modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.primary)
                }
                NavHost(navController = nav, startDestination = "library") {
                    composable("library") { LibraryScreen(viewModel) { nav.navigate("game/$it") } }
                    composable("game/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) {
                        GameDetailScreen(viewModel, it.arguments?.getString("id").orEmpty())
                    }
                    composable("saves") { SavesScreen(viewModel) }
                    composable("lists") { ListsScreen(viewModel) }
                    composable("launchers") { LaunchersScreen(viewModel) }
                    composable("settings") { SettingsScreen(viewModel, activity) }
                }
            }
        }
    }
}

@Composable
private fun LibraryScreen(viewModel: HideoutViewModel, onOpen: (String) -> Unit) {
    val catalog by viewModel.catalog.collectAsState()
    val systems by viewModel.systems.collectAsState()
    var query by remember { mutableStateOf("") }
    var system by remember { mutableStateOf<String?>(null) }
    val games = catalog.games.filter {
        (system == null || it.system == system) &&
            (query.isBlank() || it.displayTitle.contains(query, true) || it.launchName.contains(query, true))
    }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        OutlinedTextField(query, { query = it }, label = { Text("Search") }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(selected = system == null, onClick = { system = null }, label = { Text("All") })
            catalog.games.map { it.system }.distinct().forEach { folder ->
                FilterChip(selected = system == folder, onClick = { system = folder }, label = { Text(systems[folder] ?: folder) })
            }
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(games, key = { it.id }) { game ->
                Card(Modifier.fillMaxWidth().clickable { onOpen(game.id) }) {
                    Column(Modifier.padding(12.dp)) {
                        Text(game.displayTitle, style = MaterialTheme.typography.titleMedium)
                        Text("${systems[game.system] ?: game.system} • ${game.launchName}", style = MaterialTheme.typography.bodySmall)
                        if (game.saveIds.isNotEmpty()) Text("Save available", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun GameDetailScreen(viewModel: HideoutViewModel, gameId: String) {
    val catalog by viewModel.catalog.collectAsState()
    val hits by viewModel.mobyHits.collectAsState()
    val game = catalog.games.firstOrNull { it.id == gameId } ?: return Text("Game not found", Modifier.padding(16.dp))
    var notes by remember(game.id, game.notes) { mutableStateOf(game.notes) }
    var tagName by remember { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text(game.displayTitle, style = MaterialTheme.typography.headlineSmall)
            Text(game.metadata?.description ?: "No MobyGames metadata yet.")
            Text("Data by MobyGames.com", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { viewModel.play(game) }) { Text("Play") }
                Button(onClick = { viewModel.download(game) }) { Text("Download") }
                Button(onClick = { viewModel.searchMoby(game) }) { Text("Match MobyGames") }
            }
        }
        items(hits) { hit ->
            TextButton(onClick = { viewModel.applyMoby(game.id, hit) }) { Text(hit.title) }
        }
        item {
            OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = { viewModel.updateNotes(game.id, notes) }) { Text("Save notes") }
        }
        item {
            Text("Tags", style = MaterialTheme.typography.titleMedium)
            catalog.tags.forEach { tag ->
                FilterChip(
                    selected = tag.id in game.tagIds,
                    onClick = { viewModel.toggleTag(game.id, tag.id) },
                    label = { Text(tag.name) },
                )
            }
            OutlinedTextField(tagName, { tagName = it }, label = { Text("New tag") })
            Button(onClick = { if (tagName.isNotBlank()) viewModel.addTag(tagName); tagName = "" }) { Text("Add tag") }
        }
        item {
            Text("Lists", style = MaterialTheme.typography.titleMedium)
            catalog.lists.forEach { list ->
                FilterChip(
                    selected = game.id in list.gameIds,
                    onClick = { viewModel.toggleList(list.id, game.id) },
                    label = { Text(list.name) },
                )
            }
        }
        item {
            Text("Saves", style = MaterialTheme.typography.titleMedium)
            catalog.saves.filter { it.gameId == game.id }.forEach { save ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(save.relativePath)
                    TextButton(onClick = { viewModel.syncSave(save) }) { Text("Sync") }
                }
            }
        }
    }
}

@Composable
private fun SavesScreen(viewModel: HideoutViewModel) {
    val catalog by viewModel.catalog.collectAsState()
    LazyColumn(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(catalog.saves, key = { it.id }) { save ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(save.relativePath)
                    Text(if (save.gameId == null) "Unmatched" else "Matched", style = MaterialTheme.typography.bodySmall)
                    Row {
                        TextButton(onClick = { viewModel.syncSave(save) }) { Text("Sync newest") }
                        TextButton(onClick = { viewModel.downloadSave(save) }) { Text("Download") }
                    }
                }
            }
        }
    }
}

@Composable
private fun ListsScreen(viewModel: HideoutViewModel) {
    val catalog by viewModel.catalog.collectAsState()
    var name by remember { mutableStateOf("") }
    Column(Modifier.padding(16.dp)) {
        OutlinedTextField(name, { name = it }, label = { Text("New list") })
        Button(onClick = { if (name.isNotBlank()) viewModel.createList(name); name = "" }) { Text("Create list") }
        catalog.lists.forEach { list ->
            Text("${list.name} (${list.gameIds.size})", modifier = Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
            list.gameIds.mapNotNull { id -> catalog.games.firstOrNull { it.id == id } }.forEach { game ->
                Text(game.displayTitle)
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("Tags", style = MaterialTheme.typography.titleMedium)
        catalog.tags.forEach { Text(it.name) }
    }
}

@Composable
private fun LaunchersScreen(viewModel: HideoutViewModel) {
    val catalog by viewModel.catalog.collectAsState()
    val systems = catalog.games.map { it.system }.distinct()
    var selected by remember { mutableStateOf(systems.firstOrNull().orEmpty()) }
    val existing = viewModel.profiles()[selected] ?: LaunchProfile(system = selected)
    var packageName by remember(selected) { mutableStateOf(existing.packageName) }
    var activityName by remember(selected) { mutableStateOf(existing.activityName) }
    var saveFolder by remember(selected) { mutableStateOf(existing.localSaveFolder) }
    var romFolder by remember(selected) { mutableStateOf(existing.localRomFolder) }
    var core by remember(selected) { mutableStateOf(existing.retroArchCore) }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Launch profiles are stored on this device. Add emulator commands when you have them.")
        systems.forEach { system ->
            FilterChip(selected = selected == system, onClick = { selected = system }, label = { Text(system) })
        }
        OutlinedTextField(packageName, { packageName = it }, label = { Text("Package name") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(activityName, { activityName = it }, label = { Text("Activity name") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(romFolder, { romFolder = it }, label = { Text("Local ROM folder") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(saveFolder, { saveFolder = it }, label = { Text("Local save folder") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(core, { core = it }, label = { Text("RetroArch core path") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            viewModel.saveProfile(
                existing.copy(
                    system = selected,
                    packageName = packageName,
                    activityName = activityName,
                    localRomFolder = romFolder,
                    localSaveFolder = saveFolder,
                    retroArchCore = core,
                ),
            )
        }) { Text("Save profile") }
    }
}

@Composable
private fun SettingsScreen(viewModel: HideoutViewModel, activity: Activity) {
    val settings = viewModel.settings()
    val signedIn by viewModel.signedIn.collectAsState()
    var romRoot by remember { mutableStateOf(settings.romRoot) }
    var saveRoot by remember { mutableStateOf(settings.saveRoot) }
    var moby by remember { mutableStateOf(settings.mobyApiKey) }
    var clientId by remember { mutableStateOf(settings.azureClientId) }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (signedIn) "Signed in to Microsoft" else "Not signed in")
        Button(onClick = { viewModel.signIn(activity) }) { Text("Sign in with Microsoft") }
        TextButton(onClick = { viewModel.signOut() }) { Text("Sign out") }
        Button(onClick = { viewModel.useDemo(true) }) { Text("Use local demo library") }
        Button(onClick = { viewModel.refresh() }) { Text("Refresh library") }
        OutlinedTextField(clientId, { clientId = it }, label = { Text("Azure client ID") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(romRoot, { romRoot = it }, label = { Text("OneDrive ROM root") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(saveRoot, { saveRoot = it }, label = { Text("OneDrive save root") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(moby, { moby = it }, label = { Text("MobyGames API key") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = { viewModel.saveSettings(romRoot, saveRoot, moby, clientId) }) { Text("Save settings") }
        Text("MobyGames metadata requires a hobbyist API key. Data by MobyGames.com")
    }
}
