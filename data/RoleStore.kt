package dev.venice.relay.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore("relay_prefs")

enum class Role { HOST, CONTROLLER }

class RoleStore(private val context: Context) {
    private val key = stringPreferencesKey("last_role")

    val lastRole: Flow<Role?> = context.store.data.map { prefs ->
        prefs[key]?.let { runCatching { Role.valueOf(it) }.getOrNull() }
    }

    suspend fun save(role: Role) {
        context.store.edit { it[key] = role.name }
    }

    suspend fun clear() {
        context.store.edit { it.remove(key) }
    }
}
