package ru.borizzzru.englishquest

import kotlin.random.Random

data class Word(val english: String, val russian: String, val audio: String)

data class Lesson(
    val id: String,
    val grade: Int,
    val title: String,
    val symbol: String,
    val words: List<Word>,
    val phrase: Word,
)

enum class ExerciseKind { TRANSLATE, LISTEN, ORDER }

data class Exercise(
    val kind: ExerciseKind,
    val word: Word,
    val options: List<String>,
    val correct: List<String>,
) {
    fun accepts(indices: List<Int>): Boolean = indices.map { options[it] } == correct
}

fun parseCourse(lines: Sequence<String>): List<Lesson> {
    val counts = mutableMapOf<Int, Int>()
    return lines.filter { it.isNotBlank() && !it.startsWith("#") }.map { line ->
        val fields = line.split('|')
        require(fields.size == 6)
        val grade = fields[0].toInt()
        val number = counts.getOrDefault(grade, 0) + 1
        counts[grade] = number
        val id = "g${grade}_${number}"
        val words = fields[3].split(';').mapIndexed { index, value ->
            val (english, russian) = value.trim().split('~', limit = 2)
            Word(english, russian, "${id}_${index + 1}")
        }
        require(words.size >= 3)
        Lesson(id, grade, fields[1], fields[2], words, Word(fields[4], fields[5], "${id}_phrase"))
    }.toList()
}

fun exercises(lesson: Lesson, seed: Long): List<Exercise> {
    val random = Random(seed)
    val words = lesson.words.shuffled(random)
    val vocabulary = words.mapIndexed { index, answer ->
        val choices = (words.filter { it != answer }.shuffled(random).take(2) + answer)
            .map { it.russian }.shuffled(random)
        val kind = if (index % 2 == 0) ExerciseKind.TRANSLATE else ExerciseKind.LISTEN
        Exercise(kind, answer, choices, listOf(answer.russian))
    }
    val phrase = lesson.phrase
    val tokens = phrase.english.trimEnd('.', '?', '!').split(' ')
    val shuffled = tokens.shuffled(random)
    val phraseChoices = if (shuffled == tokens) tokens.drop(1) + tokens.first() else shuffled
    return vocabulary + Exercise(ExerciseKind.ORDER, phrase, phraseChoices, tokens)
}
