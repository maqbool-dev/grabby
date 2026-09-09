package dev.azm.grabby

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.azm.grabby.data.AudioPlayer
import dev.azm.grabby.data.DownloadRepository
import dev.azm.grabby.data.Prefs
import dev.azm.grabby.data.YtDlpEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class GrabbyApp : Application() {

    lateinit var prefs: Prefs
        private set
    lateinit var repository: DownloadRepository
        private set
    val audioPlayer = AudioPlayer()

    var ytdlpVersion: String? by mutableStateOf(null)
        private set

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        repository = DownloadRepository(this, prefs)

        // Unpacking the Python runtime takes a moment on first launch; do it off
        // the main thread so the first screen still appears immediately.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            YtDlpEngine.ensureInit(this@GrabbyApp)
            ytdlpVersion = YtDlpEngine.version(this@GrabbyApp)
        }
    }
}
