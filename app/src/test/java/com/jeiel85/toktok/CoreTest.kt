package com.jeiel85.toktok

import com.jeiel85.toktok.core.Glass
import com.jeiel85.toktok.core.Popping
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class CoreTest {
    private val glasses = (1..30).map { Glass(it) }
    private fun Popping.lying() = IntArray(glass.cells) { at(it) }
    private val big = Glass.BIG; private val rainbow = Glass.RAINBOW

    /** What a press on [cell] should pop, worked out here without the game's help. */
    private fun reach(lying: IntArray, wide: Int, cell: Int): Set<Int> {
        fun beside(c: Int) = listOfNotNull(if (c % wide > 0) c - 1 else null, if (c % wide < wide - 1) c + 1 else null, if (c >= wide) c - wide else null, if (c + wide < lying.size) c + wide else null)
        val gone = HashSet<Int>(); val todo = ArrayDeque(listOf(cell))
        if (lying[cell] < Glass.KINDS) { while (todo.isNotEmpty()) { val c = todo.removeFirst(); if (gone.add(c)) todo += beside(c).filter { lying[it] == lying[cell] } }; return if (gone.size >= 2) gone else emptySet() }
        while (todo.isNotEmpty()) {
            val s = todo.removeFirst(); if (!gone.add(s)) continue
            val hit = if (lying[s] == big) lying.indices.filter { abs(it % wide - s % wide) <= 1 && abs(it / wide - s / wide) <= 1 } else lying.indices.filter { lying[it] == lying[s] - rainbow }
            for (c in hit) if (lying[c] < Glass.KINDS) gone += c else todo += c
        }
        return gone
    }
    /** A glass of [number] whose bubbles lie as [rows] say, top row first: a digit for a kind, B for a big bubble, a letter from a for a rainbow bubble of kinds 0 on. */
    private fun laid(number: Int, vararg rows: String): Popping {
        val glass = Glass(number); assertEquals(glass.tall, rows.size); assertTrue(rows.all { it.length == glass.wide })
        return Popping(glass, rows.joinToString("").map { if (it == 'B') big else if (it.isDigit()) it - '0' else rainbow + (it - 'a') }.toIntArray())
    }

    @Test fun `every glass starts with something to press, asks for more as the numbers go up, and is the same each time`() {
        for (glass in glasses) {
            val g = Popping(glass); val lying = g.lying()
            assertTrue(lying.all { it in 0 until glass.kinds }); assertTrue("glass ${glass.number} has nothing to press", lying.indices.any { g.can(it) })
            assertArrayEquals(lying, Popping(Glass(glass.number)).lying()); assertEquals(0, g.count); assertFalse(g.done); assertEquals("", g.log)
            assertTrue(glass.wanted.isNotEmpty() && glass.wanted.keys.all { it in 0 until glass.kinds } && glass.wanted.values.all { it in 20..90 })
            for (kind in 0 until Glass.KINDS) assertEquals(0, g.got(kind))
        }
        assertEquals(1, glasses[0].wanted.size); assertEquals(3, glasses[29].wanted.size); assertEquals(3, glasses[0].kinds); assertEquals(Glass.KINDS, glasses[29].kinds)
        assertTrue(glasses.zipWithNext().all { (a, b) -> a.cells <= b.cells && a.kinds <= b.kinds && a.wanted.size <= b.wanted.size })
    }

    @Test fun `a press pops the whole bunch, the rest rises and new bubbles come up from the bottom`() {
        var pops = 0; var refused = 0; var bigs = 0; var rainbows = 0; var set = 0
        for (glass in glasses.filter { it.number % 2 == 1 }) {
            val g = Popping(glass); val random = Random(glass.number); val wide = glass.wide; val tall = glass.tall
            repeat(160) {
                if (g.done) return@repeat
                val cell = random.nextInt(glass.cells); val was = g.lying(); val count = g.count; val had = (0 until Glass.KINDS).map { g.got(it) }
                val want = reach(was, wide, cell)
                assertEquals(want.isNotEmpty(), g.can(cell)); assertEquals(want, g.reach(cell))
                val made = g.press(cell)
                if (want.isEmpty()) { refused++; assertNull(made); assertArrayEquals(was, g.lying()); assertEquals(count, g.count); return@repeat }
                pops++; assertEquals(count + 1, g.count); val pop = made!!.first(); assertFalse(pop.mixed); assertArrayEquals(was, pop.before)
                // A bunch of five leaves a big bubble where it was pressed, one of eight a rainbow bubble of its kind; nothing else does.
                val leaves = if (was[cell] >= Glass.KINDS || want.size < Glass.FOR_BIG) -1 else if (want.size >= Glass.FOR_RAINBOW) rainbow + was[cell] else big
                if (leaves == big) bigs++; if (leaves >= rainbow) rainbows++; if (was[cell] >= Glass.KINDS) set++
                assertEquals(if (leaves < 0) -1 else cell, pop.born); assertEquals(leaves, pop.left); assertEquals(if (leaves < 0) want else want - cell, pop.gone)
                // Every plain bubble that popped is gathered, also the one a big or rainbow bubble took the place of.
                for (kind in 0 until Glass.KINDS) assertEquals(had[kind] + want.count { was[it] == kind }, g.got(kind))
                // Column by column: what is left keeps its order and lies from the top, and under it are as many new plain bubbles as went.
                for (x in 0 until wide) {
                    val left = (0 until tall).filter { y -> y * wide + x !in pop.gone }; val fresh = tall - left.size
                    for ((to, y) in left.withIndex()) { assertEquals(if (y * wide + x == cell && leaves >= 0) leaves else was[y * wide + x], pop.after[to * wide + x]); assertEquals(y - to, pop.rose[to * wide + x]) }
                    for (y in left.size until tall) { assertTrue(pop.after[y * wide + x] in 0 until glass.kinds); assertEquals(fresh, pop.rose[y * wide + x]) }
                }
                // After it all there is something to press, and the glass lies as the last thing told says.
                assertArrayEquals(made.last().after, g.lying()); assertTrue(made.size <= 2 && made.drop(1).all { it.mixed })
                if (!g.done) assertTrue(g.lying().indices.any { g.can(it) })
            }
            assertNull(g.press(-1)); assertNull(g.press(glass.cells)); assertFalse(g.can(-1))
        }
        assertTrue("$pops pops, $refused refused, $bigs big, $rainbows rainbow, $set set off", pops > 900 && refused > 150 && bigs > 40 && rainbows >= 3 && set > 20)
    }

    @Test fun `a big bubble pops all around it, a rainbow bubble all of its kind, and one sets off the other`() {
        // Five in a row leave a big bubble where the press was; it stays at the top while the others rise.
        var g = laid(2, "000001", "121212", "212121", "121212", "212121", "121212", "212121")
        var pop = g.press(2)!!.first()
        assertEquals(2, pop.born); assertEquals(setOf(0, 1, 3, 4), pop.gone); assertEquals(big, g.at(2)); assertEquals(5, g.got(0)); assertEquals(1, g.at(0)); assertEquals(2, g.at(1))
        // Pressed, it pops the bubbles beside and under it, and itself.
        val was = g.lying(); pop = g.press(2)!!.first()
        assertEquals(setOf(1, 2, 3, 7, 8, 9), pop.gone); assertEquals(-1, pop.born); assertEquals(5, g.got(0)); assertEquals(listOf(1, 3, 7, 8, 9).count { was[it] == 1 }, g.got(1)); assertEquals(listOf(1, 3, 7, 8, 9).count { was[it] == 2 }, g.got(2))
        // Eight together leave a rainbow bubble of their kind.
        g = laid(2, "000000", "002121", "212121", "121212", "212121", "121212", "212121")
        pop = g.press(7)!!.first()
        assertEquals(7, pop.born); assertEquals(setOf(0, 1, 2, 3, 4, 5, 6), pop.gone); assertEquals(8, g.got(0)); assertEquals(rainbow + 0, pop.after[1]); assertTrue(g.can(1))
        // A rainbow bubble pops every bubble of its kind, wherever it lies, and nothing else.
        g = laid(2, "b02020", "121212", "202020", "121212", "202020", "121212", "202020")
        pop = g.press(0)!!.first()
        assertEquals((0 until 42).filter { it == 0 || it / 6 % 2 == 1 && it % 2 == 0 }.toSet(), pop.gone); assertEquals(9, g.got(1)); assertEquals(0, g.got(0) + g.got(2))
        // A big bubble sets off the rainbow bubble and the big bubble it catches. A rainbow bubble takes plain bubbles only: the big bubble far away stays.
        val rows = arrayOf("020202", "1Bc101", "02B202", "101010", "020202", "10101B", "020200")
        g = laid(2, *rows); pop = g.press(7)!!.first()
        val around = setOf(0, 1, 2, 6, 7, 8, 12, 13, 14); val next = setOf(7, 8, 9, 13, 14, 15, 19, 20, 21); val twos = rows.joinToString("").indices.filter { rows.joinToString("")[it] == '2' }.toSet()
        assertEquals(around + next + twos, pop.gone); assertEquals(-1, pop.born); assertFalse(35 in pop.gone); assertTrue(pop.after.contains(big))
        // Alone, a plain bubble does nothing; the three of a kind in the bottom corner (the last two of the row and the one above the last) are a bunch.
        g = laid(2, "012012", "120120", "201201", "012012", "120120", "201201", "012011")
        assertFalse(g.can(0)); assertNull(g.press(0)); assertTrue(g.can(41)); assertEquals(setOf(35, 40, 41), g.reach(41)); assertEquals(setOf(0), g.bunch(0))
    }

    @Test fun `with no bunch left the bubbles are stirred until there is one`() {
        val g = laid(2, "012012", "120120", "201201", "012012", "120120", "201201", "012012")
        assertTrue(g.lying().indices.none { g.can(it) })
        val stir = g.stir()!!
        assertTrue(stir.mixed && stir.gone.isEmpty() && stir.born == -1 && stir.left == -1); assertEquals(stir.before.sorted(), stir.after.sorted()); assertArrayEquals(stir.after, g.lying())
        assertTrue(g.lying().indices.any { g.can(it) }); assertNull(g.stir()); assertEquals(0, g.count)
        // A last press that leaves nothing to press is followed by a stir, told after the pop.
        val h = laid(2, "012012", "120120", "201201", "012012", "120120", "201201", "012011")
        var stirs = 0; var presses = 0
        while (!h.done && presses < 4000) { val cell = h.lying().indices.first { h.can(it) }; val made = h.press(cell)!!; presses++; if (made.size == 2) { stirs++; assertTrue(made[1].mixed); assertArrayEquals(made[0].after, made[1].before) } }
        assertTrue(h.done); println("pressing the first bunch each time: $presses presses, $stirs stirs")
    }

    @Test fun `help fills every glass`() {
        val told = StringBuilder()
        for (glass in glasses) {
            val g = Popping(glass); var bigs = 0; var rainbows = 0
            while (!g.done && g.count < 400) { val cell = g.hint()!!; assertTrue(g.can(cell)); val pop = g.press(cell)!!.first(); if (pop.left == big) bigs++ else if (pop.left >= rainbow) rainbows++ }
            told.append("${glass.number}:${glass.wide}x${glass.tall}/${glass.kinds} ${glass.wanted.values.first()}x${glass.wanted.size} ${g.count}p ${bigs}b ${rainbows}r; ")
            assertTrue("glass ${glass.number}: after ${g.count} presses ${glass.wanted.map { (k, n) -> "${g.got(k)}/$n" }}", g.done)
            assertNull(g.hint()); assertTrue(g.lying().indices.none { g.can(it) }); assertNull(g.press(0))
        }
        println(told)
    }

    @Test fun `taking back returns the glass press by press`() {
        val glass = glasses[8]; val g = Popping(glass); val seen = ArrayList<Triple<List<Int>, String, List<Int>>>()
        assertFalse(g.undo())
        repeat(12) { seen += Triple(g.lying().toList(), g.log, (0 until Glass.KINDS).map { k -> g.got(k) }); g.press(g.hint()!!) }
        for (was in seen.reversed()) { assertTrue(g.undo()); assertEquals(was, Triple(g.lying().toList(), g.log, (0 until Glass.KINDS).map { k -> g.got(k) })) }
        assertFalse(g.undo()); assertEquals(0, g.count)
    }

    @Test fun `a glass comes back from its log, and a log that could not have been played is not used`() {
        val glass = glasses[5]; val g = Popping(glass)
        repeat(10) { g.press(g.hint()!!) }
        val back = Popping(glass, g.log)
        assertEquals(g.log, back.log); assertArrayEquals(g.lying(), back.lying()); assertEquals(10, back.count); assertEquals((0 until Glass.KINDS).map { g.got(it) }, (0 until Glass.KINDS).map { back.got(it) })
        val fresh = Popping(glass); val alone = fresh.lying().indices.firstOrNull { !fresh.can(it) }
        for (bad in listOfNotNull("x", "-1", "${glass.cells}", "1-2", "${g.log},q", alone?.toString())) { val made = Popping(glass, bad); assertEquals("log $bad", "", made.log); assertArrayEquals(fresh.lying(), made.lying()) }
        val whole = Popping(glass); while (!whole.done) whole.press(whole.hint()!!)
        assertTrue(Popping(glass, whole.log).done); assertEquals("", Popping(glass, whole.log + ",0").log)
    }
}
