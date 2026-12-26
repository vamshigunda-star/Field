package com.vamshi.field.ui.dashboard

import com.vamshi.field.ui.dashboard.components.QuickActionGlyph
import com.vamshi.field.ui.dashboard.components.QuickAction
import androidx.compose.material.icons.filled.SportsGymnastics
import androidx.compose.material.icons.filled.SportsHandball
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import com.vamshi.field.ui.theme.primaryText
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Recommend
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.vamshi.field.domain.model.reports.ordinal
import com.vamshi.field.domain.model.standards.RadarAxis
import com.vamshi.field.domain.model.testing.TestingEvent
import com.vamshi.field.domain.usecase.reports.AthleteRadarPreview
import com.vamshi.field.domain.usecase.reports.HomeInsights
import com.vamshi.field.domain.usecase.reports.LeaderboardPreview
import com.vamshi.field.domain.usecase.reports.LeaderboardPreviewEntry
import com.vamshi.field.domain.usecase.testing.RadarAxisScore
import com.vamshi.field.ui.dashboard.components.HomeHeader
import com.vamshi.field.ui.dashboard.components.GettingStartedCard
import com.vamshi.field.ui.theme.*
import com.vamshi.field.ui.tour.LocalTourController
import com.vamshi.field.ui.tour.TourDemoIds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import com.vamshi.field.ui.tour.TourStep
import com.vamshi.field.ui.tour.TourTargetId
import com.vamshi.field.ui.tour.TourWelcomeDialog
import com.vamshi.field.ui.tour.tourTarget
import com.vamshi.field.ui.util.countOf
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin


@Composable
fun DashboardScreen(
    modifier: Modifier = Modifier,
    onNavigateToRoster: () -> Unit,
    onNavigateToTestLibrary: () -> Unit,
    onNavigateToRecommendations: () -> Unit,
    onNavigateToCreateEvent: () -> Unit,
    onNavigateToQuickTest: () -> Unit,
    onNavigateToIndividualTest: () -> Unit,
    onNavigateToLeaderboard: (eventId: String, groupId: String, mode: String) -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToHowToUse: () -> Unit,
    onNavigateToHistory: () -> Unit = {},
    onNavigateToAthleteStats: (athleteId: String) -> Unit = {},
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val tourController = LocalTourController.current
    val tourActive = tourController?.state?.isActive == true
    val startTour: () -> Unit = {
        viewModel.onAction(DashboardAction.OnStartTour)
        tourController?.requestStart()
    }

    // Every start, here or a replay from How to use Field or Settings, goes through a request: it
    // turns sample data back on (MainActivity) if the coach hid it. Wait for the sample squad to
    // reach the lists before resolving the targets, or the tour would fall back to a real group
    // and practise on real athletes. The timeout covers an install whose samples were deleted
    // before they were locked.
    LaunchedEffect(tourController?.isStartRequested, uiState.isLoading) {
        val controller = tourController ?: return@LaunchedEffect
        if (!controller.isStartRequested || uiState.isLoading) return@LaunchedEffect
        withTimeoutOrNull(TOUR_SAMPLE_WAIT_MS) {
            snapshotFlow { uiState.tourDemoTargets.groupId }.first { it == TourDemoIds.GROUP }
        }
        controller.start(uiState.tourDemoTargets)
    }

    DashboardContent(
        modifier = modifier,
        uiState = uiState,
        onNavigateToRoster = onNavigateToRoster,
        onNavigateToTestLibrary = onNavigateToTestLibrary,
        tourStep = tourController?.state?.takeIf { it.isActive }?.currentStep,
        onStartTour = startTour,
        onAction = {
            when (it) {
                DashboardAction.OnCreateEventClick -> when {
                    // Tour: the tour opens Create Event with the practice group and name filled in.
                    tourController?.onTargetTapped(TourTargetId.HOME_GROUP_TESTING_CARD) == true -> Unit
                    tourActive -> Unit
                    else -> onNavigateToCreateEvent()
                }
                DashboardAction.OnStartTour -> startTour()
                DashboardAction.OnQuickTestClick -> onNavigateToQuickTest()
                DashboardAction.OnIndividualTestClick -> onNavigateToIndividualTest()
                DashboardAction.OnRosterClick -> onNavigateToRoster()
                DashboardAction.OnTestLibraryClick -> onNavigateToTestLibrary()
                DashboardAction.OnRecommendationsClick -> onNavigateToRecommendations()
                is DashboardAction.OnPickLeaderboardEvent ->
                    onNavigateToLeaderboard(it.eventId, it.groupId, "event")
                DashboardAction.OnSettingsClick -> onNavigateToSettings()
                DashboardAction.OnHowToUseClick -> onNavigateToHowToUse()
                DashboardAction.OnHistoryClick -> onNavigateToHistory()
                is DashboardAction.OnOpenAthleteClick -> onNavigateToAthleteStats(it.athleteId)
                else -> viewModel.onAction(it)
            }
        }
    )

    if (uiState.showTourWelcomePrompt && !uiState.isLoading && !tourActive) {
        TourWelcomeDialog(
            coachFirstName = uiState.coachFirstName,
            onStartTour = startTour,
            onSkip = { viewModel.onAction(DashboardAction.OnDismissTourPrompt) }
        )
    }
}

