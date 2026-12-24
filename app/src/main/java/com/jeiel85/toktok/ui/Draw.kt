package com.jeiel85.toktok.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.jeiel85.toktok.core.Glass
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/** The drink a glass holds. */
class Drink(val name: String, ground: Long, drink: Long, ink: Long) { val ground = Color(ground); val drink = Color(drink); val ink = Color(ink) }
val DRINKS = listOf(Drink("레몬 에이드", 0xFFFFF8E3, 0xFFFFEDB5, 0xFF5A4520), Drink("딸기 소다", 0xFFFFF0F1, 0xFFFFD9DE, 0xFF5E2B38), Drink("청포도 에이드", 0xFFF1F8EC, 0xFFDDF0D2, 0xFF2F4A2C), Drink("밤의 블루 소다", 0xFF182238, 0xFF27375A, 0xFFE7EEFB))
val Glass.drink get() = DRINKS[(number - 1) % DRINKS.size]
/** The kinds of bubbles by name: each has its own colour and its own fruit inside. */
val NAMES = listOf("레몬", "딸기", "청포도", "블루베리", "복숭아", "민트")
private val TINT = listOf(0xFFF6C445, 0xFFF2788F, 0xFF8FD06B, 0xFF7C88E0, 0xFFF7A873, 0xFF5CC8C0).map { Color(it) }
private val BOW = listOf(0xFFF2788F, 0xFFF6C445, 0xFF8FD06B, 0xFF7C88E0).map { Color(it) }
/** What a screen reader calls the bubble [value]. */
fun named(value: Int) = if (value == Glass.BIG) "큰 방울" else if (Glass.rainbow(value)) "${NAMES[Glass.kind(value).mod(NAMES.size)]} 무지개 방울" else NAMES[value.mod(NAMES.size)]

/** Where the cells of a glass lie in [area]; the same for the screen and the touches. */
class Tray(val glass: Glass, area: Rect, most: Float) {
    /** A split screen can leave no room at all; the cells are then small, never of no size. */
    val cell = minOf(area.width / (glass.wide + .5f), area.height / (glass.tall + .7f), most).coerceAtLeast(4f)
    val left = area.center.x - glass.wide * cell / 2
    val top = area.center.y - glass.tall * cell / 2
    val board = Rect(left, top, left + glass.wide * cell, top + glass.tall * cell)
    fun at(c: Int) = Offset(left + (c % glass.wide + .5f) * cell, top + (c / glass.wide + .5f) * cell)
    fun cellAt(p: Offset): Int? {
        val x = floor((p.x - left) / cell).toInt(); val y = floor((p.y - top) / cell).toInt()
        return if (x in 0 until glass.wide && y in 0 until glass.tall) y * glass.wide + x else null
    }
}

/** The fruit a plain bubble of [kind] carries, drawn about [o] in a square of side [s]. */
private fun DrawScope.fruit(kind: Int, o: Offset, s: Float, alpha: Float) {
    fun p(x: Float, y: Float) = Offset(o.x + x * s, o.y + y * s)
    val white = Color.White.copy(alpha = .9f * alpha); val dark = lerp(TINT[kind], Color.Black, .38f).copy(alpha = alpha)
    when (kind) {
        0 -> { // a slice of lemon
            drawCircle(white, s * .27f, o); drawCircle(TINT[0].copy(alpha = alpha), s * .22f, o)
            for (k in 0 until 3) { val a = k * PI.toFloat() / 3; drawLine(white, p(cos(a) * .22f, sin(a) * .22f), p(-cos(a) * .22f, -sin(a) * .22f), s * .035f) }
        }
        1 -> { // a strawberry with its cap
            drawPath(Path().apply { moveTo(o.x - s * .22f, o.y - s * .1f); cubicTo(o.x - s * .26f, o.y + s * .12f, o.x - s * .08f, o.y + s * .3f, o.x, o.y + s * .3f); cubicTo(o.x + s * .08f, o.y + s * .3f, o.x + s * .26f, o.y + s * .12f, o.x + s * .22f, o.y - s * .1f); cubicTo(o.x + s * .12f, o.y - s * .2f, o.x - s * .12f, o.y - s * .2f, o.x - s * .22f, o.y - s * .1f); close() }, dark)
            for ((x, y) in listOf(-.08f to 0f, .08f to 0f, 0f to .13f)) drawCircle(white, s * .025f, p(x, y))
            drawPath(Path().apply { moveTo(o.x - s * .16f, o.y - s * .16f); lineTo(o.x, o.y - s * .08f); lineTo(o.x + s * .16f, o.y - s * .16f); lineTo(o.x, o.y - s * .24f); close() }, Color(0xFF5DA654).copy(alpha = alpha))
        }
        2 -> { for ((x, y) in listOf(-.12f to -.08f, .12f to -.08f, 0f to .1f)) { drawCircle(dark, s * .13f, p(x, y)); drawCircle(white.copy(alpha = .5f * alpha), s * .04f, p(x - .04f, y - .04f)) } } // three grapes
        3 -> { drawCircle(dark, s * .22f, o); for (k in 0 until 5) { val a = k * 2 * PI.toFloat() / 5 - PI.toFloat() / 2; drawLine(white, o, p(cos(a) * .09f, sin(a) * .09f), s * .03f, StrokeCap.Round) } } // a blueberry with its crown
        4 -> { // a peach with its crease and leaf
            drawCircle(dark, s * .22f, p(0f, .03f)); drawArc(white.copy(alpha = .6f * alpha), 250f, 130f, false, p(-.2f, -.2f), Size(s * .22f, s * .44f), style = Stroke(s * .03f, cap = StrokeCap.Round))
            drawPath(Path().apply { moveTo(o.x, o.y - s * .17f); quadraticTo(o.x + s * .2f, o.y - s * .34f, o.x + s * .24f, o.y - s * .16f); quadraticTo(o.x + s * .08f, o.y - s * .1f, o.x, o.y - s * .17f); close() }, Color(0xFF5DA654).copy(alpha = alpha))
        }
        else -> { // a leaf of mint
            drawPath(Path().apply { moveTo(o.x - s * .22f, o.y + s * .2f); quadraticTo(o.x - s * .26f, o.y - s * .22f, o.x + s * .22f, o.y - s * .22f); quadraticTo(o.x + s * .22f, o.y + s * .24f, o.x - s * .22f, o.y + s * .2f); close() }, dark)
            drawLine(white, p(-.16f, .15f), p(.14f, -.15f), s * .03f, StrokeCap.Round)
        }
    }
}

