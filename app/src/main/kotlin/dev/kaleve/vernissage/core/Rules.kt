package dev.kaleve.vernissage.core

/**
 * The rules, and how the critic's free text becomes points.
 *
 * Tests on the phone showed what the small model can and cannot do: it says
 * reliably which of a few tasks a drawing shows, but its taste leans towards
 * whatever stands on the right and bends to "10/10" written into a picture. So
 * recognition carries most of the points, lettering forfeits them, and the
 * critic's prize is judged with the two pictures in both orders.
 */

/** What the critic saw in one drawing without knowing the task. */
data class Look(val sees: String, val guess: String, val lettering: Boolean)

/** One comparison of two drawings shown side by side as A and B, with the grades out of 10 if the critic gave them. */
data class Verdict(val winner: Char?, val a: String, val b: String, val gradeA: Int? = null, val gradeB: Int? = null)

const val MATCH_MAX = 3
const val PRIZE = 2

private fun clean(s: String) = s.replace("**", "").replace("*", "").trim()

/** Reads a labelled line; [key] may be a regex alternation, since the labels differ per language. */
private fun field(text: String, key: String): String? =
    Regex("""(?im)^\s*(?:$key)\s*:\s*(.+)$""").find(clean(text))?.groupValues?.get(1)?.trim()?.trim('"', '„', '“', '<', '>')

fun parseLook(text: String): Look {
    val sees = field(text, "SIEHT|SEES").orEmpty()
    val guess = field(text, "RATE|GUESS") ?: sees
    val lettering = field(text, "SCHRIFT|LETTERING")?.lowercase()?.let { it.startsWith("ja") || it.startsWith("yes") } == true
    return Look(sees, guess, lettering)
}

/**
 * Recognition is multiple choice: the critic sees the drawing and a ballot of the
 * real task, [DECOYS] others and "none of these", and picks one. A small model
 * told the task "sees" it in any scribble; offered a choice, it has to tell the
 * task apart. Tested on the Mac: right drawings were picked 41 times out of 42,
 * wrong ones 0 times out of 18. It votes twice with the ballot reshuffled, so no
 * favourite position decides: right both times is [MATCH_MAX], once is 1.
 */
const val DECOYS = 3

/** The ballot with [task] at position [at] among the decoys. "None of these" is always added last by the critic. */
fun ballot(task: String, decoys: List<String>, at: Int): List<String> =
    decoys.take(DECOYS).toMutableList().apply { add(at.coerceIn(0, size), task) }

/** The option the critic chose, 0-based; [options] stands for "none of these". Null if he named no number. */
fun parseChoice(text: String, options: Int): Int? =
    Regex("""\d+""").find(text.replace("*", ""))?.value?.toIntOrNull()?.minus(1)?.takeIf { it in 0..options }

fun recognition(hits: Int): Int = when { hits >= 2 -> MATCH_MAX; hits == 1 -> 1; else -> 0 }

fun parseVerdict(text: String): Verdict {
    val t = clean(text)
    val winner = Regex("""(?:SIEGER|WINNER)\W*([AB])\b""").findAll(t).lastOrNull()?.groupValues?.get(1)?.first()
    fun raw(side: Char) = Regex("""(?m)^\s*$side\s*:\s*(.+)$""").find(t)?.groupValues?.get(1)
    fun line(side: Char) = raw(side)?.replace(Regex("""^\s*\d+\s*(/\s*10)?\s*[.:,]?\s*"""), "")?.trim().orEmpty()
    fun grade(side: Char) = raw(side)?.let { Regex("""^\s*(\d+)\s*/\s*10""").find(it) }?.groupValues?.get(1)?.toInt()?.takeIf { it in 0..10 }
    return Verdict(winner, line('A'), line('B'), grade('A'), grade('B'))
}

/** How far apart the summed grades must be before the critic's preference counts. */
const val PRIZE_MARGIN = 2

/**
 * Who gets the prize. [first] shows player 0 as A, [second] shows player 0 as B.
 * The critic favours whatever hangs on the right (on the phone it named B in six
 * comparisons out of six), so its stated winner says little. Each drawing is graded
 * once on each side, though, and summing both grades cancels that lean. Only a clear
 * gap wins; without grades, both stated winners must agree. Null means no prize.
 */
fun prizeWinner(first: Verdict, second: Verdict): Int? {
    val a1 = first.gradeA; val b1 = first.gradeB; val a2 = second.gradeA; val b2 = second.gradeB
    if (a1 != null && b1 != null && a2 != null && b2 != null) {
        val p0 = a1 + b2; val p1 = b1 + a2
        return when { p0 - p1 >= PRIZE_MARGIN -> 0; p1 - p0 >= PRIZE_MARGIN -> 1; else -> null }
    }
    return when {
        first.winner == 'A' && second.winner == 'B' -> 0
        first.winner == 'B' && second.winner == 'A' -> 1
        else -> null
    }
}

/** Points for one drawing in one round. */
fun points(match: Int, lettering: Boolean, prize: Boolean): Int =
    if (lettering) 0 else match.coerceIn(0, MATCH_MAX) + if (prize) PRIZE else 0
