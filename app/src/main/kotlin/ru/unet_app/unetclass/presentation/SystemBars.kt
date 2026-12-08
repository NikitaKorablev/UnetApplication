package ru.unet_app.unetclass.presentation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import ru.unet_app.core.ui.UnetColors

/**
 * Переключает вид системных баров под текущий экран.
 *
 * [lightContent] = true — прозрачный бар со светлыми иконками (fullscreen поверх чёрного).
 * [lightContent] = false — белый бар [UnetColors.surface] с тёмными иконками (остальные экраны).
 */
@Composable
@Suppress("DEPRECATION") // window.statusBarColor учитывается при targetSdk < 35.
internal fun SystemBarsAppearance(lightContent: Boolean) {
    val view = LocalView.current
    val activity = view.context.findActivity() ?: return
    SideEffect {
        val window = activity.window
        val controller = WindowCompat.getInsetsController(window, view)
        window.statusBarColor =
            if (lightContent) Color.TRANSPARENT else UnetColors.surface.toArgb()
        controller.isAppearanceLightStatusBars = !lightContent
        controller.isAppearanceLightNavigationBars = !lightContent
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
