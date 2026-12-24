package com.hideout.app.data

import com.hideout.app.esde.FsNode
import java.io.File

class LocalLibrarySource(private val root: File) : LibrarySource {
    init {
        root.mkdirs()
    }

    private fun resolve(path: String): File = File(root, path.replace('\\', '/'))

    override suspend fun listTree(rootPath: String, onFolder: (String) -> Unit): FsNode {
        val dir = if (rootPath.isBlank()) root else resolve(rootPath)
        if (!dir.exists()) dir.mkdirs()
        return dir.toFsNode(rootPath.ifBlank { dir.name }, onFolder)
    }

    override suspend fun readText(path: String): Pair<String, String?> {
        val file = resolve(path)
        return file.readText() to file.lastModified().toString()
    }

    override suspend fun writeText(path: String, contents: String, etag: String?): String? {
        val file = resolve(path)
        file.parentFile?.mkdirs()
        file.writeText(contents)
        return file.lastModified().toString()
    }

    override suspend fun download(path: String, destination: File, onProgress: (Long, Long) -> Unit) {
        val source = resolve(path)
        if (source.isDirectory) {
            source.copyRecursively(destination, overwrite = true)
            onProgress(1, 1)
        } else {
            source.inputStream().use { input ->
                input.copyToFile(destination, source.length(), onProgress)
            }
        }
    }

    override suspend fun upload(path: String, source: File) {
        val dest = resolve(path)
        dest.parentFile?.mkdirs()
        if (source.isDirectory) {
            source.copyRecursively(dest, overwrite = true)
        } else {
            source.copyTo(dest, overwrite = true)
        }
    }

    override suspend fun ensureFolder(path: String) {
        resolve(path).mkdirs()
    }

    override suspend fun exists(path: String): Boolean = resolve(path).exists()
}
