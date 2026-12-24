package com.hideout.app.model

import kotlinx.serialization.Serializable

@Serializable
data class LibraryCatalog(
    val version: Int = 1,
    val games: List<GameRecord> = emptyList(),
    val saves: List<SaveRecord> = emptyList(),
    val lists: List<GameListRecord> = emptyList(),
    val tags: List<TagRecord> = emptyList(),
)

@Serializable
data class GameRecord(
    val id: String,
    val system: String,
    val relativePath: String,
    val launchName: String,
    val containedFiles: List<String> = emptyList(),
    val size: Long = 0,
    val modifiedTime: Long = 0,
    val displayTitle: String,
    val notes: String = "",
    val tagIds: List<String> = emptyList(),
    val mobyGameId: Int? = null,
    val mobyPlatformId: Int? = null,
    val metadata: GameMetadata? = null,
    val lastMatchedTime: Long? = null,
    val saveIds: List<String> = emptyList(),
)

@Serializable
data class GameMetadata(
    val title: String,
    val description: String? = null,
    val genres: List<String> = emptyList(),
    val coverUrl: String? = null,
    val releaseDate: String? = null,
    val mobyScore: Double? = null,
    val mobyUrl: String? = null,
    val developers: List<String> = emptyList(),
    val publishers: List<String> = emptyList(),
)

@Serializable
data class SaveRecord(
    val id: String,
    val system: String,
    val relativePath: String,
    val kind: SaveKind,
    val gameId: String? = null,
    val size: Long = 0,
    val modifiedTime: Long = 0,
    val contentHash: String = "",
    val lastSyncedDevice: String? = null,
    val lastSyncedTime: Long? = null,
)

@Serializable
enum class SaveKind {
    BATTERY,
    MEMORY_CARD,
    SAVEDATA_FOLDER,
    SAVESTATE,
}

@Serializable
data class GameListRecord(
    val id: String,
    val name: String,
    val gameIds: List<String> = emptyList(),
)

@Serializable
data class TagRecord(
    val id: String,
    val name: String,
    val color: String = "#F2C14E",
)

@Serializable
data class LaunchProfile(
    val system: String,
    val packageName: String = "",
    val activityName: String = "",
    val action: String = "android.intent.action.VIEW",
    val mimeType: String = "application/octet-stream",
    val extras: Map<String, String> = emptyMap(),
    val passContentUri: Boolean = true,
    val passFilePath: Boolean = true,
    val localRomFolder: String = "",
    val localSaveFolder: String = "",
    val retroArchCore: String = "",
)

data class SystemInfo(
    val folder: String,
    val fullName: String,
    val extensions: Set<String>,
)

data class TransferProgress(
    val label: String,
    val bytesDone: Long,
    val bytesTotal: Long,
    val done: Boolean = false,
    val error: String? = null,
)
