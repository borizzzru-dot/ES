package ru.borizzzru.englishquest

import android.content.SharedPreferences
import android.util.Base64
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

enum class Game(val title: String, val hint: String) {
    Hear("На слух", "Послушай и найди перевод"),
    HearLetters("Диктант", "Послушай и собери слово из букв"),
    Build("Собери слово", "Переведи подсказку и расставь буквы"),
    Guess("Угадай слово", "Выбери английское слово по переводу"),
    Missing("Пропавшая буква", "Вставь букву на место пропуска"),
    Pairs("Найди пару", "Выбери слово слева и его перевод справа"),
}

class PracticeSettings(private val prefs: SharedPreferences) {
    fun enabled(key: String) = prefs.getBoolean("setting_$key", key != "microphone")
    fun set(key: String, value: Boolean) = prefs.edit { putBoolean("setting_$key", value) }
    fun stars() = prefs.all.entries.filter { it.key.startsWith("stars_") }.sumOf { it.value as? Int ?: 0 }
    fun hasPin() = prefs.contains("parent_pin")
    fun savePin(pin: String) {
        val salt = ByteArray(16).also(SecureRandom()::nextBytes)
        prefs.edit {
            putString("parent_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            putString("parent_pin", Base64.encodeToString(derivePin(pin, salt), Base64.NO_WRAP))
            remove("parent_failures")
            remove("parent_retry_at")
        }
    }
    fun tryPin(pin: String): Boolean {
        if (pinDelay() > 0) return false
        val salt = Base64.decode(prefs.getString("parent_salt", ""), Base64.NO_WRAP)
        val expected = Base64.decode(prefs.getString("parent_pin", ""), Base64.NO_WRAP)
        val ok = MessageDigest.isEqual(expected, derivePin(pin, salt))
        val failures = if (ok) 0 else prefs.getInt("parent_failures", 0) + 1
        prefs.edit {
            putInt("parent_failures", if (failures >= 5) 0 else failures)
            if (failures >= 5) putLong("parent_retry_at", System.currentTimeMillis() + 30_000L)
        }
        return ok
    }
    fun pinDelay(): Long = (prefs.getLong("parent_retry_at", 0L) - System.currentTimeMillis()).coerceIn(0L, 30_000L)

    private fun derivePin(pin: String, salt: ByteArray): ByteArray {
        val input = PBEKeySpec(pin.toCharArray(), salt, 120_000, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(input).encoded
        } finally {
            input.clearPassword()
        }
    }
    fun award(id: String, value: Int): Int {
        if (!enabled("stars")) return 0
        val before = prefs.getInt("stars_$id", 0)
        if (value > before) prefs.edit { putInt("stars_$id", value) }
        return (value - before).coerceAtLeast(0)
    }
}

private val Game.tileGame get() = this == Game.Build || this == Game.HearLetters

data class WordRound(val word: Word, val choices: List<String>, val solution: List<String>, val prompt: String) {
    fun correct(indices: List<Int>) = indices.map(choices::get) == solution
}

fun wordRounds(lesson: Lesson, game: Game): List<WordRound> {
    val random = kotlin.random.Random((lesson.id + game.name).hashCode())
    return lesson.words.shuffled(random).map { word ->
        val letters = word.english.lowercase().filter(Char::isLetter)
        when {
            game.tileGame -> {
                val answer = letters.map(Char::toString)
                val shuffled = answer.shuffled(random)
                val choices = if (shuffled == answer && answer.distinct().size > 1) answer.drop(1) + answer.first() else shuffled
                WordRound(word, choices, answer, if (game == Game.Build) word.russian else "Что ты услышал?")
            }
            game == Game.Missing -> {
                val editable = word.english.indices.filter { word.english[it].isLetter() }
                val index = editable.random(random)
                val answer = word.english[index].lowercase()
                val options = ('a'..'z').map(Char::toString).filter { it != answer }.shuffled(random).take(2) + answer
                WordRound(word, options.shuffled(random), listOf(answer), word.english.replaceRange(index, index + 1, "＿"))
            }
            else -> {
                val englishAnswer = game == Game.Guess
                val choices = (lesson.words.filter { it != word }.shuffled(random).take(2) + word).shuffled(random)
                WordRound(word, choices.map { if (englishAnswer) it.english else it.russian },
                    listOf(if (englishAnswer) word.english else word.russian),
                    when (game) {
                        Game.Guess -> word.russian
                        Game.Pairs -> word.english
                        else -> "Что ты услышал?"
                    })
            }
        }
    }
}

@Composable
fun TopicActivities(modifier: Modifier, lesson: Lesson, settings: PracticeSettings, open: (String) -> Unit) {
    QuestPage(modifier) {
        item { QuestTitle("Тренировка слов") }
        item { Text(lesson.title, color = Muted) }
        Game.entries.filter { settings.enabled(it.name) }.forEach { game ->
            item { PracticeCard(game.title, game.hint) { open(game.name) } }
        }
        if (settings.enabled("writing")) item { PracticeCard("Пропись", "Обведи буквы и слова по контуру") { open("writing") } }
        if (settings.enabled("reading")) item { PracticeCard("Чтение", "Послушай образец и прочитай вслух") { open("reading") } }
        item { PracticeCard("Проверка урока", "Задания и повторение ошибок") { open("quiz") } }
    }
}

@Composable
fun PracticeCard(title: String, description: String, click: () -> Unit) {
    Surface(click, Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = Cream, border = BorderStroke(1.dp, Line)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(description, color = Muted)
        }
    }
}

