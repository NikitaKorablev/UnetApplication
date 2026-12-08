# Текущая реализация сегментации

## Запуск и владельцы выполнения

`MainViewModel → AndroidSegmentationLauncher → SegmentationService → SegmentationExecutionController → RunSegmentationTask`.

ViewModel отправляет URI и выбранный Backend и наблюдает StateFlow задания. FileTaskRepository сохраняет единственную задачу в `filesDir/segmentation-task.json` через AtomicFile и Mutex. Активные статусы: STARTING, RUNNING, STOPPING. Новое задание не резервируется, пока предыдущее активно.

SegmentationService включает foreground-уведомление, поддерживает partial WakeLock и использует START_NOT_STICKY. Модельные вызовы выполняются на executor с одним потоком `segmentation-model`. IO-адаптеры временно переключаются на Dispatchers.IO. Проверки `owner` в фабрике удалены, но выделенный поток сервиса сохранён.

Контроллер владеет Job, ограничивает запись прогресса примерно одним обновлением в секунду с исключениями для смены этапа/завершения. Окончательная публикация согласована с отменой через repository.publish.

## Блок-схема полного процесса

```mermaid
flowchart TD
    A["MainViewModel: URI и Backend"] --> B["AndroidSegmentationLauncher: резервирование задания"]
    B --> C{"Есть активное задание?"}
    C -->|Да| D["Busy: новое задание не запускается"]
    C -->|Нет| E["Запустить SegmentationService"]
    E --> F["Foreground-уведомление и WakeLock"]
    F --> G["Controller: Job на потоке segmentation-model"]
    G --> H["RunSegmentationTask: источник, модель, тайлы, RAW, PNG"]
    H --> I{"Работа завершилась без ошибки и отмены?"}
    I -->|Да| J{"repository.publish: статус ещё RUNNING?"}
    J -->|Да| K["Переименовать pending; убрать временные данные; сохранить SUCCEEDED"]
    J -->|Нет| L["Результат не публиковать; CANCELLED"]
    I -->|Отмена| L
    I -->|Ошибка| M["FAILED и сообщение об ошибке"]
    K --> N["finally: очистка и завершение задания"]
    L --> N
    M --> N
    N --> O["Снять WakeLock; завершить сервис; обновить UI через StateFlow"]
```

Схема показывает штатный запуск; ошибка запуска сервиса также переводит задание в FAILED. При завершении процесса обычный finally не гарантирован: следующий initialize помечает сохранённое активное задание как INTERRUPTED.

## Блок-схема обработки и сшивки тайлов

```mermaid
flowchart TD
    A["RegionImageSourceFactory: копия файла, PNG/JPEG, EXIF, размеры"] --> B["TileModelFactory.open: создать сессию выбранной модели"]
    B --> C["Прогрев нулевым тайлом"]
    C --> D["TilePlanner: координаты 256×256 с шагом 192"]
    D --> E["results.prepare: dimensions.json и шесть RAW-файлов"]
    E --> F["Следующий тайл: проверить отмену"]
    F --> G["source.read: декодировать регион, учесть EXIF, grayscale / 255"]
    G --> H["session.predict: выход шести классов"]
    H --> I["writeRegion планировщика: центр 192×192"]
    I --> J["Порог > 0.5: шесть ByteArray с 0/255"]
    J --> K["results.writeRegion: сшивка по координатам на диске"]
    K --> L["Обновить прогресс, время, память и ETA"]
    L --> M{"Остались тайлы?"}
    M -->|Да| F
    M -->|Нет| N["assemble: читать RAW построчно"]
    N --> O["Шесть PNG и united_mask через LIGHTEN; metadata.json в pending"]
    O --> P["use: закрыть модель и источник; сообщить SAVING"]
    P --> Q["Вернуться в controller для публикации"]
```

Сшивка происходит в writeRegion, а assemble кодирует уже сшитые маски. Внешняя рамка и перезапись перекрытий сохранены. Проверки отмены есть и между отдельными операциями, и в IO-циклах; нативный predict ими не прерывается.

## Блок-схема выбора модельной сессии

```mermaid
flowchart TD
    A["TileModelFactory.open"] --> B{"Backend"}
    B -->|PYTORCH| C["SHA-256 traced_model.pt; Module.load на CPU"]
    C --> D["Сессия: Tensor, forward, FloatArray; close вызывает destroy"]
    B -->|LITERT| E["SHA-256 tiny_unet_v3.tflite"]
    E --> F["liteRtSession: CompiledModel и буферы для GPU"]
    F --> G{"Инициализация GPU успешна?"}
    G -->|Да| H["Вернуть GPU-сессию"]
    G -->|Нет| I["liteRtSession: CompiledModel и буферы для CPU"]
    I --> J{"Инициализация CPU успешна?"}
    J -->|Да| K["Вернуть CPU-сессию"]
    J -->|Нет| L["Передать исключение вызывающему коду"]
    H --> M["predict: writeFloat, run, readFloat; close: буферы и модель"]
    K --> M
```

Фабрика самостоятельно реализует эти сессии. Старые классы PyTorchModel и TFLiteModel не являются узлами текущего процесса.

## Источник и предобработка

