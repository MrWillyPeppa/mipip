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
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.meshtastic.core.common.di.asServiceScope
import org.meshtastic.core.model.ConnectionState
import org.meshtastic.core.model.Node
import org.meshtastic.core.model.mipip.DeviceProtocol
import org.meshtastic.core.model.mipip.ReplyDestination
import org.meshtastic.core.model.mipip.ResponderCommand
import org.meshtastic.core.model.mipip.ResponderConfig
import org.meshtastic.core.model.mipip.mipipId
import org.meshtastic.core.testing.FakeCommandSender
import org.meshtastic.core.testing.FakeMipipPrefs
import org.meshtastic.core.testing.FakeNodeRepository
import org.meshtastic.core.testing.FakeRadioConfigRepository
import org.meshtastic.core.testing.FakeServiceRepository
import org.meshtastic.proto.ChannelSettings
import org.meshtastic.proto.User
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class MipipDeviceLinkTest {
    private val primary = ChannelSettings.Builder().also { it.name = "Base" }.build()
    private val family = ChannelSettings.Builder().also { it.name = "Familia" }.build()

    private val nodes = FakeNodeRepository()
    private val radioConfig = FakeRadioConfigRepository()
    private val service = FakeServiceRepository()
    private val prefs = FakeMipipPrefs()
    private val sender = FakeCommandSender()

    private suspend fun TestScope.link(): MipipDeviceLinkImpl {
        radioConfig.replaceAllSettings(listOf(primary, family))
        nodes.setOurNode(Node(num = NUM, user = User.Builder().also { it.id = ID }.build()))
        val link = MipipDeviceLinkImpl(nodes, service, prefs, lazy { sender }, backgroundScope.asServiceScope())
        service.setConnectionState(ConnectionState.Connected)
        settle()
        return link
    }

    private fun TestScope.settle() {
        testScheduler.advanceTimeBy(MipipDeviceLinkImpl.WRITE_DEBOUNCE_MS + 1)
        advanceUntilIdle()
    }

    /** The app's writes, read back through the radio's report format: SET_GLOBAL as GLOBAL, SET_COMMAND as COMMAND. */
    private fun sent(): List<DeviceProtocol.Message> = sender.sentPackets
        .filter { it.dataType == DeviceProtocol.PORT }
        .mapNotNull { packet ->
            val bytes = packet.bytes!!.toByteArray()
            when (bytes[3].toInt()) {
                SET_GLOBAL ->
                    DeviceProtocol.decode(
                        bytes.withOp(GLOBAL) + byteArrayOf(DeviceProtocol.MAX_COMMANDS.toByte(), 0),
                    )

                SET_COMMAND -> DeviceProtocol.decode(bytes.withOp(COMMAND))

                else -> null
            }
        }

    private fun ByteArray.withOp(op: Int) = copyOf().also { it[3] = op.toByte() }

    private fun MipipDeviceLinkImpl.report(global: DeviceProtocol.Global, vararg commands: DeviceProtocol.Command) {
        onPrivatePacket(DeviceProtocol.encodeSettingsReport(global.copy(count = commands.size)), NUM, NUM)
        commands.forEach { onPrivatePacket(DeviceProtocol.encodeCommandReport(it), NUM, NUM) }
        onPrivatePacket(DeviceProtocol.encodeEnd(commands.size), NUM, NUM)
    }

    @Test
    fun `the radio is asked on connection and the app answers until it replies`() = runTest {
        val link = link()
        assertEquals(1, sender.sentPackets.size)
        assertEquals(DeviceProtocol.PORT, sender.sentPackets.single().dataType)
        assertFalse(link.handlesCommands(NUM))
    }

    @Test
    fun `a radio with the firmware gets the app settings and the app stops answering`() = runTest {
        prefs.updateResponderConfig(ID) {
            ResponderConfig(enabled = true, listenChannels = setOf(family.mipipId()))
        }
        val link = link()
        link.report(DeviceProtocol.Global(enabled = false, answerMqtt = false, cooldownSeconds = 60, emptyList()))
        settle()

        assertTrue(link.handlesCommands(NUM))
        val writes = sent()
        val global = (writes.first() as DeviceProtocol.Message.Settings).global
        assertTrue(global.enabled)
        assertEquals(listOf("Familia"), global.listenChannels)
        assertEquals(ResponderConfig.DEFAULT_COMMANDS.size, writes.count { it is DeviceProtocol.Message.Entry })
    }

    @Test
    fun `settings already on the radio are not written again`() = runTest {
        val link = link()
        val config = ResponderConfig()
        prefs.updateResponderConfig(ID) { config }
        link.report(
            DeviceProtocol.Global(config.enabled, config.answerMqtt, config.cooldownSeconds, emptyList()),
            *config.commands
                .mapIndexed { i, c ->
                    DeviceProtocol.Command(
                        i,
                        c.enabled,
                        c.destination,
                        "",
                        c.trigger,
                        c.template,
                    )
                }
                .toTypedArray(),
        )
        settle()
        assertTrue(link.handlesCommands(NUM))
        assertEquals(1, sender.sentPackets.size) // only the first question
    }

    @Test
    fun `a radio configured elsewhere keeps its commands when this app has none`() = runTest {
        val link = link()
        val onRadio =
            DeviceProtocol.Command(0, true, ReplyDestination.OTHER_CHANNEL, "Familia", "#clima", "Temp {temperatura}")
        link.report(DeviceProtocol.Global(true, false, 120, listOf("Base")), onRadio)
        settle()

        val adopted = prefs.responderConfigs.value.getValue(ID)
        assertEquals(setOf(primary.mipipId()), adopted.listenChannels)
        assertEquals(
            listOf(ResponderCommand("#clima", "Temp {temperatura}", ReplyDestination.OTHER_CHANNEL, family.mipipId())),
            adopted.commands,
        )
        assertEquals(120, adopted.cooldownSeconds)
    }

    @Test
    fun `reports from other nodes are ignored`() = runTest {
        val link = link()
        link.onPrivatePacket(
            DeviceProtocol.encodeSettingsReport(DeviceProtocol.Global(true, false, 60, listOf("Base"))),
            99,
            NUM,
        )
        link.onPrivatePacket(DeviceProtocol.encodeEnd(0), 99, NUM)
        settle()
        assertFalse(link.handlesCommands(NUM))
    }

    @Test
    fun `commands that do not fit the radio are left out`() {
        val long = ResponderCommand("#a", "x".repeat(DeviceProtocol.MAX_TEMPLATE_BYTES + 1))
        val many = (1..10).map { ResponderCommand("#c$it", "ok") }
        val messages = MipipDeviceLinkImpl.messagesFor(ResponderConfig(commands = listOf(long) + many))
        assertEquals(1 + DeviceProtocol.MAX_COMMANDS + 1, messages.size)
    }

    @Test
    fun `channels travel by name and so reordering them on the radio changes nothing`() = runTest {
        val config =
            ResponderConfig(
                enabled = true,
                listenChannels = setOf(family.mipipId()),
                commands = listOf(ResponderCommand("#status", "ok", ReplyDestination.OTHER_CHANNEL, primary.mipipId())),
            )
        val before = MipipDeviceLinkImpl.messagesFor(config)
        radioConfig.replaceAllSettings(listOf(family, primary))
        assertTrue(before.zip(MipipDeviceLinkImpl.messagesFor(config)).all { (a, b) -> a.contentEquals(b) })
        val command = DeviceProtocol.decode(before[1].withOp(COMMAND)) as DeviceProtocol.Message.Entry
        assertEquals("Base", command.command.channel)
    }

    private companion object {
        const val NUM = 0x1A2B3C4D
        const val ID = "!1a2b3c4d"
        const val SET_GLOBAL = 0x02
        const val SET_COMMAND = 0x03
        const val GLOBAL = 0x81
        const val COMMAND = 0x82
    }
}
