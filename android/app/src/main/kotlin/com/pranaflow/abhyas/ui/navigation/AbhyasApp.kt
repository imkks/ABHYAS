package com.pranaflow.abhyas.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.pranaflow.abhyas.ui.components.AbhyasTab
import com.pranaflow.abhyas.ui.components.MinimalCheckinDialog
import com.pranaflow.abhyas.ui.components.MinimalPreferencesDialog
import com.pranaflow.abhyas.ui.components.QuietBottomBar
import com.pranaflow.abhyas.ui.screens.EditCircuitScreen
import com.pranaflow.abhyas.ui.screens.ExerciseConfigScreen
import com.pranaflow.abhyas.ui.screens.ExploreScreen
import com.pranaflow.abhyas.ui.screens.PracticePlayerScreen
import com.pranaflow.abhyas.ui.screens.ProgressScreen
import com.pranaflow.abhyas.ui.screens.TodayScreen
import com.pranaflow.abhyas.ui.state.AbhyasViewModel
import com.pranaflow.abhyas.ui.state.ConfigTarget
import com.pranaflow.abhyas.ui.theme.AbhyasColors
import com.pranaflow.abhyas.ui.theme.QuietPrecisionTheme

private const val ROUTE_EDIT_CIRCUIT = "edit_circuit"
private const val ROUTE_CONFIGURE_EXERCISE = "configure_exercise"
private const val ROUTE_PLAYER = "player"

