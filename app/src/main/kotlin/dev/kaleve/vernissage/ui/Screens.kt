package dev.kaleve.vernissage.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kaleve.vernissage.Game
import dev.kaleve.vernissage.R
import androidx.compose.ui.res.stringResource
import dev.kaleve.vernissage.Round
import dev.kaleve.vernissage.Show
import dev.kaleve.vernissage.Store
import dev.kaleve.vernissage.net.Stage
import androidx.compose.runtime.key
import dev.kaleve.vernissage.ai.Critic
import dev.kaleve.vernissage.ai.ModelFile
import dev.kaleve.vernissage.core.MATCH_MAX
import dev.kaleve.vernissage.core.DECOYS
import dev.kaleve.vernissage.core.PRIZE
import dev.kaleve.vernissage.core.pickTasks
import dev.kaleve.vernissage.core.Lang
import dev.kaleve.vernissage.core.Topic
import dev.kaleve.vernissage.ai.News
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import dev.kaleve.vernissage.paint.INKS
import dev.kaleve.vernissage.paint.PAPER
import dev.kaleve.vernissage.paint.Stroke
import dev.kaleve.vernissage.paint.WIDTHS
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** Where the app is. A game carries its own phase. */
sealed interface Page {
    data object Title : Page
    data object Fetch : Page
    data class Setup(val solo: Boolean) : Page
    data object Gallery : Page
    data object Rules : Page
    data object Licences : Page
    data class Play(val game: Game) : Page
    data object Pair : Page
    data object Host : Page
    data object Join : Page
    data class Together(val session: dev.kaleve.vernissage.net.Session) : Page
}

enum class Phase { HAND, DRAW, SHOW, END }

enum class Mind { MISSING, WAKING, READY, BROKEN }

class AppState(val store: Store, val scope: CoroutineScope, val lang: Lang, val critic: () -> Critic) {
    /** Debug builds only: tasks fixed from the launching intent, so a test can draw to order. */
    var fixedTasks: List<String>? = null
    /** Debug builds only: a host to join by address, for an emulator that cannot see mDNS. */
    var fixedHost: dev.kaleve.vernissage.net.Found? = null
    /** How many of today's news tasks are still unplayed. */
    var fresh by mutableIntStateOf(0)

    /** Today's news first, then the archive; nothing played recently comes back. */
    fun tasks(n: Int): List<Topic> {
        fixedTasks?.let { f -> return withDecoys(f.take(n).map { Topic(it) }) }
        val used = store.used.toSet()
        val news = store.newsTopics.filter { it.task !in used }.shuffled().take(n)
        val old = pickTasks(lang, lang.archive.size, System.nanoTime()).filter { it !in used && news.none { t -> t.task == it } }
            .ifEmpty { pickTasks(lang, lang.archive.size, System.nanoTime()) }.map { Topic(it) }
        return (news + old).take(n).also { picked -> store.used = store.used + picked.map { it.task }; countFresh() }.let(::withDecoys)
    }

    /** The other tasks on each round's ballot: today's news first, as they are the hardest to tell apart, then the archive. */
    private fun withDecoys(topics: List<Topic>): List<Topic> {
        val taken = topics.map { it.task }.toSet()
        val news = store.newsTopics.map { it.task }.filter { it !in taken }
        val archive = lang.archive.filter { it !in taken }
        return topics.map { t -> t.copy(decoys = (news.shuffled().take(2) + archive.shuffled()).distinct().take(DECOYS)) }
    }

    fun countFresh() { val used = store.used.toSet(); fresh = store.newsTopics.count { it.task !in used } }
    var page by mutableStateOf<Page>(Page.Title)
    var mind by mutableStateOf(Mind.MISSING)
}

@Composable
fun Screen(modifier: Modifier = Modifier, scroll: Boolean = true, margin: androidx.compose.ui.unit.Dp = 22.dp, content: @Composable ColumnScope.() -> Unit) {
    val pal = LocalPal.current
    val m = modifier.fillMaxSize().background(col(pal.wall)).systemBarsPadding().imePadding()
    Column((if (scroll) m.verticalScroll(rememberScrollState()) else m).padding(horizontal = margin, vertical = 18.dp), content = content)
}

@Composable
fun App(s: AppState) {
    var zoom by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    androidx.compose.runtime.CompositionLocalProvider(LocalZoom provides { zoom = it }) {
        when (val p = s.page) {
            Page.Title -> Title(s)
            Page.Fetch -> Fetch(s)
            is Page.Setup -> Setup(s, p.solo)
            Page.Gallery -> Gallery(s)
            Page.Rules -> Rules(s)
            Page.Licences -> Licences(s)
            is Page.Play -> Play(s, p.game)
            Page.Pair -> PairUp(s)
            Page.Host -> HostLobby(s)
            Page.Join -> JoinLobby(s)
            is Page.Together -> Together(s, p.session)
        }
    }
    zoom?.let { Zoom(it) { zoom = null } }
}

