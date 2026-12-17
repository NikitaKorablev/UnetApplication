package ru.unet_app.inference_details.presentation.detail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import ru.unet_app.core.ui.UnetTheme

@RunWith(AndroidJUnit4::class)
class ResultScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun missingResultPathShowsRecoverableErrorAndBackAction() {
        var backClicks = 0
        composeRule.setContent {
            UnetTheme {
                ResultScreen(
                    predictionPath = null,
                    onBack = { backClicks++ },
                    transparencyContent = {},
                )
            }
        }

        composeRule.onNodeWithText("Результат анализа").assertIsDisplayed()
        composeRule.onNodeWithText("Путь к результату не задан").assertIsDisplayed()
        composeRule.onNodeWithText("‹  UNETCLASS / LAB").assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertEquals(1, backClicks) }
    }
}
