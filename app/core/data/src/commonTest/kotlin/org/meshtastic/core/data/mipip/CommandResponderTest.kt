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

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.meshtastic.core.common.di.asServiceScope
import org.meshtastic.core.model.DataPacket
import org.meshtastic.core.model.Node
import org.meshtastic.core.model.mipip.ReplyDestination
import org.meshtastic.core.model.mipip.ResponderCommand
import org.meshtastic.core.model.mipip.ResponderConfig
import org.meshtastic.core.model.mipip.mipipId
import org.meshtastic.core.repository.mipip.MipipDeviceLink
import org.meshtastic.core.repository.usecase.SendMessageOutcome
import org.meshtastic.core.repository.usecase.SendMessageUseCase
import org.meshtastic.core.testing.FakeMipipPrefs
import org.meshtastic.core.testing.FakeNodeRepository
import org.meshtastic.core.testing.FakeRadioConfigRepository
import org.meshtastic.proto.ChannelSettings
import org.meshtastic.proto.DeviceMetrics
import org.meshtastic.proto.User
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CommandResponderTest {
    private data class Sent(val text: String, val contactKey: String, val replyId: Int?)

    private class RecordingSender : SendMessageUseCase {
        val sent = mutableListOf<Sent>()

        override suspend fun invoke(text: String, contactKey: String, replyId: Int?): SendMessageOutcome {
            sent += Sent(text, contactKey, replyId)
            return SendMessageOutcome.Queued(1)
        }

        override suspend fun resend(uuid: Long, contactKey: String): SendMessageOutcome = SendMessageOutcome.Refused
    }

    private val primary = ChannelSettings.Builder().also { it.name = "Base" }.build()
    private val family = ChannelSettings.Builder().also { it.name = "Familia" }.build()
    private val alerts = ChannelSettings.Builder().also { it.name = "Avisos" }.build()

    private val prefs = FakeMipipPrefs()
    private val nodes = FakeNodeRepository()
    private val radioConfig = FakeRadioConfigRepository()
    private val sender = RecordingSender()
    private val firmwareNodes = MutableStateFlow(emptySet<Int>())
    private val deviceLink =
        object : MipipDeviceLink {
            override val firmwareNodes = this@CommandResponderTest.firmwareNodes

            override fun onPrivatePacket(payload: ByteArray, fromNum: Int, myNodeNum: Int) = Unit
        }
    private var now = 1_000_000_000L
    private var nextId = 1

    private fun node(num: Int, id: String, short: String, ignored: Boolean = false) = Node(
        num = num,
        user =
        User.Builder()
            .also {
                it.id = id
                it.short_name = short
            }
            .build(),
        deviceMetrics = DeviceMetrics.Builder().also { it.battery_level = 87 }.build(),
        isIgnored = ignored,
    )

    private suspend fun TestScope.responder(config: ResponderConfig): CommandResponderImpl {
        val ours = node(OUR_NUM, OUR_ID, "MIPI")
        nodes.setNodes(listOf(ours, node(2, PEER_ID, "ABCD"), node(3, IGNORED_ID, "SPAM", ignored = true)))
        nodes.setOurNode(ours)
        radioConfig.replaceAllSettings(listOf(primary, family, alerts))
        prefs.updateResponderConfig(OUR_ID) { config }
        return CommandResponderImpl(
            nodes,
            radioConfig,
            prefs,
            lazy { sender },
            deviceLink,
            backgroundScope.asServiceScope(),
        )
            .also {
                it.clock = { now }
            }
    }

    private fun listening(vararg commands: ResponderCommand) = ResponderConfig(
        enabled = true,
        listenChannels = setOf(family.mipipId()),
        commands = commands.toList().ifEmpty { listOf(ResponderCommand("#status", "Bat {bateria}")) },
    )

    private fun message(text: String, from: String = PEER_ID, channel: Int = 1, to: String = "^all") =
        DataPacket(to = to, channel = channel, text = text).apply {
            this.from = from
            id = nextId++
            time = now
        }

    private fun TestScope.receive(responder: CommandResponderImpl, packet: DataPacket) {
        responder.onTextMessage(packet, OUR_NUM)
        advanceTimeByDelay()
    }

    private fun TestScope.advanceTimeByDelay() {
        testScheduler.advanceTimeBy(MAX_DELAY_MS)
        testScheduler.runCurrent()
        advanceUntilIdle()
    }

    @Test
    fun `a stamped command on a chosen channel is answered there as a reply`() = runTest {
        val responder = responder(listening())
        val packet = message("ABCD: #status -33.44890,-70.66930")
        receive(responder, packet)
        assertEquals(listOf(Sent("Bat 87%", "1^all", packet.id)), sender.sent)
    }

    @Test
    fun `nothing is answered until the user turns it on and picks the channel`() = runTest {
        receive(responder(ResponderConfig()), message("#status"))
        receive(responder(listening().copy(enabled = false)), message("#status"))
        receive(responder(listening()), message("#status", channel = 0))
        assertTrue(sender.sent.isEmpty())
    }

    @Test
    fun `our own messages and direct messages and ignored nodes and conversation get no answer`() = runTest {
        val responder = responder(listening())
        receive(responder, message("#status", from = OUR_ID))
        receive(responder, message("#status", to = OUR_ID))
        receive(responder, message("#status", from = IGNORED_ID))
        receive(responder, message("como estas"))
        receive(responder, message("#otro"))
        assertTrue(sender.sent.isEmpty())
    }

    @Test
    fun `only the named node answers`() = runTest {
        val responder = responder(listening())
        receive(responder, message("#status WXYZ"))
        assertTrue(sender.sent.isEmpty())
        receive(responder, message("#status mipi"))
        assertEquals(1, sender.sent.size)
    }

    @Test
    fun `a repeated packet and a sender in cooldown are not answered again`() = runTest {
        val responder = responder(listening())
        val packet = message("#status")
        receive(responder, packet)
        receive(responder, packet)
        receive(responder, message("#status"))
        assertEquals(1, sender.sent.size)
        now += 60_000L
        receive(responder, message("#status"))
        assertEquals(2, sender.sent.size)
    }

    @Test
    fun `the total is capped however many nodes ask`() = runTest {
        val responder = responder(listening())
        repeat(CommandResponderImpl.ALLOWANCE + 5) { receive(responder, message("#status", from = "!0000010$it")) }
        assertEquals(CommandResponderImpl.ALLOWANCE, sender.sent.size)
    }

    @Test
    fun `commands stored while the app was away are left alone`() = runTest {
        val responder = responder(listening())
        receive(responder, message("#status").apply { time = now - CommandResponderImpl.MAX_COMMAND_AGE_MS - 1 })
        assertTrue(sender.sent.isEmpty())
        // A radio without a clock reports no time at all.
        receive(responder, message("#status").apply { time = 0 })
        assertEquals(1, sender.sent.size)
    }

    @Test
    fun `commands from the internet need their own permission`() = runTest {
        receive(responder(listening()), message("#status").apply { viaMqtt = true })
        assertTrue(sender.sent.isEmpty())
        receive(responder(listening().copy(answerMqtt = true)), message("#status").apply { viaMqtt = true })
        assertEquals(1, sender.sent.size)
    }

    @Test
    fun `the answer can go to another channel or to the sender`() = runTest {
        val other = ResponderCommand("#a", "uno", ReplyDestination.OTHER_CHANNEL, destinationChannel = alerts.mipipId())
        val direct = ResponderCommand("#b", "dos", ReplyDestination.DIRECT_MESSAGE)
        val gone = ResponderCommand("#c", "tres", ReplyDestination.OTHER_CHANNEL, destinationChannel = "ch:Borrado")
        val responder = responder(listening(other, direct, gone))
        receive(responder, message("#a"))
        receive(responder, message("#b"))
        receive(responder, message("#c"))
        assertEquals(listOf(Sent("uno", "2^all", null), Sent("dos", "1$PEER_ID", null)), sender.sent)
    }

    @Test
    fun `an answer that reads as a command is never sent`() = runTest {
        receive(responder(listening(ResponderCommand("#eco", "#eco {nombre}"))), message("#eco"))
        assertTrue(sender.sent.isEmpty())
    }

    @Test
    fun `an answer is dropped when another radio connects first`() = runTest {
        val responder = responder(listening())
        responder.onTextMessage(message("#status"), OUR_NUM)
        testScheduler.runCurrent()
        nodes.setOurNode(node(9, "!00000009", "OTRO"))
        advanceTimeByDelay()
        assertTrue(sender.sent.isEmpty())
    }

    @Test
    fun `a radio with the Mipip firmware answers instead of the app`() = runTest {
        val responder = responder(listening())
        firmwareNodes.value = setOf(OUR_NUM)
        receive(responder, message("#status"))
        assertTrue(sender.sent.isEmpty())
    }

    @Test
    fun `an answer is dropped when the radio turns out to answer by itself`() = runTest {
        val responder = responder(listening())
        responder.onTextMessage(message("#status"), OUR_NUM)
        testScheduler.runCurrent()
        firmwareNodes.value = setOf(OUR_NUM)
        advanceTimeByDelay()
        assertTrue(sender.sent.isEmpty())
    }

    private companion object {
        const val OUR_NUM = 1
        const val OUR_ID = "!00000001"
        const val PEER_ID = "!00000002"
        const val IGNORED_ID = "!00000003"
        const val MAX_DELAY_MS = 8_001L
    }
}
