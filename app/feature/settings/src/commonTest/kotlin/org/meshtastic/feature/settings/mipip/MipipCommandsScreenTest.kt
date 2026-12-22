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
package org.meshtastic.feature.settings.mipip

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.meshtastic.core.model.mipip.ReplyDestination
import org.meshtastic.core.model.mipip.ResponderCommand
import org.meshtastic.core.model.mipip.ResponderConfig
import org.meshtastic.core.model.mipip.mipipId
import org.meshtastic.core.repository.mipip.MipipDeviceLink
import org.meshtastic.core.resources.Res
import org.meshtastic.core.resources.edit
import org.meshtastic.core.resources.getString
import org.meshtastic.core.resources.mipip_command_add
import org.meshtastic.core.resources.mipip_destination_missing
import org.meshtastic.core.resources.mipip_destination_other
import org.meshtastic.core.resources.mipip_template
import org.meshtastic.core.resources.mipip_trigger
import org.meshtastic.core.resources.save
import org.meshtastic.core.testing.FakeMipipPrefs
import org.meshtastic.core.testing.FakeNodeRepository
import org.meshtastic.core.testing.FakeRadioConfigRepository
import org.meshtastic.core.testing.TestDataFactory
import org.meshtastic.proto.ChannelSet
import org.meshtastic.proto.ChannelSettings
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Adds and edits a command through the screen, as a person would, and checks what is stored. */
@OptIn(ExperimentalTestApi::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class MipipCommandsScreenTest {

    private val prefs = FakeMipipPrefs()
    private val nodes = FakeNodeRepository().apply { setOurNode(TestDataFactory.createTestNode(userId = NODE_ID)) }
    private val channel = ChannelSettings.Builder().name("Test").build()
    private val radio =
        FakeRadioConfigRepository().apply { setChannelSet(ChannelSet.Builder().settings(listOf(channel)).build()) }
    private val link =
        object : MipipDeviceLink {
            override val firmwareNodes: StateFlow<Set<Int>> = MutableStateFlow(emptySet())

            override fun onPrivatePacket(payload: ByteArray, fromNum: Int, myNodeNum: Int) = Unit
        }

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun stored() = prefs.responderConfigs.value[NODE_ID]?.commands.orEmpty()

    @Test
    fun addingACommandStoresIt() = runComposeUiTest {
        val viewModel = MipipSettingsViewModel(prefs, nodes, radio, link)
        setContent { MipipSettingsScreen(viewModel = viewModel, onBack = {}) }

        onNodeWithText(getString(Res.string.mipip_command_add)).performScrollTo().performClick()
        onNodeWithText(getString(Res.string.mipip_trigger)).performTextInput("hola")
        onNodeWithText(getString(Res.string.mipip_template)).performTextInput("chao {remitente}")
        onNodeWithText(getString(Res.string.save)).performClick()
        waitForIdle()

        assertEquals(listOf("#ping", "#status", "#hola"), stored().map { it.trigger })
        onNodeWithText("#hola").performScrollTo()
    }

    @Test
    fun editingACommandStoresTheChange() = runComposeUiTest {
        val viewModel = MipipSettingsViewModel(prefs, nodes, radio, link)
        setContent { MipipSettingsScreen(viewModel = viewModel, onBack = {}) }

        onAllNodesWithContentDescription(getString(Res.string.edit))[0].performScrollTo().performClick()
        onNodeWithText(getString(Res.string.mipip_template)).performTextClearance()
        onNodeWithText(getString(Res.string.mipip_template)).performTextInput("nuevo texto")
        onNodeWithText(getString(Res.string.save)).performClick()
        waitForIdle()

        assertEquals("nuevo texto", stored().first { it.trigger == "#ping" }.template)
    }

    @Test
    fun choosingAChannelForTheAnswerStoresIt() = runComposeUiTest {
        val viewModel = MipipSettingsViewModel(prefs, nodes, radio, link)
        setContent { MipipSettingsScreen(viewModel = viewModel, onBack = {}) }

        onAllNodesWithContentDescription(getString(Res.string.edit))[0].performScrollTo().performClick()
        onNodeWithText(getString(Res.string.mipip_destination_other, "Test")).performScrollTo().performClick()
        onNodeWithText(getString(Res.string.save)).performClick()
        waitForIdle()

        val ping = stored().first { it.trigger == "#ping" }
        assertEquals(ReplyDestination.OTHER_CHANNEL, ping.destination)
        assertEquals(channel.mipipId(), ping.destinationChannel)
    }

    @Test
    fun aChannelNoLongerOnTheRadioStaysChosenInsteadOfBlank() = runComposeUiTest {
        prefs.updateResponderConfig(NODE_ID) {
            ResponderConfig(commands = listOf(ResponderCommand("#aviso", "ok", ReplyDestination.OTHER_CHANNEL, "gone")))
        }
        val viewModel = MipipSettingsViewModel(prefs, nodes, radio, link)
        setContent { MipipSettingsScreen(viewModel = viewModel, onBack = {}) }

        onAllNodesWithContentDescription(getString(Res.string.edit))[0].performScrollTo().performClick()
        val missing = onAllNodesWithText(getString(Res.string.mipip_destination_missing))
        missing.assertCountEquals(2) // the command's line on the screen, and the choice in the dialog
        missing[1].assertIsSelected()
    }

    private companion object {
        const val NODE_ID = "!test0001"
    }
}
