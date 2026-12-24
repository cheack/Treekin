package app.familygem.geni.home

import android.content.Intent
import android.os.Bundle
import android.text.format.DateUtils
import android.view.Menu
import android.view.MenuInflater
import android.view.View
import androidx.appcompat.app.ActionBar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.ViewCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.familygem.Global
import app.familygem.Memory
import app.familygem.R
import app.familygem.U
import app.familygem.detail.FamilyActivity
import app.familygem.geni.Geni
import app.familygem.geni.ui.MainPhoto
import app.familygem.geni.ui.ScreenHost
import app.familygem.geni.ui.components.PersonRow
import app.familygem.geni.ui.components.PersonRowsCard
import app.familygem.geni.ui.components.SectionHeader
import app.familygem.geni.ui.initialsOf
import app.familygem.geni.ui.components.DrawerButton
import app.familygem.geni.ui.theme.TreekinColors
import app.familygem.geni.ui.theme.TreekinTheme
import app.familygem.geni.backlog.BacklogSection
import app.familygem.geni.backlog.SyncBacklog
import app.familygem.geni.sync.FeedRecord
import app.familygem.geni.sync.QueueStatus
import app.familygem.geni.ui.GeniSyncBacklogActivity
import app.familygem.main.BaseFragment
import app.familygem.main.DiagramFragment
import app.familygem.main.MainActivity
import app.familygem.geni.people.PeopleFragment
import app.familygem.profile.ProfileActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.folg.gedcom.model.Person
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import app.familygem.geni.R as GR
import timber.log.Timber

/** Treekin's first screen of a tree: upcoming birthdays and recent events of the people on this device. */
class HomeFragment : BaseFragment(R.layout.geni_home_fragment) {

    companion object {
        /** MainActivity extra: open on Tree (DiagramFragment) showing [app.familygem.Global.indi], instead of Home. */
        const val OPEN_TREE = "${app.familygem.BuildConfig.APPLICATION_ID}.openTree"

        /** The MainActivity intent of an ordinary tree opening: Home is MainActivity's default. */
        fun intent(context: android.content.Context): Intent = Intent(context, app.familygem.main.MainActivity::class.java)

        /** The MainActivity intent that shows a particular person in Tree. */
        @JvmStatic
        fun treeIntent(context: android.content.Context): Intent = intent(context).putExtra(OPEN_TREE, true)
    }

    /** [person] is null for a removal (the person left the tree); [partner] is the second partner of a wedding anniversary. */
    private data class Row(val event: FeedEvent, val person: Person?, val partner: Person?)

    private var upcoming by mutableStateOf<List<Row>>(emptyList())
    private var recent by mutableStateOf<List<Row>>(emptyList())
    private var syncText by mutableStateOf<String?>(null)
    private var attention by mutableStateOf(0)
    private var feedLoaded by mutableStateOf(false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val composeView = view.findViewById<ComposeView>(R.id.geni_home_list)
        ScreenHost.setContent(composeView) { HomeScreen() }
        // Side margins live in the list; the shared bar is outside the page; no toolbar above, so the page pads the status bar
        interfacer = ScreenHost.insets(composeView, top = { MainShell.ownsTop(requireActivity() as MainActivity, this) }) {}
        ViewCompat.requestApplyInsets(view)
        // The daily refresh often ends while this screen is open
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                Geni.downloads.finished { Global.settings.openTree }.collect { showContent() }
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val context = requireContext().applicationContext
                val queue = Geni.queueOrNull(context)
                combine(Geni.store(context).observeJobs(), queue?.status ?: MutableStateFlow(QueueStatus()),
                    Geni.uploadWaits.waits, Geni.downloads.tasks) { jobs, status, waits, downloads ->
                    SyncBacklog.build(jobs, status, waits, downloads) { queue?.waitReason(it) }
                        .filter { it.treeId == Global.settings.openTree }
                }.collect { backlog ->
                    attention = backlog.count { it.section == BacklogSection.NEEDS_ATTENTION }
                    syncText = when {
                        backlog.any { it.section == BacklogSection.NEEDS_ATTENTION } -> getString(GR.string.geni_backlog_needs_attention)
                        backlog.any { it.section == BacklogSection.WAITING } -> getString(GR.string.geni_backlog_waiting)
                        backlog.isNotEmpty() -> getString(GR.string.geni_backlog_in_progress)
                        else -> getString(GR.string.geni_home_all_synced)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag("GeniHome").w(e, "Sync state not read")
                syncText = getString(GR.string.geni_backlog_unreadable)
            }
        }
    }

