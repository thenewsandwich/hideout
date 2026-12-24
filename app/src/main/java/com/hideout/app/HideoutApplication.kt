package com.hideout.app

import android.app.Application
import androidx.room.Room
import com.hideout.app.data.LibraryRepository
import com.hideout.app.data.SecureSettings
import com.hideout.app.data.catalog.AppDatabase
import com.hideout.app.data.catalog.CatalogStore
import com.hideout.app.data.launch.GameLauncher
import com.hideout.app.data.onedrive.MsalAuthManager

class HideoutApplication : Application() {
    lateinit var repository: LibraryRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val settings = SecureSettings(this)
        val db = Room.databaseBuilder(this, AppDatabase::class.java, "hideout.db").build()
        val auth = MsalAuthManager(this, settings)
        repository = LibraryRepository(
            context = this,
            settings = settings,
            catalogStore = CatalogStore(db.catalogDao()),
            auth = auth,
            launcher = GameLauncher(this),
        )
    }
}
