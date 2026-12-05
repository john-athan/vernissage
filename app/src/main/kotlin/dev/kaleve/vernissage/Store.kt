package dev.kaleve.vernissage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import dev.kaleve.vernissage.core.Topic
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One hung picture: who drew it and what the critic made of it. */
data class Hung(val name: String, val sees: String, val match: Int, val lettering: Boolean, val review: String, val points: Int, val file: File, val took: String? = null)

/** One round as it hangs in the gallery. */
data class Show(val dir: File, val time: Long, val task: String, val headline: String?, val pictures: List<Hung>, val prize: Int?)

/** The gallery lives in app storage: a folder per round with the drawings and a JSON label. */
class Store(ctx: Context) {
    /** The names a fresh install offers, in the UI language. */
    val defaults = listOf(ctx.getString(R.string.default_name_1), ctx.getString(R.string.default_name_2))
    private val root = File(ctx.filesDir, "gallery").apply { mkdirs() }
    private val prefs = ctx.getSharedPreferences("vernissage", Context.MODE_PRIVATE)

    fun save(time: Long, topic: Topic, bitmaps: List<Bitmap>, hung: List<Hung>, prize: Int?) {
        val dir = File(root, time.toString()).apply { mkdirs() }
        val arr = JSONArray()
        bitmaps.forEachIndexed { i, b ->
            File(dir, "$i.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val h = hung[i]
            arr.put(JSONObject().put("name", h.name).put("sees", h.sees).put("match", h.match)
                .put("lettering", h.lettering).put("review", h.review).put("points", h.points).put("took", h.took))
        }
        val meta = JSONObject().put("task", topic.task).put("time", time).put("pictures", arr)
        if (prize != null) meta.put("prize", prize)
        if (topic.headline != null) meta.put("headline", topic.headline)
        File(dir, "show.json").writeText(meta.toString())
    }

    fun shows(): List<Show> = root.listFiles().orEmpty().mapNotNull { dir ->
        runCatching {
            val j = JSONObject(File(dir, "show.json").readText())
            val arr = j.getJSONArray("pictures")
            Show(dir, j.getLong("time"), j.getString("task"), j.optString("headline").ifEmpty { null }, (0 until arr.length()).map { i ->
                val p = arr.getJSONObject(i)
                Hung(p.getString("name"), p.getString("sees"), p.getInt("match"), p.getBoolean("lettering"),
                    p.getString("review"), p.getInt("points"), File(dir, "$i.png"), if (p.has("took")) p.getString("took") else null)
            }, if (j.has("prize")) j.getInt("prize") else null)
        }.getOrNull()
    }.sortedByDescending { it.time }

    fun delete(show: Show) { show.dir.deleteRecursively() }

    fun image(f: File): Bitmap? = BitmapFactory.decodeFile(f.path)

    var names: List<String>
        get() = listOf(prefs.getString("name0", defaults[0])!!, prefs.getString("name1", defaults[1])!!)
        set(v) = prefs.edit().putString("name0", v[0]).putString("name1", v[1]).apply()
    var rounds: Int
        get() = prefs.getInt("rounds", 3)
        set(v) = prefs.edit().putInt("rounds", v).apply()
    var seconds: Int
        get() = prefs.getInt("seconds", 60)
        set(v) = prefs.edit().putInt("seconds", v).apply()
    /** The day's tasks made from the news, kept until the date changes. */
    var newsDay: String
        get() = prefs.getString("news_day", "")!!
        set(v) = prefs.edit().putString("news_day", v).apply()
    var newsTopics: List<Topic>
        get() = runCatching {
            val a = JSONArray(prefs.getString("news_topics", "[]"))
            (0 until a.length()).map { a.getJSONObject(it).let { o -> Topic(o.getString("task"), o.getString("headline")) } }
        }.getOrDefault(emptyList())
        set(v) = prefs.edit().putString("news_topics", JSONArray(v.map { JSONObject().put("task", it.task).put("headline", it.headline) }).toString()).apply()

    /** Tasks already played, so an evening does not repeat the last one. Only the latest few hundred are kept. */
    var used: List<String>
        get() = runCatching { JSONArray(prefs.getString("used", "[]")).let { a -> (0 until a.length()).map { a.getString(it) } } }.getOrDefault(emptyList())
        set(v) = prefs.edit().putString("used", JSONArray(v.takeLast(300)).toString()).apply()

    var bestSolo: Int
        get() = prefs.getInt("best_solo", 0)
        set(v) = prefs.edit().putInt("best_solo", v).apply()
}
