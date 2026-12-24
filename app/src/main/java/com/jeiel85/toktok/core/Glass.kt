package com.jeiel85.toktok.core

import kotlin.random.Random

/**
 * Glass [number]: a fizzy drink full of bubbles, from which some kinds are to be gathered. A press on a bubble that touches another of its kind
 * pops the whole bunch; the bubbles below rise, and new ones come up from the bottom.
 * The number seeds everything, so a glass is the same for everyone.
 */
class Glass(val number: Int) {
    val wide = if (number <= 3) 6 else if (number <= 15) 7 else 8
    val tall = if (number <= 3) 7 else if (number <= 9) 8 else 9
    /** How many kinds of bubbles are in the glass. */
    val kinds = if (number <= 2) 3 else if (number <= 8) 4 else if (number <= 20) 5 else KINDS
    /** What is to be gathered: kind -> how many. */
    val wanted: Map<Int, Int>
    val cells get() = wide * tall

    init {
        val random = Random(number * 7919L + 101)
        val sorts = if (number <= 2) 1 else if (number <= 7) 2 else 3
        // With six kinds the bunches are small, so less of each is asked for.
        val each = if (sorts == 1) 40 + number * 10 else if (sorts == 2) 22 + number * 3 else if (kinds < KINDS) 30 + number * 2 else (16 + number).coerceAtMost(60)
        wanted = (0 until kinds).shuffled(random).take(sorts).sorted().associateWith { each }
    }

    companion object {
        const val KINDS = 6
        /** A bunch of this many or more leaves a big bubble where it was pressed, which pops everything around it. */
        const val FOR_BIG = 5
        /** A bunch of this many or more leaves a rainbow bubble instead, which pops every bubble of the bunch's kind. */
        const val FOR_RAINBOW = 8
        /** What lies in a cell: a kind from 0, [BIG], or [RAINBOW] plus the kind a rainbow bubble pops. */
        const val BIG = 6
        const val RAINBOW = 8
        fun plain(bubble: Int) = bubble in 0 until KINDS
        fun rainbow(bubble: Int) = bubble >= RAINBOW
        /** The kind of a plain bubble, or the kind a rainbow bubble pops; -1 for a big bubble. */
        fun kind(bubble: Int) = if (bubble < KINDS) bubble else if (bubble >= RAINBOW) bubble - RAINBOW else -1
    }
}
