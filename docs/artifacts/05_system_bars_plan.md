# План: белый status bar с тёмными иконками (убрать фиолетовую «чёлку»)

Дата: 8 декабря 2026 года.
Статус: реализовано 8 декабря 2026 года (разделы 11–12); `assembleDebug` и `lintDebug` пройдены, поведение проверено на эмуляторе API 36.
Ветка-источник: `dev`. Целевая ветка работ: `fix/system-bars-light`, PR в `dev`.

## 1. Цель и критерии приёмки

Цель: верхняя системная полоса (status bar, зона «чёлки» с часами, Wi-Fi и батареей) должна быть белой, а весь её системный контент — часы, иконки, проценты — чёрным. Сейчас полоса фиолетовая, потому что окно Activity красится темой Material 3 по умолчанию, а не Compose-палитрой приложения.

Приёмка:

- На главном экране, экране результата и на экране прозрачности зона status bar — `#FFFFFF`, часы и иконки — тёмные (`isAppearanceLightStatusBars = true`).
- В тёмной системной теме поведение не меняется: полоса остаётся белой, иконки тёмными. Приложение остаётся светлым, как зафиксировано в `docs/07_compose_ui_migration_plan.md` (тёмная палитра не согласована).
- На fullscreen-просмотре изображения status bar не выглядит «белой нашлёпкой»: полоса сливается с чёрным фоном, иконки светлые; при выходе из fullscreen возвращается белая полоса с тёмными иконками.
- Контент не заезжает под вырез камеры и не получает двойных отступов; прокрутка до последнего элемента работает.
- Бизнес-логика, ViewModel, сервис сегментации, DataStore и формат результатов не меняются.

## 2. Результаты исследования (что именно даёт фиолетовый цвет)

Корень проблемы: системные бары окна не связаны с Compose-темой.

| Факт | Где | Следствие |
|---|---|---|
| Тема приложения — `Theme.Material3.DayNight.NoActionBar` без явных атрибутов системных баров | `app/src/main/res/values/themes.xml:3-8` | Цвет status bar берётся из наследования Material 3 (`colorPrimary`/`colorPrimaryDark`), т.е. фиолетовый `#6750A4` — ровно как на скриншоте |
| В `values-night/themes.xml` объявлена та же `Base.Theme.UnetClass` без атрибутов | `app/src/main/res/values-night/themes.xml:1-7` | В тёмной системной теме стиль перекрывает светлый вариант: фиолетовый фон + белые иконки |
| `Theme.UnetClass` наследует `Base.Theme.UnetClass`, других настроек окна нет | `app/src/main/res/values/themes.xml:8` | Нет `android:statusBarColor`, нет `android:windowLightStatusBar` |
| В коде нет `enableEdgeToEdge`, `WindowCompat.setDecorFitsSystemWindows`, `statusBarColor`, `windowLightStatusBar` | поиск по `*.kt`/`*.xml` | Окно живёт в обычном режиме «системные бары отступают контент», а цвет бара задаёт тема |
| Compose-тема задаёт только `lightColorScheme(...)` внутри `MaterialTheme` | `core/ui/src/main/kotlin/ru/unet_app/core/ui/UnetTheme.kt:115-136` | На window status bar не влияет вообще |
| Экраны уже рассчитаны на системные отступы: `systemBarsPadding()` | `HomeScreen.kt:90-101`, `ResultScreen.kt:76-87`, `TransparencyScreen.kt:139-146` | Можно безопасно включить edge-to-edge: контент уже умеет отступать от баров |
| Fullscreen-просмотр — чёрный `Box` на весь экран без паддингов | `features/inference_details/.../FullscreenScreen.kt:58-79` | При белом баре получится белая полоса над чёрным вьюером; нужен отдельный режим иконок |
| Навигация — самописный стек роутов в `AppNavHost` | `app/.../AppNavHost.kt:24-63` | Удобная точка, где переключать вид системных баров по роуту `fullscreen` |
| `androidx.activity:activity-compose` уже 1.10.0 | `gradle/libs.versions.toml:92` | `enableEdgeToEdge` / `SystemBarStyle` доступны без новых зависимостей |

