// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.Locale

internal data class CategoryPreset(
    val name: String,
    val axes: List<String>,
)

/** Profile-local, versioned view preferences; no collection or scheduler changes. */
internal object CategoryPresets {
    private const val MAX_PRESETS = 50

    fun decode(raw: String): List<CategoryPreset> {
        val result = mutableListOf<CategoryPreset>()
        try {
            val array = JSONArray(raw)
            for (index in 0 until minOf(array.length(), MAX_PRESETS)) {
                val item = array.optJSONObject(index) ?: continue
                val name = item.optString("name").trim()
                val axes = item.optJSONArray("axes") ?: continue
                val values =
                    (0 until minOf(axes.length(), 100))
                        .map { axes.optString(it).trim() }
                        .filter { it.isNotBlank() }
                        .distinctBy { it.lowercase(Locale.ROOT) }
                if (name.isNotBlank() && values.isNotEmpty()) {
                    result.add(CategoryPreset(name, values))
                }
            }
        } catch (_: JSONException) {
            return emptyList()
        }
        return result.distinctBy { it.name.lowercase(Locale.ROOT) }
    }

    fun encode(presets: List<CategoryPreset>): String =
        JSONArray(
            presets.map { preset ->
                JSONObject()
                    .put("name", preset.name)
                    .put("axes", JSONArray(preset.axes))
            },
        ).toString()

    fun save(
        presets: List<CategoryPreset>,
        preset: CategoryPreset,
    ): List<CategoryPreset> {
        require(preset.name.isNotBlank() && preset.name.length <= 60 && preset.axes.isNotEmpty())
        val index = presets.indexOfFirst { it.name.equals(preset.name, ignoreCase = true) }
        if (index >= 0) {
            return presets.toMutableList().apply { set(index, preset) }
        }
        require(presets.size < MAX_PRESETS)
        return presets + preset
    }

    fun resolve(
        preset: CategoryPreset,
        axes: List<CategoryAxis>,
    ): List<CategoryAxis> =
        preset.axes
            .mapNotNull { name -> axes.firstOrNull { it.label.equals(name, ignoreCase = true) } }
            .distinct()
}
