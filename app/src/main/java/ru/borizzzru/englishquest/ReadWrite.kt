package ru.borizzzru.englishquest

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Region
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.ceil

private class ReadingListener(
    private val error: (Int) -> Unit,
    private val success: (List<String>) -> Unit,
) : RecognitionListener {
    override fun onReadyForSpeech(params: Bundle?) = Unit
    override fun onBeginningOfSpeech() = Unit
    override fun onRmsChanged(rmsdB: Float) = Unit
    override fun onBufferReceived(buffer: ByteArray?) = Unit
    override fun onEndOfSpeech() = Unit
    override fun onPartialResults(partialResults: Bundle?) = Unit
    override fun onEvent(eventType: Int, params: Bundle?) = Unit
    override fun onError(error: Int) = this.error(error)
    override fun onResults(results: Bundle?) =
        success(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty())
}

private val alphabet = ('A'..'Z').map { Word(it.toString(), "", "letter_${it.lowercaseChar()}") }
private val letterAliases = listOf("ay","bee","see","dee","ee","eff","gee","aitch","eye","jay","kay","ell","em",
    "en","oh","pee","cue","are","ess","tee","you","vee","double you","ex","why","zee")

fun matchesReading(expected: String, hypotheses: List<String>): Boolean {
    fun normalized(value: String) = value.lowercase().replace(Regex("[^a-z ]"), "").trim().replace(Regex(" +"), " ")
    val target = normalized(expected)
    val alias = if (target.length == 1) letterAliases.getOrNull(target[0] - 'a') else null
    return target.isNotEmpty() && hypotheses.any { normalized(it) == target || normalized(it) == alias }
}

@Composable
private fun ReadWriteSelect(
    letters: Boolean, selectLetters: (Boolean) -> Unit, word: String, previous: () -> Unit, next: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!letters, { selectLetters(false) }, label = { Text("Слова темы") })
            FilterChip(letters, { selectLetters(true) }, label = { Text("Буквы A–Z") })
        }
        Text(word, style = MaterialTheme.typography.headlineMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(previous, Modifier.weight(1f)) { Text("Назад") }
            OutlinedButton(next, Modifier.weight(1f)) { Text("Следующее") }
        }
    }
}