/**
 * Home, grouped by what the coach is doing (design.md §15.9):
 *  - **Testing**: a large, lively group-session card, then Individual and Quick test side by side.
 *  - **Insights**: a podium of the latest group session's top three, and one athlete's radar.
 *  - **Quick Actions**: Roster, Tests Library, Recommendations, History.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardContent(
    modifier: Modifier = Modifier,
    uiState: DashboardUiState,
    onNavigateToRoster: () -> Unit = {},
    onNavigateToTestLibrary: () -> Unit = {},
    /** The running tour's step, or null; Home scrolls Group Testing into view for step 3. */
    tourStep: TourStep? = null,
    onStartTour: (() -> Unit)? = null,
    onAction: (DashboardAction) -> Unit
) {
    // The guide link is for coaches still setting up; it steps aside once there's a roster and a session.
    val showHowToUse = uiState.isLoading || uiState.activeAthletes == 0 || uiState.scheduledTestCount == 0
    val gridState = rememberLazyGridState()
    // Index of the "Testing" header: greeting, then the optional guide link and checklist.
    val testingHeaderIndex = 1 + (if (showHowToUse) 1 else 0) + (if (!uiState.isGettingStartedDismissed) 1 else 0)
    LaunchedEffect(tourStep) {
        // To the header, so the Group Testing card sits just below it with room for the tour card.
        if (tourStep == TourStep.TAP_GROUP_TESTING) gridState.animateScrollToItem(testingHeaderIndex)
    }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { paddingValues ->
          BoxWithConstraints(Modifier.fillMaxSize().padding(paddingValues)) {
            // On tablets Home is one centred column as wide as the header (720dp), so cards
            // don't stretch across the screen; the margins are padding, so they still scroll.
            val side = maxOf(16.dp, (maxWidth - HomeMaxWidth) / 2)
            val quickActionColumns = if (maxWidth - side * 2 >= 600.dp) 4 else 2
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(quickActionColumns),
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
                contentPadding = PaddingValues(horizontal = side, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // The Field header and the greeting, in one illustrated banner (design.md §15).
                item(span = { GridItemSpan(maxLineSpan) }, key = "greeting") {
                    HomeHeader(
                        coachFirstName = uiState.coachFirstName,
                        athleteCount = uiState.activeAthletes,
                        eventCount = uiState.scheduledTestCount,
                        onSettingsClick = { onAction(DashboardAction.OnSettingsClick) }
                    )
                }

                if (showHowToUse) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "how_to_use") {
                        HowToUseEntry(onClick = { onAction(DashboardAction.OnHowToUseClick) })
                    }
                }

                if (!uiState.isGettingStartedDismissed) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "getting_started") {
                        GettingStartedCard(
                            activeAthletes = uiState.activeAthletes,
                            scheduledTestCount = uiState.scheduledTestCount,
                            onNavigateToRoster = onNavigateToRoster,
                            onNavigateToTestLibrary = onNavigateToTestLibrary,
                            onNavigateToCreateEvent = { onAction(DashboardAction.OnCreateEventClick) },
                            onDismiss = { onAction(DashboardAction.OnDismissGettingStarted) },
                            onStartTour = onStartTour
                        )
                    }
                }

                // ── Testing ────────────────────────────────────────────────────────────
                item(span = { GridItemSpan(maxLineSpan) }, key = "testing_header") {
                    SectionHeader("Testing", modifier = Modifier.padding(top = 8.dp))
                }
                item(span = { GridItemSpan(maxLineSpan) }, key = "group_hero") {
                    GroupTestingHeroCard(
                        onClick = { onAction(DashboardAction.OnCreateEventClick) },
                        modifier = Modifier.tourTarget(TourTargetId.HOME_GROUP_TESTING_CARD)
                    )
                }
                item(span = { GridItemSpan(maxLineSpan) }, key = "solo_tests") {
                    Row(
                        modifier = Modifier.height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TestModeCard(
                            title = "Individual Test",
                            subtitle = "One athlete, with norms",
                            icon = Icons.Default.Person,
                            tint = SportBlue,
                            tileColor = BlueIconBg,
                            onClick = { onAction(DashboardAction.OnIndividualTestClick) },
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                        TestModeCard(
                            title = "Quick Test",
                            subtitle = "No roster needed",
                            icon = Icons.Default.Bolt,
                            tint = SportOrange,
                            tileColor = PeachIconBg,
                            onClick = { onAction(DashboardAction.OnQuickTestClick) },
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                }

                // ── Insights ───────────────────────────────────────────────────────────
                item(span = { GridItemSpan(maxLineSpan) }, key = "insights_header") {
                    SectionHeader("Insights", modifier = Modifier.padding(top = 8.dp))
                }
                item(span = { GridItemSpan(maxLineSpan) }, key = "insights") {
                    InsightsRow(
                        insights = uiState.insights,
                        isLoading = uiState.isInsightsLoading,
                        onLeaderboardClick = { board ->
                            onAction(DashboardAction.OnPickLeaderboardEvent(board.eventId, board.groupId))
                        },
                        onAthleteClick = { athleteId -> onAction(DashboardAction.OnOpenAthleteClick(athleteId)) }
                    )
                }

                // ── Quick Actions ──────────────────────────────────────────────────────
                item(span = { GridItemSpan(maxLineSpan) }, key = "quick_header") {
                    SectionHeader("Quick Actions", modifier = Modifier.padding(top = 8.dp))
                }
                item(key = "qa_roster") {
                    QuickActionCard(
                        action = QuickAction.ROSTER,
                        label = "Roster",
                        tint = SportBlue,
                        iconBg = BlueIconBg,
                        onClick = { onAction(DashboardAction.OnRosterClick) }
                    )
                }
                item(key = "qa_tests") {
                    QuickActionCard(
                        action = QuickAction.TESTS_LIBRARY,
                        label = "Tests Library",
                        tint = SportOrange,
                        iconBg = PeachIconBg,
                        onClick = { onAction(DashboardAction.OnTestLibraryClick) }
                    )
                }
                item(key = "qa_recommendations") {
                    QuickActionCard(
                        action = QuickAction.RECOMMENDATIONS,
                        label = "Recommendations",
                        tint = SportOrange,
                        iconBg = PeachIconBg,
                        onClick = { onAction(DashboardAction.OnRecommendationsClick) }
                    )
                }
                item(key = "qa_history") {
                    QuickActionCard(
                        action = QuickAction.HISTORY,
                        label = "History",
                        tint = SportBlue,
                        iconBg = BlueIconBg,
                        onClick = { onAction(DashboardAction.OnHistoryClick) }
                    )
                }
            }
          }
        }
    }
}

