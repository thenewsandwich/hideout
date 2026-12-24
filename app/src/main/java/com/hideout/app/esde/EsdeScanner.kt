package com.hideout.app.esde

import com.hideout.app.model.GameRecord
import com.hideout.app.model.SaveKind
import com.hideout.app.model.SaveRecord
import com.hideout.app.model.SystemInfo
import java.security.MessageDigest

data class FsNode(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val size: Long = 0,
    val modifiedTime: Long = 0,
    val children: List<FsNode> = emptyList(),
)

object EsdeScanner {
    private val skippedSystems = setOf(
        "emulators", "androidapps", "androidgames", "steam", "desktop", "windows",
    )
    private val skippedNames = setOf("systeminfo.txt", "systems.txt", ".nomedia", "noload.txt")
    private val mediaFolders = setOf("heroes - 1x1", "media", "images", "downloaded_media")
    private val saveExtensions = setOf(
        "sav", "srm", "savestate", "state", "ss0", "ss1", "ss2", "ss3", "mcr", "mcd",
        "eep", "fla", "sra", "mpk", "dsv", "sav0", "srm0",
    )
    private val saveStateExtensions = setOf("state", "ss0", "ss1", "ss2", "ss3", "savestate", "ppst")

    fun parseSystemsTxt(text: String): Map<String, String> {
        return text.lineSequence()
            .map { it.trim() }
            .filter { it.contains(":") }
            .associate { line ->
                val idx = line.indexOf(':')
                line.substring(0, idx).trim() to line.substring(idx + 1).trim()
            }
    }

    fun parseSystemInfo(folder: String, text: String): SystemInfo {
        val lines = text.lines()
        fun valueAfter(header: String): String? {
            val index = lines.indexOfFirst { it.trim().equals(header, ignoreCase = true) }
            return if (index >= 0 && index + 1 < lines.size) lines[index + 1].trim() else null
        }
        val fullName = valueAfter("Full system name:") ?: folder
        val extensions = valueAfter("Supported file extensions:")
            ?.split(Regex("\\s+"))
            ?.map { it.trim().removePrefix(".").lowercase() }
            ?.filter { it.isNotBlank() }
            ?.toSet()
            ?: emptySet()
        return SystemInfo(folder, fullName, extensions)
    }

    fun scanGames(romRoot: FsNode, systems: Map<String, String>, systemInfos: Map<String, SystemInfo>): List<GameRecord> {
        val games = mutableListOf<GameRecord>()
        romRoot.children.filter { it.isDirectory }.forEach { systemDir ->
            val system = systemDir.name
            if (system.startsWith(".") || system in skippedSystems) return@forEach
            val info = systemInfos[system]
            systemDir.children.forEach { child ->
                scanGameNode(system, child, info, games)
            }
        }
        return games.sortedWith(compareBy({ it.system }, { it.displayTitle.lowercase() }))
    }

    private fun scanGameNode(
        system: String,
        node: FsNode,
        info: SystemInfo?,
        out: MutableList<GameRecord>,
    ) {
        if (node.name.startsWith(".") || node.name.lowercase() in skippedNames) return
        if (node.isDirectory && node.name.lowercase() in mediaFolders) return

        if (node.isDirectory && isInterpretedAsFile(node)) {
            val contained = flattenFiles(node).map { it.path }
            val launch = node.children.firstOrNull { it.name.equals(node.name, ignoreCase = true) }?.name
                ?: node.name
            out += gameRecord(system, node, launch, contained)
            return
        }

        if (node.isDirectory) {
            node.children.forEach { scanGameNode(system, it, info, out) }
            return
        }

        val ext = node.name.substringAfterLast('.', "").lowercase()
        if (ext in saveExtensions) return
        if (info != null && info.extensions.isNotEmpty() && ext !in info.extensions && ext != "m3u") return
        out += gameRecord(system, node, node.name, listOf(node.path))
    }

