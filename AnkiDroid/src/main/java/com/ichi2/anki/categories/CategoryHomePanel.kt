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
import com.ichi2.anki.observability.undoableOp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.Locale

/** Main study screen: successive independent criteria, not virtual deck trees. */
internal class CategoryHomePanel(
    private val activity: DeckPicker,
) {
    private data class Row(
        val query: String,
        val counts: CategoryCounts,
    )

    private val prefs = AnkiDroidApp.wrapForActiveProfile(activity).sharedPrefs()
    private val original = activity.deckPickerBinding.pullToSyncWrapper
    private val parent = original.parent as LinearLayout
    private val panel =
        LinearLayout(activity).apply {
            id = R.id.classification_panel
            orientation = LinearLayout.VERTICAL
        }
    private val heading =
        TextView(activity).apply {
            setText(R.string.classification_heading)
            setTextAppearance(android.R.style.TextAppearance_Material_Title)
            setPadding(dp(16), dp(12), dp(16), dp(8))
        }
    private val status = TextView(activity).apply { setPadding(dp(16), dp(12), dp(16), dp(12)) }
    private val list = ListView(activity)
    private val add = Button(activity)
    private val presets = Button(activity)
    private val studyButton = Button(activity)
    private val browse = Button(activity)
    private val actionsButton = Button(activity)
    private var catalog = ClassificationCatalog(emptyList(), emptyMap())
    private var layers = emptyList<ClassificationLayer>()
    private var result: Row? = null
    private var job: Job? = null
    private var active = false
    private var initialized = false
    private var busy = false
    private var mutationInProgress = false
    private var loadGeneration = 0L
    private val favorites = ClassificationFavorites(activity, prefs, ::applyLayers)
    private val tagEditor = CategoryTagEditor(activity, ::load, ::mutateTags)

    init {
        panel.addView(heading, LinearLayout.LayoutParams(-1, -2))
        panel.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        val filterButtons = LinearLayout(activity)
        filterButtons.addView(add, LinearLayout.LayoutParams(0, -2, 1f))
        filterButtons.addView(presets, LinearLayout.LayoutParams(0, -2, 1f))
        panel.addView(filterButtons, LinearLayout.LayoutParams(-1, -2))
        panel.addView(status, LinearLayout.LayoutParams(-1, -2))
        val studyButtons = LinearLayout(activity)
        studyButtons.addView(browse, LinearLayout.LayoutParams(0, -2, 1f))
        studyButtons.addView(studyButton, LinearLayout.LayoutParams(0, -2, 1f))
        panel.addView(studyButtons, LinearLayout.LayoutParams(-1, -2))
        panel.addView(actionsButton, LinearLayout.LayoutParams(-1, -2))
        // Preserve the native floating add button and system navigation clearance.
        panel.setPadding(0, 0, 0, dp(112))
        add.setText(R.string.classification_add)
        presets.setText(R.string.category_presets)
        browse.setText(R.string.classification_browse)
        studyButton.setText(R.string.category_study)
        actionsButton.setText(R.string.classification_manage)
        add.setOnClickListener { if (!busy) chooseAxis(layers.size) }
        presets.setOnClickListener { if (!busy) favorites.open(layers) }
        list.setOnItemClickListener { _, _, index, _ ->
            if (!busy && index in layers.indices) editLayer(index)
        }
        studyButton.setOnClickListener { if (!busy) result?.let(::chooseStudy) }
        browse.setOnClickListener {
            if (!busy) {
                result?.let { row ->
                    with(activity) { navigate(BrowserDestination.Search(query = row.query, allDecks = true)) }
                }
            }
        }
        actionsButton.setOnClickListener { if (!busy) showManagement() }
        updateControls()
    }

    /** Default to classification, except when the user explicitly chooses maintenance mode. */
    fun collectionChanged() {
        if (!initialized) {
            initialized = true
            if (prefs.getBoolean(KEY_MODE, true)) setMode(true)
        } else if (active && !mutationInProgress) {
            refresh()
        }
    }

    fun toggleMode() {
        if (initialized) setMode(!active)
    }

    fun isActive(): Boolean = active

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
            result = null
            parent.removeView(panel)
            original.isVisible = true
        }
        activity.invalidateOptionsMenu()
    }

    private fun refresh() = load { reload() }

    private suspend fun reload() {
        val selected = ClassificationState.decode(prefs.getString(KEY_LAYERS, "[]") ?: "[]")
        val (fresh, row) =
            withCol {
                val newCatalog = ClassificationCatalog.fromTags(tags.all())
                val query = classificationQuery(newCatalog, selected)
                newCatalog to query?.let { Row(it, categoryCounts(it)) }
            }
        currentCoroutineContext().ensureActive()
        catalog = fresh
        layers = selected
        result = row
        render()
    }

    private fun availableAxes(index: Int): List<String> {
        val used = layers.filterIndexed { position, _ -> position != index }.map { it.axis.lowercase(Locale.ROOT) }
        return (listOf(ClassificationCatalog.HSK) + catalog.axes.map { it.label }).filterNot { it.lowercase(Locale.ROOT) in used }
    }

    private fun chooseAxis(index: Int) {
        val axes = availableAxes(index)
        if (axes.isEmpty()) return
        AlertDialog
            .Builder(activity)
            .setTitle(activity.getString(R.string.classification_layer, index + 1))
            .setItems(axes.toTypedArray()) { _, position -> chooseValue(index, axes[position]) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun chooseValue(
        index: Int,
        axis: String,
    ) {
        if (axis == ClassificationCatalog.HSK) {
            val modes = HskComparison.entries
            AlertDialog
                .Builder(activity)
                .setTitle(R.string.classification_hsk_comparison)
                .setItems(modes.map(::comparisonLabel).toTypedArray()) { _, position ->
                    val mode = modes[position]
                    AlertDialog
                        .Builder(activity)
                        .setTitle(R.string.classification_hsk_level)
                        .setItems((1..9).map { "HSK $it" }.toTypedArray()) { _, level ->
                            setLayer(index, ClassificationLayer(axis, (level + 1).toString(), mode))
                        }.setNegativeButton(android.R.string.cancel, null)
                        .show()
                }.setNegativeButton(android.R.string.cancel, null)
                .show()
        } else {
            val values = catalog.axes.firstOrNull { it.label == axis }?.values.orEmpty()
            if (values.isEmpty()) return
            AlertDialog
                .Builder(activity)
                .setTitle(axis)
                .setItems(values.map { it.label }.toTypedArray()) { _, position ->
                    setLayer(index, ClassificationLayer(axis, values[position].tag))
                }.setNegativeButton(android.R.string.cancel, null)
                .show()
        }
    }

    private fun comparisonLabel(mode: HskComparison): String =
        activity.getString(
            when (mode) {
                HskComparison.EXACT -> R.string.classification_exact
                HskComparison.AT_LEAST -> R.string.classification_minimum
                HskComparison.AT_MOST -> R.string.classification_maximum
            },
        )

    private fun setLayer(
        index: Int,
        layer: ClassificationLayer,
    ) {
        val updated = layers.toMutableList()
        if (index == updated.size) updated.add(layer) else updated[index] = layer
        applyLayers(updated)
    }

    private fun editLayer(index: Int) {
        val labels = mutableListOf<String>()
        val actions = mutableListOf<() -> Unit>()
        fun option(
            resource: Int,
            action: () -> Unit,
        ) {
            labels.add(activity.getString(resource))
            actions.add(action)
        }

        option(R.string.classification_change) { chooseAxis(index) }
        if (index > 0) option(R.string.classification_up) { move(index, index - 1) }
        if (index < layers.lastIndex) option(R.string.classification_down) { move(index, index + 1) }
        option(R.string.classification_remove) { applyLayers(layers.filterIndexed { position, _ -> position != index }) }
        AlertDialog
            .Builder(activity)
            .setTitle(activity.getString(R.string.classification_layer, index + 1))
            .setItems(labels.toTypedArray()) { _, position -> actions[position]() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun move(
        from: Int,
        to: Int,
    ) {
        val updated = layers.toMutableList()
        updated.add(to, updated.removeAt(from))
        applyLayers(updated)
    }

    private fun applyLayers(selected: List<ClassificationLayer>) {
        prefs.edit { putString(KEY_LAYERS, ClassificationState.encode(selected)) }
        refresh()
    }

    private fun render() {
        val labels =
            layers.mapIndexed { index, layer ->
                val value =
                    if (layer.axis == ClassificationCatalog.HSK) {
                        comparisonLabel(layer.comparison) + " HSK " + layer.value
                    } else {
                        layer.value.substringAfter("::")
                    }
                activity.getString(R.string.classification_layer_label, index + 1, layer.axis, value)
            }
        list.adapter = ArrayAdapter(activity, android.R.layout.simple_list_item_1, labels)
        val counts = result?.counts ?: CategoryCounts(0, 0, 0)
        status.text =
            activity.getString(R.string.classification_counts, counts.total, counts.new, counts.due) +
                if (layers.isEmpty()) "\n" + activity.getString(R.string.classification_unfiltered) else ""
        updateControls()
    }

    private fun updateControls() {
        val counts = result?.counts
        add.isEnabled = !busy && availableAxes(layers.size).isNotEmpty()
        presets.isEnabled = !busy
        browse.isEnabled = !busy && (counts?.total ?: 0) > 0
        studyButton.isEnabled = !busy && ((counts?.new ?: 0) > 0 || (counts?.due ?: 0) > 0)
        actionsButton.isEnabled = !busy && layers.isNotEmpty() && (counts?.total ?: 0) > 0
    }

    private fun showManagement() {
        val row = result ?: return
        val source = layers.lastOrNull()?.takeUnless { it.axis == ClassificationCatalog.HSK }?.value
        val editable = source != null && "::" in source && CategoryTagInput.isLiteral(source)
        val options =
            buildList {
                add(activity.getString(R.string.category_assign))
                if (editable) {
                    add(activity.getString(R.string.category_rename))
                    add(activity.getString(R.string.category_remove))
                }
            }
        AlertDialog
            .Builder(activity)
            .setTitle(R.string.classification_manage)
            .setItems(options.toTypedArray()) { _, index ->
                when (index) {
                    0 -> tagEditor.assign(row.query)
                    1 -> source?.let(tagEditor::rename)
                    2 -> source?.let(tagEditor::remove)
                }
            }.setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun mutateTags(operation: suspend () -> Int) {
        if (busy || !active) return
        mutationInProgress = true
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
            }
        }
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
        updateControls()
        status.setText(R.string.category_loading)
        job =
            activity.lifecycleScope.launch {
                try {
                    block()
                    if (generation == loadGeneration) render()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    if (generation == loadGeneration) {
                        result = null
                        render()
                        status.text = activity.getString(R.string.category_error, error.localizedMessage.orEmpty())
                    }
                } finally {
                    if (generation == loadGeneration) {
                        busy = false
                        updateControls()
                    }
                }
            }
    }

    private fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density + 0.5f).toInt()

    private companion object {
        const val KEY_MODE = "classification_home_mode_v1"
        const val KEY_LAYERS = "classification_layers_v1"
    }
}
