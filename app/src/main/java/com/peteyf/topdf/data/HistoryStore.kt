package com.peteyf.topdf.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

data class HistoryEntry(
    val id: String,
    val displayName: String,
    val format: String,
    val timestamp: Long,
    val success: Boolean,
    val sizeBytes: Long,
    val outputUri: String,
    val warnings: List<String>,
    val errorMessage: String?
)

object HistoryStore {

    private const val FILE = "conversion_history"
    private const val KEY_ENTRIES = "entries"
    private const val MAX_ENTRIES = 100

    fun load(context: Context): MutableList<HistoryEntry> {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_ENTRIES, null) ?: return mutableListOf()
        val entries = mutableListOf<HistoryEntry>()
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val warningsJson = obj.optJSONArray("warnings")
                val warnings = mutableListOf<String>()
                if (warningsJson != null) {
                    for (j in 0 until warningsJson.length()) {
                        warnings.add(warningsJson.getString(j))
                    }
                }
                entries.add(
                    HistoryEntry(
                        id = obj.getString("id"),
                        displayName = obj.getString("displayName"),
                        format = obj.optString("format", ""),
                        timestamp = obj.getLong("timestamp"),
                        success = obj.getBoolean("success"),
                        sizeBytes = obj.optLong("sizeBytes", -1L),
                        outputUri = obj.optString("outputUri", ""),
                        warnings = warnings,
                        errorMessage = if (obj.has("errorMessage")) obj.getString("errorMessage") else null
                    )
                )
            }
        } catch (e: JSONException) {
            return mutableListOf()
        }
        entries.sortByDescending { it.timestamp }
        return entries
    }

    fun add(context: Context, entry: HistoryEntry) {
        val entries = load(context)
        entries.add(0, entry)
        while (entries.size > MAX_ENTRIES) {
            entries.removeAt(entries.size - 1)
        }
        persist(context, entries)
    }

    fun remove(context: Context, id: String) {
        val entries = load(context)
        entries.removeAll { it.id == id }
        persist(context, entries)
    }

    fun clear(context: Context) {
        persist(context, mutableListOf())
    }

    private fun persist(context: Context, entries: List<HistoryEntry>) {
        val array = JSONArray()
        for (entry in entries) {
            val obj = JSONObject()
            obj.put("id", entry.id)
            obj.put("displayName", entry.displayName)
            obj.put("format", entry.format)
            obj.put("timestamp", entry.timestamp)
            obj.put("success", entry.success)
            obj.put("sizeBytes", entry.sizeBytes)
            obj.put("outputUri", entry.outputUri)
            obj.put("warnings", JSONArray(entry.warnings))
            if (entry.errorMessage != null) {
                obj.put("errorMessage", entry.errorMessage)
            }
            array.put(obj)
        }
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ENTRIES, array.toString())
            .apply()
    }
}
