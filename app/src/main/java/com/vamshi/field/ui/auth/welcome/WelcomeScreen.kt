package com.vamshi.field.ui.auth.welcome

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TipsAndUpdates
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.vamshi.field.R
import com.vamshi.field.ui.theme.AquaCyan
import com.vamshi.field.ui.theme.DynamicOrange
import com.vamshi.field.ui.theme.FieldTheme
import com.vamshi.field.ui.theme.NavyVariant
import com.vamshi.field.ui.theme.primaryText
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.absoluteValue
import kotlin.math.cos
import kotlin.math.sin

/**
 * First-launch introduction, shown once to a device with no coach account, before Onboarding.
 *
 * Three short pages — who Field is for, how assessment works in it, and what the results are
 * for — so the introduction explains a purpose rather than listing features. It reuses the
 * Onboarding screen's navy → blue → aqua hero and rounded sheet, so "Get Started" lands on a
 * screen that looks like the next step of the same flow.
 */
@Composable
fun WelcomeScreen(
    onGetStarted: () -> Unit,
    viewModel: WelcomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(uiState.navigateToRegistration) {
        if (uiState.navigateToRegistration) {
            viewModel.onAction(WelcomeAction.NavigationConsumed)
            onGetStarted()
        }
    }

    WelcomeContent(
        uiState = uiState,
        onAction = viewModel::onAction
    )
}

// ───────────────────────────── Content ─────────────────────────────

private data class WelcomePage(
    val eyebrow: String,
    val title: String,
    /** A one-line promise under the headline; optional. */
    val subtitle: String? = null,
    val body: String,
    val points: List<Pair<ImageVector, String>> = emptyList(),
    val audience: List<Pair<ImageVector, String>> = emptyList(),
    val closingNote: String? = null,
    /** Small print under the page, e.g. the restore hint for reinstalling coaches. */
    val footnote: String? = null,
)

private val WelcomePages = listOf(
    WelcomePage(
        eyebrow = "Welcome to Field",
        title = "Built to support your work",
        subtitle = "Less paperwork, more focus on athletes and coaching.",
        body = "Field is a fitness testing and progress-tracking tool for PE, sports, and " +
            "fitness. It shows where each person stands today and how they develop over time.",
        audience = listOf(
            Icons.Filled.School to "PE teachers",
            Icons.Filled.SportsSoccer to "Sports coaches",
            Icons.Filled.FitnessCenter to "Fitness trainers",
        ),
    ),
    WelcomePage(
        eyebrow = "Assess",
        title = "Structured testing, from roster to results",
        body = "Organise your athletes into groups, run standardised fitness and performance " +
            "tests, and record every trial as you go.",
        points = listOf(
            Icons.Filled.Groups to "Athletes and groups in one roster",
            Icons.AutoMirrored.Outlined.Assignment to "A library of established fitness tests",
            Icons.Filled.Timer to "Built-in timers, trial by trial",
            Icons.Outlined.CloudOff to "Works offline, wherever you test",
        ),
    ),
    WelcomePage(
        eyebrow = "Understand",
        title = "Turn assessment into informed decisions",
        body = "Results are compared with age- and sex-specific norms, so you can see each " +
            "athlete's strengths and the areas that need work, and plan training, teaching " +
            "and development around them.",
        points = listOf(
            Icons.Filled.Insights to "Strengths and areas to improve",
            Icons.AutoMirrored.Filled.TrendingUp to "Reports and progress over time",
            Icons.Filled.TipsAndUpdates to "Recommendations for what comes next",
        ),
        closingNote = "Field closes the gap between collecting results and putting them to use.",
        footnote = "Already use Field? You can restore your data on the next screen.",
    ),
)

