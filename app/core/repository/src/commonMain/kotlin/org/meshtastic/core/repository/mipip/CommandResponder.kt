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
package org.meshtastic.core.repository.mipip

import org.meshtastic.core.model.DataPacket

/** Answers commands such as `#ping` that arrive on the channels the user chose. */
interface CommandResponder {
    /** Looks at a text message that just arrived at [myNodeNum]. Returns at once; any answer is sent later. */
    fun onTextMessage(packet: DataPacket, myNodeNum: Int)
}
