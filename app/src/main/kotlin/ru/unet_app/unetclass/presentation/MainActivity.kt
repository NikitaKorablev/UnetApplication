package ru.unet_app.unetclass.presentation

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.GravityCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import ru.unet_app.domain.utils.Router
import ru.unet_app.segmentation.domain.TaskStatus
import ru.unet_app.segmentation.service.displayText
import ru.unet_app.unetclass.R
import ru.unet_app.unetclass.databinding.ActivityMainBinding
import ru.unet_app.unetclass.presentation.viewmodel.MainViewModel
import ru.unet_app.unetclass.utils.MainActivityNav
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject lateinit var router: Router
    private lateinit var binding: ActivityMainBinding
    private lateinit var historyAdapter: HistoryAdapter
    private val viewModel: MainViewModel by viewModels()
    private val pickImage = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            runCatching { contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            viewModel.setSelectedImage(it)
        }
    }
    private val notificationsPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) Toast.makeText(this, "Разметка продолжится; уведомления отключены в настройках", Toast.LENGTH_LONG).show()
        viewModel.runSegmentation()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        historyAdapter = HistoryAdapter(onItemClick = viewModel::loadHistoryImage)
        binding.historyRecyclerView.apply { adapter = historyAdapter; layoutManager = LinearLayoutManager(this@MainActivity) }
        binding.selectImageBtn.setOnClickListener { pickImage.launch(arrayOf("image/png", "image/jpeg")) }
        binding.predictBtn.setOnClickListener {
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                notificationsPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            else viewModel.runSegmentation()
        }
        binding.cancelSegmentationBtn.setOnClickListener { viewModel.cancelSegmentation() }
        binding.settingsBtn.setOnClickListener { (router as MainActivityNav).toTransparencySettings(this, viewModel.lastSavedPath) }
        binding.moreInfoButton.setOnClickListener {
            viewModel.selectedHistoryItem.value?.let { (router as MainActivityNav).toInferenceDetails(this, it.outputPath) }
        }
        binding.menuBtn.setOnClickListener { binding.drawerLayout.openDrawer(GravityCompat.END) }
        binding.navigationView.setNavigationItemSelectedListener {
            when (it.itemId) {
                R.id.model_tflite -> viewModel.setModelType(false)
                R.id.model_pytorch -> viewModel.setModelType(true)
            }
            binding.drawerLayout.closeDrawer(GravityCompat.END)
            true
        }
        observe()
    }
    override fun onStart() {
        super.onStart()
        lifecycleScope.launch { viewModel.refreshHistory() }
    }
    private fun observe() = lifecycleScope.launch {
        repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch { viewModel.bitmap.collect { binding.imageView.setImageBitmap(it) } }
            launch { viewModel.historyItems.collect(historyAdapter::updateItems) }
            launch { viewModel.buttonsStateManager.selectImageButtonIsEnabled.collect { binding.selectImageBtn.isEnabled = it } }
            launch { viewModel.buttonsStateManager.predictButtonsIsEnabled.collect { binding.predictBtn.isEnabled = it } }
            launch { viewModel.buttonsStateManager.settingsButtonIsEnabled.collect { binding.settingsBtn.isEnabled = it } }
            launch { viewModel.buttonsStateManager.moreInfoButtonIsEnabled.collect { binding.moreInfoButton.isEnabled = it } }
            launch { viewModel.usePyTorch.collect { binding.navigationView.menu.findItem(if (it) R.id.model_pytorch else R.id.model_tflite).isChecked = true } }
            launch { viewModel.errorMessage.collect { if (it != null) Toast.makeText(this@MainActivity, it, Toast.LENGTH_LONG).show() } }
            launch { viewModel.task.collect { task ->
                binding.segmentationStatus.text = task?.displayText().orEmpty()
                binding.segmentationStatus.isVisible = task != null
                binding.cancelSegmentationBtn.isVisible = task?.active == true
                binding.cancelSegmentationBtn.isEnabled = task?.status != TaskStatus.STOPPING
                binding.menuBtn.isEnabled = task?.active != true
            } }
        }
    }
}
