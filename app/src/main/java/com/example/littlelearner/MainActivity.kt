package com.example.littlelearner

import android.os.Bundle
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlinx.coroutines.coroutineScope
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val Ink = Color(0xFF263746)
private val Cream = Color(0xFFFFFAF1)
private val Coral = Color(0xFFF17B69)
private val Blue = Color(0xFF79B8D2)
private val Green = Color(0xFF8EBF83)
private val Yellow = Color(0xFFF4C65E)
private val Lavender = Color(0xFFB3A0D4)
private const val PRAISE = "Very good. You get a star."
private const val TRY_AGAIN = "Please try again."

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { LittleLearnerApp() }
    }
}

/** Uses the device's installed English voice, preferring a local voice marked female. */
private class TeacherVoice(context: android.content.Context) {
    private var engine: TextToSpeech? = null
    private var ready = false
    private var queuedLine: String? = null

    init {
        engine = TextToSpeech(context.applicationContext) { status ->
            val tts = engine ?: return@TextToSpeech
            if (status == TextToSpeech.SUCCESS) {
                tts.setLanguage(Locale.US)
                val englishVoices = tts.voices.orEmpty().filter { it.locale.language == "en" }
                val localVoices = englishVoices.filterNot { it.isNetworkConnectionRequired }
                val female = localVoices.firstOrNull {
                    it.name.contains("female", true) || it.name.contains("woman", true) ||
                        it.name.contains("sfg", true) || it.name.contains("sfp", true) || it.name.contains("sfs", true)
                }
                val selected: Voice? = female ?: localVoices.firstOrNull()
                if (selected != null) tts.voice = selected
                tts.setSpeechRate(1.0f)
                tts.setPitch(1.24f)
                ready = true
                queuedLine?.let { speak(it) }
                queuedLine = null
            }
        }
    }

    fun speak(line: String) {
        if (!ready) {
            queuedLine = line
            return
        }
        engine?.speak(line, TextToSpeech.QUEUE_FLUSH, null, "teacher-${System.nanoTime()}")
    }

    fun shutdown() {
        engine?.stop()
        engine?.shutdown()
        engine = null
    }
}

private data class GameCard(val title: String, val subtitle: String, val emoji: String, val tint: Color, val id: String)
private data class ProduceItem(val name: String, val isFruit: Boolean, val image: Int, val hint: String)
private data class PictureItem(val name: String, val image: Int)
private data class PuzzleItem(val name: String, val image: Int)
private data class LineDrag(val side: Int, val index: Int, val anchor: Offset, val current: Offset)

private val produce = listOf(
    ProduceItem("banana", true, R.drawable.banana, "It is a long, yellow fruit."),
    ProduceItem("apple", true, R.drawable.apple, "It is round and can be red."),
    ProduceItem("grapes", true, R.drawable.grapes, "Look for a little bunch of fruit."),
    ProduceItem("orange", true, R.drawable.orange, "It is round and orange."),
    ProduceItem("tomato", false, R.drawable.tomato, "It is round and red."),
    ProduceItem("carrot", false, R.drawable.carrot, "It is long and orange."),
    ProduceItem("broccoli", false, R.drawable.broccoli, "It looks like a tiny green tree."),
    ProduceItem("cucumber", false, R.drawable.cucumber, "It is long and green.")
)

private val matchPictures = listOf(
    PictureItem("Banana", R.drawable.banana),
    PictureItem("Apple", R.drawable.apple),
    PictureItem("Cat", R.drawable.cat),
    PictureItem("Dog", R.drawable.dog),
    PictureItem("Tomato", R.drawable.tomato),
    PictureItem("Carrot", R.drawable.carrot)
)
private val lineColors = listOf(Coral, Blue, Green, Lavender, Color(0xFFE0A640), Color(0xFF65A89B))
private val shapeObjects = listOf(
    PuzzleItem("egg", R.drawable.shape_egg),
    PuzzleItem("soccer ball", R.drawable.shape_ball),
    PuzzleItem("traffic cone", R.drawable.shape_cone),
    PuzzleItem("coin", R.drawable.shape_coin),
    PuzzleItem("cube", R.drawable.shape_cube),
    PuzzleItem("triangle roof", R.drawable.shape_triangle_roof)
)
private val shapeNames = listOf("Oval", "Sphere", "Cone", "Circle", "Cube", "Triangle")

