package com.jeiel85.toktok.core

import kotlin.math.abs
import kotlin.random.Random

/**
 * What a press did: in the glass as it lay [before], the bubbles on the cells [gone] popped, the big or rainbow bubble [left] came to be on the cell [born]
 * (both -1 for none), and the glass lay as [after] once the rest had risen and new bubbles had come up; [rose] tells for every cell of [after] how many rows its bubble came up.
 * Where [mixed] is true nothing popped: no bunch was left, and the bubbles were stirred.
 */
class Pop(val before: IntArray, val gone: Set<Int>, val born: Int, val left: Int, val after: IntArray, val rose: IntArray, val mixed: Boolean)

/** One glass being played: the presses made so far. [log] is an earlier [Popping.log]. */
class Popping(val glass: Glass, log: String = "") {
    private val wide = glass.wide; private val tall = glass.tall
    private val lying = IntArray(glass.cells)
    private var random = Random(0)
    private val presses = ArrayList<Int>()
    private val gathered = IntArray(Glass.KINDS)

    /** For the tests alone: a glass whose bubbles lie as [laid]. */
    internal constructor(glass: Glass, laid: IntArray) : this(glass) { laid.copyInto(lying) }

    init {
        reset()
        // A log is used only when every press in it could have been made.
        val old = log.split(",").filter { it.isNotEmpty() }
        if (!old.all { press -> press.toIntOrNull()?.let { press(it) } != null }) reset()
    }

    /** The bubble on [cell]: cells are counted row by row from the top left. */
    fun at(cell: Int) = lying[cell]
    /** How many bubbles of [kind] have been gathered. */
    fun got(kind: Int) = gathered[kind]
    val log get() = presses.joinToString(",")
    /** How many presses have been made. */
    val count get() = presses.size
    val done get() = glass.wanted.all { (kind, many) -> gathered[kind] >= many }

    fun reset() {
        random = Random(glass.number * 7919L + 103); presses.clear(); gathered.fill(0)
        do for (c in lying.indices) lying[c] = random.nextInt(glass.kinds) while (!pressable())
    }

    private fun beside(c: Int) = sequence {
        if (c % wide > 0) yield(c - 1); if (c % wide < wide - 1) yield(c + 1)
        if (c >= wide) yield(c - wide); if (c + wide < lying.size) yield(c + wide)
    }

    /** The bunch [cell] belongs to: the plain bubbles of its kind that touch one another, side to side. A big or rainbow bubble is alone. */
    fun bunch(cell: Int): Set<Int> {
        if (cell !in lying.indices) return emptySet()
        val kind = lying[cell]; val out = LinkedHashSet<Int>(); out += cell
        if (!Glass.plain(kind)) return out
        val queue = ArrayDeque(listOf(cell))
        while (queue.isNotEmpty()) for (n in beside(queue.removeFirst())) if (lying[n] == kind && out.add(n)) queue += n
        return out
    }

    private fun pressable() = lying.indices.any { !Glass.plain(lying[it]) || beside(it).any { n -> lying[n] == lying[it] } }

    /** Whether a press on [cell] pops anything: a big or rainbow bubble always does, a plain one when another of its kind touches it. */
    fun can(cell: Int) = !done && cell in lying.indices && (!Glass.plain(lying[cell]) || beside(cell).any { lying[it] == lying[cell] })

    /** What a press on [cell] would pop; nothing is changed. Empty when the press does nothing. */
    fun reach(cell: Int): Set<Int> {
        if (!can(cell)) return emptySet()
        if (Glass.plain(lying[cell])) return bunch(cell)
        // A big bubble pops the eight around it, a rainbow bubble every plain bubble of its kind; a big or rainbow bubble caught by one goes off too.
        val gone = LinkedHashSet<Int>(); val queue = ArrayDeque(listOf(cell))
        while (queue.isNotEmpty()) {
            val s = queue.removeFirst(); if (!gone.add(s)) continue
            val b = lying[s]
            val caught = if (b == Glass.BIG) lying.indices.filter { abs(it % wide - s % wide) <= 1 && abs(it / wide - s / wide) <= 1 }
            else if (Glass.rainbow(b)) lying.indices.filter { lying[it] == Glass.kind(b) } else emptyList()
            for (c in caught) if (Glass.plain(lying[c])) gone += c else if (c !in gone) queue += c
        }
        return gone
    }

    /** Presses the bubble on [cell]. Returns what followed (the pop, and a stir after it when no bunch was left), or null when the press does nothing. */
    fun press(cell: Int): List<Pop>? {
        if (!can(cell)) return null
        val before = lying.copyOf(); val gone = HashSet(reach(cell)); var born = -1
        // A large bunch leaves a big or rainbow bubble where it was pressed.
        if (Glass.plain(before[cell]) && gone.size >= Glass.FOR_BIG) { born = cell; lying[cell] = if (gone.size >= Glass.FOR_RAINBOW) Glass.RAINBOW + before[cell] else Glass.BIG }
        for (c in gone) if (Glass.plain(before[c])) gathered[before[c]]++
        if (born >= 0) gone -= born
        presses += cell
        // What is left rises, and new bubbles come up from the bottom.
        val rose = IntArray(lying.size); val now = lying.copyOf()
        for (x in 0 until wide) {
            var to = 0
            for (y in 0 until tall) { val c = y * wide + x; if (c !in gone) { val at = to * wide + x; lying[at] = now[c]; rose[at] = y - to; to++ } }
            val fresh = tall - to
            for (y in to until tall) { lying[y * wide + x] = random.nextInt(glass.kinds); rose[y * wide + x] = fresh }
        }
        val out = arrayListOf(Pop(before, gone, born, if (born < 0) -1 else now[born], lying.copyOf(), rose, false))
        stir()?.let { out += it }
        return out
    }

    /** With no bunch left the bubbles are stirred until there is one; null when there is something to press, or the glass is done. */
    internal fun stir(): Pop? {
        if (done || pressable()) return null
        val before = lying.copyOf(); var tries = 0
        do { lying.shuffle(random); tries++ } while (!pressable() && tries < 500)
        // Kinds that cannot be brought together by stirring (one of each) are dealt anew.
        while (!pressable()) for (c in lying.indices) lying[c] = random.nextInt(glass.kinds)
        return Pop(before, emptySet(), -1, -1, lying.copyOf(), IntArray(lying.size), true)
    }

    /** Takes the last press back; false when there is none, or the glass is done. */
    fun undo(): Boolean {
        if (presses.isEmpty() || done) return false
        val keep = presses.dropLast(1); reset()
        for (cell in keep) press(cell)
        return true
    }

    /** A good press: the one that pops most of what is still wanted, a little more for a bunch that leaves a big or rainbow bubble; null when the glass is done. */
    fun hint(): Int? {
        if (done) return null
        val seen = HashSet<Int>(); var best = -1; var most = -1
        for (cell in lying.indices) {
            if (cell in seen || !can(cell)) continue
            val gone = reach(cell); if (Glass.plain(lying[cell])) seen += gone
            var worth = gone.sumOf { c -> val k = lying[c]; if (!Glass.plain(k)) 0 else if ((glass.wanted[k] ?: 0) > gathered[k]) 10 else 1 }
            if (Glass.plain(lying[cell])) worth += if (gone.size >= Glass.FOR_RAINBOW) 30 else if (gone.size >= Glass.FOR_BIG) 12 else 0
            if (worth > most) { most = worth; best = cell }
        }
        return if (best < 0) null else best
    }
}
