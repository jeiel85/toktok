package com.jeiel85.toktok.ui

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import com.jeiel85.toktok.core.Pop
import com.jeiel85.toktok.core.Popping
import com.jeiel85.toktok.core.Glass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

class MainActivity : ComponentActivity() {
    private lateinit var sound: Sound
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sound = Sound(this)
        val sp = getSharedPreferences("play", Context.MODE_PRIVATE)
        setContent {
            var number by remember { mutableIntStateOf(sp.getInt("glass", 1)) }
            var album by rememberSaveable { mutableStateOf(false) }
            var on by remember { mutableStateOf(sp.getBoolean("sound", true)) }
            val popping = remember(number) { Popping(Glass(number), sp.getString("log", "").orEmpty()) }
            val hour = if (album) DRINKS[0] else popping.glass.drink
            sound.on = on
            LaunchedEffect(hour) { (if (hour.ground.luminance() < .4f) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0)).let { enableEdgeToEdge(it, it) } }
            MaterialTheme(lightColorScheme(primary = hour.ink, surface = hour.ground, onSurface = hour.ink)) {
                Box(Modifier.fillMaxSize().background(hour.ground)) {
                    if (album) Album(if (popping.done) number else number - 1, hour) { album = false }
                    else key(number) {
                        Play(popping, sound, on, { on = !on; sp.edit { putBoolean("sound", on) } }, { sp.edit { putString("log", it) } }, { album = true }) {
                            sp.edit { putInt("glass", number + 1); putString("log", "") }; number++
                        }
                    }
                }
            }
        }
    }
    override fun onDestroy() { sound.release(); super.onDestroy() }
}

private val WORDS = listOf("톡 하고 터질 때마다 마음이 가벼워져요.", "큰 무리를 기다려도, 작은 무리부터 터뜨려도 좋아요.", "막히면 방울이 알아서 섞여요.", "무지개 방울은 아껴 두어도 돼요.", "시원한 한 잔, 천천히 즐겨요.")

private class Fly(var at: Offset, val speed: Offset, var life: Float, val size: Float, val beat: Float)