/** One picture as large as the screen allows; a tap anywhere or Back hangs it back. */
@Composable
private fun Zoom(b: android.graphics.Bitmap, close: () -> Unit) {
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize().background(col(0xEE000000.toInt())).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, onClick = close)
        .systemBarsPadding().padding(12.dp), Alignment.Center) {
        Frame(Modifier.aspectRatio(b.width.toFloat() / b.height), thick = 10.dp) {
            androidx.compose.foundation.Image(b.asImageBitmap(), null, Modifier.fillMaxSize())
        }
    }
}

// ---------------- title ----------------

@Composable
private fun Title(s: AppState) {
    val pal = LocalPal.current
    fun go(p: Page) { s.page = if (s.mind == Mind.MISSING && p !is Page.Gallery && p !is Page.Rules && p !is Page.Licences && p !is Page.Pair) Page.Fetch else p }
    Screen {
        Spacer(Modifier.height(28.dp))
        T("Vernissage", 54.sp, weight = 800, lines = 1.1f)
        T(stringResource(R.string.tagline), 21.sp, italic = true, color = pal.muted)
        Spacer(Modifier.height(30.dp))
        Box(Modifier.fillMaxWidth(), Alignment.Center) { Frame(Modifier.size(220.dp), thick = 10.dp) { Emblem() } }
        Spacer(Modifier.height(34.dp))
        Act(stringResource(R.string.play_two), Modifier.fillMaxWidth()) { go(Page.Setup(false)) }
        Spacer(Modifier.height(12.dp))
        Act(stringResource(R.string.play_phones), Modifier.fillMaxWidth()) { go(Page.Pair) }
        Spacer(Modifier.height(12.dp))
        Act(stringResource(R.string.play_solo), Modifier.fillMaxWidth()) { go(Page.Setup(true)) }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Word(stringResource(R.string.gallery)) { go(Page.Gallery) }
            Word(stringResource(R.string.how_to)) { go(Page.Rules) }
            Word(stringResource(R.string.licences)) { go(Page.Licences) }
        }
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.height(24.dp))
        T(when (s.mind) {
            Mind.MISSING -> stringResource(R.string.mind_missing)
            Mind.WAKING -> stringResource(R.string.mind_waking)
            Mind.READY -> stringResource(R.string.mind_ready)
            Mind.BROKEN -> stringResource(R.string.mind_broken)
        }, 15.sp, color = pal.muted)
    }
}

/** The title's picture: a red line that does not quite know what it is yet. */
@Composable
private fun Emblem() {
    val pal = LocalPal.current
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val p = Path().apply {
            moveTo(w * 0.12f, w * 0.78f)
            cubicTo(w * 0.3f, w * 0.2f, w * 0.48f, w * 0.18f, w * 0.52f, w * 0.52f)
            cubicTo(w * 0.56f, w * 0.86f, w * 0.8f, w * 0.7f, w * 0.88f, w * 0.22f)
        }
        drawPath(p, col(pal.red), style = DrawStroke(w * 0.06f, cap = StrokeCap.Round))
        drawCircle(col(0xFF1F1B18.toInt()), w * 0.045f, Offset(w * 0.27f, w * 0.3f))
        drawCircle(col(0xFFF1C40F.toInt()), w * 0.07f, Offset(w * 0.78f, w * 0.78f))
    }
}

// ---------------- model download ----------------

@Composable
private fun Fetch(s: AppState) {
    val pal = LocalPal.current
    val ctx = LocalContext.current
    val res = LocalResources.current
    var have by remember { mutableFloatStateOf(ModelFile.partial(ctx).toFloat()) }
    var job by remember { mutableStateOf<Job?>(null) }
    var checking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    BackHandler { job?.cancel(); s.page = Page.Title }
    Screen {
        T(stringResource(R.string.fetch_title), 34.sp, weight = 800)
        Spacer(Modifier.height(14.dp))
        T(stringResource(R.string.fetch_about), 18.sp)
        Spacer(Modifier.height(10.dp))
        T(stringResource(R.string.fetch_size), 18.sp, color = pal.muted)
        Spacer(Modifier.height(28.dp))
        Box(Modifier.fillMaxWidth().height(10.dp).background(col(pal.card))) {
            Box(Modifier.fillMaxWidth((have / ModelFile.SIZE).coerceIn(0f, 1f)).height(10.dp).background(col(pal.gold)))
        }
        Spacer(Modifier.height(8.dp))
        T(when {
            checking -> stringResource(R.string.fetch_checking)
            else -> stringResource(R.string.fetch_progress, have / 1e9, ModelFile.SIZE / 1e9)
        }, 16.sp, color = pal.muted)
        error?.let { Spacer(Modifier.height(8.dp)); T(it, 16.sp, color = pal.red) }
        Spacer(Modifier.height(24.dp))
        if (job == null) Act(if (have > 0) stringResource(R.string.fetch_resume) else stringResource(R.string.fetch_start), Modifier.fillMaxWidth()) {
            error = null
            job = s.scope.launch {
                try {
                    ModelFile.fetch(ctx, { have = it.toFloat() }, { checking = true })
                    s.mind = Mind.WAKING; s.page = Page.Title
                    s.scope.launch { wake(s) }
                } catch (t: Throwable) {
                    if (t !is kotlinx.coroutines.CancellationException) error = res.getString(R.string.fetch_failed, t.message)
                } finally { checking = false; job = null }
            }
        } else Word(stringResource(R.string.cancel)) { job?.cancel() }
    }
}

