package app.familygem.geni.home

import android.content.Intent
import android.os.Bundle
import android.text.format.DateUtils
import android.util.Log
import android.view.Menu
import android.view.MenuInflater
import android.view.View
import android.widget.ImageView
import androidx.appcompat.app.ActionBar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.em
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.ViewCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import app.familygem.Global
import app.familygem.Memory
import app.familygem.R
import app.familygem.U
import app.familygem.detail.FamilyActivity
import app.familygem.geni.Geni
import app.familygem.geni.backlog.BacklogSection
import app.familygem.geni.backlog.SyncBacklog
import app.familygem.geni.sync.FeedRecord
import app.familygem.geni.sync.QueueStatus
import app.familygem.geni.ui.GeniLoginActivity
import app.familygem.geni.ui.GeniSyncBacklogActivity
import app.familygem.main.BaseFragment
import app.familygem.main.DiagramFragment
import app.familygem.main.MainActivity
import app.familygem.main.PersonsFragment
import app.familygem.profile.ProfileActivity
import app.familygem.util.FileUtil
import app.familygem.util.sex
import com.bumptech.glide.Glide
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
        composeView.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        val night = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        composeView.setBackgroundColor((if (night) darkColors else lightColors).background.toArgb()) // Behind the inset padding too
        composeView.setContent { HomeTheme { HomeScreen() } }
        interfacer = { insets -> composeView.updatePadding(insets.left, 0, insets.right, insets.bottom) } // Side margins live in the list, so the bottom bar spans the full width
        ViewCompat.requestApplyInsets(view)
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
                Log.w("GeniHome", "Sync state not read", e)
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

    /** Rebuilt at every return to Home: edits and newly loaded relatives show up at once. */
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
            val records = try {
                withContext(Dispatchers.IO) { Geni.store(context).feedRecords(treeId, since) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("GeniHome", "Feed records not read", e)
                emptyList()
            }
            if (Global.settings.openTree == treeId) render(records)
        }
    }

    private fun render(records: List<FeedRecord>) {
        val gedcom = Global.gc ?: return
        val zone = ZoneId.systemDefault()
        val now = Instant.now()
        val feed = RecentEvents.build(
            gedcom.people.orEmpty(), gedcom.families.orEmpty(), Global.settings.currentTree.settings.lifeSpan, now, zone, records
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

    /** The person's main photo; without one the image stays hidden and the initials tile behind it shows. */
    private fun showPhoto(image: ImageView, person: Person?) {
        // A recycled row may still be loading another person's photo, or running the fallback of a failed load
        (image.getTag(R.id.tag_job) as? Job)?.cancel()
        image.setTag(R.id.tag_job, null)
        Glide.with(image).clear(image)
        image.setImageDrawable(null)
        if (person == null) {
            image.visibility = View.GONE
            return
        }
        FileUtil.showMainMedia(person, image)
    }

    // Colors of the Home mockup (light and dark)
    private class HomeColors(
        val background: Color, val onBackground: Color, val variant: Color, val primary: Color,
        val container: Color, val card: Color, val amber: Color, val onAmber: Color, val accent: Color,
        val tiles: List<Color>, val tileOnAmber: Color, val onTile: Color
    )

    private val lightColors = HomeColors(Color(0xFFF6F8F3), Color(0xFF191D19), Color(0xFF414941), Color(0xFF2E6A3F),
        Color(0xFFE8EEE4), Color.White, Color(0xFFFFDDB0), Color(0xFF2A1800), Color(0xFFB7F0C0),
        listOf(Color(0xFFB7F0C0), Color(0xFFFFDDB0), Color(0xFFDCE5F5), Color(0xFFC9D8BE)), Color(0xFFF2B65A), Color(0xFF191D19))
    private val darkColors = HomeColors(Color(0xFF101410), Color(0xFFE1E4DD), Color(0xFFC1C9BE), Color(0xFF9CDDAA),
        Color(0xFF232B25), Color(0xFF1A211C), Color(0xFF5A3A00), Color(0xFFFFDDB0), Color(0xFF14522C),
        listOf(Color(0xFF14522C), Color(0xFF5A3A00), Color(0xFF26364D), Color(0xFF2F3B31)), Color(0xFF8A5A00), Color(0xFFE1E4DD))

    @Composable
    private fun HomeTheme(content: @Composable () -> Unit) {
        val colors = if (isSystemInDarkTheme()) darkColors else lightColors
        val scheme = if (isSystemInDarkTheme()) darkColorScheme(primary = colors.primary, secondaryContainer = colors.accent,
            surface = colors.background, onSurface = colors.onBackground)
        else lightColorScheme(primary = colors.primary, secondaryContainer = colors.accent, surface = colors.background, onSurface = colors.onBackground)
        // The design uses plain letter spacing and a 1.2 line height, not the Material body defaults
        MaterialTheme(colorScheme = scheme) { ProvideTextStyle(TextStyle(letterSpacing = 0.sp, lineHeight = 1.2.em)) { content() } }
    }

    private val colors @Composable get() = if (isSystemInDarkTheme()) darkColors else lightColors

    @Composable
    private fun HomeScreen() {
        val c = colors
        Column(modifier = Modifier.fillMaxSize().background(c.background)) {
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(20.dp),
                contentPadding = PaddingValues(start = 16.dp, top = 24.dp, end = 16.dp, bottom = 16.dp)) {
                item { HomeHeader(c) }
                if (attention > 0) item { AttentionBanner(c) }
                if (upcoming.isNotEmpty()) item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(getString(GR.string.geni_home_upcoming), color = c.onBackground,
                            fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            itemsIndexed(upcoming) { index, row -> UpcomingCard(c, row, index == 0) }
                        }
                    }
                }
                item { RecentSection(c) }
            }
            HomeNavigation(c)
        }
    }

    @Composable
    private fun HomeHeader(c: HomeColors) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                val today = remember {
                    DateUtils.formatDateTime(requireContext(), System.currentTimeMillis(),
                        DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_YEAR)
                }
                Text(today, color = c.variant, fontSize = 14.sp)
                Text(Global.settings.currentTree.title ?: getString(GR.string.geni_home), color = c.onBackground,
                    fontSize = 34.sp, lineHeight = 1.2.em, letterSpacing = (-0.5).sp, fontWeight = FontWeight(750))
            }
            Surface(shape = CircleShape, color = c.container, modifier = Modifier.size(48.dp).clickable(
                onClickLabel = getString(GR.string.geni_home_search)) {
                (requireActivity() as MainActivity).showFragment(PersonsFragment())
            }) {
                Icon(Icons.Default.Search, contentDescription = getString(GR.string.geni_home_search),
                    tint = c.onBackground, modifier = Modifier.padding(13.dp))
            }
        }
    }

    @Composable
    private fun AttentionBanner(c: HomeColors) {
        Surface(shape = RoundedCornerShape(24.dp), color = c.amber, contentColor = c.onAmber, modifier = Modifier.fillMaxWidth().clickable {
            startActivity(Intent(requireContext(), GeniSyncBacklogActivity::class.java))
        }) {
            Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(painterResource(GR.drawable.geni_attention), null)
                Column(modifier = Modifier.weight(1f)) {
                    Text(resources.getQuantityString(GR.plurals.geni_home_attention, attention, attention), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(getString(GR.string.geni_home_attention_hint), fontSize = 14.sp)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
            }
        }
    }

    @Composable
    private fun UpcomingCard(c: HomeColors, row: Row, first: Boolean) {
        val background = if (first) c.amber else c.container
        val foreground = if (first) c.onAmber else c.onBackground
        Surface(shape = RoundedCornerShape(28.dp), color = background, contentColor = foreground,
            modifier = Modifier.size(173.dp, 208.dp).clickable { open(row) }) { // One size for all cards (the design width), tall enough for a two-line date such as a wedding anniversary
            Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Avatar(c, row, 56.dp, RoundedCornerShape(18.dp), first)
                Text(names(row), fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(dayText(row.event.date, LocalDate.now(), ZoneId.systemDefault(), true) + " · " + kindText(row), fontSize = 14.sp, color = if (first) c.onAmber else c.variant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.weight(1f))
                Text(row.event.years.toString(), fontSize = 28.sp, lineHeight = 28.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }

    @Composable
    private fun RecentSection(c: HomeColors) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(getString(GR.string.geni_home_recent), color = c.onBackground, modifier = Modifier.weight(1f),
                    fontSize = 18.sp, fontWeight = FontWeight.Bold)
                syncText?.let { status ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.clickable { startActivity(Intent(requireContext(), GeniSyncBacklogActivity::class.java)) }) {
                        Icon(if (attention > 0) painterResource(GR.drawable.geni_attention) else rememberVectorPainter(Icons.Default.Check), null, tint = c.primary, modifier = Modifier.size(15.dp))
                        Text(status, color = c.primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (feedLoaded && recent.isEmpty() && upcoming.isEmpty()) {
                Text(getString(GR.string.geni_home_empty), color = c.variant, modifier = Modifier.padding(vertical = 32.dp))
            } else if (recent.isNotEmpty()) {
                Surface(shape = RoundedCornerShape(28.dp), color = c.card, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        recent.forEach { RecentRow(c, it) }
                    }
                }
            }
        }
    }

    @Composable
    private fun RecentRow(c: HomeColors, row: Row) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).clickable(enabled = row.person != null) { open(row) }.padding(10.dp)) {
            Avatar(c, row, 48.dp, CircleShape)
            Column(modifier = Modifier.weight(1f)) {
                Text(names(row), color = c.onBackground, fontSize = 16.sp, fontWeight = FontWeight(650))
                Text(kindText(row), color = c.variant, fontSize = 14.sp)
            }
            Text(dayText(row.event.date, LocalDate.now(), ZoneId.systemDefault(), true), color = c.variant,
                fontSize = 13.sp)
        }
    }

    /** The person's main photo over a tile with their initials, which shows when there is no photo (the design's monogram). */
    @Composable
    private fun Avatar(c: HomeColors, row: Row, size: Dp, shape: Shape, onAmber: Boolean = false) {
        val person = row.person
        val name = person?.let { U.properName(it) } ?: row.event.name ?: ""
        val tile = if (onAmber) c.tileOnAmber else c.tiles[(person?.id ?: row.event.personId).hashCode().mod(c.tiles.size)]
        Box(modifier = Modifier.size(size).clip(shape).background(tile), contentAlignment = Alignment.Center) {
            Text(initials(name), color = c.onTile, fontSize = (size.value * 0.34f).sp, fontWeight = FontWeight.Bold, maxLines = 1)
            val shown = remember { arrayOf<String?>(null) } // What the image shows: sync status changes recompose rows, a photo must not flicker for that
            AndroidView(modifier = Modifier.fillMaxSize(), factory = { context ->
                ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
            }, update = { image ->
                val key = person?.let { it.id + "|" + FileUtil.selectMainMedia(it)?.media?.file }
                if (key == null || key != shown[0]) {
                    shown[0] = key
                    showPhoto(image, person)
                }
            })
        }
    }

    private fun initials(name: String): String =
        name.split(' ').filter { it.isNotEmpty() && it[0].isLetterOrDigit() && '[' !in it && ']' !in it }.let { words ->
            when {
                words.isEmpty() -> "?"
                words.size == 1 -> words[0].take(1)
                else -> "" + words.first()[0] + words.last()[0]
            }
        }.uppercase()

    @Composable
    private fun HomeNavigation(c: HomeColors) {
        NavigationBar(containerColor = if (isSystemInDarkTheme()) Color(0xFF1D211D) else c.container) { // Bar color from the design
            val navigationColors = NavigationBarItemDefaults.colors(indicatorColor = c.accent, selectedIconColor = c.onBackground,
                selectedTextColor = c.onBackground, unselectedIconColor = c.variant, unselectedTextColor = c.variant)
            NavigationBarItem(selected = true, onClick = {}, icon = { Icon(painterResource(GR.drawable.geni_nav_home), null) },
                label = { Text(getString(GR.string.geni_home), fontSize = 12.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Bold) }, colors = navigationColors)
            NavigationBarItem(selected = false, onClick = { (requireActivity() as MainActivity).showFragment(DiagramFragment()) },
                icon = { Icon(painterResource(GR.drawable.geni_nav_tree), null) }, label = { Text(getString(GR.string.geni_home_nav_tree), fontSize = 12.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Medium) }, colors = navigationColors)
            NavigationBarItem(selected = false, onClick = { (requireActivity() as MainActivity).showFragment(PersonsFragment()) },
                icon = { Icon(painterResource(GR.drawable.geni_nav_people), null) }, label = { Text(getString(GR.string.geni_home_nav_people), fontSize = 12.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Medium) }, colors = navigationColors)
            NavigationBarItem(selected = false, onClick = { startActivity(Intent(requireContext(), GeniLoginActivity::class.java)) },
                icon = { Icon(painterResource(GR.drawable.geni_nav_account), null) }, label = { Text(getString(GR.string.geni_home_nav_account), fontSize = 12.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Medium) }, colors = navigationColors)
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
            FeedEvent.Kind.PROFILE_UPDATED -> getString(GR.string.geni_home_profile_updated)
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
