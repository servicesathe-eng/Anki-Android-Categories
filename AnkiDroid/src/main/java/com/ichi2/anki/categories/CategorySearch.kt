// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import anki.search.searchNode
import com.ichi2.anki.libanki.Collection

internal data class CategoryCounts(
    val total: Int,
    val new: Int,
    val due: Int,
)

/** Use Anki's own search parser so category browsing never modifies the collection. */
internal fun Collection.categoryQuery(
    path: List<CategoryValue>,
    deckName: String? = null,
): String {
    require(path.isNotEmpty())
    val nodes = CategoryIndex.selectedTags(path).map { value -> searchNode { tag = value } }.toMutableList()
    if (deckName != null) nodes.add(searchNode { deck = deckName })
    return buildSearchString(nodes)
}

/** Counts before scheduler daily limits; due includes due learning and review cards. */
internal fun Collection.categoryCounts(query: String): CategoryCounts {
    require(query.isNotBlank())
    val total = findCards(query).size
    if (total == 0) return CategoryCounts(0, 0, 0)
    val eligible = "$query -is:suspended -is:buried -deck:filtered"
    return CategoryCounts(
        total = total,
        new = findCards("$eligible is:new").size,
        due = findCards("$eligible is:due").size,
    )
}
