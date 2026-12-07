// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import anki.search.searchNode
import com.ichi2.anki.libanki.Collection
import com.ichi2.anki.libanki.SearchJoiner

internal data class CategoryCounts(
    val total: Int,
    val new: Int,
    val due: Int,
    val learningDue: Int = 0,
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
    val eligible = "($query) -is:suspended -is:buried -deck:filtered"
    return CategoryCounts(
        total = total,
        new = findCards("$eligible is:new").size,
        due = findCards("$eligible is:due").size,
        learningDue = findCards("$eligible is:due is:learn").size,
    )
}

/** OR within a level range, AND between classification layers. Null matches no cards. */
internal fun Collection.classificationQuery(
    catalog: ClassificationCatalog,
    layers: List<ClassificationLayer>,
): String? {
    if (layers.isEmpty()) return "deck:*"
    val groups =
        layers.map { layer ->
            val alternatives = catalog.alternatives(layer) ?: return null
            if (alternatives.isEmpty()) return null
            groupSearches(alternatives.map { value -> searchNode { tag = value } }, SearchJoiner.OR)
        }
    return "(${buildSearchString(groups)})"
}

/** One eligibility snapshot per home refresh, instead of three eligibility searches per deck. */
internal class CategoryCountSnapshot(
    private val newIds: Set<Long>,
    private val dueIds: Set<Long>,
    private val learningIds: Set<Long>,
) {
    fun counts(ids: List<Long>): CategoryCounts =
        CategoryCounts(
            total = ids.size,
            new = ids.count { it in newIds },
            due = ids.count { it in dueIds },
            learningDue = ids.count { it in learningIds },
        )
}

internal fun Collection.categoryCountSnapshot(): CategoryCountSnapshot {
    val eligible = "-is:suspended -is:buried -deck:filtered"
    return CategoryCountSnapshot(
        findCards("$eligible is:new").toSet(),
        findCards("$eligible is:due").toSet(),
        findCards("$eligible is:due is:learn").toSet(),
    )
}
