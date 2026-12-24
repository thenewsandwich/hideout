package com.hideout.app.ui

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.hideout.app.data.LibraryRepository
import com.hideout.app.model.GameRecord
import com.hideout.app.model.LaunchProfile
import com.hideout.app.model.LibraryCatalog
import com.hideout.app.model.SaveRecord
import com.hideout.app.mobygames.MobySearchHit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class HideoutViewModel(private val repository: LibraryRepository) : ViewModel() {
    val catalog: StateFlow<LibraryCatalog> = repository.catalog
    val status: StateFlow<String> = repository.status
    val busy: StateFlow<Boolean> = repository.busy
    val systems: StateFlow<Map<String, String>> = repository.systems
    val message = MutableStateFlow<String?>(null)
    val mobyHits = MutableStateFlow<List<MobySearchHit>>(emptyList())
    val signedIn = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            runCatching { repository.bootstrap() }
                .onFailure { message.value = it.userMessage() }
            signedIn.value = repository.auth.currentAccount() != null
        }
    }

    fun refresh() = launchRepo { repository.refresh() }

    fun signIn(activity: Activity) {
        viewModelScope.launch {
            runCatching {
                repository.auth.initialize()
                repository.auth.signIn(activity)
                repository.settings.useDemoLibrary = false
                signedIn.value = true
                repository.refresh()
            }.onFailure { message.value = it.userMessage() }
        }
    }

    fun signOut() = launchRepo {
        repository.auth.signOut()
        signedIn.value = false
    }

    fun useDemo(enabled: Boolean) = launchRepo {
        repository.settings.useDemoLibrary = enabled
        repository.refresh()
    }

    fun saveSettings(romRoot: String, saveRoot: String, mobyKey: String, clientId: String) = launchRepo {
        repository.settings.romRoot = romRoot
        repository.settings.saveRoot = saveRoot
        repository.settings.mobyApiKey = mobyKey
        repository.settings.azureClientId = clientId
        repository.auth.initialize()
        repository.refresh()
    }

    fun updateNotes(gameId: String, notes: String) = launchRepo { repository.updateNotes(gameId, notes) }
    fun addTag(name: String) = launchRepo { repository.addTag(name) }
    fun toggleTag(gameId: String, tagId: String) = launchRepo { repository.toggleTag(gameId, tagId) }
    fun createList(name: String) = launchRepo { repository.createList(name) }
    fun toggleList(listId: String, gameId: String) = launchRepo { repository.toggleListMembership(listId, gameId) }

    fun searchMoby(game: GameRecord) = launchRepo {
        mobyHits.value = repository.searchMoby(game)
    }

    fun applyMoby(gameId: String, hit: MobySearchHit) = launchRepo {
        repository.applyMobyMatch(gameId, hit)
        mobyHits.value = emptyList()
    }

    fun download(game: GameRecord) = launchRepo {
        val file = repository.downloadGame(game)
        message.value = "Downloaded to ${file.absolutePath}"
    }

    fun play(game: GameRecord) = launchRepo { message.value = repository.play(game) }

    fun syncSave(save: SaveRecord) = launchRepo { message.value = repository.syncSave(save) }

    fun downloadSave(save: SaveRecord) = launchRepo {
        val file = repository.downloadSave(save)
        repository.share(file)
    }

    fun saveProfile(profile: LaunchProfile) {
        repository.settings.saveLaunchProfile(profile)
        message.value = "Saved launcher for ${profile.system}"
    }

    fun profiles(): Map<String, LaunchProfile> = repository.settings.launchProfiles()

    fun settings() = repository.settings

    fun syncAfterPlay() = launchRepo {
        repository.catalog.value.saves.forEach { save ->
            runCatching { repository.syncSave(save) }
        }
    }

    private fun launchRepo(block: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { block() } }
                .onFailure { message.value = it.userMessage() }
        }
    }

    companion object {
        fun factory(repository: LibraryRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = HideoutViewModel(repository) as T
        }
    }
}

private fun Throwable.userMessage(): String {
    return message?.takeIf { it.isNotBlank() }
        ?: cause?.message?.takeIf { it.isNotBlank() }
        ?: this::class.java.simpleName.ifBlank { "Something went wrong" }
}