Проверено по байткоду `androidx.activity:activity:1.10.0`: `SystemBarStyle.light(scrim, darkScrim)` на API 29+ выставляет `window.statusBarColor = scrim` и `isAppearanceLightStatusBars = true` (тёмные иконки). На API 23–28 используется тот же `lightScrim`; для navigation bar на API < 29 берётся `darkScrim`. Значит `SystemBarStyle.light(WHITE, WHITE)` даёт буквально белую полосу с чёрными часами.

## 3. Принятые решения

- **D1. Белый — `#FFFFFF` (токен `UnetColors.surface`).** Пользователь просил «просто белую», поэтому скрим status bar задаётся `UnetColors.surface.toArgb()`, а не серым фоном страницы. Альтернатива без шва: `UnetColors.background.toArgb()` (`#F4F6F5`) — тогда полоса сливается с фоном экрана; переключается одним аргументом, решение фиксируется на шаге проверки.
- **D2. Edge-to-edge как база.** `enableEdgeToEdge` вместо одного XML-атрибута: даёт управляемый цвет иконок на всех API, корректные insets и не разваливается при будущем подъёме `targetSdk` до 35+ (там `android:statusBarColor` игнорируется).
- **D3. Светлая тема принудительно.** Родитель темы — `Theme.Material3.Light.NoActionBar`, `values-night/themes.xml` удаляется: Compose-тема всегда светлая, тёмной палитры в дизайне нет (`docs/07`, раздел «Material 3, темы и системные области»). Иначе в тёмной системной теме снова появятся белые иконки на светлом фоне.
- **D4. Полоса не рисуется в Compose.** Никаких фальшивых status bar внутри экранов: системный бар принадлежит Android (`docs/07_compose_ui_migration_plan.md:184`).
- **D5. Fullscreen — прозрачный бар.** На роуте `fullscreen` status bar становится прозрачным, иконки — светлыми; контент чёрный, поэтому полоса сливается с вьюером. На остальных роутах — белый бар и тёмные иконки.

## 4. Сводка шагов

| # | Шаг | Основные файлы | Зависит от | Параллельно | Риск |
|---|---|---|---|---|---|
| 1 | Включить edge-to-edge, белый status bar, тёмные иконки, светлая тема | `MainActivity.kt`, `values/themes.xml`, `values-night/themes.xml`, `libs.versions.toml` | — | — | Средний: меняется режим системных баров для всех экранов |
| 2 | Проверить и выровнять insets экранов | `HomeScreen.kt`, `ResultScreen.kt`, `TransparencyScreen.kt` (ожидаемо без правок) | 1 | Да, с шагом 3 | Низкий |
| 3 | Согласовать вид баров на fullscreen | новый `app/.../presentation/SystemBars.kt`, `AppNavHost.kt` | 1 | Да, с шагом 2 | Низкий |
| 4 | Прогон на устройстве, скриншоты, документация | `docs/09_design_discrepancies.md`, `docs/01_index.md` | 1–3 | — | Низкий |

Модельные тиры: шаг 1 — strongest (системные API и цвета окна), шаги 2–3 — default, финальное ревью — strongest.

## 5. Шаги

### Шаг 1. Edge-to-edge + белый status bar + светлая тема

**Контекст.** Сейчас окно красит тема Material 3, а не приложение; Compose-палитра на системные бары не влияет. Все три экрана уже применяют `systemBarsPadding()`, поэтому переход на edge-to-edge не требует переверстки: контент будет отступать от баров через insets, а не через window fit.

**Задачи.**

1. В `app/src/main/kotlin/ru/unet_app/unetclass/presentation/MainActivity.kt` в `onCreate` после `super.onCreate(savedInstanceState)` и до `setContent` включить edge-to-edge:

```kotlin
import android.graphics.Color
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.graphics.toArgb
import ru.unet_app.core.ui.UnetColors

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
    setContent { /* без изменений */ }
    observeErrors()
}
```