/** Home's widest content column, matching the header's cap in [HomeHeader]. */
private val HomeMaxWidth = 720.dp

@Composable
private fun SectionHeader(title: String, modifier: Modifier = Modifier) {
    Text(
        title,
        // titleLarge (22sp): the cards beneath carry 24sp titles, so a 16sp header read as small.
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier.semantics { heading() }
    )
}

/** Quiet link to the "How to use Field" help page. Always available; never auto-opens. */
@Composable
private fun HowToUseEntry(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClickLabel = "Open How to use Field", onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.AutoMirrored.Filled.HelpOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                    append("New to Field? ")
                }
                withStyle(SpanStyle(color = MaterialTheme.colorScheme.primaryText, fontWeight = FontWeight.SemiBold)) {
                    append("Start here")
                }
            },
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Icon(
            Icons.Default.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}


// ---------------------------------------------------------------------------------------------
// Testing
// ---------------------------------------------------------------------------------------------

/**
 * The most prominent card on Home, drawn like a sticker: a flat orange face with a darker rim
 * and a thick bottom lip, oval track lanes in the top-right, an illustrated stopwatch and
 * whistle with sparkles, a small runner, and a white Start pill with its own lip.
 * The same rim-and-lip treatment is used by the Insights cards ([InsightCard]).
 * The face is SportOrange (#CC4B00), dark enough for white body text (about 4.6:1).
 */
@Composable
private fun GroupTestingHeroCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(24.dp)
    val face = SportOrange
    val rim = lerp(SportOrange, Color.Black, 0.31f)

    // The lip: a darker copy of the shape peeking out under the face.
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(rim, shape)
            .clip(shape)
            .clickable(onClickLabel = "Start a group testing session", onClick = onClick)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp)
                .border(2.dp, rim, shape)
                .clip(shape)
                .background(face)
        ) {
            TrackLanes(modifier = Modifier.matchParentSize())
            // The art scales with the card instead of being a fixed 150dp block: on a 360dp phone
            // the fixed block sat over "Testing". The text keeps clear of it (artGutter) and the
            // title steps its size down rather than running underneath.
            val artWidth = (maxWidth * 0.40f).coerceIn(104.dp, 150.dp)
            // Art is inset 10dp from the edge and the text 20dp, so this leaves a 6dp gap.
            val artGutter = artWidth - 4.dp
            HeroIllustration(
                width = artWidth,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 10.dp, end = 10.dp)
            )
            Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 18.dp)) {
                val titleStyle = MaterialTheme.typography.headlineSmall
                Text(
                    "Group Testing",
                    style = titleStyle,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = titleStyle.fontSize),
                    modifier = Modifier.padding(end = artGutter)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Launch a live testing session",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White,
                    modifier = Modifier.padding(end = artGutter)
                )
                Spacer(Modifier.height(22.dp))
                StartSessionButton(lip = rim, onClick = onClick)
            }
        }
    }
}

