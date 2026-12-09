package com.thelightphone.tracker

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewModelScope
import com.thelightphone.sdk.LightScreen
import com.thelightphone.sdk.LightViewModel
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.SimpleLightScreen
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextField
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.gridUnitsAsDp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

// Water and Movement (Steps / Laps / Distance / Time) keep one running total per day, so
// "reviewing entries" means listing days. Each day can be corrected (its total replaced) or
// deleted outright.

// ── Review list ──────────────────────────────────────────────────────────────

data class DayTotalItem(val date: String, val display: String)

data class DayTotalsReviewState(
    val items: List<DayTotalItem> = emptyList(),
    val loaded: Boolean = false,
)

class DayTotalsReviewViewModel(
    private val repo: TrackerRepository,
    private val kind: DayTotalKind,
) : LightViewModel<Unit>() {
    private val _state = MutableStateFlow(DayTotalsReviewState())
    val state: StateFlow<DayTotalsReviewState> = _state.asStateFlow()

    // Reloads every time the screen shows, so returning from an edit/delete refreshes the list.
    override fun onScreenShow(screen: SimpleLightScreen<Unit>) {
        viewModelScope.launch(Dispatchers.IO) {
            val waterUnit = repo.getWaterUnit()
            val distanceUnit = repo.getDistanceUnit()
            val items = repo.getDayTotals(kind).map { (date, value) ->
                DayTotalItem(date, formatDayTotal(kind, value, waterUnit, distanceUnit))
            }
            _state.value = DayTotalsReviewState(items = items, loaded = true)
        }
    }
}

fun formatDayTotal(kind: DayTotalKind, value: Double, waterUnit: WaterUnit, distanceUnit: DistanceUnit): String =
    when (kind) {
        DayTotalKind.WATER -> "${WaterConversion.format(value, waterUnit)} ${waterUnit.label}"
        DayTotalKind.STEPS, DayTotalKind.LAPS -> "%,d".format(value.toInt())
        DayTotalKind.DISTANCE -> "${DistanceConversion.format(value, distanceUnit)} ${distanceUnit.label}"
        DayTotalKind.TIME -> formatSleep(value.toInt())
    }

class DayTotalsReviewScreen(
    sealedActivity: SealedLightActivity,
    private val repo: TrackerRepository,
    private val kind: DayTotalKind,
) : LightScreen<Unit, DayTotalsReviewViewModel>(sealedActivity) {

    override val viewModelClass: Class<DayTotalsReviewViewModel>
        get() = DayTotalsReviewViewModel::class.java

    override fun createViewModel() = DayTotalsReviewViewModel(repo, kind)

    @Composable
    override fun Content() {
        val state by viewModel.state.collectAsState()

        ScreenScaffold(
            title = "${kind.label} entries",
            onBack = { goBack() },
            emptyMessage = if (state.loaded && state.items.isEmpty()) {
                "No ${kind.label.lowercase()} logged yet."
            } else {
                null
            },
        ) {
            LightText(
                text = "Tap a day to edit or delete its total.",
                variant = LightTextVariant.Fine,
                lighten = true,
            )
            Spacer(modifier = Modifier.height(0.5f.gridUnitsAsDp()))
            state.items.forEach { item ->
                ReviewRow(
                    title = dateLabel(item.date),
                    subtitle = item.display,
                    onClick = {
                        navigateTo(screenFactory = { DayTotalEditScreen(it, repo, kind, item.date) })
                    },
                )
            }
        }
    }
}

// ── Edit one day ─────────────────────────────────────────────────────────────

data class DayTotalEditState(
    val loaded: Boolean = false,
    val amountText: String = "",
    val hoursText: String = "",
    val minutesText: String = "",
    val unitLabel: String = "",
    val message: String? = null,
    val done: Boolean = false,
)

