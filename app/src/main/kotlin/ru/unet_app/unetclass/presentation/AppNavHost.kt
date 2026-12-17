package ru.unet_app.unetclass.presentation

import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.rememberSaveable
import ru.unet_app.datastore.data.PredictionHistoryItem
import ru.unet_app.inference_details.presentation.detail.ResultScreen
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import ru.unet_app.transparency_settings.presentation.TransparencyInlineControls
import ru.unet_app.transparency_settings.presentation.TransparencyViewModel
import ru.unet_app.unetclass.presentation.viewmodel.MainViewModel

@Composable
internal fun AppNavHost(
    mainViewModel: MainViewModel,
    transparencyViewModel: TransparencyViewModel,
    errorMessage: String?,
    onOpenMask: suspend (String) -> Unit,
    actions: HomeScreenActions,
) {
    val backStack = rememberSaveable { mutableStateListOf(encode("home")) }
    remember(backStack) { restoreResultStack(backStack) }
    val saveableStateHolder = rememberSaveableStateHolder()
    val scope = rememberCoroutineScope()
    var pendingOpen by remember { mutableStateOf<Job?>(null) }
    val encodedRoute = backStack.last()
    val route = remember(encodedRoute) { decode(encodedRoute) }
    LaunchedEffect(encodedRoute) { pendingOpen?.cancel() }
    val goBack: () -> Unit = {
        pendingOpen?.cancel()
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }

    BackHandler(enabled = backStack.size > 1, onBack = goBack)
    SystemBarsAppearance()
    saveableStateHolder.SaveableStateProvider(encodedRoute) {
        when (route.firstOrNull()) {
            "home" -> HomeScreen(
                viewModel = mainViewModel,
                errorMessage = errorMessage,
                actions = actions,
                onOpenDetails = { item: PredictionHistoryItem ->
                    mainViewModel.loadHistoryImage(item)
                    backStack.add(encode("result", item.outputPath))
                },
            )
            "result" -> ResultScreen(
                predictionPath = route.getOrNull(1),
                onBack = goBack,
                transparencyContent = {
                    route.getOrNull(1)?.takeIf(String::isNotBlank)?.let { path ->
                        TransparencyInlineControls(
                            viewModel = transparencyViewModel,
                            resultPath = path,
                            onOpenMask = { resultPath ->
                                if (pendingOpen?.isActive != true) {
                                    pendingOpen = scope.launch { onOpenMask(resultPath) }
                                }
                            },
                        )
                    }
                },
            )
        }
    }
}

internal fun restoreResultStack(stack: MutableList<String>) {
    stack.removeAll { entry ->
        val route = decode(entry)
        when (route.firstOrNull()) {
            "home" -> false
            "result" -> route.getOrNull(1)?.let { File(it).isDirectory } != true
            else -> true
        }
    }
    if (stack.isEmpty()) stack.add(encode("home"))
}

internal fun encode(vararg parts: String): String = parts.joinToString(".") { part ->
    Base64.encodeToString(part.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
}

internal fun decode(value: String): List<String> = value.split('.').map { part ->
    runCatching { String(Base64.decode(part, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8) }
        .getOrDefault("")
}