2. В `app/src/main/res/values/themes.xml` зафиксировать светлую базу и «предстартовый» вид бара (до выполнения `onCreate`, включая splash на API 31+):

```xml
<style name="Base.Theme.UnetClass" parent="Theme.Material3.Light.NoActionBar">
    <item name="android:statusBarColor">@android:color/white</item>
    <item name="android:windowLightStatusBar">true</item>
</style>
```

3. Удалить `app/src/main/res/values-night/themes.xml` (в репозитории это единственный night-ресурс; Compose-тема всё равно светлая). Если удаление нежелательно, оставить файл, но с теми же двумя атрибутами и тем же родителем `Theme.Material3.Light.NoActionBar`.

4. Опционально: в `gradle/libs.versions.toml` поднять `activity = "1.8.0"` до `1.10.0`, чтобы версия `androidx.activity` совпадала с `activity-compose` (сейчас Gradle и так резолвит 1.10.0, но каталог вводит в заблуждение).

**Не делать.** Не вызывать отдельно `WindowCompat.setDecorFitsSystemWindows(window, false)` — это уже делает `enableEdgeToEdge`. Не выставлять `android:statusBarColor` фиолетовым/`?attr/colorPrimary`. Не менять `UnetTheme`-палитру.

**Проверки.**

```powershell
# Baseline ДО правок: зафиксировать текущий верхний отступ контента
adb exec-out screencap -p > "$env:TEMP\unet-home-before.png"
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:lintDebug
```

**Готово, когда.** Сборка и lint без новых ошибок; приложение стартует, верхняя полоса белая, часы и иконки тёмные; при системной тёмной теме (`adb shell cmd uimode night yes`) картина та же. Верхний отступ контента совпадает с baseline: макет не содержит системных баров (`docs/07:102`), поэтому положение заголовка `UNETCLASS / LAB` относительно верха экрана не должно «поехать» после включения edge-to-edge.

**Откат.** Убрать вызов `enableEdgeToEdge` и вернуть прежние `themes.xml` / `values-night/themes.xml` из git.

**Тир.** Strongest.

---

### Шаг 2. Проверить и выровнять insets экранов

**Контекст.** Шаг 1 меняет режим окна: теперь контент рисуется под системными барами, а отступы даёт Compose. На главном экране, результате и прозрачности уже стоит `systemBarsPadding()` на корневом `LazyColumn`; фон нанесён до паддинга, поэтому он закрашивает и зону бара. Ожидаемо правок нет — шаг нужен, чтобы поймать двойной отступ или заезд под вырез.

**Задачи.**

1. Сверить `Modifier` цепочки: `fillMaxSize().background(...).systemBarsPadding()` — порядок обязателен, иначе фон не закроет зону бара. Файлы: `HomeScreen.kt:90-101`, `ResultScreen.kt:76-87`, `TransparencyScreen.kt:139-146`.
2. Убедиться, что нигде не добавлены вторые `statusBarsPadding()`/`WindowInsets.statusBars` поверх `systemBarsPadding()`.
3. `TransparencyScreen` сейчас не подключён к `AppNavHost` (используется `TransparencyInlineControls`), но привести его к тому же правилу, чтобы будущее подключение не дало регресс.
4. Только если в ландшафте контент пересекается с боковым вырезом камеры — заменить `systemBarsPadding()` на `safeDrawingPadding()` в этих трёх экранах. Без подтверждённой проблемы не менять.

**Проверки.**

```powershell
.\gradlew.bat :app:assembleDebug
adb devices -l
.\gradlew.bat :app:installDebug
adb exec-out screencap -p > "$env:TEMP\unet-home-portrait.png"
```

Проверить на скриншоте: заголовок `UNETCLASS / LAB` начинается ниже часов с тем же визуальным отступом, что и до изменений; ничего не обрезано; список прокручивается до конца. Сравнить с `unet-home-before.png`: разница в положении первого элемента недопустима — в макете системных баров нет, дизайн задаёт отступ контента, а не вид бара (`docs/09`, DS-03).

