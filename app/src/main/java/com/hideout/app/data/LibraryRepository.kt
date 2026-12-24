package com.hideout.app.data

import android.content.Context
import com.hideout.app.data.catalog.CatalogStore
import com.hideout.app.data.launch.GameLauncher
import com.hideout.app.data.onedrive.MsalAuthManager
import com.hideout.app.data.onedrive.OneDriveLibrarySource
import com.hideout.app.esde.EsdeScanner
import com.hideout.app.esde.FsNode
import com.hideout.app.model.GameListRecord
import com.hideout.app.model.GameRecord
import com.hideout.app.model.LaunchProfile
import com.hideout.app.model.LibraryCatalog
import com.hideout.app.model.SaveRecord
import com.hideout.app.model.TagRecord
import com.hideout.app.mobygames.MobyGamesClient
import com.hideout.app.mobygames.MobyPlatformMap
import com.hideout.app.mobygames.MobySearchHit
import com.hideout.app.saves.SaveSnapshot
import com.hideout.app.saves.SaveSyncEngine
import com.hideout.app.saves.SyncAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class LibraryRepository(
    private val context: Context,
    val settings: SecureSettings,
    private val catalogStore: CatalogStore,
    val auth: MsalAuthManager,
    private val launcher: GameLauncher,
) {
    private val moby = MobyGamesClient({ settings.mobyApiKey })
    private val _catalog = MutableStateFlow(LibraryCatalog())
    val catalog: StateFlow<LibraryCatalog> = _catalog
    private val _status = MutableStateFlow("Ready")
    val status: StateFlow<String> = _status
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy
    private val _systems = MutableStateFlow<Map<String, String>>(emptyMap())
    val systems: StateFlow<Map<String, String>> = _systems

    private var source: LibrarySource = LocalLibrarySource(DemoLibraryInstaller.install(context))
    private var romPrefix = "roms"
    private var savePrefix = "saves"

    suspend fun bootstrap() {
        auth.initialize()
        val (cached, _) = catalogStore.load()
        _catalog.value = cached
        refresh()
    }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        _busy.value = true
        _status.value = "Refreshing library"
        try {
            source = resolveSource()
            var foldersSeen = 0
            fun report(kind: String, path: String) {
                foldersSeen += 1
                _status.value = "Scanning $kind: $path ($foldersSeen folders)"
            }
            val romTree = source.listTree(romPrefix) { report("ROMs", it) }
            val saveTree = source.listTree(savePrefix) { report("saves", it) }
            _status.value = "Reading system names"
            val systemsTxt = romTree.children.firstOrNull { it.name.equals("systems.txt", true) }
                ?.let { readTextOrEmpty("$romPrefix/systems.txt") }
                .orEmpty()
            val systemNames = EsdeScanner.parseSystemsTxt(systemsTxt)
            _systems.value = systemNames
            _status.value = "Reading platform info"
            val infos = romTree.children.filter { it.isDirectory }.associate { dir ->
                val infoFile = dir.children.firstOrNull { it.name.equals("systeminfo.txt", true) }
                val text = if (infoFile != null) {
                    _status.value = "Reading ${dir.name}/systeminfo.txt"
                    readTextOrEmpty("$romPrefix/${dir.name}/systeminfo.txt")
                } else {
                    ""
                }
                dir.name to EsdeScanner.parseSystemInfo(dir.name, text)
            }
            _status.value = "Matching games and saves"
            val scannedGames = EsdeScanner.scanGames(romTree, systemNames, infos)
            val scannedSaves = EsdeScanner.matchSaves(scannedGames, EsdeScanner.scanSaves(saveTree))
            _status.value = "Loading catalog"
            val existing = loadRemoteCatalog()
            val mergedGames = mergeGames(existing.games, scannedGames)
            val mergedSaves = mergeSaves(existing.saves, scannedSaves)
            val gamesWithSaves = mergedGames.map { game ->
                game.copy(saveIds = mergedSaves.filter { it.gameId == game.id }.map { it.id })
            }
            val catalog = existing.copy(games = gamesWithSaves, saves = mergedSaves)
            _status.value = "Saving catalog"
            persist(catalog)
            _status.value = "Library updated: ${catalog.games.size} games"
        } catch (error: Exception) {
            _status.value = "Refresh failed"
            throw error
        } finally {
            _busy.value = false
        }
    }

    suspend fun updateNotes(gameId: String, notes: String) {
        persist(_catalog.value.copy(games = _catalog.value.games.map {
            if (it.id == gameId) it.copy(notes = notes) else it
        }))
    }

    suspend fun addTag(name: String): TagRecord {
        val tag = TagRecord(id = "tag-${UUID.randomUUID()}", name = name)
        persist(_catalog.value.copy(tags = _catalog.value.tags + tag))
        return tag
    }

    suspend fun toggleTag(gameId: String, tagId: String) {
        persist(_catalog.value.copy(games = _catalog.value.games.map { game ->
            if (game.id != gameId) game
            else game.copy(tagIds = if (tagId in game.tagIds) game.tagIds - tagId else game.tagIds + tagId)
        }))
    }

    suspend fun createList(name: String) {
        persist(_catalog.value.copy(lists = _catalog.value.lists + GameListRecord("list-${UUID.randomUUID()}", name)))
    }

    suspend fun toggleListMembership(listId: String, gameId: String) {
        persist(_catalog.value.copy(lists = _catalog.value.lists.map { list ->
            if (list.id != listId) list
            else list.copy(gameIds = if (gameId in list.gameIds) list.gameIds - gameId else list.gameIds + gameId)
        }))
    }

    suspend fun searchMoby(game: GameRecord): List<MobySearchHit> {
        return moby.search(game.displayTitle, MobyPlatformMap.idFor(game.system))
    }

    suspend fun applyMobyMatch(gameId: String, hit: MobySearchHit) {
        val metadata = moby.details(hit.gameId)
        persist(_catalog.value.copy(games = _catalog.value.games.map { game ->
            if (game.id != gameId) game else game.copy(
                displayTitle = metadata.title.ifBlank { game.displayTitle },
                mobyGameId = hit.gameId,
                mobyPlatformId = MobyPlatformMap.idFor(game.system),
                metadata = metadata,
                lastMatchedTime = System.currentTimeMillis(),
            )
        }))
    }

    suspend fun downloadGame(game: GameRecord): File {
        val dest = File(localRomDir(game.system), game.launchName.ifBlank { game.relativePath.substringAfterLast('/') })
        _status.value = "Downloading ${game.displayTitle}"
        source.download("$romPrefix/${game.relativePath}", dest)
        _status.value = "Downloaded ${game.displayTitle}"
        return dest
    }

    suspend fun downloadSave(save: SaveRecord): File {
        val dest = File(localSaveDir(save.system), save.relativePath.substringAfterLast('/'))
        source.download("$savePrefix/${save.relativePath}", dest)
        return dest
    }

    suspend fun uploadSave(save: SaveRecord, local: File) {
        source.ensureFolder("$savePrefix/${save.system}")
        source.upload("$savePrefix/${save.relativePath}", local)
    }

    suspend fun syncSave(save: SaveRecord): String {
        val profile = settings.launchProfiles()[save.system]
        val localDir = profile?.localSaveFolder?.takeIf { it.isNotBlank() }?.let { File(it) }
            ?: localSaveDir(save.system)
        val localFile = File(localDir, save.relativePath.substringAfterLast('/'))
        val remoteFile = File(context.cacheDir, "remote-${save.id}")
        val remoteExists = source.exists("$savePrefix/${save.relativePath}")
        if (remoteExists) {
            source.download("$savePrefix/${save.relativePath}", remoteFile)
        }
        val localSnap = snapshot(localFile)
        val remoteSnap = if (remoteExists) snapshot(remoteFile).copy(path = save.relativePath) else SaveSnapshot(save.relativePath, "", 0, false)
        val decision = SaveSyncEngine.decide(localSnap, remoteSnap)
        return when (decision.action) {
            SyncAction.NONE -> "Save already in sync"
            SyncAction.DOWNLOAD -> {
                localFile.parentFile?.mkdirs()
                remoteFile.copyTo(localFile, overwrite = true)
                "Downloaded newer remote save"
            }
            SyncAction.UPLOAD -> {
                uploadSave(save, localFile)
                "Uploaded newer local save"
            }
            SyncAction.CONFLICT_KEEP_LOCAL -> {
                backupConflict(save, remoteFile)
                uploadSave(save, localFile)
                "Kept newer local save and backed up the remote copy"
            }
            SyncAction.CONFLICT_KEEP_REMOTE -> {
                backupConflict(save, localFile)
                localFile.parentFile?.mkdirs()
                remoteFile.copyTo(localFile, overwrite = true)
                "Kept newer remote save and backed up the local copy"
            }
        }.also { _status.value = it }
    }

    suspend fun play(game: GameRecord): String {
        val profile = settings.launchProfiles()[game.system]
        if (!launcher.canLaunch(profile)) {
            return "Add a launcher profile for ${game.system} first."
        }
        _catalog.value.saves.filter { it.gameId == game.id }.forEach { syncSave(it) }
        val rom = downloadGame(game)
        launcher.launch(profile!!, rom)
        return "Launched ${game.displayTitle}"
    }

    fun share(file: File) = launcher.share(file)

    fun localRomFile(game: GameRecord): File =
        File(localRomDir(game.system), game.launchName.ifBlank { game.relativePath.substringAfterLast('/') })

    private suspend fun resolveSource(): LibrarySource {
        if (settings.useDemoLibrary || auth.currentAccount() == null) {
            romPrefix = "roms"
            savePrefix = "saves"
            return LocalLibrarySource(DemoLibraryInstaller.install(context))
        }
        romPrefix = settings.romRoot
        savePrefix = settings.saveRoot
        return OneDriveLibrarySource({ auth.accessToken() })
    }

    private suspend fun loadRemoteCatalog(): LibraryCatalog {
        val path = "$romPrefix/.hideout/library.json"
        return if (source.exists(path)) {
            val (text, etag) = source.readText(path)
            settings.catalogEtag = etag.orEmpty()
            catalogStore.decode(text)
        } else {
            catalogStore.load().first
        }
    }

    private suspend fun persist(catalog: LibraryCatalog) = withContext(Dispatchers.IO) {
        _catalog.value = catalog
        source.ensureFolder("$romPrefix/.hideout")
        val etag = source.writeText("$romPrefix/.hideout/library.json", catalogStore.encode(catalog), settings.catalogEtag.ifBlank { null })
        settings.catalogEtag = etag.orEmpty()
        catalogStore.save(catalog, etag)
    }

    private suspend fun readTextOrEmpty(path: String): String {
        return runCatching { source.readText(path).first }.getOrDefault("")
    }

    private fun mergeGames(existing: List<GameRecord>, scanned: List<GameRecord>): List<GameRecord> {
        val byId = existing.associateBy { it.id }
        return scanned.map { fresh ->
            val old = byId[fresh.id] ?: return@map fresh
            fresh.copy(
                displayTitle = old.metadata?.title ?: old.displayTitle.ifBlank { fresh.displayTitle },
                notes = old.notes,
                tagIds = old.tagIds,
                mobyGameId = old.mobyGameId,
                mobyPlatformId = old.mobyPlatformId,
                metadata = old.metadata,
                lastMatchedTime = old.lastMatchedTime,
            )
        }
    }

    private fun mergeSaves(existing: List<SaveRecord>, scanned: List<SaveRecord>): List<SaveRecord> {
        val byId = existing.associateBy { it.id }
        return scanned.map { fresh ->
            val old = byId[fresh.id]
            fresh.copy(
                gameId = fresh.gameId ?: old?.gameId,
                lastSyncedDevice = old?.lastSyncedDevice,
                lastSyncedTime = old?.lastSyncedTime,
            )
        }
    }

    private fun localRomDir(system: String): File =
        File(context.getExternalFilesDir("roms") ?: File(context.filesDir, "roms"), system).apply { mkdirs() }

    private fun localSaveDir(system: String): File =
        File(context.getExternalFilesDir("saves") ?: File(context.filesDir, "saves"), system).apply { mkdirs() }

    private fun snapshot(file: File): SaveSnapshot {
        if (!file.exists()) return SaveSnapshot(file.path, "", 0, false)
        val hash = if (file.isDirectory) {
            EsdeScanner.hashOf(file.walkTopDown().filter { it.isFile }.joinToString { "${it.name}:${it.length()}:${it.lastModified()}" })
        } else {
            EsdeScanner.hashOf("${file.length()}:${file.lastModified()}:${file.readBytes().contentHashCode()}")
        }
        val modified = if (file.isDirectory) file.walkTopDown().maxOf { it.lastModified() } else file.lastModified()
        return SaveSnapshot(file.path, hash, modified, true)
    }

    private suspend fun backupConflict(save: SaveRecord, file: File) {
        if (!file.exists()) return
        val stamp = System.currentTimeMillis()
        source.ensureFolder("$savePrefix/.hideout/conflicts")
        source.upload("$savePrefix/.hideout/conflicts/${save.id}-$stamp-${file.name}", file)
    }
}
