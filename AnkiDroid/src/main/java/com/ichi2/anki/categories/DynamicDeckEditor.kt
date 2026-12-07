// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.ichi2.anki.CollectionManager.withCol
import com.ichi2.anki.DeckPicker
import com.ichi2.anki.R
import com.ichi2.anki.launchCatchingTask
import kotlinx.coroutines.Job

/** Editing a deck changes its search definition only. Cancel never changes the saved deck. */
internal class DynamicDeckEditor(
    private val activity: DeckPicker,
    private val catalog: ClassificationCatalog,
    private val existingDecks: List<DynamicDeck>,
    private val existing: DynamicDeck?,
    private val save: (DynamicDeck) -> Boolean,
) {
    private val layers = existing?.layers.orEmpty().toMutableList()
    private val name =
        EditText(activity).apply {
            setSingleLine(true)
            setHint(R.string.dynamic_deck_name)
            setText(existing?.name.orEmpty())
        }
    private val list = ListView(activity)
    private val preview = TextView(activity)
    private var previewJob: Job? = null
    private var previewVersion = 0L
    private var dialog: AlertDialog? = null

    fun show() {
        val content =
            LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                val padding = (16 * resources.displayMetrics.density).toInt()
                setPadding(padding, padding, padding, 0)
                addView(name, LinearLayout.LayoutParams(-1, -2))
                addView(list, LinearLayout.LayoutParams(-1, padding * 13))
                addView(
                    Button(activity).apply {
                        setText(R.string.classification_add)
                        setOnClickListener { chooseAxis(layers.size) }
                    },
                    LinearLayout.LayoutParams(-1, -2),
                )
                addView(preview, LinearLayout.LayoutParams(-1, -2))
            }
        list.setOnItemClickListener { _, _, index, _ ->
            if (index in layers.indices) editLayer(index)
        }
        val editor =
            AlertDialog
                .Builder(activity)
                .setTitle(if (existing == null) R.string.dynamic_deck_add else R.string.dynamic_deck_edit)
                .setView(content)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.dynamic_deck_save, null)
                .create()
        dialog = editor
        editor.setOnDismissListener {
            previewVersion++
            previewJob?.cancel()
            dialog = null
        }
        editor.show()
        editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { submit() }
        render()
    }

    private fun submit() {
        val text = name.text.toString().trim()
        if (text.isBlank()) {
            name.error = activity.getString(R.string.dynamic_deck_name_required)
            return
        }
        if (existingDecks.any { it.id != existing?.id && it.name.equals(text, true) }) {
            name.error = activity.getString(R.string.dynamic_deck_duplicate)
            return
        }
        val deck = existing?.copy(name = text, layers = layers.toList()) ?: DynamicDecks.create(text, layers)
        if (layers.isEmpty()) {
            AlertDialog
                .Builder(activity)
                .setMessage(R.string.dynamic_deck_all_confirm)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok) { _, _ -> finish(deck) }
                .show()
        } else {
            finish(deck)
        }
    }

    private fun finish(deck: DynamicDeck) {
        if (save(deck)) {
            dialog?.dismiss()
        } else {
            AlertDialog
                .Builder(activity)
                .setMessage(R.string.dynamic_deck_save_failed)
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }
    }

    private fun chooseAxis(index: Int) {
        val axes = listOf(ClassificationCatalog.HSK) + catalog.axes.map { it.label }
        AlertDialog
            .Builder(activity)
            .setTitle(activity.getString(R.string.classification_layer, index + 1))
            .setItems((axes + activity.getString(R.string.dynamic_deck_custom_axis)).toTypedArray()) { _, position ->
                if (position == axes.size) customLayer(index) else chooseValue(index, axes[position])
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun customLayer(index: Int) {
        val axis =
            EditText(activity).apply {
                setSingleLine(true)
                setHint(R.string.dynamic_deck_custom_axis_hint)
            }
        val value =
            EditText(activity).apply {
                setSingleLine(true)
                setHint(R.string.dynamic_deck_custom_value_hint)
            }
        val input =
            LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                addView(axis)
                addView(value)
            }
        val custom =
            AlertDialog
                .Builder(activity)
                .setTitle(R.string.dynamic_deck_custom_axis)
                .setView(input)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, null)
                .create()
        custom.show()
        custom.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val axisName = CategoryTagInput.component(axis.text.toString())
            val valueName = CategoryTagInput.component(value.text.toString())
            if (axisName == null || valueName == null) {
                value.error = activity.getString(R.string.category_invalid_tag)
            } else {
                val tag = "$axisName::$valueName"
                if (axisName.equals(ClassificationCatalog.HSK, true) || ClassificationCatalog.hskLevel(tag) != null) {
                    axis.error = activity.getString(R.string.classification_hsk_comparison)
                } else {
                    setLayer(index, ClassificationLayer(axisName, tag))
                    custom.dismiss()
                }
            }
        }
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
        if (index == layers.size) layers.add(layer) else layers[index] = layer
        render()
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
        option(R.string.classification_remove) {
            layers.removeAt(index)
            render()
        }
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
        layers.add(to, layers.removeAt(from))
        render()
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
        val version = ++previewVersion
        previewJob?.cancel()
        preview.setText(R.string.category_loading)
        val selected = layers.toList()
        previewJob =
            activity.launchCatchingTask {
                val total =
                    withCol {
                        val query = classificationQuery(catalog, selected)
                        if (query == null) 0 else findCards(query).size
                    }
                if (version == previewVersion && dialog?.isShowing == true) {
                    preview.text = activity.getString(R.string.dynamic_deck_preview, total)
                }
            }
    }
}
