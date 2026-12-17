package ru.unet_app.unetclass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import ru.unet_app.core.ui.UnetTheme
import ru.unet_app.unetclass.presentation.HistoryHeader

@RunWith(AndroidJUnit4::class)
class HistoryHeaderTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun clearActionFitsOneLineBesideHeadingOnRegularWidth() {
        var clicks = 0
        composeRule.setContent {
            UnetTheme {
                Box(Modifier.width(360.dp)) {
                    HistoryHeader("2 анализа", canClear = true, onClear = { clicks++ })
                }
            }
        }

        composeRule.onNodeWithText("Последние результаты").assertIsDisplayed()
        composeRule.onNodeWithText("2 анализа").assertIsDisplayed()
        composeRule.onNodeWithText("Очистить")
            .assertIsDisplayed()
            .assertTextEquals("Очистить")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.runOnIdle { assertEquals(1, clicks) }
    }

    @Test
    fun narrowWidthKeepsClearLabelWholeAndKeepsTargetSize() {
        composeRule.setContent {
            UnetTheme {
                Box(Modifier.width(220.dp)) {
                    HistoryHeader("128 анализов", canClear = true, onClear = {})
                }
            }
        }

        composeRule.onNodeWithText("Очистить")
            .assertIsDisplayed()
            .assertTextEquals("Очистить")
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun emptyHistoryHasNoClearAction() {
        composeRule.setContent {
            UnetTheme {
                Box(Modifier.width(360.dp)) {
                    HistoryHeader("0 анализов", canClear = false, onClear = {})
                }
            }
        }

        composeRule.onNodeWithText("Очистить").assertDoesNotExist()
    }

    @Test
    fun enlargedSystemFontKeepsClearLabelWhole() {
        composeRule.setContent {
            UnetTheme {
                val density = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(density.density, fontScale = 2f),
                ) {
                    Box(Modifier.width(360.dp)) {
                        HistoryHeader("2 анализа", canClear = true, onClear = {})
                    }
                }
            }
        }

        composeRule.onNodeWithText("Очистить")
            .assertIsDisplayed()
            .assertTextEquals("Очистить")
            .assertHeightIsAtLeast(48.dp)
    }
}