**Готово, когда.** В портрете и ландшафте нет двойных отступов, перекрытия выреза и обрезанного контента; верхняя полоса белая на всех трёх экранах.

**Откат.** Вернуть порядок модификаторов/паддинги из git (правки шага не должны затрагивать бизнес-код).

**Тир.** Default.

---

### Шаг 3. Fullscreen: прозрачный бар и светлые иконки

**Контекст.** `FullscreenScreen` — чёрный `Box` на весь экран (`FullscreenScreen.kt:58-79`). Если оставить белый бар, над чёрным вьюером появится белая полоса. Нужно на время роута `fullscreen` сделать бар прозрачным и включить светлые иконки, а после выхода вернуть белый бар и тёмные иконки. Управление — в app shell, чтобы feature-модуль не знал про окно.

**Задачи.**

1. Создать `app/src/main/kotlin/ru/unet_app/unetclass/presentation/SystemBars.kt`:

```kotlin
package ru.unet_app.unetclass.presentation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import ru.unet_app.core.ui.UnetColors

@Composable
@Suppress("DEPRECATION") // window.statusBarColor учитывается при targetSdk < 35.
internal fun SystemBarsAppearance(lightContent: Boolean) {
    val view = LocalView.current
    val activity = view.context.findActivity() ?: return
    SideEffect {
        val window = activity.window
        val controller = WindowCompat.getInsetsController(window, view)
        window.statusBarColor =
            if (lightContent) Color.TRANSPARENT else UnetColors.surface.toArgb()
        controller.isAppearanceLightStatusBars = !lightContent
        controller.isAppearanceLightNavigationBars = !lightContent
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
```

2. В `app/src/main/kotlin/ru/unet_app/unetclass/presentation/AppNavHost.kt` после вычисления `route` и до `SaveableStateProvider` вызвать:

```kotlin
SystemBarsAppearance(lightContent = route.firstOrNull() == "fullscreen")
```

3. Убедиться, что при выходе из fullscreen (системный back и кнопка) `SideEffect` пересчитывается и возвращает белый бар. `BackHandler` в `AppNavHost` и `FullscreenScreen` уже есть — менять навигацию не нужно.

**Проверки.**

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:lintDebug
.\gradlew.bat :app:installDebug
```

На устройстве: открыть результат → «Увеличить» (или тап по превью) → бар чёрный, часы/иконки светлые → back → бар снова белый, иконки тёмные.

**Готово, когда.** На fullscreen нет белой полосы, иконки читаемы; после возврата состояние баров восстановлено; повторный вход/выход не «залипает».

**Откат.** Удалить `SystemBars.kt` и вызов в `AppNavHost`; поведение вернётся к шагу 1.

**Тир.** Default.

---

### Шаг 4. Проверка на устройстве и синхронизация документации

**Контекст.** В окружении доступен эмулятор `sdk_gphone64_x86_64` (API 36, 1280×2856, жестовая навигация, светлая системная тема). Изменения касаются window-level поведения, поэтому статической проверки кода недостаточно.

**Задачи проверки.**

1. Сборка, lint, тесты, detekt:

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:lintDebug
.\gradlew.bat test
.\gradlew.bat detekt
```

2. Светлая и тёмная системная тема (приложение должно оставаться светлым в обеих):

```powershell
adb shell cmd uimode night yes
adb shell am force-stop ru.unet_app.unetclass
adb shell monkey -p ru.unet_app.unetclass -c android.intent.category.LAUNCHER 1
adb exec-out screencap -p > "$env:TEMP\unet-home-dark-system.png"
adb shell cmd uimode night no
```

3. Точная проверка цвета полосы по пикселю:

```powershell
Add-Type -AssemblyName System.Drawing
$bmp = [System.Drawing.Bitmap]::FromFile("$env:TEMP\unet-home-dark-system.png")
$bmp.GetPixel(20, 60)   # ожидается #FFFFFFFF
$bmp.Dispose()
```

4. Fullscreen и возврат: бар прозрачный/чёрный со светлыми иконками, после back — `#FFFFFF` с тёмными.

5. Ландшафт:

