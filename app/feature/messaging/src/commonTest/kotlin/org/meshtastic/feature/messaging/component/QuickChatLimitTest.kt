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
package org.meshtastic.feature.messaging.component

import org.meshtastic.core.model.QuickChatAction
import kotlin.test.Test
import kotlin.test.assertEquals

class QuickChatLimitTest {
    private fun appended(maxBytes: Int): String {
        var text = ""
        handleQuickChatAction(
            action = QuickChatAction(message = "x".repeat(250), mode = QuickChatAction.Mode.Append, position = 0),
            currentText = "",
            maxBytes = maxBytes,
            onUpdateText = { text = it },
            onSendMessage = {},
        )
        return text
    }

    @Test
    fun `an appended action leaves room for the name and coordinates`() {
        assertEquals(173, appended(messageByteLimit(stamped = true)).length)
        assertEquals(200, appended(messageByteLimit(stamped = false)).length)
    }
}