    private fun isInterpretedAsFile(node: FsNode): Boolean {
        if (!node.isDirectory) return false
        return node.children.any { it.name.equals(node.name, ignoreCase = true) } ||
            node.name.endsWith(".m3u", ignoreCase = true) ||
            node.name.endsWith(".cue", ignoreCase = true)
    }

    private fun flattenFiles(node: FsNode): List<FsNode> {
        if (!node.isDirectory) return listOf(node)
        return node.children.flatMap { flattenFiles(it) }
    }

    private fun gameRecord(system: String, node: FsNode, launchName: String, contained: List<String>): GameRecord {
        val relative = "$system/${node.name}"
        return GameRecord(
            id = stableId("game", relative),
            system = system,
            relativePath = relative,
            launchName = launchName,
            containedFiles = contained,
            size = if (node.isDirectory) flattenFiles(node).sumOf { it.size } else node.size,
            modifiedTime = node.modifiedTime,
            displayTitle = TitleCleaner.clean(node.name),
        )
    }

    fun scanSaves(saveRoot: FsNode): List<SaveRecord> {
        val saves = mutableListOf<SaveRecord>()
        saveRoot.children.forEach { child ->
            if (child.name.startsWith(".")) return@forEach
            if (child.isDirectory) {
                child.children.forEach { scanSaveNode(child.name, it, saves) }
            } else if (looksLikeSave(child.name)) {
                saves += saveRecord("unknown", child, SaveKind.BATTERY)
            }
        }
        return saves
    }

    private fun scanSaveNode(system: String, node: FsNode, out: MutableList<SaveRecord>) {
        if (node.name.startsWith(".") || node.name.lowercase() in skippedNames) return
        if (node.isDirectory) {
            val files = flattenFiles(node)
            if (files.isNotEmpty() && files.all { looksLikeSave(it.name) || it.name.endsWith(".bin", true) || it.name.endsWith(".png", true) }) {
                out += SaveRecord(
                    id = stableId("save", "$system/${node.name}"),
                    system = system,
                    relativePath = "$system/${node.name}",
                    kind = SaveKind.SAVEDATA_FOLDER,
                    size = files.sumOf { it.size },
                    modifiedTime = files.maxOf { it.modifiedTime },
                    contentHash = hashOf(files.joinToString { "${it.path}:${it.size}:${it.modifiedTime}" }),
                )
            } else {
                node.children.forEach { scanSaveNode(system, it, out) }
            }
            return
        }
        if (!looksLikeSave(node.name)) return
        val ext = node.name.substringAfterLast('.', "").lowercase()
        val kind = when {
            ext in saveStateExtensions -> SaveKind.SAVESTATE
            ext in setOf("mcr", "mcd") -> SaveKind.MEMORY_CARD
            else -> SaveKind.BATTERY
        }
        out += saveRecord(system, node, kind)
    }

    private fun saveRecord(system: String, node: FsNode, kind: SaveKind) = SaveRecord(
        id = stableId("save", "$system/${node.name}"),
        system = system,
        relativePath = "$system/${node.name}",
        kind = kind,
        size = node.size,
        modifiedTime = node.modifiedTime,
        contentHash = hashOf("${node.path}:${node.size}:${node.modifiedTime}"),
    )

    fun looksLikeSave(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in saveExtensions || ext in saveStateExtensions
    }

    fun matchSaves(games: List<GameRecord>, saves: List<SaveRecord>): List<SaveRecord> {
        return saves.map { save ->
            val saveBase = TitleCleaner.clean(save.relativePath.substringAfterLast('/')).lowercase()
            val match = games.firstOrNull { game ->
                game.system.equals(save.system, ignoreCase = true) &&
                    TitleCleaner.clean(game.launchName).lowercase() == saveBase
            } ?: games.firstOrNull { game ->
                game.system.equals(save.system, ignoreCase = true) &&
                    TitleCleaner.basename(game.launchName).equals(TitleCleaner.basename(save.relativePath), ignoreCase = true)
            }
            save.copy(gameId = match?.id)
        }
    }

    fun stableId(prefix: String, value: String): String = "$prefix-" + hashOf(value).take(16)

    fun hashOf(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}
