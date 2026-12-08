# UnetClass (U-Net Image Segmentation)

An Android application for **semantic image segmentation** using **U-Net neural networks** with **PyTorch Mobile** and **TensorFlow Lite / LiteRT** backends. Designed for visualization of cellular structures in microscopy images.

## 🎯 Overview

**UnetClass** processes selected microscopy images using U-Net models and identifies **6 different cellular structures**:

- **Mitochondria** - Cellular energy producers
- **PSD** (Postsynaptic Density) - Synaptic connection markers
- **Vesicles** - Cellular transport containers
- **Axon** - Nerve fiber structures
- **Boundaries** - Cell borders
- **Mitochondrial Boundaries** - Mitochondria membranes

The application features a **modular Clean Architecture** with multiple ML backends, dependency injection via Hilt, and tiled inference for handling high-resolution images efficiently.

## 🏗️ Architecture

### Module Structure

This project follows a **multi-module architecture** for better separation of concerns, reusability, and build times:

```
UnetClass/
├── :app                           # Android Application module
├── :core
│   ├── :core:model               # Domain models & data classes
│   ├── :core:domain              # Router marker interface
│   ├── :core:datastore           # Data persistence & repositories
│   └── :core:unet                # ML inference engine (PyTorch & TFLite)
└── :features
    ├── :features:inference_details      # Inference details & fullscreen view
    └── :features:transparency_settings  # UI for adjusting visualization opacities
```

## Module dependency graph

<!--region graph-->
```mermaid
---
config:
  layout: elk
  elk:
    nodePlacementStrategy: SIMPLE
---
graph TB
  :app[app]:::android-application
  :core:unet[core:unet]:::android-library
  :core:model[core:model]:::android-library
  :core:datastore[core:datastore]:::android-library
  :core:domain[core:domain]:::android-library
  :features:transparency_settings[features:transparency_settings]:::android-feature
  :features:inference_details[features:inference_details]:::android-feature

  :app --> :core:unet
  :app --> :core:model
  :app --> :core:datastore
  :app --> :core:domain
  :app --> :features:transparency_settings
  :app --> :features:inference_details
  
  :core:unet --> :core:model
  :core:unet --> :core:datastore
  
  :core:datastore --> :core:model
  
  :features:transparency_settings --> :core:domain
  :features:transparency_settings --> :core:model
  :features:transparency_settings --> :core:datastore

  :features:inference_details --> :core:model

classDef android-application fill:#CAFFBF,stroke:#000,stroke-width:2px,color:#000;
classDef android-feature fill:#FFD6A5,stroke:#000,stroke-width:2px,color:#000;
classDef android-library fill:#9BF6FF,stroke:#000,stroke-width:2px,color:#000;
classDef android-test fill:#A0C4FF,stroke:#000,stroke-width:2px,color:#000;
classDef jvm-library fill:#BDB2FF,stroke:#000,stroke-width:2px,color:#000;
classDef unknown fill:#FFADAD,stroke:#000,stroke-width:2px,color:#000;
```

<details><summary>📋 Graph legend</summary>

```mermaid
graph TB
  application[application]:::android-application
  feature[feature]:::android-feature
  library[library]:::android-library
  jvm[jvm]:::jvm-library

  application -.-> feature
  library --> jvm

classDef android-application fill:#CAFFBF,stroke:#000,stroke-width:2px,color:#000;
classDef android-feature fill:#FFD6A5,stroke:#000,stroke-width:2px,color:#000;
classDef android-library fill:#9BF6FF,stroke:#000,stroke-width:2px,color:#000;
classDef android-test fill:#A0C4FF,stroke:#000,stroke-width:2px,color:#000;
classDef jvm-library fill:#BDB2FF,stroke:#000,stroke-width:2px,color:#000;
classDef unknown fill:#FFADAD,stroke:#000,stroke-width:2px,color:#000;
```

</details>
<!--endregion-->

### Module Details

