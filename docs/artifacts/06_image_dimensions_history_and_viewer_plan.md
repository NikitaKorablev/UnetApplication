# Размеры изображений, кнопка «Очистить» и внешний просмотр

**Статус:** план изменений по результатам исследования, 9 декабря 2026 года. Реализация и результаты проверок — в [подробном плане](../plans/01_image_dimensions_history_and_viewer.md#результат-реализации).  
**База анализа:** `main`, коммит `66e7b29` (версия 1.2.0).

## 1. Почему 768 × 576 превращается в 1536 × 1152

**Подтверждённая ошибка интерфейса:** главный экран показывает размеры уменьшенного предпросмотра, а экран результата показывает размеры из `metadata.json`. Это объясняет ровно такое расхождение, если выбранный файл на самом деле имеет размер **1536 × 1152**. На скриншоте видна подпись результата, но без файла из конкретного запуска и его масок фактическое увеличение не подтверждено.

| Этап | Что делает текущий код |
|---|---|
| Выбор и предпросмотр | [`MainActivity`](../../app/src/main/kotlin/ru/unet_app/unetclass/presentation/MainActivity.kt#L36) получает URI через `OpenDocument`. [`MainViewModel.decodePreview`](../../app/src/main/kotlin/ru/unet_app/unetclass/presentation/viewmodel/MainViewModel.kt#L190) читает размеры файла, затем подбирает `inSampleSize`, пока длинная сторона превью не станет ≤ 1024 px. Для 1536 × 1152 это `inSampleSize = 2`, то есть `Bitmap` 768 × 576. [`ReadyFileRow`](../../app/src/main/kotlin/ru/unet_app/unetclass/presentation/HomeScreen.kt#L413) печатает именно `bitmap.width` и `bitmap.height`. |
| Инференс | [`MainViewModel.runSegmentation`](../../app/src/main/kotlin/ru/unet_app/unetclass/presentation/viewmodel/MainViewModel.kt#L104) передаёт исходный URI. [`RegionImageSourceFactory`](../../core/datastore/src/main/kotlin/ru/unet_app/datastore/segmentation/RegionImageSourceFactory.kt#L34) копирует его байты и берёт габариты `BitmapRegionDecoder`; EXIF-ориентации 5–8 меняют оси местами. [`RunSegmentationTask`](../../core/segmentation/src/main/kotlin/ru/unet_app/segmentation/domain/RunSegmentationTask.kt#L37) использует одни размеры источника для тайлов, хранилища и метаданных. Тайлы 256 × 256 не задают габариты результата. |
| Запись и отображение | [`FileSegmentationResultStore`](../../core/datastore/src/main/kotlin/ru/unet_app/datastore/segmentation/FileSegmentationResultStore.kt#L113) передаёт эти размеры всем семи PNG и пишет их в JSON. [`GrayscalePngWriter`](../../core/datastore/src/main/kotlin/ru/unet_app/datastore/segmentation/GrayscalePngWriter.kt#L56) записывает ширину и высоту непосредственно в `IHDR`. [`ResultScreen`](../../features/inference_details/src/main/kotlin/ru/unet_app/inference_details/presentation/detail/ResultScreen.kt#L96) показывает значения из JSON; одна эта подпись не доказывает размеры PNG. |

### Диагностика конкретного случая

Сравнить для одного задания: размеры байтов **того URI, который вернул Android**, и ориентацию EXIF → `width`/`height` в `metadata.json` → размеры `united_mask.png` и шести масок классов. Сверить, что открыт результат именно этого запуска. Размеры можно читать из заголовков, без загрузки полных Bitmap.

- Если источник и все артефакты имеют 1536 × 1152, а 768 × 576 видны только на главном экране, причина — подпись предпросмотра.
- Если сам источник имеет 768 × 576, а PNG — 1536 × 1152, проследить размеры на границах `RegionImageSourceFactory` → `RunSegmentationTask` → `FileSegmentationResultStore` и локализовать первое расхождение до изменения алгоритма.
- Если PNG имеют 768 × 576, а JSON или экран показывает 1536 × 1152, проверить метаданные и привязку к записи истории. [`PredictionHistoryRepositoryImpl`](../../core/datastore/src/main/kotlin/ru/unet_app/datastore/data/repository/PredictionHistoryRepositoryImpl.kt#L48) проверяет согласованность размеров между PNG, но не сверяет их с JSON.

### Что изменить

Хранить в состоянии выбранного снимка отдельно `previewBitmap` и размеры исходника в системе координат сегментации: для JPEG учитывать перестановку осей по EXIF. Переиспользовать один расчёт ориентированных габаритов для подписи и источника тайлов. На карточке показывать размеры файла по заголовку с учётом ориентации; при загрузке результата из истории брать размеры результата, используя существующий путь чтения метаданных с резервным чтением заголовка PNG. При быстрой смене снимков или переходе между снимком и историей публиковать имя, размер и превью согласованно, без данных предыдущего выбора.

Оставить предпросмотр уменьшенным и подавать оригинальный URI в сегментацию. Не добавлять ресайз масок ради совпадения со старой подписью. Схема `metadata.json`, правила сшивки и исторические файлы не требуют миграции для исправления подписи.

## 2. Компактное действие «Очистить»

На скриншоте слово переносится как «Очист / ить». В [`HomeScreen`](../../app/src/main/kotlin/ru/unet_app/unetclass/presentation/HomeScreen.kt#L222) заголовок и счётчик находятся во вложенном `Row` без `weight` и занимают место раньше кнопки. [`UnetTextButton`](../../core/ui/src/main/kotlin/ru/unet_app/core/ui/Components.kt#L73) использует Material 3 `TextButton` со стандартными отступами и типографикой.

- Сделать действие компактным по виду: однострочная подпись «Очистить», компактная типографика и горизонтальные отступы, цвет `UnetColors.destructive`. Область нажатия — не менее 48 × 48 dp, с семантикой кнопки.
- Изменить только шапку истории: выделить ширину незаворачиваемому действию, оставшееся место отдать взвешенному блоку заголовка. При нехватке места сначала переносить счётчик под заголовок; при узком экране или крупном системном шрифте разрешить отдельную строку для действия. На обычной ширине сохранить расположение справа. Не менять размеры общего компонента: он используется и для «‹ UNETCLASS / LAB» на экране результата.
- Сохранить текущие условия появления и обработчик: при пустой истории кнопки нет; на непустой [`MainActivity`](../../app/src/main/kotlin/ru/unet_app/unetclass/presentation/MainActivity.kt#L84) показывает «Пока не реализовано». Реальная очистка, подтверждение и удаление файлов — отдельная задача.

## 3. Открытие маски через выбранное приложение Android

Сейчас карточка в истории ведёт на «Результат анализа». Нажатие по маске в [`TransparencyInlineControls`](../../features/transparency_settings/src/main/kotlin/ru/unet_app/transparency_settings/presentation/TransparencyScreen.kt#L287) передаёт путь к `united_mask.png` в [`AppNavHost`](../../app/src/main/kotlin/ru/unet_app/unetclass/presentation/AppNavHost.kt#L45), который открывает [`FullscreenScreen`](../../features/inference_details/src/main/kotlin/ru/unet_app/inference_details/presentation/fullscreen/FullscreenScreen.kt). Превью на экране пересчитывается при движении ползунков; fullscreen уже открывает сохранённую маску, а не временный композит.

**Предлагаемое поведение:** заменить только полноэкранный просмотр. По нажатию на маску открывать сохранённый PNG во внешнем приложении; явно обозначить это действие, например меткой «Открыть сохранённую маску» для TalkBack. История по-прежнему открывает экран анализа, где остаются превью и ползунки. Системное «Назад» из просмотрщика возвращает на тот же результат.

### Реализация

1. Передать событие из `TransparencyInlineControls` через `AppNavHost` в Android-слой `:app` и вызвать из `MainActivity` неявный `Intent.ACTION_VIEW` с `setDataAndType(uri, "image/png")` и `FLAG_GRANT_READ_URI_PERMISSION`. Не указывать пакет и не оборачивать в `Intent.createChooser`: Android откроет назначенный обработчик, а при нескольких подходящих приложениях без назначения покажет свой выбор. Выбор зависит от фактических обработчиков `content://` и `image/png` на устройстве.
2. Настроить в [`AndroidManifest.xml`](../../app/src/main/AndroidManifest.xml) `FileProvider` с authority `${applicationId}.fileprovider`, `exported="false"` и `grantUriPermissions="true"`. Для новых результатов использовать узкий `<external-files-path path="Pictures/UnetClass/">`. Выдавать временное право чтения только на URI `united_mask.png` для открытого опубликованного результата. Проверять канонический путь и наличие читаемого файла; не выдавать URI для временных результатов (`.pending-*`, `.timing-incomplete`) и не передавать `file://`.
3. История читает и доступные старые результаты из публичного `Pictures/UnetClass`. Для них копировать байты выбранного PNG потоком в отдельный подкаталог `cacheDir`, доступный через узкий `<cache-path>`. Использовать уникальные пути, не удалять копию при `onStop` или сразу после запуска просмотрщика, очищать просроченные копии при последующей уборке. Если старый файл недоступен из-за ограничений Android, показать ошибку; новые разрешения на общее хранилище не нужны.
4. Запускать `startActivity` напрямую. При `ActivityNotFoundException` показать «Нет приложения для просмотра изображений»; при недоступном файле, ошибке копирования или выдачи URI — сообщить, что маску не удалось открыть. Предварительный `resolveActivity` и `<queries>` не нужны. При любой ошибке пользователь остаётся на экране результата.
5. Удалить маршрут `fullscreen` и сам экран после сверки ссылок. Если в сохранённом стеке оказался старый маршрут `fullscreen`, восстанавливать предыдущий результат вместо пустого экрана или автоматического запуска внешнего приложения. Убрать привязанную к fullscreen ветку [`SystemBarsAppearance`](../../app/src/main/kotlin/ru/unet_app/unetclass/presentation/SystemBars.kt), сохранив текущее оформление основного экрана и результата. Отдельный [`TransparencyScreen`](../../features/transparency_settings/src/main/kotlin/ru/unet_app/transparency_settings/presentation/TransparencyScreen.kt#L106) тоже объявляет `onOpenFullscreen`, но вызовов этого экрана в рабочей навигации сейчас нет; подключать его в рамках задачи не требуется.

## Порядок реализации и проверки

1. **Разблокировать Android-тесты.** В [`SegmentationAndroidIntegrationTest`](../../app/src/androidTest/kotlin/ru/unet_app/unetclass/SegmentationAndroidIntegrationTest.kt#L146) заменить проверки удалённых View ID на проверки текущего Compose UI. В [`ResultScreenTest`](../../features/inference_details/src/androidTest/kotlin/ru/unet_app/inference_details/presentation/detail/ResultScreenTest.kt#L17) перейти на `transparencyContent` и актуальные подписи.
2. **Добавить регрессию размеров.** Использовать реальный `RegionImageSourceFactory`, `RunSegmentationTask` и `FileSegmentationResultStore` с детерминированной подменой сеанса модели. Проверить опубликованный результат: `metadata.json` после финализации и размеры **каждого из семи PNG** через `inJustDecodeBounds`, независимо от JSON. Вход 768 × 576 сгенерировать как отдельный PNG и проверить его заголовок. Для второй проверки использовать существующий [`quadrants.png`](../../app/src/androidTest/assets/segmentation/inputs/quadrants.png) с подтверждённым `IHDR` 1536 × 1152. Отдельная проверка главного экрана должна воспроизвести старую ошибку: превью 768 × 576, подпись при этом должна быть 1536 × 1152. Реальный LiteRT и PyTorch проверить на подходящем устройстве; подмена модели покрывает геометрию, но не запуск нативных моделей.
3. **Внести правки шапки и внешнего просмотра.** Проверить контракт intent и доступ к PNG из другого пакета отдельно от системного выбора приложения. Проверять предыдущий экран, состояние ползунков и системные бары после возврата.

| Критерий приёмки | Как проверить |
|---|---|
| **AC-001.** Реальный PNG 768 × 576 даёт 768 × 576 на главном экране, в семи сохранённых PNG, в JSON и на экране результата. | Интеграционный тест источника → публикация, Compose-проверка подписей и сквозной прогон с LiteRT/PyTorch. |
| **AC-002.** PNG 1536 × 1152 даёт превью 768 × 576, но подписи и артефакты показывают 1536 × 1152. Для JPEG 768 × 576 с EXIF 6 ожидаются ориентированные 576 × 768. | Тест подписи независимо от размеров `Bitmap`; проверка семи PNG и JSON для большого PNG и ориентированного JPEG. |
| **AC-003.** «Очистить» занимает одну строку, не обрезается и остаётся доступной на узком экране и с увеличенным шрифтом. Пустая история не показывает действие, нажатие в непустой не меняет список. | Проверить на 320 и 360 dp при системном масштабе шрифта 1,0× и 2,0×; проверить зону нажатия и имя кнопки в TalkBack. |
| **AC-004.** При назначенном обработчике маска открывается прямо в нём; с несколькими обработчиками без назначения работает системный выбор. «Назад» возвращает на результат. | Проверка на API 24–29 и 30+, с одним обработчиком и с несколькими; после смены назначения открывается новый обработчик. |
| **AC-005.** Открывается сохранённый PNG нового и доступного старого результата. Получатель может читать этот файл, но не получает права записи или доступа к соседним файлам. Отсутствие просмотрщика, файла или доступа не приводит к вылету. | Проверка `ACTION_VIEW`/MIME/grant, чтение из тестового приложения-получателя, проверка недоступных файлов и устройства/эмулятора без обработчика. |

### Команды и текущая база

На Windows после исправления тестов:

```powershell
.\gradlew.bat :core:segmentation:test :core:datastore:testDebugUnitTest :app:assembleDebug
.\gradlew.bat :app:connectedDebugAndroidTest :features:inference_details:connectedDebugAndroidTest
```

На текущем коде повторно выполнены `:core:segmentation:test` и `:core:datastore:testDebugUnitTest`: **5 и 31 тест прошли** соответственно. `:app:compileDebugAndroidTestKotlin` и `:features:inference_details:compileDebugAndroidTestKotlin` не проходят из-за старых View ID и устаревших аргументов `ResultScreen`. Сквозной прогон пользовательского снимка и проверка просмотрщика на устройстве остаются частью приёмки.

## Справка Android

- [Чтение размеров и создание уменьшенного Bitmap](https://developer.android.com/topic/performance/graphics/load-bitmap).
- [Неявные intent, `setDataAndType` и системный выбор обработчика](https://developer.android.com/guide/components/intents-filters).
- [Открытие файла и ограничения видимости пакетов](https://developer.android.com/training/package-visibility/use-cases#open-file).
- [Настройка FileProvider](https://developer.android.com/training/secure-file-sharing/setup-sharing) и [ограничение путей и прав](https://developer.android.com/privacy-and-security/risks/file-providers).
- [Доступность Compose: размер области нажатия и подписи действий](https://developer.android.com/develop/ui/compose/accessibility/api-defaults).
