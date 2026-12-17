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

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.meshtastic.core.model.mipip.MessageStamp
import org.meshtastic.core.repository.mipip.StampStatus
import org.meshtastic.core.resources.Res
import org.meshtastic.core.resources.mipip_stamp_hint
import org.meshtastic.core.resources.mipip_stamp_hint_no_position
import org.meshtastic.core.resources.mipip_stamp_hint_public

/** What can be typed, leaving room for the name and coordinates when the message will be [stamped]. */
internal fun messageByteLimit(stamped: Boolean): Int =
    MESSAGE_CHARACTER_LIMIT_BYTES - if (stamped) MessageStamp.MAX_OVERHEAD_BYTES else 0

/** Says above the composer what will be added to the message, since the text field does not show it. */
@Composable
internal fun MessageStampHint(status: StampStatus, modifier: Modifier = Modifier) {
    val text =
        when {
            status.isPublic -> Res.string.mipip_stamp_hint_public
            status.hasNodePosition -> Res.string.mipip_stamp_hint
            else -> Res.string.mipip_stamp_hint_no_position
        }
    Text(
        text = stringResource(text),
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 2.dp),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
