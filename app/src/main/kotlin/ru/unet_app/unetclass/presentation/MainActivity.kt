package ru.unet_app.unetclass.presentation

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import ru.unet_app.core.ui.UnetTheme
import ru.unet_app.domain.utils.Router
import ru.unet_app.unetclass.presentation.viewmodel.MainViewModel
import ru.unet_app.unetclass.utils.MainActivityNav
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : androidx.appcompat.app.AppCompatActivity() {
    @Inject lateinit var router: Router
    private val viewModel: MainViewModel by viewModels()
    private var composeError by mutableStateOf<String?>(null)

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
        setContentView(ComposeView(this).apply {
            setContent {
                UnetTheme {
                    HomeScreen(
                        viewModel = viewModel,
                        errorMessage = composeError,
                        onPickImage = { pickImage.launch(arrayOf("image/png", "image/jpeg")) },
                        onDismissError = { composeError = null },
                        onCancelTask = viewModel::cancelSegmentation,
                        onRunSegmentation = ::requestSegmentation,
                        onOpenSettings = {
                            (router as MainActivityNav).toTransparencySettings(
                                this@MainActivity,
                                viewModel.lastSavedPath,
                            )
                        },
                        onOpenDetails = { item ->
                            viewModel.loadHistoryImage(item)
                            (router as MainActivityNav).toInferenceDetails(this@MainActivity, item.outputPath)
                        },
                        onRefreshHistory = ::refreshHistory,
                        onClearHistory = {
                            Toast.makeText(this@MainActivity, "Пока не реализовано", Toast.LENGTH_SHORT).show()
                        },
                    )
                }
            }
        })
        observeErrors()
    }

    override fun onStart() {
        super.onStart()
        refreshHistory()
    }

    private fun requestSegmentation() {
        if (Build.VERSION.SDK_INT >= 33 &&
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