@Composable
fun WordGamePage(
    modifier: Modifier, lesson: Lesson, game: Game, settings: PracticeSettings, play: (Word) -> Unit,
    feedback: (Boolean) -> Unit, onReward: () -> Unit, done: () -> Unit,
) {
    if (game == Game.Pairs) {
        MatchPairsPage(modifier, lesson, settings, feedback, onReward, done)
        return
    }
    val rounds = remember(lesson, game) { wordRounds(lesson, game) }
    var round by rememberSaveable { mutableIntStateOf(0) }
    var correct by rememberSaveable { mutableIntStateOf(0) }
    var gained by rememberSaveable { mutableIntStateOf(0) }
    var selected by rememberSaveable(stateSaver = IntListSaver) { mutableStateOf(emptyList()) }
    var checked by rememberSaveable { mutableStateOf(false) }
    val current = rounds.getOrNull(round)
    QuestPage(modifier) {
        item { QuestTitle(game.title) }
        if (current == null) {
            item { Text("Правильных ответов: $correct из ${rounds.size}.", style = MaterialTheme.typography.titleMedium) }
            if (settings.enabled("stars")) item { Text(if (gained > 0) "Новые звёзды: $gained ★" else "Новых звёзд в этот раз нет.") }
            item { WideButton("К тренировкам", onClick = done) }
        } else {
            item { Text("Слово ${round + 1} из ${rounds.size} · ${game.hint}", color = Muted) }
            item { Text(current.prompt, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall) }
            if (game == Game.Hear || game == Game.HearLetters) item {
                OutlinedButton(onClick = { play(current.word) }) { Text("Послушать слово") }
            }
            if (game == Game.Missing) item { Text(current.word.russian, color = Muted) }
            if (game.tileGame) item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(selected.joinToString("") { current.choices[it] }.ifEmpty { "Нажимай буквы по порядку" },
                        style = MaterialTheme.typography.titleLarge)
                    if (!checked) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            current.choices.forEachIndexed { index, letter ->
                                if (index !in selected) OutlinedButton(onClick = { selected = selected + index }) { Text(letter) }
                            }
                        }
                        if (selected.isNotEmpty()) TextButton(onClick = { selected = selected.dropLast(1) }) { Text("Убрать букву") }
                    }
                }
            } else current.choices.forEachIndexed { index, value ->
                item {
                    FilterChip(index in selected, { selected = listOf(index) },
                        label = { Text(value, Modifier.padding(vertical = 8.dp)) },
                        enabled = !checked, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp))
                }
            }
            item {
                val valid = current.correct(selected)
                val result: @Composable () -> Unit = {
                    Text(if (valid) "Верно!" else "Ответ: ${if (game.tileGame) current.word.english else current.solution.joinToString(" ")}",
                        color = if (valid) Forest else Rust, fontWeight = FontWeight.Bold)
                }
                if (settings.enabled("motion")) AnimatedVisibility(checked) { result() } else if (checked) result()
            }
            item {
                if (!checked) {
                    WideButton("Проверить", selected.size == current.solution.size) {
                        checked = true
                        val valid = current.correct(selected)
                        if (valid) correct++
                        feedback(valid)
                    }
                } else WideButton(if (round == rounds.lastIndex) "Посмотреть результат" else "Дальше") {
                    if (round == rounds.lastIndex) {
                        val score = if (correct == 0) 0 else (3 * correct + rounds.size - 1) / rounds.size
                        gained = settings.award("${lesson.id}_${game.name}", score)
                        onReward()
                    }
                    selected = emptyList()
                    checked = false
                    round++
                }
            }
        }
    }
}

