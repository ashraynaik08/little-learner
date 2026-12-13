package com.example.littlelearner

import android.os.Bundle
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.speech.tts.UtteranceProgressListener
import android.os.Handler
import android.os.Looper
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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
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
import androidx.compose.ui.graphics.nativeCanvas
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
    private val mainHandler = Handler(Looper.getMainLooper())
    private val queuedLines = mutableListOf<Pair<String, () -> Unit>>()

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
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) { utteranceId?.let { callbacks.remove(it) }?.let { mainHandler.post(it) } }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { utteranceId?.let { callbacks.remove(it) }?.let { mainHandler.post(it) } }
                })
                queuedLines.toList().also { queuedLines.clear() }.forEach { (line, done) -> speak(line, done) }
            }
        }
    }

    private val callbacks = mutableMapOf<String, () -> Unit>()

    fun speak(line: String, onDone: () -> Unit = {}) {
        if (!ready) {
            queuedLines.add(line to onDone)
            return
        }
        val id = "teacher-${System.nanoTime()}"
        callbacks[id] = onDone
        engine?.speak(line, TextToSpeech.QUEUE_ADD, null, id)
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
private data class ShapePage(val objects: List<PuzzleItem>, val shapes: List<String>)
private data class ColourItem(val colour: String, val objectName: String, val image: Int)
private data class ImageMatchItem(val key: String, val label: String, val image: Int)
private data class ImageMatchPage(val left: List<ImageMatchItem>, val right: List<ImageMatchItem>)
private data class WritingStroke(val points: List<Offset>)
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
private val shapePages = listOf(
    ShapePage(
        listOf(
            PuzzleItem("egg", R.drawable.shape_egg),
            PuzzleItem("soccer ball", R.drawable.shape_ball),
            PuzzleItem("traffic cone", R.drawable.shape_cone),
            PuzzleItem("coin", R.drawable.shape_coin),
            PuzzleItem("cube", R.drawable.shape_cube),
            PuzzleItem("triangle roof", R.drawable.shape_triangle_roof)
        ),
        listOf("Oval", "Sphere", "Cone", "Circle", "Cube", "Triangle")
    ),
    ShapePage(
        listOf(
            PuzzleItem("croissant", R.drawable.shape_crescent),
            PuzzleItem("heart balloon", R.drawable.shape_heart),
            PuzzleItem("diamond", R.drawable.shape_diamond),
            PuzzleItem("star", R.drawable.shape_star),
            PuzzleItem("family photo", R.drawable.shape_square),
            PuzzleItem("door", R.drawable.shape_rectangle)
        ),
        listOf("Crescent", "Heart", "Diamond", "Star", "Square", "Rectangle")
    ),
    ShapePage(
        listOf(
            PuzzleItem("car wheel", R.drawable.shape_matching_wheel),
            PuzzleItem("watermelon", R.drawable.shape_matching_watermelon),
            PuzzleItem("chessboard", R.drawable.shape_matching_chessboard),
            PuzzleItem("starfish", R.drawable.shape_matching_starfish),
            PuzzleItem("brick", R.drawable.shape_matching_brick)
        ),
        listOf("Circle", "Triangle", "Square", "Star", "Rectangle")
    )
)
private val colourPages = listOf(
    listOf(
        ColourItem("black", "camera", R.drawable.color_black),
        ColourItem("blue", "teapot", R.drawable.color_blue),
        ColourItem("brown", "basket", R.drawable.color_brown),
        ColourItem("gold", "crown", R.drawable.color_gold),
        ColourItem("green", "chair", R.drawable.color_green),
        ColourItem("white", "refrigerator", R.drawable.color_white)
    ),
    listOf(
        ColourItem("pink", "cushions", R.drawable.color_pink),
        ColourItem("purple", "backpack", R.drawable.color_purple),
        ColourItem("orange", "airplane", R.drawable.color_orange),
        ColourItem("yellow", "scarf", R.drawable.color_yellow),
        ColourItem("gray", "computer mouse", R.drawable.color_grey),
        ColourItem("red", "telephone", R.drawable.color_red)
    )
)
private val colourPageThree = ImageMatchPage(
    left = listOf(
        ImageMatchItem("orange", "Orange crayon", R.drawable.color3_crayon_orange),
        ImageMatchItem("pink", "Pink crayon", R.drawable.color3_crayon_pink),
        ImageMatchItem("blue", "Blue crayon", R.drawable.color3_crayon_blue),
        ImageMatchItem("green", "Green crayon", R.drawable.color3_crayon_green),
        ImageMatchItem("red", "Red crayon", R.drawable.color3_crayon_red),
        ImageMatchItem("purple", "Purple crayon", R.drawable.color3_crayon_purple),
        ImageMatchItem("yellow", "Yellow crayon", R.drawable.color3_crayon_yellow)
    ),
    right = listOf(
        ImageMatchItem("green", "Leaves", R.drawable.color3_leaves),
        ImageMatchItem("blue", "Water", R.drawable.color3_water),
        ImageMatchItem("red", "Tomato", R.drawable.color3_tomato),
        ImageMatchItem("purple", "Grapes", R.drawable.color3_grapes),
        ImageMatchItem("yellow", "Duckling", R.drawable.color3_duck),
        ImageMatchItem("orange", "Orange", R.drawable.color3_orange),
        ImageMatchItem("pink", "Flamingo", R.drawable.color3_flamingo)
    )
)
private val countPages = listOf(
    ImageMatchPage(
        left = listOf(
            ImageMatchItem("1", "One key", R.drawable.count1_key),
            ImageMatchItem("2", "Two coins", R.drawable.count1_coins),
            ImageMatchItem("3", "Three cupcakes", R.drawable.count1_cupcakes),
            ImageMatchItem("4", "Four candles", R.drawable.count1_candles),
            ImageMatchItem("5", "Five balls", R.drawable.count1_balls)
        ),
        right = listOf(1, 2, 3, 4, 5).map { ImageMatchItem("$it", "$it", countDigitAsset(it)) }
    ),
    ImageMatchPage(
        left = listOf(
            ImageMatchItem("6", "Six clocks", R.drawable.count2_clocks),
            ImageMatchItem("7", "Seven crayons", R.drawable.count2_crayons),
            ImageMatchItem("8", "Eight lights", R.drawable.count2_bulbs),
            ImageMatchItem("9", "Nine sweets", R.drawable.count2_candies),
            ImageMatchItem("10", "Ten glasses", R.drawable.count2_glasses)
        ),
        right = listOf(6, 7, 8, 9, 10).map { ImageMatchItem("$it", "$it", countDigitAsset(it)) }
    )
)
private fun countDigitAsset(number: Int): Int = when (number) {
    1 -> R.drawable.number1
    2 -> R.drawable.number2
    3 -> R.drawable.number3
    4 -> R.drawable.number4
    5 -> R.drawable.number5
    6 -> R.drawable.number6
    7 -> R.drawable.number7
    8 -> R.drawable.number8
    9 -> R.drawable.number9
    else -> R.drawable.number10
}
private val produceSortPages = listOf(
    listOf(
        ProduceItem("banana", true, R.drawable.sort_banana, "It is a yellow fruit."),
        ProduceItem("strawberry", true, R.drawable.sort_strawberry, "It is a red fruit with little seeds."),
        ProduceItem("grapes", true, R.drawable.sort_grapes, "They grow together in a bunch."),
        ProduceItem("cauliflower", false, R.drawable.sort_cauliflower, "It is a white vegetable."),
        ProduceItem("tomato", false, R.drawable.sort_tomato, "It is round and red."),
        ProduceItem("carrot", false, R.drawable.sort_carrot, "It is long and orange.")
    ),
    listOf(
        ProduceItem("watermelon", true, R.drawable.sort_watermelon, "It is a big green fruit with a red middle."),
        ProduceItem("orange", true, R.drawable.sort_orange, "It is a round orange fruit."),
        ProduceItem("apple", true, R.drawable.sort_apple, "It is a round fruit."),
        ProduceItem("broccoli", false, R.drawable.sort_broccoli, "It looks like a little green tree."),
        ProduceItem("potato", false, R.drawable.sort_potato, "It is a brown vegetable."),
        ProduceItem("cucumber", false, R.drawable.sort_cucumber, "It is a long green vegetable.")
    )
)
private val writingTargets = ('A'..'Z').map { it.toString() } + (0..9).map { it.toString() }

private fun personalizedTeacherLine(line: String, name: String): String {
    if (name.isBlank() || line.contains(name, ignoreCase = true)) return line
    return when {
        line == "Hello, little explorer! What would you like to play?" -> "Hello, $name! What would you like to play?"
        line == PRAISE -> "Very good, $name. You get a star."
        line.startsWith("$PRAISE ") -> "Very good, $name. You get a star. ${line.removePrefix(PRAISE).trim()}"
        line == TRY_AGAIN -> "Please try again, $name."
        line.startsWith("$TRY_AGAIN Hint:") -> "Please try again, $name. ${line.removePrefix(TRY_AGAIN).trim()}"
        line.endsWith("?") -> "${line.dropLast(1)}, $name?"
        else -> line
    }
}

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
    val preferences = remember { context.getSharedPreferences("little_learner_profile", android.content.Context.MODE_PRIVATE) }
    var childName by remember { mutableStateOf(preferences.getString("child_name", "Aashvi")?.ifBlank { "Aashvi" } ?: "Aashvi") }
    var nameReady by remember { mutableStateOf(preferences.contains("child_name")) }
    var editingName by remember { mutableStateOf(false) }
    var nameDraft by remember { mutableStateOf(childName) }
    var game by remember { mutableStateOf<String?>(null) }
    val speak: (String) -> Unit = remember(childName) {
        { line -> teacher.speak(personalizedTeacherLine(line, childName)) }
    }
    val speakWithDone: (String, () -> Unit) -> Unit = remember(childName) {
        { line, done -> teacher.speak(personalizedTeacherLine(line, childName), done) }
    }
    MaterialTheme(colorScheme = lightColorScheme(primary = Coral, background = Cream, surface = Cream)) {
        Surface(Modifier.fillMaxSize(), color = Cream) {
            if (!nameReady || editingName) {
                NameEntryScreen(
                    name = nameDraft,
                    onNameChange = { nameDraft = it },
                    onSave = {
                        childName = nameDraft.trim().ifBlank { "Aashvi" }
                        preferences.edit().putString("child_name", childName).apply()
                        nameReady = true
                        editingName = false
                        game = null
                    }
                )
            } else when (game) {
                "colours" -> ColourGame(onBack = { game = null }, teacher = speak, teacherWithDone = speakWithDone)
                "counting" -> CountingGame(onBack = { game = null }, teacher = speak)
                "shapes" -> ShapeGame(onBack = { game = null }, teacher = speak)
                "animals" -> AnimalGame(onBack = { game = null }, teacher = speak)
                "produce" -> ProduceGame(onBack = { game = null }, teacher = speak)
                "match" -> MatchGame(onBack = { game = null }, teacher = speak)
                "writing" -> WritingGame(onBack = { game = null }, childName = childName, teacher = speak, teacherWithDone = speakWithDone)
                else -> HomeScreen(
                    childName = childName,
                    onPlay = { game = it },
                    onEditName = { nameDraft = childName; editingName = true },
                    teacher = speak
                )
            }
        }
    }
}