private fun playMunchSound(context: android.content.Context) {
    val player = MediaPlayer.create(context.applicationContext, R.raw.munch) ?: return
    player.setVolume(.72f, .72f)
    player.setOnCompletionListener { it.release() }
    player.start()
}

private fun localBounds(coordinates: LayoutCoordinates, boardOrigin: Offset): Rect {
    val root = coordinates.boundsInRoot()
    return Rect(root.left - boardOrigin.x, root.top - boardOrigin.y, root.right - boardOrigin.x, root.bottom - boardOrigin.y)
}

private fun randomizedOrders(size: Int): Pair<List<Int>, List<Int>> {
    val left = (0 until size).shuffled()
    var right = (0 until size).shuffled()
    while (left.indices.any { left[it] == right[it] }) right = (0 until size).shuffled()
    return left to right
}

private fun localCenter(coordinates: LayoutCoordinates, boardOrigin: Offset): Offset {
    val position = coordinates.positionInRoot()
    return Offset(position.x - boardOrigin.x + coordinates.size.width / 2f, position.y - boardOrigin.y + coordinates.size.height / 2f)
}

@Composable
fun LittleLearnerApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val teacher = remember { TeacherVoice(context) }
    DisposableEffect(teacher) { onDispose { teacher.shutdown() } }
    var game by remember { mutableStateOf<String?>(null) }
    MaterialTheme(colorScheme = lightColorScheme(primary = Coral, background = Cream, surface = Cream)) {
        Surface(Modifier.fillMaxSize(), color = Cream) {
            when (game) {
                "colours" -> ColourGame(onBack = { game = null }, teacher = teacher::speak)
                "counting" -> CountingGame(onBack = { game = null }, teacher = teacher::speak)
                "shapes" -> ShapeGame(onBack = { game = null }, teacher = teacher::speak)
                "animals" -> AnimalGame(onBack = { game = null }, teacher = teacher::speak)
                "produce" -> ProduceGame(onBack = { game = null }, teacher = teacher::speak)
                "match" -> MatchGame(onBack = { game = null }, teacher = teacher::speak)
                else -> HomeScreen(onPlay = { game = it }, teacher = teacher::speak)
            }
        }
    }
}

@Composable
private fun HomeScreen(onPlay: (String) -> Unit, teacher: (String) -> Unit) {
    val games = listOf(
        GameCard("Colours", "Find a colour", "🎨", Color(0xFFFFE7DF), "colours"),
        GameCard("Counting", "Count 1 to 5", "⭐", Color(0xFFFFF0C9), "counting"),
        GameCard("Shapes", "Drag each object to its shape", "🔺", Color(0xFFE5F1E0), "shapes"),
        GameCard("Animals", "Who says moo?", "🐱", Color(0xFFE4F1F6), "animals"),
        GameCard("Fruits & Veg", "Find it for the cow", "🍎", Color(0xFFECE5F5), "produce"),
        GameCard("Match", "Match the pictures", "🧩", Color(0xFFFFEAC4), "match")
    )
    LaunchedEffect(Unit) { teacher("Hello, little explorer! What would you like to play?") }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) { Text("☀️", fontSize = 26.sp) }
            Spacer(Modifier.width(11.dp))
            Column {
                Text("Little Learner", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
                Text("A happy place to play", fontSize = 13.sp, color = Ink.copy(alpha = .65f))
            }
            Spacer(Modifier.weight(1f))
            Text("🌼", fontSize = 30.sp)
        }
        Spacer(Modifier.height(24.dp))
        Column(Modifier.fillMaxWidth().background(Color(0xFFFFE8A9), RoundedCornerShape(28.dp)).padding(21.dp)) {
            Text("Hello, little explorer!", fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
            Spacer(Modifier.height(5.dp))
            Text("What shall we play today?", fontSize = 16.sp, color = Ink.copy(alpha = .78f))
            Spacer(Modifier.height(14.dp))
            Text("CHOOSE A GAME", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink.copy(alpha = .55f), letterSpacing = 1.5.sp)
        }
        Spacer(Modifier.height(18.dp))
        Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
            games.chunked(2).forEach { rowGames ->
                Row(horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                    rowGames.forEach { item -> GameTile(item, Modifier.weight(1f)) { onPlay(item.id) } }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(20.dp)).padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("💛", fontSize = 24.sp)
            Spacer(Modifier.width(10.dp))
            Column {
                Text("A little play goes a long way", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text("Play together, and take breaks.", fontSize = 12.sp, color = Ink.copy(alpha = .65f))
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("Made for curious little minds", fontSize = 12.sp, color = Ink.copy(alpha = .48f))
    }
}

@Composable
private fun GameTile(game: GameCard, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.shadow(2.dp, RoundedCornerShape(24.dp)).background(game.tint, RoundedCornerShape(24.dp))
            .clickable(onClick = onClick).padding(14.dp).heightIn(min = 126.dp),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(Modifier.size(48.dp).background(Color.White.copy(alpha = .8f), CircleShape), contentAlignment = Alignment.Center) { Text(game.emoji, fontSize = 27.sp) }
        Column {
            Text(game.title, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
            Text(game.subtitle, fontSize = 11.sp, color = Ink.copy(alpha = .7f))
        }
    }
}

@Composable
private fun GameScreen(
    title: String,
    prompt: String,
    onBack: () -> Unit,
    teacher: (String) -> Unit,
    subtext: String = "Tap your answer",
    content: @Composable ColumnScope.() -> Unit
) {
    LaunchedEffect(prompt) { teacher(prompt) }
    var interactionVersion by remember { mutableIntStateOf(0) }
    LaunchedEffect(prompt, interactionVersion) {
        delay(10_000)
        while (true) {
            teacher(prompt)
            delay(10_000)
        }
    }
    Column(
        Modifier.fillMaxSize()
            .pointerInput(prompt) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    interactionVersion++
                }
            }
            .verticalScroll(rememberScrollState()).padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("‹", fontSize = 36.sp, color = Ink, modifier = Modifier.clickable(onClick = onBack).padding(horizontal = 9.dp))
            Text(title, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
            Spacer(Modifier.weight(1f))
            Text("🔊", fontSize = 22.sp, modifier = Modifier.clickable { teacher(prompt) }.padding(8.dp))
        }
        Spacer(Modifier.height(17.dp))
        Text(prompt, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, color = Ink, textAlign = TextAlign.Center, lineHeight = 32.sp)
        Spacer(Modifier.height(5.dp))
        Text(subtext, fontSize = 14.sp, color = Ink.copy(alpha = .6f))
        Spacer(Modifier.height(18.dp))
        content()
    }
}

