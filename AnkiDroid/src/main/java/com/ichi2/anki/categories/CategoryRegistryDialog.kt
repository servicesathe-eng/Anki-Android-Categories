// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import androidx.appcompat.app.AlertDialog
import com.ichi2.anki.CollectionManager.withCol
import com.ichi2.anki.DeckPicker
import com.ichi2.anki.R
import com.ichi2.anki.launchCatchingTask

/** Manage reusable suggestions independently of whether a note uses them yet. */
internal class CategoryRegistryDialog(
    private val activity: DeckPicker,
    private val onChanged: () -> Unit,
) {
    private val registry = CategoryRegistry(activity)

    fun show() {
        activity.launchCatchingTask {
            val registered = registry.registered()
            val suggestions = registry.suggestions()
            val catalog = withCol { ClassificationCatalog.fromTags(tags.all() + suggestions) }
            val axes = catalog.axes
            val labels =
                listOf(activity.getString(R.string.registry_add), "HSK (1–9)") + axes.map { it.label }
            AlertDialog
                .Builder(activity)
                .setTitle(R.string.registry_title)
                .setItems(labels.toTypedArray()) { _, index ->
                    when (index) {
                        0 -> showCategoryInput(activity) { tag ->
                            registry.add(tag)
                            onChanged()
                            show()
                        }
                        1 -> AlertDialog
                            .Builder(activity)
                            .setTitle(R.string.classification_hsk_level)
                            .setItems((1..9).map { "HSK $it" }.toTypedArray(), null)
                            .setPositiveButton(R.string.category_back) { _, _ -> show() }
                            .show()
                        else -> showAxis(axes[index - 2], registered)
                    }
                }.setNegativeButton(android.R.string.cancel, null)
                .show()
        }
    }

    private fun showAxis(
        axis: CategoryAxis,
        registered: List<String>,
    ) {
        AlertDialog
            .Builder(activity)
            .setTitle(axis.label)
            .setItems(axis.values.map { it.label }.toTypedArray()) { _, index ->
                val tag = axis.values[index].tag
                if (registered.any { it.equals(tag, true) }) {
                    AlertDialog
                        .Builder(activity)
                        .setMessage(activity.getString(R.string.registry_remove_confirm, tag))
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(android.R.string.ok) { _, _ ->
                            registry.remove(tag)
                            onChanged()
                            show()
                        }.show()
                } else {
                    AlertDialog
                        .Builder(activity)
                        .setMessage(R.string.registry_existing)
                        .setPositiveButton(R.string.category_back) { _, _ -> showAxis(axis, registered) }
                        .show()
                }
            }.setNegativeButton(R.string.category_back) { _, _ -> show() }
            .show()
    }
}
