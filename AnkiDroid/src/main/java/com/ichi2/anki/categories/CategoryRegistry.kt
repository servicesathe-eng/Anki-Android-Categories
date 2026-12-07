// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import android.content.Context
import androidx.core.content.edit
import com.ichi2.anki.AnkiDroidApp
import com.ichi2.anki.common.preferences.sharedPrefs
import org.json.JSONArray
import java.util.Locale

/** Suggestions can exist before a single note uses them. All membership comes from actual note tags. */
internal class CategoryRegistry(context: Context) {
    private val prefs = AnkiDroidApp.wrapForActiveProfile(context).sharedPrefs()

    fun registered(): List<String> {
        val array = JSONArray(prefs.getString(KEY, "[]") ?: "[]")
        return (0 until array.length()).map { array.getString(it) }.filter { CategoryTagInput.path(it) == it }
    }

    fun suggestions(): List<String> {
        val decks = DynamicDecks.decode(prefs.getString(CategoryBackup.DECKS_KEY, "[]") ?: "[]")
        val fromDecks =
            decks.flatMap { deck ->
                deck.layers.filterNot { it.axis.equals(ClassificationCatalog.HSK, true) }.map { it.value }
            }
        return (registered() + fromDecks).distinctBy { it.lowercase(Locale.ROOT) }
    }

    fun add(tag: String) {
        require(CategoryTagInput.path(tag) == tag)
        require(ClassificationCatalog.hskLevel(tag) == null)
        require(!tag.substringBefore("::").equals(ClassificationCatalog.HSK, true))
        write(registered() + tag)
    }

    /** Removing a suggestion never removes a tag from a note or changes a saved deck. */
    fun remove(tag: String) {
        write(registered().filterNot { it.equals(tag, true) })
    }

    private fun write(tags: List<String>) {
        val values = tags.distinctBy { it.lowercase(Locale.ROOT) }.sortedWith(String.CASE_INSENSITIVE_ORDER)
        prefs.edit { putString(KEY, JSONArray(values).toString()) }
    }

    private companion object {
        const val KEY = CategoryBackup.REGISTRY_KEY
    }
}

/** Note-level changes remain a draft until the native note editor saves. */
internal object NoteCharacteristics {
    fun setHsk(
        tags: List<String>,
        level: Int?,
    ): List<String> {
        require(level == null || level in 1..9)
        val remaining = tags.filter { ClassificationCatalog.hskLevel(it) == null }
        return if (level == null) remaining else remaining + "HSK$level"
    }

    fun add(
        tags: List<String>,
        tag: String,
    ): List<String> = if (tags.any { it.equals(tag, true) }) tags else tags + tag

    fun remove(
        tags: List<String>,
        tag: String,
    ): List<String> = tags.filterNot { it.equals(tag, true) }
}
