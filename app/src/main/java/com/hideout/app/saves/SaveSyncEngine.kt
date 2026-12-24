package com.hideout.app.saves

data class SaveSnapshot(
    val path: String,
    val hash: String,
    val modifiedTime: Long,
    val exists: Boolean,
)

enum class SyncAction {
    NONE,
    DOWNLOAD,
    UPLOAD,
    CONFLICT_KEEP_REMOTE,
    CONFLICT_KEEP_LOCAL,
}

data class SyncDecision(
    val action: SyncAction,
    val winner: SaveSnapshot?,
    val loser: SaveSnapshot?,
)

object SaveSyncEngine {
    fun decide(local: SaveSnapshot, remote: SaveSnapshot): SyncDecision {
        if (!local.exists && !remote.exists) return SyncDecision(SyncAction.NONE, null, null)
        if (!local.exists && remote.exists) return SyncDecision(SyncAction.DOWNLOAD, remote, null)
        if (local.exists && !remote.exists) return SyncDecision(SyncAction.UPLOAD, local, null)
        if (local.hash == remote.hash) return SyncDecision(SyncAction.NONE, local, null)

        val localNewer = local.modifiedTime >= remote.modifiedTime
        return if (localNewer) {
            SyncDecision(SyncAction.CONFLICT_KEEP_LOCAL, local, remote)
        } else {
            SyncDecision(SyncAction.CONFLICT_KEEP_REMOTE, remote, local)
        }
    }
}
