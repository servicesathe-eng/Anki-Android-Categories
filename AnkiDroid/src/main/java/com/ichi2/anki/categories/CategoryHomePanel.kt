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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import anki.collection.OpChangesWithId
import com.ichi2.anki.AnkiDroidApp
import com.ichi2.anki.CollectionManager.withCol
import com.ichi2.anki.DeckPicker
import com.ichi2.anki.R
import com.ichi2.anki.common.destinations.BrowserDestination
import com.ichi2.anki.common.destinations.navigate
import com.ichi2.anki.common.preferences.sharedPrefs
import com.ichi2.anki.filtered.FilteredDeckOptionsFragment
import com.ichi2.anki.libanki.DeckNameId
import com.ichi2.anki.observability.undoableOp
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
        val counts: CategoryCounts,
    )

    private val prefs = AnkiDroidApp.wrapForActiveProfile(activity).sharedPrefs()
    private val original = activity.deckPickerBinding.pullToSyncWrapper
    private val parent = original.parent as LinearLayout
    private val header = LinearLayout(activity)
    private val mode = Button(activity)
    private val sort = Button(activity)
    private val presets = Button(activity)
    private val scope = Button(activity)
    private val secondaryHeader = LinearLayout(activity)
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
    private var mutationInProgress = false
    private var availableDecks = emptyList<DeckNameId>()
    private var scopeName: String? = null
    private val presetMenu = CategoryPresetMenu(activity, prefs, ::applyOrder)
    private val tagEditor = CategoryTagEditor(activity, ::load, ::mutateTags)

    init {
        // Do not insert any new views into the native layout while in classic mode.
        header.addView(mode, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(sort, LinearLayout.LayoutParams(0, -2, 1f))
        secondaryHeader.addView(presets, LinearLayout.LayoutParams(0, -2, 1f))
        secondaryHeader.addView(scope, LinearLayout.LayoutParams(0, -2, 1f))
        panel.addView(header, LinearLayout.LayoutParams(-1, -2))
        panel.addView(secondaryHeader, LinearLayout.LayoutParams(-1, -2))
        panel.addView(status, LinearLayout.LayoutParams(-1, -2))
        panel.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        mode.setText(R.string.category_normal_decks)
        sort.setText(R.string.category_sort)
        presets.setText(R.string.category_presets)
        scope.setText(R.string.category_scope)
        mode.setOnClickListener { setMode(false) }
        sort.setOnClickListener { if (!busy) chooseOrder(emptyList()) }
        presets.setOnClickListener { if (!busy) presetMenu.open(axes, order) }
        scope.setOnClickListener { if (!busy) chooseScope() }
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
        } else if (active && !mutationInProgress) {
            refresh()
        }
    }

    fun open() {
        if (initialized) setMode(true)
    }

    private fun setMode(enabled: Boolean) {
        if (active == enabled || mutationInProgress) return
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

    private fun refresh() = load { reload() }

    private suspend fun reload() {
        val (fresh, decks) =
            withCol {
                CategoryIndex.fromTags(tags.all()) to this.decks.allNamesAndIds(includeFiltered = false)
            }
        val saved = readOrder()
        val resolved = saved.mapNotNull { name -> fresh.firstOrNull { it.label.equals(name, true) } }.distinct()
        val chosen = resolved.ifEmpty { fresh.take(1) }
        val selectedId = prefs.getLong(KEY_SCOPE, 0)
        val selectedDeck = decks.firstOrNull { it.id == selectedId }
        // Do not silently widen a previously scoped bulk operation if its original deck was deleted.
        val root =
            if (chosen.isEmpty() || (selectedId != 0L && selectedDeck == null)) {
                emptyList()
            } else {
                loadRows(chosen, emptyList(), selectedDeck?.name)
            }
        currentCoroutineContext().ensureActive()
        availableDecks = decks
        scopeName = selectedDeck?.name
        axes = fresh
        order = chosen
        expanded.clear()
        rows = root.toMutableList()
        render()
        if (selectedId != 0L && selectedDeck == null) {
            status.setText(R.string.category_scope_missing)
        }
    }

    private fun chooseScope() {
        val choices = availableDecks
        val labels = listOf(activity.getString(R.string.category_scope_all)) + choices.map { it.name }
        AlertDialog
            .Builder(activity)
            .setTitle(R.string.category_scope)
            .setItems(labels.toTypedArray()) { _, index ->
                val id = if (index == 0) 0L else choices[index - 1].id
                prefs.edit { putLong(KEY_SCOPE, id) }
                refresh()
            }.setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun mutateTags(operation: suspend () -> Int) {
        if (busy || !active) return
        mutationInProgress = true
        mode.isEnabled = false
        load {
            try {
                val count = operation()
                reload()
                AlertDialog
                    .Builder(activity)
                    .setMessage(activity.getString(R.string.category_changed, count))
                    .setPositiveButton(android.R.string.ok, null)
                    .show()
            } finally {
                mutationInProgress = false
                mode.isEnabled = true
            }
        }
    }

    private suspend fun loadRows(
        selected: List<CategoryAxis>,
        path: List<CategoryValue>,
        deckName: String? = scopeName,
    ): List<Row> =
        withCol {
            val axis = selected.getOrNull(path.size) ?: return@withCol emptyList()
            axis.values.mapNotNull { value ->
                val next = path + value
                val query = categoryQuery(next, deckName)
                val counts = categoryCounts(query)
                if (counts.total == 0) null else Row(next, query, counts)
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
        scope.text = scopeName ?: activity.getString(R.string.category_scope_all)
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
                        row.counts.total,
                        row.counts.new,
                        row.counts.due,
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
        val source = row.path.last().tag
        val editable = "::" in source && CategoryTagInput.isLiteral(source)
        val options =
            buildList {
                add(activity.getString(R.string.category_view_cards, row.counts.total))
                add(activity.getString(R.string.category_study))
                add(activity.getString(R.string.category_assign))
                if (editable) {
                    add(activity.getString(R.string.category_rename))
                    add(activity.getString(R.string.category_remove))
                }
            }
        AlertDialog
            .Builder(activity)
            .setTitle(row.path.joinToString(" / ") { it.label })
            .setItems(options.toTypedArray()) { _, index ->
                when (index) {
                    0 -> with(activity) { navigate(BrowserDestination.Search(query = row.query, allDecks = true)) }
                    1 -> chooseStudy(row)
                    2 -> tagEditor.assign(row.query)
                    3 -> tagEditor.rename(source)
                    4 -> tagEditor.remove(source)
                }
            }.setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun chooseStudy(row: Row) {
        val choices =
            arrayOf(
                activity.getString(R.string.category_study_both),
                activity.getString(R.string.category_study_due, row.counts.due),
                activity.getString(R.string.category_study_new, row.counts.new),
            )
        AlertDialog
            .Builder(activity)
            .setTitle(R.string.category_study)
            .setItems(choices) { _, index ->
                val filter =
                    when (index) {
                        1 -> "is:due"
                        2 -> "is:new"
                        else -> "(is:due OR is:new)"
                    }
                chooseStudyLimit(row, filter)
            }.setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun chooseStudyLimit(
        row: Row,
        filter: String,
    ) {
        val limits = listOf(20, 50, 100)
        val options =
            limits.map { activity.getString(R.string.category_quick_limit, it) } +
                activity.getString(R.string.category_advanced_study)
        AlertDialog
            .Builder(activity)
            .setTitle(R.string.category_study)
            .setItems(options.toTypedArray()) { _, index ->
                if (index == limits.size) {
                    confirmStudy(row, filter)
                } else {
                    val limit = limits[index]
                    AlertDialog
                        .Builder(activity)
                        .setMessage(activity.getString(R.string.category_quick_confirm, limit))
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(android.R.string.ok) { _, _ ->
                            startQuickStudy(row, filter, limit)
                        }.show()
                }
            }.setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun startQuickStudy(
        row: Row,
        filter: String,
        limit: Int,
    ) {
        if (busy || !active) return
        mutationInProgress = true
        mode.isEnabled = false
        load {
            try {
                val result =
                    undoableOp<OpChangesWithId> {
                        createCategorySession("${row.query} $filter", limit)
                    }
                currentCoroutineContext().ensureActive()
                if (activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                    activity.openCategorySession(result.id)
                }
                // The native deck remains accessible if the activity was paused or recreated.
                reload()
            } finally {
                mutationInProgress = false
                mode.isEnabled = true
            }
        }
    }

    private fun confirmStudy(
        row: Row,
        filter: String,
    ) {
        AlertDialog
            .Builder(activity)
            .setTitle(R.string.category_study)
            .setMessage(R.string.category_study_warning)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val intent =
                    FilteredDeckOptionsFragment.getIntent(
                        activity,
                        search = "${row.query} $filter -is:suspended -is:buried -deck:filtered",
                    )
                activity.startActivity(intent)
            }.show()
    }

    private fun load(block: suspend () -> Unit) {
        val generation = ++loadGeneration
        job?.cancel()
        busy = true
        sort.isEnabled = false
        presets.isEnabled = false
        scope.isEnabled = false
        status.setText(R.string.category_loading)
        job =
            activity.lifecycleScope.launch {
                try {
                    block()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    if (generation == loadGeneration) {
                        // A failed operation must not leave a stale clickable group.
                        rows.clear()
                        expanded.clear()
                        render()
                        status.text = activity.getString(R.string.category_error, error.localizedMessage.orEmpty())
                    }
                } finally {
                    if (generation == loadGeneration) {
                        busy = false
                        sort.isEnabled = true
                        presets.isEnabled = true
                        scope.isEnabled = true
                    }
                }
            }
    }

    private fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density + 0.5f).toInt()

    private companion object {
        const val KEY_MODE = "categories_home_mode_v1"
        const val KEY_ORDER = "categories_axis_order_v1"
        const val KEY_SCOPE = "categories_deck_scope_v1"
    }
}
