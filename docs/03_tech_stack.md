# Технологический стек и модули

Обновлено: 2 декабря 2026 года (после миграции пользовательских экранов на Jetpack Compose).

## Источники конфигурации

Версии взяты из `gradle/libs.versions.toml`, включённые модули — из `settings.gradle.kts`, Android-параметры приложения — из `app/build.gradle.kts`.

| Технология | Конфигурация |
|---|---|
| Kotlin | 2.1.0 |
| Android Gradle Plugin | 8.13.0 |
| Java / JVM target приложения | 17 |
| Android SDK приложения | compileSdk 36, minSdk 24, targetSdk 34 |
| Coroutines | 1.8.1, CoroutineScope, StateFlow, Mutex |
| DI | Dagger Hilt 2.57.2, KSP 2.1.0-1.0.29 |
| PyTorch Android | 2.1.0, файл `traced_model.pt` |
| LiteRT | 2.1.3, CompiledModel, файл `tiny_unet_v3.tflite` |
| UI | Jetpack Compose (BOM 2025.01.00, Material 3), ViewModel, Compose compiler plugin; Glide и PhotoView объявлены в каталоге версий, но в рабочем коде не используются |
| Проверки | JUnit 4, MockK, Robolectric, Android instrumentation |

Наличие библиотеки в каталоге версий не означает её участие в рабочем пути. Например, выполнение сегментации сейчас организовано Android Service, а не WorkManager.

## Модули и ответственность

| Модуль | Ответственность |
|---|---|
| `:app` | Выбор источника/backend, запуск команды, превью, история, навигация |
| `:core:segmentation` | Kotlin/JVM-контракты, состояния задачи, TilePlanner, RunSegmentationTask |
| `:services:segmentation` | Foreground Service, controller, launcher, уведомления, AndroidMemoryProbe, TileModelFactory и веса моделей |
| `:core:datastore` | Источники изображения, файловое состояние задания, маски, PNG-кодирование, история |
| `:core:model` | Общие модели UI/истории, названия классов, прозрачность; также старые ImageData/Tile |
| `:core:domain` | Общие domain-контракты, в частности навигация |
| `:core:ui` | Тема и палитра UnetColors, типографика Inter, отступы UnetSpacing, общие компоненты UnetButton, UnetTextButton, UnetSurfaceCard |
| `:features:inference_details` | Просмотр результатов |
| `:features:transparency_settings` | Пересборка отображения с выбранной прозрачностью |

`settings.gradle.kts` также включает `:core`. Старого модуля `:core:unet` в списке больше нет. Его классы и тесты перенесены в `services/segmentation/.../internal/unet`, но большая часть прежней цепочки не участвует в текущем запуске.

## Архитектурные связи

`RunSegmentationTask` зависит от интерфейсов источника, сессии модели, хранилища, часов и измерителя памяти. В `services/.../di/SegmentationModule.kt` Hilt связывает их с Android-реализациями. Файлы и JSON заменяют базу данных для состояния одного задания; история строится по опубликованным каталогам.

`TileModelFactory` не создаёт старые `PyTorchModel`/`TFLiteModel`: внутри фабрики находятся самостоятельные реализации инференса одного тайла. Подробности — в документах 04–06.
