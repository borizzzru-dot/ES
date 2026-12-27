package ru.borizzzru.englishquest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

class CourseTest {
    private val assets = File("src/main/assets")

    @Test
    fun everyGradeHasTwelvePlayableLessonsWithOfflineSpeech() {
        val course = File(assets, "course.txt").useLines { parseCourse(it) }
        assertEquals(mapOf(2 to 12, 3 to 12, 4 to 12), course.groupingBy(Lesson::grade).eachCount())
        assertEquals(course.size, course.map(Lesson::id).toSet().size)

        val speech = File(assets, "speech")
        val lessonClips = course.flatMap { (it.words + it.phrase).map(Word::audio) }.toSet()
        val expected = lessonClips + lessonClips.map { "${it}_ru" } + ('a'..'z').map { "letter_$it" }
        val transcribed = File(assets, "pronunciation.tsv").readLines().associate { it.substringBefore('\t') to it.substringAfter('\t') }
        assertEquals(lessonClips, transcribed.keys)
        assertTrue(transcribed.values.all { it.isNotBlank() && "undefined" !in it })
        val found = mutableSetOf<String>()
        File(speech, "clips.txt").forEachLine { line ->
            val (id, pack, offsetValue, sizeValue) = line.split('|')
            assertTrue(found.add(id))
            val offset = offsetValue.toLong()
            val size = sizeValue.toLong()
            RandomAccessFile(File(speech, "$pack.pack"), "r").use {
                assertTrue(offset >= 0 && size > 4 && offset + size <= it.length())
                it.seek(offset)
                assertEquals(0x4f676753, it.readInt())
            }
        }
        assertEquals(expected, found)

        course.forEach { lesson ->
            Game.entries.forEach { game ->
                val rounds = wordRounds(lesson, game)
                assertEquals(lesson.words.toSet(), rounds.map(WordRound::word).toSet())
                rounds.forEach { round ->
                    val indices = round.choices.indices.toMutableList()
                    val answer = round.solution.map { token ->
                        indices.first { round.choices[it] == token }.also { indices.remove(it) }
                    }
                    assertTrue(round.correct(answer))
                    assertFalse(round.correct(emptyList()))
                }
            }
            val questions = exercises(lesson, 42L)
            assertEquals(ExerciseKind.entries.toSet(), questions.map(Exercise::kind).toSet())
            questions.forEach { question ->
                val unused = question.options.indices.toMutableList()
                val correct = question.correct.map { token ->
                    unused.first { question.options[it] == token }.also { unused.remove(it) }
                }
                assertTrue(question.accepts(correct))
                assertFalse(question.accepts(emptyList()))
                if (question.kind != ExerciseKind.ORDER) {
                    assertEquals(3, question.options.toSet().size)
                    assertFalse(question.accepts(listOf(unused.first())))
                }
            }
        }
    }

    @Test
    fun recognitionAcceptsWholeWordsAndLetterNames() {
        assertTrue(matchesReading("living room", listOf("Living room.")))
        assertTrue(matchesReading("B", listOf("bee")))
        assertFalse(matchesReading("cat", listOf("cats", "cat food")))
        assertFalse(matchesReading("A", emptyList()))
    }
}
