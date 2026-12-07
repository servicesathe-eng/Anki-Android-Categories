// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import android.content.SharedPreferences
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import androidx.core.content.edit
import com.ichi2.anki.DeckPicker
import com.ichi2.anki.R
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** New favorites store the full ordered filter, not just the names of the axes. */
internal class ClassificationFavorites(
    private val activity: DeckPicker,
    private val prefs: SharedPreferences,
    private val apply: (List<ClassificationLayer>) -> Unit,
) {
    private data class Favorite(
        val name: String,
        val layers: List<ClassificationLayer>,
    )

    fun open(current: List<ClassificationLayer>) {
        val saved = read()
        val options =
            saved.map { it.name } +
                listOf(activity.getString(R.string.category_preset_save), activity.getString(R.string.category_preset_remove))
        AlertDialog
            .Builder(activity)
            .setTitle(R.string.category_presets)
            .setItems(options.toTypedArray()) { _, index ->
                when {
                    index < saved.size -> apply(saved[index].layers)
                    index == saved.size -> save(current)
                    else -> remove()
                }
            }.setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun save(current: List<ClassificationLayer>) {
        if (current.isEmpty()) return
        val input =
            EditText(activity).apply {
                setSingleLine(true)
                setHint(R.string.category_preset_name)
            }
        AlertDialog
            .Builder(activity)
            .setTitle(R.string.category_preset_save)
            .setView(input)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val name = input.text.toString().trim()
                val saved = read()
                val existing = saved.firstOrNull { it.name.equals(name, true) }
                if (name.isBlank() || name.length > 60 || (existing == null && saved.size >= 50)) {
                    AlertDialog
                        .Builder(activity)
                        .setMessage(R.string.category_preset_invalid)
                        .setPositiveButton(android.R.string.ok, null)
                        .show()
                } else {
                    val updated = saved.filterNot { it.name.equals(name, true) } + Favorite(name, current)
                    if (existing == null) {
                        write(updated)
                    } else {
                        confirm(activity.getString(R.string.category_preset_replace, name)) { write(updated) }
                    }
                }
            }.show()
    }

    private fun remove() {
        val saved = read()
        if (saved.isEmpty()) return
        AlertDialog
            .Builder(activity)
            .setTitle(R.string.category_preset_remove)
            .setItems(saved.map { it.name }.toTypedArray()) { _, index ->
                val name = saved[index].name
                confirm(activity.getString(R.string.category_preset_remove_confirm, name)) {
                    write(read().filterNot { it.name.equals(name, true) })
                }
            }.setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun confirm(
        message: String,
        action: () -> Unit,
    ) {
        AlertDialog
            .Builder(activity)
            .setMessage(message)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ -> action() }
            .show()
    }

    private fun read(): List<Favorite> =
        try {
            val array = JSONArray(prefs.getString(KEY, "[]") ?: "[]")
            (0 until minOf(array.length(), 50)).mapNotNull { index ->
                val item = array.getJSONObject(index)
                val layers = ClassificationState.decode(item.getString("layers"))
                if (layers.isEmpty()) null else Favorite(item.getString("name"), layers)
            }
        } catch (_: JSONException) {
            emptyList()
        }

    private fun write(saved: List<Favorite>) {
        val array =
            JSONArray(
                saved.map { favorite ->
                    JSONObject()
                        .put("name", favorite.name)
                        .put("layers", ClassificationState.encode(favorite.layers))
                },
            )
        prefs.edit { putString(KEY, array.toString()) }
    }

    private companion object {
        const val KEY = "classification_full_favorites_v1"
    }
}
