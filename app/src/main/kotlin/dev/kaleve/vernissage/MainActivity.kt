package dev.kaleve.vernissage

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.lifecycleScope
import dev.kaleve.vernissage.ai.Critic
import dev.kaleve.vernissage.ai.ModelFile
import dev.kaleve.vernissage.core.Lang
import dev.kaleve.vernissage.ui.App
import dev.kaleve.vernissage.ui.AppState
import dev.kaleve.vernissage.ui.DAY
import dev.kaleve.vernissage.ui.LocalPal
import dev.kaleve.vernissage.ui.Mind
import dev.kaleve.vernissage.ui.NIGHT
import dev.kaleve.vernissage.ui.wake
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var critic: Critic? = null

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        enableEdgeToEdge()
        val state = AppState(Store(this), lifecycleScope, Lang.of(resources.configuration.locales[0])) { critic ?: Critic.of(this).also { critic = it } }
        this.state = state
        fix(intent)
        if (ModelFile.ready(this)) lifecycleScope.launch { wake(state) } else state.mind = Mind.MISSING
        setContent {
            CompositionLocalProvider(LocalPal provides if (isSystemInDarkTheme()) NIGHT else DAY) { App(state) }
        }
    }

    private lateinit var state: AppState

    override fun onNewIntent(intent: android.content.Intent) { super.onNewIntent(intent); fix(intent) }

    /** Debug builds only: a test can fix the tasks from the launching intent. */
    private fun fix(i: android.content.Intent) {
        if (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE == 0) return
        i.getStringExtra("tasks")?.let { state.fixedTasks = it.split("|") }
        i.getStringExtra("host")?.split(":")?.takeIf { it.size == 2 }?.let { (h, p) -> state.fixedHost = dev.kaleve.vernissage.net.Found("Test: $h", h, p.toInt()) }
    }

    override fun onDestroy() { critic?.close(); super.onDestroy() }
}
