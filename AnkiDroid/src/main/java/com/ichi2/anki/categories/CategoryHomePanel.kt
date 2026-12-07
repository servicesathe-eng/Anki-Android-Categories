// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.edit
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import anki.search.searchNode
import com.ichi2.anki.AnkiDroidApp
import com.ichi2.anki.CollectionManager.withCol
import com.ichi2.anki.DeckPicker
import com.ichi2.anki.R
import com.ichi2.anki.common.destinations.BrowserDestination
import com.ichi2.anki.common.destinations.navigate
import com.ichi2.anki.common.preferences.sharedPrefs
import com.ichi2.anki.filtered.FilteredDeckOptionsFragment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONException
import java.util.Locale

/** Alternative home list. All grouping is read-only and loaded one level at a time. */
internal class CategoryHomePanel(
    private val activity: DeckPicker,
) {
    private data class Row(
        val path: List<CategoryValue>,
        val query: String,
        val count: Int,
        val newCount: Int,
        val dueCount: Int,
    )

    private val prefs = AnkiDroidApp.wrapForActiveProfile(activity).sharedPrefs()
    private val original = activity.deckPickerBinding.pullToSyncWrapper
    private val parent = original.parent as LinearLayout
    private val header = LinearLayout(activity)
    private val mode = Button(activity)
    private val sort = Button(activity)
    private val panel = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    private val status = TextView(activity).apply { setPadding(dp(16), dp(12), dp(16), dp(12)) }
    private val list =
        ListView(activity).apply {
            clipToPadding = false
            setPadding(0, 0, 0, dp(112))
        }
    private var rows = mutableListOf<Row>()
    private val expanded = mutableSetOf<List<CategoryValue>>()
    private var axes = emptyList<CategoryAxis>()
    private var order = emptyList<CategoryAxis>()
    private var job: Job? = null
    private var active = false
    private var initialized = false
    private var busy = false
    private var loadGeneration = 0L

    init {
        // Do not insert any new views into the native layout while in classic mode.
        header.addView(mode, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(sort, LinearLayout.LayoutParams(0, -2, 1f))
        panel.addView(header, LinearLayout.LayoutParams(-1, -2))
        panel.addView(status, LinearLayout.LayoutParams(-1, -2))
        panel.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        mode.setText(R.string.category_normal_decks)
        sort.setText(R.string.category_sort)
        mode.setOnClickListener { setMode(false) }
        sort.setOnClickListener { if (!busy) chooseOrder(emptyList()) }
        list.setOnItemClickListener { _, _, index, _ ->
            if (!busy) {
                rows.getOrNull(index)?.let { row ->
                    if (row.path.size < order.size) toggle(row) else actions(row)
                }
            }
        }
        list.setOnItemLongClickListener { _, _, index, _ ->
            if (!busy) rows.getOrNull(index)?.let(::actions)
            true
        }
    }

    /** Called after the native collection is loaded. */
    fun collectionChanged() {
        if (!initialized) {
            initialized = true
            if (prefs.getBoolean(KEY_MODE, false)) setMode(true)
        } else if (active) {
            refresh()
        }
    }

    fun open() {
        if (initialized) setMode(true)
    }

    private fun setMode(enabled: Boolean) {
        if (active == enabled) return
        active = enabled
        prefs.edit { putBoolean(KEY_MODE, enabled) }
        if (enabled) {
            original.isVisible = false
            parent.addView(panel, LinearLayout.LayoutParams(-1, -1))
            refresh()
        } else {
            loadGeneration++
            job?.cancel()
            busy = false
            sort.isEnabled = true
            parent.removeView(panel)
            original.isVisible = true
        }
    }

    private fun refresh() =
        load {
            val fresh = withCol { CategoryIndex.fromTags(tags.all()) }
            val saved = readOrder()
            val resolved = saved.mapNotNull { name -> fresh.firstOrNull { it.label.equals(name, true) } }.distinct()
            val chosen = resolved.ifEmpty { fresh.take(1) }
            val root = if (chosen.isEmpty()) emptyList() else loadRows(chosen, emptyList())
            currentCoroutineContext().ensureActive()
            axes = fresh
            order = chosen
            expanded.clear()
            rows = root.toMutableList()
            render()
        }

    private suspend fun loadRows(
        selected: List<CategoryAxis>,
        path: List<CategoryValue>,
    ): List<Row> =
        withCol {
            val axis = selected.getOrNull(path.size) ?: return@withCol emptyList()
            axis.values.mapNotNull { value ->
                val next = path + value
                val query = buildSearchString(CategoryIndex.selectedTags(next).map { tag -> searchNode { this.tag = tag } })
                val count = findCards(query).size
                if (count == 0) {
                    null
                } else {
                    val eligible = "$query -is:suspended -is:buried -deck:filtered"
                    Row(
                        next,
                        query,
                        count,
                        findCards("$eligible is:new").size,
                        findCards("$eligible is:due").size,
                    )
                }
            }
        }

    private fun toggle(row: Row) {
        if (row.path in expanded) {
            rows.removeAll { it.path.size > row.path.size && it.path.take(row.path.size) == row.path }
            expanded.removeAll { it.size >= row.path.size && it.take(row.path.size) == row.path }
            render()
        } else {
            load {
                val children = loadRows(order, row.path)
                currentCoroutineContext().ensureActive()
                val position = rows.indexOf(row)
                if (position < 0) return@load
                if (children.isEmpty()) {
                    render()
                    actions(row)
                } else {
                    expanded.add(row.path)
                    rows.addAll(position + 1, children)
                    render()
                }
            }
        }
    }

    private fun render() {
        status.text =
            when {
                axes.isEmpty() -> activity.getString(R.string.category_empty)
                rows.isEmpty() -> activity.getString(R.string.category_no_groups)
                else -> activity.getString(R.string.category_home_order, order.joinToString(" → ") { it.label })
            }
        val labels =
            rows.map { row ->
                val marker =
                    when {
                        row.path in expanded -> "▼ "
                        row.path.size < order.size -> "▶ "
                        else -> "• "
                    }
                "    ".repeat(row.path.size - 1) + marker +
                    activity.getString(
                        R.string.category_group_details,
                        row.path.last().label,
                        row.count,
                        row.newCount,
                        row.dueCount,
                    )
            }
        val oldPosition = list.firstVisiblePosition
        val top = list.getChildAt(0)?.top ?: 0
        list.adapter = ArrayAdapter(activity, android.R.layout.simple_list_item_1, labels)
        if (labels.isNotEmpty()) list.setSelectionFromTop(oldPosition.coerceIn(0, labels.lastIndex), top)
    }

    private fun chooseOrder(selected: List<CategoryAxis>) {
        val remaining = axes.filterNot { it in selected }
        if (remaining.isEmpty() && selected.isNotEmpty()) {
            applyOrder(selected)
            return
        }
        val labels =
            remaining.map { it.label } +
                if (selected.isNotEmpty()) listOf(activity.getString(R.string.category_show_groups)) else emptyList()
        if (labels.isEmpty()) return
        val title =
            if (selected.isEmpty()) {
                activity.getString(R.string.category_choose_order)
            } else {
                activity.getString(R.string.category_order_so_far, selected.joinToString(" → ") { it.label })
            }
        AlertDialog
            .Builder(activity)
            .setTitle(title)
            .setItems(labels.toTypedArray()) { _, index ->
                if (index == remaining.size) applyOrder(selected) else chooseOrder(selected + remaining[index])
            }.setNegativeButton(android.R.string.cancel, null)
            .apply {
                if (selected.isNotEmpty()) {
                    setNeutralButton(R.string.category_back) { _, _ -> chooseOrder(selected.dropLast(1)) }
                }
            }.show()
    }

    private fun applyOrder(selected: List<CategoryAxis>) {
        prefs.edit { putString(KEY_ORDER, JSONArray(selected.map { it.label }).toString()) }
        refresh()
    }

    private fun readOrder(): List<String> =
        try {
            val value = JSONArray(prefs.getString(KEY_ORDER, "[]") ?: "[]")
            (0 until value.length()).map { value.getString(it) }.distinctBy { it.lowercase(Locale.ROOT) }
        } catch (_: JSONException) {
            emptyList()
        }

    private fun actions(row: Row) {
        val options =
            arrayOf(
                activity.getString(R.string.category_view_cards, row.count),
                activity.getString(R.string.category_study),
            )
        AlertDialog
            .Builder(activity)
            .setTitle(row.path.joinToString(" / ") { it.label })
            .setItems(options) { _, index ->
                if (index == 0) {
                    with(activity) { navigate(BrowserDestination.Search(query = row.query, allDecks = true)) }
                } else {
                    confirmStudy(row)
                }
            }.setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun confirmStudy(row: Row) {
        AlertDialog
            .Builder(activity)
            .setTitle(R.string.category_study)
            .setMessage(R.string.category_study_warning)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val intent =
                    FilteredDeckOptionsFragment.getIntent(
                        activity,
                        search = "${row.query} (is:due OR is:new)",
                    )
                activity.startActivity(intent)
            }.show()
    }

    private fun load(block: suspend () -> Unit) {
        val generation = ++loadGeneration
        job?.cancel()
        busy = true
        sort.isEnabled = false
        status.setText(R.string.category_loading)
        job =
            activity.lifecycleScope.launch {
                try {
                    block()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    if (generation == loadGeneration) {
                        rows.clear()
                        expanded.clear()
                        render()
                        status.text = activity.getString(R.string.category_error, error.localizedMessage.orEmpty())
                    }
                } finally {
                    if (generation == loadGeneration) {
                        busy = false
                        sort.isEnabled = true
                    }
                }
            }
    }

    private fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density + 0.5f).toInt()

    private companion object {
        const val KEY_MODE = "categories_home_mode_v1"
        const val KEY_ORDER = "categories_axis_order_v1"
    }
}
