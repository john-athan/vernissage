package dev.kaleve.vernissage

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.kaleve.vernissage.ai.Critic
import dev.kaleve.vernissage.core.Lang
import dev.kaleve.vernissage.core.Look
import dev.kaleve.vernissage.core.Topic
import dev.kaleve.vernissage.core.Verdict
import dev.kaleve.vernissage.core.DECOYS
import dev.kaleve.vernissage.core.ballot
import dev.kaleve.vernissage.core.recognition
import dev.kaleve.vernissage.core.points
import dev.kaleve.vernissage.core.prizeWinner
import dev.kaleve.vernissage.paint.Stroke
import dev.kaleve.vernissage.paint.blank
import dev.kaleve.vernissage.paint.pair
import dev.kaleve.vernissage.paint.png
import dev.kaleve.vernissage.paint.render
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.random.Random

/** One task, drawn by every player, then judged. Fields fill in as the critic works. */
class Round(val topic: Topic, val players: Int) {
    val task get() = topic.task
    val pictures = mutableStateListOf<Bitmap?>().apply { repeat(players) { add(null) } }
    val looks = mutableStateListOf<Look?>().apply { repeat(players) { add(null) } }
    val matches = mutableStateListOf<Int?>().apply { repeat(players) { add(null) } }
    val reviews = mutableStateListOf<String?>().apply { repeat(players) { add(null) } }
    /** What the critic took a drawing for when he chose wrong: another task, or "" for none of them. */
    val took = mutableStateListOf<String?>().apply { repeat(players) { add(null) } }
    var prize by mutableStateOf<Int?>(null)
    /** The critic's grades for each player, summed over both sides, when he gave them. */
    var sums by mutableStateOf<Pair<Int, Int>?>(null)
    var failed by mutableStateOf(false)
    var done by mutableStateOf(false)
    val blanks = BooleanArray(players)
    /** The strokes behind each picture, kept so a second phone can draw the same picture. */
    val strokes = arrayOfNulls<List<Stroke>>(players)
    val aspects = FloatArray(players) { 1f }

    fun points(p: Int): Int = if (!done || blanks[p]) 0
        else points(matches[p] ?: 0, looks[p]?.lettering == true, prize == p)
}

/**
 * A whole evening: names, tasks, the running score, and the critic's queue.
 * A guest's phone holds a copy without a [critic]: it only hangs pictures and
 * takes the verdicts the host sends.
 */
class Game(
    val names: List<String>, topics: List<Topic>, val seconds: Int, val lang: Lang,
    private val critic: Critic?, private val store: Store, private val scope: CoroutineScope,
) {
    val solo = names.size == 1
    val rounds = topics.map { Round(it, names.size) }
    var index by mutableIntStateOf(0)
    val round get() = rounds[index]
    val last get() = index == rounds.lastIndex

    private val jobs = mutableListOf<Job>()

    fun total(p: Int) = rounds.sumOf { it.points(p) }

    /** Who draws next in this round: the round's first player takes turns, so nobody always goes first. */
    fun waiting(): Int? = names.indices.map { (index + it) % names.size }.firstOrNull { round.pictures[it] == null }

    /** Takes a finished drawing and queues its judgement; the critic works while the next player draws. */
    /** Hangs a drawing without judging it. */
    fun place(r: Round, player: Int, strokes: List<Stroke>, aspect: Float) {
        r.strokes[player] = strokes; r.aspects[player] = aspect
        r.blanks[player] = blank(strokes)
        r.pictures[player] = render(strokes, 768, aspect)
    }

    fun submit(player: Int, strokes: List<Stroke>, aspect: Float) = submit(round, player, strokes, aspect)

    fun submit(r: Round, player: Int, strokes: List<Stroke>, aspect: Float) {
        val critic = critic ?: return place(r, player, strokes, aspect)
        place(r, player, strokes, aspect)
        jobs += scope.launch {
            try {
                if (r.blanks[player]) {
                    r.looks[player] = Look(lang.blankSees, lang.blankGuess, false); r.matches[player] = 0
                    r.reviews[player] = lang.blankReview
                    return@launch
                }
                val bytes = render(strokes, 512, aspect).png()
                val look = critic.look(lang, bytes); r.looks[player] = look
                r.matches[player] = if (look.lettering) 0 else recognise(r, player, bytes)
                if (solo) r.reviews[player] = critic.review(lang, r.task, bytes)
            } catch (t: Throwable) { Log.e("Game", "look", t); r.failed = true }
        }
        if (r.pictures.all { it != null }) judge(r)
    }

    /** Two votes on the ballot, the real task at two different places. */
    private suspend fun recognise(r: Round, player: Int, png: ByteArray): Int {
        val critic = critic ?: return 0
        val decoys = r.topic.decoys.take(DECOYS).ifEmpty { return 0 }
        val first = Random.nextInt(decoys.size + 1)
        val second = (first + 1 + Random.nextInt(decoys.size)) % (decoys.size + 1)
        var hits = 0
        for (at in listOf(first, second)) {
            val options = ballot(r.task, decoys, at)
            val c = critic.choose(lang, png, options)
            if (c == at) hits++ else if (r.took[player] == null) r.took[player] = if (c == null || c >= options.size) "" else options[c]
        }
        return recognition(hits)
    }

    private fun judge(r: Round) {
        val critic = critic!!
        val waiting = jobs.toList(); jobs.clear()
        scope.launch {
            waiting.forEach { it.join() }
            try {
                if (!solo && !r.failed) {
                    val a = r.pictures[0]!!; val b = r.pictures[1]!!
                    if (r.blanks[0] || r.blanks[1]) {
                        r.prize = when { r.blanks[0] && !r.blanks[1] -> 1; r.blanks[1] && !r.blanks[0] -> 0; else -> null }
                    } else {
                        val first: Verdict = critic.compare(lang, r.task, pair(a, b).png())
                        r.reviews[0] = first.a.ifBlank { null }; r.reviews[1] = first.b.ifBlank { null }
                        val second = critic.compare(lang, r.task, pair(b, a).png())
                        r.prize = prizeWinner(first, second)
                        val g = listOf(first.gradeA, first.gradeB, second.gradeA, second.gradeB)
                        if (g.all { it != null }) r.sums = (g[0]!! + g[3]!!) to (g[1]!! + g[2]!!)
                        // Lettering never wins the prize, whatever the critic thought of it.
                        if (r.prize != null && r.looks[r.prize!!]?.lettering == true) r.prize = null
                    }
                }
            } catch (t: Throwable) { Log.e("Game", "judge", t); r.failed = true }
            r.done = true
            hang(r)
        }
    }

    /** Puts a judged round in this phone's gallery. */
    fun hang(r: Round) {
        runCatching {
            store.save(System.currentTimeMillis(), r.topic, r.pictures.map { it!! }, names.indices.map { p ->
                Hung(names[p], r.looks[p]?.sees.orEmpty(), r.matches[p] ?: 0, r.looks[p]?.lettering == true,
                    r.reviews[p].orEmpty(), r.points(p), java.io.File(""), r.took[p])
            }, r.prize)
        }
    }
}
