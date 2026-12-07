// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import android.content.Context
import android.widget.EditText
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import com.ichi2.anki.R

/** Shared literal category input used by the catalog and note editor. */
internal fun showCategoryInput(
    context: Context,
    onCancelled: () -> Unit = {},
    onAccepted: (String) -> Unit,
) {
    val axis =
        EditText(context).apply {
            setSingleLine(true)
            setHint(R.string.dynamic_deck_custom_axis_hint)
        }
    val value =
        EditText(context).apply {
            setSingleLine(true)
            setHint(R.string.dynamic_deck_custom_value_hint)
        }
    val layout =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val padding = (16 * resources.displayMetrics.density).toInt()
            setPadding(padding, 0, padding, 0)
            addView(axis)
            addView(value)
        }
    val dialog =
        AlertDialog
            .Builder(context)
            .setTitle(R.string.dynamic_deck_custom_axis)
            .setView(layout)
            .setNegativeButton(android.R.string.cancel) { _, _ -> onCancelled() }
            .setPositiveButton(android.R.string.ok, null)
            .create()
    dialog.setOnCancelListener { onCancelled() }
    dialog.show()
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
        val a = CategoryTagInput.component(axis.text.toString())
        val v = CategoryTagInput.component(value.text.toString())
        if (a == null || v == null) {
            value.error = context.getString(R.string.category_invalid_tag)
        } else {
            val tag = "$a::$v"
            if (a.equals(ClassificationCatalog.HSK, true) || ClassificationCatalog.hskLevel(tag) != null) {
                axis.error = context.getString(R.string.classification_hsk_comparison)
            } else {
                onAccepted(tag)
                dialog.dismiss()
            }
        }
    }
}

/** Selection uses draft tags supplied by the existing note editor. No database write here. */
internal class NoteCharacteristicsDialog(
    private val context: Context,
    private val catalog: ClassificationCatalog,
    initial: List<String>,
    private val onSave: (List<String>) -> Unit,
) {
    private var draft = initial.toList()

    fun show() {
        val levels = draft.mapNotNull { ClassificationCatalog.hskLevel(it) }.distinct().sorted()
        val hsk = levels.joinToString { "HSK $it" }.ifEmpty { "—" }
        val choices =
            listOf(
                context.getString(R.string.characteristics_hsk, hsk),
                context.getString(R.string.characteristics_add),
                context.getString(R.string.characteristics_remove),
            )
        AlertDialog
            .Builder(context)
            .setTitle(R.string.characteristics_title)
            .setItems(choices.toTypedArray()) { _, index ->
                when (index) {
                    0 -> chooseHsk()
                    1 -> chooseAxis()
                    2 -> remove()
                }
            }.setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.characteristics_apply) { _, _ -> onSave(draft) }
            .show()
    }

    private fun chooseHsk() {
        val labels = listOf(context.getString(R.string.characteristics_no_level)) + (1..9).map { "HSK $it" }
        AlertDialog
            .Builder(context)
            .setTitle(R.string.classification_hsk_level)
            .setItems(labels.toTypedArray()) { _, index ->
                draft = NoteCharacteristics.setHsk(draft, index.takeIf { it > 0 })
                show()
            }.setNegativeButton(R.string.category_back) { _, _ -> show() }
            .show()
    }

    private fun chooseAxis() {
        val axes = catalog.axes
        val labels = axes.map { it.label } + context.getString(R.string.dynamic_deck_custom_axis)
        AlertDialog
            .Builder(context)
            .setTitle(R.string.characteristics_add)
            .setItems(labels.toTypedArray()) { _, index ->
                if (index == axes.size) {
                    showCategoryInput(context, onCancelled = ::show) { tag ->
                        draft = NoteCharacteristics.add(draft, tag)
                        show()
                    }
                } else {
                    chooseValue(axes[index])
                }
            }.setNegativeButton(R.string.category_back) { _, _ -> show() }
            .show()
    }

    private fun chooseValue(axis: CategoryAxis) {
        AlertDialog
            .Builder(context)
            .setTitle(axis.label)
            .setItems(axis.values.map { it.label }.toTypedArray()) { _, index ->
                draft = NoteCharacteristics.add(draft, axis.values[index].tag)
                show()
            }.setNegativeButton(R.string.category_back) { _, _ -> show() }
            .show()
    }

    private fun remove() {
        val tags = draft.filter { ClassificationCatalog.hskLevel(it) == null }
        if (tags.isEmpty()) {
            show()
            return
        }
        AlertDialog
            .Builder(context)
            .setTitle(R.string.characteristics_remove)
            .setItems(tags.toTypedArray()) { _, index ->
                draft = NoteCharacteristics.remove(draft, tags[index])
                show()
            }.setNegativeButton(R.string.category_back) { _, _ -> show() }
            .show()
    }
}
