package ru.unet_app.unetclass.presentation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import ru.unet_app.core.ui.UnetColors

@Composable
@Suppress("DEPRECATION")
internal fun SystemBarsAppearance() {
    val view = LocalView.current
    val window = view.context.findActivity()?.window ?: return
    SideEffect {
        window.statusBarColor = UnetColors.surface.toArgb()
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = true
        controller.isAppearanceLightNavigationBars = true
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
