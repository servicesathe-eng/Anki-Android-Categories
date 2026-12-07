// SPDX-License-Identifier: GPL-3.0-or-later
package com.ichi2.anki.categories

import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import anki.search.searchNode
import com.ichi2.anki.CollectionManager.withCol
import com.ichi2.anki.DeckPicker
import com.ichi2.anki.R
import com.ichi2.anki.common.destinations.BrowserDestination
import com.ichi2.anki.common.destinations.navigate
import com.ichi2.anki.filtered.FilteredDeckOptionsFragment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Entry point from the normal DeckPicker overflow menu. */
internal fun DeckPicker.openCategoryDecks() = CategoryDeckNavigator(this).open()

/** Read-only navigation until the user explicitly opens Anki's filtered-deck builder. */
private class CategoryDeckNavigator(private val activity: DeckPicker) {
    private data class Group(val value: CategoryValue, val count: Int)
    private data class Page(val groups: List<Group>, val query: String?, val count: Int?)

    fun open(): Unit = load {
        val axes = withCol { CategoryIndex.fromTags(tags.all()) }
        if (axes.isEmpty()) {
            message(activity.getString(R.string.category_empty))
        } else {
            chooseOrder(axes, emptyList())
        }
    }

    private fun chooseOrder(all: List<CategoryAxis>, order: List<CategoryAxis>) {
        if (!visible()) return
        val remaining = all.filterNot { it in order }
        if (remaining.isEmpty()) {
            showPage(all, order, emptyList())
            return
        }
        val labels = remaining.map { it.label } +
            if (order.isNotEmpty()) listOf(activity.getString(R.string.category_show_groups)) else emptyList()
        AlertDialog.Builder(activity)
            .setTitle(activity.getString(R.string.category_choose_order))
            .setMessageIfNeededForOrder(order)
            .setItems(labels.toTypedArray()) { _, index ->
                if (index == remaining.size) showPage(all, order, emptyList())
                else chooseOrder(all, order + remaining[index])
            }
            .setNegativeButton(android.R.string.cancel, null)
            .apply {
                if (order.isNotEmpty()) setNeutralButton(R.string.category_back) { _, _ -> chooseOrder(all, order.dropLast(1)) }
            }
            .show()
    }

    // List dialogs cannot display both a message and items reliably; display selected order in the title.
    private fun AlertDialog.Builder.setMessageIfNeededForOrder(order: List<CategoryAxis>): AlertDialog.Builder =
        if (order.isEmpty()) this
        else setTitle(activity.getString(R.string.category_order_so_far, order.joinToString(" → ") { it.label }))

    private fun showPage(all: List<CategoryAxis>, order: List<CategoryAxis>, path: List<CategoryValue>): Unit = load {
        val axis = order.getOrNull(path.size)
        val page = withCol {
            fun query(values: List<CategoryValue>): String = buildSearchString(
                CategoryIndex.selectedTags(values).map { value -> searchNode { tag = value } },
            )
            val current = if (path.isEmpty()) null else query(path)
            val groups = axis?.values.orEmpty().mapNotNull { value ->
                val count = findCards(query(path + value)).size
                if (count == 0) null else Group(value, count)
            }
            Page(groups, current, current?.let { findCards(it).size })
        }
        if (!visible()) return@load
        val rows = mutableListOf<String>()
        val actions = mutableListOf<() -> Unit>()
        fun row(label: String, action: () -> Unit) {
            rows.add(label)
            actions.add(action)
        }
        page.query?.let { query ->
            row(activity.getString(R.string.category_view_cards, page.count ?: 0)) {
                with(activity) { navigate(BrowserDestination.Search(query = query, allDecks = true)) }
            }
            if ((page.count ?: 0) > 0) {
                row(activity.getString(R.string.category_study)) { openStudy(query) }
            }
        }
        for (group in page.groups) {
            row(activity.getString(R.string.category_group_count, group.value.label, group.count)) {
                showPage(all, order, path + group.value)
            }
        }
        if (rows.isEmpty()) row(activity.getString(R.string.category_no_groups)) { chooseOrder(all, emptyList()) }
        val title = if (path.isEmpty()) order.joinToString(" → ") { it.label }
            else path.joinToString(" / ") { it.label }
        AlertDialog.Builder(activity)
            .setTitle(title)
            .setItems(rows.toTypedArray()) { _, index -> actions[index]() }
            .setNegativeButton(R.string.category_back) { _, _ ->
                if (path.isEmpty()) chooseOrder(all, emptyList()) else showPage(all, order, path.dropLast(1))
            }
            .setNeutralButton(R.string.category_change_order) { _, _ -> chooseOrder(all, emptyList()) }
            .show()
    }

    private fun openStudy(query: String) {
        AlertDialog.Builder(activity)
            .setTitle(R.string.category_study)
            .setMessage(R.string.category_study_warning)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                // No changes here: the user still confirms the native builder and its settings.
                activity.startActivity(FilteredDeckOptionsFragment.getIntent(activity, search = "$query (is:due OR is:new)"))
            }
            .show()
    }

    private fun visible() = !activity.isFinishing && !activity.isDestroyed &&
        activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    private fun message(text: String) {
        if (visible()) AlertDialog.Builder(activity).setMessage(text).setPositiveButton(android.R.string.ok, null).show()
    }

    private fun load(block: suspend () -> Unit) {
        activity.lifecycleScope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                message(activity.getString(R.string.category_error, error.localizedMessage.orEmpty()))
            }
        }
    }
}
