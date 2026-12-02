@file:Suppress("TooManyFunctions")

package com.gokova.myanimelist.feature.recommendation.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gokova.myanimelist.core.ui.component.AnimePosterPreviewDialog
import com.gokova.myanimelist.core.ui.preview.StandardPreviews
import com.gokova.myanimelist.core.ui.theme.MyAnimeListTheme
import com.gokova.myanimelist.core.ui.theme.spacing
import com.gokova.myanimelist.feature.recommendation.R
import com.gokova.myanimelist.feature.recommendation.domain.model.RecommendationType
import com.gokova.myanimelist.feature.recommendation.presentation.components.HeaderSortConfig
import com.gokova.myanimelist.feature.recommendation.presentation.components.NotInterestedBottomSheet
import com.gokova.myanimelist.feature.recommendation.presentation.components.NotInterestedSheetData
import com.gokova.myanimelist.feature.recommendation.presentation.components.PosterPreviewData
import com.gokova.myanimelist.feature.recommendation.presentation.components.RecommendationBodyContent
import com.gokova.myanimelist.feature.recommendation.presentation.components.RecommendationEmptyState
import com.gokova.myanimelist.feature.recommendation.presentation.components.RecommendationHeader
import com.gokova.myanimelist.feature.recommendation.presentation.components.RecommendationHeaderConfig
import com.gokova.myanimelist.feature.recommendation.presentation.components.RecommendationItemActions
import com.gokova.myanimelist.feature.recommendation.presentation.components.RecommendationLabActions
import com.gokova.myanimelist.feature.recommendation.presentation.components.RecommendationLabBottomSheet
import com.gokova.myanimelist.feature.recommendation.presentation.components.RecommendationPillSelector

private val EXPANDED_WIDTH_BREAKPOINT = 600.dp