@Composable
fun ReadingPage(
    modifier: Modifier, lesson: Lesson, settings: PracticeSettings, play: (Word) -> Unit, stopAudio: () -> Unit,
    feedback: (Boolean) -> Unit, onReward: () -> Unit,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var letters by rememberSaveable { mutableStateOf(false) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var message by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    var recognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    val targets = if (letters) alphabet else lesson.words
    val word = targets[index]
    val supported = remember(context) {
        Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    }
    fun stop() {
        recognizer?.destroy()
        recognizer = null
        listening = false
    }
    DisposableEffect(owner) {
        val monitor = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) stop() }
        owner.lifecycle.addObserver(monitor)
        onDispose { owner.lifecycle.removeObserver(monitor); stop() }
    }
    fun start() {
        if (Build.VERSION.SDK_INT < 31 || !supported) return
        stopAudio()
        stop()
        message = "Слушаю…"
        try {
            val engine = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            recognizer = engine
            engine.setRecognitionListener(ReadingListener(
                error = { error ->
                    if (recognizer === engine) {
                        stop()
                        message = when (error) {
                            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                                "Нужна офлайн-модель английского языка в настройках распознавания речи Android."
                            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                                "Не удалось разобрать речь. Послушай образец и попробуй ещё раз."
                            else -> "Проверка речи сейчас недоступна. Можно послушать образец и повторить."
                        }
                    }
                },
                success = { spoken ->
                    if (recognizer === engine) {
                        stop()
                        val correct = matchesReading(word.english, spoken)
                        val gained = if (correct) settings.award("${word.audio}_read", 1) else 0
                        if (correct) onReward()
                        feedback(correct)
                        message = if (correct) "Распознано верно${if (gained > 0) " · +1 ★" else ""}!"
                            else "Распознано: ${spoken.firstOrNull() ?: "—"}. Послушай образец и попробуй ещё раз."
                    }
                },
            ))
            engine.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            })
            listening = true
        } catch (_: RuntimeException) {
            stop()
            message = "Проверка речи сейчас недоступна."
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) start() else message = "Микрофон выключен в разрешениях Android."
    }
    fun select(value: Int) { stop(); stopAudio(); index = value; message = "" }
    QuestPage(modifier) {
        item { QuestTitle("Чтение вслух") }
        item {
            ReadWriteSelect(letters, { newMode -> if (letters != newMode) { select(0); letters = newMode } }, word.english,
                { select((index + targets.size - 1) % targets.size) }, { select((index + 1) % targets.size) })
        }
        item { OutlinedButton(onClick = { stop(); message = ""; play(word) }) { Text("Послушать образец") } }
        item {
            when {
                !settings.enabled("microphone") -> Text("Повтори за образцом. Проверку с микрофоном могут включить взрослые.")
                !supported -> Text("На этом телефоне нет офлайн-распознавания речи. Можно повторять за образцом.")
                listening -> WideButton("Остановить") { stop(); message = "" }
                else -> WideButton("Проверить чтение") {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
                    else ask.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
        if (message.isNotEmpty()) item { Text(message, style = MaterialTheme.typography.bodyLarge) }
    }
}

private const val board = 200f

private class LetterGuide(letter: Char) {
    private val nativePath = Path().apply {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            textSize = 142f
        }
        paint.getTextPath(letter.toString(), 0, 1, 0f, 0f, this)
        val bounds = RectF()
        computeBounds(bounds, true)
        offset(board / 2f - bounds.centerX(), board / 2f - bounds.centerY())
    }
    val path = nativePath.asComposePath()
    private val region = Region().apply { setPath(nativePath, Region(0, 0, board.toInt(), board.toInt())) }
    private val points = (10 until 200 step 7).flatMap { x ->
        (10 until 200 step 7).filter { y -> region.contains(x, y) }.map { Offset(x.toFloat(), it.toFloat()) }
    }
    fun correct(strokes: List<List<Offset>>): Boolean {
        val touches = strokes.flatMap { line ->
            if (line.size == 1) line else line.zipWithNext().flatMap { (from, to) ->
                val distance = (to - from).getDistance()
                val steps = ceil(distance / 4f).toInt().coerceIn(1, 100)
                (0..steps).map { from + (to - from) * (it.toFloat() / steps) }
            }
        }
        if (touches.size < 8 || points.isEmpty()) return false
        val inside = touches.count { region.contains(it.x.toInt(), it.y.toInt()) }
        val covered = points.count { point -> touches.any { (it - point).getDistanceSquared() <= 144f } }
        return inside.toFloat() / touches.size >= .56f && covered.toFloat() / points.size >= .63f
    }
}

@Composable
fun HandwritingPage(
    modifier: Modifier, lesson: Lesson, settings: PracticeSettings, play: (Word) -> Unit,
    feedback: (Boolean) -> Unit, onReward: () -> Unit,
) {
    var letters by rememberSaveable { mutableStateOf(false) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var position by rememberSaveable { mutableIntStateOf(0) }
    var result by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf(false) }
    val targets = if (letters) alphabet else lesson.words
    val word = targets[index]
    val characters = word.english.filter(Char::isLetter)
    val letter = characters[position]
    val guide = remember(letter) { LetterGuide(letter) }
    val finished = remember(letters, index, position) { mutableStateListOf<List<Offset>>() }
    val current = remember(letters, index, position) { mutableStateListOf<Offset>() }
    fun clear() { finished.clear(); current.clear(); result = ""; status = false }
    fun select(target: Int) { index = target; position = 0; clear() }
    QuestPage(modifier) {
        item { QuestTitle("Пропись") }
        item {
            ReadWriteSelect(letters, { newMode -> if (letters != newMode) { select(0); letters = newMode } }, word.english,
                { select((index + targets.size - 1) % targets.size) }, { select((index + 1) % targets.size) })
        }
        item {
            Text(if (letters) "Обведи букву $letter по контуру." else "Буква ${position + 1} из ${characters.length} · $letter")
            TextButton(onClick = { play(word) }) { Text("Послушать образец") }
        }
        item {
            Box(Modifier.fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                Canvas(Modifier.widthIn(max = 285.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(20.dp))
                    .background(Cream).semantics { contentDescription = "Поле для прописи буквы $letter" }
                    .pointerInput(letter, position, index, letters) {
                        detectTapGestures { at ->
                            if (finished.size < 32) finished.add(listOf(at * (board / size.width)))
                            status = false
                            result = ""
                        }
                    }
                    .pointerInput(letter, position, index, letters) {
                        fun point(offset: Offset) = offset * (board / size.width)
                        detectDragGestures(
                            onDragStart = { current.clear(); current.add(point(it)); status = false; result = "" },
                            onDragEnd = { if (finished.size < 32) finished.add(current.toList()); current.clear() },
                            onDragCancel = { current.clear() },
                            onDrag = { change, _ -> change.consume(); if (current.size < 2500) current.add(point(change.position)) },
                        )
                    }) {
                    scale(size.width / board, size.height / board, pivot = Offset.Zero) {
                        drawPath(guide.path, Mist)
                        drawPath(guide.path, Leaf, style = Stroke(1.1f))
                        (finished + listOf(current)).forEach { stroke ->
                            if (stroke.size == 1) drawCircle(Forest, 2.5f, stroke[0])
                            for (i in 1 until stroke.size) drawLine(Forest, stroke[i-1], stroke[i], 5f, StrokeCap.Round)
                        }
                    }
                }
            }
        }
        if (result.isNotEmpty()) item { Text(result, color = if (status) Forest else Rust) }
        item {
            if (status && position < characters.lastIndex) {
                WideButton("Следующая буква") { position++; clear() }
            } else if (!status) {
                WideButton("Проверить", finished.isNotEmpty()) {
                    status = guide.correct(finished)
                    val gained = if (status && position == characters.lastIndex) settings.award("${word.audio}_write", 1) else 0
                    if (gained > 0) onReward()
                    result = if (status) "Получилось${if (gained > 0) " · +1 ★" else ""}!"
                        else "Обведи всю букву внутри контура. Можно очистить поле и начать снова."
                    feedback(status)
                }
            }
            TextButton(onClick = { if (!status || position == 0) clear() else { position = 0; clear() } }) { Text("Очистить поле") }
        }
    }
}
