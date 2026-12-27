package ru.borizzzru.englishquest

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity

@Composable
fun QuestPage(modifier: Modifier, content: LazyListScope.() -> Unit) {
    Box(modifier, contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 640.dp).fillMaxWidth(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
fun RoutePage(
    modifier: Modifier,
    lessons: List<Lesson>,
    completed: Set<String>,
    grade: Int,
    onGrade: (Int) -> Unit,
    onLesson: (Lesson) -> Unit,
) {
    val done = lessons.count { it.id in completed }
    val next = lessons.firstOrNull { it.id !in completed }
    val name = when (grade) {
        2 -> "Первые шаги"
        3 -> "Мир вокруг"
        else -> "Время открытий"
    }
    QuestPage(modifier) {
        item {
            BoxWithConstraints {
                val compact = maxWidth < 310.dp || LocalDensity.current.fontScale >= 1.3f
                Column {
                    if (compact) Text("Выбери класс", style = MaterialTheme.typography.labelLarge, color = Muted)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        for (level in 2..4) {
                            val selected = grade == level
                            FilterChip(
                                selected = selected, onClick = { onGrade(level) },
                                label = {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                        Text(
                                            if (compact) "$level" else "$level класс",
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            modifier = if (compact) Modifier.clearAndSetSemantics {
                                                contentDescription = "$level класс"
                                            } else Modifier,
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                shape = RoundedCornerShape(18.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Forest, selectedLabelColor = Color.White,
                                    containerColor = Cream, labelColor = Ink,
                                ),
                            )
                        }
                    }
                }
            }
        }
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Forest)) {
                BoxWithConstraints {
                    val compact = maxWidth < 310.dp || LocalDensity.current.fontScale >= 1.3f
                    if (!compact) AtlasArt(Modifier.align(Alignment.BottomEnd).fillMaxWidth(.53f).height(142.dp))
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("Маршрут · $grade класс", color = Honey, style = MaterialTheme.typography.labelLarge)
                        QuestTitle(name, Modifier.fillMaxWidth(if (compact) 1f else .63f), Cream)
                        Text("Пройдено $done из ${lessons.size}", color = Cream, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 15.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    LinearProgressIndicator(
                        progress = { done.toFloat() / lessons.size },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(8.dp)),
                        color = Honey, trackColor = Leaf, gapSize = 0.dp, drawStopIndicator = {},
                    )
                    if (next != null) {
                        Button(
                            onClick = { onLesson(next) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 49.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Honey, contentColor = Ink),
                        ) {
                            Text(if (done == 0) "Начать маршрут" else "Продолжить",
                                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
        item {
            Text("Уроки", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black,
                modifier = Modifier.padding(top = 5.dp))
        }
        itemsIndexed(lessons, key = { _, lesson -> lesson.id }) { index, lesson ->
            LessonRow(lesson, index + 1, lesson.id in completed, lesson.id == next?.id) { onLesson(lesson) }
        }
    }
}

@Composable
private fun LessonRow(lesson: Lesson, number: Int, done: Boolean, next: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = if (next) Mist else Cream,
        border = BorderStroke(1.dp, if (next) Color(0xFFC6D8BB) else Line),
    ) {
        Row(
            Modifier.padding(12.dp).heightIn(min = 43.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(43.dp).background(if (number % 2 == 0) Mist else Sand, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(lesson.symbol, Modifier.clearAndSetSemantics { }, style = MaterialTheme.typography.titleLarge)
            }
            Column(Modifier.weight(1f)) {
                Text(lesson.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        done -> "Пройден"
                        next -> "Следующий урок"
                        else -> "Урок $number"
                    },
                    color = Muted, style = MaterialTheme.typography.bodySmall,
                )
            }
            Text(if (done) "✓" else "›", Modifier.clearAndSetSemantics { }, color = Forest, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
fun ReviewPage(
    modifier: Modifier, lessons: List<Lesson>, mistakes: Map<String, List<Int>>, onLesson: (Lesson, List<Int>) -> Unit,
) {
    val review = lessons.filter { mistakes[it.id].orEmpty().isNotEmpty() }
    QuestPage(modifier) {
        item { QuestTitle("Повтори ошибки") }
        item {
            Text(
                if (review.isEmpty()) "Здесь появятся задания, которые стоит попробовать ещё раз."
                else "Выбери урок и попробуй задания ещё раз.",
                style = MaterialTheme.typography.bodyLarge, color = Muted,
            )
        }
        itemsIndexed(review, key = { _, lesson -> lesson.id }) { _, lesson ->
            Surface(
                onClick = { onLesson(lesson, mistakes.getValue(lesson.id)) },
                color = Cream, border = BorderStroke(1.dp, Line), shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(lesson.title, fontWeight = FontWeight.Bold)
                    Text("${lesson.grade} класс · заданий: ${mistakes.getValue(lesson.id).size}", color = Muted)
                }
            }
        }
    }
}

@Composable
fun StudyPage(modifier: Modifier, lesson: Lesson, play: (Word) -> Unit, start: () -> Unit) {
    QuestPage(modifier) {
        item { QuestTitle("Слова и фразы") }
        item { Text("Послушай и повтори вслух.", color = Muted, style = MaterialTheme.typography.bodyLarge) }
        itemsIndexed(lesson.words + lesson.phrase, key = { _, word -> word.audio }) { _, word ->
            Surface(
                onClick = { play(word) },
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Послушать: ${word.english}" },
                color = Cream, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, Line),
            ) {
                Row(
                    Modifier.padding(14.dp).heightIn(min = 46.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(word.english, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(word.russian, color = Muted)
                    }
                    Box(Modifier.size(44.dp).background(Mist, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                        QuestIcon("sound", Forest, Modifier.size(24.dp))
                    }
                }
            }
        }
        item { WideButton("К заданиям", onClick = start) }
    }
}

@Composable
fun WideButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = enabled) {
        Text(text, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

@Composable
fun QuizPage(
    modifier: Modifier,
    lesson: Lesson,
    retry: List<Int>,
    play: (Word) -> Unit,
    stopAudio: () -> Unit,
    onFinish: (List<Int>) -> Unit,
    onReview: (List<Int>) -> Unit,
    onExit: () -> Unit,
) {
    val all = remember(lesson) { exercises(lesson, lesson.id.hashCode().toLong()) }
    val queue = remember(all, retry) { if (retry.isEmpty()) all.indices.toList() else retry.filter { it in all.indices } }
    var position by rememberSaveable { mutableIntStateOf(0) }
    var picked by rememberSaveable(stateSaver = IntListSaver) { mutableStateOf(emptyList()) }
    var checked by rememberSaveable { mutableStateOf(false) }
    var errors by rememberSaveable(stateSaver = IntListSaver) { mutableStateOf(emptyList()) }
    val current = queue.getOrNull(position)?.let { all[it] }
    if (current == null) {
        QuestPage(modifier) {
            item { QuestTitle(if (errors.isEmpty()) "Отличная работа!" else "Урок завершён") }
            item {
                Text("Верных ответов: ${queue.size - errors.size} из ${queue.size}.", color = Muted,
                    style = MaterialTheme.typography.bodyLarge)
            }
            if (errors.isNotEmpty()) item { WideButton("Повторить ошибки") { onReview(errors) } }
            item { OutlinedButton(onExit, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Готово") } }
        }
        return
    }
    key(position) {
        QuestPage(modifier) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Задание ${position + 1} из ${queue.size}", color = Muted, style = MaterialTheme.typography.labelLarge)
                    LinearProgressIndicator(
                        progress = { position.toFloat() / queue.size },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(8.dp)),
                        trackColor = Mist, gapSize = 0.dp, drawStopIndicator = {},
                    )
                }
            }
            item {
                QuestTitle(when (current.kind) {
                    ExerciseKind.TRANSLATE -> "Выбери перевод"
                    ExerciseKind.LISTEN -> "Послушай слово"
                    ExerciseKind.ORDER -> "Собери фразу"
                })
            }
            if (current.kind == ExerciseKind.TRANSLATE) item {
                Text(current.word.english, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
            if (current.kind == ExerciseKind.LISTEN) item {
                OutlinedButton(onClick = { play(current.word) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    QuestIcon("sound", Forest, Modifier.size(22.dp))
                    Spacer(Modifier.width(9.dp))
                    Text("Послушать")
                }
            }
            if (current.kind == ExerciseKind.ORDER) {
                item { Text(current.word.russian, color = Muted, style = MaterialTheme.typography.bodyLarge) }
                item {
                    Surface(color = Mist, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            if (picked.isEmpty()) "Добавляй слова по порядку"
                            else picked.joinToString(" ") { current.options[it] },
                            Modifier.padding(14.dp), color = Forest, fontWeight = FontWeight.Bold,
                        )
                    }
                }
                if (!checked) item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        current.options.forEachIndexed { index, value ->
                            if (index !in picked) {
                                OutlinedButton(onClick = { picked = picked + index }, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text(value)
                                }
                            }
                        }
                    }
                    if (picked.isNotEmpty()) {
                        TextButton(onClick = { picked = picked.dropLast(1) }) { Text("Убрать последнее слово") }
                    }
                }
            } else {
                itemsIndexed(current.options) { index, option ->
                    val selected = index in picked
                    FilterChip(
                        selected = selected, enabled = !checked, onClick = { picked = listOf(index) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                        label = { Text(option, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 8.dp)) },
                        shape = RoundedCornerShape(16.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Cream, selectedContainerColor = Mist,
                            disabledContainerColor = Cream, disabledSelectedContainerColor = Mist,
                            disabledLabelColor = Ink,
                        ),
                    )
                }
            }
            if (!checked) item {
                val ready = if (current.kind == ExerciseKind.ORDER) picked.size == current.correct.size else picked.isNotEmpty()
                WideButton("Проверить", ready) {
                    checked = true
                    if (!current.accepts(picked)) errors = errors + queue[position]
                }
            } else {
                val right = current.accepts(picked)
                item {
                    Surface(color = if (right) Mist else SoftRed, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(if (right) "Верно!" else "Попробуешь ещё раз в конце.", fontWeight = FontWeight.Bold,
                                color = if (right) Forest else Rust)
                            if (!right) Text("Правильный ответ: ${current.correct.joinToString(" ")}")
                        }
                    }
                }
                item {
                    WideButton(if (position == queue.lastIndex) "Посмотреть результат" else "Дальше") {
                        stopAudio()
                        if (position == queue.lastIndex) onFinish(errors)
                        checked = false
                        picked = emptyList()
                        position++
                    }
                }
            }
        }
    }
}
