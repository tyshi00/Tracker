package com.thelightphone.tracker

import androidx.compose.foundation.background
import com.thelightphone.sdk.ui.lightClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewModelScope
import com.thelightphone.sdk.InitialScreen
import com.thelightphone.sdk.LightScreen
import com.thelightphone.sdk.LightViewModel
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.SimpleLightScreen
import com.thelightphone.sdk.buildDatabase
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightBottomBar
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightScrollView
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.LightTheme
import com.thelightphone.sdk.ui.LightThemeController
import com.thelightphone.sdk.ui.LightThemeTokens
import com.thelightphone.sdk.ui.LightTopBar
import com.thelightphone.sdk.ui.LightTopBarCenter
import com.thelightphone.sdk.ui.gridUnitsAsDp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class HomeTileSpec(
    val label: String,
    val value: String,
    val unit: String? = null,
    val onClick: () -> Unit,
)

data class HomeState(
    val waterEnabled: Boolean = true,
    val waterDisplay: String = "0",
    val waterUnit: String = "ml",
    val movementEnabled: Boolean = true,
    val movementDisplay: String = "",
    val sleepEnabled: Boolean = true,
    val sleepDisplay: String = "0h 0m",
    val moodEnabled: Boolean = false,
    val moodDisplay: String = "",
    val weightEnabled: Boolean = false,
    val weightDisplay: String = "",
    val cycleEnabled: Boolean = false,
    val cycleNextDisplay: String = "",
    val notesEnabled: Boolean = false,
    val notesDisplay: String = "",
)

class HomeViewModel(
    private val repo: TrackerRepository,
    private val fileShare: com.thelightphone.sdk.LightFileShare,
) : LightViewModel<Unit>() {

    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state.asStateFlow()

    override fun onScreenShow(screen: SimpleLightScreen<Unit>) {
        reload()
    }

    /** One-tap backup from the Home bar; [onDone] runs on the main thread with success/failure. */
    fun backupNow(onDone: (Boolean) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = try {
                repo.exportBackup(fileShare, force = true)
                true
            } catch (e: Exception) {
                false
            }
            withContext(Dispatchers.Main) { onDone(ok) }
        }
    }

    fun reload() {
        viewModelScope.launch(Dispatchers.IO) {
            // Only actually restores anything the first time Home loads after a fresh
            // install with no local data yet and a backup file left behind — see
            // TrackerBackup.kt. A no-op every other time.
            repo.importBackupIfNeeded(fileShare)

            val unit = repo.getWaterUnit()
            val invertColors = repo.getInvertColors()
            if (invertColors) LightThemeController.setLightTheme()
            else LightThemeController.setDarkTheme()

            // Primes DateFormatHolder for this session — Home is the natural
            // entry point every time the app opens, so dateLabel() is
            // correct before any Date field elsewhere gets rendered.
            repo.getDateFormat()

            val waterEnabled = repo.getWaterFeatureEnabled()
            val waterMl = repo.getTodayWaterMl()

            val movementEnabled = repo.getMovementFeatureEnabled()
            val movementDisplay = if (movementEnabled) repo.getPrimaryMovementDisplay() else ""

            val sleepEnabled = repo.getSleepFeatureEnabled()
            val sleepMin = repo.getMostRecentSleepDurationMinutes() ?: 0

            val moodEnabled = repo.getMoodFeatureEnabled()
            val moodDisplay = if (moodEnabled) {
                repo.getMostRecentMoodEntry()?.let { entry ->
                    decodeMoods(entry.moods).joinToString(", ") { it.label }
                } ?: "How are you today?"
            } else {
                ""
            }

            val weightEnabled = repo.getWeightFeatureEnabled()
            val weightDisplay = if (weightEnabled) {
                val weightUnit = repo.getWeightUnit()
                repo.getMostRecentWeightEntry()?.let {
                    "${WeightConversion.format(it.weightKg, weightUnit)} ${weightUnit.label}"
                } ?: "Not set"
            } else {
                ""
            }

            val cycleEnabled = repo.getCycleFeatureEnabled()
            val cycleNextDisplay = if (cycleEnabled) {
                repo.predictNextCycleStart()?.let { dateLabel(it) } ?: "Not enough data yet"
            } else {
                ""
            }

            val notesEnabled = repo.getNotesFeatureEnabled()
            val notesDisplay = if (notesEnabled) {
                // Deliberately shows only when the last entry was made, not
                // its content — Notes can hold anything, so the Home tile
                // stays private-by-default even for someone glancing at the
                // screen over your shoulder.
                repo.getMostRecentNoteEntry()?.let { "Last entry: ${dateLabel(it.date)}" } ?: "Nothing logged yet"
            } else {
                ""
            }

            _state.value = HomeState(
                waterEnabled = waterEnabled,
                waterDisplay = WaterConversion.format(waterMl, unit),
                waterUnit = unit.label,
                movementEnabled = movementEnabled,
                movementDisplay = movementDisplay,
                sleepEnabled = sleepEnabled,
                sleepDisplay = formatSleep(sleepMin),
                moodEnabled = moodEnabled,
                moodDisplay = moodDisplay,
                weightEnabled = weightEnabled,
                weightDisplay = weightDisplay,
                cycleEnabled = cycleEnabled,
                cycleNextDisplay = cycleNextDisplay,
                notesEnabled = notesEnabled,
                notesDisplay = notesDisplay,
            )
        }
    }
}

