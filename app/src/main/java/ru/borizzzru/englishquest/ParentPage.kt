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
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File
import kotlin.random.Random

@Composable
fun ParentPage(modifier: Modifier, updates: Updates, state: UpdateState, check: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val left = rememberSaveable { Random.nextInt(13, 20) }
    val right = rememberSaveable { Random.nextInt(13, 20) }
    var answer by rememberSaveable { mutableStateOf("") }
    var failed by rememberSaveable { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Int?>(null) }
    var downloaded by remember { mutableStateOf<File?>(null) }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    QuestPage(modifier) {
        item { QuestTitle("Для взрослых") }
        item { Text("Уроки доступны без интернета. Прогресс сохраняется на этом телефоне.", color = Muted) }
        if (!open) {
            item {
                OutlinedTextField(
                    answer, { answer = it.filter(Char::isDigit).take(4); failed = false },
                    label = { Text("Сколько будет $left × $right?") },
                    isError = failed, singleLine = true,
                    supportingText = if (failed) ({ Text("Проверьте ответ.") }) else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                WideButton("Открыть обновления", answer.isNotEmpty()) {
                    if (answer.toIntOrNull() == left * right) open = true else failed = true
                }
            }
        } else item {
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