suspend fun wake(s: AppState) {
    s.mind = Mind.WAKING
    s.mind = try { s.critic().wake(); Mind.READY } catch (t: Throwable) { android.util.Log.e("App", "wake", t); Mind.BROKEN }
    if (s.mind == Mind.READY) freshen(s)
}

/**
 * Makes today's tasks from today's headlines, a dozen at most, once a day. Runs on
 * the critic's own thread, so a game started meanwhile simply waits its turn there.
 * Without network the archive does the job, and nobody is told off for it.
 */
suspend fun freshen(s: AppState) {
    val lang = s.lang
    // The suffix marks language and prompt generation: tasks made in another language or by an older prompt are made again.
    val today = java.time.LocalDate.now().toString() + "/" + s.lang.code + "/3"
    s.countFresh()
    if (s.store.newsDay == today && s.fresh >= 6) return
    val heads = withContext(Dispatchers.IO) { runCatching { News.headlines(lang) }.getOrNull() } ?: return
    val kept = if (s.store.newsDay == today) s.store.newsTopics else emptyList()
    val made = kept.toMutableList()
    s.store.newsDay = today
    for (h in heads.shuffled().filter { h -> made.none { it.headline == h } }) {
        if (made.size >= 12) break
        val t = runCatching { s.critic().task(lang, h) }.getOrNull() ?: continue
        if (made.none { it.task == t }) { made += Topic(t, h); s.store.newsTopics = made; s.countFresh() }
    }
}

// ---------------- setup ----------------

@Composable
private fun Setup(s: AppState, solo: Boolean) {
    val pal = LocalPal.current
    val names = remember { mutableStateListOf(*s.store.names.toTypedArray()) }
    var rounds by remember { mutableIntStateOf(s.store.rounds) }
    var seconds by remember { mutableIntStateOf(s.store.seconds) }
    BackHandler { s.page = Page.Title }
    Screen {
        T(if (solo) stringResource(R.string.setup_solo) else stringResource(R.string.play_two), 34.sp, weight = 800)
        Spacer(Modifier.height(18.dp))
        for (i in 0 until if (solo) 1 else 2) {
            T(if (solo) stringResource(R.string.name_yours) else stringResource(R.string.name_n, i + 1), 15.sp, color = pal.muted)
            BasicTextField(names[i], { names[i] = it.take(16) }, Modifier.fillMaxWidth().padding(vertical = 6.dp)
                .background(col(pal.card)).padding(12.dp),
                textStyle = TextStyle(color = col(pal.text), fontSize = 21.sp, fontFamily = Alegreya, fontWeight = FontWeight(600)),
                singleLine = true, cursorBrush = SolidColor(col(pal.red)))
            Spacer(Modifier.height(10.dp))
        }
        Spacer(Modifier.height(8.dp))
        T(stringResource(R.string.rounds), 15.sp, color = pal.muted)
        Choice(listOf(3, 5, 7), rounds, { "$it" }) { rounds = it }
        Spacer(Modifier.height(14.dp))
        T(stringResource(R.string.time_per_picture), 15.sp, color = pal.muted)
        Choice(listOf(45, 60, 90), seconds, { "$it s" }) { seconds = it }
        Spacer(Modifier.height(18.dp))
        T(when {
            s.fresh >= rounds -> stringResource(R.string.tasks_news)
            s.fresh > 0 -> stringResource(R.string.tasks_mixed, s.fresh)
            else -> stringResource(R.string.tasks_archive)
        }, 15.sp, italic = true, color = pal.muted)
        Spacer(Modifier.height(18.dp))
        Act(stringResource(R.string.open_show), Modifier.fillMaxWidth()) {
            val n = names.map { it.trim() }.mapIndexed { i, t -> t.ifEmpty { s.store.defaults[i] } }
            s.store.names = if (solo) listOf(n[0], s.store.names[1]) else n
            s.store.rounds = rounds; s.store.seconds = seconds
            val players = if (solo) n.take(1) else n
            s.page = Page.Play(Game(players, s.tasks(rounds), seconds, s.lang, s.critic(), s.store, s.scope))
        }
    }
}

@Composable
private fun <V> Choice(options: List<V>, value: V, label: (V) -> String, pick: (V) -> Unit) {
    val pal = LocalPal.current
    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for (o in options) {
            val on = o == value
            Box(Modifier.size(width = 76.dp, height = 48.dp).background(col(if (on) pal.gold else pal.card)).clickable { pick(o) }, Alignment.Center) {
                T(label(o), 19.sp, weight = if (on) 700 else 500, color = if (on) PAPER else pal.text)
            }
        }
    }
}

// ---------------- the game ----------------

