package com.example.littlelearner

import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.Image
import java.util.Locale
import kotlinx.coroutines.delay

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
                tts.setSpeechRate(.9f)
                tts.setPitch(1.12f)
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
private val rightOrder = listOf(3, 5, 0, 4, 2, 1)
private val lineColors = listOf(Coral, Blue, Green, Lavender, Color(0xFFE0A640), Color(0xFF65A89B))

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
        GameCard("Shapes", "Spot a shape", "🔺", Color(0xFFE5F1E0), "shapes"),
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
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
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
    val names = listOf("circle", "square", "triangle")
    val symbols = listOf("●", "■", "▲")
    val colors = listOf(Blue, Green, Coral)
    var round by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<Boolean?>(null) }
    var mistakes by remember { mutableIntStateOf(0) }
    var hint by remember { mutableStateOf(false) }
    val target = round % names.size
    GameScreen("Shapes", "Can you match the shapes? Find the ${names[target]}!", onBack, teacher) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            symbols.forEachIndexed { index, symbol ->
                Box(Modifier.size(88.dp).background(Color.White, RoundedCornerShape(24.dp))
                    .clickable(enabled = result != true) {
                        if (index == target) { result = true; mistakes = 0; hint = false; teacher(PRAISE) }
                        else {
                            result = false
                            mistakes++
                            teacher(if (mistakes == 3) "$TRY_AGAIN Hint: look for the ${names[target]} with ${colors[target].friendlyColorName()}." else TRY_AGAIN)
                            if (mistakes == 3) hint = true
                        }
                    }, contentAlignment = Alignment.Center) { Text(symbol, fontSize = 60.sp, color = colors[index]) }
            }
        }
        Spacer(Modifier.height(25.dp))
        val shapeHint = "Look for the ${names[target]} with ${colors[target].friendlyColorName()}."
        result?.let { AnswerFeedback(if (it) PRAISE else TRY_AGAIN, it, if (hint) shapeHint else null) }
        if (result == true) { Spacer(Modifier.height(14.dp)); NextButton("Find another shape") { round++; result = null } }
    }
}

