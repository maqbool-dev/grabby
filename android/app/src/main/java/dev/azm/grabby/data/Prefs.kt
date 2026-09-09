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

    var videoQuality by string("videoQuality", "1080p")
    var audioBitrate by string("audioBitrate", "320")
    var cookiesPath by string("cookiesPath", "")
    var wifiOnly by boolean("wifiOnly", true)
    var detectLinks by boolean("detectLinks", true)
    var preferMp4 by boolean("preferMp4", false)
    var onboarded by boolean("onboarded", false)

    var lastUpdateCheck: Long
        get() = store.getLong("lastUpdateCheck", 0L)
        set(value) { store.edit().putLong("lastUpdateCheck", value).apply() }
}
