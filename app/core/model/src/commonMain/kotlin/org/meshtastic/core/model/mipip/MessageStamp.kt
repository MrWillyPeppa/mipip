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

import org.meshtastic.core.common.util.NumberFormatter

/**
 * The text Mipip adds to an outgoing channel message: the sender's short name in front and its coordinates behind, as
 * in `ABCD: on my way -33.44890,-70.66930`. Plain text on purpose, so every Meshtastic client can read it.
 */
object MessageStamp {
    /** Four bytes of short name and `": "`, then a space, two signed 5-decimal coordinates and a comma. */
    const val MAX_OVERHEAD_BYTES = 27

    /**
     * The most a stamped text may take. The radio accepts a 233-byte encoded `Data`; its envelope uses 5 and a reply id
     * another 5.
     */
    const val MAX_STAMPED_BYTES = 223

    private const val COORDINATE_DECIMALS = 5

    private val trailingCoordinates = Regex("""\s-?\d{1,2}\.\d{5},-?\d{1,3}\.\d{5}$""")

    fun coordinates(latitude: Double, longitude: Double): String =
        NumberFormatter.formatInvariant(latitude, COORDINATE_DECIMALS) +
            "," +
            NumberFormatter.formatInvariant(longitude, COORDINATE_DECIMALS)

    /**
     * Stamps [text]. A missing name or position is left out. When the result would not fit in a packet, the coordinates
     * go first and then the name, because the message itself must still be sent.
     */
    fun apply(text: String, shortName: String, coordinates: String?): String {
        val named = shortName.trim().let { if (it.isEmpty()) text else "$it: $text" }
        val full = if (coordinates == null || coordinates in text) named else "$named $coordinates"
        return listOf(full, named).firstOrNull { it.encodeToByteArray().size <= MAX_STAMPED_BYTES } ?: text
    }

    /** [text] without the coordinates [apply] put behind it. */
    fun withoutCoordinates(text: String): String = text.trimEnd().replace(trailingCoordinates, "")
}
