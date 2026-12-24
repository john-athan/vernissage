package dev.kaleve.vernissage.ai

import android.content.Context
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import dev.kaleve.vernissage.core.Lang
import dev.kaleve.vernissage.core.Look
import dev.kaleve.vernissage.core.Verdict
import dev.kaleve.vernissage.core.cleanTask
import dev.kaleve.vernissage.core.parseLook
import dev.kaleve.vernissage.core.parseChoice
import dev.kaleve.vernissage.core.parseVerdict
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors
import kotlin.random.Random

/**
 * The critic: Gemma 4 E2B on the phone's GPU. One engine, one thread; every
 * question is a fresh conversation, so no judgement leaks into the next.
 */
class Critic(private val model: File, private val cache: File) {

    private val thread = Executors.newSingleThreadExecutor { Thread(it, "critic") }.asCoroutineDispatcher()
    private var engine: Engine? = null

    /** Loads the model if it is not loaded yet; takes about 7 s on the GPU. */
    suspend fun wake() = withContext(thread) { open(); Unit }

    private fun open(): Engine = engine ?: run {
        fun start(b: () -> Backend) = Engine(EngineConfig(modelPath = model.path, backend = b(), visionBackend = b(),
            maxNumImages = 1, cacheDir = cache.path)).also { it.initialize() }
        val e = try { start { Backend.GPU() } } catch (t: Throwable) {
            Log.w(TAG, "GPU failed, falling back to CPU", t); start { Backend.CPU() }
        }
        engine = e; e
    }

    private suspend fun ask(png: ByteArray?, prompt: String, temperature: Double): String = withContext(thread) {
        val t = System.currentTimeMillis()
        open().createConversation(ConversationConfig(samplerConfig = SamplerConfig(40, 0.95, temperature, Random.nextInt(1, Int.MAX_VALUE)))).use { c ->
            val parts = listOfNotNull(png?.let { Content.ImageBytes(it) }, Content.Text(prompt))
            c.sendMessage(Contents.of(parts)).contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }
        }.also { Log.i(TAG, "${System.currentTimeMillis() - t} ms\n$prompt\n=> $it") }
    }

    /** What the drawing shows, guessed blind: the critic does not know the task. */
    suspend fun look(lang: Lang, png: ByteArray): Look = parseLook(ask(png, lang.prompts.look, 0.2))

    /** Which of [options] the drawing shows, 0-based; options.size means none of them. */
    suspend fun choose(lang: Lang, png: ByteArray, options: List<String>): Int? =
        parseChoice(ask(png, lang.prompts.choose(options), 0.1), options.size)

    /** Two drawings side by side, A left and B right. */
    suspend fun compare(lang: Lang, task: String, pair: ByteArray): Verdict = parseVerdict(ask(pair, lang.prompts.compare(task), 0.4))

    /** One sentence on a single drawing, for the solo game. */
    suspend fun review(lang: Lang, task: String, png: ByteArray): String = ask(png, lang.prompts.review(task), 0.6)
        .replace("**", "").lines().firstOrNull { it.isNotBlank() }?.trim()?.trim('"', '„', '“', '”').orEmpty()

    /** A drawing task made from a headline, or null if the headline should not become one. */
    suspend fun task(lang: Lang, headline: String): String? = cleanTask(ask(null, lang.prompts.task(headline), 0.8))

    /** Queued on the critic's thread: closing the engine under a running question would crash in native code. */
    fun close() {
        thread.executor.execute { engine?.close(); engine = null }
        thread.close()
    }

    companion object {
        private const val TAG = "Critic"

        fun of(ctx: Context) = Critic(ModelFile.file(ctx), ctx.cacheDir)
    }
}
