// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ichi2.anki.RobolectricTest
import com.ichi2.anki.libanki.Consts
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class CategorySearchTest : RobolectricTest() {
    @Test
    fun `category intersections read original cards independently of axis order`() {
        addTaggedNote("apple", "Level::HSK1", "Theme::Food::Fruit")
        addTaggedNote("family", "Level::HSK1", "Theme::Family")
        addTaggedNote("rice", "Level::HSK2", "Theme::Food")
        val axes = CategoryIndex.fromTags(col.tags.all())
        val level = axes.single { it.label == "Level" }.values.single { it.label == "HSK1" }
        val food = axes.single { it.label == "Theme" }.values.single { it.label == "Food" }
        val originalIds = col.findCards("").toSet()
        val query = col.categoryQuery(listOf(level, food))

        assertEquals(2, col.categoryCounts(col.categoryQuery(listOf(level))).total)
        assertEquals(2, col.categoryCounts(col.categoryQuery(listOf(food))).total)
        assertEquals(CategoryCounts(1, 1, 0), col.categoryCounts(query))
        assertEquals(
            col.findCards(query),
            col.findCards(col.categoryQuery(listOf(food, level))),
        )
        assertEquals(originalIds, col.findCards("").toSet())
    }

    private fun addTaggedNote(
        front: String,
        vararg tags: String,
    ) {
        val note = col.newNote(col.notetypes.byName("Basic")!!)
        note.setField(0, front)
        note.setField(1, "translation")
        tags.forEach(note::addTag)
        col.addNote(note, Consts.DEFAULT_DECK_ID)
    }
}
