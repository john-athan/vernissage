package dev.kaleve.vernissage.core

import kotlin.random.Random

/** A thing to draw, the headline it was made from, if any, and the other tasks on the critic's ballot. */
data class Topic(val task: String, val headline: String? = null, val decoys: List<String> = emptyList())

/** The model's line made into a task, or null if it is unusable. Reads the answer label and the "none" answer of either language. */
fun cleanTask(raw: String): String? {
    val t = raw.replace("**", "").lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
        ?.replace(Regex("^(AUFGABE|TASK)\\s*:", RegexOption.IGNORE_CASE), "")?.trim()?.trim('"', '„', '“', '”', '.', ' ') ?: return null
    val words = t.split(Regex("\\s+")).size
    return t.takeIf { words in 3..14 && !t.startsWith("keine", true) && !t.startsWith("none", true) && !t.contains(':') }
        ?.replaceFirstChar { it.uppercase() }
}


/** [n] different tasks from [lang]'s archive; the same seed gives the same evening. */
fun pickTasks(lang: Lang, n: Int, seed: Long): List<String> = lang.archive.shuffled(Random(seed)).take(n)
