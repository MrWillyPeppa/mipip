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
package org.meshtastic.core.prefs.mipip

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.Path
import org.meshtastic.core.di.CoroutineDispatchers
import org.meshtastic.core.model.mipip.ResponderCommand
import org.meshtastic.core.model.mipip.ResponderConfig
import org.meshtastic.core.prefs.di.asAppDataStore
import org.meshtastic.core.prefs.store.asPrefsStore
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.uuid.Uuid

class MipipPrefsImplTest {
    private val dispatcher = StandardTestDispatcher()
    private val scope = TestScope(dispatcher)
    private val dir: Path =
        (FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "mipipPrefsTest-${Uuid.random()}").also {
            FileSystem.SYSTEM.createDirectories(it)
        }

    @AfterTest
    fun tearDown() {
        scope.cancel()
        FileSystem.SYSTEM.deleteRecursively(dir)
    }

    private fun prefs() = MipipPrefsImpl(
        PreferenceDataStoreFactory.createWithPath(scope = scope, produceFile = { dir / "app.preferences_pb" })
            .asPrefsStore()
            .asAppDataStore(),
        CoroutineDispatchers(dispatcher, dispatcher, dispatcher),
    )

    @Test
    fun `an added and an edited command are stored and read back`() = scope.runTest {
        val prefs = prefs()
        prefs.updateResponderConfig(NODE) { it.copy(commands = it.commands + ResponderCommand("#hola", "chao")) }
        advanceUntilIdle()
        prefs.updateResponderConfig(NODE) { config ->
            config.copy(
                commands = config.commands.map { if (it.trigger == "#ping") it.copy(template = "nuevo") else it },
            )
        }
        advanceUntilIdle()

        val expected =
            listOf("#ping" to "nuevo", "#status" to ResponderConfig.DEFAULT_COMMANDS[1].template, "#hola" to "chao")
        assertEquals(expected, prefs.responderConfigs.value[NODE]?.commands?.map { it.trigger to it.template })
        assertEquals(expected, prefs.responderConfig(NODE).commands.map { it.trigger to it.template })
    }

    @Test
    fun `settings found on a radio never replace the ones stored here`() = scope.runTest {
        val prefs = prefs()
        val onRadio = ResponderConfig(commands = listOf(ResponderCommand("#radio", "ok")))
        prefs.updateResponderConfig(NODE) { it.copy(enabled = true) }
        // Not settled on purpose: the state flow has not loaded what was just stored.
        prefs.adoptResponderConfig(NODE, onRadio)
        prefs.adoptResponderConfig("!test0002", onRadio)
        advanceUntilIdle()

        assertEquals(ResponderConfig(enabled = true), prefs.responderConfig(NODE))
        assertEquals(onRadio, prefs.responderConfig("!test0002"))
    }

    private companion object {
        const val NODE = "!test0001"
    }
}
