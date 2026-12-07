// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import anki.collection.OpChangesWithId
import anki.search.searchNode
import anki.decks.Deck.Filtered.SearchTerm.Order
import anki.decks.DeckKt.FilteredKt.searchTerm
import anki.decks.DeckKt.filtered
import anki.decks.filteredDeckForUpdate
import com.ichi2.anki.libanki.Collection
import com.ichi2.anki.libanki.DeckId
import java.util.UUID

/** Explicit custom study: a new native filtered deck, never an overwritten user deck. */
internal fun Collection.createCategorySession(
    query: String,
    limit: Int,
): OpChangesWithId {
    require(query.isNotBlank())
    require(limit in 1..100)
    val sessionName = "Categories - " + UUID.randomUUID().toString().take(12)
    check(decks.idForName(sessionName) == null)
    val request =
        filteredDeckForUpdate {
            id = 0
            name = sessionName
            allowEmpty = false
            config =
                filtered {
                    reschedule = true
                    searchTerms.add(
                        searchTerm {
                            search = "$query -is:suspended -is:buried -deck:filtered"
                            this.limit = limit
                            order = Order.DUE
                        },
                    )
                }
        }
    return sched.addOrUpdateFilteredDeck(request)
}

/** A session is owned only if both its backend ID and exact generated name still match. */
internal data class CategorySessionRef(
    val id: DeckId,
    val name: String,
    val previousDeck: DeckId,
)

internal fun Collection.ownsCategorySession(ref: CategorySessionRef): Boolean =
    ref.name.startsWith("Categories - ") &&
        decks.nameIfExists(ref.id) == ref.name &&
        decks.isFiltered(ref.id)

/** Never remove a regular deck or a filtered deck with remaining cards/children. */
internal fun Collection.canDeleteEmptyCategorySession(ref: CategorySessionRef): Boolean =
    ownsCategorySession(ref) &&
        decks.allNamesAndIds().none { it.name.startsWith(ref.name + "::", ignoreCase = true) } &&
        findCards(buildSearchString(listOf(searchNode { deck = ref.name }))).isEmpty()
