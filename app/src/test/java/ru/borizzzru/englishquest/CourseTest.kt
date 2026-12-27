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
    fun everyGradeHasEightPlayableLessonsWithOfflineSpeech() {
        val course = File(assets, "course.txt").useLines { parseCourse(it) }
        assertEquals(mapOf(2 to 8, 3 to 8, 4 to 8), course.groupingBy(Lesson::grade).eachCount())
        assertEquals(course.size, course.map(Lesson::id).toSet().size)

        val speech = File(assets, "speech")
        val expected = course.flatMap { (it.words + it.phrase).map(Word::audio) }.toSet()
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
}
