// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.categories

import android.view.View
import androidx.core.view.isVisible
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ichi2.anki.R
import com.ichi2.anki.RobolectricTest
import com.ichi2.anki.RobolectricTest.Companion.advanceRobolectricLooperUntil
import com.ichi2.anki.withDeckPicker
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class ClassificationHomeTest : RobolectricTest() {
    @Test
    fun `fresh profiles open classification instead of the classic deck list`() =
        withDeckPicker(deckCount = 2, classificationHome = null) { picker ->
            advanceRobolectricLooperUntil {
                picker.findViewById<View>(R.id.classification_panel)?.isVisible == true
            }
            assertFalse(picker.deckPickerBinding.pullToSyncWrapper.isVisible)
            assertTrue(picker.findViewById<View>(R.id.classification_panel).isVisible)
        }
}
