// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import java.util.Locale

/** A view over existing Anki tags, never a new collection or duplicated card. */
internal data class CategoryValue(
    val label: String,
    val tag: String,
)

internal data class CategoryAxis(
    val label: String,
    val values: List<CategoryValue>,
)

internal object CategoryIndex {
    private val flatHsk = Regex("^HSK[-_ ]?([1-9])$", RegexOption.IGNORE_CASE)

    private fun key(text: String) = text.lowercase(Locale.ROOT)

    /** Axis::Value::Child is grouped under Axis / Value; native tag search includes descendants. */
    fun fromTags(tags: Iterable<String>): List<CategoryAxis> {
        val axes = linkedMapOf<String, Pair<String, MutableMap<String, CategoryValue>>>()

        fun add(
            axis: String,
            label: String,
            tag: String,
        ) {
            val values = axes.getOrPut(key(axis)) { axis to linkedMapOf() }.second
            values.putIfAbsent(key(tag), CategoryValue(label, tag))
        }

        for (tag in tags.sortedWith(compareBy(::key))) {
            if (tag.isBlank()) continue
            val parts = tag.split("::")
            val hsk = flatHsk.matchEntire(tag)
            when {
                parts.size >= 2 && parts[0].isNotBlank() && parts[1].isNotBlank() ->
                    add(parts[0], parts[1], parts.take(2).joinToString("::"))
                hsk != null -> add("HSK", "HSK ${hsk.groupValues[1]}", tag)
                else -> add("Étiquettes", tag, tag)
            }
        }
        // Anki can expose explicit parent tags; avoid presenting them as unrelated flat tags.
        val parentKeys = axes.keys - setOf(key("Étiquettes"), key("HSK"))
        axes[key("Étiquettes")]?.second?.entries?.removeAll { key(it.value.tag) in parentKeys }
        return axes.values
            .mapNotNull { (label, values) ->
                if (values.isEmpty()) {
                    null
                } else {
                    CategoryAxis(label, values.values.sortedWith(compareBy({ key(it.label) }, { key(it.tag) })))
                }
            }.sortedWith(compareBy { key(it.label) })
    }

    /** All selected values are AND-ed, regardless of browsing order. */
    fun selectedTags(path: List<CategoryValue>): List<String> = path.map { it.tag }.distinctBy(::key).sortedWith(compareBy(::key))
}
