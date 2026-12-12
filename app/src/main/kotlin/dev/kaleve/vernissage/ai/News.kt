package dev.kaleve.vernissage.ai

import android.util.Xml
import dev.kaleve.vernissage.core.Lang
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URI

/**
 * Today's headlines, the raw material for the day's tasks. One public feed per language
 * (Tagesschau for German, BBC News for English), fetched at most once a day; nothing is sent but the request itself.
 */
object News {
    /** Blocking; call from an IO thread. The feed and the word-list filter are the language's own. */
    fun headlines(lang: Lang): List<String> {
        val c = URI(lang.feed).toURL().openConnection() as HttpURLConnection
        c.connectTimeout = 8_000; c.readTimeout = 8_000
        val out = mutableListOf<String>()
        // A bad status would otherwise surface as an XML parse error on the error page; disconnecting frees the socket on every path.
        try {
            if (c.responseCode !in 200..299) throw java.io.IOException("feed answered ${c.responseCode}")
            c.inputStream.use { inp ->
                val x = Xml.newPullParser(); x.setInput(inp, null)
                var inItem = false
                while (x.next() != XmlPullParser.END_DOCUMENT) {
                    if (x.eventType == XmlPullParser.START_TAG && x.name == "item") inItem = true
                    else if (x.eventType == XmlPullParser.END_TAG && x.name == "item") inItem = false
                    else if (inItem && x.eventType == XmlPullParser.START_TAG && x.name == "title") out += x.nextText().trim()
                }
            }
        } finally { c.disconnect() }
        return out.distinct().filter(lang::usable)
    }
}
