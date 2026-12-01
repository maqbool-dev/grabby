package dev.azm.grabby

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.azm.grabby.data.DownloadRepository
import dev.azm.grabby.data.Prefs
import dev.azm.grabby.data.Updates
import dev.azm.grabby.data.YtDlpEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class GrabbyApp : Application() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var prefs: Prefs
        private set
    lateinit var repository: DownloadRepository
        private set
    lateinit var updates: Updates
        private set

    var ytdlpVersion: String? by mutableStateOf(null)
        private set
    var updatingEngine by mutableStateOf(false)
        private set
    var engineMessage: String? by mutableStateOf(null)
        private set

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        repository = DownloadRepository(this, prefs)
        updates = Updates(this, prefs)
        updates.check(force = false)
        refreshEngine(force = false)
    }

    /**
     * The yt-dlp inside the APK ages the moment it ships, and sites break against
     * old versions within weeks. Checking daily keeps the app working without
     * needing a new APK every time YouTube changes something.
     */
    fun refreshEngine(force: Boolean) {
        if (updatingEngine) return
        scope.launch {
            YtDlpEngine.ensureInit(this@GrabbyApp)
            ytdlpVersion = YtDlpEngine.version(this@GrabbyApp)

            val aDay = 24 * 60 * 60 * 1000L
            val due = force || System.currentTimeMillis() - prefs.lastUpdateCheck > aDay
            if (!due) return@launch

            updatingEngine = true
            engineMessage = null
            YtDlpEngine.update(this@GrabbyApp)
                .onSuccess { changed ->
                    prefs.lastUpdateCheck = System.currentTimeMillis()
                    ytdlpVersion = YtDlpEngine.version(this@GrabbyApp)
                    engineMessage = if (changed) "Updated" else "Already current"
                }
                .onFailure { engineMessage = "Update failed — check your connection" }
            updatingEngine = false
        }
    }
}
