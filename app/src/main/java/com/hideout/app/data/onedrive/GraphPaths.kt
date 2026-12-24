package com.hideout.app.data.onedrive

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object GraphPaths {
    fun encodePath(path: String): String {
        return path.trim('/').split('/')
            .filter { it.isNotBlank() }
            .joinToString("/") { segment ->
                URLEncoder.encode(segment, StandardCharsets.UTF_8).replace("+", "%20")
            }
    }

    fun itemUrl(path: String): String {
        val encoded = encodePath(path)
        return if (encoded.isBlank()) {
            "https://graph.microsoft.com/v1.0/me/drive/root"
        } else {
            "https://graph.microsoft.com/v1.0/me/drive/root:/$encoded"
        }
    }

    fun childrenUrl(path: String): String {
        val encoded = encodePath(path)
        return if (encoded.isBlank()) {
            "https://graph.microsoft.com/v1.0/me/drive/root/children"
        } else {
            "https://graph.microsoft.com/v1.0/me/drive/root:/$encoded:/children"
        }
    }

    fun contentUrl(path: String): String {
        return if (path.isBlank()) {
            "https://graph.microsoft.com/v1.0/me/drive/root/content"
        } else {
            "${itemUrl(path)}:/content"
        }
    }
}
