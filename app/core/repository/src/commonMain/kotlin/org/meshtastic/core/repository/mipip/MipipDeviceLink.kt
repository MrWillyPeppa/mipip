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

import kotlinx.coroutines.flow.StateFlow

/**
 * Keeps the command answers of a radio running the Mipip firmware in step with the app: the radio then answers by
 * itself, even with no phone connected.
 */
interface MipipDeviceLink {
    /** Node numbers of the connected radios that run the Mipip firmware, learned when they answer the app. */
    val firmwareNodes: StateFlow<Set<Int>>

    /** True while the radio [nodeNum] answers commands itself, so the app must not answer them too. */
    fun handlesCommands(nodeNum: Int): Boolean = nodeNum in firmwareNodes.value

    /** Hands over a `PRIVATE_APP` payload from the radio [fromNum], connected as [myNodeNum]. */
    fun onPrivatePacket(payload: ByteArray, fromNum: Int, myNodeNum: Int)
}
