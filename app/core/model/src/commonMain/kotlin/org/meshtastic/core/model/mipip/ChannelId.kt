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

import org.meshtastic.proto.ChannelSettings

/**
 * Names a channel in Mipip's own settings.
 *
 * Built from the channel name rather than its slot, which moves when channels are reordered, or its key, which would
 * switch location sharing back on for a channel whose key was rotated. The unnamed primary keeps one id whatever its
 * modem preset is.
 */
fun ChannelSettings.mipipId(): String = mipipChannelId(name)

private const val CHANNEL_ID_PREFIX = "ch:"

/** The id of the channel called [name]. */
fun mipipChannelId(name: String): String = CHANNEL_ID_PREFIX + name.trim()

/** The channel name an id stands for, as the radio knows it. */
fun mipipChannelName(id: String): String = id.removePrefix(CHANNEL_ID_PREFIX)