```powershell
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1
adb exec-out screencap -p > "$env:TEMP\unet-home-landscape.png"
adb shell settings put system user_rotation 0
adb shell settings put system accelerometer_rotation 1
```

6. Документация:
   - `docs/09_design_discrepancies.md`: в таблицу раздела 4 добавить строку `DS-20` — «Системные бары»: было — фиолетовый status bar из темы Material 3 и белые иконки; стало — белый `#FFFFFF`, тёмные иконки, edge-to-edge; fullscreen — прозрачный бар со светлыми иконками. Обновить дату в шапке.
   - `docs/01_index.md`: добавить ссылку на этот план в «Ранее подготовленные материалы» и обновить строку «Обновлено».

**Готово, когда.** Все проверки пройдены, скриншоты приложены к PR, документы обновлены, в рабочем дереве нет посторонних изменений.

**Откат.** Документацию вернуть из git; код откатывается шагами 1–3.

**Тир.** Default (проверка), strongest (финальное ревью диффа).

## 6. Инварианты (проверять после каждого шага)

- `:app` и все feature-модули собираются; `lintDebug` не даёт новых ошибок.
- Не изменены ViewModel, Hilt-граф, сервис сегментации, DataStore, формат `metadata.json`.
- Compose-палитра (`UnetColors`, `UnetTheme`) не переписана под системные бары.
- Все цвета берутся из существующих токенов (`UnetColors.surface` = `#FFFFFF`); новые «магические» цвета не появляются.
- `systemBarsPadding()` не удалён и не задублирован ни на одном экране.
- Навигация `home → result → fullscreen → back` не меняет поведение, кроме вида баров.

## 7. Анти-паттерны и что не делать

| Анти-паттерн | Почему нельзя |
|---|---|
| Оставить только `android:statusBarColor` без правки темы | В тёмной системной теме `values-night` перекроет значения: фиолетовый фон, белые иконки |
| Использовать `SystemBarStyle.auto(...)` | В тёмной системной теме выставит светлые иконки на светлом фоне — часы пропадут |
| Включать edge-to-edge и одновременно красить бар в `?attr/colorPrimary` | Противоречие: фон контента и скрим бара разъедутся |
| Добавить `statusBarsPadding()` поверх `systemBarsPadding()` | Двойной верхний отступ, контент «уедет» от макета |
| Нарисовать статус-бар как Compose-элемент экрана | Нарушает `docs/07:184`; ломается на вырезах, сплит-скрине и при смене системной темы |
| Оставить белый бар на чёрном fullscreen | Белая полоса над вьюером выглядит как дефект; нужен режим из шага 3 |
| Удалить `values-night` и забыть про системные диалоги | Разрешение на уведомления и toast станут светлыми — это ожидаемо и совпадает с light-only дизайном, но нужно проверить на устройстве |

## 8. Ревью плана (adversarial pass)

Проверено против чек-листа «полнота, корректность зависимостей, анти-паттерны»:

1. **Неполнота «просто XML».** Правка одного `statusBarColor` не покрывает тёмную системную тему и fullscreen — добавлены шаги по теме и по роуту.
2. **Ошибка с иконками.** `windowLightStatusBar` в теме и `isAppearanceLightStatusBars` в рантайме должны совпадать; при рассинхроне получаются белые иконки на белом. В плане оба места заданы явно и одинаково.
3. **Двойные insets.** После edge-to-edge отступы начинают реально применяться; удалять `systemBarsPadding` нельзя. Шаг 2 фиксирует это как проверку, а не как «оптимизацию».
4. **Fullscreen.** Без отдельного режима чёрные иконки на чёрном фоне невидимы. Добавлен шаг 3 с восстановлением состояния при выходе.
5. **Будущий `targetSdk` 35+.** `window.statusBarColor` устарел и игнорируется при enforced edge-to-edge. Решение устойчиво: контент уже рисуется под баром; при подъёме `targetSdk` белая полоса заменится фоном экрана (`#F4F6F5`) — это известное изменение, его нужно учесть отдельной задачей, а не сейчас.
6. **Лишние изменения.** В плане нет правок `UnetTheme`, `ViewModel`, манифеста и навигации; всё ограничено окном, темой и одним shell-эффектом.
7. **Рабочее дерево.** На момент планирования `git status --short` показывает `M HomeScreen.kt`, но `git diff` пуст (нормализация LF/CRLF). Перед началом проверить `git diff --ignore-cr-at-eol` и не смешивать эти изменения с шагами плана.