@InitialScreen
class HomeScreen(sealedActivity: SealedLightActivity) :
    LightScreen<Unit, HomeViewModel>(sealedActivity) {

    private val repo by lazy {
        TrackerRepository.getInstance {
            lightContext.buildDatabase(TrackerDatabase::class.java, "tracker.db")
        }
    }

    override val viewModelClass: Class<HomeViewModel>
        get() = HomeViewModel::class.java

    override fun createViewModel() = HomeViewModel(repo, lightContext.fileShare)

    @Composable
    override fun Content() {
        val themeColors by LightThemeController.colors.collectAsState()
        val state by viewModel.state.collectAsState()

        LightTheme(colors = themeColors) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(LightThemeTokens.colors.background),
            ) {
                // LightTopBar renders its center text at LightTextVariant.Fine (25sp) internally
                LightTopBar(
                    center = LightTopBarCenter.Text("Tracker"),
                    modifier = Modifier.padding(bottom = 1f.gridUnitsAsDp()),
                )

                LightScrollView(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 1f.gridUnitsAsDp()),
                ) {
                    // Built as a list (rather than fixed inline blocks) since
                    // Water/Steps/Sleep can now also be turned off — with six
                    // independently-toggleable tiles, we can no longer assume
                    // any particular one is "first", so spacing is computed
                    // from whatever's actually visible instead of hardcoded
                    // between fixed neighbors.
                    val tiles = buildList {
                        if (state.waterEnabled) {
                            add(
                                HomeTileSpec("Water", state.waterDisplay, state.waterUnit) {
                                    navigateTo(screenFactory = { WaterScreen(it, repo) })
                                },
                            )
                        }
                        if (state.movementEnabled) {
                            add(
                                HomeTileSpec("Movement", state.movementDisplay) {
                                    navigateTo(screenFactory = { MovementScreen(it, repo) })
                                },
                            )
                        }
                        if (state.sleepEnabled) {
                            add(
                                HomeTileSpec("Sleep", state.sleepDisplay) {
                                    navigateTo(screenFactory = { SleepScreen(it, repo) })
                                },
                            )
                        }
                        if (state.moodEnabled) {
                            add(
                                HomeTileSpec("Mood", state.moodDisplay) {
                                    navigateTo(screenFactory = { MoodScreen(it, repo) })
                                },
                            )
                        }
                        if (state.weightEnabled) {
                            add(
                                HomeTileSpec("Weight", state.weightDisplay) {
                                    navigateTo(screenFactory = { WeightScreen(it, repo) })
                                },
                            )
                        }
                        if (state.cycleEnabled) {
                            add(
                                HomeTileSpec("Cycle", state.cycleNextDisplay) {
                                    navigateTo(screenFactory = { CycleScreen(it, repo) })
                                },
                            )
                        }
                        if (state.notesEnabled) {
                            add(
                                HomeTileSpec("Notes", state.notesDisplay) {
                                    navigateTo(screenFactory = { NotesScreen(it, repo) })
                                },
                            )
                        }
                    }

                    tiles.forEachIndexed { index, tile ->
                        if (index != 0) {
                            Spacer(modifier = Modifier.height(2f.gridUnitsAsDp()))
                        }
                        TrackerHomeItem(
                            label = tile.label,
                            value = tile.value,
                            unit = tile.unit,
                            onClick = tile.onClick,
                        )
                    }
                }

                LightBottomBar(
                    items = listOf(
                        LightBarButton.LightIcon(
                            icon = LightIcons.SETTINGS,
                            onClick = { navigateTo(screenFactory = { SettingsScreen(it, repo) }) },
                        ),
                        LightBarButton.LightIcon(
                            icon = LightIcons.BACKUP,
                            onClick = {
                                viewModel.backupNow { ok ->
                                    navigateTo(screenFactory = { BackupDoneScreen(it, ok) })
                                }
                            },
                        ),
                    ),
                )
            }
        }
    }
}

@Composable
private fun TrackerHomeItem(
    label: String,
    value: String,
    unit: String? = null,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .lightClickable(onClick = onClick)
            .padding(vertical = 0.5f.gridUnitsAsDp()),
    ) {
        // SDK Detail variant (20sp) — matches ic icon label usage in UiDemoIconsScreen
        LightText(
            text = label.uppercase(),
            variant = LightTextVariant.Detail,
            lighten = true,
        )
        // SDK Heading variant (38sp) — primary display value, matches WeatherHomeScreen usage
        LightText(
            text = value,
            variant = LightTextVariant.Heading,
        )
        if (unit != null) {
            // SDK Fine variant (25sp) — secondary label, matches AuthenticatorAccountScreen
            LightText(
                text = unit,
                variant = LightTextVariant.Fine,
                lighten = true,
            )
        }
    }
}