| Module | Type | Description | Key Components |
|--------|------|-------------|----------------|
| **`:app`** | Android Application | Main app with UI, ViewModels, navigation & Hilt setup | `MainActivity`, `MainViewModel`, Use Cases |
| **`:core:unet`** | Android Library | Dual ML inference engine (PyTorch + TFLite) with tiled processing | `UnetModel`, `PyTorchModel`, `TFLiteModel`, `SplitImageIntoTilesUseCase` |
| **`:core:model`** | Android Library | Shared domain models & data classes | `Tile`, `ImageData`, `PredictedClasses`, `TransparencyState`, `ResultState`, `InferenceMetadata` |
| **`:core:datastore`** | Android Library | Data persistence & repository implementations | `ImageRepository`, `PredictionHistoryRepository`, `ImageSaver` |
| **`:core:domain`** | Android Library | Navigation contract placeholder; currently contains an empty marker interface | `Router` interface |
| **`:features:inference_details`** | Android Feature | Detailed inference results & fullscreen viewer | `DetailActivity`, `FullscreenActivity` |
| **`:features:transparency_settings`** | Android Feature | UI for adjusting class visualization opacities | `TransparencySettingsActivity`, `TransparencyViewModel` |

> **Current architecture:** `:features:transparency_settings` and `:core:unet` depend directly on `:core:datastore`. Segmentation and saving use cases, along with the history UI (`presentation.HistoryAdapter`), remain in `:app`. The module boundaries do not enforce strict Clean Architecture.

## 🚀 Supported Inference Engines

| Engine | Backend | Acceleration | Status | Model File |
| :--- | :--- | :--- | :---: | :--- |
| **PyTorch Mobile** | `PyTorchModel` | CPU | ✅ Active | `traced_model.pt` |
| **TensorFlow Lite** | `TFLiteModel` | GPU, with CPU fallback during initialization (LiteRT) | ✅ Active | `tiny_unet_v3.tflite` |

### Engine Features

**PyTorch Mobile:**
- Sequential tile inference (one `forward()` call per tile)
- Direct tensor manipulation
- Model format: TorchScript (`.pt`)

**TensorFlow Lite with LiteRT:**
- LiteRT `CompiledModel` API with GPU acceleration and CPU fallback if GPU initialization fails
- Manual normalization of grayscale pixel values to [0, 1]; the declared `ImageProcessor` is not used by inference
- Optimized for mobile deployment
- Model format: TFLite (`.tflite`)

## 🧠 Segmentation Pipeline

The image segmentation process follows these steps:

1. **Image Selection** - User selects microscopy image from gallery
2. **Preprocessing** - Convert the selected image to grayscale
3. **Tile Splitting** - Divide image into 256x256 tiles with a 192px step (64px overlap; edge tiles may overlap more)
4. **Inference** - Normalize tile pixels to [0, 1] and run each tile through the selected model (TFLite by default, or PyTorch)
5. **Stitching** - Copy the central 192x192 region of each prediction, discarding a 32px margin on each side; overlapping writes overwrite earlier values without blending
6. **Label Generation** - Create masks for each of 6 classes
7. **Post-processing** - Generate united mask and save results
8. **Visualization** - Display with configurable transparency per class

## 📊 Performance Characteristics

Key performance metrics tracked:

1. **Execution Time** - Time spent in `model.predict()` (ms), excluding model initialization, tile splitting and file saving
2. **Memory Usage** - Sum of non-negative Java and native heap deltas around `model.predict()`; this is not peak memory usage
3. **Image Dimensions** - Width and height saved with the inference metrics in `metadata.json` and displayed in the details screen
4. **Tile Processing** - 256x256 tiles; full-image masks and the tile list still consume memory proportional to image size

### Current limitations

- Input images must be at least 256 pixels in both dimensions; the tile splitter does not pad smaller images.
- Stitching discards tile margins even at image edges, leaving a 32px outer border without predictions.
- The main screen lists predictions created in the current session. Saved-history loading is not wired into that screen, and the history repository scans public `Pictures/UnetClass` while new results are saved in app-specific external storage.

## 🛠️ Tech Stack

- **Language**: Kotlin
- **Architecture**: Clean Architecture + MVVM
- **Dependency Injection**: Dagger Hilt
- **ML Frameworks**: 
  - PyTorch Mobile (`org.pytorch:pytorch_android`)
  - TensorFlow Lite (`com.google.ai.edge.litert`)