Найденные пункты учтены в шагах 1–4; критических пробелов не осталось.

## 9. Риски и открытые вопросы

| Риск | Вероятность | Митигация |
|---|---|---|
| Белая полоса `#FFFFFF` даёт заметный шов с фоном страницы `#F4F6F5` | Средняя | Решение D1; при замечании заменить скрим на `UnetColors.background.toArgb()` — одна строка в `MainActivity` |
| Включение edge-to-edge сдвигает верхний отступ контента относительно макета | Средняя | Baseline-скриншот до правок и сравнение после; `screenTop = 16 dp` не менять. В макете нет системных баров (`docs/07:102`), поэтому дизайн задаёт только отступ контента; DS-03 уже частично расходится по этому параметру до нашей работы |
| Эмулятор API 36 не воспроизводит поведение API 24–28 | Средняя | Проверить хотя бы на одном устройстве/эмуляторе API 29–34, если доступен; код опирается на `SystemBarStyle`, покрывающий ветки API |
| Системная тёмная тема на устройстве пользователя | Средняя | D3: светлая тема + явные `SystemBarStyle.light`; проверка `cmd uimode night yes` |
| Вырез камеры в ландшафте | Низкая | Шаг 2, при подтверждении — `safeDrawingPadding()` |
| `lint` ругается на `window.statusBarColor` (deprecation) | Низкая | Локальный `@Suppress("DEPRECATION")` с комментарием про `targetSdk < 35` |

## 10. Чек-лист готовности (Definition of Done)

- [x] `enableEdgeToEdge` с белым status bar и тёмными иконками в `MainActivity`.
- [x] `Base.Theme.UnetClass` — `Theme.Material3.Light.NoActionBar` + `statusBarColor`/`windowLightStatusBar`.
- [x] `values-night/themes.xml` удалён или приведён к светлому виду.
- [x] Полоса `#FFFFFF` и тёмные часы/иконки на главном, результате и прозрачности (портрет, ландшафт, светлая и тёмная системная тема).
- [x] Fullscreen: прозрачный бар со светлыми иконками; выход восстанавливает белый бар.
- [x] `assembleDebug`, `lintDebug`, `test`, `detekt` — без новых ошибок.
- [ ] Скриншоты «до/после» приложены к PR.
- [x] Обновлены `docs/09_design_discrepancies.md` (DS-20) и `docs/01_index.md`.

## 11. Синхронизация макета `UnetAppDesign.fig` (выполнено)

Макет обновлён 8 декабря 2026 года через OpenPencil MCP; файл сохранён в `D:\Repos\UnetClassApplication\UnetApplication\UnetAppDesign.fig`.

Что добавлено на `Page 1`:

- **Компонент `Status bar / Light`** (390 × 47 px, позиция `x=0, y=1080`): фон `#FFFFFF` (`UnetColors.surface`), часы `9:41` и все иконки (сеть, Wi-Fi, батарея) — `#161D1B` (`UnetColors.textPrimary`). Шрифт — Inter 15 Bold.
- **Экземпляры компонента** на трёх экранах: «Новый анализ», «Снимок готов к анализу», «Результат анализа». Каждый экземпляр вынесен из auto-layout (`positioning: ABSOLUTE`) и стоит на `x=0, y=0`; поэтому контент экранов не сдвинулся — первый элемент по-прежнему начинается с `y=60`.
- **Карточка `Spec / Status bar`** (390 px, позиция `x=430, y=1080`): фиксирует палитру (`#FFFFFF` / `#161D1B`), запрет на `colorPrimary` и фиолетовый, высоту бара 47 px и правило «контент начинается ниже зоны бара (y = 60)».
- **Комментарий** на компоненте с тем же правилом: фиолетовый — артефакт Android-темы, а не дизайна; цвет зоны бара задаётся темой окна.