@Composable
private fun StartSessionButton(lip: Color, onClick: () -> Unit) {
    val pill = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(lip.copy(alpha = 0.55f), pill)
    ) {
        Surface(
            onClick = onClick,
            shape = pill,
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp)
                .heightIn(min = 56.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 16.dp)
            ) {
                Text(
                    "Start Session",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            }
        }
    }
}

private val HeroCream = Color(0xFFFFF1E6)
private val HeroSpark = Color(0xFFFFD54F)

/** Oval running-track lanes from the top-right corner, with lane dashes. Decorative only. */
@Composable
private fun TrackLanes(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val line = Color.White.copy(alpha = 0.22f)
        val stroke = Stroke(width = 2.dp.toPx())
        val gap = 18.dp.toPx()
        // Ovals centred off the right edge, so only their left curves cross the card.
        val cx = size.width * 1.02f
        val cy = size.height * 0.22f
        for (i in 0 until 5) {
            val rx = size.width * 0.30f + gap * i
            val ry = size.height * 0.55f + gap * i
            drawOval(
                color = line,
                topLeft = Offset(cx - rx, cy - ry),
                size = Size(rx * 2, ry * 2),
                style = stroke
            )
        }
        // Dashes painted along the middle lane.
        val rx = size.width * 0.30f + gap * 1.5f
        val ry = size.height * 0.55f + gap * 1.5f
        for (k in 0 until 6) {
            val t = PI * (0.62 + k * 0.09)
            val p = Offset(cx + (rx * cos(t)).toFloat(), cy + (ry * sin(t)).toFloat())
            drawCircle(Color.White.copy(alpha = 0.30f), 1.6.dp.toPx(), p)
        }
    }
}

/**
 * A cream stopwatch and whistle with dark outlines, three athletes mid-test (a runner, a
 * jumper and a thrower: the sprint, jump and throw tests a session records) and yellow
 * sparkles. Brand and decoration colours only, never zone colours.
 *
 * Laid out on a 150 × 112 grid that scales to [width], so the figures shrink with the art.
 */
