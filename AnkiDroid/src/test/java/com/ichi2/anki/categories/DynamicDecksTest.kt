// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ichi2.anki.RobolectricTest
import com.ichi2.anki.libanki.Consts
import com.ichi2.anki.libanki.NoteId
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class DynamicDecksTest : RobolectricTest() {
    @Test
    fun `saved definitions automatically include new cards in every matching deck`() {
        val work = ClassificationLayer("Theme", "Theme::Work")
        val hsk2 = ClassificationLayer("HSK", "2")
        val exact = DynamicDecks.create("HSK2", listOf(hsk2))
        val broad =
            DynamicDecks.create(
                "Work HSK1 to 4",
                listOf(hsk2.copy(value = "4", comparison = HskComparison.AT_MOST), work),
            )
        val stored = DynamicDecks.encode(listOf(exact, broad))
        assertTrue(ids(exact).isEmpty())
        assertTrue(ids(broad).isEmpty())

        val first = addTaggedNote("work", "HSK2", "Theme::Work")
        val second = addTaggedNote("office", "HSK3", "Theme::Work")
        val third = addTaggedNote("home", "HSK2", "Theme::Home")
        val definitions = DynamicDecks.decode(stored)
        assertEquals(2, ids(definitions[0]).size)
        assertEquals(2, ids(definitions[1]).size)
        assertEquals(1, (ids(definitions[0]) intersect ids(definitions[1])).size)
        assertEquals(3, col.findCards("").size)

        val originalCards = col.findCards("").toSet()
        val note = col.getNote(third)
        note.addTag("Theme::Work")
        col.updateNote(note)
        assertEquals(3, ids(definitions[1]).size)

        val edited = broad.copy(layers = listOf(work, ClassificationLayer("HSK", "3", HskComparison.AT_LEAST)))
        val updated = DynamicDecks.save(definitions, edited)
        assertEquals(broad.id, updated[1].id)
        assertEquals(1, ids(updated[1]).size)
        assertEquals(listOf(edited), DynamicDecks.delete(updated, exact.id))
        assertEquals(originalCards, col.findCards("").toSet())
        assertEquals(setOf(first, second, third), col.findNotes("").toSet())
    }

    @Test
    fun `definitions preserve zero layers and repeated axes without storing card ids`() {
        val range =
            DynamicDecks.create(
                "HSK 2 to 4",
                listOf(
                    ClassificationLayer("HSK", "2", HskComparison.AT_LEAST),
                    ClassificationLayer("HSK", "4", HskComparison.AT_MOST),
                ),
            )
        val all = DynamicDecks.create("All cards", emptyList())
        val saved = listOf(range, all)
        assertEquals(saved, DynamicDecks.decode(DynamicDecks.encode(saved)))
        assertFailsWith<IllegalArgumentException> { DynamicDecks.save(saved, DynamicDecks.create("all cards", emptyList())) }
        assertFailsWith<IllegalArgumentException> {
            DynamicDecks.decode("""[{"id":"x","name":"Invalid","layers":[{"axis":"HSK","value":"2","comparison":"INVALID"}]}]""")
        }
        addTaggedNote("one", "HSK1")
        addTaggedNote("two", "HSK2")
        addTaggedNote("three", "HSK3")
        addTaggedNote("four", "HSK4")
        addTaggedNote("five", "HSK5")
        addTaggedNote("unclassified")
        assertEquals(3, ids(range).size)
        assertEquals(6, ids(all).size)
    }

    @Test
    fun `a criterion with no matching tags does not widen the deck`() {
        addTaggedNote("unrelated", "HSK2")
        val pending = ClassificationLayer("Theme", "Theme::Food")
        val catalog = ClassificationCatalog.fromTags(col.tags.all())
        assertNull(col.classificationQuery(catalog, listOf(pending)))
        val deck = DynamicDecks.create("Food", listOf(pending))
        assertTrue(ids(deck).isEmpty())
        addTaggedNote("apple", "Theme::Food")
        assertEquals(1, ids(deck).size)
    }

    private fun ids(deck: DynamicDeck): Set<Long> {
        val catalog = ClassificationCatalog.fromTags(col.tags.all())
        val query = col.classificationQuery(catalog, deck.layers) ?: return emptySet()
        return col.findCards(query).toSet()
    }

    private fun addTaggedNote(
        front: String,
        vararg tags: String,
    ): NoteId {
        val note = col.newNote(col.notetypes.byName("Basic")!!)
        note.setField(0, front)
        note.setField(1, "translation")
        tags.forEach(note::addTag)
        col.addNote(note, Consts.DEFAULT_DECK_ID)
        return note.id
    }
}
