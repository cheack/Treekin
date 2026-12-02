package app.familygem.geni.ui

import android.view.View
import android.widget.ImageView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import app.familygem.R
import app.familygem.constant.Type
import app.familygem.util.FileUtil
import com.bumptech.glide.Glide
import kotlinx.coroutines.Job
import org.folg.gedcom.model.Person

/**
 * The main photo of [person], cropped to fill: the `photo` of a shared `Portrait`, `PersonRow` or `PersonCard`. Without a photo (a missing file counts as none, or without
 * a person) it shows nothing and the initials behind it stay visible. It loads again only when the person or their main photo changes,
 * so a row recomposed for another reason (a sync state) does not flicker.
 */
@Composable
fun MainPhoto(person: Person?, modifier: Modifier = Modifier) {
    val shown = remember { arrayOf<String?>(null) }
    AndroidView(modifier = modifier.fillMaxSize(), factory = { context ->
        ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
    }, update = { image ->
        val key = person?.let { it.id + "|" + FileUtil.selectMainMedia(it)?.media?.file }
        if (key == null || key != shown[0]) {
            shown[0] = key
            // A recycled view may still be loading another person's photo, or running the fallback of a failed load
            (image.getTag(R.id.tag_job) as? Job)?.cancel()
            image.setTag(R.id.tag_job, null)
            Glide.with(image).clear(image)
            image.setImageDrawable(null)
            if (person == null) image.visibility = View.GONE
            // A media whose file is missing gives the generic placeholder: the initials behind stay visible instead
            else FileUtil.showMainMedia(person, image, onMediaType = { _, type -> if (type == Type.PLACEHOLDER) image.visibility = View.GONE })
        }
    })
}
