package ru.borizzzru.englishquest

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val IntListSaver = listSaver<List<Int>, Int>(save = { it }, restore = { it.toList() })

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val preferences = getSharedPreferences("course", MODE_PRIVATE)
        setContent {
            QuestTheme {
                val lifecycle = LocalLifecycleOwner.current.lifecycle
                val audio = remember { LessonAudio(applicationContext) }
                DisposableEffect(lifecycle, audio) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_STOP) audio.stop()
                    }
                    lifecycle.addObserver(observer)
                    onDispose {
                        lifecycle.removeObserver(observer)
                        audio.stop()
                    }
                }
                val snack = remember { SnackbarHostState() }
                val scope = rememberCoroutineScope()
                val lessons by produceState<List<Lesson>?>(null) {
                    value = withContext(Dispatchers.IO) {
                        assets.open("course.txt").bufferedReader().use { parseCourse(it.lineSequence()) }
                    }
                }
                val play: (Word) -> Unit = { word ->
                    scope.launch {
                        if (!audio.play(word.audio)) {
                            snack.showSnackbar("Не удалось воспроизвести запись. Попробуй ещё раз.")
                        }
                    }
                }
                val course = lessons
                if (course == null) {
                    Scaffold(containerColor = Paper) { padding ->
                        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = androidx.compose.ui.Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                } else {
                    QuestApp(course, preferences, play, audio::stop, snack)
                }
            }
        }
    }
}

private class LessonAudio(private val context: android.content.Context) {
    private val clips by lazy {
        context.assets.open("speech/clips.txt").bufferedReader().useLines { lines ->
            lines.associate { line ->
                val (id, pack, offset, length) = line.split('|')
                id to Triple(pack, offset.toLong(), length.toLong())
            }
        }
    }
    private var player: MediaPlayer? = null
    private var request = 0

    suspend fun play(key: String): Boolean {
        stop()
        val currentRequest = request
        val next = MediaPlayer()
        try {
            withContext(Dispatchers.IO) {
                next.setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
                )
                val (pack, offset, length) = clips.getValue(key)
                context.assets.openFd("speech/$pack.pack").use {
                    next.setDataSource(it.fileDescriptor, it.startOffset + offset, length)
                }
                next.prepare()
            }
            if (currentRequest != request) {
                next.release()
                return true
            }
            player = next
            next.setOnCompletionListener { if (player === it) stop() }
            next.start()
            return true
        } catch (cancelled: CancellationException) {
            next.release()
            throw cancelled
        } catch (_: Exception) {
            if (player === next) player = null
            next.release()
            return false
        }
    }

    fun stop() {
        request++
        player?.release()
        player = null
    }
}

