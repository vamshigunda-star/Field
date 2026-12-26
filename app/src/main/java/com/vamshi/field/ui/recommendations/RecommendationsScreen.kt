package com.vamshi.field.ui.recommendations

import com.vamshi.field.ui.components.FieldOutlinedButton
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.vamshi.field.domain.model.standards.FitnessTest
import com.vamshi.field.domain.model.standards.RecommendationCategory
import com.vamshi.field.ui.theme.FieldMotion
import com.vamshi.field.ui.theme.getCategoryVisual
import com.vamshi.field.ui.components.AppTopBar
import com.vamshi.field.ui.components.CategoryDescription
import com.vamshi.field.ui.components.testing.CategoryAccordionHeader
import com.vamshi.field.ui.components.video.TestVideoPreview
import com.vamshi.field.ui.components.FieldLoadingState

@Composable
fun RecommendationsScreen(
    onNavigateBack: () -> Unit,
    onApplyAndContinue: (recommendationId: String) -> Unit,
    viewModel: RecommendationsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    RecommendationsContent(
        uiState = uiState,
        onAction = { action ->
            when (action) {
        is RecommendationsAction.OnNavigateBack -> onNavigateBack()
                is RecommendationsAction.OnApplyAndContinue -> {
                    uiState.selectedCategory?.let { onApplyAndContinue(it.id) }
                }
                else -> viewModel.onAction(action)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecommendationsContent(
    uiState: RecommendationsUiState,
    onAction: (RecommendationsAction) -> Unit
) {
    Scaffold(
        topBar = {
            AppTopBar(
                title = "Recommendations",
                navigationIcon = {
                    IconButton(onClick = { onAction(RecommendationsAction.OnNavigateBack) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                tonalElevation = 8.dp,
                shadowElevation = 8.dp
            ) {
                Button(
                    onClick = { onAction(RecommendationsAction.OnApplyAndContinue) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .height(56.dp),
                    enabled = uiState.selectedCategory != null && uiState.recommendedTests.isNotEmpty(),
                    shape = RoundedCornerShape(28.dp)
                ) {
                    Text(
                        "Apply & Continue (${uiState.recommendedTests.size} tests)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    ) { padding ->
        when {
            uiState.isLoading -> FieldLoadingState("Loading recommendations...", Modifier.padding(padding))
            uiState.errorMessage != null -> ErrorState(
                message = uiState.errorMessage,
                modifier = Modifier.padding(padding),
                onDismiss = { onAction(RecommendationsAction.OnDismissError) }
            )
            uiState.categories.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No recommendation categories available")
                }
            }
            else -> {
                RecommendationsBody(uiState = uiState, onAction = onAction, padding = padding)
            }
        }
    }
}

@Composable
private fun ErrorState(message: String, modifier: Modifier = Modifier, onDismiss: () -> Unit) {
    Box(modifier = modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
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

@Composable
private fun EmptyRecommendationsState(categoryName: String?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            Icons.Default.Inbox,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            "No recommended tests for ${categoryName ?: "this category"} yet.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun RecommendationsBody(
    uiState: RecommendationsUiState,
    onAction: (RecommendationsAction) -> Unit,
    padding: PaddingValues
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    // Tests are fetched for the selected category only, so remember each category's last loaded
    // list: a category held open while it scrolls away (below) keeps showing its own tests.
    val loadedTests = remember { mutableStateMapOf<String, List<FitnessTest>>() }
    LaunchedEffect(uiState.testsCategoryId, uiState.recommendedTests) {
        uiState.testsCategoryId?.let { loadedTests[it] = uiState.recommendedTests }
    }

    // Same single-open switch as the Test Library (see TestLibraryBody for the full reasoning).
    // Each category is ONE lazy item, and the LazyColumn anchors on its first visible item, so
    // if the open category A (above B) shrank while on screen, B would be yanked up and the list
    // would land mid-way through B's tests. Instead:
    //  1. Tap B: B unfolds under its header, A stays visually open ([collapsingId]), and the list
    //     scrolls B's header smoothly to the top, so B always starts from its first test.
    //  2. Once A is entirely above the viewport: pin the list on its first visible item and drop
    //     A in the same frame. Items before the first visible one can change size without moving
    //     anything on screen, so the collapse is invisible.
    var collapsingId by remember { mutableStateOf<String?>(null) }
    var switchJob by remember { mutableStateOf<Job?>(null) }
    var switchToken by remember { mutableIntStateOf(0) }
    val onToggleCategory: (RecommendationCategory) -> Unit = { category ->
        val openId = uiState.selectedCategory?.id
        if (category.id == openId) {
            // Closing: the body shrinks below a header that doesn't move.
            onAction(RecommendationsAction.OnToggleCategory(category))
        } else {
            switchJob?.cancel()
            val targetIndex = uiState.categories.indexOfFirst { it.id == category.id }
            val openIndex = uiState.categories.indexOfFirst { it.id == openId }
            val header = listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.key == "category_${category.id}" }
            // Only an open category ABOVE the target can push it; one below just shrinks.
            collapsingId = if (openIndex in 0 until targetIndex) openId else null
            onAction(RecommendationsAction.OnToggleCategory(category))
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

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = padding.calculateTopPadding() + 16.dp,
            end = 16.dp,
            bottom = padding.calculateBottomPadding() + 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        uiState.categories.forEach { category ->
            val isSelected = category.id == uiState.selectedCategory?.id
            val isExpanded = isSelected || category.id == collapsingId // held open until off-screen
            // Null while this category's tests are still loading.
            val tests = if (isSelected) {
                uiState.recommendedTests.takeIf { uiState.testsCategoryId == category.id }
            } else {
                loadedTests[category.id]
            }

            item(key = "category_${category.id}") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Docked inside an opaque card, exactly like the Test Library. Undocked, the
                    // expanded header draws its shadow under a translucent tint, which reads as a
                    // heavy grey slab.
                    val accentColor = getCategoryVisual(category.name, null).accentColor
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isExpanded) {
                                accentColor.copy(alpha = 0.35f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.50f)
                            }
                        ),
                        shadowElevation = if (isExpanded) 1.5.dp else 0.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        CategoryAccordionHeader(
                            name = category.name,
                            totalCount = tests?.size?.takeIf { isExpanded },
                            isExpanded = isExpanded,
                            onClick = { onToggleCategory(category) },
                            subtitle = "Tap to view recommended tests".takeIf { !isExpanded },
                            isDocked = true
                        )
                    }

                    AnimatedVisibility(
                        visible = isExpanded,
                        // Unfold/fold from the TOP, under the header.
                        enter = expandVertically(
                            animationSpec = FieldMotion.defaultSpatial(),
                            expandFrom = Alignment.Top
                        ) + fadeIn(FieldMotion.defaultEffects()),
                        exit = shrinkVertically(
                            animationSpec = FieldMotion.defaultSpatial(),
                            shrinkTowards = Alignment.Top
                        ) + fadeOut(FieldMotion.defaultEffects())
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            CategoryDescription(description = category.description)
                            when {
                                tests == null -> Unit // still loading
                                tests.isEmpty() -> EmptyRecommendationsState(category.name)
                                else -> tests.forEach { test ->
                                    key(test.id) {
                                        RecommendedTestPreviewCard(
                                            test = test,
                                            modifier = Modifier.padding(top = 8.dp)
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

@Composable
private fun RecommendedTestPreviewCard(test: FitnessTest, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column {
            TestVideoPreview(
                youtubeId = test.youtubeId,
                testName = test.name,
                height = 200.dp
            )

            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    test.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = test.unit,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (test.isHigherBetter) Icons.AutoMirrored.Filled.TrendingUp
                        else Icons.AutoMirrored.Filled.TrendingDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (test.isHigherBetter) "Higher is better" else "Lower is better",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