@Composable
private fun AnswerFeedback(message: String, correct: Boolean, hint: String? = null) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = if (correct) Color(0xFF39834C) else Ink.copy(alpha = .78f), textAlign = TextAlign.Center)
        if (hint != null) {
            Spacer(Modifier.height(5.dp))
            Text("Hint: $hint", fontSize = 15.sp, color = Color(0xFF66558B), textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun NextButton(label: String, onClick: () -> Unit) {
    Button(onClick = onClick, shape = RoundedCornerShape(18.dp), colors = ButtonDefaults.buttonColors(containerColor = Coral), contentPadding = PaddingValues(horizontal = 27.dp, vertical = 13.dp)) {
        Text(label, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ColourGame(onBack: () -> Unit, teacher: (String) -> Unit) {
    val rounds = listOf(
        Triple("blue", Blue, listOf(Yellow, Blue, Green)),
        Triple("red", Coral, listOf(Lavender, Coral, Blue)),
        Triple("yellow", Yellow, listOf(Green, Yellow, Coral))
    )
    var round by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<Boolean?>(null) }
    var mistakes by remember { mutableIntStateOf(0) }
    var hint by remember { mutableStateOf(false) }
    val item = rounds[round % rounds.size]
    GameScreen("Colours", "Can you find ${item.first}?", onBack, teacher) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            item.third.forEach { color ->
                Box(Modifier.size(88.dp).background(Color.White, CircleShape).padding(8.dp).background(color, CircleShape)
                    .clickable(enabled = result != true) {
                        if (color == item.second) { result = true; mistakes = 0; hint = false; teacher(PRAISE) }
                        else {
                            result = false
                            mistakes++
                            teacher(if (mistakes == 3) "$TRY_AGAIN Hint: look for the ${item.first} circle." else TRY_AGAIN)
                            if (mistakes == 3) hint = true
                        }
                    })
            }
        }
        Spacer(Modifier.height(25.dp))
        result?.let { AnswerFeedback(if (it) PRAISE else TRY_AGAIN, it, if (hint) "Look for the ${item.first} circle." else null) }
        if (result == true) { Spacer(Modifier.height(14.dp)); NextButton("Next colour") { round++; result = null } }
    }
}

@Composable
private fun CountingGame(onBack: () -> Unit, teacher: (String) -> Unit) {
    var number by remember { mutableIntStateOf(1) }
    var result by remember { mutableStateOf<Boolean?>(null) }
    var mistakes by remember { mutableIntStateOf(0) }
    var hint by remember { mutableStateOf(false) }
    GameScreen("Counting", "How many stars?", onBack, teacher) {
        Text("⭐ ".repeat(number).trim(), fontSize = 38.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(21.dp))
        (1..5).chunked(3).forEach { choices ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                choices.forEach { choice ->
                    Box(Modifier.size(68.dp).background(Color(0xFFFFF0C9), RoundedCornerShape(21.dp))
                        .clickable(enabled = result != true) {
                            if (choice == number) { result = true; mistakes = 0; hint = false; teacher(PRAISE) }
                            else {
                                result = false
                                mistakes++
                                teacher(if (mistakes == 3) "$TRY_AGAIN Hint: count each star slowly." else TRY_AGAIN)
                                if (mistakes == 3) hint = true
                            }
                        }, contentAlignment = Alignment.Center) { Text("$choice", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Ink) }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        result?.let { AnswerFeedback(if (it) PRAISE else TRY_AGAIN, it, if (hint) "Count each star slowly." else null) }
        if (result == true) { Spacer(Modifier.height(13.dp)); NextButton("Count again") { number = if (number == 5) 1 else number + 1; result = null } }
    }
}

@Composable
private fun ShapeGame(onBack: () -> Unit, teacher: (String) -> Unit) {
    val matched = remember { mutableStateMapOf<Int, Int>() }
    var orders by remember { mutableStateOf(randomizedOrders(shapeObjects.size)) }
    val objectOrder = orders.first
    val shapeOrder = orders.second
    var mistakes by remember { mutableIntStateOf(0) }
    var hint by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var drag by remember { mutableStateOf<LineDrag?>(null) }
    var boardOrigin by remember { mutableStateOf(Offset.Zero) }
    val objectRects = remember { mutableStateMapOf<Int, Rect>() }
    val shapeRects = remember { mutableStateMapOf<Int, Rect>() }
    val objectCenters = remember { mutableStateMapOf<Int, Offset>() }
    val shapeCenters = remember { mutableStateMapOf<Int, Offset>() }
    val completed = matched.size == shapeObjects.size
    GameScreen("Shapes", "Can you match the shapes? Drag each object to its shape.", onBack, teacher, "Drag each object onto its shape") {
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(516.dp).onGloballyPositioned { boardOrigin = it.positionInRoot() }
        ) {
            Column {
                shapeObjects.forEachIndexed { index, item ->
                    Row(Modifier.fillMaxWidth().height(86.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.weight(1f).fillMaxHeight().onGloballyPositioned { objectRects[index] = localBounds(it, boardOrigin) },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(Modifier.widthIn(max = 126.dp).fillMaxHeight().background(Color.White, RoundedCornerShape(19.dp)).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                val objectIndex = objectOrder[index]
                                val displayedItem = shapeObjects[objectIndex]
                                Image(painterResource(displayedItem.image), contentDescription = displayedItem.name, modifier = Modifier.size(58.dp).onGloballyPositioned { objectCenters[index] = localCenter(it, boardOrigin) }, contentScale = ContentScale.Fit)
                                Text(displayedItem.name, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
                            }
                        }
                        Box(
                            Modifier.weight(1f).fillMaxHeight().onGloballyPositioned { shapeRects[index] = localBounds(it, boardOrigin) },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(Modifier.widthIn(max = 126.dp).fillMaxHeight().background(Color(0xFFEAF4E7), RoundedCornerShape(19.dp)).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                val shapeIndex = shapeOrder[index]
                                ShapeGlyph(shapeNames[shapeIndex], Modifier.size(52.dp)) { shapeCenters[index] = localCenter(it, boardOrigin) }
                                Text(shapeNames[shapeIndex], fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                            }
                        }
                    }
                }
            }
            Canvas(Modifier.fillMaxSize().zIndex(2f).pointerInput(matched.size, mistakes, boardOrigin) {
                detectDragGestures(
                    onDragStart = { point ->
                        val left = objectRects.entries.firstOrNull { it.value.contains(point) && it.key !in matched.keys }
                        val right = shapeRects.entries.firstOrNull { it.value.contains(point) && it.key !in matched.values }
                        if (left != null) {
                            objectCenters[left.key]?.let { drag = LineDrag(0, left.key, it, point) }
                        } else if (right != null) {
                            shapeCenters[right.key]?.let { drag = LineDrag(1, right.key, it, point) }
                        }
                    },
                    onDrag = { change, delta ->
                        drag = drag?.let { it.copy(current = it.current + delta) }
                        change.consume()
                    },
                    onDragEnd = {
                        val path = drag
                        if (path != null) {
                            val dropRects = if (path.side == 0) shapeRects else objectRects
                            val target = dropRects.entries.firstOrNull { it.value.contains(path.current) }?.key
                            val objectRow = if (path.side == 0) path.index else target
                            val shapeRow = if (path.side == 0) target else path.index
                            val correct = objectRow != null && shapeRow != null && objectOrder[objectRow] == shapeOrder[shapeRow]
                            if (objectRow != null && shapeRow != null && correct) {
                                matched[objectRow] = shapeRow
                                mistakes = 0
                                hint = false
                                message = if (matched.size == shapeObjects.size) "$PRAISE All six matched!" else PRAISE
                                teacher(message)
                            } else {
                                mistakes++
                                val clue = if (path.side == 0) {
                                    "Try the ${shapeNames[objectOrder[path.index]].lowercase()} shape."
                                } else {
                                    "Try the ${shapeObjects[shapeOrder[path.index]].name}."
                                }
                                message = if (mistakes >= 3) "$TRY_AGAIN Hint: $clue" else TRY_AGAIN
                                if (mistakes >= 3) hint = true
                                teacher(message)
                            }
                        }
                        drag = null
                    },
                    onDragCancel = { drag = null }
                )
            }) {
                matched.forEach { (objectIndex, shapeIndex) ->
                    val start = objectCenters[objectIndex] ?: return@forEach
                    val end = shapeCenters[shapeIndex] ?: return@forEach
                    drawLine(lineColors[objectIndex], start, end, strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
                    drawCircle(lineColors[objectIndex], radius = 6.dp.toPx(), center = start)
                    drawCircle(lineColors[objectIndex], radius = 6.dp.toPx(), center = end)
                }
                drag?.let { path ->
                    drawLine(Color(0xFF7B6AA8), path.anchor, path.current, strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
                    drawCircle(Color(0xFF7B6AA8), radius = 6.dp.toPx(), center = path.current)
                }
            }
        }
        if (message.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            AnswerFeedback(message, correct = message.contains("Very good"), hint = if (hint) message.substringAfter("Hint: ", "") else null)
        }
        if (completed) {
            Spacer(Modifier.height(8.dp))
            NextButton("Play again") { matched.clear(); orders = randomizedOrders(shapeObjects.size); mistakes = 0; hint = false; message = "" }
        }
    }
}

@Composable
private fun ShapeGlyph(name: String, modifier: Modifier = Modifier, onPositioned: (LayoutCoordinates) -> Unit = {}) {
    val color = when (name) {
        "Oval" -> Green
        "Sphere" -> Coral
        "Cone" -> Coral
        "Circle" -> Yellow
        "Cube" -> Blue
        else -> Lavender
    }
    Canvas(modifier.onGloballyPositioned(onPositioned)) {
        val w = size.width
        val h = size.height
        val center = Offset(w / 2f, h / 2f)
        when (name) {
            "Oval" -> drawOval(color, topLeft = Offset(w * .12f, h * .22f), size = androidx.compose.ui.geometry.Size(w * .76f, h * .56f))
            "Sphere" -> drawCircle(Brush.radialGradient(listOf(Color.White, Coral, Color(0xFFB74F43)), center = Offset(w * .34f, h * .3f), radius = w * .85f), radius = w * .36f, center = center)
            "Cone" -> {
                val p = Path().apply { moveTo(w * .5f, h * .1f); lineTo(w * .88f, h * .86f); lineTo(w * .12f, h * .86f); close() }
                drawPath(p, color)
                drawLine(Color.White, Offset(w * .29f, h * .57f), Offset(w * .71f, h * .57f), strokeWidth = h * .1f)
            }
            "Circle" -> drawCircle(color, radius = w * .34f, center = center)
            "Cube" -> {
                val top = Path().apply { moveTo(w*.5f,h*.12f); lineTo(w*.88f,h*.32f); lineTo(w*.5f,h*.52f); lineTo(w*.12f,h*.32f); close() }
                val left = Path().apply { moveTo(w*.12f,h*.32f); lineTo(w*.5f,h*.52f); lineTo(w*.5f,h*.91f); lineTo(w*.12f,h*.71f); close() }
                val right = Path().apply { moveTo(w*.5f,h*.52f); lineTo(w*.88f,h*.32f); lineTo(w*.88f,h*.71f); lineTo(w*.5f,h*.91f); close() }
                drawPath(left, Color(0xFF5B92B4)); drawPath(right, Color(0xFF397494)); drawPath(top, Color(0xFF99CCE2))
            }
            else -> {
                val p = Path().apply { moveTo(w*.5f,h*.12f); lineTo(w*.9f,h*.84f); lineTo(w*.1f,h*.84f); close() }
                drawPath(p, color)
            }
        }
    }
}

@Composable
private fun AnimalGame(onBack: () -> Unit, teacher: (String) -> Unit) {
    val animals = listOf(
        Triple("cat", R.drawable.cat, "Which animal says meow?"),
        Triple("dog", R.drawable.dog, "Which animal says woof?"),
        Triple("cow", R.drawable.cow, "Which animal says moo?")
    )
    var round by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<Boolean?>(null) }
    var mistakes by remember { mutableIntStateOf(0) }
    var hint by remember { mutableStateOf(false) }
    val target = round % animals.size
    GameScreen("Animals", animals[target].third, onBack, teacher, "Tap the animal") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            animals.forEachIndexed { index, animal ->
                Column(Modifier.weight(1f).heightIn(min = 132.dp).background(Color(0xFFE4F1F6), RoundedCornerShape(22.dp))
                    .clickable(enabled = result != true) {
                        if (index == target) { result = true; mistakes = 0; hint = false; teacher(PRAISE) }
                        else {
                            result = false
                            mistakes++
                            teacher(if (mistakes == 3) "$TRY_AGAIN Hint: listen to the animal sound." else TRY_AGAIN)
                            if (mistakes == 3) hint = true
                        }
                    }.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Image(painterResource(animal.second), contentDescription = animal.first, modifier = Modifier.fillMaxWidth().height(86.dp), contentScale = ContentScale.Fit)
                    Text(animal.first.replaceFirstChar { it.uppercase() }, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink)
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        result?.let { AnswerFeedback(if (it) PRAISE else TRY_AGAIN, it, if (hint) "Listen to the animal sound." else null) }
        if (result == true) { Spacer(Modifier.height(14.dp)); NextButton("Meet another") { round++; result = null } }
    }
}

@Composable
private fun ProduceGame(onBack: () -> Unit, teacher: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var index by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<Boolean?>(null) }
    var mistakes by remember { mutableIntStateOf(0) }
    var hint by remember { mutableStateOf(false) }
    var boardOrigin by remember { mutableStateOf(Offset.Zero) }
    var cowMouth by remember { mutableStateOf<Offset?>(null) }
    val objectCenters = remember { mutableStateMapOf<String, Offset>() }
    val flightX = remember { Animatable(0f) }
    val flightY = remember { Animatable(0f) }
    var flying by remember { mutableStateOf(false) }
    var flyingItem by remember { mutableStateOf<ProduceItem?>(null) }
    val target = produce[index % produce.size]
    val isEating = result == true
    GameScreen("Fruits & Veg", "Can you find the ${target.name}?", onBack, teacher, "Tap the picture the teacher names") {
        BoxWithConstraints(Modifier.fillMaxWidth().height(590.dp).onGloballyPositioned { boardOrigin = it.positionInRoot() }) {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Row(Modifier.fillMaxWidth().height(125.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isEating) "Munch, munch!" else "Help me find it!", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Green, modifier = Modifier.weight(1f))
                    Box(
                        Modifier.width(126.dp).fillMaxHeight().onGloballyPositioned {
                            val box = localBounds(it, boardOrigin)
                            cowMouth = Offset(box.center.x, box.top + box.height * .36f)
                        },
                        contentAlignment = Alignment.Center
                    ) {
                        val cowScale by animateFloatAsState(if (isEating) 1.1f else 1f, tween(250), label = "cow-munch")
                        Image(painterResource(R.drawable.cow), contentDescription = "Cow", modifier = Modifier.size(120.dp).scale(cowScale), contentScale = ContentScale.Fit)
                        if (isEating) Text("😋", fontSize = 25.sp, modifier = Modifier.align(Alignment.TopEnd))
                    }
                }
                produce.chunked(2).forEach { rowItems ->
                    Row(Modifier.fillMaxWidth().height(103.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        rowItems.forEach { item ->
                            Box(
                                Modifier.weight(1f).fillMaxHeight().onGloballyPositioned { objectCenters[item.name] = localBounds(it, boardOrigin).center }
                                    .background(Color.White, RoundedCornerShape(20.dp))
                                    .clickable(enabled = result != true) {
                                        selected = item.name
                                        if (item.name == target.name) {
                                            result = true
                                            mistakes = 0
                                            hint = false
                                            teacher(PRAISE)
                                            val from = objectCenters[item.name]
                                            val to = cowMouth
                                            scope.launch {
                                                if (from != null && to != null) {
                                                    flightX.snapTo(from.x)
                                                    flightY.snapTo(from.y)
                                                    flyingItem = item
                                                    flying = true
                                                    coroutineScope {
                                                        launch { flightX.animateTo(to.x, tween(900, easing = FastOutSlowInEasing)) }
                                                        launch { flightY.animateTo(to.y, tween(900, easing = FastOutSlowInEasing)) }
                                                    }
                                                }
                                                playMunchSound(context)
                                                delay(550)
                                                flying = false
                                                flyingItem = null
                                                index = (index + 1) % produce.size
                                                selected = null
                                                result = null
                                                mistakes = 0
                                                hint = false
                                            }
                                        } else {
                                            result = false
                                            mistakes++
                                            teacher(if (mistakes == 3) "$TRY_AGAIN Hint: ${target.hint}" else TRY_AGAIN)
                                            if (mistakes == 3) hint = true
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                val itemScale by animateFloatAsState(
                                    targetValue = if (selected == item.name && flying) 0f else 1f,
                                    animationSpec = tween(250),
                                    label = "eat-${item.name}"
                                )
                                Image(painterResource(item.image), contentDescription = item.name, modifier = Modifier.fillMaxSize().padding(4.dp).scale(itemScale).alpha(itemScale), contentScale = ContentScale.Fit)
                            }
                        }
                    }
                }
            }
            if (flying && flyingItem != null) {
                Image(
                    painterResource(flyingItem!!.image),
                    contentDescription = "Food flying to the cow",
                    modifier = Modifier.offset {
                        val half = 42.dp.roundToPx()
                        androidx.compose.ui.unit.IntOffset(flightX.value.roundToInt() - half, flightY.value.roundToInt() - half)
                    }.size(84.dp).zIndex(4f),
                    contentScale = ContentScale.Fit
                )
            }
        }
        Spacer(Modifier.height(15.dp))
        result?.let { if (!it) AnswerFeedback(TRY_AGAIN, false, if (hint) target.hint else null) else Text("Yum! Munch, munch! 🐮⭐", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Green) }
    }
}

@Composable
private fun MatchGame(onBack: () -> Unit, teacher: (String) -> Unit) {
    val matched = remember { mutableStateMapOf<Int, Int>() }
    var orders by remember { mutableStateOf(randomizedOrders(matchPictures.size)) }
    val leftOrder = orders.first
    val rightOrder = orders.second
    var mistakes by remember { mutableIntStateOf(0) }
    var hint by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var drag by remember { mutableStateOf<LineDrag?>(null) }
    var boardOrigin by remember { mutableStateOf(Offset.Zero) }
    val leftRects = remember { mutableStateMapOf<Int, Rect>() }
    val rightRects = remember { mutableStateMapOf<Int, Rect>() }
    val leftCenters = remember { mutableStateMapOf<Int, Offset>() }
    val rightCenters = remember { mutableStateMapOf<Int, Offset>() }
    val completed = matched.size == matchPictures.size

    GameScreen("Match", "Can you match the pictures?", onBack, teacher, "Drag a line from one picture to its match") {
        BoxWithConstraints(Modifier.fillMaxWidth().height(528.dp).onGloballyPositioned { boardOrigin = it.positionInRoot() }) {
            Column {
                matchPictures.forEachIndexed { rowIndex, item ->
                    Row(Modifier.fillMaxWidth().height(88.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.weight(1f).fillMaxHeight().onGloballyPositioned { leftRects[rowIndex] = localBounds(it, boardOrigin) },
                            contentAlignment = Alignment.Center
                        ) {
                            MatchPicture(
                                matchPictures[leftOrder[rowIndex]], completed = rowIndex in matched.keys,
                                onImagePositioned = { leftCenters[rowIndex] = localCenter(it, boardOrigin) }
                            )
                        }
                        Box(
                            Modifier.weight(1f).fillMaxHeight().onGloballyPositioned { rightRects[rowIndex] = localBounds(it, boardOrigin) },
                            contentAlignment = Alignment.Center
                        ) {
                            MatchPicture(
                                matchPictures[rightOrder[rowIndex]], completed = rowIndex in matched.values,
                                onImagePositioned = { rightCenters[rowIndex] = localCenter(it, boardOrigin) }
                            )
                        }
                    }
                }
            }
            Canvas(Modifier.fillMaxSize().zIndex(2f).pointerInput(matched.size, mistakes, boardOrigin) {
                detectDragGestures(
                    onDragStart = { point ->
                        val left = leftRects.entries.firstOrNull { it.value.contains(point) && it.key !in matched.keys }
                        val right = rightRects.entries.firstOrNull { it.value.contains(point) && it.key !in matched.values }
                        if (left != null) {
                            leftCenters[left.key]?.let { drag = LineDrag(0, left.key, it, point) }
                        } else if (right != null) {
                            rightCenters[right.key]?.let { drag = LineDrag(1, right.key, it, point) }
                        }
                    },
                    onDrag = { change, delta ->
                        drag = drag?.let { it.copy(current = it.current + delta) }
                        change.consume()
                    },
                    onDragEnd = {
                        val path = drag
                        if (path != null) {
                            val otherRects = if (path.side == 0) rightRects else leftRects
                            val target = otherRects.entries.firstOrNull { it.value.contains(path.current) }?.key
                            val leftRow = if (path.side == 0) path.index else target
                            val rightRow = if (path.side == 0) target else path.index
                            val matchIsCorrect = leftRow != null && rightRow != null && leftOrder[leftRow] == rightOrder[rightRow]
                            if (leftRow != null && rightRow != null && matchIsCorrect) {
                                matched[leftRow] = rightRow
                                mistakes = 0
                                hint = false
                                message = if (matched.size == matchPictures.size) "$PRAISE All six matched!" else PRAISE
                                teacher(message)
                            } else {
                                mistakes++
                                message = if (mistakes >= 3) "$TRY_AGAIN Hint: drag the line to the same picture." else TRY_AGAIN
                                if (mistakes >= 3) hint = true
                                teacher(message)
                            }
                        }
                        drag = null
                    },
                    onDragCancel = { drag = null }
                )
            }) {
                matched.forEach { (leftIndex, rightIndex) ->
                    val start = leftCenters[leftIndex] ?: return@forEach
                    val end = rightCenters[rightIndex] ?: return@forEach
                    drawLine(lineColors[leftIndex], start, end, strokeWidth = 6.dp.toPx(), cap = StrokeCap.Round)
                    drawCircle(lineColors[leftIndex], radius = 7.dp.toPx(), center = start)
                    drawCircle(lineColors[leftIndex], radius = 7.dp.toPx(), center = end)
                }
                drag?.let { path ->
                    drawLine(Color(0xFF7363A3), path.anchor, path.current, strokeWidth = 6.dp.toPx(), cap = StrokeCap.Round)
                    drawCircle(Color(0xFF7363A3), radius = 7.dp.toPx(), center = path.current)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (message.isNotEmpty()) {
            AnswerFeedback(message, correct = message.contains("Very good") || completed, hint = if (hint) "Look for the same picture." else null)
        }
        Spacer(Modifier.height(8.dp))
        if (completed) NextButton("Play again") {
            matched.clear()
            orders = randomizedOrders(matchPictures.size)
            mistakes = 0
            hint = false
            message = ""
        }
    }
}

@Composable
private fun MatchPicture(item: PictureItem, completed: Boolean, onImagePositioned: (LayoutCoordinates) -> Unit) {
    Column(
        Modifier.widthIn(max = 142.dp).fillMaxHeight().background(
            color = if (completed) Color(0xFFE4F1E6) else Color.White,
            shape = RoundedCornerShape(18.dp)
        ).padding(3.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(painterResource(item.image), contentDescription = item.name, modifier = Modifier.size(68.dp).onGloballyPositioned(onImagePositioned), contentScale = ContentScale.Fit)
        Text(item.name, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
    }
}
