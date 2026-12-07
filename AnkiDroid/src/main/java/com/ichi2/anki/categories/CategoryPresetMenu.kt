// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import android.content.SharedPreferences
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import androidx.core.content.edit
import com.ichi2.anki.DeckPicker
import com.ichi2.anki.R

/** Save, select and remove named views without touching card data. */
internal class CategoryPresetMenu(
    private val activity: DeckPicker,
    private val prefs: SharedPreferences,
    private val applyOrder: (List<CategoryAxis>) -> Unit,
) {
    fun open(
        axes: List<CategoryAxis>,
        current: List<CategoryAxis>,
    ) {
        val saved = read()
        val entries = listOf(activity.getString(R.string.category_preset_save), activity.getString(R.string.category_preset_remove))
        val labels = saved.map { it.name + " — " + it.axes.joinToString(" → ") } + entries
        AlertDialog
            .Builder(activity)
            .setTitle(R.string.category_presets)
            .setItems(labels.toTypedArray()) { _, index ->
                when {
                    index < saved.size -> {
                        val resolved = CategoryPresets.resolve(saved[index], axes)
                        if (resolved.isEmpty()) {
                            message(R.string.category_preset_missing)
                        } else {
                            applyOrder(resolved)
                        }
                    }
                    index == saved.size -> save(current)
                    else -> remove()
                }
            }.setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun save(current: List<CategoryAxis>) {
        if (current.isEmpty()) return
        val text =
            EditText(activity).apply {
                setSingleLine(true)
                setHint(R.string.category_preset_name)
            }
        AlertDialog
            .Builder(activity)
            .setTitle(R.string.category_preset_save)
            .setView(text)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val name = text.text.toString().trim()
                if (name.isBlank() || name.length > 60) {
                    message(R.string.category_preset_invalid)
                } else {
                    val preset = CategoryPreset(name, current.map { it.label })
                    val saved = read()
                    if (saved.any { it.name.equals(name, ignoreCase = true) }) {
                        AlertDialog
                            .Builder(activity)
                            .setMessage(activity.getString(R.string.category_preset_replace, name))
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton(android.R.string.ok) { _, _ -> store(preset) }
                            .show()
                    } else {
                        store(preset)
                    }
                }
            }.show()
    }

    private fun store(preset: CategoryPreset) {
        try {
            write(CategoryPresets.save(read(), preset))
        } catch (_: IllegalArgumentException) {
            message(R.string.category_preset_invalid)
        }
    }

    private fun remove() {
        val saved = read()
        if (saved.isEmpty()) return
        AlertDialog
            .Builder(activity)
            .setTitle(R.string.category_preset_remove)
            .setItems(saved.map { it.name }.toTypedArray()) { _, index ->
                val name = saved[index].name
                AlertDialog
                    .Builder(activity)
                    .setMessage(activity.getString(R.string.category_preset_remove_confirm, name))
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        write(read().filterNot { it.name.equals(name, ignoreCase = true) })
                    }.show()
            }.setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun message(resource: Int) {
        AlertDialog
            .Builder(activity)
            .setMessage(resource)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun read(): List<CategoryPreset> = CategoryPresets.decode(prefs.getString(KEY, "[]") ?: "[]")

    private fun write(presets: List<CategoryPreset>) {
        prefs.edit { putString(KEY, CategoryPresets.encode(presets)) }
    }

    private companion object {
        const val KEY = "categories_named_layouts_v1"
    }
}
