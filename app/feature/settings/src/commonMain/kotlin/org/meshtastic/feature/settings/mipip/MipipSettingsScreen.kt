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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.jetbrains.compose.resources.stringResource
import org.meshtastic.core.model.mipip.DeviceProtocol
import org.meshtastic.core.model.mipip.ReplyDestination
import org.meshtastic.core.model.mipip.ResponderCommand
import org.meshtastic.core.model.mipip.ResponderConfig
import org.meshtastic.core.resources.Res
import org.meshtastic.core.resources.edit
import org.meshtastic.core.resources.mipip_channel_public
import org.meshtastic.core.resources.mipip_channel_public_listen
import org.meshtastic.core.resources.mipip_command_add
import org.meshtastic.core.resources.mipip_commands
import org.meshtastic.core.resources.mipip_commands_full
import org.meshtastic.core.resources.mipip_commands_hint
import org.meshtastic.core.resources.mipip_cooldown
import org.meshtastic.core.resources.mipip_cooldown_minutes
import org.meshtastic.core.resources.mipip_destination_direct
import org.meshtastic.core.resources.mipip_destination_missing
import org.meshtastic.core.resources.mipip_destination_other
import org.meshtastic.core.resources.mipip_destination_same
import org.meshtastic.core.resources.mipip_listen_channels
import org.meshtastic.core.resources.mipip_mqtt
import org.meshtastic.core.resources.mipip_mqtt_summary
import org.meshtastic.core.resources.mipip_no_channels
import org.meshtastic.core.resources.mipip_responder
import org.meshtastic.core.resources.mipip_responder_enable
import org.meshtastic.core.resources.mipip_responder_enable_summary
import org.meshtastic.core.resources.mipip_responder_node
import org.meshtastic.core.resources.mipip_responder_radio
import org.meshtastic.core.resources.mipip_settings
import org.meshtastic.core.resources.mipip_stamp
import org.meshtastic.core.resources.mipip_stamp_summary
import org.meshtastic.core.ui.component.DropDownPreference
import org.meshtastic.core.ui.component.MainAppBar
import org.meshtastic.core.ui.component.SwitchPreference
import org.meshtastic.core.ui.icon.Edit
import org.meshtastic.core.ui.icon.MeshtasticIcons
import org.meshtastic.feature.settings.component.ExpressiveSection

private const val SECONDS_PER_MINUTE = 60

@Suppress("MagicNumber")
private val COOLDOWN_MINUTES = listOf(1, 2, 5, 15, 60)

@Suppress("LongMethod")
@Composable
fun MipipSettingsScreen(viewModel: MipipSettingsViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<CommandEdit?>(null) }

    editing?.let { edit ->
        val original = edit.original
        EditCommandDialog(
            original = original,
            channels = state.channels,
            takenTriggers = state.responder.commands.map { it.trigger }.filter { it != original?.trigger },
            onSave = {
                viewModel.saveCommand(original?.trigger, it)
                editing = null
            },
            onDelete =
            original?.let {
                {
                    viewModel.deleteCommand(it.trigger)
                    editing = null
                }
            },
            onDismiss = { editing = null },
        )
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            MainAppBar(
                title = stringResource(Res.string.mipip_settings),
                canNavigateUp = true,
                onNavigateUp = onBack,
                ourNode = null,
                showNodeChip = false,
                actions = {},
                onClickChip = {},
            )
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier.padding(paddingValues).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val nodeName = state.nodeName
            if (nodeName == null || state.channels.isEmpty()) {
                Text(stringResource(Res.string.mipip_no_channels), style = MaterialTheme.typography.bodyLarge)
            } else {
                StampSection(state.channels, viewModel::setStamp)
                ResponderSection(
                    nodeName = nodeName,
                    channels = state.channels,
                    config = state.responder,
                    radioAnswers = state.radioAnswers,
                    actions =
                    ResponderActions(
                        onEnabledChange = viewModel::setResponderEnabled,
                        onListeningChange = viewModel::setListening,
                        onCooldownChange = viewModel::setCooldown,
                        onAnswerMqttChange = viewModel::setAnswerMqtt,
                    ),
                )
                CommandsSection(
                    channels = state.channels,
                    commands = state.responder.commands,
                    onToggle = { command, enabled ->
                        viewModel.saveCommand(command.trigger, command.copy(enabled = enabled))
                    },
                    onEdit = { editing = CommandEdit(it) },
                )
            }
        }
    }
}

/** The command being edited; a null [original] is one not stored yet. */
private data class CommandEdit(val original: ResponderCommand?)

