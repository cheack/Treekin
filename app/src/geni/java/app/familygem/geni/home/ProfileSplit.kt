package app.familygem.geni.home

import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.pm.PackageManager
import android.content.res.Resources
import androidx.window.WindowSdkExtensions
import androidx.window.embedding.ActivityEmbeddingController
import androidx.window.embedding.ActivityFilter
import androidx.window.embedding.ActivityRule
import androidx.window.embedding.EmbeddingAspectRatio
import androidx.window.embedding.EmbeddingConfiguration
import androidx.window.embedding.RuleController
import androidx.window.embedding.SplitAttributes
import androidx.window.embedding.SplitAttributesCalculatorParams
import androidx.window.embedding.SplitController
import androidx.window.embedding.SplitPairFilter
import androidx.window.embedding.SplitPairRule
import androidx.window.embedding.SplitRule
import androidx.window.layout.FoldingFeature
import app.familygem.PersonEditorActivity
import app.familygem.main.MainActivity
import app.familygem.profile.ProfileActivity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * List and detail on wide windows: a Profile opened from the main screen (People, the Tree, Home) shows beside it instead of over it,
 * through Jetpack activity embedding, so the list keeps its search, selection and scroll and its tab stays selected. The main
 * screen keeps the rail and a 380 dp list; the Profile takes the rest. One pane below 840 dp, when the Profile would get less than
 * 320 dp (more at large text), on a window under 480 dp tall (a phone in landscape), or when a fold leaves a pane too narrow. Profiles opened from the Profile stay in its pane; closing the
 * main screen closes it. Edit profile takes the whole window over both panes, where it has room for the event beside the form.
 *
 * With these rules Android puts every screen of the app in a container that belongs to the process, also when there is one pane, and drops the
 * containers with their screens when it ends the process in the background: coming back opened Home and an unsaved form was gone. So the
 * containers are saved where Android can do it, and elsewhere the rules are left out on a device that never has room for two panes.
 */
object ProfileSplit {

    const val MIN_WIDTH_DP = 840
    const val PANE_MIN_DP = 320
    const val MIN_HEIGHT_DP = 480
    /** The rail (96 dp) and the list (380 dp) of the main screen beside a Profile. */
    const val LIST_DP = 96 + 380

    /** The version of Android's window extensions that can save the containers across the end of the process. */
    private const val SAVES_STATE = 8

    fun install(app: Application) {
        val controller = SplitController.getInstance(app)
        if (controller.splitSupportStatus != SplitController.SplitSupportStatus.SPLIT_AVAILABLE) return
        val folds = app.packageManager.hasSystemFeature(PackageManager.FEATURE_SENSOR_HINGE_ANGLE)
        // The whole screen's size, not the window's: the app may start in a split screen
        val extensions = WindowSdkExtensions.getInstance().extensionVersion
        if (!worthIt(extensions, Resources.getSystem().configuration.smallestScreenWidthDp, folds)) return
        // Before the rules and any screen, so that the screens of a process that was ended come back
        if (extensions >= SAVES_STATE) ActivityEmbeddingController.getInstance(app)
            .setEmbeddingConfiguration(EmbeddingConfiguration.Builder().setAutoSaveEmbeddingState(true).build())
        // Before the rules too: with the first of them the saved panes are rebuilt at once, and in a release build the library's own calculator crashes
        controller.setSplitAttributesCalculator(::attributes)
        val filter = SplitPairFilter(ComponentName(app, MainActivity::class.java), ComponentName(app, ProfileActivity::class.java), null)
        val rule = SplitPairRule.Builder(setOf(filter))
            .setMinWidthDp(MIN_WIDTH_DP)
            .setMinSmallestWidthDp(0)
            .setMaxAspectRatioInPortrait(EmbeddingAspectRatio.ALWAYS_ALLOW)
            .setMaxAspectRatioInLandscape(EmbeddingAspectRatio.ALWAYS_ALLOW)
            .setFinishPrimaryWithSecondary(SplitRule.FinishBehavior.NEVER)
            .setFinishSecondaryWithPrimary(SplitRule.FinishBehavior.ALWAYS)
            .setClearTop(true)
            .build()
        RuleController.getInstance(app).addRule(rule)
        val editor = ActivityFilter(ComponentName(app, PersonEditorActivity::class.java), null)
        RuleController.getInstance(app).addRule(ActivityRule.Builder(setOf(editor)).setAlwaysExpand(true).build())
    }

    /**
     * Whether to set up the panes: always where the screens survive the end of the process ([extensions] of Android's window library), else
     * only on a screen that may get two panes, a tablet's or one that [folds] (its size at the start can be that of the small outer screen).
     */
    fun worthIt(extensions: Int, smallestWidthDp: Int, folds: Boolean) = extensions >= SAVES_STATE || folds || smallestWidthDp >= MIN_HEIGHT_DP

    /** True while [activity] shows as one pane of a split. */
    fun isEmbedded(activity: Activity) = ActivityEmbeddingController.getInstance(activity).isActivityEmbedded(activity)

    /** Whether [activity] shows beside a Profile, as it changes: opened, closed, or the window got too narrow for two panes. */
    fun beside(activity: Activity): Flow<Boolean> = SplitController.getInstance(activity).splitInfoList(activity).map { it.isNotEmpty() }

    private fun attributes(params: SplitAttributesCalculatorParams): SplitAttributes {
        val expand = SplitAttributes.Builder().setSplitType(SplitAttributes.SplitType.SPLIT_TYPE_EXPAND).build()
        if (!params.areDefaultConstraintsSatisfied) return expand
        val bounds = params.parentWindowMetrics.bounds
        val density = params.parentWindowMetrics.density
        val fold = params.parentWindowLayoutInfo.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull { it.isSeparating }
        val ratio = split(bounds.width() / density, bounds.height() / density, params.parentConfiguration.fontScale,
            fold?.let { if (it.orientation == FoldingFeature.Orientation.VERTICAL) (it.bounds.left - bounds.left) / density else -1f })
            ?: return expand
        return SplitAttributes.Builder().setSplitType(SplitAttributes.SplitType.ratio(ratio)).build()
    }

    /**
     * The share of a [widthDp] wide and [heightDp] tall window that the main screen takes beside a Profile, or null for one pane. [foldDp] is where a
     * separating vertical fold lies (the panes then meet there), a negative value for a horizontal one (one pane), null for none.
     */
    fun split(widthDp: Float, heightDp: Float, fontScale: Float, foldDp: Float? = null): Float? {
        if (widthDp < MIN_WIDTH_DP || heightDp < MIN_HEIGHT_DP) return null
        val paneMin = PANE_MIN_DP * maxOf(1f, fontScale)
        if (foldDp != null) {
            if (foldDp < 0) return null
            return if (foldDp >= paneMin && widthDp - foldDp >= paneMin) foldDp / widthDp else null
        }
        val list = maxOf(LIST_DP.toFloat(), 96 + paneMin)
        return if (widthDp - list >= paneMin) list / widthDp else null
    }
}
