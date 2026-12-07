// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import androidx.test.ext.junit.runners.AndroidJUnit4
import anki.scheduler.CardAnswer.Rating
import com.ichi2.anki.RobolectricTest
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class DynamicDeckIntegrationTest : RobolectricTest() {
    @Test
    fun `editing note characteristics preserves unrelated tags and updates all matching decks`() {
        val original = listOf("HSK2", "Level::HSK2", "Theme::Work", "marked")
        val edited = NoteCharacteristics.setHsk(original, 4)
        val withTheme = NoteCharacteristics.add(edited, "Theme::Home")
        assertEquals(listOf("Theme::Work", "marked", "HSK4", "Theme::Home"), withTheme)
        assertEquals(withTheme, NoteCharacteristics.add(withTheme, "theme::home"))
        assertEquals(edited, NoteCharacteristics.remove(withTheme, "Theme::Home"))
        assertEquals(listOf("Theme::Work", "marked"), NoteCharacteristics.setHsk(edited, null))

        val note = col.newNote(col.notetypes.byName("Basic")!!)
        note.setField(0, "work")
        note.setField(1, "translation")
        original.forEach(note::addTag)
        col.addNote(note, col.decks.selected())
        val ids = col.findCards("").toSet()
        note.tags.toList().forEach(note::removeTag)
        withTheme.forEach(note::addTag)
        col.updateNote(note)
        val catalog = ClassificationCatalog.fromTags(col.tags.all())
        val hsk = ClassificationLayer("HSK", "4")
        val work = ClassificationLayer("Theme", "Theme::Work")
        val home = ClassificationLayer("Theme", "Theme::Home")
        val workQuery = requireNotNull(col.classificationQuery(catalog, listOf(hsk, work)))
        val homeQuery = requireNotNull(col.classificationQuery(catalog, listOf(hsk, home)))
        assertEquals(ids, col.findCards(workQuery).toSet())
        assertEquals(ids, col.findCards(homeQuery).toSet())
    }

    @Test
    fun `configuration backup round trips and does not overwrite existing definitions`() {
        val deck = DynamicDecks.create("HSK2", listOf(ClassificationLayer("HSK", "2")))
        val other = DynamicDecks.create("Food", listOf(ClassificationLayer("Theme", "Theme::Food")))
        val local = CategoryBackup(listOf(deck), listOf("Theme::Work"))
        val incoming = CategoryBackup(listOf(deck, other), listOf("theme::work", "Theme::Food"))
        assertEquals(local, CategoryBackup.decode(local.encode()))
        assertEquals(listOf(deck, other), local.merge(incoming).decks)
        assertEquals(listOf("Theme::Work", "Theme::Food"), local.merge(incoming).tags)
        assertFailsWith<IllegalArgumentException> {
            local.merge(CategoryBackup(listOf(deck.copy(name = "Changed")), emptyList()))
        }
        assertFailsWith<IllegalArgumentException> {
            local.merge(CategoryBackup(listOf(DynamicDecks.create("hsk2", emptyList())), emptyList()))
        }
    }

    @Test
    fun `one FSRS answer updates overlapping decks and survives session cleanup`() {
        col.config.set("fsrs", true)
        val original = col.decks.id("Chinese")
        val note = col.newNote(col.notetypes.byName("Basic")!!)
        note.setField(0, "work")
        note.setField(1, "translation")
        note.addTag("HSK2")
        note.addTag("Theme::Work")
        col.addNote(note, original)
        val cardId = col.findCards("").single()
        val catalog = ClassificationCatalog.fromTags(col.tags.all())
        val level = requireNotNull(col.classificationQuery(catalog, listOf(ClassificationLayer("HSK", "2"))))
        val work = requireNotNull(col.classificationQuery(catalog, listOf(ClassificationLayer("Theme", "Theme::Work"))))
        assertEquals(1, col.categoryCounts(level).new)
        assertEquals(1, col.categoryCounts(work).new)
        val snapshot = col.categoryCountSnapshot()
        assertEquals(col.categoryCounts(level), snapshot.counts(col.findCards(level)))
        assertEquals(col.categoryCounts(work), snapshot.counts(col.findCards(work)))

        val session = col.createCategorySession("$level is:new", 1).id
        val ref = CategorySessionRef(session, requireNotNull(col.decks.nameIfExists(session)), original)
        assertTrue(col.ownsCategorySession(ref))
        assertFalse(col.canDeleteEmptyCategorySession(ref))
        col.decks.select(session)
        val card = col.getCard(cardId)
        card.startTimer()
        col.sched.answerCard(card, Rating.EASY)
        val reviewed = col.getCard(cardId)
        assertTrue(reviewed.reps > 0)

        col.sched.emptyFilteredDeck(session)
        assertTrue(col.canDeleteEmptyCategorySession(ref))
        col.decks.select(original)
        col.decks.remove(listOf(session))
        assertEquals(listOf(cardId), col.findCards("").toList())
        val after = col.getCard(cardId)
        assertEquals(original, after.did)
        assertEquals(reviewed.reps, after.reps)
        assertEquals(reviewed.ivl, after.ivl)
        assertEquals(0, col.categoryCounts(level).new)
        assertEquals(0, col.categoryCounts(work).new)
        assertEquals(1, col.categoryCounts(level).total)
        assertEquals(1, col.categoryCounts(work).total)
        val afterSnapshot = col.categoryCountSnapshot()
        assertEquals(col.categoryCounts(level), afterSnapshot.counts(col.findCards(level)))
        assertEquals(col.categoryCounts(work), afterSnapshot.counts(col.findCards(work)))
        assertFalse(col.ownsCategorySession(CategorySessionRef(original, "Chinese", original)))
    }
}