`core/datastore/.../segmentation/RegionImageSourceFactory.kt` копирует исходник из URI в `filesDir/segmentation/tasks/<id>/source`. Проверяет PNG/JPEG, создаёт BitmapRegionDecoder, учитывает повороты/отражения EXIF. Dimensions требует обе оси не меньше 256.

На каждый запрос декодируется регион, преобразуется в ориентированный Bitmap 256×256 и в FloatArray: `floor(0.299R + 0.587G + 0.114B) / 255`. Временные Bitmap освобождаются в finally. Превью ViewModel декодируется отдельно с уменьшением; оно не является входом модели.

## Сессии нейросетей

`services/.../internal/unet/data/unetmodels/TileModelFactory.kt` связан через Hilt с SegmentationModelFactory. Он создаёт собственные анонимные SegmentationModelSession; старые PyTorchModel и TFLiteModel не вызываются.

- PyTorch загружает `traced_model.pt`, создаёт Tensor `[1,1,256,256]`, вызывает forward и возвращает FloatArray.
- LiteRT загружает `tiny_unet_v3.tflite`; liteRt выбирает GPU с fallback CPU, liteRtSession создаёт модель и TensorBuffer. Входные/выходные буферы переиспользуются и явно закрываются вместе с моделью.
- Ожидаемый выход: channel-first, `6 × 256 × 256` элементов. Контракт требует потребить выход до следующего predict.
- Fingerprint — SHA-256 байтов asset, вычисляемый при открытии сессии блоками 8192 байта. Записывается в метаданные как modelSha256; ожидаемого хеша для проверки целостности нет. Ускоритель сохраняется отдельно.

## Проход по тайлам

`core/segmentation/.../RunSegmentationTask.kt` открывает источник/модель через use, прогревает модель нулевым тайлом и подготавливает список координат TilePlanner. Это список позиций, а не Bitmap всех тайлов.

Этапы: PREPARING, MODEL_LOADING, SEGMENTING, ASSEMBLING, SAVING. На каждый тайл читается вход, выполняется predict, выбирается центральная область, применяется порог `> 0.5`, и шесть ByteArray записываются в хранилище. Строгое сравнение означает, что ровно 0.5 становится нулём. Пересечения классов допускаются.

ETA появляется после трёх тайлов: сглаженное время `0.8 × прежняя оценка + 0.2 × новый замер`, умноженное на число оставшихся тайлов. Сборка PNG в ETA не включена.

## Файлы и сшивка

`FileSegmentationResultStore.prepare` создаёт dimensions.json и шесть `<class>.raw`, каждый размером `W × H` байт. RAW здесь — собственное временное представление без заголовка/сжатия: один байт на пиксель, строки подряд, 0/255. Это не формат RAW-фотографий.

`writeRegion` выполняет сшивку непосредственно в файле: для строки региона смещение равно `(globalY × W + globalX)`. При пересечении областей поздняя запись заменяет предыдущую. Координаты и внешняя рамка описаны в документе 06.

`assemble` читает готовые RAW построчно. GrayscalePngWriter создаёт шесть `<class>_prediction.png` и united_mask.png; объединение выполняется через LIGHTEN с TransparencyState на Bitmap высотой одну строку. Полноразмерные маски не загружаются в RAM на этом этапе.

PNG и metadata.json сначала находятся в `getExternalFilesDir(Pictures)/UnetClass/.pending-<id>`. `publish` переименовывает каталог в `<id>`. История игнорирует скрытые каталоги и читает опубликованные результаты, а также доступный старый публичный Pictures/UnetClass. Старый каталог может быть недоступен из-за разрешений.

Переименование скрывает неполный комплект от обычной истории, но переименование и сохранение состояния задания не являются одной crash-atomic транзакцией. NonCancellable защищает от coroutine-отмены, а не от завершения процесса между операциями.

## Отмена и восстановление

ensureActive проверяется между тяжёлыми шагами и внутри IO-циклов. Уже выполняющийся синхронный нативный predict не прерывается автоматически; модель закрывается после возврата из него. Ошибки становятся FAILED, отмена — CANCELLED; finally выполняет очистку с NonCancellable.

После перезапуска FileTaskRepository переводит сохранённое активное задание в INTERRUPTED. Наличие копии source/RAW не является checkpoint: продолжения нет. При аварийном завершении finally не гарантирован, поэтому временные каталоги могут остаться. onTimeout отменяет Job и останавливает сервис, не ожидая нативного вызова; риск описан в docs/issues.md.

## Метрики и ограничения

- inferenceMs — сумма времени реальных predict; прогрев исключён.
- totalTimeMs — время до сборки плюс время сборки; финальная публикация/очистка не включены.
- memoryUsageBytes — максимум выборок Java heap во время прохода, не native/GPU память и не полный пик всех этапов. MemoryProbe измеряет состояние, но RunSegmentationTask не использует его как адаптивный лимит.
- Дисковый расход включает копию исходника, шесть RAW и семь PNG одновременно. Проверки свободного места являются предварительной оценкой, не гарантией успешной дальнейшей записи.
- Экран деталей/прозрачности может создавать полноразмерные Bitmap; экономия памяти сервиса не устраняет этот риск.
