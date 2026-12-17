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

import kotlinx.serialization.Serializable

/** Where the answer to a command goes. */
@Serializable
enum class ReplyDestination {
    /** The channel the command arrived on. */
    SAME_CHANNEL,

    /** A direct message to whoever sent the command. */
    DIRECT_MESSAGE,

    /** The channel named by [ResponderCommand.destinationChannel]. */
    OTHER_CHANNEL,
}

/**
 * One command and its answer.
 *
 * @param trigger the word that starts the command, such as `#ping`.
 * @param template the answer, with `{variables}` from [ReplyVariable].
 * @param destinationChannel a [mipipId], used only with [ReplyDestination.OTHER_CHANNEL].
 */
@Serializable
data class ResponderCommand(
    val trigger: String,
    val template: String,
    val destination: ReplyDestination = ReplyDestination.SAME_CHANNEL,
    val destinationChannel: String? = null,
    val enabled: Boolean = true,
)

/**
 * Automatic answers for one radio. Off until the user turns it on, and silent until a channel is chosen: every answer
 * spends airtime that the whole mesh shares.
 *
 * @param listenChannels the [mipipId]s of the channels whose commands are answered.
 * @param cooldownSeconds how long a sender waits before the same command is answered again.
 * @param answerMqtt whether commands that arrived over the internet are answered.
 */
@Serializable
data class ResponderConfig(
    val enabled: Boolean = false,
    val listenChannels: Set<String> = emptySet(),
    val commands: List<ResponderCommand> = DEFAULT_COMMANDS,
    val cooldownSeconds: Int = DEFAULT_COOLDOWN_SECONDS,
    val answerMqtt: Boolean = false,
) {
    companion object {
        const val DEFAULT_COOLDOWN_SECONDS = 60

        val DEFAULT_COMMANDS =
            listOf(
                ResponderCommand("#ping", "pong {remitente}: {saltos} saltos, SNR {snr}, RSSI {rssi}"),
                ResponderCommand("#status", "Bat {bateria}, canal {uso_canal}, {nodos} nodos en linea"),
            )
    }
}
