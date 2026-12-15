package com.monolabs.speedlimiter

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

/** A website filter entry retained on-device until the user deletes it. */
data class BlockedWebsite(
    val domain: String,
    val addedAtEpochMs: Long,
)

/** Local-only persistence for the website filters menu. */
class WebsiteFilterPreferences(context: Context) {
    private val preferences = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    fun readWebsites(): List<BlockedWebsite> {
        val raw = preferences.getString(KEY_WEBSITES, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            List(array.length()) { index ->
                val item = array.getJSONObject(index)
                BlockedWebsite(
                    domain = item.getString("domain"),
                    addedAtEpochMs = item.optLong("addedAt", 0L),
                )
            }.filter { it.domain.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    fun writeWebsites(websites: List<BlockedWebsite>) {
        val array = JSONArray()
        websites.forEach { website ->
            array.put(
                JSONObject()
                    .put("domain", website.domain)
                    .put("addedAt", website.addedAtEpochMs),
            )
        }
        preferences.edit { putString(KEY_WEBSITES, array.toString()) }
    }

    fun readDescription(): String =
        preferences.getString(KEY_DESCRIPTION, DEFAULT_DESCRIPTION) ?: DEFAULT_DESCRIPTION

    fun writeDescription(description: String) {
        preferences.edit { putString(KEY_DESCRIPTION, description) }
    }

    fun clear() {
        preferences.edit { clear() }
    }

    private companion object {
        const val FILE_NAME = "monolabs_website_filters"
        const val KEY_WEBSITES = "websites"
        const val KEY_DESCRIPTION = "blocked_description"
        const val DEFAULT_DESCRIPTION = "This website is blocked by MONOLABS."
    }
}