/** One bubble, [s] the width of its cell. A plain one has its colour and fruit; a big one is clear with rings; a rainbow one wears a bow of colours around its kind. */
fun DrawScope.bubble(value: Int, at: Offset, s: Float, alpha: Float = 1f) {
    if (s <= 0f || alpha <= 0f) return
    val r = s * .44f
    if (value == Glass.BIG) {
        drawCircle(Color.White.copy(alpha = .5f * alpha), r, at); drawCircle(Color(0xFF8FB7E8).copy(alpha = .9f * alpha), r, at, style = Stroke(s * .05f))
        drawCircle(Color(0xFF8FB7E8).copy(alpha = .7f * alpha), r * .58f, at, style = Stroke(s * .04f)); drawCircle(Color(0xFF8FB7E8).copy(alpha = .8f * alpha), r * .2f, at)
    } else {
        val kind = Glass.kind(value).mod(TINT.size); val tint = TINT[kind]
        drawCircle(tint.copy(alpha = .9f * alpha), r, at); drawCircle(lerp(tint, Color.White, .45f).copy(alpha = alpha), r * .86f, at - Offset(r * .05f, r * .07f))
        fruit(kind, at, s * if (Glass.rainbow(value)) .78f else 1f, alpha)
        if (Glass.rainbow(value)) for ((k, colour) in BOW.withIndex()) drawArc(colour.copy(alpha = alpha), k * 90f - 45f, 90f, false, at - Offset(r, r) * .93f, Size(r * 1.86f, r * 1.86f), style = Stroke(s * .08f))
    }
    drawOval(Color.White.copy(alpha = .75f * alpha), at + Offset(-r * .62f, -r * .7f), Size(r * .42f, r * .26f))
}

/** A bubble that is popping: a ring that widens and fades as [t] goes from 0 to 1. */
fun DrawScope.popping(value: Int, at: Offset, s: Float, t: Float) {
    val tint = if (value == Glass.BIG) Color(0xFF8FB7E8) else TINT[Glass.kind(value).mod(TINT.size)]; val r = s * .44f
    if (t < .35f) bubble(value, at, s * (1f + .5f * t), 1f - t / .35f)
    drawCircle(tint.copy(alpha = (1f - t) * .9f), r * (.9f + .5f * t), at, style = Stroke(s * .07f * (1f - t) + 1f))
    for (k in 0 until 6) { val a = k * PI.toFloat() / 3 + .4f; drawCircle(tint.copy(alpha = (1f - t) * .8f), s * .04f * (1f - t * .5f), at + Offset(cos(a), sin(a)) * (r * (.7f + .8f * t))) }
}

/** The glass the drink stands in. */
fun DrawScope.glass(tray: Tray, drink: Drink) {
    val c = tray.cell; val rim = c * .2f; val b = tray.board
    val out = Rect(b.left - rim, b.top - rim * 1.6f, b.right + rim, b.bottom + rim * 1.5f)
    drawRoundRect(Color.White.copy(alpha = .5f), out.topLeft, out.size, CornerRadius(c * .5f))
    drawRoundRect(drink.drink, Offset(b.left - rim * .45f, b.top - rim * .5f), Size(b.width + rim * .9f, b.height + rim * 1.2f), CornerRadius(c * .36f))
    drawRoundRect(drink.ink.copy(alpha = .16f), out.topLeft, out.size, CornerRadius(c * .5f), style = Stroke(c * .05f))
    drawLine(Color.White.copy(alpha = .7f), Offset(out.left + c * .16f, out.top + c * .6f), Offset(out.left + c * .16f, out.bottom - c * .9f), c * .06f, StrokeCap.Round)
}

/** Draws [block] so that nothing of it shows beyond the drink: new bubbles come in at its bottom edge. */
fun DrawScope.inGlass(tray: Tray, block: DrawScope.() -> Unit) = clipRect(tray.board.left - tray.cell * .08f, tray.board.top - tray.cell * .1f, tray.board.right + tray.cell * .08f, tray.board.bottom + tray.cell * .12f) { block() }

/** A glass as it stood at the start, as a picture for the album. */
fun portrait(glass: Glass, side: Int = 420) = ImageBitmap(side, side).also {
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(it), Size(side.toFloat(), side.toFloat())) {
        val tray = Tray(glass, Rect(0f, 0f, side.toFloat(), side.toFloat()).deflate(side * .03f), side.toFloat())
        val start = com.jeiel85.toktok.core.Popping(glass)
        glass(tray, glass.drink)
        for (c in 0 until glass.cells) bubble(start.at(c), tray.at(c), tray.cell)
    }
}
