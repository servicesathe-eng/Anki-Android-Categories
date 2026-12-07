// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import anki.collection.OpChangesWithCount
import com.ichi2.anki.CollectionManager.withCol
import com.ichi2.anki.DeckPicker
import com.ichi2.anki.R
import com.ichi2.anki.observability.undoableOp

/** All collection changes require explicit confirmation and use Anki's native undo path. */
internal class CategoryTagEditor(
    private val activity: DeckPicker,
    private val launch: (suspend () -> Unit) -> Unit,
    private val mutate: (suspend () -> Int) -> Unit,
) {
    fun assign(query: String) {
        launch {
            val ids = withCol { findNotes(query) }
            if (ids.isEmpty()) return@launch
            input(R.string.category_assign, R.string.category_tag_hint, "") { raw ->
                val tag = CategoryTagInput.path(raw)
                if (tag == null) {
                    invalid()
                } else {
                    confirm(activity.getString(R.string.category_assign_confirm, tag, ids.size)) {
                        mutate {
                            undoableOp<OpChangesWithCount> {
                                assignCategory(ids, tag)
                            }.count
                        }
                    }
                }
            }
        }
    }

    fun rename(source: String) {
        if (!editable(source)) return
        input(R.string.category_rename, R.string.category_leaf_hint, source.substringAfterLast("::")) { raw ->
            val leaf = CategoryTagInput.component(raw)
            if (leaf == null) {
                invalid()
            } else {
                val destination = source.substringBeforeLast("::") + "::$leaf"
                confirm(activity.getString(R.string.category_rename_confirm, source, destination)) {
                    mutate {
                        undoableOp<OpChangesWithCount> {
                            renameCategory(source, leaf)
                        }.count
                    }
                }
            }
        }
    }

    fun remove(source: String) {
        if (!editable(source)) return
        confirm(activity.getString(R.string.category_remove_confirm, source)) {
            mutate {
                undoableOp<OpChangesWithCount> {
                    removeCategory(source)
                }.count
            }
        }
    }

    private fun editable(source: String): Boolean {
        if ("::" in source && CategoryTagInput.isLiteral(source)) return true
        invalid()
        return false
    }

    private fun input(
        title: Int,
        hint: Int,
        initial: String,
        submit: (String) -> Unit,
    ) {
        val text =
            EditText(activity).apply {
                setSingleLine(true)
                setHint(hint)
                setText(initial)
                selectAll()
            }
        AlertDialog
            .Builder(activity)
            .setTitle(title)
            .setView(text)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ -> submit(text.text.toString()) }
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

    private fun invalid() {
        AlertDialog
            .Builder(activity)
            .setMessage(R.string.category_invalid_tag)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }
}
