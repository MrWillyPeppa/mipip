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
package org.meshtastic.core.testing

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.meshtastic.core.model.mipip.ResponderConfig
import org.meshtastic.core.repository.mipip.MipipPrefs

class FakeMipipPrefs : MipipPrefs {
    override val stampDisabledChannels = MutableStateFlow(emptySet<String>())

    override suspend fun isStampEnabled(channelId: String): Boolean = channelId !in stampDisabledChannels.value

    override fun setStampEnabled(channelId: String, enabled: Boolean) {
        stampDisabledChannels.update { if (enabled) it - channelId else it + channelId }
    }

    override val responderConfigs = MutableStateFlow(emptyMap<String, ResponderConfig>())

    override suspend fun responderConfig(nodeId: String): ResponderConfig =
        responderConfigs.value[nodeId] ?: ResponderConfig()

    override fun updateResponderConfig(nodeId: String, transform: (ResponderConfig) -> ResponderConfig) {
        responderConfigs.update { it + (nodeId to transform(it[nodeId] ?: ResponderConfig())) }
    }

    override fun adoptResponderConfig(nodeId: String, config: ResponderConfig) {
        responderConfigs.update { if (nodeId in it) it else it + (nodeId to config) }
    }
}
