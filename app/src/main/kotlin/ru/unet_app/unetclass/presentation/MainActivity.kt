package ru.unet_app.unetclass.presentation

import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.GravityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import ru.unet_app.domain.utils.Router
import ru.unet_app.unetclass.R
import ru.unet_app.unetclass.databinding.ActivityMainBinding
import ru.unet_app.unetclass.presentation.viewmodel.MainViewModel
import ru.unet_app.unetclass.utils.MainActivityNav
import java.io.File
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject
    lateinit var router: Router

    private lateinit var binding: ActivityMainBinding
    private lateinit var historyAdapter: HistoryAdapter

    // Получаем ViewModel с использованием фабрики
    private val viewModel: MainViewModel by viewModels()

    // Современный способ получения результата из другого Activity
    private val pickImage = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            val bitmap = MediaStore.Images.Media.getBitmap(contentResolver, it)
            viewModel.setSelectedImage(bitmap, it)
        }
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            Toast.makeText(this, "Storage permission granted", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Storage permission is required to save results", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        checkStoragePermission()

        // Инициализация RecyclerView и адаптера
        initRecyclerView()

        // Инициализация при первом запуске
        binding.predictBtn.isEnabled = false // Кнопка "Predict" отключена по умолчанию
        binding.moreInfoButton.isEnabled = false

        // Подписка на LiveData из ViewModel
        observeViewModel()

        binding.selectImageBtn.setOnClickListener {
            pickImage.launch("image/*")
        }

        binding.predictBtn.setOnClickListener {
            viewModel.bitmap.value?.let { bitmap ->
                viewModel.buttonsStateManager.disableButtons()
                viewModel.runSegmentation(bitmap)
            }
        }

        binding.settingsBtn.setOnClickListener {
            (router as MainActivityNav).toTransparencySettings(
                this,
                viewModel.lastSavedPath
            )
        }

        binding.menuBtn.setOnClickListener {
            binding.drawerLayout.openDrawer(GravityCompat.END)
        }

        binding.navigationView.setNavigationItemSelectedListener { item ->
            when (item.itemId) {
                R.id.model_tflite -> viewModel.setModelType(false)
                R.id.model_pytorch -> viewModel.setModelType(true)
            }
            binding.drawerLayout.closeDrawer(GravityCompat.END)
            true
        }

        binding.moreInfoButton.setOnClickListener {
            viewModel.selectedHistoryItem.value?.let { historyItem ->
                (router as MainActivityNav).toInferenceDetails(
                    this, historyItem.outputPath
                )
            } ?: run {
                Toast.makeText(
                    this,
                    "Please select a prediction first",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun initRecyclerView() {
        historyAdapter = HistoryAdapter(onItemClick = { historyItem ->
            // Обработка клика по элементу истории через ViewModel
            viewModel.loadHistoryImage(historyItem)
        })

        binding.historyRecyclerView.apply {
            adapter = historyAdapter
            layoutManager = LinearLayoutManager(this@MainActivity)
        }
    }

    private fun loadBitmapFromPath(imagePath: String): Bitmap? {
        return try {
            val file = File(imagePath)
            if (file.exists()) {
                BitmapFactory.decodeFile(file.absolutePath)
            } else {
                null
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun observeViewModel() = lifecycleScope.launch {
        repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch {
                viewModel.bitmap.collect { binding.imageView.setImageBitmap(it) }
            }

            launch {
                viewModel.buttonsStateManager.selectImageButtonIsEnabled.collect {
                    binding.selectImageBtn.isEnabled = it
                }
            }

            launch {
                viewModel.buttonsStateManager.predictButtonsIsEnabled.collect {
                    binding.predictBtn.isEnabled = it
                }
            }

            launch {
                viewModel.buttonsStateManager.settingsButtonIsEnabled.collect {
                    binding.settingsBtn.isEnabled = it
                }
            }

            launch {
                viewModel.buttonsStateManager.moreInfoButtonIsEnabled.collect {
                    binding.moreInfoButton.isEnabled = it
                }
            }

            launch {
                viewModel.historyItems.collect { historyAdapter.updateItems(it) }
            }

            launch {
                viewModel.usePyTorch.collect { usePyTorch ->
                    val menu = binding.navigationView.menu

                    val itemId = if (usePyTorch) R.id.model_pytorch else R.id.model_tflite
                    menu.findItem(itemId).isChecked = true
                }
            }

            launch {
                viewModel.errorMessage.collect { errorMessage ->
                    errorMessage?.let {
                        Toast.makeText(this@MainActivity, it, Toast.LENGTH_LONG).show()
                    }
                }
            }

            launch {
                viewModel.segmentationResult.collect { resultBitmap ->
                    resultBitmap?.let {
                        binding.imageView.setImageBitmap(it)
                        Toast.makeText(
                            this@MainActivity,
                            "Results saved successfully in Pictures/UnetClass/",
                            Toast.LENGTH_LONG
                        ).show()
                        viewModel.clearSegmentationResultEvent()
                    }
                }
            }
        }
    }

    private fun checkStoragePermission() {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissionLauncher.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
    }

    companion object {
        const val TAG = "MainActivity"
    }
}
