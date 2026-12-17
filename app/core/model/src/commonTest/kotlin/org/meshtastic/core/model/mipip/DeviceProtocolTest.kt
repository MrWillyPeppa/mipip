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
package org.meshtastic.core.model.mipip

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The vectors here are the same as in test/test_mipip/test_main.cpp in mipip-firmware: change both or neither. */
class DeviceProtocolTest {
    private fun hex(s: String): ByteArray = s.replace(" ", "").chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    private val global =
        DeviceProtocol.Global(
            enabled = true,
            answerMqtt = false,
            cooldownSeconds = 300,
            listenChannels = listOf("Familia", ""),
        )
    private val command = DeviceProtocol.Command(2, true, ReplyDestination.OTHER_CHANNEL, "Avisos", "#Ping", "pong ñ")

    @Test
    fun `requests match the bytes the firmware reads`() {
        assertContentEquals(hex(SET_GLOBAL_HEX), DeviceProtocol.setGlobal(global))
        assertContentEquals(hex(SET_COMMAND_HEX), DeviceProtocol.setCommand(command))
        assertContentEquals(hex("4D500201"), DeviceProtocol.get())
        assertContentEquals(hex("4D500205"), DeviceProtocol.save())
        assertContentEquals(hex("4D50020402"), DeviceProtocol.setCount(2))
    }

    @Test
    fun `reports written by the firmware are read`() {
        assertEquals(
            DeviceProtocol.Message.Settings(global.copy(maxCommands = 8, count = 3)),
            DeviceProtocol.decode(hex(GLOBAL_REPORT_HEX)),
        )
        // The firmware stores triggers in lower case.
        assertEquals(
            DeviceProtocol.Message.Entry(command.copy(trigger = "#ping")),
            DeviceProtocol.decode(hex(COMMAND_REPORT_HEX)),
        )
        assertEquals(DeviceProtocol.Message.End(3), DeviceProtocol.decode(hex("4D50028303")))
        assertEquals(DeviceProtocol.Message.Ack(DeviceProtocol.SAVE_OP, 0), DeviceProtocol.decode(hex("4D5002840500")))
    }

    @Test
    fun `reports round trip`() {
        val settings = global.copy(listenChannels = listOf("ñandú"), count = 1)
        assertEquals(
            DeviceProtocol.Message.Settings(settings),
            DeviceProtocol.decode(DeviceProtocol.encodeSettingsReport(settings)),
        )
        assertEquals(
            DeviceProtocol.Message.Entry(command),
            DeviceProtocol.decode(DeviceProtocol.encodeCommandReport(command)),
        )
    }

    @Test
    fun `other private traffic and older versions and cut messages are ignored`() {
        assertNull(DeviceProtocol.decode(byteArrayOf(1, 2, 3, 4, 5)))
        assertNull(DeviceProtocol.decode(hex("4D5001810100")))
        assertNull(DeviceProtocol.decode(hex(COMMAND_REPORT_HEX).copyOf(14)))
        assertNull(DeviceProtocol.decode(hex(GLOBAL_REPORT_HEX).copyOf(12)))
    }

    @Test
    fun `only what fits on the radio is written`() {
        assertTrue(DeviceProtocol.fits("#status", "x".repeat(DeviceProtocol.MAX_TEMPLATE_BYTES), "Avisos"))
        assertFalse(DeviceProtocol.fits("#" + "a".repeat(DeviceProtocol.MAX_TRIGGER_BYTES), "ok"))
        assertFalse(DeviceProtocol.fits("#a", "ok", "a".repeat(DeviceProtocol.MAX_CHANNEL_NAME_BYTES + 1)))
        assertFailsWith<IllegalArgumentException> {
            DeviceProtocol.setCommand(command.copy(template = "x".repeat(200)))
        }
        assertFailsWith<IllegalArgumentException> {
            DeviceProtocol.setGlobal(global.copy(listenChannels = List(9) { "c$it" }))
        }
    }

    private companion object {
        const val SET_GLOBAL_HEX = "4D 50 02 02 01 00 2C 01 02 07 46616D696C6961 00"
        const val SET_COMMAND_HEX = "4D 50 02 03 02 01 02 06 417669736F73 05 2350696E67 07 706F6E6720C3B1"
        const val GLOBAL_REPORT_HEX = "4D 50 02 81 01 00 2C 01 02 07 46616D696C6961 00 08 03"
        const val COMMAND_REPORT_HEX = "4D 50 02 82 02 01 02 06 417669736F73 05 2370696E67 07 706F6E6720C3B1"
    }
}