@Composable
private fun Play(s: AppState, g: Game) {
    var phase by remember { mutableStateOf(Phase.HAND) }
    var player by remember { mutableIntStateOf(0) }
    var quit by remember { mutableStateOf(false) }
    // While drawing, a stroke along the sheet's edge can look like the back gesture; it must never end the game.
    BackHandler { when (phase) { Phase.END -> s.page = Page.Title; Phase.DRAW -> {}; else -> quit = !quit } }
    // Nobody touches the phone while the critic thinks; the screen must not go dark on them.
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    Box(Modifier.fillMaxSize()) {
        when (phase) {
            Phase.HAND -> Hand(g, player) { phase = Phase.DRAW }
            Phase.DRAW -> Draw(g, player) { strokes, aspect ->
                g.submit(player, strokes, aspect)
                val next = g.waiting()
                if (next != null) { player = next; phase = Phase.HAND } else phase = Phase.SHOW
            }
            Phase.SHOW -> Exhibit(g) {
                if (g.last) phase = Phase.END else { g.index++; player = g.waiting() ?: 0; phase = Phase.HAND }
            }
            Phase.END -> End(s, g)
        }
        if (quit) Quit({ quit = false }) { s.page = Page.Title }
    }
}

@Composable
private fun Quit(stay: () -> Unit, leave: () -> Unit) {
    val pal = LocalPal.current
    Box(Modifier.fillMaxSize().background(col(0xAA000000.toInt())).clickable(onClick = stay), Alignment.Center) {
        Column(Modifier.padding(28.dp).background(col(pal.card)).padding(24.dp)) {
            T(stringResource(R.string.quit_title), 24.sp, weight = 700)
            Spacer(Modifier.height(6.dp))
            T(stringResource(R.string.quit_text), 17.sp, color = pal.muted)
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                Act(stringResource(R.string.close), onClick = leave)
                Word(stringResource(R.string.keep_playing), onClick = stay)
            }
        }
    }
}

