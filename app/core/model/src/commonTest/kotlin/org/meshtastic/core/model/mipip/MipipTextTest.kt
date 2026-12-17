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
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MipipTextTest {
    private val santiago = MessageStamp.coordinates(-33.4489, -70.6693)

    private fun bytes(text: String) = text.encodeToByteArray().size

    @Test
    fun `the name goes first and the coordinates last`() {
        assertEquals("ABCD: voy en camino -33.44890,-70.66930", MessageStamp.apply("voy en camino", "ABCD", santiago))
    }

    @Test
    fun `without a position only the name is added`() {
        assertEquals("ABCD: hola", MessageStamp.apply("hola", "ABCD", null))
    }

    @Test
    fun `without a name only the coordinates are added`() {
        assertEquals("hola -33.44890,-70.66930", MessageStamp.apply("hola", " ", santiago))
    }

    @Test
    fun `coordinates already in the text are not repeated`() {
        assertEquals("ABCD: estoy en $santiago", MessageStamp.apply("estoy en $santiago", "ABCD", santiago))
    }

    @Test
    fun `the widest stamp takes exactly the bytes the composer reserves`() {
        val widest = MessageStamp.coordinates(-89.12345, -179.12345)
        // An emoji short name is also four bytes.
        listOf("ABCD", "😀").forEach { name ->
            assertEquals(MessageStamp.MAX_OVERHEAD_BYTES, bytes(MessageStamp.apply("x", name, widest)) - 1)
        }
    }

    @Test
    fun `a text at the composer limit keeps its whole stamp even as a reply`() {
        val text = "a".repeat(200 - MessageStamp.MAX_OVERHEAD_BYTES)
        val stamped = MessageStamp.apply(text, "ABCD", MessageStamp.coordinates(-89.12345, -179.12345))
        assertTrue(stamped.startsWith("ABCD: ") && stamped.endsWith("-179.12345"))
        assertTrue(bytes(stamped) <= MessageStamp.MAX_STAMPED_BYTES)
    }

    @Test
    fun `a text too long to stamp loses the coordinates first and then the name`() {
        val named = "a".repeat(210)
        assertEquals("ABCD: $named", MessageStamp.apply(named, "ABCD", santiago))
        val bare = "a".repeat(220)
        assertEquals(bare, MessageStamp.apply(bare, "ABCD", santiago))
    }

    @Test
    fun `a command is read with and without the stamp`() {
        val expected = MeshCommand("#ping", emptyList())
        assertEquals(expected, MeshCommand.parse("#ping"))
        assertEquals(expected, MeshCommand.parse("  #PING "))
        assertEquals(expected, MeshCommand.parse("ABCD: #ping -33.44890,-70.66930"))
        assertEquals(expected, MeshCommand.parse(MessageStamp.apply("#ping", "😀", santiago)))
    }

    @Test
    fun `conversation is not a command`() {
        listOf("", "hola", "ping", "#", "usa #ping para probar", "ABCD: pong #1", "# ping", "http://x.cl").forEach {
            assertNull(MeshCommand.parse(it), "read as a command: $it")
        }
    }

    @Test
    fun `a named node answers and the others stay quiet`() {
        val command = checkNotNull(MeshCommand.parse("#status abcd"))
        assertTrue(command.isAddressedTo("ABCD", "!11112222"))
        assertFalse(command.isAddressedTo("WXYZ", "!33334444"))
        assertTrue(checkNotNull(MeshCommand.parse("#status !11112222")).isAddressedTo("ABCD", "!11112222"))
        assertTrue(checkNotNull(MeshCommand.parse("#status")).isAddressedTo("WXYZ", "!33334444"))
    }

    @Test
    fun `triggers get a marker and lose spaces and capitals`() {
        assertEquals("#estado", MeshCommand.normalizeTrigger(" Estado "))
        assertEquals("/ping", MeshCommand.normalizeTrigger("/ping"))
        assertEquals("", MeshCommand.normalizeTrigger("  "))
    }

    @Test
    fun `templates fill known variables and keep unknown ones`() {
        val values = mapOf(ReplyVariable.BATTERY to "87%")
        assertEquals("Bat 87% N/D {otra}", ReplyTemplate.render("Bat {bateria} {SNR} {otra}", values))
    }

    @Test
    fun `a long answer is cut between characters`() {
        val reply = ReplyTemplate.render("a" + "😀".repeat(60), emptyMap())
        assertTrue(bytes(reply) <= ReplyTemplate.MAX_REPLY_BYTES)
        assertTrue(reply.last().isLowSurrogate())
    }

    @Test
    fun `the default configuration answers nothing and its answers are not commands`() {
        ResponderConfig.DEFAULT_COMMANDS.forEach { assertNull(MeshCommand.parse(it.template)) }
        assertFalse(ResponderConfig().enabled)
        assertTrue(ResponderConfig().listenChannels.isEmpty())
    }
}