Соответствие плану: высота 47 px — размер системной зоны у макетного устройства; в Android фактическую высоту даёт inset, дизайн фиксирует только внешний вид и палитру. Это не отменяет шаги 1–3: код по-прежнему должен вызывать `enableEdgeToEdge` со скримом `UnetColors.surface` и тёмными иконками.

## 12. Реализация (выполнено 8 декабря 2026 года)

### Изменения кода

- `app/src/main/kotlin/ru/unet_app/unetclass/presentation/MainActivity.kt` — в `onCreate` добавлен `enableEdgeToEdge`:
  `statusBarStyle = SystemBarStyle.light(UnetColors.surface.toArgb(), UnetColors.surface.toArgb())`, `navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.BLACK)`.
- `app/src/main/res/values/themes.xml` — родитель `Theme.Material3.Light.NoActionBar`, `android:statusBarColor = @android:color/white`, `android:windowLightStatusBar = true` (предстартовый вид бара и splash).
- `app/src/main/res/values-night/themes.xml` — удалён: приложение light-only, тёмная тема не перекрывает бары.
- `app/src/main/kotlin/ru/unet_app/unetclass/presentation/SystemBars.kt` — новый composable `SystemBarsAppearance(lightContent)`: на остальных экранах возвращает `#FFFFFF` и тёмные иконки, на fullscreen ставит прозрачный бар и светлые иконки.
- `app/src/main/kotlin/ru/unet_app/unetclass/presentation/AppNavHost.kt` — вызов `SystemBarsAppearance(lightContent = route.firstOrNull() == "fullscreen")` перед отрисовкой текущего роута.
- `gradle/libs.versions.toml` — `activity = "1.10.0"` (совпадает с `activity-compose`).
- Экраны `HomeScreen`, `ResultScreen`, `TransparencyScreen` не менялись: порядок `fillMaxSize().background(...).systemBarsPadding()` уже корректен, двойных `statusBarsPadding()` нет.

### Проверка

- `.\gradlew.bat :app:assembleDebug` — успешно.
- `.\gradlew.bat :app:lintDebug` — успешно, новых ошибок нет.
- Установлено на эмулятор Pixel 9 Pro (API 36). Цвет зоны бара снят по пикселю: `#FFFFFF` на всём протяжении полосы, ниже — фон страницы `#F4F6F5`; часы и иконки тёмные.
- Системная тёмная тема (`adb shell cmd uimode night yes`): приложение остаётся светлым, полоса `#FFFFFF`, иконки тёмные; после проверки режим возвращён в `night no`.
- Fullscreen (тап по превью маски): фон `#000000` в зоне бара, иконки светлые, белой полосы нет; после `BACK` полоса снова `#FFFFFF` с тёмными иконками.
- Ландшафт: полоса белая, контент не перекрывает вырез и начинается ниже бара; `safeDrawingPadding()` не потребовался.

### Unit-тесты: исправление сломанной сборки тестов

`.\gradlew.bat test` до этой правки падал на компиляции `services/segmentation/src/test/.../SegmentationExecutionControllerTest.kt`: в файле использовался `Region`, но не было импорта `ru.unet_app.segmentation.domain.Region`, из-за чего `writeRegion` не переопределял метод интерфейса. Ошибка была на `dev` с 29 ноября и не связана с системными барами.

Исправление — одна строка импорта в тесте. После него `.\gradlew.bat test` и `:services:segmentation:testDebugUnitTest` проходят полностью.

### Известное ограничение проверки

`.\gradlew.bat test` на `dev` до этой задачи падал на компиляции `services/segmentation/src/test/.../SegmentationExecutionControllerTest.kt` (отсутствовал импорт `Region`). Исправлено в этом же PR, сейчас весь `test` зелёный.

Скриншоты «до/после» в PR не приложены: PR ещё не создан; локальные снимки проверки лежат во временной папке сессии.