@Composable
private fun NameEntryScreen(name: String, onNameChange: (String) -> Unit, onSave: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(26.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("What is your name?", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Ink, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(value = name, onValueChange = onNameChange, singleLine = true, label = { Text("Child's name") })
        Spacer(Modifier.height(18.dp))
        Button(onClick = onSave, shape = RoundedCornerShape(18.dp), colors = ButtonDefaults.buttonColors(containerColor = Coral)) {
            Text("Let's play!", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        if (name.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text("The teacher will say ${name.trim()}'s name while you play.", color = Ink.copy(alpha = .7f), textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun HomeScreen(childName: String, onPlay: (String) -> Unit, onEditName: () -> Unit, teacher: (String) -> Unit) {
    val games = listOf(
        GameCard("Colours", "Find a colour", "🎨", Color(0xFFFFE7DF), "colours"),
        GameCard("Counting", "Count 1 to 5", "⭐", Color(0xFFFFF0C9), "counting"),
        GameCard("Shapes", "Drag each object to its shape", "🔺", Color(0xFFE5F1E0), "shapes"),
        GameCard("Animals", "Who says moo?", "🐱", Color(0xFFE4F1F6), "animals"),
        GameCard("Fruits & Veg", "Find it for the cow", "🍎", Color(0xFFECE5F5), "produce"),
        GameCard("Match", "Match the pictures", "🧩", Color(0xFFFFEAC4), "match"),
        GameCard("Writing", "Write a letter or number", "✏️", Color(0xFFE8E7FB), "writing")
    )
    LaunchedEffect(childName) { teacher("Hello, $childName! What would you like to play?") }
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
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("🌼", fontSize = 26.sp)
                TextButton(onClick = onEditName, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) {
                    Text("$childName ✎", fontSize = 12.sp, color = Ink)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Column(Modifier.fillMaxWidth().background(Color(0xFFFFE8A9), RoundedCornerShape(28.dp)).padding(21.dp)) {
            Text("Hello, $childName!", fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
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
private fun PageNavigation(page: Int, pageCount: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { onSelect((page - 1).coerceAtLeast(0)) }, enabled = page > 0) { Text("‹ Previous") }
        Text("Page ${page + 1} of $pageCount", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink)
        TextButton(onClick = { onSelect((page + 1).coerceAtMost(pageCount - 1)) }, enabled = page < pageCount - 1) { Text("Next ›") }
    }
}

@Composable
private fun ImageLineMatchGame(
    title: String,
    prompt: String,
    subtext: String,
    pageData: ImageMatchPage,
    page: Int,
    pageCount: Int,
    onPageChange: (Int) -> Unit,
    onBack: () -> Unit,
    teacher: (String) -> Unit,
    hint: String
) {
    val matched = remember(page) { mutableStateMapOf<Int, Int>() }
    var orders by remember(page) { mutableStateOf(randomizedOrders(pageData.left.size)) }
    val leftOrder = orders.first
    val rightOrder = orders.second
    var mistakes by remember(page) { mutableIntStateOf(0) }
    var showHint by remember(page) { mutableStateOf(false) }
    var message by remember(page) { mutableStateOf("") }
    var drag by remember(page) { mutableStateOf<LineDrag?>(null) }
    var boardOrigin by remember(page) { mutableStateOf(Offset.Zero) }
    val leftRects = remember(page) { mutableStateMapOf<Int, Rect>() }
    val rightRects = remember(page) { mutableStateMapOf<Int, Rect>() }
    val leftCenters = remember(page) { mutableStateMapOf<Int, Offset>() }
    val rightCenters = remember(page) { mutableStateMapOf<Int, Offset>() }
    val rowHeight = (532f / pageData.left.size).dp
    val completed = matched.size == pageData.left.size

    GameScreen(title, prompt, onBack, teacher, subtext) {
        PageNavigation(page, pageCount, onPageChange)
        BoxWithConstraints(Modifier.fillMaxWidth().height(532.dp).onGloballyPositioned { boardOrigin = it.positionInRoot() }) {
            Column {
                pageData.left.indices.forEach { rowIndex ->
                    Row(Modifier.fillMaxWidth().height(rowHeight), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.weight(1f).fillMaxHeight().onGloballyPositioned { leftRects[rowIndex] = localBounds(it, boardOrigin) },
                            contentAlignment = Alignment.Center
                        ) {
                            MatchTile(
                                item = pageData.left[leftOrder[rowIndex]],
                                completed = rowIndex in matched.keys,
                                onImagePositioned = { leftCenters[rowIndex] = localCenter(it, boardOrigin) }
                            )
                        }
                        Box(
                            Modifier.weight(1f).fillMaxHeight().onGloballyPositioned { rightRects[rowIndex] = localBounds(it, boardOrigin) },
                            contentAlignment = Alignment.Center
                        ) {
                            MatchTile(
                                item = pageData.right[rightOrder[rowIndex]],
                                completed = rowIndex in matched.values,
                                onImagePositioned = { rightCenters[rowIndex] = localCenter(it, boardOrigin) }
                            )
                        }
                    }
                }
            }
            Canvas(Modifier.fillMaxSize().zIndex(2f).pointerInput(matched.size, mistakes, page, boardOrigin) {
                detectDragGestures(
                    onDragStart = { point ->
                        val left = leftRects.entries.firstOrNull { it.value.contains(point) && it.key !in matched.keys }
                        val right = rightRects.entries.firstOrNull { it.value.contains(point) && it.key !in matched.values }
                        if (left != null) leftCenters[left.key]?.let { drag = LineDrag(0, left.key, it, point) }
                        else if (right != null) rightCenters[right.key]?.let { drag = LineDrag(1, right.key, it, point) }
                    },
                    onDrag = { change, delta ->
                        drag = drag?.let { it.copy(current = it.current + delta) }
                        change.consume()
                    },
                    onDragEnd = {
                        val path = drag
                        if (path != null) {
                            val other = if (path.side == 0) rightRects else leftRects
                            val targetRow = other.entries.firstOrNull { it.value.contains(path.current) }?.key
                            val leftRow = if (path.side == 0) path.index else targetRow
                            val rightRow = if (path.side == 0) targetRow else path.index
                            val correct = leftRow != null && rightRow != null &&
                                pageData.left[leftOrder[leftRow]].key == pageData.right[rightOrder[rightRow]].key
                            if (leftRow != null && rightRow != null && correct) {
                                matched[leftRow] = rightRow
                                mistakes = 0
                                showHint = false
                                message = if (matched.size == pageData.left.size) "$PRAISE All matched!" else PRAISE
                                teacher(message)
                            } else {
                                mistakes++
                                showHint = mistakes >= 3
                                message = if (showHint) "$TRY_AGAIN Hint: $hint" else TRY_AGAIN
                                teacher(message)
                            }
                        }
                        drag = null
                    },
                    onDragCancel = { drag = null }
                )
            }) {
                matched.forEach { (leftRow, rightRow) ->
                    val start = leftCenters[leftRow] ?: return@forEach
                    val end = rightCenters[rightRow] ?: return@forEach
                    val color = lineColors[leftRow % lineColors.size]
                    drawLine(color, start, end, strokeWidth = 6.dp.toPx(), cap = StrokeCap.Round)
                    drawCircle(color, radius = 7.dp.toPx(), center = start)
                    drawCircle(color, radius = 7.dp.toPx(), center = end)
                }
                drag?.let { path ->
                    drawLine(Lavender, path.anchor, path.current, strokeWidth = 6.dp.toPx(), cap = StrokeCap.Round)
                    drawCircle(Lavender, radius = 7.dp.toPx(), center = path.current)
                }
            }
        }
        if (message.isNotEmpty()) {
            Spacer(Modifier.height(7.dp))
            AnswerFeedback(message, correct = message.contains("Very good"), hint = if (showHint) hint else null)
        }
        if (completed) {
            Spacer(Modifier.height(7.dp))
            NextButton("Play again") {
                matched.clear()
                orders = randomizedOrders(pageData.left.size)
                mistakes = 0
                showHint = false
                message = ""
            }
        }
    }
}

@Composable
private fun MatchTile(item: ImageMatchItem, completed: Boolean, onImagePositioned: (LayoutCoordinates) -> Unit) {
    Column(
        Modifier.widthIn(max = 142.dp).fillMaxHeight().background(
            color = if (completed) Color(0xFFE4F1E6) else Color.White,
            shape = RoundedCornerShape(17.dp)
        ).padding(3.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(painterResource(item.image), contentDescription = item.label, modifier = Modifier.weight(1f).fillMaxWidth().onGloballyPositioned(onImagePositioned), contentScale = ContentScale.Fit)
        Text(item.label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
    }
}

@Composable
private fun ColourGame(onBack: () -> Unit, teacher: (String) -> Unit, teacherWithDone: (String, () -> Unit) -> Unit) {
    var page by remember { mutableIntStateOf(0) }
    if (page == 2) {
        ImageLineMatchGame(
            title = "Colours", prompt = "Can you match each crayon to the same colour?", subtext = "Drag a line from each crayon to a matching picture",
            pageData = colourPageThree, page = page, pageCount = 3, onPageChange = { page = it }, onBack = onBack, teacher = teacher,
            hint = "look for a picture with the same colour"
        )
    } else {
        ColourFindPage(page, onPageChange = { page = it }, onBack = onBack, teacher = teacher, teacherWithDone = teacherWithDone)
    }
}

@Composable
private fun ColourFindPage(page: Int, onPageChange: (Int) -> Unit, onBack: () -> Unit, teacher: (String) -> Unit, teacherWithDone: (String, () -> Unit) -> Unit) {
    val items = remember(page) { colourPages[page].shuffled() }
    var targetIndex by remember(page) { mutableIntStateOf((0..5).random()) }
    var result by remember(page) { mutableStateOf<Boolean?>(null) }
    var locked by remember(page) { mutableStateOf(false) }
    var mistakes by remember(page) { mutableIntStateOf(0) }
    var hint by remember(page) { mutableStateOf(false) }
    val target = items[targetIndex]
    fun resetForPage(newPage: Int) {
        onPageChange(newPage)
    }
    GameScreen("Colours", "Can you find something ${target.colour}?", onBack, teacher, "Choose the picture with that colour") {
        PageNavigation(page, 3, ::resetForPage)
        items.chunked(2).forEach { rowItems ->
            Row(Modifier.fillMaxWidth().height(128.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                rowItems.forEach { item ->
                    Column(
                        Modifier.weight(1f).fillMaxHeight().background(Color.White, RoundedCornerShape(20.dp))
                            .clickable(enabled = !locked) {
                                if (item == target) {
                                    locked = true
                                    result = true
                                    mistakes = 0
                                    hint = false
                                    teacherWithDone(PRAISE) {
                                        targetIndex = ((targetIndex + (1..5).random()) % items.size)
                                        result = null
                                        hint = false
                                        locked = false
                                    }
                                } else {
                                    if (locked) return@clickable
                                    locked = true
                                    result = false
                                    mistakes++
                                    if (mistakes >= 3) hint = true
                                    teacherWithDone(if (mistakes >= 3) "$TRY_AGAIN Hint: look for the ${target.colour} ${target.objectName}." else TRY_AGAIN) {
                                        result = null
                                        locked = false
                                    }
                                }
                            }.padding(7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Image(painterResource(item.image), contentDescription = item.objectName, modifier = Modifier.weight(1f).fillMaxWidth(), contentScale = ContentScale.Fit)
                        Text(item.objectName.replaceFirstChar { it.uppercase() }, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        result?.let {
            AnswerFeedback(if (it) PRAISE else TRY_AGAIN, it, if (hint) "Look for the ${target.colour} ${target.objectName}." else null)
        }
    }
}

@Composable
private fun CountingGame(onBack: () -> Unit, teacher: (String) -> Unit) {
    var page by remember { mutableIntStateOf(0) }
    ImageLineMatchGame(
        title = "Counting", prompt = "Count each group and match it to its number.", subtext = "Drag a line from the picture to the number",
        pageData = countPages[page], page = page, pageCount = countPages.size, onPageChange = { page = it }, onBack = onBack, teacher = teacher,
        hint = "count each picture carefully"
    )
}

@Composable
private fun ShapeGame(onBack: () -> Unit, teacher: (String) -> Unit) {
    var page by remember { mutableIntStateOf(0) }
    val currentPage = shapePages[page]
    val matched = remember(page) { mutableStateMapOf<Int, Int>() }
    var orders by remember(page) { mutableStateOf(randomizedOrders(currentPage.objects.size)) }
    val objectOrder = orders.first
    val shapeOrder = orders.second
    var mistakes by remember(page) { mutableIntStateOf(0) }
    var hint by remember(page) { mutableStateOf(false) }
    var message by remember(page) { mutableStateOf("") }
    var drag by remember(page) { mutableStateOf<LineDrag?>(null) }
    var boardOrigin by remember(page) { mutableStateOf(Offset.Zero) }
    val objectRects = remember(page) { mutableStateMapOf<Int, Rect>() }
    val shapeRects = remember(page) { mutableStateMapOf<Int, Rect>() }
    val objectCenters = remember(page) { mutableStateMapOf<Int, Offset>() }
    val shapeCenters = remember(page) { mutableStateMapOf<Int, Offset>() }
    val rowHeight = (516f / shapePages[page].objects.size).dp
    val completed = matched.size == currentPage.objects.size
    fun selectPage(newPage: Int) {
        if (newPage == page) return
        page = newPage
    }
    GameScreen("Shapes", "Can you match the shapes? Drag each object to its shape.", onBack, teacher, "Drag each object onto its shape") {
        PageNavigation(page, shapePages.size, ::selectPage)
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(516.dp).onGloballyPositioned { boardOrigin = it.positionInRoot() }
        ) {
            Column {
                currentPage.objects.forEachIndexed { index, _ ->
                    Row(Modifier.fillMaxWidth().height(rowHeight), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.weight(1f).fillMaxHeight().onGloballyPositioned { objectRects[index] = localBounds(it, boardOrigin) },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(Modifier.widthIn(max = 126.dp).fillMaxHeight().background(Color.White, RoundedCornerShape(19.dp)).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                val objectIndex = objectOrder[index]
                                val displayedItem = currentPage.objects[objectIndex]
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
                                ShapeGlyph(currentPage.shapes[shapeIndex], Modifier.size(52.dp)) { shapeCenters[index] = localCenter(it, boardOrigin) }
                                Text(currentPage.shapes[shapeIndex], fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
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
                                message = if (matched.size == currentPage.objects.size) "$PRAISE All six matched!" else PRAISE
                                teacher(message)
                            } else {
                                mistakes++
                                val clue = if (path.side == 0) {
                                    "Try the ${currentPage.shapes[objectOrder[path.index]].lowercase()} shape."
                                } else {
                                    "Try the ${currentPage.objects[shapeOrder[path.index]].name}."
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
            NextButton("Play again") { matched.clear(); orders = randomizedOrders(currentPage.objects.size); mistakes = 0; hint = false; message = "" }
        }
    }
}

@Composable
private fun ShapeGlyph(name: String, modifier: Modifier = Modifier, onPositioned: (LayoutCoordinates) -> Unit = {}) {
    val color = when (name) {
        "Oval" -> Green
        "Sphere", "Cone", "Heart" -> Coral
        "Circle", "Star" -> Yellow
        "Cube", "Rectangle" -> Blue
        "Square" -> Lavender
        else -> Color(0xFF9A75CF)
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
            "Crescent" -> {
                val p = Path().apply {
                    moveTo(w * .68f, h * .1f)
                    cubicTo(w * .24f, h * .12f, w * .08f, h * .42f, w * .18f, h * .68f)
                    cubicTo(w * .29f, h * .96f, w * .65f, h * .96f, w * .88f, h * .72f)
                    cubicTo(w * .57f, h * .84f, w * .37f, h * .62f, w * .42f, h * .39f)
                    cubicTo(w * .45f, h * .24f, w * .55f, h * .14f, w * .68f, h * .1f)
                    close()
                }
                drawPath(p, color)
            }
            "Heart" -> {
                val p = Path().apply {
                    moveTo(w * .5f, h * .88f)
                    cubicTo(w * .39f, h * .76f, w * .12f, h * .54f, w * .12f, h * .34f)
                    cubicTo(w * .12f, h * .08f, w * .42f, h * .05f, w * .5f, h * .29f)
                    cubicTo(w * .58f, h * .05f, w * .88f, h * .08f, w * .88f, h * .34f)
                    cubicTo(w * .88f, h * .54f, w * .61f, h * .76f, w * .5f, h * .88f)
                    close()
                }
                drawPath(p, color)
            }
            "Diamond" -> {
                val p = Path().apply { moveTo(w * .5f, h * .08f); lineTo(w * .91f, h * .42f); lineTo(w * .5f, h * .92f); lineTo(w * .09f, h * .42f); close() }
                drawPath(p, color)
            }
            "Star" -> {
                val p = Path()
                for (i in 0 until 10) {
                    val radius = if (i % 2 == 0) .42f else .19f
                    val angle = (-90.0 + i * 36.0) * Math.PI / 180.0
                    val x = w * (.5f + radius * kotlin.math.cos(angle).toFloat())
                    val y = h * (.5f + radius * kotlin.math.sin(angle).toFloat())
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
                drawPath(p, color)
            }
            "Square" -> drawRect(color, topLeft = Offset(w * .15f, h * .15f), size = androidx.compose.ui.geometry.Size(w * .7f, h * .7f))
            "Rectangle" -> drawRect(color, topLeft = Offset(w * .1f, h * .28f), size = androidx.compose.ui.geometry.Size(w * .8f, h * .44f))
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

private fun drawWritingGuide(canvas: android.graphics.Canvas, target: String, width: Float, height: Float, colour: Int) {
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = colour
        textAlign = android.graphics.Paint.Align.CENTER
        textSize = minOf(width, height) * .68f
        typeface = android.graphics.Typeface.create("sans-serif-rounded", android.graphics.Typeface.BOLD)
    }
    val baseline = height / 2f - (paint.ascent() + paint.descent()) / 2f
    canvas.drawText(target, width / 2f, baseline, paint)
}

private fun handwritingMatches(target: String, strokes: List<WritingStroke>): Boolean {
    if (strokes.isEmpty()) return false
    val side = 128
    val guide = android.graphics.Bitmap.createBitmap(side, side, android.graphics.Bitmap.Config.ARGB_8888)
    val drawing = android.graphics.Bitmap.createBitmap(side, side, android.graphics.Bitmap.Config.ARGB_8888)
    try {
        drawWritingGuide(android.graphics.Canvas(guide), target, side.toFloat(), side.toFloat(), android.graphics.Color.BLACK)
        val pen = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = 9f
            strokeCap = android.graphics.Paint.Cap.ROUND
            strokeJoin = android.graphics.Paint.Join.ROUND
        }
        val drawingCanvas = android.graphics.Canvas(drawing)
        strokes.forEach { stroke ->
            if (stroke.points.size == 1) {
                val point = stroke.points.first()
                drawingCanvas.drawCircle(point.x * side, point.y * side, pen.strokeWidth / 2f, pen)
            } else {
                val path = android.graphics.Path()
                stroke.points.forEachIndexed { index, point ->
                    if (index == 0) path.moveTo(point.x * side, point.y * side)
                    else path.lineTo(point.x * side, point.y * side)
                }
                drawingCanvas.drawPath(path, pen)
            }
        }
        val guidePixels = IntArray(side * side)
        val drawingPixels = IntArray(side * side)
        guide.getPixels(guidePixels, 0, side, 0, 0, side, side)
        drawing.getPixels(drawingPixels, 0, side, 0, 0, side, side)
        val guideInk = guidePixels.indices.filter { android.graphics.Color.alpha(guidePixels[it]) > 32 }
        val drawingInk = drawingPixels.indices.filter { android.graphics.Color.alpha(drawingPixels[it]) > 32 }
        if (guideInk.isEmpty() || drawingInk.size < 12) return false
        val radius = 5
        fun nearInk(pixels: IntArray, index: Int): Boolean {
            val x = index % side
            val y = index / side
            for (dy in -radius..radius) for (dx in -radius..radius) {
                val px = x + dx
                val py = y + dy
                if (px in 0 until side && py in 0 until side && android.graphics.Color.alpha(pixels[py * side + px]) > 32) return true
            }
            return false
        }
        val guideCoverage = guideInk.count { nearInk(drawingPixels, it) }.toFloat() / guideInk.size
        val penPrecision = drawingInk.count { nearInk(guidePixels, it) }.toFloat() / drawingInk.size
        return guideCoverage >= .80f && penPrecision >= .80f
    } finally {
        guide.recycle()
        drawing.recycle()
    }
}

@Composable
private fun WritingGame(onBack: () -> Unit, childName: String, teacher: (String) -> Unit, teacherWithDone: (String, () -> Unit) -> Unit) {
    var targetIndex by remember { mutableIntStateOf((0 until writingTargets.size).random()) }
    val target = writingTargets[targetIndex]
    val prompt = if (target[0].isDigit()) "Can you write the number $target, $childName?" else "Can you write the letter $target, $childName?"
    val strokes = remember { mutableStateListOf<WritingStroke>() }
    var activeStroke by remember { mutableStateOf<List<Offset>?>(null) }
    var result by remember { mutableStateOf<Boolean?>(null) }
    var checking by remember { mutableStateOf(false) }
    var canvasWidth by remember { mutableFloatStateOf(0f) }
    var canvasHeight by remember { mutableFloatStateOf(0f) }
    GameScreen("Writing", prompt, onBack, teacher, "Use your finger to write on the guide") {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).background(Color.White, RoundedCornerShape(24.dp))) {
            Canvas(
                Modifier.fillMaxSize().onSizeChanged {
                    canvasWidth = it.width.toFloat()
                    canvasHeight = it.height.toFloat()
                }.pointerInput(target, checking, result) {
                    detectDragGestures(
                        onDragStart = { point ->
                            if (checking || result == true) return@detectDragGestures
                            result = null
                            activeStroke = listOf(Offset(point.x / size.width, point.y / size.height))
                        },
                        onDrag = { change, _ ->
                            activeStroke = activeStroke?.plus(Offset(change.position.x / size.width, change.position.y / size.height))
                            change.consume()
                        },
                        onDragEnd = {
                            activeStroke?.let { strokes.add(WritingStroke(it)) }
                            activeStroke = null
                            if (!checking && result != true && strokes.isNotEmpty()) {
                                checking = true
                                val matched = canvasWidth > 0f && canvasHeight > 0f && handwritingMatches(target, strokes.toList())
                                result = matched
                                if (matched) {
                                    teacherWithDone(PRAISE) {
                                        targetIndex = (targetIndex + 1) % writingTargets.size
                                        strokes.clear()
                                        activeStroke = null
                                        result = null
                                        checking = false
                                    }
                                } else {
                                    val attemptSize = strokes.size
                                    teacherWithDone("This is not $target, $childName. Please try again.") {
                                        while (strokes.size >= attemptSize) strokes.removeAt(strokes.lastIndex)
                                        result = null
                                        checking = false
                                    }
                                }
                            }
                        },
                        onDragCancel = { activeStroke = null }
                    )
                }
            ) {
                drawContext.canvas.nativeCanvas.let { native ->
                    val guideColour = android.graphics.Color.argb(68, 92, 103, 120)
                    drawWritingGuide(native, target, size.width, size.height, guideColour)
                }
                val penWidth = 10.dp.toPx()
                (strokes.map { it.points } + listOfNotNull(activeStroke)).forEach { points ->
                    if (points.isEmpty()) return@forEach
                    val path = Path()
                    points.forEachIndexed { index, point ->
                        val mapped = Offset(point.x * size.width, point.y * size.height)
                        if (index == 0) path.moveTo(mapped.x, mapped.y) else path.lineTo(mapped.x, mapped.y)
                    }
                    if (points.size == 1) drawCircle(Coral, radius = penWidth / 2f, center = Offset(points[0].x * size.width, points[0].y * size.height))
                    else drawPath(path, Coral, style = Stroke(width = penWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            TextButton(
                onClick = { strokes.clear(); activeStroke = null; result = null; checking = false },
                modifier = Modifier.align(Alignment.TopEnd).padding(5.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = Ink)
            ) { Text("Clear", fontWeight = FontWeight.Bold) }
        }
        Spacer(Modifier.height(12.dp))
        if (result == true) {
            AnswerFeedback("Very good, $childName. You get a star.", correct = true)
        } else {
            result?.let { AnswerFeedback("This is not $target, $childName. Please try again.", correct = false) }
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
    var page by remember { mutableIntStateOf(0) }
    if (page == 0) {
        ProduceCowPage(onBack, teacher, page, onPageChange = { page = it })
    } else {
        ProduceSortGame(onBack, teacher, page, onPageChange = { page = it }, items = produceSortPages[page - 1])
    }
}

@Composable
private fun ProduceCowPage(onBack: () -> Unit, teacher: (String) -> Unit, page: Int, onPageChange: (Int) -> Unit) {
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
        PageNavigation(page, 3, onPageChange)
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
private fun ProduceSortGame(
    onBack: () -> Unit,
    teacher: (String) -> Unit,
    page: Int,
    onPageChange: (Int) -> Unit,
    items: List<ProduceItem>
) {
    val sorted = remember(page) { mutableStateMapOf<Int, Boolean>() }
    var mistakes by remember(page) { mutableIntStateOf(0) }
    var showHint by remember(page) { mutableStateOf(false) }
    var message by remember(page) { mutableStateOf("") }
    var drag by remember(page) { mutableStateOf<LineDrag?>(null) }
    var boardOrigin by remember(page) { mutableStateOf(Offset.Zero) }
    val itemRects = remember(page) { mutableStateMapOf<Int, Rect>() }
    val basketRects = remember(page) { mutableStateMapOf<String, Rect>() }
    val completed = sorted.size == items.size
    GameScreen("Fruits & Veg", "Can you sort the fruits and vegetables?", onBack, teacher, "Drag each picture to the right basket") {
        PageNavigation(page, 3, onPageChange)
        BoxWithConstraints(Modifier.fillMaxWidth().height(420.dp).onGloballyPositioned { boardOrigin = it.positionInRoot() }) {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                items.chunked(2).forEachIndexed { rowIndex, rowItems ->
                    Row(Modifier.fillMaxWidth().height(91.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        rowItems.forEachIndexed { columnIndex, item ->
                            val itemIndex = rowIndex * 2 + columnIndex
                            Column(
                                Modifier.weight(1f).fillMaxHeight().onGloballyPositioned { itemRects[itemIndex] = localBounds(it, boardOrigin) }
                                    .background(if (itemIndex in sorted) Color(0xFFE4F1E6) else Color.White, RoundedCornerShape(18.dp)).padding(5.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                if (itemIndex in sorted) Text("⭐", fontSize = 22.sp)
                                else {
                                    Image(painterResource(item.image), contentDescription = item.name, modifier = Modifier.weight(1f).fillMaxWidth(), contentScale = ContentScale.Fit)
                                    Text(item.name.replaceFirstChar { it.uppercase() }, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().height(115.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf("fruit" to "Fruit basket 🍎", "vegetable" to "Vegetable basket 🥕").forEach { (kind, label) ->
                        Box(
                            Modifier.weight(1f).fillMaxHeight().onGloballyPositioned { basketRects[kind] = localBounds(it, boardOrigin) }
                                .background(if (kind == "fruit") Color(0xFFFFE8C6) else Color(0xFFE4F1E6), RoundedCornerShape(22.dp)),
                            contentAlignment = Alignment.Center
                        ) { Text("🧺\n$label", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink, textAlign = TextAlign.Center, lineHeight = 23.sp) }
                    }
                }
            }
            Canvas(Modifier.fillMaxSize().zIndex(3f).pointerInput(sorted.size, mistakes, page, boardOrigin) {
                detectDragGestures(
                    onDragStart = { point ->
                        val source = itemRects.entries.firstOrNull { it.value.contains(point) && it.key !in sorted }
                        source?.let { drag = LineDrag(0, it.key, point, point) }
                    },
                    onDrag = { change, delta ->
                        drag = drag?.let { it.copy(current = it.current + delta) }
                        change.consume()
                    },
                    onDragEnd = {
                        val path = drag
                        if (path != null) {
                            val item = items[path.index]
                            val basket = basketRects.entries.firstOrNull { it.value.contains(path.current) }?.key
                            val correctBasket = if (item.isFruit) "fruit" else "vegetable"
                            if (basket == correctBasket) {
                                sorted[path.index] = true
                                mistakes = 0
                                showHint = false
                                message = if (sorted.size == items.size) "$PRAISE All sorted!" else PRAISE
                                teacher(message)
                            } else {
                                mistakes++
                                showHint = mistakes >= 3
                                val clue = if (item.isFruit) "Put the ${item.name} in the fruit basket." else "Put the ${item.name} in the vegetable basket."
                                message = if (showHint) "$TRY_AGAIN Hint: $clue" else TRY_AGAIN
                                teacher(message)
                            }
                        }
                        drag = null
                    },
                    onDragCancel = { drag = null }
                )
            }) {
                drag?.let { path -> drawCircle(Lavender, radius = 8.dp.toPx(), center = path.current) }
            }
            drag?.let { path ->
                val item = items[path.index]
                Image(
                    painterResource(item.image), contentDescription = "Moving ${item.name}",
                    modifier = Modifier.offset { androidx.compose.ui.unit.IntOffset(path.current.x.roundToInt() - 30.dp.roundToPx(), path.current.y.roundToInt() - 30.dp.roundToPx()) }
                        .size(60.dp).zIndex(4f), contentScale = ContentScale.Fit
                )
            }
        }
        if (message.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            AnswerFeedback(message, correct = message.contains("Very good"), hint = if (showHint) message.substringAfter("Hint: ", "") else null)
        }
        if (completed) {
            Spacer(Modifier.height(8.dp))
            NextButton("Sort again") { sorted.clear(); mistakes = 0; showHint = false; message = "" }
        }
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