@Composable
private fun HeroIllustration(width: Dp, modifier: Modifier = Modifier) {
    val outline = lerp(SportOrange, Color.Black, 0.52f)
    val unit = width / 150f
    Box(modifier = modifier.size(width = width, height = unit * 112f)) {
        // The figures run down a diagonal on the art's open left side, clear of the stopwatch.
        HeroFigure(Icons.AutoMirrored.Filled.DirectionsRun, x = 0f, y = 4f, size = 26f, unit = unit)
        HeroFigure(Icons.Default.SportsHandball, x = 22f, y = 40f, size = 24f, unit = unit)
        HeroFigure(Icons.Default.SportsGymnastics, x = 2f, y = 80f, size = 26f, unit = unit)
        Canvas(Modifier.matchParentSize()) {
            val u = size.width / 150f            // 1 unit = 1/150 of the box width
            val line = 2.2.dp.toPx()

            fun star(cx: Float, cy: Float, r: Float, color: Color) {
                val p = Path().apply {
                    moveTo(cx, cy - r)
                    quadraticTo(cx, cy, cx + r, cy)
                    quadraticTo(cx, cy, cx, cy + r)
                    quadraticTo(cx, cy, cx - r, cy)
                    quadraticTo(cx, cy, cx, cy - r)
                    close()
                }
                drawPath(p, color)
            }

            // Stopwatch: crown, side button, cream face, inner ring, ticks, hand.
            val sc = Offset(108 * u, 56 * u)
            val sr = 30 * u
            drawRoundRect(HeroCream, Offset(sc.x - 6 * u, sc.y - sr - 12 * u), Size(12 * u, 9 * u), androidx.compose.ui.geometry.CornerRadius(3 * u))
            drawRoundRect(outline, Offset(sc.x - 6 * u, sc.y - sr - 12 * u), Size(12 * u, 9 * u), androidx.compose.ui.geometry.CornerRadius(3 * u), style = Stroke(line))
            drawLine(outline, Offset(sc.x, sc.y - sr - 3 * u), Offset(sc.x, sc.y - sr), line)
            drawLine(outline, Offset(sc.x + sr * 0.72f, sc.y - sr * 0.72f), Offset(sc.x + sr * 0.92f, sc.y - sr * 0.92f), line * 2.2f, StrokeCap.Round)
            drawCircle(HeroCream, sr, sc)
            drawCircle(outline, sr, sc, style = Stroke(line))
            drawCircle(outline.copy(alpha = 0.35f), sr * 0.78f, sc, style = Stroke(line * 0.6f))
            for (k in 0 until 12) {
                val a = 2 * PI * k / 12
                val r1 = sr * (if (k % 3 == 0) 0.58f else 0.66f)
                val r2 = sr * 0.74f
                drawLine(
                    outline.copy(alpha = 0.7f),
                    Offset(sc.x + (r1 * sin(a)).toFloat(), sc.y - (r1 * cos(a)).toFloat()),
                    Offset(sc.x + (r2 * sin(a)).toFloat(), sc.y - (r2 * cos(a)).toFloat()),
                    line * 0.6f
                )
            }
            drawLine(SportOrange, sc, Offset(sc.x + sr * 0.42f, sc.y - sr * 0.40f), line * 1.2f, StrokeCap.Round)
            drawCircle(outline, 2.4f * u, sc)

            // Whistle: a round chamber and a mouthpiece, overlapping the stopwatch's lower left.
            val wc = Offset(66 * u, 84 * u)
            val wr = 14 * u
            val body = Path().apply {
                addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        left = wc.x - 2 * u, top = wc.y - wr, right = wc.x + 34 * u, bottom = wc.y + 2 * u,
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(5 * u)
                    )
                )
            }
            drawPath(body, HeroCream)
            drawPath(body, outline, style = Stroke(line))
            drawCircle(HeroCream, wr, wc)
            drawCircle(outline, wr, wc, style = Stroke(line))
            drawCircle(outline.copy(alpha = 0.55f), wr * 0.45f, wc, style = Stroke(line * 0.7f))
            drawLine(outline, Offset(wc.x + 12 * u, wc.y - wr + 4 * u), Offset(wc.x + 20 * u, wc.y - wr + 4 * u), line, StrokeCap.Round)

            // Sparkles and rays.
            star(70 * u, 22 * u, 6 * u, HeroSpark)
            star(144 * u, 96 * u, 5 * u, HeroSpark)
            star(50 * u, 30 * u, 3.5f * u, HeroCream)
            val ray = HeroSpark
            drawLine(ray, Offset(138 * u, 20 * u), Offset(146 * u, 12 * u), line, StrokeCap.Round)
            drawLine(ray, Offset(142 * u, 32 * u), Offset(150 * u, 30 * u), line, StrokeCap.Round)
            drawLine(ray, Offset(132 * u, 104 * u), Offset(140 * u, 110 * u), line, StrokeCap.Round)
        }
    }
}

/** One cream athlete on [HeroIllustration]'s 150-unit grid. */
@Composable
private fun BoxScope.HeroFigure(icon: ImageVector, x: Float, y: Float, size: Float, unit: Dp) {
    Icon(
        icon,
        contentDescription = null,
        tint = HeroCream,
        modifier = Modifier
            .align(Alignment.TopStart)
            .offset(x = unit * x, y = unit * y)
            .size(unit * size)
    )
}

/**
 * Individual / Quick test: a centred icon tile, title and one line, like the Quick Actions below.
 */
@Composable
private fun TestModeCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    tileColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Sticker treatment shared with the Group Testing and Insights cards: a rim and a bottom
    // lip in a darker tone of this card's accent (blue for Individual, orange for Quick).
    val surface = MaterialTheme.colorScheme.surface
    val rim = lerp(surface, tint, 0.45f)
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .background(rim, shape)
            .clip(shape)
            .clickable(onClickLabel = "Open $title", onClick = onClick)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(bottom = 5.dp)
                .border(1.5.dp, rim, shape)
                .clip(shape)
                .background(surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .background(tileColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.height(12.dp))
                val titleStyle = MaterialTheme.typography.titleMedium
                Text(
                    title,
                    style = titleStyle,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    // "Individual Test" was ellipsized on a 360dp phone; it shrinks to fit instead.
                    autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = titleStyle.fontSize)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 2
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Insights: real data only
// ---------------------------------------------------------------------------------------------

private val InsightCardHeight = 212.dp

@Composable
private fun InsightsRow(
    insights: HomeInsights,
    isLoading: Boolean,
    onLeaderboardClick: (LeaderboardPreview) -> Unit,
    onAthleteClick: (athleteId: String) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val board = insights.leaderboard
        val radar = insights.athleteRadar
        InsightCard(
            title = "Leaderboard",
            titleIcon = Icons.Default.EmojiEvents,
            warm = true,
            onClickLabel = board?.let { "Open the ${it.testName} leaderboard" },
            onClick = board?.let { { onLeaderboardClick(it) } },
            modifier = Modifier.weight(1f)
        ) {
            when {
                isLoading -> Unit
                board == null -> InsightPlaceholder("The top three appear after your first group session")
                else -> PodiumContent(board)
            }
        }
        InsightCard(
            title = "Athlete Stats",
            titleIcon = null,
            badge = radar?.athleteName?.substringBefore(' '),
            warm = false,
            onClickLabel = radar?.let { "Open ${it.athleteName}" },
            onClick = radar?.let { { onAthleteClick(it.athleteId) } },
            modifier = Modifier.weight(1f)
        ) {
            when {
                isLoading -> Unit
                radar == null -> InsightPlaceholder("An athlete's profile appears after their first graded test")
                else -> RadarContent(radar)
            }
        }
    }
}

