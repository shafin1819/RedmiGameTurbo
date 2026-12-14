package com.redmi.gameturbo

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

private val Context.store by preferencesDataStore("turbo4pro")

object Repo {
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val K_SETUP = booleanPreferencesKey("setup_done")
    private val K_GAMES = stringPreferencesKey("games")
    private val K_NOTES = stringPreferencesKey("notes")

    fun setupFlow(c: Context): Flow<Boolean> = c.store.data.map { it[K_SETUP] ?: false }
    suspend fun setSetup(c: Context) { c.store.edit { it[K_SETUP] = true } }

    suspend fun games(c: Context): List<Game> {
        val s = c.store.data.first()[K_GAMES]
        return if (s == null) listOf(Game("com.dts.freefireth", "Free Fire"), Game("com.dts.freefiremax", "Free Fire MAX"))
        else runCatching { json.decodeFromString<List<Game>>(s) }.getOrDefault(emptyList())
    }

    suspend fun saveGames(c: Context, g: List<Game>) { c.store.edit { it[K_GAMES] = json.encodeToString(g) } }

    suspend fun profile(c: Context, pkg: String): Profile? =
        c.store.data.first()[stringPreferencesKey("p_$pkg")]?.let { runCatching { json.decodeFromString<Profile>(it) }.getOrNull() }

    suspend fun saveProfile(c: Context, pkg: String, p: Profile) { c.store.edit { it[stringPreferencesKey("p_$pkg")] = json.encodeToString(p) } }

    suspend fun notes(c: Context): String = c.store.data.first()[K_NOTES] ?: ""
    suspend fun saveNotes(c: Context, s: String) { c.store.edit { it[K_NOTES] = s } }
}
