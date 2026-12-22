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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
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
import org.meshtastic.core.resources.mipip_destination_missing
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
import org.meshtastic.core.ui.component.MeshtasticDialog

/** Where an answer goes, as one choice. */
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
            Destination(
                kind = original?.destination ?: ReplyDestination.SAME_CHANNEL,
                channelId =
                original?.destinationChannel?.takeIf {
                    original.destination == ReplyDestination.OTHER_CHANNEL
                },
            ),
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
            // The dialog does not scroll by itself, and the variable chips alone outgrow a phone screen with the
            // keyboard open: without this the fields below them are cut off.
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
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
                DestinationChoices(channels = channels, selected = destination, onSelect = { destination = it })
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
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text(stringResource(Res.string.delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
    )
}

/**
 * Where the answer goes, as one choice per line. A dropdown here opened its menu in a separate popup window, which lost
 * its place inside the dialog whenever the dialog moved, as it does when the keyboard closes.
 */
@Composable
private fun DestinationChoices(channels: List<MipipChannel>, selected: Destination, onSelect: (Destination) -> Unit) {
    val choices =
        buildList<Pair<Destination, String>> {
            add(Destination(ReplyDestination.SAME_CHANNEL) to stringResource(Res.string.mipip_destination_same))
            add(Destination(ReplyDestination.DIRECT_MESSAGE) to stringResource(Res.string.mipip_destination_direct))
            channels.forEach {
                add(
                    Destination(ReplyDestination.OTHER_CHANNEL, it.id) to
                        stringResource(Res.string.mipip_destination_other, it.name),
                )
            }
            // A channel removed from the radio stays listed while chosen, so the choice is not left blank.
            if (none { it.first == selected }) {
                add(selected to stringResource(Res.string.mipip_destination_missing))
            }
        }
    Column(modifier = Modifier.fillMaxWidth().selectableGroup()) {
        Text(stringResource(Res.string.mipip_destination), style = MaterialTheme.typography.labelLarge)
        choices.forEach { (destination, label) ->
            Row(
                modifier =
                Modifier.fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .selectable(
                        selected = destination == selected,
                        onClick = { onSelect(destination) },
                        role = Role.RadioButton,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = destination == selected, onClick = null)
                Text(label, modifier = Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