/**
 * A tinted card for one insight: warm (peach) for the leaderboard, cool (blue) for the radar.
 * In dark theme the tint drops to a wash over the surface so the card doesn't glow.
 */
@Composable
private fun InsightCard(
    title: String,
    titleIcon: ImageVector?,
    warm: Boolean,
    onClickLabel: String?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    badge: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val surface = MaterialTheme.colorScheme.surface
    val dark = surface.luminance() < 0.5f
    val accent = if (warm) SportOrange else ElectricBlue
    val container = when {
        dark -> lerp(surface, accent, 0.10f)
        warm -> SportOrangeContainer
        else -> lerp(BlueIconBg, Color.White, 0.65f)
    }
    // Same sticker treatment as the Group Testing card: a darker rim and a bottom lip.
    val rim = if (dark) lerp(surface, accent, 0.45f) else lerp(container, accent, 0.45f)
    val shape = RoundedCornerShape(22.dp)
    val clickModifier = if (onClick != null) {
        Modifier.clickable(onClickLabel = onClickLabel, onClick = onClick)
    } else Modifier
    Box(
        modifier = modifier
            .height(InsightCardHeight)
            .background(rim, shape)
            .clip(shape)
            .then(clickModifier)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(bottom = 5.dp)
                .border(1.5.dp, rim, shape)
                .clip(shape)
                .background(container)
        ) {
        Box(Modifier.fillMaxSize()) {
            if (warm) Confetti(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 8.dp))
            Column(Modifier.fillMaxSize().padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    if (titleIcon != null) {
                        Spacer(Modifier.width(4.dp))
                        Icon(titleIcon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.weight(1f))
                    if (badge != null) {
                        Text(
                            badge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .widthIn(max = 72.dp)
                                .clip(RoundedCornerShape(50))
                                .background(surface)
                                .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(50))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                content()
            }
        }
        }
    }
}

@Composable
private fun ColumnScope.InsightPlaceholder(text: String) {
    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

/** A few slanted streamers in the leaderboard card's corner. Brand colours, never zone colours. */
@Composable
private fun Confetti(modifier: Modifier = Modifier) {
    Canvas(modifier.size(width = 44.dp, height = 30.dp)) {
        val w = 2.5.dp.toPx()
        val bits = listOf(
            Triple(Offset(0.10f, 0.55f), Offset(0.22f, 0.30f), SportOrange),
            Triple(Offset(0.38f, 0.20f), Offset(0.46f, 0.00f), ElectricBlue),
            Triple(Offset(0.62f, 0.62f), Offset(0.80f, 0.50f), AquaCyan),
            Triple(Offset(0.78f, 0.18f), Offset(0.96f, 0.26f), SportOrange)
        )
        bits.forEach { (a, b, c) ->
            drawLine(c, Offset(a.x * size.width, a.y * size.height), Offset(b.x * size.width, b.y * size.height), w, StrokeCap.Round)
        }
        drawCircle(ElectricBlue, 2.dp.toPx(), Offset(size.width * 0.58f, size.height * 0.95f))
        drawCircle(SportOrange, 2.dp.toPx(), Offset(size.width * 0.02f, size.height * 0.05f))
    }
}

/** 2nd · 1st · 3rd on steps, each with an initials avatar and first name; the test underneath. */
@Composable
private fun ColumnScope.PodiumContent(board: LeaderboardPreview) {
    val byRank = board.entries.associateBy { it.rank }
    Row(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .semantics {
                contentDescription = board.entries.joinToString(prefix = "${board.testName}: ") {
                    "${ordinal(it.rank)} ${it.athleteName}, ${it.scoreText} ${it.unit}".trim()
                }
            },
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        PodiumStep(byRank[2], rank = 2, stepHeight = 34.dp, color = ElectricBlue, modifier = Modifier.weight(1f))
        PodiumStep(byRank[1], rank = 1, stepHeight = 48.dp, color = SportOrange, modifier = Modifier.weight(1f))
        PodiumStep(byRank[3], rank = 3, stepHeight = 24.dp, color = AquaCyan, modifier = Modifier.weight(1f))
    }
    Spacer(Modifier.height(8.dp))
    Text(
        board.testName,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun PodiumStep(
    entry: LeaderboardPreviewEntry?,
    rank: Int,
    stepHeight: Dp,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (entry != null) {
            if (rank == 1) {
                Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            }
            val avatar = if (rank == 1) 34.dp else 30.dp
            Box(
                modifier = Modifier
                    .size(avatar)
                    .background(color, CircleShape)
                    .border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    initials(entry.athleteName),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (color == AquaCyan) TextPrimary else Color.White
                )
            }
            Text(
                entry.athleteName.substringBefore(' '),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp, bottom = 3.dp)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(stepHeight)
                .background(
                    color.copy(alpha = if (entry != null) 0.22f else 0.08f),
                    RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "$rank",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (entry != null) 0.85f else 0.3f)
            )
        }
    }
}

