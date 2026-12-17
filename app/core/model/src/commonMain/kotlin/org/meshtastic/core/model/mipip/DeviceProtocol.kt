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

/**
 * The messages the Mipip app and the Mipip firmware module exchange over `PRIVATE_APP`, so a radio can answer commands
 * by itself. Mirrors `MipipLogic.cpp` in mipip-firmware; both sides change together, and `DeviceProtocolTest` holds the
 * byte vectors they share.
 *
 * Every message starts with `'M' 'P'`, the protocol [VERSION] and an operation byte. Numbers are little endian; text is
 * UTF-8 behind its length in bytes. Channels go by name, so reordering them on the radio changes nothing.
 */
@Suppress("TooManyFunctions")
object DeviceProtocol {
    /** `PortNum.PRIVATE_APP`. The magic bytes keep Mipip apart from other private traffic on it. */
    const val PORT = 256

    const val VERSION = 2
    const val MAX_COMMANDS = 8
    const val MAX_LISTEN_CHANNELS = 8
    const val MAX_CHANNEL_NAME_BYTES = 11
    const val MAX_TRIGGER_BYTES = 15
    const val MAX_TEMPLATE_BYTES = 173

    private const val MAGIC_0 = 'M'.code
    private const val MAGIC_1 = 'P'.code
    private const val HEADER = 4
    private const val OP_INDEX = 3

    private const val GET = 0x01
    private const val SET_GLOBAL = 0x02
    private const val SET_COMMAND = 0x03
    private const val SET_COUNT = 0x04
    private const val SAVE = 0x05
    private const val GLOBAL = 0x81
    private const val COMMAND = 0x82
    private const val END = 0x83
    private const val ACK = 0x84

    const val SAVE_OP = SAVE

    /** The radio's settings. [listenChannels] are channel names; the unnamed primary is "". */
    data class Global(
        val enabled: Boolean,
        val answerMqtt: Boolean,
        val cooldownSeconds: Int,
        val listenChannels: List<String>,
        val maxCommands: Int = MAX_COMMANDS,
        val count: Int = 0,
    )

    /** [channel] names the destination for [ReplyDestination.OTHER_CHANNEL] and is "" otherwise. */
    data class Command(
        val index: Int,
        val enabled: Boolean,
        val destination: ReplyDestination,
        val channel: String,
        val trigger: String,
        val template: String,
    )

    sealed interface Message {
        data class Settings(val global: Global) : Message

        data class Entry(val command: Command) : Message

        data class End(val count: Int) : Message

        /** [status] is 0 when [op] was carried out. */
        data class Ack(val op: Int, val status: Int) : Message
    }

    fun get(): ByteArray = header(GET)

    fun save(): ByteArray = header(SAVE)

    fun setCount(count: Int): ByteArray = header(SET_COUNT) + byteArrayOf(count.toByte())

    fun setGlobal(global: Global): ByteArray = header(SET_GLOBAL) + global.body()

    fun setCommand(command: Command): ByteArray = header(SET_COMMAND) + command.body()

    /** What the radio sends back for [global]; used by tests to play the radio. */
    fun encodeSettingsReport(global: Global): ByteArray =
        header(GLOBAL) + global.body() + byteArrayOf(global.maxCommands.toByte(), global.count.toByte())

    fun encodeCommandReport(command: Command): ByteArray = header(COMMAND) + command.body()

    fun encodeEnd(count: Int): ByteArray = header(END) + byteArrayOf(count.toByte())

    fun encodeAck(op: Int, status: Int): ByteArray = header(ACK) + byteArrayOf(op.toByte(), status.toByte())

    /** True when a command fits what the radio stores. */
    fun fits(trigger: String, template: String, channel: String = ""): Boolean =
        trigger.utf8Size() <= MAX_TRIGGER_BYTES &&
            template.utf8Size() <= MAX_TEMPLATE_BYTES &&
            channel.utf8Size() <= MAX_CHANNEL_NAME_BYTES

    /** Reads a message from the radio, or null for anything else on the port. */
    @Suppress("ReturnCount")
    fun decode(bytes: ByteArray): Message? {
        if (bytes.size < HEADER || bytes[0].u() != MAGIC_0 || bytes[1].u() != MAGIC_1 || bytes[2].u() != VERSION) {
            return null
        }
        val reader = Reader(bytes, HEADER)
        return runCatching {
            when (bytes[OP_INDEX].u()) {
                GLOBAL -> Message.Settings(reader.global().copy(maxCommands = reader.byte(), count = reader.byte()))
                COMMAND -> Message.Entry(reader.command())
                END -> Message.End(reader.byte())
                ACK -> Message.Ack(reader.byte(), reader.byte())
                else -> null
            }
        }
            .getOrNull()
    }

    private fun Global.body(): ByteArray {
        require(listenChannels.size <= MAX_LISTEN_CHANNELS) { "At most $MAX_LISTEN_CHANNELS channels" }
        return byteArrayOf(
            enabled.toByte(),
            answerMqtt.toByte(),
            (cooldownSeconds and BYTE).toByte(),
            (cooldownSeconds shr BITS and BYTE).toByte(),
            listenChannels.size.toByte(),
        ) + listenChannels.fold(ByteArray(0)) { acc, name -> acc + text(name, MAX_CHANNEL_NAME_BYTES) }
    }

    private fun Command.body(): ByteArray =
        byteArrayOf(index.toByte(), enabled.toByte(), destination.ordinal.toByte()) +
            text(channel, MAX_CHANNEL_NAME_BYTES) +
            text(trigger, MAX_TRIGGER_BYTES) +
            text(template, MAX_TEMPLATE_BYTES)

    private fun text(value: String, maxBytes: Int): ByteArray {
        val bytes = value.encodeToByteArray()
        require(bytes.size <= maxBytes) { "\"$value\" is over $maxBytes bytes" }
        return byteArrayOf(bytes.size.toByte()) + bytes
    }

    /** Reads fields in order; throws on a message that ends early, which [decode] turns into null. */
    private class Reader(private val bytes: ByteArray, private var pos: Int) {
        fun byte(): Int = bytes[pos++].u()

        fun text(): String {
            val length = byte()
            check(pos + length <= bytes.size)
            return bytes.copyOfRange(pos, pos + length).decodeToString().also { pos += length }
        }

        fun global(): Global {
            val enabled = byte() != 0
            val answerMqtt = byte() != 0
            val cooldown = byte() or (byte() shl BITS)
            val names = List(byte()) { text() }
            return Global(enabled, answerMqtt, cooldown, names)
        }

        fun command(): Command {
            val index = byte()
            val enabled = byte() != 0
            val destination = ReplyDestination.entries.getOrElse(byte()) { ReplyDestination.SAME_CHANNEL }
            return Command(index, enabled, destination, channel = text(), trigger = text(), template = text())
        }
    }

    private fun header(op: Int) = byteArrayOf(MAGIC_0.toByte(), MAGIC_1.toByte(), VERSION.toByte(), op.toByte())

    private fun Boolean.toByte(): Byte = if (this) 1 else 0

    private fun Byte.u(): Int = toInt() and BYTE

    private fun String.utf8Size() = encodeToByteArray().size

    private const val BYTE = 0xFF
    private const val BITS = 8
}