class DayTotalEditViewModel(
    private val repo: TrackerRepository,
    private val kind: DayTotalKind,
    private val date: String,
) : LightViewModel<Unit>() {
    private val _state = MutableStateFlow(DayTotalEditState())
    val state: StateFlow<DayTotalEditState> = _state.asStateFlow()

    private var loadedOnce = false
    private var waterUnit = WaterUnit.ML
    private var distanceUnit = DistanceUnit.MILES

    // What the fields showed when loaded. If the person leaves the amount untouched, the stored
    // value is kept exactly rather than being round-tripped through a rounded display number.
    private var originalRaw = 0.0
    private var originalAmountText = ""

    // Loads once: later onScreenShow calls (returning from the number editor) must not
    // overwrite what was just typed.
    override fun onScreenShow(screen: SimpleLightScreen<Unit>) {
        if (loadedOnce) return
        loadedOnce = true
        viewModelScope.launch(Dispatchers.IO) {
            waterUnit = repo.getWaterUnit()
            distanceUnit = repo.getDistanceUnit()
            originalRaw = repo.getDayTotal(kind, date)
            var amountText = ""
            var hoursText = ""
            var minutesText = ""
            var unitLabel = ""
            when (kind) {
                DayTotalKind.WATER -> {
                    amountText = plainNumber(WaterConversion.fromMl(originalRaw, waterUnit))
                    unitLabel = waterUnit.label
                }
                DayTotalKind.STEPS, DayTotalKind.LAPS -> amountText = originalRaw.toInt().toString()
                DayTotalKind.DISTANCE -> {
                    amountText = plainNumber(DistanceConversion.fromMeters(originalRaw, distanceUnit))
                    unitLabel = distanceUnit.label
                }
                DayTotalKind.TIME -> {
                    hoursText = (originalRaw.toInt() / 60).toString()
                    minutesText = (originalRaw.toInt() % 60).toString()
                }
            }
            originalAmountText = amountText
            _state.value = DayTotalEditState(
                loaded = true,
                amountText = amountText,
                hoursText = hoursText,
                minutesText = minutesText,
                unitLabel = unitLabel,
            )
        }
    }

    fun setAmount(value: String) {
        _state.value = _state.value.copy(amountText = value, message = null)
    }

    fun setHours(value: String) {
        _state.value = _state.value.copy(hoursText = value, message = null)
    }

    fun setMinutes(value: String) {
        _state.value = _state.value.copy(minutesText = value, message = null)
    }

    fun save() {
        val s = _state.value
        val newRaw: Double? = when (kind) {
            DayTotalKind.WATER -> s.amountText.toDoubleOrNull()?.let {
                if (s.amountText == originalAmountText) originalRaw else WaterConversion.toMl(it, waterUnit)
            }
            DayTotalKind.DISTANCE -> s.amountText.toDoubleOrNull()?.let {
                if (s.amountText == originalAmountText) originalRaw else DistanceConversion.toMeters(it, distanceUnit)
            }
            DayTotalKind.STEPS, DayTotalKind.LAPS -> s.amountText.toIntOrNull()?.toDouble()
            DayTotalKind.TIME -> {
                val h = if (s.hoursText.isBlank()) 0 else s.hoursText.toIntOrNull()
                val m = if (s.minutesText.isBlank()) 0 else s.minutesText.toIntOrNull()
                if (h == null || m == null) null else (h * 60 + m).toDouble()
            }
        }
        if (newRaw == null || newRaw <= 0.0) {
            _state.value = s.copy(message = "Enter an amount above 0, or use DELETE to remove this day.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            repo.setDayTotal(kind, date, newRaw)
            _state.value = _state.value.copy(done = true)
        }
    }

    fun delete() {
        viewModelScope.launch(Dispatchers.IO) {
            repo.deleteDayTotal(kind, date)
            _state.value = _state.value.copy(done = true)
        }
    }
}

class DayTotalEditScreen(
    sealedActivity: SealedLightActivity,
    private val repo: TrackerRepository,
    private val kind: DayTotalKind,
    private val date: String,
) : LightScreen<Unit, DayTotalEditViewModel>(sealedActivity) {

    override val viewModelClass: Class<DayTotalEditViewModel>
        get() = DayTotalEditViewModel::class.java

    override fun createViewModel() = DayTotalEditViewModel(repo, kind, date)

    @Composable
    override fun Content() {
        val state by viewModel.state.collectAsState()

        LaunchedEffect(state.done) {
            if (state.done) goBack()
        }

        ScreenScaffold(
            title = "Edit ${kind.label.lowercase()}",
            onBack = { goBack() },
            bottomItems = editBottomItems(
                onSave = { viewModel.save() },
                onDelete = {
                    navigateTo(
                        screenFactory = { deleteConfirmScreen(it, "day's ${kind.label.lowercase()} total") },
                        resultCallback = { confirmed ->
                            if (confirmed == true) viewModel.delete()
                        },
                    )
                },
            ),
        ) {
            StatRow(label = "Date", value = dateLabel(date))
            Spacer(modifier = Modifier.height(0.5f.gridUnitsAsDp()))

            if (kind == DayTotalKind.TIME) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    LightTextField(
                        label = "Hours",
                        value = state.hoursText,
                        placeholder = "0",
                        onClick = {
                            navigateTo(
                                screenFactory = {
                                    NumberEditorScreen(it, title = "Hours", initialValue = state.hoursText)
                                },
                                resultCallback = { result -> if (result != null) viewModel.setHours(result) },
                            )
                        },
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.weight(0.2f))
                    LightTextField(
                        label = "Minutes",
                        value = state.minutesText,
                        placeholder = "0",
                        onClick = {
                            navigateTo(
                                screenFactory = {
                                    NumberEditorScreen(it, title = "Minutes", initialValue = state.minutesText)
                                },
                                resultCallback = { result -> if (result != null) viewModel.setMinutes(result) },
                            )
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                val isDecimal = kind == DayTotalKind.WATER || kind == DayTotalKind.DISTANCE
                LightTextField(
                    label = if (state.unitLabel.isNotEmpty()) "Total (${state.unitLabel})" else "Total",
                    value = state.amountText,
                    placeholder = "0",
                    onClick = {
                        navigateTo(
                            screenFactory = {
                                NumberEditorScreen(
                                    it,
                                    title = "Total",
                                    initialValue = state.amountText,
                                    isDecimal = isDecimal,
                                )
                            },
                            resultCallback = { result -> if (result != null) viewModel.setAmount(result) },
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            state.message?.let { message ->
                Spacer(modifier = Modifier.height(1f.gridUnitsAsDp()))
                LightText(text = message, variant = LightTextVariant.Fine, lighten = true)
            }
        }
    }
}
