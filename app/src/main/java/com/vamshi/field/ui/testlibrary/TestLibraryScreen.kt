package com.vamshi.field.ui.testlibrary

import com.vamshi.field.ui.theme.primaryText
import com.vamshi.field.ui.components.FieldOutlinedButton
import com.vamshi.field.ui.components.FieldTextButton
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.ThreePaneScaffoldNavigator
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.runtime.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.vamshi.field.domain.model.standards.FitnessTest
import com.vamshi.field.domain.model.standards.TestSource
import com.vamshi.field.ui.components.AppTopBar
import com.vamshi.field.ui.components.video.TestVideoPreview
import com.vamshi.field.ui.components.video.VideoPlayerModal
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import com.vamshi.field.ui.components.testing.CategoryAccordionHeader
import com.vamshi.field.ui.theme.*
import com.vamshi.field.ui.theme.getCategoryVisual
import com.vamshi.field.ui.util.countOf
import com.vamshi.field.ui.util.youtubeThumbnailUrl
import com.vamshi.field.ui.components.FieldLoadingState

@Composable
fun TestLibraryScreen(
    showNavigationIcon: Boolean,
    onNavigateBack: () -> Unit,
    onNavigateToEditTest: (testId: String) -> Unit = {},
    onNavigateToCreateTest: () -> Unit = {},
    onStartGroupTesting: (testIds: List<String>) -> Unit = {},
    onStartIndividualTest: (testIds: List<String>) -> Unit = {},
    viewModel: TestLibraryViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    TestLibraryContent(
        uiState = uiState,
        showNavigationIcon = showNavigationIcon,
        onAction = { action ->
            when (action) {
                is TestLibraryAction.OnNavigateBack -> onNavigateBack()
                is TestLibraryAction.OnEditTest -> onNavigateToEditTest(action.testId)
                is TestLibraryAction.OnCreateTest -> onNavigateToCreateTest()
                // The selection is kept: backing out of the testing screen to add one more test
                // shouldn't mean ticking them all again. "Clear" is the way to empty it.
                is TestLibraryAction.OnStartGroupTesting -> {
                    viewModel.onAction(TestLibraryAction.OnDismissStartSheet)
                    onStartGroupTesting(action.testIds)
                }
                is TestLibraryAction.OnStartIndividualTest -> {
                    viewModel.onAction(TestLibraryAction.OnDismissStartSheet)
                    onStartIndividualTest(action.testIds)
                }
                else -> viewModel.onAction(action)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun TestLibraryContent(
    uiState: TestLibraryUiState,
    showNavigationIcon: Boolean = true,
    onAction: (TestLibraryAction) -> Unit
) {
    // Hoisted out of the body so the top bar can see it: on a phone the detail pane replaces
    // the list, and without this the bar offered no way back when entered from the bottom nav.
    val navigator = rememberListDetailPaneScaffoldNavigator<Any>()
    val scope = rememberCoroutineScope()
    val canPaneBack = navigator.canNavigateBack()

    // Shown through the Scaffold's host so it sits above the FAB and times out. It used to be a
    // bare Snackbar after the Scaffold, which drew over the top bar and stayed until OK.
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.snackbarMessage) {
        uiState.snackbarMessage?.let { message ->
            snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short, withDismissAction = true)
            onAction(TestLibraryAction.OnDismissSnackbar)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            // Hidden over a single-pane detail, which is for reading about a test, not starting one.
            AnimatedVisibility(
                visible = uiState.selectedTestIds.isNotEmpty() && !canPaneBack && !uiState.isLoading,
                enter = slideInVertically(FieldMotion.defaultSpatial()) { it } + fadeIn(FieldMotion.defaultEffects()),
                exit = slideOutVertically(FieldMotion.defaultSpatial()) { it } + fadeOut(FieldMotion.defaultEffects())
            ) {
                SelectionBar(count = uiState.selectedTestIds.size, onAction = onAction)
            }
        },
        topBar = {
            AppTopBar(
                title = "Tests Library",
                navigationIcon = {
                    if (showNavigationIcon || canPaneBack) {
                        IconButton(onClick = {
                            if (canPaneBack) {
                                scope.launch { navigator.navigateBack() }
                            } else {
                                onAction(TestLibraryAction.OnNavigateBack)
                            }
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            // The library is the only entry to creating a custom test since the dashboard card
            // was removed. Hidden over a single-pane detail so it never covers the test sheet, and
            // while tests are selected so it never collides with the selection bar.
            if (!canPaneBack && !uiState.isLoading && uiState.selectedTestIds.isEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = { onAction(TestLibraryAction.OnCreateTest) },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("New Test") }
                )
            }
        }
    ) { padding ->
        when {
            uiState.isLoading -> FieldLoadingState("Loading...")
            uiState.errorMessage != null -> ErrorState(
                message = uiState.errorMessage,
                onDismiss = { onAction(TestLibraryAction.OnDismissError) }
            )
            uiState.categories.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No fitness tests available")
                }
            }
            else -> {
                TestLibraryBody(
                    uiState = uiState,
                    onAction = onAction,
                    padding = padding,
                    navigator = navigator
                )
            }
        }
    }

    uiState.deleteDialog?.let { dialog ->
        DeleteTestDialog(dialog = dialog, onAction = onAction)
    }

    if (uiState.isStartSheetVisible) {
        StartTestingSheet(testIds = uiState.pendingStartTestIds, onAction = onAction)
    }
}

/** Docked under the list while tests are ticked: count, Clear, and the way into testing. */
@Composable
private fun SelectionBar(count: Int, onAction: (TestLibraryAction) -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "${countOf(count, "test")} selected",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            FieldTextButton(onClick = { onAction(TestLibraryAction.OnClearSelection) }) {
                Text("Clear")
            }
            Button(onClick = { onAction(TestLibraryAction.OnOpenStartSheet) }) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Start Testing")
            }
        }
    }
}

