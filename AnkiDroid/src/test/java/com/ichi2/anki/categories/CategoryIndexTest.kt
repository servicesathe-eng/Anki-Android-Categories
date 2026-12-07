// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryIndexTest {
    @Test
    fun groupsHierarchicalAndFlatTags() {
        val tags =
            listOf(
                "Niveau::HSK4",
                "Niveau::HSK3",
                "Thème::Cuisine",
                "Thème::Cuisine::Dessert",
                "Thème::Famille",
                "Grammaire::Verbe",
                "Grammaire::Nom",
                "Niveau",
                "hsk2",
                "HSK-1",
                "favori",
                "THÈME::cuisine",
            )
        val axes = CategoryIndex.fromTags(tags)
        assertEquals(5, axes.size)
        val level = axes.single { it.label.equals("Niveau", true) }
        val theme = axes.single { it.label.equals("Thème", true) }
        assertEquals(2, level.values.size)
        assertEquals(2, theme.values.size)
        val cuisine = theme.values.single { it.label.equals("Cuisine", true) }
        val hsk4 = level.values.single { it.label == "HSK4" }
        assertEquals(CategoryIndex.selectedTags(listOf(hsk4, cuisine)), CategoryIndex.selectedTags(listOf(cuisine, hsk4)))
        assertEquals(1, CategoryIndex.selectedTags(listOf(cuisine, cuisine)).size)
        assertEquals(listOf("HSK 1", "HSK 2"), axes.single { it.label == "HSK" }.values.map { it.label })
        assertEquals(listOf("favori"), axes.single { it.label == "Étiquettes" }.values.map { it.label })
    }

    @Test
    fun emptyAndNestedTags() {
        assertTrue(CategoryIndex.fromTags(emptyList()).isEmpty())
        val axis = CategoryIndex.fromTags(listOf("A::B::C", "A::B::D")).single()
        assertEquals("A::B", axis.values.single().tag)
    }
}