@Composable
fun WelcomeContent(
    uiState: WelcomeUiState,
    onAction: (WelcomeAction) -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { WelcomePages.size })
    val scope = rememberCoroutineScope()
    val isLastPage = pagerState.currentPage == WelcomePages.lastIndex

    // System back steps back through the pages before it leaves the app.
    BackHandler(enabled = pagerState.currentPage > 0) {
        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // Landscape phones and wide tablets put the illustration beside the text.
        val wide = maxWidth >= 600.dp && maxWidth > maxHeight
        // Only the portrait layout has the dark hero behind the whole status bar.
        LightStatusBarIcons(enabled = !wide)
        val density = LocalDensity.current
        var bottomBarHeightPx by remember { mutableIntStateOf(0) }
        val bottomBarHeight = with(density) { bottomBarHeightPx.toDp() }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
        ) { page ->
            WelcomePageLayout(
                page = WelcomePages[page],
                index = page,
                pagerState = pagerState,
                wide = wide,
                bottomInset = bottomBarHeight,
            )
        }

        WelcomeTopBar(
            showSkip = !isLastPage,
            skipEnabled = !uiState.isCompleting,
            onSkip = { onAction(WelcomeAction.GetStarted) },
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth(if (wide) 0.45f else 1f),
            // In the wide layout Skip sits over the text column, on the light sheet.
            skipOnHero = !wide,
        )

        if (wide) {
            // Skip lives top-right of the text column in the wide layout.
            if (!isLastPage) {
                TextButton(
                    onClick = { onAction(WelcomeAction.GetStarted) },
                    enabled = !uiState.isCompleting,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(8.dp),
                ) {
                    Text("Skip", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        WelcomeBottomBar(
            pagerState = pagerState,
            isLastPage = isLastPage,
            isCompleting = uiState.isCompleting,
            onNext = { scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) } },
            onGetStarted = { onAction(WelcomeAction.GetStarted) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .fillMaxWidth(if (wide) 0.55f else 1f)
                .onSizeChanged { bottomBarHeightPx = it.height },
        )
    }
}

@Composable
private fun WelcomePageLayout(
    page: WelcomePage,
    index: Int,
    pagerState: PagerState,
    wide: Boolean,
    bottomInset: Dp,
) {
    // -1..1 as the page slides away; drives a gentle parallax on the illustration.
    val offset = ((pagerState.currentPage - index) + pagerState.currentPageOffsetFraction)
        .coerceIn(-1f, 1f)
    val heroModifier = Modifier.graphicsLayer {
        // Lags behind the page: pushed away from the viewport, catching up as it settles.
        translationX = -offset * size.width * 0.35f
        alpha = 1f - offset.absoluteValue * 0.7f
        val scale = 1f - offset.absoluteValue * 0.08f
        scaleX = scale
        scaleY = scale
    }

    if (wide) {
        Row(modifier = Modifier.fillMaxSize()) {
            HeroBackground(
                modifier = Modifier
                    .weight(0.45f)
                    .fillMaxHeight()
            ) {
                PageIllustration(
                    index = index,
                    modifier = heroModifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(top = 56.dp, bottom = 24.dp, start = 24.dp, end = 24.dp)
                        .navigationBarsPadding()
                )
            }
            Box(
                modifier = Modifier
                    .weight(0.55f)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                PageText(
                    page = page,
                    contentPadding = PaddingValues(
                        start = 32.dp,
                        end = 32.dp,
                        top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 56.dp,
                        bottom = bottomInset + 16.dp,
                    ),
                )
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            HeroBackground(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.36f)
            ) {
                PageIllustration(
                    index = index,
                    modifier = heroModifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        // Clears the top bar above and the sheet's rounded lip below.
                        .padding(top = 56.dp, bottom = 40.dp, start = 24.dp, end = 24.dp)
                )
            }
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.64f)
                    // Overlap the hero so the sheet's rounded corners sit on the gradient.
                    .offset(y = (-28).dp)
            ) {
                PageText(
                    page = page,
                    contentPadding = PaddingValues(
                        start = 24.dp,
                        end = 24.dp,
                        top = 28.dp,
                        bottom = (bottomInset - 28.dp + 16.dp).coerceAtLeast(16.dp),
                    ),
                )
            }
        }
    }
}