private fun initials(name: String): String =
    name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2)
        .joinToString("") { it.first().uppercase() }
        .ifEmpty { "?" }

/** One athlete's radar, small: short spoke labels, the latest session underneath. */
@Composable
private fun ColumnScope.RadarContent(radar: AthleteRadarPreview) {
    val spoken = buildString {
        append("${radar.athleteName}. ")
        radar.axes.filter { it.testCount > 0 }.joinTo(this) {
            "${it.label} ${ordinal((it.normalizedScore * 100).toInt())}"
        }
    }
    MiniRadar(
        axes = radar.axes,
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .semantics { contentDescription = spoken }
    )
    Text(
        radar.eventName,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

/**
 * Rings, spokes and short category names, with the athlete's shape in Electric Blue. As on the
 * full chart, untested spokes keep their label (faded) but get no vertex, so a partly tested
 * athlete isn't drawn as weak everywhere; below three tested spokes only the dots are drawn.
 */
@Composable
private fun MiniRadar(axes: List<RadarAxisScore>, modifier: Modifier = Modifier) {
    if (axes.size < 3) return
    val measurer = rememberTextMeasurer()
    val ink = MaterialTheme.colorScheme.onSurface
    val grid = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f)
    // Electric Blue barely shows on the dark card; lift it toward white there.
    val shapeColor = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) {
        lerp(ElectricBlue, Color.White, 0.40f)
    } else ElectricBlue
    val labelStyle = TextStyle(fontSize = 8.sp, fontWeight = FontWeight.SemiBold)
    Canvas(modifier) {
        val n = axes.size
        val gap = 3.dp.toPx()
        val c = Offset(size.width / 2f, size.height / 2f)
        fun angle(i: Int) = -PI / 2 + 2 * PI * i / n
        val labels = axes.map { axis ->
            measurer.measure(
                shortAxisLabel(axis),
                labelStyle.copy(color = if (axis.testCount > 0) ink else ink.copy(alpha = 0.35f))
            )
        }
        // Word labels are wider than the old three-letter codes, so size the web to whatever
        // room the labels leave: each label sits just outside its spoke's tip, growing outward.
        val radius = labels.indices.minOf { i ->
            val dx = abs(cos(angle(i))).toFloat()
            val dy = abs(sin(angle(i))).toFloat()
            val w = labels[i].size.width.toFloat()
            val h = labels[i].size.height.toFloat()
            val byWidth = if (dx < 0.01f) Float.MAX_VALUE else (size.width / 2f - w / 2f * (1 + dx)) / dx - gap
            val byHeight = if (dy < 0.01f) Float.MAX_VALUE else (size.height / 2f - h / 2f * (1 + dy)) / dy - gap
            min(byWidth, byHeight)
        }.coerceAtLeast(16.dp.toPx())
        fun point(i: Int, f: Float): Offset {
            val a = angle(i)
            return Offset(c.x + (radius * f * cos(a)).toFloat(), c.y + (radius * f * sin(a)).toFloat())
        }
        // Rings and spokes.
        for (level in 1..4) {
            val path = Path()
            for (i in 0 until n) {
                val p = point(i, level / 4f)
                if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            path.close()
            drawPath(path, grid, style = Stroke(1.dp.toPx()))
        }
        for (i in 0 until n) drawLine(grid, c, point(i, 1f), 1.dp.toPx())

        // The athlete's shape, through tested spokes only.
        val tested = axes.indices.filter { axes[it].testCount > 0 }
        val vertices = tested.map { point(it, axes[it].normalizedScore.coerceIn(0.04f, 1f)) }
        if (vertices.size >= 3) {
            val shape = Path().apply {
                vertices.forEachIndexed { k, p -> if (k == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
                close()
            }
            drawPath(shape, shapeColor.copy(alpha = 0.25f))
            drawPath(shape, shapeColor, style = Stroke(2.dp.toPx()))
        }
        vertices.forEach { drawCircle(shapeColor, 3.dp.toPx(), it) }

        // Labels just outside the rim.
        labels.forEachIndexed { i, layout ->
            val a = angle(i)
            val r = radius + gap
            val ca = cos(a).toFloat()
            val sa = sin(a).toFloat()
            val w = layout.size.width.toFloat()
            val h = layout.size.height.toFloat()
            // Anchor the label's inner edge at the tip: right-side labels grow right, top ones up.
            val at = Offset(c.x + r * ca, c.y + r * sa)
            drawText(layout, topLeft = Offset(at.x - w / 2f + ca * w / 2f, at.y - h / 2f + sa * h / 2f))
        }
    }
}

/**
 * The Reports radar's category names, shortened to fit the small card: "Cardiovascular
 * Endurance" → "Cardio", "Muscular Strength" → "Strength". Custom categories keep their own name,
 * cut to its first word when it is long.
 */
internal fun shortAxisLabel(axis: RadarAxisScore): String {
    val known = mapOf(
        "cat_cardio" to "Cardio", "cat_muscular_strength" to "Strength",
        "cat_muscular_endurance" to "Musc.\nEndur.", "cat_flexibility" to "Flex.",
        "cat_speed" to "Speed", "cat_agility" to "Agility", "cat_power" to "Power",
        "cat_balance" to "Balance", "cat_coordination" to "Coord.", "cat_reaction_time" to "Reaction"
    )
    axis.categoryId?.let { id -> known[id]?.let { return it } }
    val name = axis.label.trim().ifEmpty { return "—" }
    if (name.length <= 9) return name
    val first = name.split(Regex("\\s+")).first()
    return if (first.length <= 9) first else first.take(7) + "."
}

/**
 * A quick action: a tinted circle holding a two-part glyph, and the label.
 */
@Composable
private fun QuickActionCard(
    action: QuickAction,
    label: String,
    tint: Color,
    iconBg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier
            .height(112.dp)
            .pressInteraction(
                shape = RoundedCornerShape(24.dp),
                baseElevation = 1.dp,
                onClick = onClick
            )
            .semantics(mergeDescendants = true) {},
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Box(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .background(iconBg, shape = CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    QuickActionGlyph(action = action, tint = tint, circle = iconBg, size = 28.dp)
                }
                Spacer(modifier = Modifier.height(10.dp))
                val labelStyle = MaterialTheme.typography.labelMedium
                Text(
                    label,
                    style = labelStyle,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    // "Recommendations" outgrows a 360dp card at large font sizes: shrink, don't clip.
                    autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = labelStyle.fontSize)
                )
            }
        }
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = onAction,
                    shape = MaterialTheme.shapes.large
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Preview(heightDp = 1500)
@Composable
private fun DashboardContentPreview() {
    val now = System.currentTimeMillis()
    val cats = listOf("cat_cardio" to "Cardiovascular Endurance", "cat_muscular_strength" to "Muscular Strength",
        "cat_muscular_endurance" to "Muscular Endurance", "cat_flexibility" to "Flexibility", "cat_speed" to "Speed",
        "cat_agility" to "Agility", "cat_power" to "Power", "cat_balance" to "Balance")
    val scores = listOf(0.72f, 0.81f, 0.55f, 0.6f, 0f, 0.44f, 0.9f, 0f)
    FieldTheme {
        DashboardContent(
            uiState = DashboardUiState(
                activeAthletes = 25,
                scheduledTestCount = 4,
                isLoading = false,
                isInsightsLoading = false,
                isGettingStartedDismissed = true,
                insights = HomeInsights(
                    athleteRadar = AthleteRadarPreview(
                        athleteId = "a1", athleteName = "Leo Martin", eventName = "Benchmark Round 10", eventDate = now,
                        axes = cats.mapIndexed { i, (id, name) ->
                            RadarAxisScore(RadarAxis.STRENGTH, scores[i], if (scores[i] > 0f) 1 else 0, name, id)
                        }
                    ),
                    leaderboard = LeaderboardPreview(
                        eventId = "e1", groupId = "g1", eventName = "Benchmark Round 10", testName = "Push-Up Test",
                        entries = listOf(
                            LeaderboardPreviewEntry(1, "a1", "Leo Martin", "63", "reps", 85),
                            LeaderboardPreviewEntry(2, "a2", "Maya Singh", "57", "reps", 85),
                            LeaderboardPreviewEntry(3, "a3", "Sam Lee", "48", "reps", 77)
                        )
                    )
                ),
                availableEvents = listOf(
                    TestingEvent(id = "1", name = "Max-Out Day", date = now - 86400000, groupId = "1")
                )
            ),
            onAction = {}
        )
    }
}

/** How long a tour start waits for the sample squad to reappear in the lists. */
private const val TOUR_SAMPLE_WAIT_MS = 2_000L
