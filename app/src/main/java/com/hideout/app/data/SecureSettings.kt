package com.hideout.app.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.hideout.app.BuildConfig
import com.hideout.app.model.LaunchProfile
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class SecureSettings(context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val prefs = EncryptedSharedPreferences.create(
        context,
        "hideout_secure",
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    var romRoot: String
        get() = prefs.getString(KEY_ROM_ROOT, BuildConfig.DEFAULT_ROM_ROOT) ?: BuildConfig.DEFAULT_ROM_ROOT
        set(value) { prefs.edit().putString(KEY_ROM_ROOT, value).apply() }

    var saveRoot: String
        get() = prefs.getString(KEY_SAVE_ROOT, BuildConfig.DEFAULT_SAVE_ROOT) ?: BuildConfig.DEFAULT_SAVE_ROOT
        set(value) { prefs.edit().putString(KEY_SAVE_ROOT, value).apply() }

    var mediaRoot: String
        get() = prefs.getString(KEY_MEDIA_ROOT, BuildConfig.DEFAULT_MEDIA_ROOT) ?: BuildConfig.DEFAULT_MEDIA_ROOT
        set(value) { prefs.edit().putString(KEY_MEDIA_ROOT, value).apply() }

    var mobyApiKey: String
        get() = prefs.getString(KEY_MOBY, "") ?: ""
        set(value) { prefs.edit().putString(KEY_MOBY, value).apply() }

    var azureClientId: String
        get() = prefs.getString(KEY_CLIENT, BuildConfig.AZURE_CLIENT_ID) ?: BuildConfig.AZURE_CLIENT_ID
        set(value) { prefs.edit().putString(KEY_CLIENT, value).apply() }

    var useDemoLibrary: Boolean
        get() = prefs.getBoolean(KEY_DEMO, false)
        set(value) { prefs.edit().putBoolean(KEY_DEMO, value).apply() }

    var catalogEtag: String
        get() = prefs.getString(KEY_ETAG, "") ?: ""
        set(value) { prefs.edit().putString(KEY_ETAG, value).apply() }

    fun launchProfiles(): Map<String, LaunchProfile> {
        val raw = prefs.getString(KEY_PROFILES, "{}") ?: "{}"
        return runCatching { json.decodeFromString<Map<String, LaunchProfile>>(raw) }.getOrDefault(emptyMap())
    }

    fun saveLaunchProfile(profile: LaunchProfile) {
        val updated = launchProfiles().toMutableMap()
        updated[profile.system] = profile
        prefs.edit().putString(KEY_PROFILES, json.encodeToString(updated)).apply()
    }

    companion object {
        private const val KEY_ROM_ROOT = "rom_root"
        private const val KEY_SAVE_ROOT = "save_root"
        private const val KEY_MEDIA_ROOT = "media_root"
        private const val KEY_MOBY = "moby_api_key"
        private const val KEY_CLIENT = "azure_client_id"
        private const val KEY_DEMO = "use_demo_library"
        private const val KEY_ETAG = "catalog_etag"
        private const val KEY_PROFILES = "launch_profiles"
    }
}
