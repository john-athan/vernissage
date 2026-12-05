package dev.kaleve.vernissage.net

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.kaleve.vernissage.Game
import dev.kaleve.vernissage.Round
import dev.kaleve.vernissage.Store
import dev.kaleve.vernissage.ai.Critic
import dev.kaleve.vernissage.core.DE
import dev.kaleve.vernissage.core.Lang
import dev.kaleve.vernissage.core.Look
import dev.kaleve.vernissage.core.Topic
import dev.kaleve.vernissage.paint.Stroke
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** Where one phone is in a game played on two. */
enum class Stage { LOBBY, DRAW, SHOW, END }

/**
 * A game on two phones. The host (player 0) runs the critic and is the only one
 * who decides; the guest (player 1) draws, sends its strokes and mirrors what the
 * host's critic says. Both draw at the same time.
 *
 * The wire, one JSON object per line:
 *   guest -> host  hello {name}, drawing {i, strokes, aspect}
 *   host -> guest  start {names, seconds, lang, topics}, round {i}, state {i, ...}, end
 * The host sends the state of the current round whenever it changes; the other
 * drawing goes along only once both are in, so nobody sees it early.
 */
class Session(
    val host: Boolean, val me: String, private val link: Link, private val lang: Lang, private val guestName: String,
    private val store: Store, private val scope: CoroutineScope, private val critic: () -> Critic?,
) {
    var other by mutableStateOf<String?>(null)
    var game by mutableStateOf<Game?>(null)
    var stage by mutableStateOf(Stage.LOBBY)
    var lost by mutableStateOf(false)
    val player get() = if (host) 0 else 1

    init {
        scope.launch {
            for (m in link.incoming) runCatching { receive(m) }
            lost = true
        }
        if (!host) link.send(JSONObject().put("t", "hello").put("name", me))
        else scope.launch { var last = ""; while (isActive && !lost) { last = sync(last); delay(300) } }
    }

    // ---- the host ----

    fun start(topics: List<Topic>, seconds: Int) {
        // Two phones may both call their player Pinsel; the labels must still tell them apart.
        val guest = (other ?: guestName).let { if (it.equals(me, true)) "$it 2" else it }
        val g = Game(listOf(me, guest), topics, seconds, lang, critic(), store, scope)
        game = g
        link.send(JSONObject().put("t", "start").put("names", JSONArray(g.names)).put("seconds", seconds).put("lang", lang.code)
            .put("topics", JSONArray(topics.map { JSONObject().put("task", it.task).put("headline", it.headline) })))
        round()
    }

    private fun round() { link.send(JSONObject().put("t", "round").put("i", game!!.index)); stage = Stage.DRAW }

    fun next() {
        val g = game ?: return
        if (g.last) { stage = Stage.END; link.send(JSONObject().put("t", "end")) } else { g.index++; round() }
    }

    private fun sync(last: String): String {
        val g = game ?: return last
        val r = g.round
        val all = r.pictures.all { it != null }
        val o = JSONObject().put("t", "state").put("i", g.index).put("failed", r.failed).put("done", r.done)
            .put("prize", r.prize ?: JSONObject.NULL)
            .put("sums", r.sums?.let { JSONArray(listOf(it.first, it.second)) } ?: JSONObject.NULL)
            .put("p", JSONArray((0 until r.players).map { p ->
                JSONObject().put("blank", r.blanks[p]).put("aspect", r.aspects[p].toDouble())
                    .put("strokes", if (all) strokesJson(r.strokes[p].orEmpty()) else JSONObject.NULL)
                    .put("look", r.looks[p]?.let { JSONObject().put("sees", it.sees).put("guess", it.guess).put("lettering", it.lettering) } ?: JSONObject.NULL)
                    .put("match", r.matches[p] ?: JSONObject.NULL).put("took", r.took[p] ?: JSONObject.NULL)
                    .put("review", r.reviews[p] ?: JSONObject.NULL)
            }))
        val text = o.toString()
        if (text != last) link.send(o)
        return text
    }

    // ---- both ----

    /** This phone's own drawing is finished. */
    fun drawn(strokes: List<Stroke>, aspect: Float) {
        val g = game ?: return
        if (host) g.submit(0, strokes, aspect)
        else {
            g.place(g.round, 1, strokes, aspect)
            link.send(JSONObject().put("t", "drawing").put("i", g.index).put("aspect", aspect.toDouble()).put("strokes", strokesJson(strokes)))
        }
        stage = Stage.SHOW
    }

    private fun receive(m: JSONObject) {
        when (m.getString("t")) {
            "hello" -> other = m.getString("name")
            "drawing" -> game?.let { g ->
                val r = g.rounds.getOrNull(m.getInt("i")) ?: return
                if (r.pictures[1] == null) g.submit(r, 1, strokes(m.getJSONArray("strokes")), m.getDouble("aspect").toFloat())
            }
            "start" -> {
                val names = m.getJSONArray("names").let { a -> (0 until a.length()).map { a.getString(it) } }
                other = names[0]
                val topics = m.getJSONArray("topics").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
                    .map { Topic(it.getString("task"), it.optString("headline").ifEmpty { null }) }
                game = Game(names, topics, m.getInt("seconds"), if (m.optString("lang") == "de") DE else lang, null, store, scope)
                stage = Stage.LOBBY
            }
            "round" -> game?.let { it.index = m.getInt("i"); stage = Stage.DRAW }
            "state" -> game?.let { g -> g.rounds.getOrNull(m.getInt("i"))?.let { mirror(g, it, m) } }
            "end" -> stage = Stage.END
        }
    }

    private fun mirror(g: Game, r: Round, m: JSONObject) {
        val ps = m.getJSONArray("p")
        for (p in 0 until minOf(r.players, ps.length())) {
            val o = ps.getJSONObject(p)
            if (r.pictures[p] == null && !o.isNull("strokes")) g.place(r, p, strokes(o.getJSONArray("strokes")), o.getDouble("aspect").toFloat())
            r.blanks[p] = o.getBoolean("blank")
            r.looks[p] = o.optJSONObject("look")?.let { Look(it.getString("sees"), it.getString("guess"), it.getBoolean("lettering")) }
            r.matches[p] = if (o.isNull("match")) null else o.getInt("match")
            r.took[p] = if (o.isNull("took")) null else o.getString("took")
            r.reviews[p] = if (o.isNull("review")) null else o.getString("review")
        }
        r.prize = if (m.isNull("prize")) null else m.getInt("prize")
        r.sums = m.optJSONArray("sums")?.let { it.getInt(0) to it.getInt(1) }
        r.failed = m.getBoolean("failed")
        val done = m.getBoolean("done") && r.pictures.all { it != null }
        if (done && !r.done) { r.done = true; g.hang(r) }
    }

    fun close() = link.close()
}

/** Strokes as [[colour, width, [x, y, ...]], ...], coordinates to four places: a drawing stays a few kilobytes. */
fun strokesJson(strokes: List<Stroke>): JSONArray = JSONArray(strokes.map { s ->
    JSONArray().put(s.color).put(s.width.toDouble()).put(JSONArray(s.xy.map { Math.round(it * 10000) / 10000.0 }))
})

fun strokes(a: JSONArray): List<Stroke> = (0 until a.length()).map { i ->
    val s = a.getJSONArray(i); val xy = s.getJSONArray(2)
    Stroke(s.getInt(0), s.getDouble(1).toFloat(), FloatArray(xy.length()) { xy.getDouble(it).toFloat() })
}
