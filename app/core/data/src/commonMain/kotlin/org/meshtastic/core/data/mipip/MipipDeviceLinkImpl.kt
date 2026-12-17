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
package org.meshtastic.core.data.mipip

import co.touchlab.kermit.Logger
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okio.ByteString.Companion.toByteString
import org.koin.core.annotation.Single
import org.meshtastic.core.common.di.ServiceScope
import org.meshtastic.core.common.util.safeCatching
import org.meshtastic.core.model.ConnectionState
import org.meshtastic.core.model.DataPacket
import org.meshtastic.core.model.NodeAddress
import org.meshtastic.core.model.mipip.DeviceProtocol
import org.meshtastic.core.model.mipip.DeviceProtocol.Message
import org.meshtastic.core.model.mipip.ReplyDestination
import org.meshtastic.core.model.mipip.ResponderCommand
import org.meshtastic.core.model.mipip.ResponderConfig
import org.meshtastic.core.model.mipip.mipipChannelId
import org.meshtastic.core.model.mipip.mipipChannelName
import org.meshtastic.core.repository.CommandSender
import org.meshtastic.core.repository.NodeRepository
import org.meshtastic.core.repository.ServiceRepository
import org.meshtastic.core.repository.mipip.MipipDeviceLink
import org.meshtastic.core.repository.mipip.MipipPrefs

/**
 * Talks to the Mipip firmware module (see [DeviceProtocol]).
 *
 * On every connection it asks the radio for its commands. A radio that answers runs the Mipip firmware: from then on
 * the app's settings for that radio are written to it whenever they change, and the app stops answering commands
 * itself. A radio the app has no settings for keeps its own, which the app adopts, so a second phone does not wipe it.
 */
