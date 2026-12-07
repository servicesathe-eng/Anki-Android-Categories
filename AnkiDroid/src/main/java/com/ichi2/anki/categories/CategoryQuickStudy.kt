// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import anki.collection.OpChangesWithId
import anki.decks.Deck.Filtered.SearchTerm.Order
import anki.decks.DeckKt.FilteredKt.searchTerm
import anki.decks.DeckKt.filtered
import anki.decks.filteredDeckForUpdate
import com.ichi2.anki.libanki.Collection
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