@Composable
private fun HeroBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                colors = listOf(NavyVariant, MaterialTheme.colorScheme.primary, AquaCyan)
            )
        ),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PageText(
    page: WelcomePage,
    contentPadding: PaddingValues,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(contentPadding),
        ) {
            Text(
                text = page.eyebrow.uppercase(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primaryText,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = page.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            page.subtitle?.let { subtitle ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = page.body,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // The page's central point, kept above the fold.
            page.closingNote?.let { note ->
                Spacer(Modifier.height(20.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(36.dp)
                                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = note,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            if (page.audience.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Text(
                    text = "Designed for",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    page.audience.forEach { (icon, label) -> AudienceChip(icon, label) }
                }
            }

            if (page.points.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    page.points.forEach { (icon, label) -> PointRow(icon, label) }
                }
            }

            page.footnote?.let { note ->
                Spacer(Modifier.height(16.dp))
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AudienceChip(icon: ImageVector, label: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun PointRow(icon: ImageVector, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

// ───────────────────────────── Chrome ─────────────────────────────

@Composable
private fun WelcomeTopBar(
    showSkip: Boolean,
    skipEnabled: Boolean,
    skipOnHero: Boolean,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .statusBarsPadding()
            .height(56.dp)
            .padding(start = 20.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.logo),
            contentDescription = null,
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp)),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = "Field",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
        )
        Spacer(Modifier.weight(1f))
        if (showSkip && skipOnHero) {
            TextButton(onClick = onSkip, enabled = skipEnabled) {
                Text("Skip", color = Color.White.copy(alpha = 0.9f))
            }
        }
    }
}

@Composable
private fun WelcomeBottomBar(
    pagerState: PagerState,
    isLastPage: Boolean,
    isCompleting: Boolean,
    onNext: () -> Unit,
    onGetStarted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val surface = MaterialTheme.colorScheme.surface
    Column(modifier = modifier) {
        // Text scrolling under the bar fades out instead of being cut at a hard edge.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .background(Brush.verticalGradient(listOf(surface.copy(alpha = 0f), surface)))
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(surface)
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PageIndicator(pagerState = pagerState)
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = if (isLastPage) onGetStarted else onNext,
                enabled = !isCompleting,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                if (isCompleting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    AnimatedContent(
                        targetState = isLastPage,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "welcomeCta",
                    ) { last ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (last) "Get Started" else "Next")
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PageIndicator(pagerState: PagerState) {
    val count = pagerState.pageCount
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clearAndSetSemantics {
            contentDescription = "Page ${pagerState.currentPage + 1} of $count"
        },
    ) {
        repeat(count) { i ->
            val selected = pagerState.currentPage == i
            val width by animateDpAsState(if (selected) 24.dp else 8.dp, label = "dotWidth")
            val color by animateColorAsState(
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                label = "dotColor",
            )
            Box(
                modifier = Modifier
                    .height(8.dp)
                    .width(width)
                    .background(color, CircleShape)
            )
        }
    }
}

/** The hero is dark in both themes, so the status-bar icons go light while it sits behind them. */
@Composable
private fun LightStatusBarIcons(enabled: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode || !enabled) return
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window ?: return@DisposableEffect onDispose {}
        val controller = WindowCompat.getInsetsController(window, view)
        val previous = controller.isAppearanceLightStatusBars
        controller.isAppearanceLightStatusBars = false
        onDispose { controller.isAppearanceLightStatusBars = previous }
    }
}

// ───────────────────────────── Illustrations ─────────────────────────────
// Decorative only: drawn in the brand palette on the hero gradient and hidden from TalkBack,
// which reads the page text instead.

private val GlassFill = Color.White.copy(alpha = 0.12f)
private val GlassBorder = Color.White.copy(alpha = 0.28f)

@Composable
private fun PageIllustration(index: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        when (index) {
            0 -> AudienceIllustration()
            1 -> AssessIllustration()
            else -> InsightIllustration()
        }
    }
}

/** The Field mark at the centre, the three practitioner groups around it. */
@Composable
private fun AudienceIllustration() {
    BoxWithConstraints(contentAlignment = Alignment.Center) {
        val side = min(maxWidth, maxHeight)
        val logoSize = side * 0.40f
        val orbit = side * 0.40f
        val badge = (side * 0.20f).coerceIn(36.dp, 56.dp)

        Canvas(modifier = Modifier.size(side)) {
            val c = center
            drawCircle(Color.White.copy(alpha = 0.06f), radius = size.minDimension * 0.48f, center = c)
            drawCircle(
                Color.White.copy(alpha = 0.22f),
                radius = orbit.toPx(),
                center = c,
                style = Stroke(width = 1.5.dp.toPx()),
            )
            drawCircle(Color.White.copy(alpha = 0.10f), radius = logoSize.toPx() * 0.72f, center = c)
        }

        Image(
            painter = painterResource(R.drawable.logo),
            contentDescription = null,
            modifier = Modifier
                .size(logoSize)
                .clip(RoundedCornerShape(logoSize * 0.24f))
                .border(2.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(logoSize * 0.24f)),
        )

        val badges = listOf(
            Icons.Filled.School to -90.0,
            Icons.Filled.SportsSoccer to 30.0,
            Icons.Filled.FitnessCenter to 150.0,
        )
        badges.forEach { (icon, deg) ->
            val rad = deg * PI / 180.0
            Box(
                modifier = Modifier
                    .offset(x = orbit * cos(rad).toFloat(), y = orbit * sin(rad).toFloat())
                    .size(badge)
                    .background(DynamicOrange, CircleShape)
                    .border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(badge * 0.5f))
            }
        }
    }
}

/** A testing card mid-session: one test, a few athletes, trials recorded. */
@Composable
private fun AssessIllustration() {
    BoxWithConstraints(contentAlignment = Alignment.Center) {
        val cardWidth = min(maxWidth * 0.86f, 320.dp)
        val rows = if (maxHeight < 190.dp) 2 else 3
        val values = listOf("4.82 s", "5.10 s", "4.67 s")

        Box {
            Column(
                modifier = Modifier
                    .width(cardWidth)
                    .clip(RoundedCornerShape(22.dp))
                    .background(GlassFill)
                    .border(1.dp, GlassBorder, RoundedCornerShape(22.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "30 m sprint",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                        Text(
                            "Group A · Trial 2",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.75f),
                        )
                    }
                }
                repeat(rows) { i ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.10f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .background(Color.White.copy(alpha = 0.25f), CircleShape)
                        )
                        Spacer(Modifier.width(10.dp))
                        // A name, abstracted.
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 24.dp)
                                .height(8.dp)
                                .background(Color.White.copy(alpha = 0.35f), RoundedCornerShape(4.dp))
                        )
                        Text(
                            values[i],
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .background(AquaCyan, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, tint = NavyVariant, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
            // The stopwatch, overlapping the card's corner.
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 12.dp, y = (-14).dp)
                    .size(48.dp)
                    .background(DynamicOrange, CircleShape)
                    .border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Timer, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
    }
}

/** A performance profile (the radar of Field's mark) beside a rising progress trend. */
@Composable
private fun InsightIllustration() {
    BoxWithConstraints(contentAlignment = Alignment.Center) {
        val side = min(maxWidth, maxHeight)
        val radarSize = side * 0.80f

        Box {
            Canvas(modifier = Modifier.size(radarSize)) {
                val c = center
                val r = size.minDimension / 2f * 0.9f
                val axes = 6
                fun point(axis: Int, fraction: Float): Offset {
                    val a = (-PI / 2 + axis * 2 * PI / axes).toFloat()
                    return Offset(c.x + r * fraction * cos(a), c.y + r * fraction * sin(a))
                }
                fun polygon(fractions: List<Float>) = Path().apply {
                    fractions.forEachIndexed { i, f ->
                        val p = point(i, f)
                        if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
                    }
                    close()
                }
                // Grid rings and spokes.
                listOf(0.33f, 0.66f, 1f).forEach { ring ->
                    drawPath(
                        polygon(List(axes) { ring }),
                        color = Color.White.copy(alpha = 0.22f),
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
                repeat(axes) { i ->
                    drawLine(Color.White.copy(alpha = 0.18f), c, point(i, 1f), strokeWidth = 1.dp.toPx())
                }
                // The athlete's profile: strong on some qualities, room to grow on others.
                val profile = listOf(0.86f, 0.62f, 0.78f, 0.40f, 0.70f, 0.52f)
                drawPath(polygon(profile), color = DynamicOrange.copy(alpha = 0.92f))
                drawPath(
                    polygon(profile),
                    color = Color(0xFFFF8A3D),
                    style = Stroke(width = 2.dp.toPx()),
                )
                profile.forEachIndexed { i, f ->
                    drawCircle(Color.White, radius = 3.5.dp.toPx(), center = point(i, f))
                }
            }

            // Progress over time, overlapping the radar's lower corner.
            val cardWidth = (side * 0.40f).coerceIn(108.dp, 132.dp)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = cardWidth * 0.80f, y = 20.dp)
                    .width(cardWidth)
                    .clip(RoundedCornerShape(14.dp))
                    .background(NavyVariant.copy(alpha = 0.55f))
                    .border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
                    .padding(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, tint = AquaCyan, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Progress", style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1, softWrap = false)
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(cardWidth * 0.42f),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    listOf(0.40f, 0.55f, 0.68f, 0.90f).forEachIndexed { i, h ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(h)
                                .background(
                                    if (i == 3) AquaCyan else Color.White.copy(alpha = 0.45f),
                                    RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp),
                                )
                        )
                    }
                }
            }
        }
    }
}

// ───────────────────────────── Previews ─────────────────────────────

@Preview(showSystemUi = true)
@Composable
private fun WelcomeContentPreview() {
    FieldTheme {
        WelcomeContent(uiState = WelcomeUiState(), onAction = {})
    }
}

@Preview(showSystemUi = true, device = "spec:width=891dp,height=411dp")
@Composable
private fun WelcomeContentLandscapePreview() {
    FieldTheme {
        WelcomeContent(uiState = WelcomeUiState(), onAction = {})
    }
}
