package app.familygem.geni.media

import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import app.familygem.Global
import app.familygem.FileUri
import com.bumptech.glide.Glide
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import app.familygem.geni.R as GR

/** Where the viewer grows from: the preview's bounds in the root, in px, and the picture it shows. */
internal class ViewerStart(val bounds: Rect, val drawable: Drawable)

private const val MAX_ZOOM = 5f
private const val DOUBLE_TAP_ZOOM = 2.5f

/**
 * The photo full screen over the Media card: it grows out of the preview, then pinch zooms (up to 5x), pans within its edges and zooms in
 * or out on a double tap. A swipe down at normal size, Back or the close button shrink it back into the preview. The preview's picture shows
 * at once; the file is then read again at full resolution, so details stay sharp when zoomed. [large], the larger copy of a Geni photo,
 * takes its place, also when it arrives while the viewer is open.
 */
@Composable
internal fun PhotoViewer(card: MediaCard, large: File?, start: ViewerStart, insets: IntArray, onClosed: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val density = LocalDensity.current
    val progress = remember { Animatable(0f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var drag by remember { mutableFloatStateOf(0f) } // The swipe down to close, in px
    var size by remember { mutableStateOf(androidx.compose.ui.geometry.Size.Zero) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var closing by remember { mutableStateOf(false) }
    val intrinsic = remember(start) {
        androidx.compose.ui.geometry.Size(start.drawable.intrinsicWidth.toFloat().coerceAtLeast(1f), start.drawable.intrinsicHeight.toFloat().coerceAtLeast(1f))
    }
    val closed by rememberUpdatedState(onClosed)

    fun close() {
        if (closing) return
        closing = true
        scope.launch {
            progress.animateTo(0f, tween(220))
            closed()
        }
    }

    LaunchedEffect(Unit) { progress.animateTo(1f, tween(260)) }

    // Back closes the viewer first; the bars read light on the black background while it is open
    DisposableEffect(Unit) {
        val activity = context as? ComponentActivity
        val callback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = close()
        }
        activity?.onBackPressedDispatcher?.addCallback(callback)
        val controller = activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val lightStatus = controller?.isAppearanceLightStatusBars
        val lightNavigation = controller?.isAppearanceLightNavigationBars
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            callback.remove()
            lightStatus?.let { controller.isAppearanceLightStatusBars = it }
            lightNavigation?.let { controller.isAppearanceLightNavigationBars = it }
        }
    }

    /** The picture fitted in the viewer: its width and height in px at zoom 1. */
    fun fitted(): androidx.compose.ui.geometry.Size {
        val scale = min(size.width / intrinsic.width, size.height / intrinsic.height)
        return androidx.compose.ui.geometry.Size(intrinsic.width * scale, intrinsic.height * scale)
    }

    /** Keeps the zoomed picture over the screen: no empty band beside an edge it can cover. */
    fun clamp(offset: Offset, z: Float): Offset {
        val f = fitted()
        val maxX = max(0f, (f.width * z - size.width) / 2)
        val maxY = max(0f, (f.height * z - size.height) / 2)
        return Offset(offset.x.coerceIn(-maxX, maxX), offset.y.coerceIn(-maxY, maxY))
    }

    /** Animates the zoom to [target], keeping the picture's point under [focus] (from the center, in px) where it is. */
    fun zoomTo(target: Float, focus: Offset) {
        val from = zoom
        val fromPan = pan
        val toPan = clamp((fromPan - focus) * (target / from) + focus, target)
        scope.launch {
            animate(0f, 1f, animationSpec = tween(220)) { t, _ ->
                zoom = from + (target - from) * t
                pan = fromPan + (toPan - fromPan) * t
            }
        }
    }

    val shown = progress.value
    val dismiss = (abs(drag) / max(1f, size.height / 2)).coerceIn(0f, 1f)
    Box(
        Modifier.fillMaxSize()
            .onGloballyPositioned { size = androidx.compose.ui.geometry.Size(it.size.width.toFloat(), it.size.height.toFloat()); origin = it.positionInRoot() }
            .background(Color.Black.copy(alpha = shown * (1f - dismiss)))
            .testTag("media:viewer")
            // On the screen, not on the zoomed picture: a finger moves the picture as far as it moves itself
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { point ->
                    val focus = point - Offset(size.width / 2, size.height / 2)
                    if (zoom > 1.05f) zoomTo(1f, Offset.Zero) else zoomTo(DOUBLE_TAP_ZOOM, focus)
                })
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var zooming = false
                    do {
                        val event = awaitPointerEvent()
                        if (closing) break
                        val change = event.calculateZoom()
                        val move = event.calculatePan()
                        val pressed = event.changes.count { it.pressed }
                        val multi = pressed > 1
                        // The last finger lifting has no centroid (NaN): nothing moves then
                        if (pressed == 0 || (change == 1f && move == Offset.Zero)) Unit
                        else if (!zooming && !multi && zoom <= 1.01f && change == 1f) {
                            // At normal size one finger drags the picture down (or up) to close it
                            drag += move.y
                        } else {
                            zooming = true
                            val centroid = event.calculateCentroid(useCurrent = true)
                            if (centroid.isValid()) {
                                val focus = centroid - Offset(size.width / 2, size.height / 2)
                                val target = (zoom * change).coerceIn(1f, MAX_ZOOM)
                                pan = clamp((pan - focus) * (target / zoom) + focus + move, target)
                                zoom = target
                            }
                        }
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                    } while (event.changes.any { it.pressed })
                    if (closing) return@awaitEachGesture
                    if (abs(drag) > size.height / 6) close()
                    else if (drag != 0f) {
                        val from = drag
                        scope.launch { animate(from, 0f, animationSpec = tween(180)) { value, _ -> drag = value } }
                    }
                }
            }
    ) {
        AndroidView(
            factory = { viewContext ->
                ImageView(viewContext).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setImageDrawable(start.drawable)
                }
            },
            update = { view ->
                // The full resolution, as large as the screen allows to zoom, with the preview's picture until it is read
                val fileUri = FileUri(view.context, card.media, Global.settings.openTree)
                val model: Any? = large ?: if (fileUri.exists()) fileUri.file ?: fileUri.uri else card.media.file
                val longest = (max(view.resources.displayMetrics.widthPixels, view.resources.displayMetrics.heightPixels) * 2).coerceAtMost(4096)
                if (model != null) Glide.with(view.context).load(model).placeholder(start.drawable).override(longest, longest).dontAnimate().into(view)
            },
            modifier = Modifier.fillMaxSize()
                .graphicsLayer {
                    if (size.width <= 0f) { alpha = 0f; return@graphicsLayer }
                    // From the preview's picture (p = 0) to the fitted, zoomed and panned one (p = 1)
                    val f = fitted()
                    val previewScale = min(start.bounds.width / intrinsic.width, start.bounds.height / intrinsic.height) * intrinsic.width / f.width
                    val previewCenter = start.bounds.center - origin - Offset(size.width / 2, size.height / 2)
                    val endScale = zoom * (1f - 0.3f * dismiss)
                    val endOffset = pan + Offset(0f, drag)
                    val scale = previewScale + (endScale - previewScale) * shown
                    scaleX = scale; scaleY = scale
                    translationX = previewCenter.x + (endOffset.x - previewCenter.x) * shown
                    translationY = previewCenter.y + (endOffset.y - previewCenter.y) * shown
                }
        )
        Box(
            Modifier.align(Alignment.TopStart)
                .padding(start = 12.dp + with(density) { insets[0].toDp() }, top = 12.dp + with(density) { insets[1].toDp() })
                .graphicsLayer { alpha = shown * (1f - dismiss) }
                .size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f))
                .clickable(role = Role.Button, onClick = ::close).testTag("media:viewerClose"),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Close, stringResource(GR.string.geni_close), tint = Color.White)
        }
    }
}
