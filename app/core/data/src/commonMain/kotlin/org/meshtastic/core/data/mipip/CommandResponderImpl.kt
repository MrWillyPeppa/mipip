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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.koin.core.annotation.Single
import org.meshtastic.core.common.di.ServiceScope
import org.meshtastic.core.common.util.NumberFormatter
import org.meshtastic.core.common.util.nowMillis
import org.meshtastic.core.common.util.safeCatching
import org.meshtastic.core.model.DataPacket
import org.meshtastic.core.model.Node
import org.meshtastic.core.model.NodeAddress
import org.meshtastic.core.model.destination
import org.meshtastic.core.model.isFromLocal
import org.meshtastic.core.model.mipip.MeshCommand
import org.meshtastic.core.model.mipip.MessageStamp
import org.meshtastic.core.model.mipip.ReplyDestination
import org.meshtastic.core.model.mipip.ReplyTemplate
import org.meshtastic.core.model.mipip.ReplyVariable
import org.meshtastic.core.model.mipip.ResponderCommand
import org.meshtastic.core.model.mipip.ResponderConfig
import org.meshtastic.core.model.mipip.mipipId
import org.meshtastic.core.repository.NodeRepository
import org.meshtastic.core.repository.RadioConfigRepository
import org.meshtastic.core.repository.mipip.CommandResponder
import org.meshtastic.core.repository.mipip.MipipDeviceLink
import org.meshtastic.core.repository.mipip.MipipPrefs
import org.meshtastic.core.repository.usecase.SendMessageUseCase
import org.meshtastic.proto.ChannelSettings
import kotlin.random.Random

/**
 * Answers commands while the app is connected to its radio.
 *
 * A mesh is a slow, shared channel, and several nodes can run this at once. So an answer waits a random moment to keep
 * nodes from talking over each other, each sender has a cooldown, and the total is capped. Two responders cannot set
 * each other off, because an answer that reads as a command is never sent.
 */
