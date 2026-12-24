# Hideout

Personal Android app for browsing an ES-DE ROM library on OneDrive, organizing games, syncing the newest saves, and launching titles in emulators.

## Library locations

- ROMs: `OneDrive/Emulator Configs and Saves/roms`
- Saves: `OneDrive/Emulator Configs and Saves/saves`
- Catalog: `roms/.hideout/library.json`

## Setup

1. Open this folder in Android Studio.
2. Create an Azure app registration for a public client Android app.
   - Package: `com.hideout.app`
   - Redirect URI: `msauth://com.hideout.app/msauth`
   - Delegated Graph permissions: `User.Read`, `Files.ReadWrite`
   - Do not request `offline_access` in app code; MSAL adds it automatically
3. In the app Settings screen, paste the Azure client ID and your MobyGames API key.
4. Sign in with Microsoft, or use the local demo library for UI testing.

MobyGames data requires a hobbyist API key. Credit: Data by MobyGames.com.

## Save cleanup

The current save folder does not fully match the ES-DE ROM layout. Review a dry run first:

```powershell
powershell -File tools\save-cleanup\SaveCleanup.ps1
```

The script does not move files unless you pass `-Apply`. `-Apply` creates a backup first.

## Build

```powershell
.\gradlew.bat assembleDebug
```
