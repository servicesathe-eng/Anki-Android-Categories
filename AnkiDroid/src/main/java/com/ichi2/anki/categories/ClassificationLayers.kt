// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.Locale

internal enum class HskComparison {
    EXACT,
    AT_LEAST,
    AT_MOST,
    ;

    fun accepts(
        candidate: Int,
        selected: Int,
    ): Boolean =
        when (this) {
            EXACT -> candidate == selected
            AT_LEAST -> candidate >= selected
            AT_MOST -> candidate <= selected
        }
}

internal data class ClassificationLayer(
    val axis: String,
    val value: String,
    val comparison: HskComparison = HskComparison.EXACT,
)

internal data class ClassificationCatalog(
    val axes: List<CategoryAxis>,
    val hskTags: Map<Int, List<String>>,
) {
    companion object {
        const val HSK = "HSK"

        private val hsk = Regex("^HSK[-_ ]?([1-9])$", RegexOption.IGNORE_CASE)
        private val levelAxes = setOf("hsk", "niveau", "level", "等级", "级别")

        internal fun hskLevel(tag: String): Int? {
            val parts = tag.split("::")
            val leaf = if (parts.size == 1) tag else parts.getOrNull(1) ?: return null
            if (parts.size > 1 && parts[0].lowercase(Locale.ROOT) !in levelAxes) return null
            return hsk.matchEntire(leaf)?.groupValues?.get(1)?.toInt()
                ?: if (parts.size > 1 && parts[0].equals(HSK, true)) leaf.toIntOrNull()?.takeIf { it in 1..9 } else null
        }

        fun fromTags(tags: List<String>): ClassificationCatalog {
            val grouped = mutableMapOf<Int, MutableSet<String>>()
            val ordinary = mutableListOf<String>()
            for (tag in tags) {
                val level = hskLevel(tag)
                if (level != null) {
                    val prefix = tag.split("::").take(2).joinToString("::")
                    grouped.getOrPut(level) { linkedSetOf() }.add(prefix)
                } else {
                    ordinary.add(tag)
                }
            }
            val levelParents =
                grouped.values
                    .flatten()
                    .filter { "::" in it }
                    .map { it.substringBefore("::").lowercase(Locale.ROOT) }
                    .toSet()
            val remaining = ordinary.filterNot { it.lowercase(Locale.ROOT) in levelParents }
            val axes = CategoryIndex.fromTags(remaining).filterNot { it.label.equals(HSK, true) }
            return ClassificationCatalog(axes, grouped.mapValues { it.value.toList() })
        }
    }

    /** null means an unknown layer; empty means a known HSK interval with no tagged cards. */
    fun alternatives(layer: ClassificationLayer): List<String>? {
        if (layer.axis.equals(HSK, true)) {
            val level = layer.value.toIntOrNull()?.takeIf { it in 1..9 } ?: return null
            return (1..9)
                .filter { layer.comparison.accepts(it, level) }
                .flatMap { hskTags[it].orEmpty() }
                .distinct()
        }
        if (layer.comparison != HskComparison.EXACT) return null
        val axis = axes.firstOrNull { it.label.equals(layer.axis, true) } ?: return null
        val value = axis.values.firstOrNull { it.tag.equals(layer.value, true) } ?: return null
        return listOf(value.tag)
    }
}

/** Persist the exact selected values and order, never silently dropping an unavailable filter. */
internal object ClassificationState {
    fun encode(layers: List<ClassificationLayer>): String =
        JSONArray(
            layers.map {
                JSONObject()
                    .put("axis", it.axis)
                    .put("value", it.value)
                    .put("comparison", it.comparison.name)
            },
        ).toString()

    fun decode(raw: String): List<ClassificationLayer> =
        try {
            val array = JSONArray(raw)
            (0 until array.length()).map { index ->
                val item = array.getJSONObject(index)
                ClassificationLayer(
                    item.getString("axis"),
                    item.getString("value"),
                    HskComparison.valueOf(item.getString("comparison")),
                )
            }
        } catch (_: JSONException) {
            emptyList()
        } catch (_: IllegalArgumentException) {
            emptyList()
        }
}
