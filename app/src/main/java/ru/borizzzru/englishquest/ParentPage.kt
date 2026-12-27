package ru.borizzzru.englishquest

import android.content.ActivityNotFoundException
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import java.io.File
import kotlin.random.Random

@Composable
fun ParentPage(modifier: Modifier, updates: Updates, state: UpdateState, settings: PracticeSettings, onSettings: () -> Unit, check: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val left = rememberSaveable { Random.nextInt(13, 20) }
    val right = rememberSaveable { Random.nextInt(13, 20) }
    var answer by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var setup by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var lockout by remember { mutableLongStateOf(settings.pinDelay()) }
    var progress by remember { mutableStateOf<Int?>(null) }
    var downloaded by remember { mutableStateOf<File?>(null) }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                open = false
                setup = false
                answer = ""
                confirm = ""
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(open) {
        while (!open) {
            lockout = settings.pinDelay()
            delay(1000)
        }
    }
    QuestPage(modifier) {
        item { QuestTitle("Для взрослых") }
        item { Text("Уроки доступны без интернета. Прогресс сохраняется на этом телефоне.", color = Muted) }
        if (!open) {
            val pin = setup || settings.hasPin()
            item {
                OutlinedTextField(
                    answer, { answer = it.filter { char -> char in '0'..'9' }.take(if (pin) 8 else 4); failed = false },
                    label = { Text(if (setup) "Новый PIN (4–8 цифр)" else if (pin) "Родительский PIN" else "Сколько будет $left × $right?") },
                    isError = failed, singleLine = true,
                    supportingText = if (failed) ({ Text(if (pin) "Проверьте PIN." else "Проверьте ответ.") }) else null,
                    visualTransformation = if (pin) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(keyboardType = if (pin) KeyboardType.NumberPassword else KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (setup) item {
                OutlinedTextField(confirm, { confirm = it.filter { char -> char in '0'..'9' }.take(8); failed = false },
                    label = { Text("Повторите PIN") }, singleLine = true, isError = failed,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth())
            }
            if (lockout > 0) item { Text("Следующая попытка через ${(lockout + 999) / 1000} с.") }
            item {
                WideButton(if (setup) "Сохранить PIN" else "Открыть настройки",
                    !working && lockout == 0L && if (pin) answer.length >= 4 else answer.isNotEmpty()) {
                    val submitted = answer
                    if (!pin) {
                        if (submitted.toIntOrNull() == left * right) { setup = true; answer = "" } else failed = true
                    } else if (setup && submitted != confirm) failed = true
                    else {
                        working = true
                        scope.launch {
                            try {
                                open = withContext(Dispatchers.IO) {
                                    if (setup) { settings.savePin(submitted); true } else settings.tryPin(submitted)
                                }
                                failed = !open
                                lockout = settings.pinDelay()
                                answer = ""
                                confirm = ""
                            } finally { working = false }
                        }
                    }
                }
            }
        } else {
            item { ParentSettings(settings, onSettings) }
            item {
            Surface(color = Cream, shape = RoundedCornerShape(24.dp), border = BorderStroke(1.dp, Line)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    Text("Обновления", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Установлена версия ${BuildConfig.VERSION_NAME}", color = Muted)
                    Text(when (state) {
                        UpdateState.Unchecked -> "Источник обновлений — GitHub Releases."
                        UpdateState.Checking -> "Проверяем версию…"
                        UpdateState.Current -> "Установлена актуальная версия."
                        UpdateState.Unavailable -> "Подписанный выпуск пока недоступен."
                        UpdateState.Offline -> "Не удалось проверить обновления. Попробуйте снова."
                        is UpdateState.Available -> "Доступна версия ${state.release.name}."
                    })
                    if (BuildConfig.DEBUG) Text("Тестовая сборка. Для обновления установите подписанную версию.", color = Muted)
                    if (progress != null) {
                        LinearProgressIndicator(progress = { (progress ?: 0) / 100f }, Modifier.fillMaxWidth())
                        Text("Загрузка: ${progress ?: 0}%")
                    } else if (state is UpdateState.Available && !BuildConfig.DEBUG) {
                        WideButton(if (downloaded == null) "Скачать обновление" else "Установить обновление") {
                            val file = downloaded
                            if (file != null) {
                                try {
                                    if (context.packageManager.canRequestPackageInstalls()) {
                                        updates.install(file)
                                    } else {
                                        message = "Разрешите установку из этого приложения, вернитесь и нажмите «Установить обновление»."
                                        updates.allowInstall()
                                    }
                                } catch (_: ActivityNotFoundException) {
                                    message = "Системный установщик недоступен."
                                } catch (_: SecurityException) {
                                    message = "Система запретила установку. Проверьте настройки телефона."
                                }
                            } else {
                                progress = 0
                                message = ""
                                scope.launch {
                                    try {
                                        downloaded = updates.download(state.release) { progress = it }
                                        message = "Файл проверен. Android запросит подтверждение установки."
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (_: Exception) {
                                        message = "Не удалось загрузить или проверить обновление. Попробуйте снова."
                                    } finally {
                                        progress = null
                                    }
                                }
                            }
                        }
                    }
                    if (message.isNotEmpty()) Text(message, color = Muted)
                    OutlinedButton(onClick = {
                        downloaded = null
                        message = ""
                        check()
                    }, enabled = progress == null && state != UpdateState.Checking,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text("Проверить обновления")
                    }
                }
            }
            }
        }
    }
}