@Single
class MipipDeviceLinkImpl(
    private val nodeRepository: NodeRepository,
    private val serviceRepository: ServiceRepository,
    private val prefs: MipipPrefs,
    private val commandSender: Lazy<CommandSender>,
    private val scope: ServiceScope,
) : MipipDeviceLink {

    private val _firmwareNodes = MutableStateFlow(emptySet<Int>())
    override val firmwareNodes: StateFlow<Set<Int>> = _firmwareNodes.asStateFlow()

    private val mutex = Mutex()

    /** What each radio holds, as the messages that would write it; compared before writing flash again. */
    private val stored = mutableMapOf<Int, List<ByteArray>>()
    private var report: Report? = null

    private class Report(val nodeNum: Int, val global: DeviceProtocol.Global) {
        val commands = mutableListOf<DeviceProtocol.Command>()
    }

    init {
        scope.launch { askEachConnectedRadio() }
        scope.launch { writeChanges() }
    }

    private suspend fun askEachConnectedRadio() {
        combine(serviceRepository.connectionState, nodeRepository.ourNodeInfo.map { it?.num }) { state, num ->
            num.takeIf { state is ConnectionState.Connected }
        }
            .distinctUntilChanged()
            .collect { num ->
                _firmwareNodes.value = emptySet()
                mutex.withLock { stored.clear() }
                if (num != null) send(num, DeviceProtocol.get())
            }
    }

    @OptIn(FlowPreview::class)
    private suspend fun writeChanges() {
        combine(prefs.responderConfigs, firmwareNodes) { configs, nodes ->
            val node = nodeRepository.ourNodeInfo.value?.takeIf { it.num in nodes } ?: return@combine null
            node.num to messagesFor(configs[node.user.id] ?: ResponderConfig())
        }
            .debounce(WRITE_DEBOUNCE_MS)
            .collect { target ->
                val (nodeNum, messages) = target ?: return@collect
                val changed = mutex.withLock {
                    val same =
                        stored[nodeNum]?.let {
                            it.size == messages.size && it.zip(messages).all { (a, b) -> a.contentEquals(b) }
                        }
                    if (same == true) false else true.also { stored[nodeNum] = messages }
                }
                if (changed) {
                    messages.forEach { send(nodeNum, it) }
                    send(nodeNum, DeviceProtocol.save())
                    Logger.i { "Mipip: wrote ${messages.size - 2} commands to the radio" }
                }
            }
    }

    override fun onPrivatePacket(payload: ByteArray, fromNum: Int, myNodeNum: Int) {
        // Only our own radio reports its settings; the same port carries other nodes' private traffic.
        if (fromNum != myNodeNum) return
        val message = DeviceProtocol.decode(payload) ?: return
        scope.launch {
            safeCatching { handle(message, myNodeNum) }
                .onFailure { Logger.w(it) { "Mipip: bad report from the radio" } }
        }
    }

    private suspend fun handle(message: Message, nodeNum: Int) {
        when (message) {
            is Message.Settings -> mutex.withLock { report = Report(nodeNum, message.global) }

            is Message.Entry ->
                mutex.withLock { report?.takeIf { it.nodeNum == nodeNum }?.commands?.add(message.command) }

            is Message.End -> {
                val finished = mutex.withLock { report.also { report = null } } ?: return
                if (finished.nodeNum != nodeNum) return
                adopt(finished)
            }

            is Message.Ack ->
                if (message.op == DeviceProtocol.SAVE_OP && message.status != 0) {
                    Logger.w { "Mipip: the radio could not save its commands (status ${message.status})" }
                    mutex.withLock { stored.remove(nodeNum) } // try again on the next change
                }
        }
    }

    private suspend fun adopt(found: Report) {
        val node = nodeRepository.ourNodeInfo.value?.takeIf { it.num == found.nodeNum } ?: return
        val nodeId = node.user.id
        val onRadio = found.toConfig()
        if (nodeId !in prefs.responderConfigs.value && found.global.count > 0) {
            prefs.updateResponderConfig(nodeId) { onRadio }
        }
        mutex.withLock { stored[found.nodeNum] = messagesFor(onRadio) }
        _firmwareNodes.update { it + found.nodeNum }
        Logger.i { "Mipip: radio ${found.nodeNum} answers commands itself (${found.global.count} stored)" }
    }

    private suspend fun send(nodeNum: Int, payload: ByteArray) {
        val packet =
            DataPacket(
                to = NodeAddress.numToDefaultId(nodeNum),
                bytes = payload.toByteString(),
                dataType = DeviceProtocol.PORT,
                channel = 0,
                wantAck = false,
            )
        safeCatching { commandSender.value.sendData(packet) }
            .onFailure { Logger.w(it) { "Mipip: send to radio failed" } }
    }

    internal companion object {
        const val WRITE_DEBOUNCE_MS = 1_500L

        /**
         * The writes that make a radio hold [config]: settings, every command that fits, the count. Channels go by
         * name, so the radio finds them wherever they sit in its list.
         */
        fun messagesFor(config: ResponderConfig): List<ByteArray> {
            val commands =
                config.commands
                    .filter { DeviceProtocol.fits(it.trigger, it.template, it.channelName()) }
                    .take(DeviceProtocol.MAX_COMMANDS)
            val listen =
                config.listenChannels
                    .map(::mipipChannelName)
                    .filter { DeviceProtocol.fits("", "", it) }
                    .sorted()
                    .take(DeviceProtocol.MAX_LISTEN_CHANNELS)
            val global = DeviceProtocol.Global(config.enabled, config.answerMqtt, config.cooldownSeconds, listen)
            return listOf(DeviceProtocol.setGlobal(global)) +
                commands.mapIndexed { index, command ->
                    DeviceProtocol.setCommand(
                        DeviceProtocol.Command(
                            index = index,
                            enabled = command.enabled,
                            destination = command.destination,
                            channel = command.channelName(),
                            trigger = command.trigger,
                            template = command.template,
                        ),
                    )
                } +
                listOf(DeviceProtocol.setCount(commands.size))
        }

        private fun ResponderCommand.channelName(): String = destinationChannel
            ?.takeIf { destination == ReplyDestination.OTHER_CHANNEL }
            ?.let(::mipipChannelName)
            .orEmpty()

        private fun Report.toConfig(): ResponderConfig = ResponderConfig(
            enabled = global.enabled,
            listenChannels = global.listenChannels.map(::mipipChannelId).toSet(),
            commands =
            commands
                .sortedBy { it.index }
                .map {
                    ResponderCommand(
                        trigger = it.trigger,
                        template = it.template,
                        destination = it.destination,
                        destinationChannel =
                        mipipChannelId(it.channel).takeIf { _ ->
                            it.destination == ReplyDestination.OTHER_CHANNEL
                        },
                        enabled = it.enabled,
                    )
                },
            cooldownSeconds = global.cooldownSeconds,
            answerMqtt = global.answerMqtt,
        )
    }
}