@Composable
private fun MatchPairsPage(
    modifier: Modifier, lesson: Lesson, settings: PracticeSettings, feedback: (Boolean) -> Unit,
    onReward: () -> Unit, done: () -> Unit,
) {
    val words = lesson.words
    val translations = remember(lesson) { words.indices.shuffled(kotlin.random.Random(lesson.id.hashCode())) }
    var picked by rememberSaveable { mutableIntStateOf(-1) }
    var matched by rememberSaveable(stateSaver = IntListSaver) { mutableStateOf(emptyList()) }
    var mistakes by rememberSaveable { mutableIntStateOf(0) }
    var gained by rememberSaveable { mutableIntStateOf(0) }
    var message by rememberSaveable { mutableStateOf("") }
    QuestPage(modifier) {
        item { QuestTitle(Game.Pairs.title) }
        item { Text(Game.Pairs.hint, color = Muted) }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    words.forEachIndexed { index, word ->
                        FilterChip(index == picked || index in matched, {
                            picked = index
                            message = "Теперь выбери перевод."
                        }, enabled = index !in matched, label = { Text(word.english) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp))
                    }
                }
                Column(Modifier.weight(1f)) {
                    translations.forEach { index ->
                        FilterChip(index in matched, {
                            val correct = picked == index
                            feedback(correct)
                            if (correct) {
                                matched = matched + index
                                picked = -1
                                message = "Пара найдена!"
                                if (matched.size == words.size) {
                                    gained = settings.award("${lesson.id}_${Game.Pairs.name}", (3 - mistakes).coerceAtLeast(1))
                                    onReward()
                                }
                            } else { mistakes++; message = "Это другой перевод. Попробуй ещё раз." }
                        }, enabled = picked >= 0 && index !in matched, label = { Text(words[index].russian) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp))
                    }
                }
            }
        }
        item { Text("Пар найдено: ${matched.size} из ${words.size}. $message") }
        if (matched.size == words.size) {
            if (settings.enabled("stars") && gained > 0) item { Text("Новые звёзды: $gained ★") }
            item { WideButton("К тренировкам", onClick = done) }
        }
    }
}

@Composable
fun VocabularyPage(
    modifier: Modifier, lesson: Lesson, settings: PracticeSettings, play: (Word) -> Unit,
    activities: () -> Unit, quiz: () -> Unit,
) {
    val context = LocalContext.current
    val ipa = remember {
        context.assets.open("pronunciation.tsv").bufferedReader().useLines { lines ->
            lines.associate { line -> line.substringBefore('\t') to line.substringAfter('\t') }
        }
    }
    QuestPage(modifier) {
        item { QuestTitle(lesson.title) }
        item { Text("Новые слова · ${lesson.words.size}", color = Muted) }
        item { WideButton("Игры, пропись и чтение", onClick = activities) }
        (lesson.words + lesson.phrase).forEach { word ->
            item {
                Surface(color = Cream, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, Line)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(word.english, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        if (settings.enabled("ipa")) ipa[word.audio]?.let { Text("/$it/", color = Leaf) }
                        if (settings.enabled("letters") && word in lesson.words) {
                            Text(word.english.split(' ').joinToString(" / ") { it.toList().joinToString(" · ") }, color = Muted)
                        }
                        if (settings.enabled("translation")) Text(word.russian, style = MaterialTheme.typography.bodyLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { play(word) }) { Text("Послушать по-английски") }
                            if (settings.enabled("russianAudio")) OutlinedButton(onClick = { play(word.copy(audio = "${word.audio}_ru")) }) {
                                Text("Послушать по-русски")
                            }
                        }
                    }
                }
            }
        }
        item { WideButton("К заданиям", onClick = quiz) }
    }
}

@Composable
fun ParentSettings(settings: PracticeSettings, onChange: () -> Unit) {
    val options = listOf(
        "ipa" to "Транскрипция IPA", "letters" to "Разбор по буквам", "translation" to "Перевод в карточках",
        "russianAudio" to "Русская озвучка", "sound" to "Звуки ответов", "motion" to "Анимация обратной связи",
        "stars" to "Начислять звёзды", "writing" to "Раздел «Пропись»", "reading" to "Раздел «Чтение»",
        "microphone" to "Проверка чтения с микрофоном", "autoUpdate" to "Проверять обновления при запуске",
    ) + Game.entries.map { it.name to it.title }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Настройки обучения", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("Микрофон по умолчанию выключен. Если включить проверку, распознавание работает на устройстве при наличии английской модели.", color = Muted)
        options.forEach { (key, title) ->
            var checked by remember(key) { mutableStateOf(settings.enabled(key)) }
            Row(Modifier.fillMaxWidth().heightIn(min = 55.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, Modifier.weight(1f))
                Switch(checked, { checked = it; settings.set(key, it); onChange() },
                    modifier = Modifier.semantics { contentDescription = title })
            }
        }
    }
}