@Composable
private fun Play(popping: Popping, sound: Sound, soundOn: Boolean, setSound: () -> Unit, save: (String) -> Unit, album: () -> Unit, next: () -> Unit) {
    val glass = popping.glass; val drink = glass.drink
    val haptic = LocalHapticFeedback.current
    var version by remember { mutableIntStateOf(0) }
    var time by remember { mutableFloatStateOf(0f) }
    var finished by remember { mutableStateOf(popping.done) }
    // The bubbles a finger is resting on would pop: they are ringed until it lifts. And the bubble that last would not pop (it shakes its head).
    var held by remember { mutableStateOf(emptySet<Int>()) }
    var refused by remember { mutableIntStateOf(-1) }
    var nudge by remember { mutableFloatStateOf(1f) }
    // What is drawn runs a little behind what has happened: the glass as it is shown, the pops still to be shown,
    // and how far the first of them has come (stage 1: bubbles pop, stage 2: the rest rises).
    var shown by remember { mutableStateOf(IntArray(glass.cells) { popping.at(it) }) }
    val pending = remember { ArrayDeque<Pop>() }
    var stage by remember { mutableIntStateOf(1) }
    var moving by remember { mutableFloatStateOf(0f) }
    val flies = remember { ArrayList<Fly>() }
    /** Shows at once all that has happened. */
    fun catchUp() { pending.clear(); stage = 1; moving = 0f; shown = IntArray(glass.cells) { popping.at(it) } }

    /** Presses the bubble on [cell]: its bunch pops, or it shakes when it is alone. */
    fun go(cell: Int): Boolean {
        catchUp()
        val pops = popping.press(cell)
        held = emptySet(); version++
        if (pops == null) { refused = cell; nudge = 0f; sound.tok(.1f); return false }
        // The glass is still shown as it lay: the pop is shown first, then the rise, then a stir if one followed.
        pending += pops; shown = pops.first().before
        // The pressed bubble of a large bunch popped too, though a big or rainbow bubble took its place.
        val many = pops.first().let { it.gone.size + if (it.born >= 0) 1 else 0 }
        sound.place(many / 2); if (many >= Glass.FOR_BIG) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        save(popping.log)
        return true
    }

    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val px = LocalDensity.current.density
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
        // The bars stand beside the board only where the window is wide enough for a column of them; a window a little wider than tall keeps them above and below.
        val wide = w > h && w >= 500 * px; val bar = 60 * px; val gap = 12 * px; val chips = 44 * px
        // On a screen wider than tall the glass takes the whole height and the bars stand in the column beside it, which is never narrower than three goals need.
        val side = if (wide) maxOf(.42f, 300 * px / w).coerceAtMost(.62f) else 1f
        val area = if (wide) Rect(gap, gap, w * (1f - side), h - gap) else Rect(gap, bar + chips, w - gap, h - bar - 4 * px)
        val tray = remember(w, h) { Tray(glass, area, 72 * px) }
        val c = tray.cell

        LaunchedEffect(w, h) {
            var last = 0L
            while (true) withFrameNanos { t ->
                val dt = if (last == 0L) 0f else ((t - last) / 1e9f).coerceAtMost(.04f); last = t
                val pop = pending.firstOrNull()
                if (pop != null) {
                    moving += dt / if (stage == 1) (if (pop.mixed) .24f else .19f) else .21f
                    if (moving >= 1f) {
                        moving = 0f
                        // The bubbles have popped: the glass is shown as it lies after the rise, each bubble still as low as it was.
                        if (stage == 1) { shown = pop.after; stage = 2 }
                        else { pending.removeFirst(); stage = 1; pending.firstOrNull()?.let { shown = it.before; if (it.mixed) sound.tok(.2f) } }
                    }
                } else if (!finished && popping.done) { finished = true; sound.bowl(); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                // The glass is drawn anew only while something in it moves.
                if (finished || pop != null || flies.isNotEmpty() || nudge < 1f) time += dt
                if (nudge < 1f) nudge = (nudge + dt / .32f).coerceAtMost(1f)
                flies.removeAll { f -> f.at += f.speed * dt; f.life -= dt * .16f; f.life <= 0 }
                if (finished && flies.size < 30 && Random.nextFloat() < dt * 7) flies += Fly(Offset(Random.nextFloat() * w, h * (.35f + Random.nextFloat() * .6f)), Offset((Random.nextFloat() - .5f) * 16 * px, -(18 + Random.nextFloat() * 34) * px), 1f, (2.2f + Random.nextFloat() * 4f) * px, Random.nextFloat() * 6f)
            }
        }

        val saying = if (version >= 0 && finished) "${glass.number}번째 잔을 ${popping.count}번 터뜨려 완성했어요" else "${glass.number}번째 잔, 가로 ${glass.wide}칸 세로 ${glass.tall}칸"
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = saying }.pointerInput(w, h) {
            awaitEachGesture {
                val down = awaitFirstDown(); if (finished) return@awaitEachGesture
                down.consume(); val from = tray.cellAt(down.position); var off = false; var taken = false
                // A touch that comes while the glass is still moving only brings the picture up to date: a press pops what was seen, not what has risen into its place since.
                val late = pending.isNotEmpty()
                if (late) { catchUp(); version++ }
                // The bunch under the finger is ringed while it rests there.
                else if (from != null) { held = popping.reach(from); version++ }
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    // A touch that the system takes away comes as a lift already used up: nothing pops for that.
                    if (!change.pressed && change.isConsumed) taken = true
                    // A finger that slides off its bubble has changed its mind.
                    if (tray.cellAt(change.position) != from && !off) { off = true; held = emptySet(); version++ }
                    change.consume()
                    if (!change.pressed) break
                }
                if (!off && !taken && !late && from != null) go(from) else if (held.isNotEmpty()) { held = emptySet(); version++ }
            }
        }) {
            time; version
            glass(tray, drink)
            val pop = pending.firstOrNull()
            val ease = moving * moving * (3 - 2 * moving)
            for (cell in held) drawCircle(drink.ink.copy(alpha = .22f), c * .5f, tray.at(cell))
            inGlass(tray) {
                for (cell in 0 until glass.cells) {
                    var at = tray.at(cell); var size = c
                    if (pop != null && stage == 1) {
                        if (pop.mixed) size = c * (1f - moving)
                        else if (cell in pop.gone || cell == pop.born) { popping(shown[cell], at, c, moving); if (cell == pop.born) bubble(pop.left, at, c * ease); continue }
                    } else if (pop != null && stage == 2) { if (pop.mixed) size = c * moving else at += Offset(0f, pop.rose[cell] * c * (1f - ease)) }
                    if (nudge < 1f && cell == refused) at += Offset(sin(nudge * 18.85f) * c * .07f * (1f - nudge), 0f)
                    bubble(shown[cell], at, size)
                }
            }
            for (f in flies) { val a = (f.life * 3).coerceAtMost(1f); drawCircle(Color.White.copy(alpha = .5f * a), f.size, f.at + Offset(sin(time * 2f + f.beat) * 5 * px, 0f), style = Stroke(1.4f * px)); drawCircle(Color.White.copy(alpha = .22f * a), f.size, f.at + Offset(sin(time * 2f + f.beat) * 5 * px, 0f)) }
        }
        // The glass as a screen reader meets it: every bubble by its row, column and kind, and how many of its kind hang together with it.
        if (version >= 0 && !finished) {
            val bunched = IntArray(glass.cells); for (cell in 0 until glass.cells) if (bunched[cell] == 0) popping.bunch(cell).let { b -> for (x in b) bunched[x] = b.size }
            for (cell in 0 until glass.cells) {
                val bubble = popping.at(cell)
                val words = "${cell / glass.wide + 1}행 ${cell % glass.wide + 1}열 ${named(bubble)}" + if (!Glass.plain(bubble)) "" else if (bunched[cell] >= 2) ", 이어진 ${bunched[cell]}개" else ", 혼자"
                Box(Modifier.align(androidx.compose.ui.AbsoluteAlignment.TopLeft).absoluteOffset { IntOffset((tray.at(cell).x - c * .45f).roundToInt(), (tray.at(cell).y - c * .45f).roundToInt()) }.size((c * .9f / px).dp).semantics {
                    contentDescription = words
                    onClick("터뜨리기") { go(cell); true }
                })
            }
        }
        Column(Modifier.align(Alignment.TopEnd).fillMaxWidth(side)) {
            Row(Modifier.fillMaxWidth().height(60.dp).padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${glass.number}번째 잔", fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, color = drink.ink, maxLines = 1, softWrap = false)
                    Text(if (version >= 0) "${popping.count}번 터뜨림 · ${drink.name}" else "", color = drink.ink, fontSize = 14.sp, lineHeight = 19.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                Tool(if (soundOn) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff, if (soundOn) "소리 끄기" else "소리 켜기", drink.ink, setSound)
                Tool(Icons.Outlined.GridView, "완성한 잔 보기", drink.ink, album)
            }
            // What the glass still wants: the kind, and how many of how many are in.
            Row(Modifier.fillMaxWidth().height(44.dp).padding(start = 18.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                for ((kind, many) in glass.wanted) {
                    val got = if (version >= 0) minOf(popping.got(kind), many) else 0
                    Row(Modifier.padding(end = 10.dp).semantics(mergeDescendants = true) { contentDescription = "모을 ${NAMES[kind]} ${many}개 중 ${got}개" }, verticalAlignment = Alignment.CenterVertically) {
                        Canvas(Modifier.size(28.dp)) { bubble(kind, center, size.minDimension * 1.05f, if (got >= many) .45f else 1f) }
                        Text("$got/$many", Modifier.padding(start = 3.dp), color = drink.ink.copy(alpha = if (got >= many) .5f else 1f), fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
        if (!finished) Row(Modifier.align(if (wide) Alignment.BottomEnd else Alignment.BottomCenter).fillMaxWidth(side).heightIn(min = 60.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (glass.number < 3) "같은 방울이 둘 이상 붙어 있으면 눌러서 터뜨려요" else if (glass.number == 3) "다섯 이상 터뜨리면 큰 방울이, 여덟 이상이면 무지개 방울이 생겨요" else "",
                Modifier.weight(1f).padding(start = 4.dp), color = drink.ink, fontSize = 14.sp, lineHeight = 19.sp, maxLines = 3, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Tool(Icons.AutoMirrored.Outlined.Undo, "하나 되돌리기", drink.ink) { if (popping.undo()) { catchUp(); held = emptySet(); version++; save(popping.log); sound.tok(.18f) } }
            Tool(Icons.Outlined.Lightbulb, "하나 터뜨려 주기", drink.ink) { popping.hint()?.let { go(it) } }
        }
        // On a wide screen the panel stays under the top bars, so the sound and album buttons can still be pressed; a window too low for both gives the panel all of its height.
        AnimatedVisibility(finished, Modifier.align(if (wide) Alignment.CenterEnd else Alignment.BottomCenter).padding(top = if (wide && h / px >= 360) 104.dp else 0.dp).fillMaxWidth(side), enter = slideInVertically { it / 2 } + fadeIn()) {
            Column(Modifier.verticalScroll(rememberScrollState()).background(drink.ground.copy(alpha = .9f)).padding(24.dp)) {
                Text("${popping.count}번 터뜨려\n한 잔이 완성됐어요", color = drink.ink, fontSize = 30.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold)
                Text(WORDS[glass.number % WORDS.size], Modifier.padding(top = 8.dp, bottom = 20.dp), color = drink.ink, fontSize = 16.sp)
                Button(next, Modifier.widthIn(max = 360.dp).fillMaxWidth().height(56.dp), shape = RoundedCornerShape(28.dp), colors = ButtonDefaults.buttonColors(drink.ink, drink.ground)) { Text("다음 잔으로", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun Tool(icon: ImageVector, name: String, ink: Color, onClick: () -> Unit) = IconButton(onClick) { Icon(icon, name, tint = ink) }

@Composable
private fun Album(done: Int, hour: Drink, back: () -> Unit) {
    BackHandler(onBack = back)
    LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.fillMaxSize(), contentPadding = WindowInsets.safeDrawing.add(WindowInsets(16.dp, 0.dp, 16.dp, 24.dp)).asPaddingValues(), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(bottom = 8.dp)) {
                IconButton(back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로", tint = hour.ink) }
                Text(if (done == 0) "아직 완성한 잔이\n없어요" else "완성한 잔\n${done}잔", fontSize = 28.sp, lineHeight = 37.sp, fontWeight = FontWeight.Bold, color = hour.ink)
            }
        }
        items(done) { k ->
            val i = done - k
            // Drawn once and off the main thread, so that scrolling only moves pictures.
            val card by produceState<Pair<Glass, ImageBitmap>?>(null, i) { value = withContext(Dispatchers.Default) { Glass(i).let { it to portrait(it) } } }
            val light = card?.first?.drink ?: hour
            Column(Modifier.clip(RoundedCornerShape(20.dp)).background(if (card == null) hour.ink.copy(alpha = .08f) else lerpGround(light))) {
                Canvas(Modifier.fillMaxWidth().aspectRatio(1f).semantics { contentDescription = "${i}번째 잔" }) {
                    card?.let { drawImage(it.second, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Medium) }
                }
                Text("${i}번째 · ${light.name}", Modifier.padding(start = 14.dp, bottom = 12.dp), color = if (card == null) hour.ink else light.ink, fontSize = 14.sp)
            }
        }
    }
}

/** A card is a little apart from the page it lies on, also when both have the same light. */
private fun lerpGround(hour: Drink) = androidx.compose.ui.graphics.lerp(hour.ground, hour.ink, .07f)
