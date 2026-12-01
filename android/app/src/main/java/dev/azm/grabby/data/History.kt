package dev.azm.grabby.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * What we knew about a download when it finished: its real title, the site it
 * came from and that site's cover image. MediaStore keeps none of this, and the
 * Library's badges, artwork and "new" tags depend on it.
 */
class History(context: Context) {

    data class Record(
        val uri: String,
        val title: String,
        val platform: String?,
        val thumbnail: String?,
        val durationSec: Int,
        val format: String,
        val addedAt: Long,      // seconds
    )

    private val file = File(context.filesDir, "history.json")
    private val records = linkedMapOf<String, Record>()

    init {
        runCatching {
            val array = JSONArray(file.readText())
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                val r = Record(
                    uri = o.getString("uri"),
                    title = o.optString("title"),
                    platform = o.optString("platform").ifBlank { null },
                    thumbnail = o.optString("thumbnail").ifBlank { null },
                    durationSec = o.optInt("durationSec"),
                    format = o.optString("format"),
                    addedAt = o.optLong("addedAt"),
                )
                records[r.uri] = r
            }
        }
    }

    @Synchronized
    fun get(uri: String): Record? = records[uri]

    @Synchronized
    fun add(record: Record) {
        records[record.uri] = record
        save()
    }

    /** Drops entries whose file the user has since deleted. */
    @Synchronized
    fun retainOnly(uris: Set<String>) {
        if (records.keys.retainAll(uris)) save()
    }

    private fun save() {
        val array = JSONArray()
        records.values.forEach { r ->
            array.put(
                JSONObject()
                    .put("uri", r.uri)
                    .put("title", r.title)
                    .put("platform", r.platform ?: "")
                    .put("thumbnail", r.thumbnail ?: "")
                    .put("durationSec", r.durationSec)
                    .put("format", r.format)
                    .put("addedAt", r.addedAt)
            )
        }
        runCatching { file.writeText(array.toString()) }
    }
}
