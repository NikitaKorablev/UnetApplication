# Исходная реализация сегментации

## Основание анализа

Прежние `SegmentationUseCase` и `MainViewModel` прочитаны из Git HEAD `e529c42` через `git show`. Перенесённые реализации моделей и классов масок находятся в `services/segmentation/src/main/kotlin/ru/unet_app/segmentation/service/internal/unet/`. Это описание конкретного исходного пути, а не утверждение о любой исторической версии проекта.

## Цепочка выполнения

`MainViewModel → SegmentationUseCase → SplitImageIntoTilesUseCase → UnetModel.predict(ImageData) → LabeledData → BaseLabel.getMask / LabeledData.unitedMask → SaveImageStitcherUseCase`.

Прежняя ViewModel запускала обработку в `viewModelScope` на `Dispatchers.Default`. `SegmentationUseCase` выбирал `Provider<UnetModel>` и удерживал текущую модель между вызовами; при смене backend закрывал предыдущую. В отличие от нового сервиса, владельцем Job был слой экрана.

## Блок-схема полного процесса

```mermaid
flowchart TD
    A["Полный исходный Bitmap"] --> B["MainViewModel.toGrayscale: полный серый Bitmap"]
    B --> C["viewModelScope / Dispatchers.Default: SegmentationUseCase"]
    C --> D{"Нужно создать или сменить модель?"}
    D -->|Да| E["Закрыть предыдущую, если есть; создать модель через Provider"]
    D -->|Нет| F["Использовать сохранённую модель"]
    E --> G["SplitImageIntoTilesUseCase: список Bitmap-тайлов"]
    F --> G
    G --> H["UnetModel.predict: инференс и сшивка в RAM"]
    H --> I{"Успешный ResultState?"}
    I -->|Нет| J["Сообщить ошибку; восстановить кнопки"]
    I -->|Да| K["LabeledData: шесть объектов категорий"]
    K --> L["unitedMask: getMask с порогом > 0.5, наложение LIGHTEN"]
    L --> M["Повторный getMask для отдельных классов"]
    M --> N["SaveImageStitcherUseCase: PNG и метаданные"]
    N --> O["История и отображение результата"]
```

Сессия модели после успешного запуска остаётся в SegmentationUseCase для повторного использования. Схема показывает штатный путь и ошибку predict; исключения сохранения обрабатываются внешним обработчиком ViewModel.

## Блок-схема инференса и сшивки

```mermaid
flowchart TD
    A["ImageData: список тайлов и размеры"] --> B{"Backend"}
    B -->|PyTorch| C["Подготовить все входные Tensor: R / 255"]
    C --> D["Последовательный forward; накопить выходные Tensor"]
    D --> E["Создать шесть полных Float-масок"]
    E --> F["Следующий выходной Tensor и координаты тайла"]
    B -->|LiteRT| G["Создать шесть полных Float-масок"]
    G --> H["Следующий Bitmap-тайл: R / 255 и model.run"]
    F --> I["stitchTile: центр 192×192, отступ 32"]
    H --> I
    I --> J["Записать Float по глобальным координатам в RAM"]
    J --> K{"Остались тайлы?"}
    K -->|Да, PyTorch| F
    K -->|Да, LiteRT| H
    K -->|Нет| L["LabelFactory: шесть категорий; вернуть LabeledData"]
```

Поздняя запись перезаписывает перекрытие; усреднения нет. Внешняя рамка 32 пикселя остаётся нулевой. Порог применяется позднее, при создании Bitmap через getMask.

## Предобработка и тайлы

`MainViewModel.toGrayscale` создавал полноразмерный Bitmap. Серый вычислялся как `floor(0.299R + 0.587G + 0.114B)`. Обе модели затем читали красный канал уже серого изображения и делили его на 255.

Важно: если вызвать прежний класс модели напрямую с цветным Bitmap, он возьмёт только R-канал; эквивалентность предобработки предполагает прохождение через старую ViewModel. В `TFLiteModel` есть объявленный ImageProcessor и закомментированные варианты преобразования, но рабочий `tilePredict` использует `toGrayFloat`.

`SplitImageIntoTilesUseCase` создавал список Bitmap 256×256 с шагом 192. Последний тайл сдвигался к правой/нижней границе. Все тайлы хранились в списке. Изображение меньше 256 по одной из осей приводило к некорректным координатам вырезания; явного domain-ограничения, аналогичного нынешнему Dimensions, в этом планировщике нет.

## Различия backend

- PyTorch: `Module.load`, вход `[1,1,H,W]`; сначала список входных Tensor, затем список выходных Tensor. Название `predictBatch` не означает настоящий батч: код последовательно вызывает forward для каждого Tensor.
- LiteRT: CompiledModel, попытка GPU и fallback CPU при ошибке инициализации; предсказание по одному тайлу с немедленной сшивкой. В перенесённом старом `close` закрывается модель, но нет явного закрытия списков TensorBuffer; при частично неудачной инициализации также нет полной очистки уже созданных ресурсов.
- Ошибки возвращались через `ResultState`; этот контракт отличается от исключений нового пути.

## Сшивка и категории

`UnetModel.stitchTile` записывает центральную область `[32,224)` по каждой оси в `finalMaskArray[class][globalY][globalX]`. Комментарий про `[64:192]` устарел: фактический `Tile.SHIFT = 32`.

Хранятся шесть полноразмерных массивов Float. Значения не усредняются: последний записанный тайл побеждает в перекрытиях. Внешние 32 пикселя остаются нулевыми.

`LabelFactory` создаёт Axon, Boundaries, Mitochondria, MitochondriaBoundaries, PSD, Vesicles. Они наследуют BaseLabel и хранят данные категории. Это обычные классы, а не Kotlin `data class`. `LabeledData` объединяет их и проверяет размеры.

`BaseLabel.getMask` применяет строгий порог `> 0.5`, создаёт полноразмерный Bitmap и возвращает Tile. `LabeledData.unitedMask` накладывает Bitmap классов на чёрный фон через `PorterDuff.Mode.LIGHTEN` и TransparencyState. Классы независимы; argmax нет.

## Память и метрики

Только полезные Float-данные занимают примерно `6 × W × H × 4` байта. Дополнительно существуют исходник, серый Bitmap, список тайлов, объекты массивов, тензоры и итоговые Bitmap. Поэтому полный пик заметно больше этой оценки.

Старое время измерялось вокруг `model.predict(ImageData)`: включало подготовку внутри модели и сшивку, но исключало предварительную нарезку, загрузку модели и последующее сохранение. Память — положительная разность замеров Java heap и native heap до/после predict; это не пик и не общая память процесса.

## Код вне рабочего пути после миграции

Без найденных вызовов даже в тестах: PyTorchModel, TFLiteModel, TimeMeasurementService, ImageStitcherResult и `app/.../SaveImageStitcherUseCase`.

Только старая цепочка и/или её тесты: UnetModel, SplitImageIntoTilesUseCase, LabelFactory, LabeledData, SegmentationResult, BaseLabel и шесть классов категорий, `core/model/ImageData` и Tile. Отдельно `core/datastore/.../ImageSaver` используется тестами, но не рабочим кодом.

Это результат поиска ссылок по исходникам и DI, а не отчёт компиляторного анализа достижимости. Utils остаётся рабочим: TileModelFactory использует `assetFilePath`. ImageRepository/Impl остаются нужны экрану прозрачности. Существующие unit-тесты классов масок не доказывают использование этих классов при текущей сегментации.
