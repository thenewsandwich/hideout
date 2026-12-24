package com.hideout.app.data.launch

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.hideout.app.model.LaunchProfile
import java.io.File

class GameLauncher(private val context: Context) {
    fun canLaunch(profile: LaunchProfile?): Boolean {
        return profile != null && profile.packageName.isNotBlank()
    }

    fun launch(profile: LaunchProfile, romFile: File) {
        val intent = Intent(profile.action.ifBlank { Intent.ACTION_VIEW })
        if (profile.activityName.isNotBlank()) {
            intent.setClassName(profile.packageName, profile.activityName)
        } else {
            intent.setPackage(profile.packageName)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", romFile)
        if (profile.passContentUri) {
            intent.setDataAndType(uri, profile.mimeType.ifBlank { "application/octet-stream" })
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (profile.passFilePath) {
            intent.putExtra("ROM", romFile.absolutePath)
            intent.putExtra("PATH", romFile.absolutePath)
        }
        if (profile.retroArchCore.isNotBlank()) {
            intent.putExtra("LIBRETRO", profile.retroArchCore)
        }
        profile.extras.forEach { (key, value) -> intent.putExtra(key, value) }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun share(file: File) {
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Share file").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
