// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** Portable configuration only: no vocabulary, media, scheduling or account data. */
internal data class CategoryBackup(
    val decks: List<DynamicDeck>,
    val tags: List<String>,
) {
    fun encode(): String =
        JSONObject()
            .put("version", 1)
            .put("decks", JSONArray(DynamicDecks.encode(decks)))
            .put("categories", JSONArray(tags))
            .toString()

    /** Existing settings win. Refuse conflicting imports instead of silently overwriting. */
    fun merge(incoming: CategoryBackup): CategoryBackup {
        var merged = decks
        for (deck in incoming.decks) {
            val sameId = merged.firstOrNull { it.id == deck.id }
            val sameName = merged.firstOrNull { it.name.equals(deck.name, true) }
            when {
                sameId == deck -> Unit
                sameId != null || sameName != null -> throw IllegalArgumentException("Conflicting deck definition")
                else -> merged = DynamicDecks.save(merged, deck)
            }
        }
        return CategoryBackup(merged, (tags + incoming.tags).distinctBy { it.lowercase(Locale.ROOT) })
    }

    companion object {
        const val DECKS_KEY = "dynamic_decks_v1"
        const val REGISTRY_KEY = "category_registry_v1"

        fun decode(raw: String): CategoryBackup {
            require(raw.length <= 1_000_000)
            val json = JSONObject(raw)
            require(json.getInt("version") == 1)
            val decks = DynamicDecks.decode(json.getJSONArray("decks").toString())
            require(decks.map { it.name.lowercase(Locale.ROOT) }.distinct().size == decks.size)
            val categories = json.getJSONArray("categories")
            val tags =
                (0 until categories.length()).map { index ->
                    categories.getString(index).also {
                        require(CategoryTagInput.path(it) == it)
                        require(ClassificationCatalog.hskLevel(it) == null)
                        require(!it.substringBefore("::").equals(ClassificationCatalog.HSK, true))
                    }
                }
            return CategoryBackup(decks, tags.distinctBy { it.lowercase(Locale.ROOT) })
        }
    }
}
