// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** A named, durable search definition. No card IDs or scheduling state are stored here. */
internal data class DynamicDeck(
    val id: String,
    val name: String,
    val layers: List<ClassificationLayer>,
)

internal object DynamicDecks {
    fun create(
        name: String,
        layers: List<ClassificationLayer>,
    ): DynamicDeck = DynamicDeck(UUID.randomUUID().toString(), name.trim(), layers.toList())

    fun save(
        decks: List<DynamicDeck>,
        deck: DynamicDeck,
    ): List<DynamicDeck> {
        require(deck.name.isNotBlank())
        require(decks.none { it.id != deck.id && it.name.equals(deck.name, true) })
        val index = decks.indexOfFirst { it.id == deck.id }
        return if (index < 0) decks + deck else decks.toMutableList().apply { set(index, deck) }
    }

    fun delete(
        decks: List<DynamicDeck>,
        id: String,
    ): List<DynamicDeck> = decks.filterNot { it.id == id }

    fun encode(decks: List<DynamicDeck>): String =
        JSONArray(
            decks.map {
                JSONObject()
                    .put("id", it.id)
                    .put("name", it.name)
                    .put("layers", JSONArray(ClassificationState.encode(it.layers)))
            },
        ).toString()

    /** Fail closed on malformed data: never convert corrupt criteria into an all-card deck. */
    fun decode(raw: String): List<DynamicDeck> {
        val array = JSONArray(raw)
        val decks =
            (0 until array.length()).map { index ->
                val item = array.getJSONObject(index)
                val layerArray = item.getJSONArray("layers")
                val layers = ClassificationState.decode(layerArray.toString())
                require(layers.size == layerArray.length())
                DynamicDeck(item.getString("id"), item.getString("name"), layers)
            }
        require(decks.all { it.id.isNotBlank() && it.name.isNotBlank() })
        require(decks.map { it.id }.distinct().size == decks.size)
        return decks
    }
}
