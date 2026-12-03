package app.familygem.util

import android.view.View
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class InsetsUtil(val root: View, callback: (insets: Insets) -> Unit) {

    /** The insets of the dispatch in progress, for callers that need more than the merged ones (is the keyboard shown?). GENI-HOOK */
    var last: WindowInsetsCompat? = null
        private set

    init {
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, windowInsets ->
            last = windowInsets
            val insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime()
            )
            callback(insets)
            WindowInsetsCompat.CONSUMED
        }
    }
}