/** Mode picker opened from the selection bar: launches the ticked tests into either testing mode. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StartTestingSheet(testIds: List<String>, onAction: (TestLibraryAction) -> Unit) {
    // ModalBottomSheet already insets for the keyboard; scrolling, not imePadding(), is the fix
    // for short screens (DEVELOPMENT_CONTEXT.md §8).
    ModalBottomSheet(onDismissRequest = { onAction(TestLibraryAction.OnDismissStartSheet) }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                Text(
                    "Start testing",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    countOf(testIds.size, "test"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StartModeRow(
                title = "Group Testing",
                subtitle = "Create a testing event for a group",
                icon = Icons.Default.PlayArrow,
                // Same colours as the Dashboard's group testing card, so the two entries read as one.
                accent = SportOrange,
                accentContainer = SportOrangeContainer,
                onClick = { onAction(TestLibraryAction.OnStartGroupTesting(testIds)) }
            )
            StartModeRow(
                title = "Individual Test",
                subtitle = "Test a registered athlete for analytics",
                icon = Icons.Default.Person,
                accent = SportBlue,
                accentContainer = BlueIconBg,
                onClick = { onAction(TestLibraryAction.OnStartIndividualTest(testIds)) }
            )
        }
    }
}

@Composable
private fun StartModeRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    accentContainer: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(shape = CircleShape, color = accentContainer, modifier = Modifier.size(44.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Confirmation dialog for archiving or deleting a custom test.
 */
