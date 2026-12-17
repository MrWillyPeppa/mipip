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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.meshtastic.core.model.mipip.DeviceProtocol
import org.meshtastic.core.model.mipip.MeshCommand
import org.meshtastic.core.model.mipip.ReplyDestination
import org.meshtastic.core.model.mipip.ReplyTemplate
import org.meshtastic.core.model.mipip.ReplyVariable
import org.meshtastic.core.model.mipip.ResponderCommand
import org.meshtastic.core.resources.Res
import org.meshtastic.core.resources.cancel
import org.meshtastic.core.resources.delete
import org.meshtastic.core.resources.mipip_command_add
import org.meshtastic.core.resources.mipip_command_edit
import org.meshtastic.core.resources.mipip_destination
import org.meshtastic.core.resources.mipip_destination_direct
import org.meshtastic.core.resources.mipip_destination_other
import org.meshtastic.core.resources.mipip_destination_same
import org.meshtastic.core.resources.mipip_template
import org.meshtastic.core.resources.mipip_template_error
import org.meshtastic.core.resources.mipip_template_size
import org.meshtastic.core.resources.mipip_trigger
import org.meshtastic.core.resources.mipip_trigger_error
import org.meshtastic.core.resources.mipip_trigger_hint
import org.meshtastic.core.resources.mipip_variables
import org.meshtastic.core.resources.save
import org.meshtastic.core.ui.component.DropDownPreference
import org.meshtastic.core.ui.component.MeshtasticDialog

/** Where an answer goes, as one menu choice. */
private data class Destination(val kind: ReplyDestination, val channelId: String? = null)

/**
 * Adds or edits a command.
 *
 * @param takenTriggers the triggers of the other commands, which this one may not repeat.
 * @param onDelete null for a command that is not stored yet.
 */
@Suppress("LongMethod", "LongParameterList")
@Composable
internal fun EditCommandDialog(
    original: ResponderCommand?,
    channels: List<MipipChannel>,
    takenTriggers: List<String>,
    onSave: (ResponderCommand) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var triggerInput by remember { mutableStateOf(original?.trigger.orEmpty()) }
    var template by remember { mutableStateOf(original?.template.orEmpty()) }
    var destination by remember {
        mutableStateOf(
            Destination(original?.destination ?: ReplyDestination.SAME_CHANNEL, original?.destinationChannel),
        )
    }
    // Errors wait for the first attempt to save, so an empty form does not open in red.
    var showErrors by remember { mutableStateOf(false) }

    val trigger = MeshCommand.normalizeTrigger(triggerInput)
    // Limits of the Mipip firmware, so a command set here also fits on the radio.
    val triggerValid =
        MeshCommand.isValidTrigger(trigger) &&
            trigger !in takenTriggers &&
            trigger.encodeToByteArray().size <= DeviceProtocol.MAX_TRIGGER_BYTES
    // An answer that reads as a command is never sent, so it is refused here rather than failing silently later.
    val templateValid =
        template.isNotBlank() &&
            MeshCommand.parse(template) == null &&
            template.trim().encodeToByteArray().size <= DeviceProtocol.MAX_TEMPLATE_BYTES

    MeshtasticDialog(
        title = stringResource(if (original == null) Res.string.mipip_command_add else Res.string.mipip_command_edit),
        confirmText = stringResource(Res.string.save),
        dismissText = stringResource(Res.string.cancel),
        onDismiss = onDismiss,
        onConfirm = {
            if (triggerValid && templateValid) {
                onSave(
                    ResponderCommand(
                        trigger = trigger,
                        template = template.trim(),
                        destination = destination.kind,
                        destinationChannel = destination.channelId,
                        enabled = original?.enabled ?: true,
                    ),
                )
            } else {
                showErrors = true
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val triggerError = showErrors && !triggerValid
                OutlinedTextField(
                    value = triggerInput,
                    onValueChange = { triggerInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(Res.string.mipip_trigger)) },
                    supportingText = {
                        val hint = if (triggerError) Res.string.mipip_trigger_error else Res.string.mipip_trigger_hint
                        Text(stringResource(hint))
                    },
                    isError = triggerError,
                    singleLine = true,
                )
                val templateError = showErrors && !templateValid
                OutlinedTextField(
                    value = template,
                    onValueChange = { template = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(Res.string.mipip_template)) },
                    supportingText = {
                        Text(
                            if (templateError) {
                                stringResource(Res.string.mipip_template_error)
                            } else {
                                stringResource(Res.string.mipip_template_size, ReplyTemplate.MAX_REPLY_BYTES)
                            },
                        )
                    },
                    isError = templateError,
                    minLines = 2,
                )
                Text(stringResource(Res.string.mipip_variables), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReplyVariable.entries.forEach { variable ->
                        SuggestionChip(
                            onClick = {
                                val gap = if (template.isEmpty() || template.last().isWhitespace()) "" else " "
                                template += gap + variable.placeholder
                            },
                            label = { Text(variable.key) },
                        )
                    }
                }
                val fixedDestinations =
                    listOf(
                        Destination(ReplyDestination.SAME_CHANNEL) to stringResource(Res.string.mipip_destination_same),
                        Destination(ReplyDestination.DIRECT_MESSAGE) to
                            stringResource(Res.string.mipip_destination_direct),
                    )
                val channelDestinations = channels.map {
                    Destination(ReplyDestination.OTHER_CHANNEL, it.id) to
                        stringResource(Res.string.mipip_destination_other, it.name)
                }
                DropDownPreference(
                    title = stringResource(Res.string.mipip_destination),
                    enabled = true,
                    items = fixedDestinations + channelDestinations,
                    selectedItem = destination,
                    onItemSelected = { destination = it },
                )
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text(stringResource(Res.string.delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
    )
}
