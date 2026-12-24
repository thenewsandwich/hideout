package com.hideout.app

import com.hideout.app.data.LocalLibrarySource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class LocalLibrarySourceTest {
    @Test
    fun reportsFoldersWhileListing() {
        runBlocking {
            val root = createTempDirectory("hideout-scan").toFile()
            File(root, "roms/snes").mkdirs()
            File(root, "roms/snes/Demo Quest (USA).sfc").writeText("rom")
            val seen = mutableListOf<String>()

            LocalLibrarySource(root).listTree("roms") { seen += it }

            assertTrue(seen.contains("roms"))
            assertTrue(seen.any { it.replace('\\', '/').endsWith("roms/snes") || it == "roms/snes" })
            root.deleteRecursively()
        }
    }
}