/** Hand the phone over; the task stays hidden until the right person holds it. */
@Composable
private fun Hand(g: Game, p: Int, go: () -> Unit) {
    val pal = LocalPal.current
    Screen {
        T(stringResource(R.string.round_of, g.index + 1, g.rounds.size), 16.sp, color = pal.muted)
        Spacer(Modifier.weight(1f))
        if (g.solo) {
            T(stringResource(R.string.ready, g.names[0]), 38.sp, weight = 800)
            Spacer(Modifier.height(8.dp))
            T(stringResource(R.string.solo_hint, g.seconds), 19.sp, color = pal.muted)
        } else {
            T(stringResource(R.string.pen_goes_to), 22.sp, italic = true, color = pal.muted)
            T(g.names[p], 52.sp, weight = 800, lines = 1.1f)
            Spacer(Modifier.height(10.dp))
            T(if (g.round.pictures.any { it != null }) stringResource(R.string.same_task)
              else stringResource(R.string.look_away), 19.sp, color = pal.muted)
        }
        Spacer(Modifier.weight(1f))
        Act(stringResource(R.string.show_task), Modifier.fillMaxWidth(), onClick = go)
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun Draw(g: Game, p: Int, done: (List<Stroke>, Float) -> Unit) {
    val pal = LocalPal.current
    val strokes = remember { mutableStateListOf<Stroke>() }
    var ink by remember { mutableIntStateOf(INKS[0]) }
    var width by remember { mutableFloatStateOf(WIDTHS[1]) }
    var left by remember { mutableIntStateOf(g.seconds) }
    var over by remember { mutableStateOf(false) }
    var aspect by remember { mutableFloatStateOf(1f) }
    val live = remember { ArrayList<Float>() }
    // The stroke still under the finger when time runs out is on the sheet, so it goes to the critic too.
    fun finish() { if (!over) { over = true; done(strokes + listOfNotNull(if (live.size >= 2) Stroke(ink, width, live.toFloatArray()) else null), aspect) } }
    LaunchedEffect(Unit) { while (left > 0) { delay(1000); left-- }; finish() }
    Screen(scroll = false, margin = 0.dp) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                T(g.round.task, 21.sp, weight = 700, lines = 1.15f)
                g.round.topic.headline?.let { T("$it (${g.lang.source})", 13.sp, italic = true, color = pal.muted, lines = 1.2f) }
            }
            Spacer(Modifier.width(10.dp))
            T("$left", 32.sp, weight = 800, color = if (left <= 10) pal.red else pal.gold)
        }
        Spacer(Modifier.height(8.dp))
        // The sheet takes all the height the tools leave, up to twice its width: a tall phone draws in portrait.
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val h = minOf(maxHeight, maxWidth * 2f)
            Frame(Modifier.width(maxWidth).height(h), thick = 3.dp) {
                Pad(strokes, live, ink, width, Modifier.fillMaxSize().onSizeChanged { if (it.width > 0) aspect = it.height.toFloat() / it.width })
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            for (c in INKS) {
                val on = c == ink
                Box(Modifier.size(32.dp).clip(CircleShape).border(if (on) 3.dp else 1.dp, col(if (on) pal.text else pal.muted), CircleShape)
                    .padding(if (on) 5.dp else 2.dp).clip(CircleShape).background(col(c)).border(1.dp, col(0x33FFFFFF), CircleShape)
                    .clickable { ink = c }, Alignment.Center) {
                    if (c == PAPER) T("⌫", 13.sp, color = 0xFF7A6E62.toInt())
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            for (w in WIDTHS) {
                val on = w == width
                Box(Modifier.size(44.dp).clickable { width = w }, Alignment.Center) {
                    Box(Modifier.size((6 + w * 600).dp).clip(CircleShape).background(col(if (on) pal.text else pal.muted)))
                }
            }
            Spacer(Modifier.width(10.dp))
            Word(stringResource(R.string.undo), enabled = strokes.isNotEmpty()) { strokes.removeLastOrNull() }
            Spacer(Modifier.weight(1f))
            Act(stringResource(R.string.done)) { finish() }
        }
    }
}

/** The round's pictures on the wall, labels filling in as the critic works. */
@Composable
private fun Exhibit(g: Game, wait: String? = null, next: () -> Unit) {
    val pal = LocalPal.current
    val r = g.round
    Screen {
        T(stringResource(R.string.round_of, g.index + 1, g.rounds.size), 16.sp, color = pal.muted)
        T(stringResource(R.string.quoted, r.task), 27.sp, weight = 700, lines = 1.15f)
        r.topic.headline?.let { Spacer(Modifier.height(4.dp)); T(stringResource(R.string.after_report, g.lang.source, it), 15.sp, italic = true, color = pal.muted, lines = 1.25f) }
        Spacer(Modifier.height(18.dp))
        for (p in g.names.indices) { Label(g, r, p); Spacer(Modifier.height(22.dp)) }
        if (!g.solo) Prize(g, r)
        if (r.failed) { Spacer(Modifier.height(10.dp)); T(stringResource(R.string.stumbled), 16.sp, color = pal.red) }
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (p in g.names.indices) T("${g.names[p]}: ${g.total(p)}", 20.sp, weight = 700)
        }
        Spacer(Modifier.height(18.dp))
        Act(when {
            !r.done -> stringResource(R.string.judging)
            wait != null -> stringResource(R.string.rehanging, wait)
            g.last -> stringResource(R.string.to_result)
            else -> stringResource(R.string.next_round)
        }, Modifier.fillMaxWidth(), enabled = r.done && wait == null, onClick = next)
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun Label(g: Game, r: Round, p: Int) {
    val pal = LocalPal.current
    val look = r.looks[p]
    Row {
        Picture(r.pictures[p], 150.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            T(g.names[p], 22.sp, weight = 800)
            if (r.pictures[p] == null) { T(stringResource(R.string.still_drawing), 17.sp, italic = true, color = pal.muted); return@Column }
            if (look == null) { T(if (r.done) stringResource(R.string.not_seen) else stringResource(R.string.steps_closer), 17.sp, italic = true, color = pal.muted); return@Column }
            T(stringResource(R.string.he_sees, look.sees), 16.sp, italic = true, color = pal.muted, lines = 1.25f)
            Spacer(Modifier.height(4.dp))
            val m = r.matches[p]
            if (look.lettering) T(stringResource(R.string.lettering), 16.sp, weight = 700, color = pal.red)
            else if (m != null) Row(verticalAlignment = Alignment.CenterVertically) { T(stringResource(R.string.recognised) + " ", 16.sp); Dots(m, MATCH_MAX) }
            if (!look.lettering && !r.blanks[p]) r.took[p]?.let { Took(it, 16.sp) }
            r.reviews[p]?.let { Spacer(Modifier.height(6.dp)); T(stringResource(R.string.quoted, it), 17.sp, lines = 1.25f) }
            if (r.done) {
                val forRecognition = stringResource(R.string.for_recognition, r.matches[p] ?: 0)
                val forPrize = stringResource(R.string.for_prize, PRIZE)
                val parts = buildList {
                    if (!look.lettering) add(forRecognition)
                    if (r.prize == p) add(forPrize)
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    T("+${r.points(p)}", 20.sp, weight = 800, color = pal.gold)
                    if (parts.isNotEmpty() && !r.blanks[p]) T("  " + parts.joinToString(" + "), 15.sp, color = pal.muted)
                }
            }
        }
    }
}

/** The critic's wrong pick: another task from the ballot, or none at all. */
@Composable
private fun Took(took: String, size: androidx.compose.ui.unit.TextUnit) {
    val pal = LocalPal.current
    T(if (took.isEmpty()) stringResource(R.string.took_none) else stringResource(R.string.took_other, took), size, color = pal.red, lines = 1.25f)
}

@Composable
private fun Prize(g: Game, r: Round) {
    val pal = LocalPal.current
    Column(Modifier.fillMaxWidth().background(col(pal.card)).padding(16.dp)) {
        T(stringResource(R.string.prize_title), 15.sp, color = pal.muted)
        when {
            !r.done -> T(stringResource(R.string.prize_hanging), 18.sp, italic = true)
            r.prize != null -> T(stringResource(R.string.prize_winner, g.names[r.prize!!], PRIZE), 24.sp, weight = 800, color = pal.red)
            r.sums != null -> T(stringResource(R.string.prize_close), 19.sp, weight = 600)
            else -> T(stringResource(R.string.prize_none), 19.sp, weight = 600)
        }
        r.sums?.takeIf { r.done }?.let { (a, b) ->
            Spacer(Modifier.height(4.dp))
            T(stringResource(R.string.prize_grades, g.names[0], a, g.names[1], b), 15.sp, color = pal.muted)
        }
    }
}

@Composable
private fun End(s: AppState, g: Game, again: (() -> Unit)? = { s.page = Page.Play(Game(g.names, s.tasks(g.rounds.size), g.seconds, s.lang, s.critic(), s.store, s.scope)) }) {
    val pal = LocalPal.current
    Screen {
        T(stringResource(R.string.end_title), 20.sp, italic = true, color = pal.muted)
        Spacer(Modifier.height(8.dp))
        if (g.solo) {
            val pts = g.total(0); val max = g.rounds.size * MATCH_MAX
            // Read once: the effect below overwrites it, and a later recomposition (dark mode) would then deny the new best.
            val best = remember { s.store.bestSolo }
            LaunchedEffect(Unit) { if (pts > best) s.store.bestSolo = pts }
            T(stringResource(R.string.score_of, pts, max), 54.sp, weight = 800)
            T(when {
                pts == max -> stringResource(R.string.end_all)
                pts * 3 >= max * 2 -> stringResource(R.string.end_good)
                pts * 3 >= max -> stringResource(R.string.end_some)
                else -> stringResource(R.string.end_none)
            }, 20.sp)
            Spacer(Modifier.height(6.dp))
            T(if (pts > best) stringResource(R.string.best_new) else stringResource(R.string.best_old, best), 17.sp, color = pal.muted)
        } else {
            val a = g.total(0); val b = g.total(1)
            T(when { a > b -> stringResource(R.string.wins, g.names[0]); b > a -> stringResource(R.string.wins, g.names[1]); else -> stringResource(R.string.draw) }, 44.sp, weight = 800, lines = 1.1f)
            Spacer(Modifier.height(8.dp))
            T("${g.names[0]} $a, ${g.names[1]} $b", 22.sp)
        }
        Spacer(Modifier.height(24.dp))
        for (r in g.rounds) {
            Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                for (p in g.names.indices) {
                    Picture(r.pictures[p], 84.dp)
                    T(" +${r.points(p)}", 17.sp, weight = 800, color = pal.gold)
                    Spacer(Modifier.width(14.dp))
                }
            }
            T(r.task, 15.sp, color = pal.muted)
        }
        Spacer(Modifier.height(30.dp))
        if (again != null) Act(stringResource(R.string.again), Modifier.fillMaxWidth(), onClick = again)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Word(stringResource(R.string.gallery)) { s.page = Page.Gallery }
            Word(stringResource(R.string.to_start)) { s.page = Page.Title }
        }
    }
}

