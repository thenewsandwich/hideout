package com.hideout.app

import com.hideout.app.esde.EsdeScanner
import com.hideout.app.esde.FsNode
import com.hideout.app.esde.TitleCleaner
import com.hideout.app.saves.SaveSnapshot
import com.hideout.app.saves.SaveSyncEngine
import com.hideout.app.saves.SyncAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EsdeScannerTest {
    @Test
    fun cleansDumpTags() {
        assertEquals("Demo Quest", TitleCleaner.clean("Demo Quest (USA).sfc"))
    }

    @Test
    fun treatsM3uFolderAsOneGame() {
        val roms = FsNode(
            name = "roms",
            path = "roms",
            isDirectory = true,
            children = listOf(
                FsNode(
                    name = "psx",
                    path = "psx",
                    isDirectory = true,
                    children = listOf(
                        FsNode(name = "systeminfo.txt", path = "psx/systeminfo.txt", isDirectory = false),
                        FsNode(
                            name = "Disc Demo (USA).m3u",
                            path = "psx/Disc Demo (USA).m3u",
                            isDirectory = true,
                            children = listOf(
                                FsNode("Disc Demo (USA).m3u", "psx/Disc Demo (USA).m3u/Disc Demo (USA).m3u", false, 10, 1),
                                FsNode("Disc Demo (USA) (Disc 1).chd", "psx/Disc Demo (USA).m3u/Disc Demo (USA) (Disc 1).chd", false, 20, 1),
                            ),
                        ),
                    ),
                ),
            ),
        )
        val games = EsdeScanner.scanGames(roms, mapOf("psx" to "Sony PlayStation"), emptyMap())
        assertEquals(1, games.size)
        assertEquals("psx", games.first().system)
        assertTrue(games.first().containedFiles.size >= 2)
    }

    @Test
    fun newestSaveWinsOnConflict() {
        val local = SaveSnapshot("local", "aaa", 20, true)
        val remote = SaveSnapshot("remote", "bbb", 10, true)
        val decision = SaveSyncEngine.decide(local, remote)
        assertEquals(SyncAction.CONFLICT_KEEP_LOCAL, decision.action)
    }
}
