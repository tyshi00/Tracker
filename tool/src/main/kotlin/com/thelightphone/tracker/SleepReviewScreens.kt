package com.thelightphone.tracker

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import com.thelightphone.sdk.ui.lightClickable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** "11:30 PM" or "23:30", following the person's chosen time format. */
fun clockLabel(minutesSinceMidnight: Int, format: TimeFormat): String {
    val (hour, minute, ampm) = decomposeClockMinutes(minutesSinceMidnight, format)
    val mm = minute.padStart(2, '0')
    return if (ampm != null) "$hour:$mm ${ampm.label}" else "$hour:$mm"
}

// ── Review list ──────────────────────────────────────────────────────────────

data class SleepReviewItem(val id: Long, val title: String, val subtitle: String)

data class SleepReviewState(
    val items: List<SleepReviewItem> = emptyList(),
    val loaded: Boolean = false,
)

class SleepReviewViewModel(private val repo: TrackerRepository) : LightViewModel<Unit>() {
    private val _state = MutableStateFlow(SleepReviewState())
    val state: StateFlow<SleepReviewState> = _state.asStateFlow()

    // Reloads on every show so returning from an edit/delete refreshes the list.
    override fun onScreenShow(screen: SimpleLightScreen<Unit>) {
        viewModelScope.launch(Dispatchers.IO) {
            val format = repo.getTimeFormat()
            val items = repo.getSleepHistory(limit = 500).map { entry ->
                val bed = clockLabel(entry.bedTimeMinutes, format)
                val wake = entry.wakeTimeMinutes?.let { clockLabel(it, format) }
                val subtitle = if (wake != null) {
                    val duration = entry.durationMinutes?.let { " · ${formatSleep(it)}" } ?: ""
                    "Bed $bed → wake $wake$duration"
                } else {
                    "Bed $bed · wake time not logged yet"
                }
                SleepReviewItem(entry.id, dateLabel(entry.bedDate), subtitle)
            }
            _state.value = SleepReviewState(items = items, loaded = true)
        }
    }
}

class SleepReviewScreen(
    sealedActivity: SealedLightActivity,
    private val repo: TrackerRepository,
) : LightScreen<Unit, SleepReviewViewModel>(sealedActivity) {

    override val viewModelClass: Class<SleepReviewViewModel>
        get() = SleepReviewViewModel::class.java

    override fun createViewModel() = SleepReviewViewModel(repo)

    @Composable
    override fun Content() {
        val state by viewModel.state.collectAsState()

        ScreenScaffold(
            title = "Sleep entries",
            onBack = { goBack() },
            emptyMessage = if (state.loaded && state.items.isEmpty()) "No sleep logged yet." else null,
        ) {
            LightText(
                text = "Tap an entry to edit or delete it.",
                variant = LightTextVariant.Fine,
                lighten = true,
            )
            Spacer(modifier = Modifier.height(0.5f.gridUnitsAsDp()))
            state.items.forEach { item ->
                ReviewRow(
                    title = item.title,
                    subtitle = item.subtitle,
                    onClick = {
                        navigateTo(screenFactory = { SleepEditScreen(it, repo, item.id) })
                    },
                )
            }
        }
    }
}

// ── Edit one entry ───────────────────────────────────────────────────────────

data class SleepEditState(
    val loaded: Boolean = false,
    val timeFormat: TimeFormat = TimeFormat.AM_PM,
    val bedDate: String = todayStr(),
    val bedHour: String = "",
    val bedMinute: String = "",
    val bedAmPm: AmPm? = null,
    val wakeDate: String = todayStr(),
    val wakeHour: String = "",
    val wakeMinute: String = "",
    val wakeAmPm: AmPm? = null,
    val message: String? = null,
    val done: Boolean = false,
)

