package ru.borizzzru.englishquest

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Paper = Color(0xFFFFF9ED)
val Ink = Color(0xFF192D25)
val Forest = Color(0xFF174638)
val Leaf = Color(0xFF2E6553)
val Mist = Color(0xFFE6EFDF)
val Honey = Color(0xFFFFD888)
val Sand = Color(0xFFF7E4B9)
val Cream = Color(0xFFFFFDF7)
val Muted = Color(0xFF50635A)
val Line = Color(0xFFE4DFCF)
val SoftRed = Color(0xFFFFE6DC)
val Rust = Color(0xFF8A3523)

@Composable
fun QuestTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Forest, onPrimary = Color.White, primaryContainer = Mist, onPrimaryContainer = Ink,
            secondary = Leaf, secondaryContainer = Mist, onSecondaryContainer = Forest, background = Paper,
            onBackground = Ink, surface = Cream, onSurface = Ink, onSurfaceVariant = Muted,
            outline = Line, outlineVariant = Line, error = Rust, errorContainer = SoftRed, onErrorContainer = Rust,
        ),
        typography = Typography(),
        content = content,
    )
}

@Composable
fun QuestHeader(lesson: Lesson?, onBack: () -> Unit, stars: Int?) {
    Surface(color = Paper) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 64.dp).padding(horizontal = 18.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            if (lesson == null) {
                Box(Modifier.size(36.dp).background(Forest, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                    QuestIcon("book", Honey, Modifier.size(23.dp))
                }
                Text("Английский квест", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                if (stars != null) Text("★ $stars", Modifier.semantics { contentDescription = "Звёзд: $stars" }, color = Forest, fontWeight = FontWeight.Bold)
            } else {
                IconButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = "Назад" }) {
                    QuestIcon("back", Forest, Modifier.size(25.dp))
                }
                Text(lesson.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun QuestNav(destination: String, navigate: (String) -> Unit) {
    BoxWithConstraints {
        val compact = maxWidth < 320.dp || LocalDensity.current.fontScale >= 1.3f
        NavigationBar(containerColor = Cream, tonalElevation = 0.dp) {
            listOf(
                Triple("route", "Карта", "map"),
                Triple("review", if (compact) "Ошибки" else "Повторить", "review"),
                Triple("parents", "Настройки", "shield"),
            ).forEach { (page, name, icon) ->
                    NavigationBarItem(
                        selected = destination == page,
                        onClick = { navigate(page) },
                        icon = { QuestIcon(icon, if (destination == page) Forest else Muted, Modifier.size(22.dp)) },
                        label = {
                            Text(name, textAlign = TextAlign.Center, fontSize = if (compact) 11.sp else 12.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                    )
                }
        }
    }
}

@Composable
fun QuestIcon(name: String, color: Color, modifier: Modifier) {
    Canvas(modifier.clearAndSetSemantics { }) {
        val w = size.width
        val h = size.height
        val stroke = w * .083f
        fun point(x: Float, y: Float) = Offset(w * x, h * y)
        fun line(x: Float, y: Float, x2: Float, y2: Float) =
            drawLine(color, point(x, y), point(x2, y2), stroke, StrokeCap.Round)
        fun outline(vararg points: Pair<Float, Float>) {
            val path = Path().apply {
                moveTo(points.first().first * w, points.first().second * h)
                points.drop(1).forEach { (x, y) -> lineTo(x * w, y * h) }
                close()
            }
            drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        when (name) {
            "book", "map" -> {
                outline(.12f to .24f, .5f to .34f, .87f to .24f, .87f to .75f, .5f to .85f, .12f to .75f)
                line(.5f, .34f, .5f, .85f)
            }
            "shield" -> outline(.5f to .12f, .84f to .24f, .8f to .64f, .5f to .89f, .2f to .64f, .16f to .24f)
            "review" -> {
                drawArc(color, -100f, 290f, false, point(.17f, .17f), Size(w * .66f, h * .66f), style = Stroke(stroke))
                line(.13f, .44f, .14f, .23f)
                line(.13f, .44f, .34f, .39f)
            }
            "back" -> {
                line(.75f, .5f, .25f, .5f)
                line(.25f, .5f, .46f, .3f)
                line(.25f, .5f, .46f, .7f)
            }
            "sound" -> {
                outline(.16f to .39f, .31f to .39f, .55f to .19f, .55f to .81f, .31f to .61f, .16f to .61f)
                drawArc(color, -55f, 110f, false, point(.39f, .27f), Size(w * .43f, h * .46f), style = Stroke(stroke))
            }
        }
    }
}

@Composable
fun QuestTitle(text: String, modifier: Modifier = Modifier, color: Color = Ink) {
    Text(
        text, modifier, color = color, fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 36.sp,
    )
}

@Composable
fun AtlasArt(modifier: Modifier = Modifier) {
    Canvas(modifier.clearAndSetSemantics { }) {
        val w = size.width
        val h = size.height
        fun point(x: Float, y: Float) = Offset(w * x, h * y)
        fun ridge(color: Color, vararg coords: Pair<Float, Float>) {
            val shape = Path().apply {
                moveTo(coords.first().first * w, coords.first().second * h)
                coords.drop(1).forEach { (x, y) -> lineTo(x * w, y * h) }
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(shape, color)
        }
        drawCircle(Honey, h * .18f, point(.7f, .34f))
        drawCircle(Color(0xFFECF5BF), h * .013f, point(.3f, .19f))
        drawCircle(Color(0xFFECF5BF), h * .009f, point(.85f, .19f))
        drawCircle(Color(0xFFECF5BF), h * .01f, point(.94f, .35f))
        ridge(Color(0xFF58856B), 0f to .84f, .18f to .58f, .29f to .62f, .43f to .46f, .61f to .73f, .8f to .5f, 1f to .64f)
        ridge(Color(0xFF37644D), 0f to .78f, .2f to .72f, .4f to .83f, .61f to .61f, .73f to .66f, .9f to .56f, 1f to .68f)
        ridge(Color(0xFF689976), 0f to .94f, .16f to .91f, .3f to .76f, .54f to .87f, .71f to .77f, .88f to .78f, 1f to .7f)
        val road = Path().apply {
            moveTo(w * .25f, h)
            cubicTo(w * .76f, h * .83f, w * .42f, h * .98f, w * .75f, h * .76f)
        }
        drawPath(road, Honey, style = Stroke(h * .022f, cap = StrokeCap.Round))
        listOf(.17f to .81f, .24f to .82f, .82f to .8f, .93f to .76f).forEach { (x, y) ->
            val tree = Path().apply {
                moveTo(w * x, h * (y - .105f))
                lineTo(w * (x + .037f), h * y)
                lineTo(w * (x - .037f), h * y)
                close()
            }
            drawPath(tree, Forest)
        }
        drawRoundRect(Cream, point(.75f, .61f), Size(w * .076f, h * .08f), CornerRadius(h * .01f))
        val roof = Path().apply {
            moveTo(w * .735f, h * .62f)
            lineTo(w * .789f, h * .558f)
            lineTo(w * .84f, h * .62f)
            close()
        }
        drawPath(roof, Color(0xFFBC5F41))
        drawRoundRect(Forest, point(.781f, .65f), Size(w * .02f, h * .044f), CornerRadius(h * .004f))
    }
}
