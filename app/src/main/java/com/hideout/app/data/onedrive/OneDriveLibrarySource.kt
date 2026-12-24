package com.hideout.app.data.onedrive

import com.hideout.app.data.LibrarySource
import com.hideout.app.data.copyToFile
import com.hideout.app.esde.FsNode
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.time.Instant

class OneDriveLibrarySource(
    private val tokenProvider: suspend () -> String,
    private val client: OkHttpClient = OkHttpClient(),
) : LibrarySource {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun listTree(rootPath: String, onFolder: (String) -> Unit): FsNode {
        return listNode(
            rootPath.trim('/'),
            rootPath.trim('/').substringAfterLast('/').ifBlank { "root" },
            onFolder,
        )
    }

    private suspend fun listNode(path: String, name: String, onFolder: (String) -> Unit): FsNode {
        onFolder(path.ifBlank { name })
        val children = mutableListOf<FsNode>()
        var url: String? = GraphPaths.childrenUrl(path)
        while (url != null) {
            val page = getJson<GraphChildren>(url)
            page.value.forEach { item ->
                val childPath = if (path.isBlank()) item.name else "$path/${item.name}"
                children += if (item.folder != null) {
                    listNode(childPath, item.name, onFolder)
                } else {
                    FsNode(
                        name = item.name,
                        path = childPath,
                        isDirectory = false,
                        size = item.size ?: 0,
                        modifiedTime = parseTime(item.lastModifiedDateTime),
                    )
                }
            }
            url = page.nextLink
        }
        return FsNode(
            name = name,
            path = path,
            isDirectory = true,
            size = children.sumOf { it.size },
            modifiedTime = children.maxOfOrNull { it.modifiedTime } ?: 0,
            children = children,
        )
    }

    override suspend fun readText(path: String): Pair<String, String?> {
        val meta = getJson<GraphItem>(GraphPaths.itemUrl(path))
        val body = authorized(GraphPaths.contentUrl(path)).use { response ->
            if (!response.isSuccessful) error("Unable to read $path: ${response.code}")
            response.body?.string().orEmpty()
        }
        return body to meta.eTag
    }

    override suspend fun writeText(path: String, contents: String, etag: String?): String? {
        ensureParent(path)
        val request = Request.Builder()
            .url(GraphPaths.contentUrl(path))
            .put(contents.toRequestBody("application/json".toMediaType()))
            .header("Authorization", "Bearer ${tokenProvider()}")
            .apply { if (!etag.isNullOrBlank()) header("If-Match", etag) }
            .build()
        client.newCall(request).execute().use { response ->
            if (response.code == 412) error("Catalog changed on OneDrive. Reload and try again.")
            if (!response.isSuccessful) error("Unable to write $path: ${response.code}")
            val item = json.decodeFromString<GraphItem>(response.body?.string().orEmpty())
            return item.eTag
        }
    }

    override suspend fun download(path: String, destination: File, onProgress: (Long, Long) -> Unit) {
        val meta = runCatching { getJson<GraphItem>(GraphPaths.itemUrl(path)) }.getOrNull()
        if (meta?.folder != null) {
            downloadFolder(path, destination, onProgress)
            return
        }
        authorized(GraphPaths.contentUrl(path)).use { response ->
            if (!response.isSuccessful) error("Unable to download $path: ${response.code}")
            val total = response.body?.contentLength() ?: meta?.size ?: -1
            response.body?.byteStream()?.use { input ->
                input.copyToFile(destination, total, onProgress)
            }
        }
    }

    private suspend fun downloadFolder(path: String, destination: File, onProgress: (Long, Long) -> Unit) {
        destination.mkdirs()
        val tree = listTree(path)
        val files = flatten(tree)
        files.forEachIndexed { index, file ->
            val relative = file.path.removePrefix(path).trim('/')
            download(file.path, File(destination, relative), onProgress)
            onProgress((index + 1).toLong(), files.size.toLong())
        }
    }

    override suspend fun upload(path: String, source: File) {
        if (source.isDirectory) {
            ensureFolder(path)
            source.listFiles()?.forEach { child ->
                upload("$path/${child.name}", child)
            }
            return
        }
        ensureParent(path)
        val request = Request.Builder()
            .url(GraphPaths.contentUrl(path))
            .put(source.asRequestBody("application/octet-stream".toMediaType()))
            .header("Authorization", "Bearer ${tokenProvider()}")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Unable to upload $path: ${response.code}")
        }
    }

    override suspend fun ensureFolder(path: String) {
        if (path.isBlank() || exists(path)) return
        val parent = path.substringBeforeLast('/', "")
        val name = path.substringAfterLast('/')
        ensureFolder(parent)
        val payload = """{"name":${json.encodeToString(kotlinx.serialization.serializer<String>(), name)},"folder":{},"@microsoft.graph.conflictBehavior":"replace"}"""
        val request = Request.Builder()
            .url(GraphPaths.childrenUrl(parent))
            .post(payload.toRequestBody("application/json".toMediaType()))
            .header("Authorization", "Bearer ${tokenProvider()}")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful && response.code != 409) {
                error("Unable to create folder $path: ${response.code}")
            }
        }
    }

    override suspend fun exists(path: String): Boolean {
        val request = Request.Builder()
            .url(GraphPaths.itemUrl(path))
            .header("Authorization", "Bearer ${tokenProvider()}")
            .get()
            .build()
        client.newCall(request).execute().use { return it.isSuccessful }
    }

    private suspend fun ensureParent(path: String) {
        val parent = path.substringBeforeLast('/', "")
        if (parent.isNotBlank()) ensureFolder(parent)
    }

    private suspend fun authorized(url: String) = client.newCall(
        Request.Builder().url(url).header("Authorization", "Bearer ${tokenProvider()}").get().build(),
    ).execute()

    private suspend inline fun <reified T> getJson(url: String): T {
        authorized(url).use { response ->
            if (!response.isSuccessful) error("Graph request failed ${response.code} for $url")
            return json.decodeFromString(response.body?.string().orEmpty())
        }
    }

    private fun flatten(node: FsNode): List<FsNode> {
        if (!node.isDirectory) return listOf(node)
        return node.children.flatMap { flatten(it) }
    }

    private fun parseTime(value: String?): Long {
        if (value.isNullOrBlank()) return 0
        return runCatching { Instant.parse(value).toEpochMilli() }.getOrDefault(0)
    }
}

@Serializable
private data class GraphChildren(
    val value: List<GraphItem> = emptyList(),
    @SerialName("@odata.nextLink") val nextLink: String? = null,
)

@Serializable
private data class GraphItem(
    val id: String? = null,
    val name: String = "",
    val size: Long? = null,
    val lastModifiedDateTime: String? = null,
    @SerialName("@odata.etag") val eTag: String? = null,
    val folder: GraphFolder? = null,
)

@Serializable
private data class GraphFolder(val childCount: Int? = null)