class SleepEditViewModel(
    private val repo: TrackerRepository,
    private val entryId: Long,
) : LightViewModel<Unit>() {
    private val _state = MutableStateFlow(SleepEditState())
    val state: StateFlow<SleepEditState> = _state.asStateFlow()

    private var loadedOnce = false

    // Loads once: later onScreenShow calls (returning from a picker) must not overwrite edits.
    override fun onScreenShow(screen: SimpleLightScreen<Unit>) {
        if (loadedOnce) return
        loadedOnce = true
        viewModelScope.launch(Dispatchers.IO) {
            val format = repo.getTimeFormat()
            val entry = repo.getSleepEntry(entryId)
            if (entry == null) {
                _state.value = _state.value.copy(done = true)
                return@launch
            }
            val (bedHour, bedMinute, bedAmPm) = decomposeClockMinutes(entry.bedTimeMinutes, format)
            var next = SleepEditState(
                loaded = true,
                timeFormat = format,
                bedDate = entry.bedDate,
                bedHour = bedHour,
                bedMinute = bedMinute,
                bedAmPm = bedAmPm,
                wakeDate = entry.wakeDate ?: entry.bedDate,
            )
            entry.wakeTimeMinutes?.let {
                val (h, m, a) = decomposeClockMinutes(it, format)
                next = next.copy(wakeHour = h, wakeMinute = m, wakeAmPm = a)
            }
            _state.value = next
        }
    }

    fun setBedDate(v: String) { _state.value = _state.value.copy(bedDate = v, message = null) }
    fun setBedHour(v: String) { _state.value = _state.value.copy(bedHour = v, message = null) }
    fun setBedMinute(v: String) { _state.value = _state.value.copy(bedMinute = v, message = null) }
    fun setBedAmPm(v: AmPm) { _state.value = _state.value.copy(bedAmPm = v, message = null) }
    fun setWakeDate(v: String) { _state.value = _state.value.copy(wakeDate = v, message = null) }
    fun setWakeHour(v: String) { _state.value = _state.value.copy(wakeHour = v, message = null) }
    fun setWakeMinute(v: String) { _state.value = _state.value.copy(wakeMinute = v, message = null) }
    fun setWakeAmPm(v: AmPm) { _state.value = _state.value.copy(wakeAmPm = v, message = null) }

    /** Converts typed fields to minutes since midnight, or null when blank/invalid. */
    private fun toMinutes(hourText: String, minuteText: String, ampm: AmPm?, format: TimeFormat): Int? {
        val hour = hourText.toIntOrNull() ?: return null
        val minute = minuteText.toIntOrNull() ?: return null
        if (minute !in 0..59) return null
        return if (format == TimeFormat.AM_PM) {
            if (ampm == null || hour !in 1..12) return null
            to24HourMinutes(hour, minute, ampm)
        } else {
            if (hour !in 0..23) return null
            to24HourFormatMinutes(hour, minute)
        }
    }

    fun save() {
        val s = _state.value
        val bedMinutes = toMinutes(s.bedHour, s.bedMinute, s.bedAmPm, s.timeFormat)
        if (bedMinutes == null) {
            _state.value = s.copy(message = "Check the bedtime hour, minute and AM/PM.")
            return
        }
        // Clearing both wake hour and minute leaves the entry in progress (bedtime only).
        val wakeBlank = s.wakeHour.isBlank() && s.wakeMinute.isBlank()
        val wakeMinutes = if (wakeBlank) null else toMinutes(s.wakeHour, s.wakeMinute, s.wakeAmPm, s.timeFormat)
        if (!wakeBlank && wakeMinutes == null) {
            _state.value = s.copy(message = "Check the wake hour, minute and AM/PM, or clear both hour and minute.")
            return
        }
        if (wakeMinutes != null) {
            val duration = computeSleepDurationMinutes(s.bedDate, bedMinutes, s.wakeDate, wakeMinutes)
            if (duration <= 0) {
                _state.value = s.copy(message = "Wake must be after bedtime. Check the dates and times.")
                return
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            repo.updateSleepEntry(
                id = entryId,
                bedDate = s.bedDate,
                bedTimeMinutes = bedMinutes,
                wakeDate = if (wakeMinutes != null) s.wakeDate else null,
                wakeTimeMinutes = wakeMinutes,
            )
            _state.value = _state.value.copy(done = true)
        }
    }

    fun delete() {
        viewModelScope.launch(Dispatchers.IO) {
            repo.deleteSleepEntry(entryId)
            _state.value = _state.value.copy(done = true)
        }
    }
}

class SleepEditScreen(
    sealedActivity: SealedLightActivity,
    private val repo: TrackerRepository,
    private val entryId: Long,
) : LightScreen<Unit, SleepEditViewModel>(sealedActivity) {

    override val viewModelClass: Class<SleepEditViewModel>
        get() = SleepEditViewModel::class.java

    override fun createViewModel() = SleepEditViewModel(repo, entryId)

    @Composable
    override fun Content() {
        val state by viewModel.state.collectAsState()
        val is24Hour = state.timeFormat == TimeFormat.HOUR_24

        LaunchedEffect(state.done) {
            if (state.done) goBack()
        }

        ScreenScaffold(
            title = "Edit sleep",
            onBack = { goBack() },
            bottomItems = editBottomItems(
                onSave = { viewModel.save() },
                onDelete = {
                    navigateTo(
                        screenFactory = { deleteConfirmScreen(it, "sleep entry") },
                        resultCallback = { confirmed ->
                            if (confirmed == true) viewModel.delete()
                        },
                    )
                },
            ),
        ) {
            LightTextField(
                label = "Went to sleep at...",
                value = dateLabel(state.bedDate),
                placeholder = "",
                onClick = {
                    navigateTo(
                        screenFactory = { DatePickerScreen(it, state.bedDate) },
                        resultCallback = { result -> if (result != null) viewModel.setBedDate(result) },
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(1f.gridUnitsAsDp()))
            TimeFields(
                titlePrefix = "Sleep",
                hour = state.bedHour,
                minute = state.bedMinute,
                ampm = state.bedAmPm,
                is24Hour = is24Hour,
                onHour = { viewModel.setBedHour(it) },
                onMinute = { viewModel.setBedMinute(it) },
                onAmPm = { viewModel.setBedAmPm(it) },
            )

            Spacer(modifier = Modifier.height(2f.gridUnitsAsDp()))

            LightTextField(
                label = "Woke up at...",
                value = dateLabel(state.wakeDate),
                placeholder = "",
                onClick = {
                    navigateTo(
                        screenFactory = { DatePickerScreen(it, state.wakeDate) },
                        resultCallback = { result -> if (result != null) viewModel.setWakeDate(result) },
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(1f.gridUnitsAsDp()))
            TimeFields(
                titlePrefix = "Wake",
                hour = state.wakeHour,
                minute = state.wakeMinute,
                ampm = state.wakeAmPm,
                is24Hour = is24Hour,
                onHour = { viewModel.setWakeHour(it) },
                onMinute = { viewModel.setWakeMinute(it) },
                onAmPm = { viewModel.setWakeAmPm(it) },
            )
            state.message?.let { message ->
                Spacer(modifier = Modifier.height(1f.gridUnitsAsDp()))
                LightText(text = message, variant = LightTextVariant.Fine, lighten = true)
            }
        }
    }

    @Composable
    private fun TimeFields(
        titlePrefix: String,
        hour: String,
        minute: String,
        ampm: AmPm?,
        is24Hour: Boolean,
        onHour: (String) -> Unit,
        onMinute: (String) -> Unit,
        onAmPm: (AmPm) -> Unit,
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            LightTextField(
                label = if (is24Hour) "Hour (0-23)" else "Hour",
                value = hour,
                placeholder = "0",
                onClick = {
                    navigateTo(
                        screenFactory = { NumberEditorScreen(it, title = "$titlePrefix hour", initialValue = hour) },
                        resultCallback = { result -> if (result != null) onHour(result) },
                    )
                },
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.weight(0.2f))
            LightTextField(
                label = "Minute",
                value = minute,
                placeholder = "0",
                onClick = {
                    navigateTo(
                        screenFactory = { NumberEditorScreen(it, title = "$titlePrefix minute", initialValue = minute) },
                        resultCallback = { result -> if (result != null) onMinute(result) },
                    )
                },
                modifier = Modifier.weight(1f),
            )
            if (!is24Hour) {
                Spacer(modifier = Modifier.weight(0.2f))
                LightTextField(
                    label = "AM/PM",
                    value = ampm?.label ?: "",
                    placeholder = "-",
                    onClick = {
                        navigateTo(
                            screenFactory = { AmPmPickerScreen(it, ampm) },
                            resultCallback = { result -> if (result != null) onAmPm(result) },
                        )
                    },
                    modifier = Modifier.weight(0.8f),
                )
            }
        }
    }
}
