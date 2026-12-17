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

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.meshtastic.core.model.ContactKey
import org.meshtastic.core.model.Node
import org.meshtastic.core.model.mipip.mipipId
import org.meshtastic.core.repository.Location
import org.meshtastic.core.repository.LocationRepository
import org.meshtastic.core.testing.FakeLocationRepository
import org.meshtastic.core.testing.FakeMipipPrefs
import org.meshtastic.core.testing.FakeNodeRepository
import org.meshtastic.core.testing.FakeRadioConfigRepository
import org.meshtastic.proto.ChannelSettings
import org.meshtastic.proto.Position
import org.meshtastic.proto.User
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MessageStamperTest {
    private val family = ChannelSettings.Builder().also { it.name = "Familia" }.build()
    private val prefs = FakeMipipPrefs()
    private val nodes = FakeNodeRepository()
    private val radioConfig = FakeRadioConfigRepository()
    private val phone = FakeLocationRepository()

    private suspend fun stamper(
        withPosition: Boolean = true,
        location: LocationRepository = phone,
    ): MessageStamperImpl {
        val position =
            Position.Builder()
                .also {
                    if (withPosition) {
                        it.latitude_i = -334_489_000
                        it.longitude_i = -706_693_000
                    }
                }
                .build()
        nodes.setOurNode(
            Node(num = 1, user = User.Builder().also { it.short_name = "ABCD" }.build(), position = position),
        )
        radioConfig.replaceAllSettings(listOf(ChannelSettings.Builder().build(), family))
        return MessageStamperImpl(nodes, radioConfig, location, prefs)
    }

    @Test
    fun `every channel is stamped until it is switched off`() = runTest {
        val stamper = stamper()
        assertEquals("ABCD: hola -33.44890,-70.66930", stamper.stamp("hola", ContactKey("0^all")))
        assertEquals("ABCD: hola -33.44890,-70.66930", stamper.stamp("hola", ContactKey("1^all")))
        prefs.setStampEnabled(family.mipipId(), false)
        assertEquals("hola", stamper.stamp("hola", ContactKey("1^all")))
        assertEquals("ABCD: hola -33.44890,-70.66930", stamper.stamp("hola", ContactKey("0^all")))
    }

    @Test
    fun `direct messages go out as typed`() = runTest {
        val stamper = stamper()
        listOf("8!00000002", "0!00000002", "!00000002").forEach {
            assertEquals("hola", stamper.stamp("hola", ContactKey(it)))
        }
    }

    @Test
    fun `a channel the app does not know yet is not stamped`() = runTest {
        assertEquals("hola", stamper().stamp("hola", ContactKey("5^all")))
    }

    @Test
    fun `the phone gives the position when the radio has none`() = runTest {
        val stamper = stamper(withPosition = false)
        phone.emitLocation(Location(latitude = -29.9045, longitude = -71.2489, timeMillis = 1))
        assertEquals("ABCD: hola -29.90450,-71.24890", stamper.stamp("hola", ContactKey("0^all")))
    }

    @Test
    fun `the message still goes out when no position can be had`() = runTest {
        assertEquals("ABCD: hola", stamper(withPosition = false).stamp("hola", ContactKey("0^all")))
        val denied =
            object : LocationRepository {
                override val receivingLocationUpdates = MutableStateFlow(false)

                override fun getLocations(): Flow<Location> = flow { error("permission denied") }
            }
        assertEquals("ABCD: hola", stamper(withPosition = false, denied).stamp("hola", ContactKey("0^all")))
    }

    @Test
    fun `the composer learns whether the channel is stamped and public`() = runTest {
        val stamper = stamper()
        val status = checkNotNull(stamper.status(ContactKey("0^all")).first())
        assertTrue(status.isPublic && status.hasNodePosition)
        assertNull(stamper.status(ContactKey("8!00000002")).first())
        prefs.setStampEnabled(family.mipipId(), false)
        assertNull(stamper.status(ContactKey("1^all")).first())
    }
}