@Composable
private fun StampSection(channels: List<MipipChannel>, onStampChange: (String, Boolean) -> Unit) {
    ExpressiveSection(title = stringResource(Res.string.mipip_stamp)) {
        SectionHint(stringResource(Res.string.mipip_stamp_summary))
        channels.forEach { channel ->
            SwitchPreference(
                title = channel.name,
                summary = if (channel.isPublic) stringResource(Res.string.mipip_channel_public) else "",
                checked = channel.stamps,
                enabled = true,
                onCheckedChange = { onStampChange(channel.id, it) },
            )
        }
    }
}

/** What the automatic-answer settings can change. */
private class ResponderActions(
    val onEnabledChange: (Boolean) -> Unit,
    val onListeningChange: (String, Boolean) -> Unit,
    val onCooldownChange: (Int) -> Unit,
    val onAnswerMqttChange: (Boolean) -> Unit,
)

@Composable
private fun ResponderSection(
    nodeName: String,
    channels: List<MipipChannel>,
    config: ResponderConfig,
    radioAnswers: Boolean,
    actions: ResponderActions,
) {
    ExpressiveSection(title = stringResource(Res.string.mipip_responder)) {
        SectionHint(stringResource(Res.string.mipip_responder_node, nodeName))
        SwitchPreference(
            title = stringResource(Res.string.mipip_responder_enable),
            summary =
            stringResource(
                if (radioAnswers) Res.string.mipip_responder_radio else Res.string.mipip_responder_enable_summary,
            ),
            checked = config.enabled,
            enabled = true,
            onCheckedChange = actions.onEnabledChange,
        )
        SectionHint(stringResource(Res.string.mipip_listen_channels))
        channels.forEach { channel ->
            SwitchPreference(
                title = channel.name,
                summary = if (channel.isPublic) stringResource(Res.string.mipip_channel_public_listen) else "",
                checked = channel.id in config.listenChannels,
                enabled = config.enabled,
                onCheckedChange = { actions.onListeningChange(channel.id, it) },
            )
        }
        DropDownPreference(
            title = stringResource(Res.string.mipip_cooldown),
            enabled = config.enabled,
            items =
            COOLDOWN_MINUTES.map {
                it * SECONDS_PER_MINUTE to stringResource(Res.string.mipip_cooldown_minutes, it)
            },
            selectedItem = config.cooldownSeconds,
            onItemSelected = actions.onCooldownChange,
        )
        SwitchPreference(
            title = stringResource(Res.string.mipip_mqtt),
            summary = stringResource(Res.string.mipip_mqtt_summary),
            checked = config.answerMqtt,
            enabled = config.enabled,
            onCheckedChange = actions.onAnswerMqttChange,
        )
    }
}

@Composable
private fun CommandsSection(
    channels: List<MipipChannel>,
    commands: List<ResponderCommand>,
    onToggle: (ResponderCommand, Boolean) -> Unit,
    onEdit: (ResponderCommand?) -> Unit,
) {
    ExpressiveSection(title = stringResource(Res.string.mipip_commands)) {
        SectionHint(stringResource(Res.string.mipip_commands_hint))
        commands.forEach { command ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(command.trigger, style = MaterialTheme.typography.titleMedium)
                    Text(
                        command.template,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        destinationLabel(command, channels),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(onClick = { onEdit(command) }) {
                    Icon(MeshtasticIcons.Edit, contentDescription = stringResource(Res.string.edit))
                }
                Switch(checked = command.enabled, onCheckedChange = { onToggle(command, it) })
            }
        }
        if (commands.size < DeviceProtocol.MAX_COMMANDS) {
            TextButton(onClick = { onEdit(null) }, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(stringResource(Res.string.mipip_command_add))
            }
        } else {
            SectionHint(stringResource(Res.string.mipip_commands_full, DeviceProtocol.MAX_COMMANDS))
        }
    }
}

@Composable
private fun destinationLabel(command: ResponderCommand, channels: List<MipipChannel>): String =
    when (command.destination) {
        ReplyDestination.SAME_CHANNEL -> stringResource(Res.string.mipip_destination_same)

        ReplyDestination.DIRECT_MESSAGE -> stringResource(Res.string.mipip_destination_direct)

        ReplyDestination.OTHER_CHANNEL -> {
            val channel = channels.firstOrNull { it.id == command.destinationChannel }
            if (channel == null) {
                stringResource(Res.string.mipip_destination_missing)
            } else {
                stringResource(Res.string.mipip_destination_other, channel.name)
            }
        }
    }

@Composable
private fun SectionHint(text: String) {
    Text(
        text = text,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