private fun Color.friendlyColorName(): String = when (this) {
    Blue -> "blue"
    Green -> "green"
    Coral -> "red"
    else -> "bright colours"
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
    var index by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<Boolean?>(null) }
    var mistakes by remember { mutableIntStateOf(0) }
    var hint by remember { mutableStateOf(false) }
    val target = produce[index % produce.size]
    val isEating = result == true
    LaunchedEffect(result) {
        if (result == true) {
            delay(900)
            index = (index + 1) % produce.size
            selected = null
            result = null
            mistakes = 0
            hint = false
        }
    }
    GameScreen("Fruits & Veg", "Can you find the ${target.name}?", onBack, teacher, "Tap the picture the teacher names") {
        Row(Modifier.fillMaxWidth().height(94.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (isEating) "Munch, munch!" else "Help me find it!", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Green, modifier = Modifier.weight(1f))
            Image(painterResource(R.drawable.cow), contentDescription = "Cow", modifier = Modifier.size(100.dp).scale(if (isEating) 1.1f else 1f), contentScale = ContentScale.Fit)
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            produce.chunked(2).forEach { rowItems ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowItems.forEach { item ->
                        Box(Modifier.weight(1f).height(91.dp).background(Color.White, RoundedCornerShape(20.dp))
                            .clickable(enabled = result != true) {
                                selected = item.name
                                if (item.name == target.name) {
                                    result = true
                                    mistakes = 0
                                    hint = false
                                    teacher(PRAISE)
                                } else {
                                    result = false
                                    mistakes++
                                    teacher(if (mistakes == 3) "$TRY_AGAIN Hint: ${target.hint}" else TRY_AGAIN)
                                    if (mistakes == 3) hint = true
                                }
                            }, contentAlignment = Alignment.Center) {
                            AnimatedVisibility(
                                visible = !(selected == item.name && isEating),
                                enter = fadeIn(tween(220)) + scaleIn(tween(220)),
                                exit = fadeOut(tween(700)) + scaleOut(tween(700))
                            ) {
                                Image(painterResource(item.image), contentDescription = item.name, modifier = Modifier.fillMaxSize().padding(5.dp), contentScale = ContentScale.Fit)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(15.dp))
        result?.let { if (!it) AnswerFeedback(TRY_AGAIN, false, if (hint) target.hint else null) else Text("Yum! 🐮⭐", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Green) }
    }
}

@Composable
private fun MatchGame(onBack: () -> Unit, teacher: (String) -> Unit) {
    val matched = remember { mutableStateMapOf<Int, Int>() }
    var selectedLeft by remember { mutableIntStateOf(-1) }
    var mistakes by remember { mutableIntStateOf(0) }
    var hint by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val completed = matched.size == matchPictures.size

    GameScreen("Match", "Can you match the shapes?", onBack, teacher, "Tap a picture on each side") {
        BoxWithConstraints(Modifier.fillMaxWidth().height(6 * 60.dp + 5 * 7.dp)) {
            val boardWidth = maxWidth
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                matchPictures.forEachIndexed { leftIndex, item ->
                    Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).fillMaxHeight().clickable(enabled = leftIndex !in matched.keys) {
                            selectedLeft = leftIndex
                            message = "Now find the same picture."
                        }, contentAlignment = Alignment.CenterStart) {
                            MatchPicture(item, selected = selectedLeft == leftIndex, completed = leftIndex in matched.keys)
                        }
                        Box(Modifier.weight(1f).fillMaxHeight().clickable(enabled = leftIndex !in matched.values) {
                            if (selectedLeft >= 0 && selectedLeft !in matched.keys) {
                                if (rightOrder[leftIndex] == selectedLeft) {
                                    matched[selectedLeft] = leftIndex
                                    selectedLeft = -1
                                    mistakes = 0
                                    hint = false
                                    message = if (matched.size == matchPictures.size) "You matched them all! 🌟" else PRAISE
                                    teacher(PRAISE)
                                } else {
                                    mistakes++
                                    message = TRY_AGAIN
                                    if (mistakes == 3) {
                                        hint = true
                                        message = "$TRY_AGAIN Look for the same picture."
                                        teacher("$TRY_AGAIN Hint: look for the same picture.")
                                    } else teacher(TRY_AGAIN)
                                    selectedLeft = -1
                                }
                            } else {
                                message = "Pick a picture on the left first."
                            }
                        }, contentAlignment = Alignment.CenterEnd) {
                            MatchPicture(matchPictures[rightOrder[leftIndex]], selected = false, completed = rightOrder[leftIndex] in matched.keys)
                        }
                    }
                }
            }
            Canvas(Modifier.fillMaxSize().zIndex(2f)) {
                val rowHeight = 67.dp.toPx()
                val startX = 48.dp.toPx()
                val endX = boardWidth.toPx() - startX
                matched.forEach { (leftIndex, rightIndex) ->
                    drawLine(
                        color = lineColors[leftIndex],
                        start = androidx.compose.ui.geometry.Offset(startX, leftIndex * rowHeight + 30.dp.toPx()),
                        end = androidx.compose.ui.geometry.Offset(endX, rightIndex * rowHeight + 30.dp.toPx()),
                        strokeWidth = 4.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("LEFT                         RIGHT", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink.copy(alpha = .48f))
        if (message.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            AnswerFeedback(message, correct = message.contains("Very good") || completed, hint = if (hint) "Look for the same picture." else null)
        }
        Spacer(Modifier.height(10.dp))
        if (completed) NextButton("Play again") {
            matched.clear()
            selectedLeft = -1
            mistakes = 0
            hint = false
            message = ""
        }
    }
}

@Composable
private fun MatchPicture(item: PictureItem, selected: Boolean, completed: Boolean) {
    Row(
        Modifier.widthIn(max = 112.dp).height(54.dp).background(
            color = when { completed -> Color(0xFFE4F1E6); selected -> Color(0xFFFFE8A9); else -> Color.White },
            shape = RoundedCornerShape(17.dp)
        ).padding(horizontal = 5.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(painterResource(item.image), contentDescription = item.name, modifier = Modifier.size(45.dp), contentScale = ContentScale.Fit)
        Text(item.name, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
    }
}
