package com.gopinath.onefinger.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.gopinath.onefinger.data.model.LocalState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json

private val Context.store: DataStore<Preferences> by preferencesDataStore(name = "one_finger")

/**
 * Offline-first store: the whole local state is one JSON document in DataStore. It is small
 * (bests, the last 200 runs, settings) so a single atomic document keeps writes consistent.
 */
class LocalStore(context: Context, scope: CoroutineScope) {
    private val ds = context.store
    private val key = stringPreferencesKey("state_v1")

    private fun decode(raw: String?): LocalState =
        raw?.let { runCatching { json.decodeFromString(LocalState.serializer(), it) }.getOrNull() } ?: LocalState()

    /** Loaded synchronously once at start-up so the first frame already has the profile. */
    private val initial: LocalState = runBlocking { decode(ds.data.first()[key]) }

    val state: StateFlow<LocalState> = ds.data.map { decode(it[key]) }.stateIn(scope, SharingStarted.Eagerly, initial)

    val current: LocalState get() = state.value

    suspend fun update(transform: (LocalState) -> LocalState): LocalState {
        var result = current
        ds.edit { prefs ->
            val next = transform(decode(prefs[key]))
            prefs[key] = json.encodeToString(LocalState.serializer(), next)
            result = next
        }
        return result
    }

    companion object {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
        const val MAX_RUNS = 200
    }
}
