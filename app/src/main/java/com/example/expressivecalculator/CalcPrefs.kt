package com.example.expressivecalculator

import android.content.Context

object CalcPrefs {
    private const val PREFS = "calc_prefs"
    private const val KEY_HISTORY = "history_v1"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun loadHistory(ctx: Context): List<HistoryItem> {
        val raw = prefs(ctx).getString(KEY_HISTORY, null) ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return raw.split('\u0002').mapNotNull { entry ->
            val parts = entry.split('\u0001', limit = 2)
            if (parts.size == 2) HistoryItem(parts[0], parts[1]) else null
        }.take(100)
    }

    fun saveHistory(ctx: Context, history: List<HistoryItem>) {
        val raw = history.joinToString("\u0002") { "${it.expression}\u0001${it.result}" }
        prefs(ctx).edit().putString(KEY_HISTORY, raw).apply()
    }
}