package dev.kaleve.vernissage.ai

import android.content.Context
import dev.kaleve.vernissage.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest

/**
 * The critic's model, 2.3 GB, fetched once from Hugging Face at a pinned commit
 * and checked against its SHA-256 before it is ever loaded. An interrupted
 * download resumes where it stopped.
 */
object ModelFile {
    private const val URL = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/" +
        "2e12bfd869b2962984f97a1f2a26807316d534cc/gemma-4-E2B-it-gpu.litertlm"
    const val SIZE = 2_340_870_772L
    private const val SHA256 = "d3cfec6ae2e027a994e51366d44dbf522ec7531a4a35fbbfcd3e9cc9b927afc1"

    fun file(ctx: Context) = File(ctx.getExternalFilesDir(null), "gemma.litertlm")
    private fun part(ctx: Context) = File(ctx.getExternalFilesDir(null), "gemma.part")

    fun ready(ctx: Context) = file(ctx).length() == SIZE

    fun partial(ctx: Context) = part(ctx).length()

    /** Downloads, verifies and moves the model into place. [progress] gets bytes so far; [checking] fires before the hash. */
    suspend fun fetch(ctx: Context, progress: (Long) -> Unit, checking: () -> Unit) = withContext(Dispatchers.IO) {
        val part = part(ctx)
        var have = part.length()
        if (have < SIZE) {
            val c = URI(URL).toURL().openConnection() as HttpURLConnection
            c.connectTimeout = 20_000; c.readTimeout = 30_000; c.instanceFollowRedirects = true
            if (have > 0) c.setRequestProperty("Range", "bytes=$have-")
            val code = c.responseCode
            if (code == 200) have = 0 else if (code != 206) throw IOException("HTTP $code")
            c.inputStream.use { inp ->
                FileOutputStream(part, have > 0).use { out ->
                    val buf = ByteArray(1 shl 16); var last = 0L
                    while (true) {
                        val n = inp.read(buf); if (n < 0) break
                        // After the read, which can block: a cancelled download must not append behind the next one's back.
                        ensureActive()
                        out.write(buf, 0, n); have += n
                        if (have - last > 4_000_000) { last = have; progress(have) }
                    }
                }
            }
            progress(have)
        }
        if (part.length() != SIZE) throw IOException(ctx.getString(R.string.err_incomplete))
        checking()
        val md = MessageDigest.getInstance("SHA-256")
        part.inputStream().use { inp -> val buf = ByteArray(1 shl 20); while (true) { val n = inp.read(buf); if (n < 0) break; md.update(buf, 0, n) } }
        val hex = md.digest().joinToString("") { "%02x".format(it) }
        if (hex != SHA256) { part.delete(); throw IOException(ctx.getString(R.string.err_checksum)) }
        if (!part.renameTo(file(ctx))) throw IOException(ctx.getString(R.string.err_rename))
    }
}
