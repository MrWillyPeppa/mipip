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
package org.meshtastic.feature.settings.mipip

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import org.koin.core.annotation.KoinViewModel
import org.meshtastic.core.model.Channel
import org.meshtastic.core.model.mipip.ResponderCommand
import org.meshtastic.core.model.mipip.ResponderConfig
import org.meshtastic.core.model.mipip.mipipId
import org.meshtastic.core.repository.NodeRepository
import org.meshtastic.core.repository.RadioConfigRepository
import org.meshtastic.core.repository.mipip.MipipDeviceLink
import org.meshtastic.core.repository.mipip.MipipPrefs
import org.meshtastic.core.ui.viewmodel.stateInWhileSubscribed

/** One channel of the connected radio and the choices made for it. */
data class MipipChannel(val id: String, val name: String, val isPublic: Boolean, val stamps: Boolean)

/** [nodeName] is null while no radio is known, when there is nothing to configure. */
data class MipipSettingsState(
    val nodeName: String? = null,
    val channels: List<MipipChannel> = emptyList(),
    val responder: ResponderConfig = ResponderConfig(),
    /** True when the connected radio runs the Mipip firmware and answers commands itself. */
    val radioAnswers: Boolean = false,
)

@KoinViewModel
class MipipSettingsViewModel(
    private val prefs: MipipPrefs,
    private val nodeRepository: NodeRepository,
    radioConfigRepository: RadioConfigRepository,
    deviceLink: MipipDeviceLink,
) : ViewModel() {

    val state: StateFlow<MipipSettingsState> =
        combine(
            nodeRepository.ourNodeInfo,
            radioConfigRepository.channelSetFlow,
            prefs.stampDisabledChannels,
            prefs.responderConfigs,
            deviceLink.firmwareNodes,
        ) { node, channelSet, stampDisabled, responders, firmwareNodes ->
            val primary = channelSet.settings.firstOrNull()
            val lora = channelSet.lora_config ?: Channel.default.loraConfig
            MipipSettingsState(
                nodeName = node?.user?.run { long_name.ifBlank { id } },
                channels =
                channelSet.settings
                    .mapIndexed { index, settings ->
                        MipipChannel(
                            id = settings.mipipId(),
                            name = Channel(settings, lora).name,
                            isPublic = Channel.usesPublicKey(settings, primary.takeIf { index > 0 }),
                            stamps = settings.mipipId() !in stampDisabled,
                        )
                    }
                    .distinctBy { it.id },
                responder = responders[node?.user?.id] ?: ResponderConfig(),
                radioAnswers = node != null && node.num in firmwareNodes,
            )
        }
            .stateInWhileSubscribed(initialValue = MipipSettingsState())

    fun setStamp(channelId: String, enabled: Boolean) = prefs.setStampEnabled(channelId, enabled)

    fun setResponderEnabled(enabled: Boolean) = update { it.copy(enabled = enabled) }

    fun setListening(channelId: String, listening: Boolean) = update {
        it.copy(listenChannels = if (listening) it.listenChannels + channelId else it.listenChannels - channelId)
    }

    fun setCooldown(seconds: Int) = update { it.copy(cooldownSeconds = seconds) }

    fun setAnswerMqtt(answer: Boolean) = update { it.copy(answerMqtt = answer) }

    /** Stores [command] in place of the one called [replacing], or at the end when that is null. */
    fun saveCommand(replacing: String?, command: ResponderCommand) = update { config ->
        val others = config.commands.filter { it.trigger != command.trigger || it.trigger == replacing }
        val position = others.indexOfFirst { it.trigger == replacing }
        config.copy(
            commands = if (position < 0) others + command else others.toMutableList().also { it[position] = command },
        )
    }

    fun deleteCommand(trigger: String) = update { config ->
        config.copy(commands = config.commands.filterNot { it.trigger == trigger })
    }

    private fun update(transform: (ResponderConfig) -> ResponderConfig) {
        val nodeId = nodeRepository.ourNodeInfo.value?.user?.id?.takeIf { it.isNotBlank() } ?: return
        prefs.updateResponderConfig(nodeId, transform)
    }
}
