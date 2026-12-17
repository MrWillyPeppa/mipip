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

/**
 * A command read from a channel message.
 *
 * @param trigger its first word, in lower case.
 * @param arguments the words after it. They name the nodes that should answer; with none, every node may.
 */
data class MeshCommand(val trigger: String, val arguments: List<String>) {

    /** Whether a node called [shortName], with id [nodeId], is asked to answer. */
    fun isAddressedTo(shortName: String, nodeId: String): Boolean = arguments.isEmpty() ||
        arguments.any { it.equals(shortName.trim(), ignoreCase = true) || it.equals(nodeId, ignoreCase = true) }

    companion object {
        /** A command starts with one of these, which keeps ordinary conversation from triggering an answer. */
        private const val MARKERS = "#/"

        private val whitespace = Regex("""\s+""")
        private val stampedName = Regex("""^.{1,12}?: (?=[$MARKERS])""")

        /** Reads a command typed by hand or stamped by Mipip, or null when [text] is not one. */
        fun parse(text: String): MeshCommand? {
            val words = MessageStamp.withoutCoordinates(text).trim().replace(stampedName, "").split(whitespace)
            val trigger = words.first()
            if (!isValidTrigger(trigger)) return null
            return MeshCommand(trigger.lowercase(), words.drop(1))
        }

        fun isValidTrigger(trigger: String): Boolean =
            trigger.length > 1 && trigger.first() in MARKERS && trigger.none { it.isWhitespace() }

        /** [input] as a trigger: one word, in lower case, marked with `#` unless it already has a marker. */
        fun normalizeTrigger(input: String): String {
            val word = input.trim().replace(whitespace, "").lowercase()
            return if (word.isEmpty() || word.first() in MARKERS) word else "#$word"
        }
    }
}
