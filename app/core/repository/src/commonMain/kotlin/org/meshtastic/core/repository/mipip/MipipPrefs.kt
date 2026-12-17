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
package org.meshtastic.core.repository.mipip

import kotlinx.coroutines.flow.StateFlow
import org.meshtastic.core.model.mipip.ResponderConfig

/** Mipip's own settings. They stay in the app; none of them is written to the radio. */
interface MipipPrefs {
    /** Channels whose messages are sent as typed. Every other channel is stamped. */
    val stampDisabledChannels: StateFlow<Set<String>>

    /**
     * The stored choice for [channelId]. Reads storage rather than [stampDisabledChannels], which says "enabled" until
     * it has loaded and would share the location on a channel where the user turned it off.
     */
    suspend fun isStampEnabled(channelId: String): Boolean

    fun setStampEnabled(channelId: String, enabled: Boolean)

    /** Automatic answers by node id, so each radio keeps its own. A radio with no entry uses the defaults. */
    val responderConfigs: StateFlow<Map<String, ResponderConfig>>

    /** The stored configuration for [nodeId]. */
    suspend fun responderConfig(nodeId: String): ResponderConfig

    fun updateResponderConfig(nodeId: String, transform: (ResponderConfig) -> ResponderConfig)
}