@Single
class CommandResponderImpl(
    private val nodeRepository: NodeRepository,
    private val radioConfigRepository: RadioConfigRepository,
    private val prefs: MipipPrefs,
    private val sendMessage: Lazy<SendMessageUseCase>,
    private val deviceLink: MipipDeviceLink,
    private val scope: ServiceScope,
) : CommandResponder {

    internal var clock: () -> Long = { nowMillis }

    private val mutex = Mutex()
    private val seenPackets = ArrayDeque<Pair<String, Int>>()
    private val lastAnswers = mutableMapOf<Pair<String, String>, Long>()
    private val recentAnswers = ArrayDeque<Long>()

    @Suppress("ReturnCount")
    override fun onTextMessage(packet: DataPacket, myNodeNum: Int) {
        val from = packet.from ?: return
        if (packet.isFromLocal(myNodeNum) || packet.emoji != 0) return
        if (packet.destination !is NodeAddress.Broadcast) return
        // A radio with the Mipip firmware answers by itself; answering here too would send everything twice.
        if (deviceLink.handlesCommands(myNodeNum)) return
        val command = MeshCommand.parse(packet.text ?: return) ?: return
        scope.launch {
            safeCatching { answer(packet, from, command, myNodeNum) }
                .onFailure { Logger.w(it) { "Could not answer mesh command" } }
        }
    }

    @Suppress("ReturnCount")
    private suspend fun answer(packet: DataPacket, from: String, command: MeshCommand, myNodeNum: Int) {
        val ourNode = nodeRepository.ourNodeInfo.value?.takeIf { it.num == myNodeNum } ?: return
        val config = prefs.responderConfig(ourNode.user.id)
        if (!config.accepts(packet)) return

        val channels = radioConfigRepository.channelSetFlow.first().settings
        val arrivedOn = channels.getOrNull(packet.channel) ?: return
        if (arrivedOn.mipipId() !in config.listenChannels) return

        val configured =
            config.commands.firstOrNull { it.enabled && it.trigger.equals(command.trigger, ignoreCase = true) }
                ?: return
        if (!command.isAddressedTo(ourNode.user.short_name, ourNode.user.id)) return

        val sender = nodeRepository.getNode(from)
        if (sender.isIgnored) return
        val contactKey = configured.contactKey(packet, from, sender, ourNode, channels) ?: return

        val reply = ReplyTemplate.render(configured.template, variables(packet, sender, ourNode))
        if (reply.isBlank() || MeshCommand.parse(reply) != null) return
        if (!admit(from, packet.id, configured.trigger.lowercase(), config.cooldownSeconds)) return

        delay(if (command.arguments.isEmpty()) Random.nextLong(OPEN_DELAY_MS) else Random.nextLong(NAMED_DELAY_MS))
        // Another radio may have connected meanwhile, with other channels in the same slots.
        if (nodeRepository.ourNodeInfo.value?.num != myNodeNum) return
        // On connecting, stored commands can arrive before the radio says that it answers them itself.
        if (deviceLink.handlesCommands(myNodeNum)) return
        val replyId = packet.id.takeIf { it != 0 && configured.destination == ReplyDestination.SAME_CHANNEL }
        sendMessage.value.invoke(reply, contactKey, replyId)
    }

    private fun ResponderConfig.accepts(packet: DataPacket): Boolean {
        // The radio hands over what it stored while the app was away; nobody is waiting for those answers any more.
        val isStale = packet.time > 0 && clock() - packet.time > MAX_COMMAND_AGE_MS
        return enabled && !isStale && (answerMqtt || !packet.viaMqtt)
    }

    /** Takes a turn to answer, or returns false for a repeated packet, a sender in cooldown or a spent allowance. */
    private suspend fun admit(from: String, packetId: Int, trigger: String, cooldownSeconds: Int): Boolean =
        mutex.withLock {
            val now = clock()
            val packetKey = from to packetId
            if (packetId != 0) {
                if (packetKey in seenPackets) return false
                seenPackets.addLast(packetKey)
                if (seenPackets.size > SEEN_PACKETS) seenPackets.removeFirst()
            }
            lastAnswers.entries.removeAll { now - it.value >= cooldownSeconds * MILLIS_PER_SECOND }
            while (recentAnswers.isNotEmpty() && now - recentAnswers.first() >= ALLOWANCE_WINDOW_MS) {
                recentAnswers.removeFirst()
            }
            if ((from to trigger) in lastAnswers || recentAnswers.size >= ALLOWANCE) return false
            lastAnswers[from to trigger] = now
            recentAnswers.addLast(now)
            true
        }

    private fun ResponderCommand.contactKey(
        packet: DataPacket,
        from: String,
        sender: Node,
        ourNode: Node,
        channels: List<ChannelSettings>,
    ): String? = when (destination) {
        ReplyDestination.SAME_CHANNEL -> "${packet.channel}${NodeAddress.ID_BROADCAST}"

        ReplyDestination.DIRECT_MESSAGE -> {
            val encrypted = sender.hasPKC && ourNode.hasPKC
            "${if (encrypted) NodeAddress.PKC_CHANNEL_INDEX else packet.channel}$from"
        }

        // The channel may have left the radio since; the answer is dropped rather than sent somewhere else.
        ReplyDestination.OTHER_CHANNEL ->
            channels
                .indexOfFirst { it.mipipId() == destinationChannel }
                .takeIf { it >= 0 }
                ?.let { "$it${NodeAddress.ID_BROADCAST}" }
    }

    private suspend fun variables(packet: DataPacket, sender: Node, ourNode: Node): Map<ReplyVariable, String> {
        val metrics = ourNode.deviceMetrics
        val environment = ourNode.environmentMetrics
        return buildMap {
            fun set(variable: ReplyVariable, value: String?) {
                if (!value.isNullOrBlank()) put(variable, value)
            }
            set(ReplyVariable.SHORT_NAME, ourNode.user.short_name)
            set(ReplyVariable.LONG_NAME, ourNode.user.long_name)
            set(ReplyVariable.NODE_ID, ourNode.user.id)
            set(ReplyVariable.SENDER, sender.user.short_name.ifBlank { packet.from })
            set(
                ReplyVariable.HOPS,
                (packet.hopStart - packet.hopLimit).takeIf { packet.hopStart > 0 && it >= 0 }?.toString(),
            )
            set(ReplyVariable.SNR, packet.snr?.decimals(1))
            set(ReplyVariable.RSSI, packet.rssi?.takeIf { it != 0 }?.toString())
            // Firmware reports more than 100 while external power is connected.
            set(ReplyVariable.BATTERY, metrics.battery_level?.let { if (it > FULL_BATTERY) "USB" else "$it%" })
            set(ReplyVariable.VOLTAGE, metrics.voltage?.let { "${it.decimals(2)}V" })
            set(ReplyVariable.CHANNEL_USE, metrics.channel_utilization?.let { "${it.decimals(1)}%" })
            set(ReplyVariable.AIR_USE, metrics.air_util_tx?.let { "${it.decimals(1)}%" })
            set(ReplyVariable.NODES_ONLINE, nodeRepository.onlineNodeCount.first().toString())
            set(ReplyVariable.NODES_TOTAL, nodeRepository.totalNodeCount.first().toString())
            set(ReplyVariable.UPTIME, metrics.uptime_seconds?.let(::uptime))
            set(
                ReplyVariable.LOCATION,
                ourNode.validPosition?.let { MessageStamp.coordinates(ourNode.latitude, ourNode.longitude) },
            )
            set(ReplyVariable.TEMPERATURE, environment.temperature?.let { "${it.decimals(1)}C" })
            set(ReplyVariable.HUMIDITY, environment.relative_humidity?.let { "${it.decimals(0)}%" })
            set(ReplyVariable.PRESSURE, environment.barometric_pressure?.let { "${it.decimals(0)}hPa" })
            set(ReplyVariable.FIRMWARE, ourNode.metadata?.firmware_version)
        }
    }

    private fun Float.decimals(places: Int): String = NumberFormatter.formatInvariant(toDouble(), places)

    private fun uptime(seconds: Int): String {
        val minutes = seconds / SECONDS_PER_MINUTE
        val hours = minutes / MINUTES_PER_HOUR
        val days = hours / HOURS_PER_DAY
        return when {
            days > 0 -> "${days}d ${hours % HOURS_PER_DAY}h"
            hours > 0 -> "${hours}h ${minutes % MINUTES_PER_HOUR}m"
            else -> "${minutes}m"
        }
    }

    internal companion object {
        const val ALLOWANCE = 10
        const val ALLOWANCE_WINDOW_MS = 600_000L
        const val MAX_COMMAND_AGE_MS = 120_000L
        private const val SEEN_PACKETS = 64
        private const val MILLIS_PER_SECOND = 1_000L
        private const val FULL_BATTERY = 100
        private const val SECONDS_PER_MINUTE = 60
        private const val MINUTES_PER_HOUR = 60
        private const val HOURS_PER_DAY = 24

        /** Any node may answer, so answers are spread out; a node asked by name answers almost at once. */
        private val OPEN_DELAY_MS = 1_000L..8_000L
        private val NAMED_DELAY_MS = 300L..1_200L

        private fun Random.nextLong(range: LongRange): Long = nextLong(range.first, range.last + 1)
    }
}
