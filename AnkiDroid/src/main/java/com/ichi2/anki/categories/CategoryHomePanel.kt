// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.edit
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import anki.collection.OpChanges
import anki.collection.OpChangesWithCount
import anki.collection.OpChangesWithId
import com.ichi2.anki.AnkiDroidApp
import com.ichi2.anki.CollectionManager.withCol
import com.ichi2.anki.DeckPicker
import com.ichi2.anki.R
import com.ichi2.anki.common.destinations.BrowserDestination
import com.ichi2.anki.common.destinations.navigate
import com.ichi2.anki.common.preferences.sharedPrefs
import com.ichi2.anki.databinding.ItemDeckBinding
import com.ichi2.anki.filtered.FilteredDeckOptionsFragment
import com.ichi2.anki.launchCatchingTask
import com.ichi2.anki.observability.undoableOp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject
import com.ichi2.anki.common.android.R as CommonR

/** Decks on the home screen are saved classification rules, not physical card containers. */
internal class CategoryHomePanel(
    private val activity: DeckPicker,
) {
    private data class Row(
        val query: String,
        val counts: CategoryCounts,
    )

    private data class Entry(
        val deck: DynamicDeck,
        val row: Row?,
    )

    private val prefs = AnkiDroidApp.wrapForActiveProfile(activity).sharedPrefs()
    private val original = activity.deckPickerBinding.pullToSyncWrapper
    private val parent = original.parent as LinearLayout
    private val panel =
        LinearLayout(activity).apply {
            id = R.id.classification_panel
            orientation = LinearLayout.VERTICAL
        }
    private val registry = CategoryRegistry(activity)
    private val status = TextView(activity).apply { setPadding(dp(16), dp(12), dp(16), dp(12)) }
    private val list = ListView(activity)
    private val add = Button(activity)
    private var catalog = ClassificationCatalog(emptyList(), emptyMap())
    private var definitions = emptyList<DynamicDeck>()
    private var entries = emptyList<Entry>()
    private var visibleEntries = emptyList<Entry>()
    private var searchText = ""
    private var job: Job? = null
    private var active = false
    private var initialized = false
    private var busy = false
    private var mutationInProgress = false
    private var cleanupRequested = false
    private var loadGeneration = 0L
    private var dataValid = false

    init {
        panel.addView(status, LinearLayout.LayoutParams(-1, -2))
        panel.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        panel.addView(add, LinearLayout.LayoutParams(-1, -2))
        panel.setPadding(0, 0, 0, dp(112))
        add.setText(R.string.dynamic_deck_add)
        add.setOnClickListener { createDeck() }
        list.setOnItemClickListener { _, _, index, _ ->
            if (!busy && dataValid) visibleEntries.getOrNull(index)?.let(::reviewDeck)
        }
        list.setOnItemLongClickListener { _, _, index, _ ->
            if (!busy && dataValid) visibleEntries.getOrNull(index)?.let(::showDeck)
            true
        }
        updateControls()
    }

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

    fun filterDecks(text: String) {
        if (!active || searchText == text) return
        searchText = text
        if (dataValid) render()
    }

    fun manageBackup() {
        if (initialized && !busy) CategoryBackupDialog(activity) { if (active) refresh() }.show()
    }

    fun manageCategories() {
        if (initialized && !busy) CategoryRegistryDialog(activity) { if (active) refresh() }.show()
    }

    fun createDeck() {
        if (!active || busy || !dataValid) return
        editDeck(null)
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
            dataValid = false
            parent.removeView(panel)
            original.isVisible = true
        }
        activity.invalidateOptionsMenu()
    }

    private fun refresh() = load { reload() }

    private suspend fun reload() {
        val saved = DynamicDecks.decode(prefs.getString(KEY_DECKS, "[]") ?: "[]")
        val suggestions = registry.suggestions()
        val (fresh, rows) =
            withCol {
                val allTags = tags.all()
                val newCatalog = ClassificationCatalog.fromTags(allTags)
                val snapshot = if (saved.isEmpty()) null else categoryCountSnapshot()
                val matches =
                    saved.map { deck ->
                        val query = classificationQuery(newCatalog, deck.layers)
                        Entry(deck, query?.let { Row(it, requireNotNull(snapshot).counts(findCards(it))) })
                    }
                ClassificationCatalog.fromTags(allTags + suggestions) to matches
            }
        currentCoroutineContext().ensureActive()
        catalog = fresh
        definitions = saved
        entries = rows
        dataValid = true
        render()
    }

    private fun editDeck(existing: DynamicDeck?) {
        DynamicDeckEditor(activity, catalog, definitions, existing) { updated ->
            changeDefinitions { DynamicDecks.save(it, updated) }
        }.show()
    }

    private fun changeDefinitions(transform: (List<DynamicDeck>) -> List<DynamicDeck>): Boolean {
        if (!active || mutationInProgress) return false
        return try {
            val current = DynamicDecks.decode(prefs.getString(KEY_DECKS, "[]") ?: "[]")
            val updated = transform(current)
            prefs.edit { putString(KEY_DECKS, DynamicDecks.encode(updated)) }
            refresh()
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun reviewDeck(entry: Entry) {
        val row = entry.row
        if (row != null && (row.counts.new > 0 || row.counts.due > 0)) {
            chooseStudy(row)
        } else {
            showDeck(entry)
        }
    }

    private fun showDeck(entry: Entry) {
        val row = entry.row
        val options =
            listOf(
                R.string.category_study,
                R.string.classification_browse,
                R.string.dynamic_deck_edit,
                R.string.dynamic_deck_delete,
            )
        val counts = row?.counts ?: CategoryCounts(0, 0, 0)
        val message = activity.getString(R.string.classification_counts, counts.total, counts.new, counts.due)
        AlertDialog
            .Builder(activity)
            .setTitle(entry.deck.name)
            .setItems(options.map { activity.getString(it) }.toTypedArray()) { _, index ->
                when (index) {
                    0 -> {
                        if (row != null && (counts.new > 0 || counts.due > 0)) chooseStudy(row) else noCards()
                    }
                    1 -> {
                        if (row != null) {
                            with(activity) { navigate(BrowserDestination.Search(query = row.query, allDecks = true)) }
                        } else {
                            noCards()
                        }
                    }
                    2 -> editDeck(entry.deck)
                    3 -> confirmDelete(entry.deck)
                }
            }.setNegativeButton(android.R.string.cancel, null)
            .setNeutralButton(R.string.dynamic_deck_counts) { _, _ ->
                AlertDialog.Builder(activity).setMessage(message).setPositiveButton(android.R.string.ok, null).show()
            }.show()
    }

    private fun noCards() {
        AlertDialog
            .Builder(activity)
            .setMessage(R.string.dynamic_deck_no_cards)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun confirmDelete(deck: DynamicDeck) {
        AlertDialog
            .Builder(activity)
            .setMessage(activity.getString(R.string.dynamic_deck_delete_confirm, deck.name))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                if (!changeDefinitions { DynamicDecks.delete(it, deck.id) }) {
                    AlertDialog
                        .Builder(activity)
                        .setMessage(R.string.dynamic_deck_save_failed)
                        .setPositiveButton(android.R.string.ok, null)
                        .show()
                }
            }.show()
    }

    private fun render() {
        visibleEntries = entries.filter { it.deck.name.contains(searchText, ignoreCase = true) }
        status.isVisible = entries.isEmpty()
        status.setText(R.string.dynamic_deck_empty)
        add.isVisible = entries.isEmpty()
        list.adapter =
            object : BaseAdapter() {
                override fun getCount() = visibleEntries.size

                override fun getItem(position: Int) = visibleEntries[position]

                override fun getItemId(position: Int) = position.toLong()

                override fun getView(
                    position: Int,
                    convertView: View?,
                    parent: ViewGroup,
                ): View {
                    val binding =
                        if (convertView == null) {
                            ItemDeckBinding.inflate(LayoutInflater.from(activity), parent, false)
                        } else {
                            ItemDeckBinding.bind(convertView)
                        }
                    val entry = getItem(position)
                    val counts = entry.row?.counts ?: CategoryCounts(0, 0, 0)
                    binding.deckName.text = entry.deck.name
                    binding.indentView.isVisible = false
                    binding.deckExpander.isVisible = false
                    binding.deckLearn.isVisible = true
                    binding.deckNew.text = counts.new.toString()
                    val reviewDue = (counts.due - counts.learningDue).coerceAtLeast(0)
                    binding.deckLearn.text = counts.learningDue.toString()
                    binding.deckReview.text = reviewDue.toString()
                    val colors =
                        activity.obtainStyledAttributes(
                            intArrayOf(
                                CommonR.attr.zeroCountColor,
                                CommonR.attr.newCountColor,
                                CommonR.attr.learnCountColor,
                                CommonR.attr.reviewCountColor,
                            ),
                        )
                    try {
                        binding.deckNew.setTextColor(colors.getColor(if (counts.new == 0) 0 else 1, binding.deckName.currentTextColor))
                        binding.deckLearn.setTextColor(
                            colors.getColor(if (counts.learningDue == 0) 0 else 2, binding.deckName.currentTextColor),
                        )
                        binding.deckReview.setTextColor(colors.getColor(if (reviewDue == 0) 0 else 3, binding.deckName.currentTextColor))
                    } finally {
                        colors.recycle()
                    }
                    binding.countsLayout.setOnClickListener { if (!busy && dataValid) showDeck(entry) }
                    binding.root.setOnClickListener { if (!busy && dataValid) reviewDeck(entry) }
                    binding.root.setOnLongClickListener {
                        if (!busy && dataValid) showDeck(entry)
                        true
                    }
                    return binding.root
                }
            }
        updateControls()
    }

    private fun updateControls() {
        add.isEnabled = !busy && dataValid
        list.isEnabled = !busy && dataValid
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

    private fun pendingSession(): CategorySessionRef? {
        val raw = prefs.getString(KEY_SESSION, null) ?: return null
        val value = JSONObject(raw)
        return CategorySessionRef(value.getLong("id"), value.getString("name"), value.getLong("previous"))
    }

    private fun recordSession(ref: CategorySessionRef) {
        val value =
            JSONObject()
                .put("id", ref.id)
                .put("name", ref.name)
                .put("previous", ref.previousDeck)
        check(prefs.edit().putString(KEY_SESSION, value.toString()).commit())
    }

    /** Called only after the native reviewer returns, or after explicit recovery from the home screen. */
    fun finishCategorySession(): Boolean {
        if (prefs.getString(KEY_SESSION, null) == null) {
            cleanupRequested = false
            return false
        }
        if (mutationInProgress) {
            cleanupRequested = true
            return true
        }
        cleanupRequested = false
        mutationInProgress = true
        load {
            try {
                cleanPendingSession()
                reload()
            } finally {
                mutationInProgress = false
            }
        }
        return true
    }

    fun recoverSession() {
        if (!initialized || busy || mutationInProgress) return
        if (prefs.getString(KEY_SESSION, null) == null) {
            AlertDialog
                .Builder(activity)
                .setMessage(R.string.category_session_none)
                .setPositiveButton(android.R.string.ok, null)
                .show()
            return
        }
        AlertDialog
            .Builder(activity)
            .setMessage(R.string.category_session_recover)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ -> finishCategorySession() }
            .show()
    }

    private suspend fun cleanPendingSession() {
        val ref = pendingSession() ?: return
        if (withCol { ownsCategorySession(ref) }) {
            undoableOp<OpChanges> {
                check(ownsCategorySession(ref))
                sched.emptyFilteredDeck(ref.id)
            }
            if (withCol { ownsCategorySession(ref) }) {
                check(withCol { canDeleteEmptyCategorySession(ref) })
                undoableOp<OpChangesWithCount> {
                    check(canDeleteEmptyCategorySession(ref))
                    if (decks.selected() == ref.id &&
                        decks.nameIfExists(ref.previousDeck) != null &&
                        ref.previousDeck != ref.id
                    ) {
                        decks.select(ref.previousDeck)
                    }
                    decks.remove(listOf(ref.id))
                }
            }
        }
        // A renamed or replaced deck belongs to the user; leave it untouched.
        check(prefs.edit().remove(KEY_SESSION).commit())
    }

    private fun startQuickStudy(
        row: Row,
        filter: String,
        limit: Int,
    ) {
        if (busy || !active) return
        if (prefs.getString(KEY_SESSION, null) != null) {
            recoverSession()
            return
        }
        mutationInProgress = true
        load {
            try {
                val previous = withCol { decks.selected() }
                val result =
                    undoableOp<OpChangesWithId> {
                        createCategorySession("${row.query} $filter", limit)
                    }
                val sessionName = withCol { requireNotNull(decks.nameIfExists(result.id)) }
                recordSession(CategorySessionRef(result.id, sessionName, previous))
                currentCoroutineContext().ensureActive()
                if (activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                    activity.openCategorySession(result.id)
                }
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
        status.isVisible = true
        status.setText(R.string.category_loading)
        job =
            activity.launchCatchingTask {
                try {
                    block()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    if (generation == loadGeneration) {
                        dataValid = false
                        entries = emptyList()
                        render()
                        status.text = activity.getString(R.string.category_error, error.localizedMessage.orEmpty())
                    }
                } finally {
                    if (generation == loadGeneration) {
                        busy = false
                        updateControls()
                        if (cleanupRequested && !mutationInProgress) finishCategorySession()
                    }
                }
            }
    }

    private fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density + 0.5f).toInt()

    private companion object {
        const val KEY_MODE = "classification_home_mode_v1"
        const val KEY_DECKS = CategoryBackup.DECKS_KEY
        const val KEY_SESSION = "dynamic_pending_session_v1"
    }
}
