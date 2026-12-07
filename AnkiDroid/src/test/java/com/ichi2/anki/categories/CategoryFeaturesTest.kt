// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ichi2.anki.RobolectricTest
import com.ichi2.anki.libanki.DeckId
import com.ichi2.anki.libanki.NoteId
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class CategoryFeaturesTest : RobolectricTest() {
    @Test
    fun `saved layouts round trip and replace only matching names`() {
        val first = CategoryPreset("Chinese", listOf("Level", "Theme"))
        val second = CategoryPreset("French", listOf("Grammar"))
        val replaced = CategoryPreset("chinese", listOf("Theme", "Level"))
        val result = CategoryPresets.save(listOf(first, second), replaced)
        assertEquals(listOf(replaced, second), result)
        assertEquals(result, CategoryPresets.decode(CategoryPresets.encode(result)))
        assertTrue(CategoryPresets.decode("bad JSON").isEmpty())
        val axes = CategoryIndex.fromTags(listOf("Theme::Food", "Level::HSK1"))
        assertEquals(listOf("Theme", "Level"), CategoryPresets.resolve(replaced, axes).map { it.label })
        assertEquals(emptyList(), CategoryPresets.resolve(second, axes))
    }

    @Test
    fun `deck scope includes children but excludes other original decks`() {
        val chinese = col.decks.id("Chinese")
        val child = col.decks.id("Chinese::Words")
        val french = col.decks.id("French")
        addTaggedNote(chinese, "one", "Theme::Food")
        addTaggedNote(child, "two", "Theme::Food")
        addTaggedNote(french, "three", "Theme::Food")
        val food = CategoryValue("Food", "Theme::Food")
        assertEquals(3, col.categoryCounts(col.categoryQuery(listOf(food))).total)
        assertEquals(2, col.categoryCounts(col.categoryQuery(listOf(food), "Chinese")).total)
        assertEquals(1, col.categoryCounts(col.categoryQuery(listOf(food), "French")).total)
    }

    @Test
    fun `category mutation adds renames and removes tags without deleting cards`() {
        val deck = col.decks.id("Chinese")
        val first = addTaggedNote(deck, "apple", "Level::HSK1")
        val second = addTaggedNote(deck, "rice", "Theme::Food", "Other::Keep")
        val originalCards = col.findCards("").toSet()

        col.assignCategory(listOf(first), "Theme::Food::Fruit")
        col.renameCategory("Theme::Food", "Cuisine")
        assertEquals(setOf(first, second), col.findNotes("tag:Theme::Cuisine").toSet())
        assertTrue("Theme::Cuisine::Fruit" in col.getNote(first).tags)
        col.assignCategory(listOf(second), "Theme::Other")
        assertFailsWith<IllegalArgumentException> { col.renameCategory("Theme::Cuisine", "Other") }
        col.removeCategory("Theme::Cuisine")
        assertTrue(col.findNotes("tag:Theme::Cuisine").isEmpty())
        assertTrue("Level::HSK1" in col.getNote(first).tags)
        assertTrue("Other::Keep" in col.getNote(second).tags)
        assertEquals(originalCards, col.findCards("").toSet())
    }

    @Test
    fun `tag input does not accept wildcard or malformed paths`() {
        assertEquals("Theme::World_history", CategoryTagInput.path("Theme::World history"))
        assertEquals("主题::家庭", CategoryTagInput.path("主题::家庭"))
        assertNull(CategoryTagInput.path("Theme::*"))
        assertNull(CategoryTagInput.path("Theme::::Food"))
        assertNull(CategoryTagInput.path("single"))
        assertNull(CategoryTagInput.path("Theme::Food\nOther"))
    }

    @Test
    fun `quick study preserves card identity and original deck when emptied`() {
        val original = col.decks.id("Chinese")
        addTaggedNote(original, "apple", "Theme::Food")
        addTaggedNote(original, "rice", "Theme::Food")
        val ids = col.findCards("").toSet()
        val query = col.categoryQuery(listOf(CategoryValue("Food", "Theme::Food")))
        val session = col.createCategorySession("$query is:new", 1).id
        val moved = ids.map { col.getCard(it) }.filter { it.did == session }
        assertEquals(1, moved.size)
        assertEquals(original, moved.single().oDid)
        assertTrue(col.sched.getOrCreateFilteredDeck(session).config.reschedule)
        assertEquals(ids, col.findCards("").toSet())
        col.sched.emptyFilteredDeck(session)
        assertTrue(ids.all { col.getCard(it).did == original })
        assertEquals(ids, col.findCards("").toSet())
    }

    private fun addTaggedNote(
        deck: DeckId,
        front: String,
        vararg tags: String,
    ): NoteId {
        val note = col.newNote(col.notetypes.byName("Basic")!!)
        note.setField(0, front)
        note.setField(1, "translation")
        tags.forEach(note::addTag)
        col.addNote(note, deck)
        return note.id
    }
}
