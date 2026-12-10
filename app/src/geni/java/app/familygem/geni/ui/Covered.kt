package app.familygem.geni.ui

import android.view.View
import android.view.ViewGroup

/**
 * A screen of ours drawn over another view (an upstream page, or our own card under a screen that slides over it): what it covers
 * must be out of reach of TalkBack, and of Tab and the D-pad too, or the keyboard walks controls nobody can see.
 */
object Covered {

    /** Takes [view] out of accessibility and keyboard reach while [covered]; false gives both back. */
    fun set(view: View?, covered: Boolean) {
        view ?: return
        view.importantForAccessibility = if (covered) View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS else View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        (view as? ViewGroup)?.descendantFocusability = if (covered) ViewGroup.FOCUS_BLOCK_DESCENDANTS else ViewGroup.FOCUS_BEFORE_DESCENDANTS
        if (covered) view.findFocus()?.clearFocus()
    }
}