    override fun onDestroyView() {
        // Nothing may keep the destroyed views: the insets callback captures the list.
        interfacer = null
        loading?.cancel()
        super.onDestroyView()
    }

    override fun updateToolbar(bar: ActionBar, menu: Menu, inflater: MenuInflater) {
        bar.title = getString(GR.string.geni_home)
    }

    /** Rebuilt at every return to Home, and when a download ends: edits and newly loaded relatives show up at once. */
    override fun onResume() {
        mayShow = true
        super.onResume()
    }

    private var loading: Job? = null

    /** Reads the sync's records off the main thread, then builds the feed from them and the tree. */
    override fun showContent() {
        val treeId = Global.settings.openTree
        val context = requireContext().applicationContext
        loading?.cancel()
        loading = viewLifecycleOwner.lifecycleScope.launch {
            val since = Instant.now().minus(RecentEvents.RECENT_DAYS + 1, ChronoUnit.DAYS).toEpochMilli()
            val (records, updates) = try {
                withContext(Dispatchers.IO) { Geni.store(context).let { it.feedRecords(treeId, since) to it.updatedOnGeni(treeId, since) } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag("GeniHome").w(e, "Feed records not read")
                emptyList<FeedRecord>() to emptyMap()
            }
            if (Global.settings.openTree == treeId) render(records, updates)
        }
    }

    private fun render(records: List<FeedRecord>, geniUpdates: Map<String, Long>) {
        val gedcom = Global.gc ?: return
        val zone = ZoneId.systemDefault()
        val now = Instant.now()
        val feed = RecentEvents.build(
            gedcom.people.orEmpty(), gedcom.families.orEmpty(), Global.settings.currentTree.settings.lifeSpan, now, zone, records,
            geniUpdates.mapValues { Instant.ofEpochMilli(it.value) }
        )
        upcoming = feed.upcoming.mapNotNull { row(gedcom, it) }
        recent = feed.recent.flatMap { (_, events) -> events.mapNotNull { row(gedcom, it) } }
        feedLoaded = true
    }

    private fun row(gedcom: org.folg.gedcom.model.Gedcom, event: FeedEvent): Row? {
        if (event.kind.isRemoval) return Row(event, null, null)
        val person = gedcom.getPerson(event.personId) ?: return null
        val partner = event.partnerId?.let { gedcom.getPerson(it) ?: return null }
        return Row(event, person, partner)
    }

    /** "Today", "Yesterday", "Tomorrow" or the localized date with the weekday, [short] in a row. */
    private fun dayText(date: LocalDate, today: LocalDate, zone: ZoneId, short: Boolean = false): String = when (date) {
        today -> getString(GR.string.geni_home_today)
        today.minusDays(1) -> getString(GR.string.geni_home_yesterday)
        today.plusDays(1) -> getString(GR.string.geni_home_tomorrow)
        else -> {
            var flags = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY
            if (short) flags = flags or DateUtils.FORMAT_ABBREV_ALL
            flags = flags or if (date.year == today.year) DateUtils.FORMAT_NO_YEAR else DateUtils.FORMAT_SHOW_YEAR
            DateUtils.formatDateTime(requireContext(), date.atStartOfDay(zone).toInstant().toEpochMilli(), flags)
        }
    }

    private fun openProfile(person: Person) {
        Memory.setLeader(person)
        startActivity(Intent(requireContext(), ProfileActivity::class.java))
    }

    private fun openFamily(familyId: String) {
        val family = Global.gc?.getFamily(familyId) ?: return
        Memory.setLeader(family)
        startActivity(Intent(requireContext(), FamilyActivity::class.java))
    }

    // The first upcoming card is amber: its portrait needs a tile that stands out from it
    private val TreekinColors.tileOnAmber get() = when {
        !isBrand -> Color(app.familygem.geni.ui.tileOn(warningContainer.toArgb(), onWarningContainer.toArgb())) // Wallpaper colors: readable initials on it
        isDark -> Color(0xFF8A5A00)
        else -> Color(0xFFF2B65A)
    }

    @Composable
    private fun HomeScreen() {
        val c = TreekinTheme.colors
        Column(modifier = Modifier.fillMaxSize().background(c.background)) {
            // No spacing of the list itself: the section headers bring their own space above and below.
            // On a tablet the content keeps a readable centered column, or on a wide window two columns under the attention banner:
            // upcoming at the start, recent changes at the end. The list still scrolls from its edges
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f)) {
                val layout = HomeColumns.layout(maxWidth.value, LocalDensity.current.fontScale, app.familygem.geni.ui.ReadableWidth.MAX_DP.toFloat())
                // Both columns need something: one column rather than half an empty screen
                val two = layout.twoColumns && upcoming.isNotEmpty() && recent.isNotEmpty()
                val side = if (two) layout.side.dp else HomeColumns.side(maxWidth.value, app.familygem.geni.ui.ReadableWidth.MAX_DP.toFloat()).dp
                LazyColumn(modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = side, top = 24.dp + app.familygem.geni.ui.LocalStatusBar.current, end = side,
                        bottom = 16.dp + app.familygem.geni.ui.LocalBottomBar.current)) {
                    item { HomeHeader(c) }
                    if (attention > 0) item { AttentionBanner(c, Modifier.padding(top = 20.dp)) }
                    if (two) item {
                        // Level section titles: the recent header's action is taller than the upcoming one
                        Row(horizontalArrangement = Arrangement.spacedBy(HomeColumns.GAP_DP.dp)) {
                            Box(Modifier.weight(1f).alignBy(FirstBaseline)) { UpcomingSection(c) }
                            Box(Modifier.weight(1f).alignBy(FirstBaseline)) { RecentSection(c) }
                        }
                    } else {
                        if (upcoming.isNotEmpty()) item { UpcomingSection(c) }
                        item { RecentSection(c) }
                    }
                }
            }
        }
    }

    @Composable
    private fun HomeHeader(c: TreekinColors) {
        val t = TreekinTheme.typography
        val title = Global.settings.currentTree.title ?: getString(GR.string.geni_home)
        // A long tree name shrinks step by step down to the title size, so that it fits in two lines without breaking a word;
        // still too long at the smallest size, it ends with an ellipsis. Hidden until the size is settled, so no step shows
        var style by remember(title) { mutableStateOf(t.display) }
        var settled by remember(title) { mutableStateOf(false) }
        val density = LocalDensity.current
        val line = with(density) { style.lineHeight.toDp() }
        // The buttons stay level with the first line
        val buttonTop = ((line - 48.dp) / 2).coerceAtLeast(0.dp)
        val titleTop = ((48.dp - line) / 2).coerceAtLeast(0.dp)
        Row(verticalAlignment = Alignment.Top) {
            val openMenu = remember { MainShell.drawerAction(requireActivity() as MainActivity, this@HomeFragment) }
            if (openMenu != null) DrawerButton(openMenu, Modifier.padding(top = buttonTop))
            Column(modifier = Modifier.weight(1f).offset(x = if (openMenu != null) (-8).dp else 0.dp).padding(top = titleTop)) {
                Text(title, color = c.onBackground, style = style, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.drawWithContent { if (settled) drawContent() },
                    onTextLayout = { layout ->
                        val tooBig = layout.hasVisualOverflow || (0 until layout.lineCount - 1).any { i ->
                            // A line that ends inside a word: the word is wider than the line
                            val end = layout.getLineEnd(i)
                            end in 1 until title.length && title[end - 1].isLetterOrDigit() && title[end].isLetterOrDigit()
                        }
                        if (tooBig && style.fontSize > t.title.fontSize) {
                            val size = (style.fontSize.value - 2f).coerceAtLeast(t.title.fontSize.value)
                            style = style.copy(fontSize = size.sp, lineHeight = (size * t.display.lineHeight.value / t.display.fontSize.value).sp)
                        } else settled = true
                    })
            }
            Surface(shape = CircleShape, color = c.container, modifier = Modifier.padding(top = buttonTop).size(48.dp).clickable(
                onClickLabel = getString(GR.string.geni_home_search)) {
                (requireActivity() as MainActivity).showFragment(PeopleFragment.withSearchFocus())
            }) {
                Icon(Icons.Default.Search, contentDescription = getString(GR.string.geni_home_search),
                    tint = c.onBackground, modifier = Modifier.padding(13.dp))
            }
        }
    }

    @Composable
    private fun AttentionBanner(c: TreekinColors, modifier: Modifier) {
        val t = TreekinTheme.typography
        Surface(shape = RoundedCornerShape(24.dp), color = c.warningContainer, contentColor = c.onWarningContainer, modifier = modifier.fillMaxWidth().clickable {
            startActivity(Intent(requireContext(), GeniSyncBacklogActivity::class.java))
        }) {
            Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(painterResource(GR.drawable.geni_attention), null)
                Column(modifier = Modifier.weight(1f)) {
                    Text(resources.getQuantityString(GR.plurals.geni_home_attention, attention, attention), style = t.bodyStrong)
                    Text(getString(GR.string.geni_home_attention_hint), style = t.supporting)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
            }
        }
    }

    @Composable
    private fun UpcomingCard(c: TreekinColors, row: Row, first: Boolean) {
        val t = TreekinTheme.typography
        val background = if (first) c.warningContainer else c.container
        val foreground = if (first) c.onWarningContainer else c.onBackground
        // Large text: the name may take a second line, and every card is as tall as its contents need (never under the design's
        // 208 dp) so that they keep one height: padding, portrait, the gaps, the name, a two-line date and the age, measured
        val density = LocalDensity.current
        val twoLines = density.fontScale >= 1.3f
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val height = remember(density, t, twoLines) {
            with(density) {
                fun lines(text: String, style: androidx.compose.ui.text.TextStyle) = measurer.measure(text, style).size.height.toDp()
                maxOf(208.dp, 32.dp + 56.dp + 32.dp + lines(if (twoLines) "A\nA" else "A", t.bodyStrong) + lines("A\nA", t.supporting) + lines("0", t.title))
            }
        }
        Surface(shape = RoundedCornerShape(28.dp), color = background, contentColor = foreground,
            modifier = Modifier.size(173.dp, height).clickable { open(row) }) { // One size for all cards (the design width), tall enough for a two-line date such as a wedding anniversary
            Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Avatar(c, row, 56.dp, RoundedCornerShape(18.dp), first)
                Text(names(row), style = t.bodyStrong, maxLines = if (twoLines) 2 else 1, overflow = TextOverflow.Ellipsis)
                Text(dayText(row.event.date, LocalDate.now(), ZoneId.systemDefault(), true) + " · " + kindText(row), style = t.supporting,
                    color = if (first) c.onWarningContainer else c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.weight(1f))
                Text(row.event.years.toString(), style = t.title)
            }
        }
    }

    @Composable
    private fun UpcomingSection(c: TreekinColors) {
        Column {
            SectionHeader(getString(GR.string.geni_home_upcoming))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(upcoming) { index, row -> UpcomingCard(c, row, index == 0) }
            }
        }
    }

    @Composable
    private fun RecentSection(c: TreekinColors) {
        Column {
            val status = syncText
            SectionHeader(getString(GR.string.geni_home_recent), actionLabel = status,
                actionIcon = if (attention > 0) painterResource(GR.drawable.geni_attention) else rememberVectorPainter(Icons.Default.Check),
                onAction = if (status != null) ({ startActivity(Intent(requireContext(), GeniSyncBacklogActivity::class.java)) }) else null)
            if (feedLoaded && recent.isEmpty() && upcoming.isEmpty()) {
                Text(getString(GR.string.geni_home_empty), color = c.onSurfaceVariant, style = TreekinTheme.typography.body, modifier = Modifier.padding(vertical = 32.dp))
            } else if (recent.isNotEmpty()) {
                PersonRowsCard {
                    recent.forEach { row ->
                        PersonRow(names(row), row.person?.id ?: row.event.personId, details = kindText(row),
                            trailing = dayText(row.event.date, LocalDate.now(), ZoneId.systemDefault(), true), photo = { MainPhoto(row.person) },
                            // Whole names and events: a person who left the tree has no profile to open and read them in
                            onClick = if (row.person != null) ({ open(row) }) else null, lines = Int.MAX_VALUE)
                    }
                }
            }
        }
    }

    /** The portrait of an upcoming card: a rounded tile in the portrait colors (amber on the first card) under the person's main photo. */
    @Composable
    private fun Avatar(c: TreekinColors, row: Row, size: Dp, shape: Shape, onAmber: Boolean = false) {
        val person = row.person
        val name = person?.let { U.properName(it) } ?: row.event.name ?: ""
        val tile = if (onAmber) c.tileOnAmber else c.portraits[(person?.id ?: row.event.personId).hashCode().mod(c.portraits.size)]
        Box(modifier = Modifier.size(size).clip(shape).background(tile), contentAlignment = Alignment.Center) {
            val initials = initialsOf(name)
            if (initials != null) Text(initials, color = c.portraitText, fontSize = (size.value * 0.34f).sp, fontWeight = FontWeight.Bold, maxLines = 1)
            else Icon(Icons.Default.Person, null, tint = c.portraitText, modifier = Modifier.size(size * 0.6f))
            MainPhoto(person)
        }
    }

    private fun names(row: Row): String {
        val name = row.person?.let { U.properName(it) } ?: row.event.name ?: row.event.personId
        return row.partner?.let { "$name & ${U.properName(it)}" } ?: name
    }

    /** What happened, in words. */
    private fun kindText(row: Row): String {
        val event = row.event
        val years = event.years
        val upcoming = event.date.isAfter(LocalDate.now().minusDays(1)) && row in this.upcoming
        return when (event.kind) {
            FeedEvent.Kind.BIRTHDAY -> if (upcoming) resources.getQuantityString(GR.plurals.geni_home_turns, years, years)
                else getString(GR.string.geni_home_birthday) + " · " + resources.getQuantityString(GR.plurals.geni_home_turned, years, years)
            FeedEvent.Kind.WEDDING_ANNIVERSARY -> resources.getQuantityString(GR.plurals.geni_home_wedding_years, years, years)
            FeedEvent.Kind.MEMORIAL -> resources.getQuantityString(GR.plurals.geni_home_memorial_years, years, years)
            FeedEvent.Kind.PROFILE_ADDED -> getString(GR.string.geni_home_profile_added)
            FeedEvent.Kind.LOCAL_ONLY_RELATION -> getString(GR.string.geni_home_local_only_relation)
            FeedEvent.Kind.PROFILE_UPDATED -> getString(GR.string.geni_home_profile_updated)
            FeedEvent.Kind.KEPT_ON_DEVICE -> getString(GR.string.geni_home_kept_on_device)
            FeedEvent.Kind.PHOTO_KEPT -> getString(GR.string.geni_home_photo_kept)
            FeedEvent.Kind.GONE_ON_GENI -> getString(GR.string.geni_home_gone_on_geni)
            FeedEvent.Kind.DELETED_ON_GENI -> getString(GR.string.geni_home_deleted_on_geni)
            FeedEvent.Kind.REMOVED_FROM_DEVICE -> getString(GR.string.geni_home_removed_from_device)
        }
    }

    /** A wedding anniversary opens the couple's family, the other events the person. */
    private fun open(row: Row) {
        val person = row.person ?: return // Nothing to open: the person left the tree
        row.event.familyId?.let { openFamily(it) } ?: openProfile(person)
    }
}
