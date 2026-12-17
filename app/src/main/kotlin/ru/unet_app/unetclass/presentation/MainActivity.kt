package ru.unet_app.unetclass.presentation

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import ru.unet_app.core.ui.UnetColors
import ru.unet_app.core.ui.UnetTheme
import ru.unet_app.unetclass.R
import ru.unet_app.unetclass.presentation.viewmodel.MainViewModel
import ru.unet_app.transparency_settings.presentation.TransparencyViewModel

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()
    private val transparencyViewModel: TransparencyViewModel by viewModels()
    private var composeError by mutableStateOf<String?>(null)
    private val savedMaskViewer by lazy { SavedMaskViewer(applicationContext) }
    private var viewerLaunched = false

    private val pickImage = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    it,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.setSelectedImage(it)
        }
    }

    private val notificationsPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) {
            Toast.makeText(
                this,
                "Разметка продолжится; уведомления отключены в настройках",
                Toast.LENGTH_LONG,
            ).show()
        }
        viewModel.runSegmentation()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            // Белая полоса, тёмные часы/иконки на всех API и при любой системной теме.
            statusBarStyle = SystemBarStyle.light(
                UnetColors.surface.toArgb(),
                UnetColors.surface.toArgb(),
            ),
            // Прозрачный низ на жестовой навигации, тёмный скрим на кнопочной (API < 29).
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.BLACK),
        )
        setContent {
            UnetTheme {
                AppNavHost(
                    mainViewModel = viewModel,
                    transparencyViewModel = transparencyViewModel,
                    errorMessage = composeError,
                    onOpenMask = ::openSavedMask,
                    actions = HomeScreenActions(
                        onPickImage = { pickImage.launch(arrayOf("image/png", "image/jpeg")) },
                        onDismissError = { composeError = null },
                        onCancelTask = viewModel::cancelSegmentation,
                        onRunSegmentation = ::requestSegmentation,
                        onRefreshHistory = ::refreshHistory,
                        onClearHistory = {
                            Toast.makeText(this@MainActivity, "Пока не реализовано", Toast.LENGTH_SHORT).show()
                        },
                    ),
                )
            }
        }
        observeErrors()
        lifecycleScope.launch { savedMaskViewer.cleanExpiredCopies() }
    }

    override fun onResume() {
        super.onResume()
        viewerLaunched = false
    }

    // Fallback catches keep the user on the result screen with a toast; exception details
    // are not shown because they leak provider internals.
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    private suspend fun openSavedMask(resultPath: String) {
        if (viewerLaunched) return
        try {
            val intent = savedMaskViewer.prepare(resultPath)
            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) || viewerLaunched) return
            startActivity(intent)
            viewerLaunched = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.no_image_viewer, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, R.string.cannot_open_saved_mask, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onStart() {
        super.onStart()
        refreshHistory()
    }

    private fun requestSegmentation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationsPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.runSegmentation()
        }
    }

    private fun refreshHistory() {
        lifecycleScope.launch { viewModel.refreshHistory() }
    }

    private fun observeErrors() = lifecycleScope.launch {
        repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.errorMessage.collect { message ->
                if (message != null) composeError = message
            }
        }
    }
}
