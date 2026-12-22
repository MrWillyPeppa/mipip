/*
 * Copyright (c) 2026 Meshtastic LLC
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package org.meshtastic.core.prefs.mipip

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.koin.core.annotation.Single
import org.meshtastic.core.di.CoroutineDispatchers
import org.meshtastic.core.model.mipip.ResponderConfig
import org.meshtastic.core.prefs.di.AppDataStore
import org.meshtastic.core.prefs.store.PrefsSnapshot
import org.meshtastic.core.prefs.store.stringPrefsKey
import org.meshtastic.core.prefs.store.stringSetPrefsKey
import org.meshtastic.core.repository.mipip.MipipPrefs

@Single
class MipipPrefsImpl(private val dataStore: AppDataStore, dispatchers: CoroutineDispatchers) : MipipPrefs {
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.default)

    override val stampDisabledChannels: StateFlow<Set<String>> =
        dataStore.data.map { it[KEY_STAMP_DISABLED] ?: emptySet() }.stateIn(scope, SharingStarted.Eagerly, emptySet())

    override suspend fun isStampEnabled(channelId: String): Boolean =
        channelId !in (dataStore.data.first()[KEY_STAMP_DISABLED] ?: emptySet())

    override fun setStampEnabled(channelId: String, enabled: Boolean) {
        scope.launch {
            dataStore.edit { prefs ->
                val disabled = prefs[KEY_STAMP_DISABLED] ?: emptySet()
                prefs[KEY_STAMP_DISABLED] = if (enabled) disabled - channelId else disabled + channelId
            }
        }
    }

    override val responderConfigs: StateFlow<Map<String, ResponderConfig>> =
        dataStore.data.map { it.responders() }.stateIn(scope, SharingStarted.Eagerly, emptyMap())

    override suspend fun responderConfig(nodeId: String): ResponderConfig =
        dataStore.data.first().responders()[nodeId] ?: ResponderConfig()

    override fun updateResponderConfig(nodeId: String, transform: (ResponderConfig) -> ResponderConfig) {
        scope.launch {
            dataStore.edit { prefs ->
                val stored = prefs.responders()
                val updated = stored + (nodeId to transform(stored[nodeId] ?: ResponderConfig()))
                prefs[KEY_RESPONDERS] = json.encodeToString(updated)
            }
        }
    }

    override fun adoptResponderConfig(nodeId: String, config: ResponderConfig) {
        scope.launch {
            dataStore.edit { prefs ->
                val stored = prefs.responders()
                if (nodeId !in stored) prefs[KEY_RESPONDERS] = json.encodeToString(stored + (nodeId to config))
            }
        }
    }

    /** Unreadable settings fall back to the defaults, which answer nothing. */
    private fun PrefsSnapshot.responders(): Map<String, ResponderConfig> {
        val raw = this[KEY_RESPONDERS] ?: return emptyMap()
        return try {
            json.decodeFromString<Map<String, ResponderConfig>>(raw)
        } catch (_: SerializationException) {
            emptyMap()
        }
    }

    private companion object {
        val KEY_STAMP_DISABLED = stringSetPrefsKey("mipip_stamp_disabled_channels")
        val KEY_RESPONDERS = stringPrefsKey("mipip_responders")
        val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