@Composable
private fun QuestApp(
    lessons: List<Lesson>,
    preferences: android.content.SharedPreferences,
    play: (Word) -> Unit,
    stopAudio: () -> Unit,
    snack: SnackbarHostState,
) {
    var destination by rememberSaveable { mutableStateOf("route") }
    var grade by rememberSaveable { mutableIntStateOf(preferences.getInt("grade", 2)) }
    var lessonId by rememberSaveable { mutableStateOf("") }
    var session by rememberSaveable { mutableIntStateOf(0) }
    var retry by rememberSaveable(stateSaver = IntListSaver) { mutableStateOf(emptyList()) }
    var revision by remember { mutableIntStateOf(0) }
    val settings = remember(preferences) { PracticeSettings(preferences) }
    val stars = remember(revision, settings) { settings.stars() }
    var activeGame by rememberSaveable { mutableStateOf(Game.Hear.name) }
    val tone = remember { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 32) }.getOrNull() }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(tone, owner) {
        val monitor = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) tone?.stopTone() }
        owner.lifecycle.addObserver(monitor)
        onDispose { owner.lifecycle.removeObserver(monitor); tone?.release() }
    }
    val feedback: (Boolean) -> Unit = { correct ->
        stopAudio()
        if (settings.enabled("sound")) tone?.startTone(if (correct) ToneGenerator.TONE_PROP_ACK else ToneGenerator.TONE_PROP_NACK, 115)
    }
    val completed = remember(revision, lessons) {
        lessons.filter { preferences.getBoolean("done_${it.id}", false) }.map { it.id }.toSet()
    }
    val mistakes = remember(revision, lessons) {
        lessons.associate { lesson ->
            lesson.id to preferences.getStringSet("errors_${lesson.id}", emptySet()).orEmpty()
                .mapNotNull(String::toIntOrNull).sorted()
        }
    }
    val current = lessons.firstOrNull { it.id == lessonId }
    val inLesson = current != null && destination in listOf("study", "quiz", "activities", "game", "writing", "reading")
    val context = androidx.compose.ui.platform.LocalContext.current
    val updates = remember(context) { Updates(context) }
    var updateState by remember(updates) { mutableStateOf(updates.cached()) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(updates) { if (settings.enabled("autoUpdate")) updateState = updates.check() }

    fun go(where: String) {
        stopAudio()
        destination = where
    }

    fun openLesson(lesson: Lesson, errors: List<Int> = emptyList()) {
        lessonId = lesson.id
        retry = errors.toList()
        session++
        go(if (errors.isEmpty()) "study" else "quiz")
    }

    fun goBack() {
        go(when (destination) {
            "game", "writing", "reading" -> "activities"
            "activities" -> "study"
            "quiz" -> if (retry.isEmpty()) "study" else "review"
            else -> "route"
        })
    }
    BackHandler(destination != "route", onBack = ::goBack)

    Scaffold(
        containerColor = Paper,
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            QuestHeader(
                lesson = if (inLesson) current else null,
                onBack = ::goBack,
                stars = if (settings.enabled("stars")) stars else null,
            )
        },
        bottomBar = {
            if (!inLesson) {
                QuestNav(destination, ::go)
            }
        },
    ) { padding ->
        val frame = Modifier.fillMaxSize().padding(padding)
        when {
            destination == "parents" -> ParentPage(frame, updates, updateState, settings, onSettings = { revision++ }) {
                updateState = UpdateState.Checking
                scope.launch { updateState = updates.check(force = true) }
            }
            destination == "review" -> ReviewPage(frame, lessons, mistakes, ::openLesson)
            destination == "study" && current != null -> VocabularyPage(frame, current, settings, play, { go("activities") }) { go("quiz") }
            destination == "activities" && current != null -> TopicActivities(frame, current, settings) { mode ->
                if (mode in listOf("writing", "reading", "quiz")) go(mode) else { activeGame = mode; go("game") }
            }
            destination == "game" && current != null -> key(current.id, activeGame) {
                WordGamePage(frame, current, Game.valueOf(activeGame), settings, play, feedback, { revision++ }) { go("activities") }
            }
            destination == "writing" && current != null -> HandwritingPage(frame, current, settings, play, feedback) { revision++ }
            destination == "reading" && current != null -> ReadingPage(frame, current, settings, play, stopAudio, feedback) { revision++ }
            destination == "quiz" && current != null -> key(current.id, session) {
                QuizPage(frame, current, retry, play, stopAudio, feedback, onFinish = { errors ->
                    preferences.edit {
                        putStringSet("errors_${current.id}", errors.map(Int::toString).toSet())
                        if (retry.isEmpty()) putBoolean("done_${current.id}", true)
                    }
                    if (retry.isEmpty()) {
                        val total = exercises(current, current.id.hashCode().toLong()).size
                        val correct = total - errors.size
                        settings.award("${current.id}_quiz", if (correct == 0) 0 else (3 * correct + total - 1) / total)
                    }
                    revision++
                }, onReview = { openLesson(current, it) }, onExit = {
                    go(if (retry.isEmpty()) "route" else "review")
                })
            }
            else -> RoutePage(frame, lessons.filter { it.grade == grade }, completed, grade, onGrade = {
                grade = it
                preferences.edit { putInt("grade", it) }
            }, onLesson = { openLesson(it) })
        }
    }
}
