// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import anki.collection.OpChangesWithCount
import com.ichi2.anki.libanki.Collection
import com.ichi2.anki.libanki.NoteId
import com.ichi2.anki.tags.TagName

/** Restrict mutations to literal tag paths; never interpret user input as a search pattern. */
internal object CategoryTagInput {
    fun component(input: String): String? {
        val value = input.trim().replace(' ', '_')
        if (value.isEmpty() || value.length > 100) return null
        if (value.any { it.isWhitespace() || it.isISOControl() || it in ":*?\\\"()" }) return null
        return value
    }

    fun path(input: String): String? {
        val parts = input.split("::")
        if (parts.size < 2) return null
        return parts.map { component(it) ?: return null }.joinToString("::")
    }

    fun isLiteral(tag: String): Boolean =
        tag.split("::").all { component(it) == it }
}

internal fun Collection.assignCategory(
    noteIds: List<NoteId>,
    tag: String,
): OpChangesWithCount {
    require(noteIds.isNotEmpty())
    require(CategoryTagInput.path(tag) == tag)
    // Native operation preserves every existing tag and every card.
    return tags.bulkAdd(noteIds, tag)
}

internal fun Collection.renameCategory(
    source: String,
    newLeaf: String,
): OpChangesWithCount {
    require(CategoryTagInput.isLiteral(source))
    require(CategoryTagInput.component(newLeaf) == newLeaf)
    val parent = source.substringBeforeLast("::", "")
    val destination = if (parent.isEmpty()) newLeaf else "$parent::$newLeaf"
    val old = requireNotNull(TagName.build(source))
    val target = requireNotNull(TagName.build(destination))
    require(old != target)
    require(tags.all().mapNotNull(TagName::build).none { it.isSameOrDescendantOf(target) })
    return tags.rename(source, destination)
}

internal fun Collection.removeCategory(source: String): OpChangesWithCount {
    require(CategoryTagInput.isLiteral(source))
    return tags.remove(source)
}
