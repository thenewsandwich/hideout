package com.hideout.app.data

import android.content.Context
import java.io.File

object DemoLibraryInstaller {
    fun install(context: Context): File {
        val root = File(context.filesDir, "demo-library")
        val roms = File(root, "roms")
        val saves = File(root, "saves")
        write(File(roms, "systems.txt"), "snes: Nintendo SNES\ngb: Nintendo Game Boy\npsx: Sony PlayStation\n")
        write(
            File(roms, "snes/systeminfo.txt"),
            "System name:\nsnes\n\nFull system name:\nNintendo SNES\n\nSupported file extensions:\n.sfc .smc .zip\n",
        )
        write(
            File(roms, "gb/systeminfo.txt"),
            "System name:\ngb\n\nFull system name:\nNintendo Game Boy\n\nSupported file extensions:\n.gb .zip\n",
        )
        write(
            File(roms, "psx/systeminfo.txt"),
            "System name:\npsx\n\nFull system name:\nSony PlayStation\n\nSupported file extensions:\n.chd .cue .m3u\n",
        )
        write(File(roms, "snes/Demo Quest (USA).sfc"), "demo-rom-snes")
        write(File(roms, "gb/Pocket Demo (USA).gb"), "demo-rom-gb")
        write(File(roms, "psx/Disc Demo (USA).m3u/Disc Demo (USA).m3u"), "Disc Demo (USA) (Disc 1).chd\n")
        write(File(roms, "psx/Disc Demo (USA).m3u/Disc Demo (USA) (Disc 1).chd"), "demo-disc")
        write(File(saves, "snes/Demo Quest (USA).srm"), "demo-save-snes")
        write(File(saves, "gb/Pocket Demo (USA).sav"), "demo-save-gb")
        File(root, "roms/.hideout").mkdirs()
        return root
    }

    private fun write(file: File, contents: String) {
        file.parentFile?.mkdirs()
        if (!file.exists()) file.writeText(contents)
    }
}
