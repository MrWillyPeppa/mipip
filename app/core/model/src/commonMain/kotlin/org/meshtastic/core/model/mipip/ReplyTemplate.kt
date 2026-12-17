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

/** A value that a command's answer can carry. [key] is what the user types between braces. */
enum class ReplyVariable(val key: String) {
    SHORT_NAME("nombre"),
    LONG_NAME("nombre_largo"),
    NODE_ID("id"),
    SENDER("remitente"),
    HOPS("saltos"),
    SNR("snr"),
    RSSI("rssi"),
    BATTERY("bateria"),
    VOLTAGE("voltaje"),
    CHANNEL_USE("uso_canal"),
    AIR_USE("uso_aire"),
    NODES_ONLINE("nodos"),
    NODES_TOTAL("nodos_total"),
    UPTIME("encendido"),
    LOCATION("ubicacion"),
    TEMPERATURE("temperatura"),
    HUMIDITY("humedad"),
    PRESSURE("presion"),
    FIRMWARE("firmware"),
    ;

    val placeholder: String
        get() = "{$key}"
}

object ReplyTemplate {
    /** Stands in for a value the radio has not reported. */
    const val UNAVAILABLE = "N/D"

    /** What an answer may take, so that the stamp still fits behind it. */
    const val MAX_REPLY_BYTES = 173

    private val placeholder = Regex("""\{([a-zA-Z_]+)\}""")

    /** Fills [template]. A name that is not a [ReplyVariable] stays as written, so a typo shows in the answer. */
    fun render(template: String, values: Map<ReplyVariable, String>): String = placeholder
        .replace(template) { match ->
            val variable =
                ReplyVariable.entries.firstOrNull { it.key.equals(match.groupValues[1], ignoreCase = true) }
            if (variable == null) match.value else values[variable] ?: UNAVAILABLE
        }
        .trim()
        .limitUtf8(MAX_REPLY_BYTES)

    /** Cuts to [maxBytes] of UTF-8 without splitting a character. */
    private fun String.limitUtf8(maxBytes: Int): String {
        if (encodeToByteArray().size <= maxBytes) return this
        var end = length
        while (end > 0 && (this[end - 1].isHighSurrogate() || substring(0, end).encodeToByteArray().size > maxBytes)) {
            end--
        }
        return substring(0, end)
    }
}
