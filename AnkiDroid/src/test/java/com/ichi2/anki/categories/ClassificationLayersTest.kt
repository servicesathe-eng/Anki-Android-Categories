// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ichi2.anki.RobolectricTest
import com.ichi2.anki.libanki.Consts
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class ClassificationLayersTest : RobolectricTest() {
    @Test
    fun `HSK comparison is inclusive at both boundaries`() {
        assertEquals(listOf(2), (1..9).filter { HskComparison.EXACT.accepts(it, 2) })
        assertEquals((2..9).toList(), (1..9).filter { HskComparison.AT_LEAST.accepts(it, 2) })
        assertEquals(listOf(1, 2), (1..9).filter { HskComparison.AT_MOST.accepts(it, 2) })
        assertEquals(listOf(9), (1..9).filter { HskComparison.AT_LEAST.accepts(it, 9) })
        assertEquals(listOf(1), (1..9).filter { HskComparison.AT_MOST.accepts(it, 1) })
    }

    @Test
    fun `catalog recognizes level aliases without treating unrelated tags as levels`() {
        val catalog =
            ClassificationCatalog.fromTags(
                listOf("HSK2", "Level::HSK2", "HSK::3", "Niveau::HSK4", "主题::家庭", "Theme::HSK5", "HSK"),
            )
        assertEquals(setOf("HSK2", "Level::HSK2"), catalog.hskTags[2]?.toSet())
        assertEquals(listOf("HSK::3"), catalog.hskTags[3])
        assertEquals(listOf("Niveau::HSK4"), catalog.hskTags[4])
        assertNull(catalog.hskTags[5])
        assertTrue(catalog.axes.any { it.label == "Theme" })
    }

    @Test
    fun `range unions and category intersections return the same original cards in any layer order`() {
        addTaggedNote("one", "HSK1", "Theme::Food", "Grammar::Noun")
        addTaggedNote("two", "Level::HSK2", "Theme::Food", "Grammar::Verb")
        addTaggedNote("three", "HSK::3", "Theme::Food", "Grammar::Noun")
        addTaggedNote("four", "Niveau::HSK4", "Theme::Home", "Grammar::Noun")
        addTaggedNote("nine", "HSK9", "Theme::Food", "Grammar::Noun")
        addTaggedNote("untagged level", "Theme::Food", "Grammar::Noun")
        val catalog = ClassificationCatalog.fromTags(col.tags.all())
        val food = ClassificationLayer("Theme", "Theme::Food")
        val noun = ClassificationLayer("Grammar", "Grammar::Noun")
        val hsk = ClassificationLayer("HSK", "2")
        val originalIds = col.findCards("").toSet()

        fun count(vararg layers: ClassificationLayer): Int {
            val query = requireNotNull(col.classificationQuery(catalog, layers.toList()))
            return col.categoryCounts(query).total
        }

        assertEquals(1, count(hsk, food))
        assertEquals(2, count(hsk.copy(comparison = HskComparison.AT_MOST), food))
        assertEquals(3, count(hsk.copy(comparison = HskComparison.AT_LEAST), food))
        assertEquals(2, count(hsk.copy(comparison = HskComparison.AT_LEAST), food, noun))
        assertEquals(
            count(hsk.copy(comparison = HskComparison.AT_LEAST), food, noun),
            count(noun, food, hsk.copy(comparison = HskComparison.AT_LEAST)),
        )
        assertEquals(originalIds, col.findCards("").toSet())
        assertNull(col.classificationQuery(catalog, listOf(ClassificationLayer("HSK", "8"))))
        assertNull(col.classificationQuery(catalog, listOf(ClassificationLayer("Theme", "Theme::Missing"))))
    }

    @Test
    fun `persisted layers preserve selected values order and comparison`() {
        val layers =
            listOf(
                ClassificationLayer("HSK", "2", HskComparison.AT_MOST),
                ClassificationLayer("主题", "主题::家庭"),
                ClassificationLayer("Grammar", "Grammar::Noun"),
            )
        assertEquals(layers, ClassificationState.decode(ClassificationState.encode(layers)))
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
