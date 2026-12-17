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

import co.touchlab.kermit.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withTimeoutOrNull
import org.meshtastic.core.model.Channel
import org.meshtastic.core.model.ContactKey
import org.meshtastic.core.model.NodeAddress
import org.meshtastic.core.model.mipip.MessageStamp
import org.meshtastic.core.model.mipip.mipipId
import org.meshtastic.core.repository.LocationRepository
import org.meshtastic.core.repository.NodeRepository
import org.meshtastic.core.repository.RadioConfigRepository

/**
 * What the composer tells the user about a channel that stamps its messages.
 *
 * @param hasNodePosition false when the radio reports no position, so the phone's is tried on send.
 * @param isPublic whether anyone can read the channel, and so the location.
 */
data class StampStatus(val shortName: String, val hasNodePosition: Boolean, val isPublic: Boolean)

/** Adds the sender's name and location to channel messages. */
interface MessageStamper {
    /** [text] as it should be sent to [contactKey]. Direct messages and channels switched off come back unchanged. */
    suspend fun stamp(text: String, contactKey: ContactKey): String

    /** Null while messages to [contactKey] are sent as typed. */
    fun status(contactKey: ContactKey): Flow<StampStatus?>
}

class MessageStamperImpl(
    private val nodeRepository: NodeRepository,
    private val radioConfigRepository: RadioConfigRepository,
    private val locationRepository: LocationRepository,
    private val prefs: MipipPrefs,
) : MessageStamper {

    @Suppress("ReturnCount")
    override suspend fun stamp(text: String, contactKey: ContactKey): String {
        val slot = contactKey.broadcastSlot() ?: return text
        val settings = radioConfigRepository.channelSetFlow.first().settings.getOrNull(slot) ?: return text
        if (!prefs.isStampEnabled(settings.mipipId())) return text
        val node = nodeRepository.ourNodeInfo.value ?: return text
        val coordinates =
            if (node.validPosition != null) {
                MessageStamp.coordinates(node.latitude, node.longitude)
            } else {
                phoneCoordinates()
            }
        return MessageStamp.apply(text, node.user.short_name, coordinates)
    }

    override fun status(contactKey: ContactKey): Flow<StampStatus?> = combine(
        radioConfigRepository.channelSetFlow,
        prefs.stampDisabledChannels,
        nodeRepository.ourNodeInfo,
    ) { channelSet, disabled, node ->
        val slot = contactKey.broadcastSlot()
        val settings = slot?.let { channelSet.settings.getOrNull(it) }
        if (settings == null || node == null || settings.mipipId() in disabled) {
            null
        } else {
            StampStatus(
                shortName = node.user.short_name,
                hasNodePosition = node.validPosition != null,
                isPublic = Channel.usesPublicKey(settings, channelSet.settings.first().takeIf { slot > 0 }),
            )
        }
    }

    /**
     * The phone's own fix, or null when it has none, offers none or may not be asked. Never holds a message up long.
     */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun phoneCoordinates(): String? = try {
        withTimeoutOrNull(PHONE_FIX_TIMEOUT_MS) { locationRepository.getLocations().firstOrNull() }
            ?.let { MessageStamp.coordinates(it.latitude, it.longitude) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // A missing permission surfaces here. The message still goes out, without coordinates.
        Logger.w(e) { "Phone location unavailable for message stamp" }
        null
    }

    private fun ContactKey.broadcastSlot(): Int? = channelOrNull?.takeIf {
        it != NodeAddress.PKC_CHANNEL_INDEX && addressString == NodeAddress.ID_BROADCAST
    }

    private companion object {
        const val PHONE_FIX_TIMEOUT_MS = 3_000L
    }
}