@Composable
fun AbhyasApp() {
    val context = LocalContext.current
    val viewModel: AbhyasViewModel = viewModel(factory = AbhyasViewModel.Factory(context))
    val state by viewModel.uiState.collectAsState()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    var showPreferences by remember { mutableStateOf(false) }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: AbhyasTab.TODAY.route

    LaunchedEffect(state.statusBanner) {
        val msg = state.statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    LaunchedEffect(state.player.isActive) {
        if (state.player.isActive && currentRoute != ROUTE_PLAYER) {
            navController.navigate(ROUTE_PLAYER) { launchSingleTop = true }
        }
    }

    val isFullScreenFlow = currentRoute == ROUTE_EDIT_CIRCUIT ||
        currentRoute == ROUTE_CONFIGURE_EXERCISE ||
        currentRoute == ROUTE_PLAYER
    val selectedTab = AbhyasTab.entries.firstOrNull { it.route == currentRoute } ?: AbhyasTab.TODAY

    QuietPrecisionTheme {
        Scaffold(
            containerColor = AbhyasColors.Canvas,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!isFullScreenFlow) {
                    QuietBottomBar(
                        currentTab = selectedTab,
                        onTabSelected = { tab ->
                            navController.navigate(tab.route) {
                                popUpTo(AbhyasTab.TODAY.route) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                    )
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                NavHost(
                    navController = navController,
                    startDestination = AbhyasTab.TODAY.route,
                ) {
                    composable(AbhyasTab.TODAY.route) {
                        TodayScreen(
                            state = state,
                            onSelectSlot = viewModel::selectCircuitSlot,
                            onBeginCircuit = { slot -> viewModel.startCircuit(slot) },
                            onEditCircuit = { slot ->
                                viewModel.openCircuitEditor(slot)
                                navController.navigate(ROUTE_EDIT_CIRCUIT)
                            },
                        )
                    }

                    composable(AbhyasTab.EXPLORE.route) {
                        ExploreScreen(
                            state = state,
                            onSelectCategory = viewModel::selectExploreCategory,
                            onOpenExercise = { id ->
                                viewModel.openExerciseConfig(id)
                                navController.navigate(ROUTE_CONFIGURE_EXERCISE)
                            },
                        )
                    }

                    composable(AbhyasTab.PROGRESS.route) {
                        ProgressScreen(
                            state = state,
                            onShiftMonth = { delta -> viewModel.shiftProgressMonth(delta) },
                            onOpenPreferences = { showPreferences = true },
                        )
                    }

                    composable(ROUTE_EDIT_CIRCUIT) {
                        EditCircuitScreen(
                            state = state,
                            onClose = { navController.popBackStack() },
                            onSelectSlot = viewModel::selectEditorSlot,
                            onResetToDefault = viewModel::resetDraftCircuitToDefault,
                            onMoveStep = viewModel::moveDraftStep,
                            onAdjustStepDuration = viewModel::adjustDraftStepDuration,
                            onRemoveStep = viewModel::removeDraftStep,
                            onConfigureStep = { index ->
                                viewModel.openCircuitStepConfig(index)
                                navController.navigate(ROUTE_CONFIGURE_EXERCISE)
                            },
                            onAddExercise = viewModel::addExerciseToDraft,
                            onSaveCircuit = {
                                viewModel.saveDraftCircuit()
                                navController.popBackStack()
                            },
                        )
                    }

                    composable(ROUTE_CONFIGURE_EXERCISE) {
                        val target = state.activeConfigTarget
                        if (target != null) {
                            ExerciseConfigScreen(
                                target = target,
                                mantras = state.mantras,
                                downloadedNidraDurations = state.downloadedNidraDurations,
                                onBack = {
                                    viewModel.clearActiveConfigTarget()
                                    navController.popBackStack()
                                },
                                onAddCustomMantra = viewModel::addCustomMantra,
                                onConfirm = { configured ->
                                    when (target) {
                                        is ConfigTarget.StandaloneExercise -> {
                                            viewModel.saveAndStartExercise(configured)
                                            navController.navigate(ROUTE_PLAYER) {
                                                popUpTo(ROUTE_CONFIGURE_EXERCISE) { inclusive = true }
                                            }
                                        }
                                        is ConfigTarget.CircuitStep -> {
                                            viewModel.applyConfigToCircuitStep(configured)
                                            navController.popBackStack()
                                        }
                                    }
                                },
                            )
                        }
                    }

                    composable(ROUTE_PLAYER) {
                        PracticePlayerScreen(
                            state = state,
                            onClose = {
                                viewModel.closePlayerWithoutCheckin()
                                if (viewModel.uiState.value.pendingCheckin == null) {
                                    navController.popBackStack()
                                }
                            },
                            onTogglePause = viewModel::togglePlayerPause,
                            onSkipTransition = viewModel::skipPlayerTransition,
                            onSkipStep = viewModel::skipCurrentStep,
                            onReturnToNaturalBreath = viewModel::returnToNaturalBreathAndStop,
                            onCycleGuidanceMode = viewModel::cyclePlayerGuidanceMode,
                            onCycleSoundPalette = viewModel::cyclePlayerSoundPalette,
                            onToggleHaptics = viewModel::togglePlayerHaptics,
                            onTapMalaBead = viewModel::tapMalaBead,
                            onSelectJapaStage = viewModel::selectPlayerJapaStage,
                        )
                    }
                }
            }
        }

        if (showPreferences) {
            MinimalPreferencesDialog(
                audioPreferences = state.audioPreferences,
                reminderSettings = state.reminderSettings,
                onToggleVoice = viewModel::toggleVoiceEnabled,
                onToggleBells = viewModel::toggleBellsEnabled,
                onToggleHaptics = viewModel::toggleHaptics,
                onToggleTanpura = viewModel::toggleTanpuraDrone,
                onUpdateReminders = viewModel::saveReminderSettings,
                onDismiss = { showPreferences = false },
            )
        }

        state.pendingCheckin?.let { pending ->
            MinimalCheckinDialog(
                practiceName = pending.practiceName,
                durationSeconds = pending.durationSeconds,
                onSkip = {
                    viewModel.dismissCheckin()
                    if (currentRoute == ROUTE_PLAYER) {
                        navController.popBackStack()
                    }
                },
                onSave = { feeling, note ->
                    viewModel.submitPostSessionCheckin(feeling, note)
                    if (currentRoute == ROUTE_PLAYER) {
                        navController.popBackStack()
                    }
                },
            )
        }
    }
}