@Composable
private fun DeleteTestDialog(
    dialog: DeleteTestDialogState,
    onAction: (TestLibraryAction) -> Unit
) {
    val archiving = dialog.resultCount > 0
    AlertDialog(
        onDismissRequest = { onAction(TestLibraryAction.OnDismissDeleteDialog) },
        title = { Text(if (archiving) "Archive this test?" else "Delete this test?") },
        text = {
            Text(
                if (archiving) {
                    val results = "${dialog.resultCount} recorded " +
                        if (dialog.resultCount == 1) "result" else "results"
                    "\"${dialog.testName}\" has $results. Archiving keeps that history in " +
                        "reports but removes the test from the library and new events."
                } else {
                    "\"${dialog.testName}\" has no recorded results and will be removed " +
                        "permanently, along with its performance bands."
                }
            )
        },
        confirmButton = {
            FieldTextButton(onClick = { onAction(TestLibraryAction.OnConfirmDeleteTest) }) {
                Text(
                    if (archiving) "Archive" else "Delete",
                    color = MaterialTheme.colorScheme.error
                )
            }
        },
        dismissButton = {
            FieldTextButton(onClick = { onAction(TestLibraryAction.OnDismissDeleteDialog) }) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ErrorState(
    message: String,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                Icons.Default.ErrorOutline,
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.error
            )
            Text(
                message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center
            )
            FieldOutlinedButton(onClick = onDismiss) {
                Text("Dismiss")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
private fun TestLibraryBody(
    uiState: TestLibraryUiState,
    onAction: (TestLibraryAction) -> Unit,
    padding: PaddingValues,
    navigator: ThreePaneScaffoldNavigator<Any>
) {
    val scope = rememberCoroutineScope()
    var activeVideoModal by remember { mutableStateOf<Pair<String, String>?>(null) }
    val listState = rememberLazyListState()

    // Switching categories is single-open: tapping B closes A. Each category is ONE lazy item
    // holding all its tests, and the LazyColumn anchors on its first visible item — so if A
    // (above B) shrinks while it's on screen, everything below it, B included, gets yanked up
    // (or the list spills into B's last tests). So A must not change while it's visible:
    //
    //  1. Tap B: B unfolds below its header (AnimatedVisibility), A stays visually open
    //     ([collapsingId]), and the list scrolls B's header smoothly to the top. Nothing
    //     above B changes, so nothing is pushed.
    //  2. Once A is entirely above the viewport: pin the list on its first visible item and
    //     drop A in the same frame. Items before the first visible one can change size
    //     without moving anything on screen, so the collapse is invisible.
    //
    // Re-anchoring with a negative requestScrollToItem offset does NOT work — the list
    // jumped to A's top on device — and collapsing A in place teleports B's header.
    var collapsingId by remember { mutableStateOf<String?>(null) }
    var switchJob by remember { mutableStateOf<Job?>(null) }
    var switchToken by remember { mutableIntStateOf(0) }
    val onToggleCategory: (String) -> Unit = { categoryId ->
        val openId = uiState.expandedCategoryId
        if (categoryId == openId) {
            // Closing: the body shrinks below a header that doesn't move.
            onAction(TestLibraryAction.OnToggleCategoryExpanded(categoryId))
        } else {
            switchJob?.cancel()
            val targetIndex = uiState.categories.indexOfFirst { it.id == categoryId }
            val openIndex = uiState.categories.indexOfFirst { it.id == openId }
            val header = listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.key == "category_$categoryId" }
            // Only an open category ABOVE the target can push it; one below just shrinks.
            collapsingId = if (openIndex in 0 until targetIndex) openId else null
            onAction(TestLibraryAction.OnToggleCategoryExpanded(categoryId))
            if (header != null) {
                val token = ++switchToken
                switchJob = scope.launch {
                    try {
                        listState.animateScrollBy(header.offset.toFloat(), FieldMotion.defaultSpatial())
                    } finally {
                        // A newer tap owns collapsingId now — leave it alone.
                        if (token == switchToken) {
                            // If the coach grabbed the list, don't fight their drag with a pin.
                            if (!listState.isScrollInProgress) {
                                listState.requestScrollToItem(
                                    listState.firstVisibleItemIndex,
                                    listState.firstVisibleItemScrollOffset
                                )
                            }
                            collapsingId = null
                        }
                    }
                }
            } else {
                collapsingId = null
            }
        }
    }

    BackHandler(navigator.canNavigateBack()) {
        scope.launch { navigator.navigateBack() }
    }

    NavigableListDetailPaneScaffold(
        modifier = Modifier.padding(padding),
        navigator = navigator,
        listPane = {
            AnimatedPane {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    // Bottom room so the last card can scroll clear of the New Test FAB. The
                    // selection bar replaces the FAB and is laid out below the list, not over it.
                    contentPadding = PaddingValues(
                        start = 16.dp, end = 16.dp, top = 12.dp,
                        bottom = if (uiState.selectedTestIds.isEmpty()) 88.dp else 16.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    uiState.categories.forEach { category ->
                        val isExpanded = category.id == uiState.expandedCategoryId ||
                            category.id == collapsingId // held open until scrolled off-screen
                        val categoryTests = uiState.allTests.filter { it.categoryId == category.id }
                        val visual = getCategoryVisual(category.name, category.radarAxis)

                        item(key = "category_${category.id}") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isExpanded) {
                                        visual.accentColor.copy(alpha = 0.35f)
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.50f)
                                    }
                                ),
                                shadowElevation = if (isExpanded) 1.5.dp else 0.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    CategoryAccordionHeader(
                                        name = category.name,
                                        radarAxis = category.radarAxis,
                                        totalCount = categoryTests.size,
                                        isExpanded = isExpanded,
                                        onClick = { onToggleCategory(category.id) },
                                        isDocked = true,
                                        titleFontWeight = FontWeight.Bold
                                    )

                                    AnimatedVisibility(
                                        visible = isExpanded,
                                        // Unfold/fold from the TOP, under the header. The default
                                        // (Bottom) slides the tests past the header as it grows.
                                        enter = expandVertically(
                                            animationSpec = FieldMotion.defaultSpatial(),
                                            expandFrom = Alignment.Top
                                        ) + fadeIn(FieldMotion.defaultEffects()),
                                        exit = shrinkVertically(
                                            animationSpec = FieldMotion.defaultSpatial(),
                                            shrinkTowards = Alignment.Top
                                        ) + fadeOut(FieldMotion.defaultEffects())
                                    ) {
                                      Column {
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                            thickness = 1.dp
                                        )
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            categoryTests.forEach { test ->
                                                NetflixTestCard(
                                                    test = test,
                                                    isSelected = test.id in uiState.selectedTestIds,
                                                    onToggleSelect = {
                                                        onAction(TestLibraryAction.OnToggleSelectTest(test.id))
                                                    },
                                                    onClick = {
                                                        scope.launch { navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, test.id) }
                                                    },
                                                    onPlayVideo = { videoId, title ->
                                                        activeVideoModal = Pair(videoId, title)
                                                    }
                                                )
                                            }
                                        }
                                      }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        detailPane = {
            AnimatedPane {
                val testId = navigator.currentDestination?.contentKey as? String
                val selectedTest = remember(testId, uiState.allTests) {
                    uiState.allTests.find { it.id == testId }
                }
                if (selectedTest != null) {
                    TestDetailPane(test = selectedTest, onAction = onAction)
                } else {
                    EmptyDetailPane()
                }
            }
        }
    )

    activeVideoModal?.let { (videoId, videoTitle) ->
        VideoPlayerModal(
            youtubeId = videoId,
            videoTitle = videoTitle,
            onDismiss = { activeVideoModal = null }
        )
    }
}

/**
 * Netflix-style Full-Bleed Media Card.
 * Overlays all typography directly over a dark multi-stop gradient without a white footer.
 */
@Composable
private fun NetflixTestCard(
    test: FitnessTest,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onClick: () -> Unit,
    onPlayVideo: (youtubeId: String, title: String) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp, pressedElevation = 4.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(190.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // 1. Full-bleed Image Thumbnail or Branded Gradient
            if (test.youtubeId != null) {
                AsyncImage(
                    model = youtubeThumbnailUrl(test.youtubeId),
                    contentDescription = test.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                                    MaterialTheme.colorScheme.surfaceVariant
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.FitnessCenter,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                        modifier = Modifier.size(48.dp)
                    )
                }
            }

            // 2. Dark Multi-Stop Gradient Scrim for Legibility
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.35f to Color.Black.copy(alpha = 0.20f),
                                0.65f to Color.Black.copy(alpha = 0.65f),
                                1.0f to Color.Black.copy(alpha = 0.90f)
                            )
                        )
                    )
            )

            // 3. Top Row: Select toggle + Custom Badge, and Video Guide Pill. Padding is 4dp less
            // than the other overlays because the toggle's 48dp touch area overhangs its 40dp pill.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 12.dp, top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                SelectTestToggle(testName = test.name, isSelected = isSelected, onToggle = onToggleSelect)
                if (test.source == TestSource.USER) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.90f)
                    ) {
                        Text(
                            text = "CUSTOM",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.5.sp,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
              }

                if (test.youtubeId != null) {
                    Surface(
                        onClick = { onPlayVideo(test.youtubeId, test.name) },
                        shape = RoundedCornerShape(20.dp),
                        color = Color.Black.copy(alpha = 0.65f),
                        contentColor = Color.White
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Default.PlayArrow,
                                contentDescription = "Play video guide",
                                modifier = Modifier.size(13.dp),
                                tint = Color.White
                            )
                            Text(
                                text = "Video Guide",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                fontSize = 10.5.sp,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // 4. Subtle Center Play Button (for cards with video)
            if (test.youtubeId != null) {
                Surface(
                    onClick = { onPlayVideo(test.youtubeId, test.name) },
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.22f),
                    modifier = Modifier
                        .size(38.dp)
                        .align(Alignment.Center)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.PlayArrow,
                                    contentDescription = "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 5. Bottom Overlay: Primary Test Title & Secondary Performance Indicator
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = test.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.5.sp),
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val indicatorText = if (test.isHigherBetter) "↑ Higher is Better" else "↓ Lower is Better"
                    val indicatorColor = if (test.isHigherBetter) PerformanceGreenTextDark else PerformanceRedTextDark

                    Text(
                        text = indicatorText,
                        style = MaterialTheme.typography.bodySmall,
                        color = indicatorColor
                    )

                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.5f)
                    )

                    Text(
                        text = test.unit,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}

/**
 * Tick on a library card. Its own click target (Surface's minimum 48dp), so it never opens the
 * detail pane or the video underneath.
 */
@Composable
private fun SelectTestToggle(testName: String, isSelected: Boolean, onToggle: () -> Unit) {
    Surface(
        onClick = onToggle,
        shape = CircleShape,
        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.55f),
        contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else Color.White,
        border = if (isSelected) null else BorderStroke(1.dp, Color.White.copy(alpha = 0.7f)),
        modifier = Modifier
            .padding(4.dp)
            .size(40.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                if (isSelected) Icons.Default.Check else Icons.Default.Add,
                contentDescription = if (isSelected) "Remove $testName from selection" else "Select $testName for testing",
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/** Small tinted chip marking a coach-authored test in the detail pane. */
@Composable
private fun CustomBadge() {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
    ) {
        Text(
            "Custom",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primaryText,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun TestDetailPane(test: FitnessTest, onAction: (TestLibraryAction) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = test.name,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (test.source == TestSource.USER) {
                CustomBadge()
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(4.dp)
            ) {
                Text(
                    "Unit: ${test.unit}",
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            val isDark = isSystemInDarkTheme()
            val badgeColor = if (test.isHigherBetter) {
                if (isDark) PerformanceGreenDark else PerformanceGreen
            } else {
                if (isDark) PerformanceRedDark else PerformanceRed
            }
            val textColor = if (test.isHigherBetter) {
                if (isDark) PerformanceGreenTextDark else PerformanceGreenText
            } else {
                if (isDark) PerformanceRedTextDark else PerformanceRedText
            }
            Surface(
                color = badgeColor,
                shape = RoundedCornerShape(4.dp)
            ) {
                Text(
                    if (test.isHigherBetter) "Higher is better" else "Lower is better",
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = textColor
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        // Seeded tests are read-only; only coach-authored tests can be edited or removed.
        if (test.source == TestSource.USER) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FieldOutlinedButton(
                    onClick = { onAction(TestLibraryAction.OnEditTest(test.id)) },
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Edit")
                }
                FieldOutlinedButton(
                    onClick = { onAction(TestLibraryAction.OnRequestDeleteTest(test.id)) },
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Remove")
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        test.description?.let { desc ->
            Text(
                text = desc,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))
        }

        test.youtubeId?.let { youtubeId ->
            TestVideoPreview(
                youtubeId = youtubeId,
                testName = test.name,
                height = 200.dp,
                cornerShape = RoundedCornerShape(16.dp)
            )
        }
    }
}

@Composable
private fun EmptyDetailPane() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("Select a test to view details", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