// ---------------- gallery and rules ----------------

@Composable
private fun Gallery(s: AppState) {
    val pal = LocalPal.current
    var shows by remember { mutableStateOf(s.store.shows()) }
    var asked by remember { mutableStateOf<Show?>(null) }
    BackHandler { s.page = Page.Title }
    Screen {
        T(stringResource(R.string.gallery), 34.sp, weight = 800)
        Spacer(Modifier.height(6.dp))
        if (shows.isEmpty()) T(stringResource(R.string.gallery_empty), 19.sp, italic = true, color = pal.muted)
        val fmt = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, LocalConfiguration.current.locales[0])
        for (sh in shows.take(60)) {
            Spacer(Modifier.height(22.dp))
            T(fmt.format(Date(sh.time)), 14.sp, color = pal.muted)
            T(stringResource(R.string.quoted, sh.task), 22.sp, weight = 700, lines = 1.15f)
            sh.headline?.let { T(stringResource(R.string.after_report_plain, it), 14.sp, italic = true, color = pal.muted) }
            Spacer(Modifier.height(10.dp))
            for ((i, h) in sh.pictures.withIndex()) {
                Row {
                    val bmp = remember(h.file) { s.store.image(h.file) }
                    Picture(bmp, 120.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        T(h.name + (if (sh.prize == i) "  ★" else ""), 19.sp, weight = 800)
                        T(stringResource(R.string.he_saw, h.sees), 15.sp, italic = true, color = pal.muted)
                        h.took?.takeIf { !h.lettering }?.let { Took(it, 15.sp) }
                        if (h.review.isNotBlank()) T(stringResource(R.string.quoted, h.review), 16.sp)
                        T("+${h.points}", 17.sp, weight = 800, color = pal.gold)
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            Word(if (asked == sh) stringResource(R.string.unhang_sure) else stringResource(R.string.unhang), size = 15.sp, color = if (asked == sh) pal.red else pal.muted) {
                if (asked == sh) { s.store.delete(sh); shows = s.store.shows(); asked = null } else asked = sh
            }
        }
        Spacer(Modifier.height(24.dp))
        Word(stringResource(R.string.to_start)) { s.page = Page.Title }
    }
}

/** The notices Apache 2.0 and the OFL ask to travel with the app; an offline app ships them as a resource. */
@Composable
private fun Licences(s: AppState) {
    val pal = LocalPal.current
    val res = LocalResources.current
    val text = remember { res.openRawResource(R.raw.licenses).bufferedReader().use { it.readText() } }
    BackHandler { s.page = Page.Title }
    Screen {
        T(stringResource(R.string.licences), 34.sp, weight = 800)
        Spacer(Modifier.height(12.dp))
        androidx.compose.foundation.text.BasicText(text, style = TextStyle(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontSize = 10.sp, lineHeight = 15.sp, color = col(pal.muted)))
        Spacer(Modifier.height(26.dp))
        Word(stringResource(R.string.to_start)) { s.page = Page.Title }
    }
}

@Composable
private fun Rules(s: AppState) {
    val pal = LocalPal.current
    BackHandler { s.page = Page.Title }
    Screen {
        T(stringResource(R.string.how_to), 34.sp, weight = 800)
        for ((h, t) in listOf(
            R.string.rules_draw_h to stringResource(R.string.rules_draw),
            R.string.rules_tasks_h to stringResource(R.string.rules_tasks),
            R.string.rules_recognise_h to stringResource(R.string.rules_recognise, MATCH_MAX),
            R.string.rules_prize_h to stringResource(R.string.rules_prize, PRIZE),
            R.string.rules_lettering_h to stringResource(R.string.rules_lettering),
            R.string.rules_phones_h to stringResource(R.string.rules_phones),
            R.string.rules_solo_h to stringResource(R.string.rules_solo, MATCH_MAX),
            R.string.rules_critic_h to stringResource(R.string.rules_critic),
        )) {
            Spacer(Modifier.height(18.dp))
            T(stringResource(h), 21.sp, weight = 700, color = pal.red)
            T(t, 18.sp)
        }
        Spacer(Modifier.height(26.dp))
        Word(stringResource(R.string.to_start)) { s.page = Page.Title }
    }
}

// ---------------- two phones ----------------

@Composable
private fun PairUp(s: AppState) {
    val pal = LocalPal.current
    BackHandler { s.page = Page.Title }
    Screen {
        T(stringResource(R.string.play_phones), 34.sp, weight = 800)
        Spacer(Modifier.height(8.dp))
        T(stringResource(R.string.pair_intro), 18.sp, color = pal.muted)
        Spacer(Modifier.height(26.dp))
        Act(stringResource(R.string.host), Modifier.fillMaxWidth()) { s.page = if (s.mind == Mind.MISSING) Page.Fetch else Page.Host }
        Spacer(Modifier.height(6.dp))
        T(stringResource(R.string.host_hint), 15.sp, color = pal.muted)
        Spacer(Modifier.height(20.dp))
        Act(stringResource(R.string.join), Modifier.fillMaxWidth()) { s.page = Page.Join }
        Spacer(Modifier.height(6.dp))
        T(stringResource(R.string.join_hint), 15.sp, color = pal.muted)
        Spacer(Modifier.height(26.dp))
        Word(stringResource(R.string.to_start)) { s.page = Page.Title }
    }
}

@Composable
private fun NameField(name: String, set: (String) -> Unit) {
    val pal = LocalPal.current
    T(stringResource(R.string.name_yours), 15.sp, color = pal.muted)
    BasicTextField(name, { set(it.take(16)) }, Modifier.fillMaxWidth().padding(vertical = 6.dp).background(col(pal.card)).padding(12.dp),
        textStyle = TextStyle(color = col(pal.text), fontSize = 21.sp, fontFamily = Alegreya, fontWeight = FontWeight(600)),
        singleLine = true, cursorBrush = SolidColor(col(pal.red)))
}

@Composable
private fun HostLobby(s: AppState) {
    val pal = LocalPal.current
    val ctx = LocalContext.current
    val res = LocalResources.current
    var name by remember { mutableStateOf(s.store.names[0]) }
    var rounds by remember { mutableIntStateOf(s.store.rounds) }
    var seconds by remember { mutableIntStateOf(s.store.seconds) }
    var session by remember { mutableStateOf<dev.kaleve.vernissage.net.Session?>(null) }
    var started by remember { mutableStateOf(false) }
    val me = name.trim().ifEmpty { s.store.defaults[0] }
    // Listening starts with the page and ends with it, unless a game took the connection over.
    androidx.compose.runtime.DisposableEffect(Unit) {
        val hosting = dev.kaleve.vernissage.net.Hosting(ctx, res.getString(R.string.host_service, me))
        val job = s.scope.launch {
            runCatching { hosting.accept(s.scope) }.getOrNull()?.let { link ->
                session = dev.kaleve.vernissage.net.Session(true, me, link, s.lang, res.getString(R.string.guest), s.store, s.scope) { s.critic() }
            }
        }
        onDispose { job.cancel(); hosting.close(); if (!started) session?.close() }
    }
    BackHandler { s.page = Page.Pair }
    Screen {
        T(stringResource(R.string.host), 30.sp, weight = 800, lines = 1.1f)
        Spacer(Modifier.height(16.dp))
        NameField(name) { name = it }
        Spacer(Modifier.height(12.dp))
        T(stringResource(R.string.rounds), 15.sp, color = pal.muted)
        Choice(listOf(3, 5, 7), rounds, { "$it" }) { rounds = it }
        Spacer(Modifier.height(14.dp))
        T(stringResource(R.string.time_per_picture), 15.sp, color = pal.muted)
        Choice(listOf(45, 60, 90), seconds, { "$it s" }) { seconds = it }
        Spacer(Modifier.height(22.dp))
        val guest = session?.other
        val lost = session?.lost == true
        T(when {
            lost -> stringResource(R.string.guest_left)
            guest != null -> stringResource(R.string.guest_here, guest)
            session != null -> stringResource(R.string.guest_knocking)
            else -> stringResource(R.string.waiting_phone)
        }, 19.sp, weight = if (guest != null) 700 else 400, italic = guest == null, color = if (guest != null) pal.text else pal.muted)
        Spacer(Modifier.height(18.dp))
        Act(stringResource(R.string.open_show), Modifier.fillMaxWidth(), enabled = guest != null && !lost) {
            val sn = session ?: return@Act
            s.store.names = listOf(me, guest ?: s.store.names[1]); s.store.rounds = rounds; s.store.seconds = seconds
            started = true
            sn.start(s.tasks(rounds), seconds)
            s.page = Page.Together(sn)
        }
    }
}

@Composable
private fun JoinLobby(s: AppState) {
    val pal = LocalPal.current
    val ctx = LocalContext.current
    val res = LocalResources.current
    // A guest is usually this phone's second player; the first name is likely the host's too.
    var name by remember { mutableStateOf(s.store.names[1]) }
    var trying by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    val finder = remember { dev.kaleve.vernissage.net.Finder(ctx) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { finder.close() } }
    BackHandler { s.page = Page.Pair }
    val scope = rememberCoroutineScope()
    Screen {
        T(stringResource(R.string.join), 34.sp, weight = 800)
        Spacer(Modifier.height(16.dp))
        NameField(name) { name = it }
        Spacer(Modifier.height(22.dp))
        val hosts = listOfNotNull(s.fixedHost) + finder.found
        if (hosts.isEmpty()) T(stringResource(R.string.searching), 19.sp, italic = true, color = pal.muted)
        for (h in hosts) {
            Act(h.name, Modifier.fillMaxWidth().padding(vertical = 6.dp), enabled = trying == null) {
                val me = name.trim().ifEmpty { s.store.defaults[1] }
                s.store.names = listOf(s.store.names[0], me)
                trying = h.name; failed = false
                scope.launch {
                    val link = runCatching { dev.kaleve.vernissage.net.connect(h, s.scope) }.getOrNull()
                    if (link == null) { failed = true; trying = null; return@launch }
                    s.page = Page.Together(dev.kaleve.vernissage.net.Session(false, me, link, s.lang, res.getString(R.string.guest), s.store, s.scope) { null })
                }
            }
        }
        if (trying != null) T(stringResource(R.string.connecting), 17.sp, italic = true, color = pal.muted)
        if (failed) T(stringResource(R.string.connect_failed), 17.sp, color = pal.red)
    }
}

@Composable
private fun Together(s: AppState, t: dev.kaleve.vernissage.net.Session) {
    val pal = LocalPal.current
    var quit by remember { mutableStateOf(false) }
    fun leave() { t.close(); s.page = Page.Title }
    BackHandler { when (t.stage) { Stage.DRAW -> {}; Stage.END -> leave(); else -> quit = !quit } }
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    val g = t.game
    Box(Modifier.fillMaxSize()) {
        when {
            t.lost && t.stage != Stage.END -> Screen {
                T(stringResource(R.string.lost_title), 30.sp, weight = 800)
                Spacer(Modifier.height(8.dp))
                T(stringResource(R.string.lost_text), 18.sp, color = pal.muted)
                Spacer(Modifier.height(22.dp))
                Act(stringResource(R.string.to_start), Modifier.fillMaxWidth()) { leave() }
            }
            g == null || t.stage == Stage.LOBBY -> Screen {
                T(stringResource(R.string.connected), 30.sp, weight = 800)
                Spacer(Modifier.height(8.dp))
                T(stringResource(R.string.opens_soon, t.other ?: stringResource(R.string.the_host)), 19.sp, italic = true, color = pal.muted)
            }
            t.stage == Stage.DRAW -> key(g.index) { Draw(g, t.player) { strokes, aspect -> t.drawn(strokes, aspect) } }
            t.stage == Stage.SHOW -> Exhibit(g, wait = if (t.host) null else t.other) { t.next() }
            else -> End(s, g, again = if (t.host) ({ t.start(s.tasks(g.rounds.size), g.seconds) }) else null)
        }
        if (quit) Quit({ quit = false }) { leave() }
    }
}
