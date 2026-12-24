package com.hideout.app.mobygames

object MobyPlatformMap {
    // Common MobyGames platform ids. Unknown systems fall back to title-only search.
    private val ids = mapOf(
        "3do" to 35,
        "amiga" to 19,
        "arcade" to 143,
        "atari2600" to 28,
        "atari7800" to 34,
        "dreamcast" to 8,
        "gb" to 10,
        "gba" to 12,
        "gbc" to 11,
        "gc" to 14,
        "genesis" to 16,
        "n64" to 9,
        "nds" to 44,
        "nes" to 22,
        "psx" to 6,
        "ps2" to 7,
        "psp" to 46,
        "saturn" to 23,
        "segacd" to 20,
        "snes" to 15,
        "wii" to 82,
        "wiiu" to 132,
        "switch" to 203,
    )

    fun idFor(system: String): Int? = ids[system.lowercase()]
}
