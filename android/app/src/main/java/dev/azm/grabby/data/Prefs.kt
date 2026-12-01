package dev.azm.grabby.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/**
 * Settings, mirrored into SharedPreferences on assignment. Each value is backed
 * by Compose state, so `prefs.wifiOnly = true` both persists and recomposes.
 */
class Prefs(context: Context) {

    private val store = context.getSharedPreferences("grabby", Context.MODE_PRIVATE)

    private fun string(key: String, default: String) = object : ReadWriteProperty<Any?, String> {
        private var state by mutableStateOf(store.getString(key, default) ?: default)
        override fun getValue(thisRef: Any?, property: KProperty<*>) = state
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: String) {
            state = value
            store.edit().putString(key, value).apply()
        }
    }

    private fun boolean(key: String, default: Boolean) = object : ReadWriteProperty<Any?, Boolean> {
        private var state by mutableStateOf(store.getBoolean(key, default))
        override fun getValue(thisRef: Any?, property: KProperty<*>) = state
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) {
            state = value
            store.edit().putBoolean(key, value).apply()
        }
    }

    private fun int(key: String, default: Int) = object : ReadWriteProperty<Any?, Int> {
        private var state by mutableStateOf(store.getInt(key, default))
        override fun getValue(thisRef: Any?, property: KProperty<*>) = state
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) {
            state = value
            store.edit().putInt(key, value).apply()
        }
    }

    // Downloads
    var videoQuality by string("videoQuality", "Best available")
    var audioChoice by string("audioChoice", "MP3 · 320 kbps")
    var videoFolder by string("videoFolder", "Movies/Grabby")
    var audioFolder by string("audioFolder", "Music/Grabby")
    var fileNames by string("fileNames", "{title} – {uploader}")

    // Automation
    var watchClipboard by boolean("watchClipboard", true)
    var wifiOnly by boolean("wifiOnly", false)
    var parallel by int("parallel", 3)

    // Look
    var accent by string("accent", "LIME")

    // Engine — kept from 1.x; the redesign has no row for these, but they are
    // what made 4K and Instagram work, so they stay reachable.
    var preferMp4 by boolean("preferMp4", true)
    var cookiesPath by string("cookiesPath", "")

    /** The in-app updater's own daily check, separate from yt-dlp's. */
    var lastAppCheck: Long
        get() = store.getLong("lastAppCheck", 0L)
        set(value) { store.edit().putLong("lastAppCheck", value).apply() }

    /** An update the user waved away on Home; it stays reachable from Settings. */
    var dismissedUpdate by string("dismissedUpdate", "")

    var lastUpdateCheck: Long
        get() = store.getLong("lastUpdateCheck", 0L)
        set(value) { store.edit().putLong("lastUpdateCheck", value).apply() }

    /**
     * Timestamp of the last clipboard item we looked at. Comparing timestamps
     * lets us skip an unchanged clip without reading it, and Android 12+ shows a
     * "pasted from your clipboard" notice on every read.
     */
    var lastClipStamp: Long
        get() = store.getLong("lastClipStamp", 0L)
        set(value) { store.edit().putLong("lastClipStamp", value).apply() }
}
