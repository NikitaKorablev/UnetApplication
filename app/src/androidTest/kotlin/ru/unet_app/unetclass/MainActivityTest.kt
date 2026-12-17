package ru.unet_app.unetclass

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import ru.unet_app.unetclass.presentation.MainActivity

@RunWith(AndroidJUnit4::class)
class MainActivityTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun idleHomeOffersImageSelectionWithoutCancelAction() {
        composeRule.onNodeWithText("Выбрать изображение")
            .assertExists()
            .assertIsEnabled()
            .assertHasClickAction()
        composeRule.onNodeWithText("Отменить разметку").assertDoesNotExist()
    }
}