- **Image Loading**: Glide + PhotoView
- **Async Processing**: Kotlin Coroutines
- **UI**: View Binding, RecyclerView
- **Min SDK**: 24 (Android 7.0)
- **Target SDK**: 34
- **Compile SDK**: 36
- **JVM Target**: 17

## 🔌 Dependencies

### ML Inference
```kotlin
// PyTorch Mobile
implementation(libs.pytorch.android)
implementation(libs.pytorch.android.torchvision)

// TensorFlow Lite / LiteRT
implementation(libs.litert)
implementation(libs.litert.gpu.api)
```

### Dependency Injection
```kotlin
// Dagger Hilt
implementation(libs.hilt.android)
ksp(libs.hilt.compiler)
```

### Image Processing
```kotlin
// Glide
implementation(libs.glide)
annotationProcessor(libs.compiler)

// PhotoView (image zoom)
implementation(libs.photoview)
```

### AndroidX & UI
```kotlin
implementation(libs.androidx.core.ktx)
implementation(libs.androidx.appcompat)
implementation(libs.material)
implementation(libs.androidx.lifecycle.viewmodel.ktx)
implementation(libs.androidx.activity.ktx)
implementation(libs.work.runtime)
```

## 🚀 Getting Started

### Prerequisites
- Android Studio compatible with the configured Android Gradle Plugin (8.13.0)
- JDK 17
- Android SDK Platform 36 (compile); the app targets API 34
- Minimum Android 7.0 (API 24)

### Build & Run

```bash
# From the checkout directory containing settings.gradle.kts and gradlew

# Build the project
./gradlew :app:assembleDebug

# Install on device
./gradlew :app:installDebug
```

On Windows PowerShell, use `.\gradlew.bat :app:assembleDebug` and `.\gradlew.bat :app:installDebug`. Installation requires a connected device or running emulator. Configure the Android SDK through Android Studio or `sdk.dir` in an untracked `local.properties` file. The repository includes the Gradle 8.13 wrapper.

### Model Files

The following model files are already tracked in `core/unet/src/main/assets/`:

- `traced_model.pt` - PyTorch TorchScript model
- `tiny_unet_v3.tflite` - TensorFlow Lite model

Replacement models must match the existing single-channel 256x256 input and six-class, channel-first output layout: mitochondria, PSD, vesicles, axon, boundaries, mitochondrial boundaries. Merely providing six output classes is not sufficient for compatibility.

## 📱 Usage

1. **Launch the app** and tap "Select Image"
2. **Choose a microscopy image** from your gallery
3. **Choose a backend** in the model menu (TFLite is selected by default), then tap "Predict"
4. **View results** - The segmented image will be displayed
5. **Adjust transparency** - Open settings to tweak visibility of each class
6. **Browse history** - Select a prediction from the current session
7. **View details** - Tap "More Info" for the selected history item to see individual class masks, image dimensions, execution time and memory usage

Results are saved under the app-specific external `Pictures/UnetClass/<timestamp>/` directory: `united_mask.png`, six `<class>_prediction.png` files and `metadata.json`.

## 🧪 Testing

```bash
# Run unit tests
./gradlew test

# Run lint checks
./gradlew lint

# Run static analysis (currently configured with ignoreFailures = true)
./gradlew detekt
```

Unit tests use JUnit, MockK and Robolectric. The [Android CI workflow](.github/workflows/test.yml) runs `./gradlew test` with JDK 17 and uploads test reports. Instrumentation dependencies are configured, but there are currently no checked-in `src/androidTest` tests. On Windows, replace `./gradlew` with `.\gradlew.bat`.

## 🔮 Future Enhancements

- [ ] Additional export formats (TIFF, NIfTI); PNG masks are already saved
- [ ] Cloud model synchronization
- [ ] Custom model import
- [ ] Batch processing mode
- [ ] 3D volume visualization
- [ ] Quantitative analysis tools (area, count measurements)

## 📄 License

No license file is currently included in the repository.

## 👥 Contributing

Contributions are welcome! Please feel free to submit a Pull Request.

## 📞 Contact

For questions or support, please open an issue in the repository.

---

**Built with ❤️ for scientific community using Kotlin, PyTorch Mobile, and TensorFlow Lite**