@Composable
fun RecommendationScreen(
    modifier: Modifier = Modifier,
    onAnimeClick: (Long) -> Unit = {},
    viewModel: RecommendationViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    RecommendationSideEffects(
        viewModel = viewModel,
        snackbarHostState = snackbarHostState,
    )

    RecommendationContent(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        onAnimeClick = onAnimeClick,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}

@Composable
private fun RecommendationSideEffects(
    viewModel: RecommendationViewModel,
    snackbarHostState: SnackbarHostState,
) {
    val resources = LocalResources.current
    LaunchedEffect(viewModel) {
        viewModel.sideEffects.collect { effect ->
            when (effect) {
                is RecommendationSideEffect.ShowUndoNotInterestedSnackbar -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    val result =
                        snackbarHostState.showSnackbar(
                            message =
                                resources.getString(
                                    R.string.recommendation_snackbar_marked_not_interested,
                                    effect.animeTitle,
                                ),
                            actionLabel =
                                resources.getString(
                                    R.string.recommendation_snackbar_undo,
                                ),
                            duration = SnackbarDuration.Short,
                        )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.onEvent(
                            RecommendationUiEvent.UndoNotInterested(effect.animeId),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RecommendationContent(
    uiState: RecommendationUiState,
    onEvent: (RecommendationUiEvent) -> Unit,
    modifier: Modifier = Modifier,
    onAnimeClick: (Long) -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    var previewPoster by remember { mutableStateOf<PosterPreviewData?>(null) }
    var activeNotInterestedAnime by remember { mutableStateOf<NotInterestedSheetData?>(null) }
    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current
    val screenHeightDp = with(density) { windowInfo.containerSize.height.toDp() }
    val isCompactHeight = screenHeightDp < 480.dp

    val itemActions =
        remember(onAnimeClick) {
            RecommendationItemActions(
                onPosterClick = { previewPoster = it },
                onAnimeClick = onAnimeClick,
                onNotInterested = { activeNotInterestedAnime = it },
            )
        }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            RecommendationPillHeader(
                selectedType = uiState.selectedType,
                onSelectType = { onEvent(RecommendationUiEvent.SelectType(it)) },
                isCompact = isCompactHeight,
            )

            RecommendationStateContent(
                uiState = uiState,
                onEvent = onEvent,
                itemActions = itemActions,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    RecommendationOverlays(
        previewPoster = previewPoster,
        activeNotInterestedAnime = activeNotInterestedAnime,
        onDismissPreview = { previewPoster = null },
        onDismissNotInterested = { activeNotInterestedAnime = null },
        onMarkNotInterested = { sheetData ->
            onEvent(
                RecommendationUiEvent.MarkNotInterested(
                    animeId = sheetData.animeId,
                    title = sheetData.title,
                    titleEnglish = sheetData.titleEnglish,
                    pictureUrl = sheetData.pictureUrl,
                ),
            )
            activeNotInterestedAnime = null
        },
    )

    RecommendationLabOverlay(uiState = uiState, onEvent = onEvent)
}

@Composable
private fun RecommendationLabOverlay(
    uiState: RecommendationUiState,
    onEvent: (RecommendationUiEvent) -> Unit,
) {
    if (uiState.isLabOpen) {
        val matchCount =
            uiState.labPreviewCount
                ?: (uiState as? RecommendationUiState.Success)?.recommendations?.size
                ?: 0
        RecommendationLabBottomSheet(
            config = uiState.labConfig,
            matchCount = matchCount,
            selectedType = uiState.selectedType,
            actions =
                remember(onEvent, uiState.labConfig) {
                    RecommendationLabActions(
                        onConfigChange = { onEvent(RecommendationUiEvent.UpdateLabDraft(it)) },
                        onApply = {
                            onEvent(RecommendationUiEvent.ApplyLabConfig(uiState.labConfig))
                        },
                        onReset = { onEvent(RecommendationUiEvent.ResetLabConfig) },
                        onDismissRequest = { onEvent(RecommendationUiEvent.CloseLab) },
                    )
                },
        )
    }
}

@Composable
private fun RecommendationPillHeader(
    selectedType: RecommendationType,
    onSelectType: (RecommendationType) -> Unit,
    modifier: Modifier = Modifier,
    isCompact: Boolean = false,
) {
    val verticalPadding =
        if (isCompact) MaterialTheme.spacing.extraSmall else MaterialTheme.spacing.small
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(
                    horizontal = MaterialTheme.spacing.screenHorizontal,
                    vertical = verticalPadding,
                ),
        contentAlignment = Alignment.Center,
    ) {
        RecommendationPillSelector(
            selectedType = selectedType,
            onTypeSelected = onSelectType,
            compact = isCompact,
        )
    }
}

@Composable
private fun RecommendationOverlays(
    previewPoster: PosterPreviewData?,
    activeNotInterestedAnime: NotInterestedSheetData?,
    onDismissPreview: () -> Unit,
    onDismissNotInterested: () -> Unit,
    onMarkNotInterested: (NotInterestedSheetData) -> Unit,
) {
    previewPoster?.let { poster ->
        AnimePosterPreviewDialog(
            thumbnailUrl = poster.thumbnailUrl,
            largeImageUrl = poster.largeImageUrl,
            title = poster.title,
            onDismiss = onDismissPreview,
        )
    }

    activeNotInterestedAnime?.let { sheetData ->
        NotInterestedBottomSheet(
            sheetData = sheetData,
            onNotInterested = { onMarkNotInterested(sheetData) },
            onDismissRequest = onDismissNotInterested,
        )
    }
}

@Composable
private fun RecommendationStateContent(
    uiState: RecommendationUiState,
    onEvent: (RecommendationUiEvent) -> Unit,
    itemActions: RecommendationItemActions,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        when (uiState) {
            is RecommendationUiState.Loading -> {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }
            is RecommendationUiState.EmptyInsufficientData -> {
                RecommendationEmptyState(
                    titleRes = R.string.recommendation_empty_insufficient_title,
                    subtitleRes = R.string.recommendation_empty_insufficient_subtitle,
                )
            }
            is RecommendationUiState.EmptyAllCaughtUp -> {
                RecommendationAllCaughtUpContent(
                    uiState = uiState,
                    onEvent = onEvent,
                )
            }
            is RecommendationUiState.Calculating -> {
                RecommendationCalculatingState(
                    selectedType = uiState.selectedType,
                    onRestartClick = { onEvent(RecommendationUiEvent.Refresh) },
                )
            }
            is RecommendationUiState.Error -> {
                RecommendationEmptyState(
                    titleRes = R.string.recommendation_error_title,
                    subtitleRes = R.string.recommendation_error_subtitle,
                    actionButtonTextRes = R.string.recommendation_btn_retry,
                    onActionClick = { onEvent(RecommendationUiEvent.Refresh) },
                )
            }
            is RecommendationUiState.Success -> {
                RecommendationSuccessContent(
                    state = uiState,
                    onEvent = onEvent,
                    itemActions = itemActions,
                )
            }
        }
    }
}

@Composable
private fun RecommendationAllCaughtUpContent(
    uiState: RecommendationUiState.EmptyAllCaughtUp,
    onEvent: (RecommendationUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isNewSeasons = uiState.selectedType == RecommendationType.NEW_SEASONS
    val hasCustomLabFilters = !isNewSeasons && !uiState.labConfig.isDefault
    Column(modifier = modifier.fillMaxSize()) {
        if (!isNewSeasons) {
            RecommendationHeader(
                config =
                    RecommendationHeaderConfig(
                        count = 0,
                        selectedType = uiState.selectedType,
                    ),
                onRefreshClick = { onEvent(RecommendationUiEvent.Refresh) },
                labConfig = uiState.labConfig,
                onTuneClick = { onEvent(RecommendationUiEvent.OpenLab) },
            )
        }
        RecommendationEmptyState(
            titleRes =
                if (isNewSeasons) {
                    R.string.new_seasons_empty_all_caught_up_title
                } else {
                    R.string.recommendation_empty_all_caught_up_title
                },
            subtitleRes =
                if (isNewSeasons) {
                    R.string.new_seasons_empty_all_caught_up_subtitle
                } else {
                    R.string.recommendation_empty_all_caught_up_subtitle
                },
            actionButtonTextRes =
                if (hasCustomLabFilters) {
                    R.string.recommendation_lab_reset
                } else {
                    R.string.recommendation_btn_calculate_now
                },
            onActionClick = {
                if (hasCustomLabFilters) {
                    onEvent(RecommendationUiEvent.ResetLabConfig)
                } else {
                    onEvent(RecommendationUiEvent.CalculateNow)
                }
            },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun RecommendationCalculatingState(
    selectedType: RecommendationType,
    onRestartClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isNewSeasons = selectedType == RecommendationType.NEW_SEASONS
    val titleRes =
        if (isNewSeasons) {
            R.string.new_seasons_calculating_title
        } else {
            R.string.recommendation_calculating_title
        }
    val subtitleRes =
        if (isNewSeasons) {
            R.string.new_seasons_calculating_subtitle
        } else {
            R.string.recommendation_calculating_subtitle
        }
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .padding(MaterialTheme.spacing.screenHorizontal),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(MaterialTheme.spacing.large))
        Text(
            text = stringResource(titleRes),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(MaterialTheme.spacing.small))
        Text(
            text = stringResource(subtitleRes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(MaterialTheme.spacing.large))
        OutlinedButton(onClick = onRestartClick) {
            Text(text = stringResource(R.string.recommendation_btn_refresh))
        }
    }
}

@Composable
private fun RecommendationSuccessContent(
    state: RecommendationUiState.Success,
    onEvent: (RecommendationUiEvent) -> Unit,
    itemActions: RecommendationItemActions,
    modifier: Modifier = Modifier,
) {
    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current
    val screenWidthDp = with(density) { windowInfo.containerSize.width.toDp() }
    val screenHeightDp = with(density) { windowInfo.containerSize.height.toDp() }
    val isExpanded = screenWidthDp >= EXPANDED_WIDTH_BREAKPOINT
    val isCompactHeight = screenHeightDp < 480.dp

    Column(modifier = modifier.fillMaxSize()) {
        val count =
            if (state.selectedType == RecommendationType.NEW_SEASONS) {
                state.newSeasons.size
            } else {
                state.recommendations.size
            }

        val sortConfig =
            if (state.selectedType == RecommendationType.NEW_SEASONS) {
                HeaderSortConfig(
                    selectedSort = state.newSeasonSort,
                    onSortSelected = { onEvent(RecommendationUiEvent.SelectNewSeasonSort(it)) },
                )
            } else {
                null
            }

        RecommendationHeader(
            config =
                RecommendationHeaderConfig(
                    count = count,
                    selectedType = state.selectedType,
                    sortConfig = sortConfig,
                    compact = isCompactHeight,
                    isRefreshing = state.isRefreshing,
                    isQueued = state.isQueued,
                ),
            onRefreshClick = { onEvent(RecommendationUiEvent.Refresh) },
            labConfig = state.labConfig,
            onTuneClick = { onEvent(RecommendationUiEvent.OpenLab) },
        )

        RecommendationBodyContent(
            state = state,
            isExpanded = isExpanded,
            itemActions = itemActions,
            modifier = Modifier.weight(1f),
        )
    }
}

@StandardPreviews
@Composable
fun RecommendationScreenPreview(
    @PreviewParameter(RecommendationUiStatePreviewParameterProvider::class)
    state: RecommendationUiState,
) {
    MyAnimeListTheme {
        RecommendationContent(
            uiState = state,
            onEvent = {},
        )
    }
}
