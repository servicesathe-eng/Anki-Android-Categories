// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import com.ichi2.anki.AnkiDroidApp
import com.ichi2.anki.DeckPicker
import com.ichi2.anki.R
import com.ichi2.anki.common.preferences.sharedPrefs
import org.json.JSONArray

internal class CategoryBackupDialog(
    private val activity: DeckPicker,
    private val onChanged: () -> Unit,
) {
    private val prefs = AnkiDroidApp.wrapForActiveProfile(activity).sharedPrefs()

    fun show() {
        AlertDialog
            .Builder(activity)
            .setTitle(R.string.category_backup_title)
            .setItems(
                arrayOf(activity.getString(R.string.category_backup_export), activity.getString(R.string.category_backup_import)),
            ) { _, index ->
                if (index == 0) exportBackup() else importBackup()
            }.setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun current(): CategoryBackup =
        CategoryBackup(
            DynamicDecks.decode(prefs.getString(CategoryBackup.DECKS_KEY, "[]") ?: "[]"),
            CategoryRegistry(activity).registered(),
        )

    private fun exportBackup() {
        val raw = try {
            current().encode()
        } catch (_: Exception) {
            error()
            return
        }
        AlertDialog
            .Builder(activity)
            .setTitle(R.string.category_backup_export)
            .setMessage(R.string.category_backup_export_message)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.category_backup_copy) { _, _ ->
                val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("AnkiDroid categories", raw))
            }.show()
    }

    private fun importBackup() {
        val input =
            EditText(activity).apply {
                setHint(R.string.category_backup_paste)
                minLines = 4
                maxLines = 8
            }
        val dialog =
            AlertDialog
                .Builder(activity)
                .setTitle(R.string.category_backup_import)
                .setView(input)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, null)
                .create()
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val incoming = try {
                CategoryBackup.decode(input.text.toString())
            } catch (_: Exception) {
                error()
                return@setOnClickListener
            }
            AlertDialog
                .Builder(activity)
                .setMessage(activity.getString(R.string.category_backup_confirm, incoming.decks.size, incoming.tags.size))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    try {
                        val merged = current().merge(incoming)
                        check(
                            prefs.edit()
                                .putString(CategoryBackup.DECKS_KEY, DynamicDecks.encode(merged.decks))
                                .putString(CategoryBackup.REGISTRY_KEY, JSONArray(merged.tags).toString())
                                .commit(),
                        )
                        dialog.dismiss()
                        onChanged()
                    } catch (_: Exception) {
                        error()
                    }
                }.show()
        }
    }

    private fun error() {
        AlertDialog
            .Builder(activity)
            .setMessage(R.string.category_backup_error)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }
}
