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
package org.meshtastic.core.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertTrue

/** Holds Mipip's palette to WCAG AA: 4.5:1 for text and 3:1 for outlines. */
class MipipPaletteTest {

    @Test
    fun textIsReadableOnTheLightScheme() {
        assertText(primaryLight, surfaceLight)
        assertText(onPrimaryLight, primaryLight)
        assertText(onPrimaryContainerLight, primaryContainerLight)
        assertText(onSecondaryContainerLight, secondaryContainerLight)
        assertText(tertiaryLight, surfaceLight)
        assertText(onTertiaryLight, tertiaryLight)
        assertText(errorLight, surfaceLight)
        assertText(onErrorContainerLight, errorContainerLight)
        listOf(surfaceLight, surfaceContainerLight, surfaceContainerHighLight, surfaceContainerHighestLight).forEach {
            assertText(onSurfaceLight, it)
            assertText(onSurfaceVariantLight, it)
        }
        assertContrast(outlineLight, surfaceLight, MIN_OUTLINE)
    }

    @Test
    fun textIsReadableOnTheDarkScheme() {
        assertText(primaryDark, surfaceDark)
        assertText(onPrimaryDark, primaryDark)
        assertText(onPrimaryContainerDark, primaryContainerDark)
        assertText(onSecondaryContainerDark, secondaryContainerDark)
        assertText(tertiaryDark, surfaceDark)
        assertText(onTertiaryContainerDark, tertiaryContainerDark)
        assertText(errorDark, surfaceDark)
        assertText(onErrorContainerDark, errorContainerDark)
        listOf(surfaceDark, surfaceContainerDark, surfaceContainerHighDark, surfaceContainerHighestDark).forEach {
            assertText(onSurfaceDark, it)
            assertText(onSurfaceVariantDark, it)
        }
        assertContrast(outlineDark, surfaceDark, MIN_OUTLINE)
    }

    private fun assertText(text: Color, surface: Color) = assertContrast(text, surface, MIN_TEXT_CONTRAST)

    private fun assertContrast(color: Color, surface: Color, minimum: Float) {
        val ratio = contrastRatio(color, surface)
        assertTrue(ratio >= minimum, "$color on $surface is $ratio:1, below $minimum:1")
    }

    private companion object {
        const val MIN_OUTLINE = 3f
    }
}
