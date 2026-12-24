package com.hideout.app.data

import com.hideout.app.esde.FsNode
import java.io.File
import java.io.InputStream

data class RemoteFile(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val modifiedTime: Long,
    val etag: String? = null,
    val id: String? = null,
)

interface LibrarySource {
    suspend fun listTree(rootPath: String, onFolder: (String) -> Unit = {}): FsNode
    suspend fun readText(path: String): Pair<String, String?>
    suspend fun writeText(path: String, contents: String, etag: String?): String?
    suspend fun download(path: String, destination: File, onProgress: (Long, Long) -> Unit = { _, _ -> })
    suspend fun upload(path: String, source: File)
    suspend fun ensureFolder(path: String)
    suspend fun exists(path: String): Boolean
}

fun File.toFsNode(relative: String = name, onFolder: (String) -> Unit = {}): FsNode {
    if (isDirectory) onFolder(relative)
    val children = if (isDirectory) {
        listFiles()?.map { child ->
            val childRel = if (relative.isBlank()) child.name else "$relative/${child.name}"
            child.toFsNode(childRel, onFolder)
        }.orEmpty()
    } else {
        emptyList()
    }
    return FsNode(
        name = name,
        path = relative,
        isDirectory = isDirectory,
        size = if (isFile) length() else children.sumOf { it.size },
        modifiedTime = lastModified(),
        children = children,
    )
}

fun InputStream.copyToFile(destination: File, total: Long, onProgress: (Long, Long) -> Unit) {
    destination.parentFile?.mkdirs()
    destination.outputStream().use { output ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var done = 0L
        while (true) {
            val read = read(buffer)
            if (read <= 0) break
            output.write(buffer, 0, read)
            done += read
            onProgress(done, total)
        }
    }
}
