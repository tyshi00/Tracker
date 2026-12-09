package com.thelightphone.tracker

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
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightBottomBarItem
import com.thelightphone.sdk.ui.LightIcons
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

// Edit screens for the entry-style categories (Mood, Notes, Weight, Cycle). Each is opened by
// tapping a row in that category's history. They load the stored entry once, let the person
// change it with the same pickers the entry forms use, and offer SAVE and DELETE.

private const val MOOD_EDIT_NOTES_MAX_LENGTH = 250
private const val NOTE_EDIT_MAX_LENGTH = 370

// ── Mood ─────────────────────────────────────────────────────────────────────

data class MoodEditState(
    val loaded: Boolean = false,
    val date: String = todayStr(),
    val moods: List<Mood> = emptyList(),
    val notes: String = "",
    val message: String? = null,
    val done: Boolean = false,
)

class MoodEditViewModel(
    private val repo: TrackerRepository,
    private val entryId: Long,
) : LightViewModel<Unit>() {
    private val _state = MutableStateFlow(MoodEditState())
    val state: StateFlow<MoodEditState> = _state.asStateFlow()

    private var loadedOnce = false

    override fun onScreenShow(screen: SimpleLightScreen<Unit>) {
        if (loadedOnce) return
        loadedOnce = true
        viewModelScope.launch(Dispatchers.IO) {
            val entry = repo.getMoodEntry(entryId)
            _state.value = if (entry == null) {
                MoodEditState(done = true)
            } else {
                MoodEditState(
                    loaded = true,
                    date = entry.date,
                    moods = decodeMoods(entry.moods),
                    notes = entry.notes ?: "",
                )
            }
        }
    }

    fun setDate(v: String) { _state.value = _state.value.copy(date = v, message = null) }
    fun setMoods(v: List<Mood>) { _state.value = _state.value.copy(moods = v, message = null) }
    fun setNotes(v: String) { _state.value = _state.value.copy(notes = v, message = null) }

    fun save() {
        val s = _state.value
        if (s.moods.isEmpty()) {
            _state.value = s.copy(message = "Pick at least one mood.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            repo.updateMoodEntry(entryId, s.date, s.moods, s.notes)
            _state.value = _state.value.copy(done = true)
        }
    }

    fun delete() {
        viewModelScope.launch(Dispatchers.IO) {
            repo.deleteMoodEntry(entryId)
            _state.value = _state.value.copy(done = true)
        }
    }
}

class MoodEditScreen(
    sealedActivity: SealedLightActivity,
    private val repo: TrackerRepository,
    private val entryId: Long,
) : LightScreen<Unit, MoodEditViewModel>(sealedActivity) {

    override val viewModelClass: Class<MoodEditViewModel>
        get() = MoodEditViewModel::class.java

    override fun createViewModel() = MoodEditViewModel(repo, entryId)

    @Composable
    override fun Content() {
        val state by viewModel.state.collectAsState()

        LaunchedEffect(state.done) {
            if (state.done) goBack()
        }

        ScreenScaffold(
            title = "Edit mood",
            onBack = { goBack() },
            bottomItems = editBottomItems(
                onSave = { viewModel.save() },
                onDelete = {
                    navigateTo(
                        screenFactory = { deleteConfirmScreen(it, "mood entry") },
                        resultCallback = { confirmed ->
                            if (confirmed == true) viewModel.delete()
                        },
                    )
                },
            ),
        ) {
            LightTextField(
                label = "Date",
                value = dateLabel(state.date),
                placeholder = "",
                onClick = {
                    navigateTo(
                        screenFactory = { DatePickerScreen(it, state.date) },
                        resultCallback = { result -> if (result != null) viewModel.setDate(result) },
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(1.5f.gridUnitsAsDp()))
            LightTextField(
                label = "Mood",
                value = if (state.moods.isEmpty()) "How are you today?" else state.moods.joinToString(", ") { it.label },
                placeholder = "",
                onClick = {
                    navigateTo(
                        screenFactory = { MoodMultiPickerScreen(it, state.moods) },
                        resultCallback = { result -> if (result != null) viewModel.setMoods(result) },
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 3,
            )
            Spacer(modifier = Modifier.height(1.5f.gridUnitsAsDp()))
            LightTextField(
                label = "Notes",
                value = state.notes.ifBlank { "Not set" },
                placeholder = "",
                onClick = {
                    navigateTo(
                        screenFactory = {
                            TextEditorScreen(
                                it,
                                title = "Notes",
                                initialValue = state.notes,
                                maxLength = MOOD_EDIT_NOTES_MAX_LENGTH,
                            )
                        },
                        resultCallback = { result -> if (result != null) viewModel.setNotes(result) },
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 5,
            )
            state.message?.let { message ->
                Spacer(modifier = Modifier.height(1f.gridUnitsAsDp()))
                LightText(text = message, variant = LightTextVariant.Fine, lighten = true)
            }
        }
    }
}

// ── Notes ────────────────────────────────────────────────────────────────────

data class NoteEditState(
    val loaded: Boolean = false,
    val date: String = todayStr(),
    val note: String = "",
    val message: String? = null,
    val done: Boolean = false,
)

class NoteEditViewModel(
    private val repo: TrackerRepository,
    private val entryId: Long,
) : LightViewModel<Unit>() {
    private val _state = MutableStateFlow(NoteEditState())
    val state: StateFlow<NoteEditState> = _state.asStateFlow()

    private var loadedOnce = false

    override fun onScreenShow(screen: SimpleLightScreen<Unit>) {
        if (loadedOnce) return
        loadedOnce = true
        viewModelScope.launch(Dispatchers.IO) {
            val entry = repo.getNoteEntry(entryId)
            _state.value = if (entry == null) {
                NoteEditState(done = true)
            } else {
                NoteEditState(loaded = true, date = entry.date, note = entry.note)
            }
        }
    }

    fun setDate(v: String) { _state.value = _state.value.copy(date = v, message = null) }
    fun setNote(v: String) { _state.value = _state.value.copy(note = v, message = null) }

    fun save() {
        val s = _state.value
        if (s.note.isBlank()) {
            _state.value = s.copy(message = "A note can't be empty. Use DELETE to remove it.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            repo.updateNoteEntry(entryId, s.date, s.note)
            _state.value = _state.value.copy(done = true)
        }
    }

    fun delete() {
        viewModelScope.launch(Dispatchers.IO) {
            repo.deleteNoteEntry(entryId)
            _state.value = _state.value.copy(done = true)
        }
    }
}

class NoteEditScreen(
    sealedActivity: SealedLightActivity,
    private val repo: TrackerRepository,
    private val entryId: Long,
) : LightScreen<Unit, NoteEditViewModel>(sealedActivity) {

    override val viewModelClass: Class<NoteEditViewModel>
        get() = NoteEditViewModel::class.java

    override fun createViewModel() = NoteEditViewModel(repo, entryId)

    @Composable
    override fun Content() {
        val state by viewModel.state.collectAsState()

        LaunchedEffect(state.done) {
            if (state.done) goBack()
        }

        ScreenScaffold(
            title = "Edit note",
            onBack = { goBack() },
            bottomItems = editBottomItems(
                onSave = { viewModel.save() },
                onDelete = {
                    navigateTo(
                        screenFactory = { deleteConfirmScreen(it, "note") },
                        resultCallback = { confirmed ->
                            if (confirmed == true) viewModel.delete()
                        },
                    )
                },
            ),
        ) {
            LightTextField(
                label = "Date",
                value = dateLabel(state.date),
                placeholder = "",
                onClick = {
                    navigateTo(
                        screenFactory = { DatePickerScreen(it, state.date) },
                        resultCallback = { result -> if (result != null) viewModel.setDate(result) },
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(1.5f.gridUnitsAsDp()))
            LightTextField(
                label = "Note",
                value = state.note.ifBlank { "Not set" },
                placeholder = "",
                onClick = {
                    navigateTo(
                        screenFactory = {
                            TextEditorScreen(
                                it,
                                title = "Note",
                                initialValue = state.note,
                                maxLength = NOTE_EDIT_MAX_LENGTH,
                            )
                        },
                        resultCallback = { result -> if (result != null) viewModel.setNote(result) },
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 8,
            )
            state.message?.let { message ->
                Spacer(modifier = Modifier.height(1f.gridUnitsAsDp()))
                LightText(text = message, variant = LightTextVariant.Fine, lighten = true)
            }
        }
    }
}

// ── Weight ───────────────────────────────────────────────────────────────────
// One reading per day, keyed by date, so the date is shown but not editable here.

data class WeightEditState(
    val loaded: Boolean = false,
    val amountText: String = "",
    val unitLabel: String = "",
    val message: String? = null,
    val done: Boolean = false,
)

class WeightEditViewModel(
    private val repo: TrackerRepository,
    private val date: String,
) : LightViewModel<Unit>() {
    private val _state = MutableStateFlow(WeightEditState())
    val state: StateFlow<WeightEditState> = _state.asStateFlow()

    private var loadedOnce = false
    private var unit = WeightUnit.LBS
    private var originalKg = 0.0
    private var originalText = ""

    override fun onScreenShow(screen: SimpleLightScreen<Unit>) {
        if (loadedOnce) return
        loadedOnce = true
        viewModelScope.launch(Dispatchers.IO) {
            unit = repo.getWeightUnit()
            val entry = repo.getWeightEntry(date)
            if (entry == null) {
                _state.value = WeightEditState(done = true)
                return@launch
            }
            originalKg = entry.weightKg
            originalText = plainNumber(WeightConversion.fromKg(entry.weightKg, unit))
            _state.value = WeightEditState(loaded = true, amountText = originalText, unitLabel = unit.label)
        }
    }

    fun setAmount(v: String) { _state.value = _state.value.copy(amountText = v, message = null) }

    fun save() {
        val s = _state.value
        val value = s.amountText.toDoubleOrNull()
        if (value == null || value <= 0.0) {
            _state.value = s.copy(message = "Enter a weight above 0, or use DELETE to remove this entry.")
            return
        }
        // Untouched amount keeps the stored value exactly, not a rounded round-trip.
        val kg = if (s.amountText == originalText) originalKg else WeightConversion.toKg(value, unit)
        viewModelScope.launch(Dispatchers.IO) {
            repo.addWeightEntry(kg, date)
            _state.value = _state.value.copy(done = true)
        }
    }

    fun delete() {
        viewModelScope.launch(Dispatchers.IO) {
            repo.deleteWeightEntry(date)
            _state.value = _state.value.copy(done = true)
        }
    }
}

class WeightEditScreen(
    sealedActivity: SealedLightActivity,
    private val repo: TrackerRepository,
    private val date: String,
) : LightScreen<Unit, WeightEditViewModel>(sealedActivity) {

    override val viewModelClass: Class<WeightEditViewModel>
        get() = WeightEditViewModel::class.java

    override fun createViewModel() = WeightEditViewModel(repo, date)

    @Composable
    override fun Content() {
        val state by viewModel.state.collectAsState()

        LaunchedEffect(state.done) {
            if (state.done) goBack()
        }

        ScreenScaffold(
            title = "Edit weight",
            onBack = { goBack() },
            bottomItems = editBottomItems(
                onSave = { viewModel.save() },
                onDelete = {
                    navigateTo(
                        screenFactory = { deleteConfirmScreen(it, "weight entry") },
                        resultCallback = { confirmed ->
                            if (confirmed == true) viewModel.delete()
                        },
                    )
                },
            ),
        ) {
            StatRow(label = "Date", value = dateLabel(date))
            Spacer(modifier = Modifier.height(0.5f.gridUnitsAsDp()))
            LightTextField(
                label = if (state.unitLabel.isNotEmpty()) "Weight (${state.unitLabel})" else "Weight",
                value = state.amountText,
                placeholder = "0",
                onClick = {
                    navigateTo(
                        screenFactory = {
                            NumberEditorScreen(it, title = "Weight", initialValue = state.amountText, isDecimal = true)
                        },
                        resultCallback = { result -> if (result != null) viewModel.setAmount(result) },
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
            state.message?.let { message ->
                Spacer(modifier = Modifier.height(1f.gridUnitsAsDp()))
                LightText(text = message, variant = LightTextVariant.Fine, lighten = true)
            }
        }
    }
}

// ── Cycle ────────────────────────────────────────────────────────────────────

data class CycleEditState(
    val loaded: Boolean = false,
    val startDate: String = todayStr(),
    val endDate: String? = null,
    val days: List<CycleDailyDisplay> = emptyList(),
    val message: String? = null,
    val done: Boolean = false,
)

class CycleEditViewModel(
    private val repo: TrackerRepository,
    private val cycleId: Long,
) : LightViewModel<Unit>() {
    private val _state = MutableStateFlow(CycleEditState())
    val state: StateFlow<CycleEditState> = _state.asStateFlow()

    private var loadedOnce = false

    // First show loads the dates; later shows (returning from a picker or a day edit) only
    // refresh the day list, so typed-but-unsaved date changes are never overwritten.
    override fun onScreenShow(screen: SimpleLightScreen<Unit>) {
        viewModelScope.launch(Dispatchers.IO) {
            if (!loadedOnce) {
                loadedOnce = true
                val entry = repo.getCycleEntry(cycleId)
                if (entry == null) {
                    _state.value = CycleEditState(done = true)
                    return@launch
                }
                _state.value = CycleEditState(
                    loaded = true,
                    startDate = entry.startDate,
                    endDate = entry.endDate,
                )
            }
            _state.value = _state.value.copy(days = loadDays())
        }
    }

    private suspend fun loadDays(): List<CycleDailyDisplay> =
        repo.getDailyCycleEntries(cycleId).map { daily ->
            CycleDailyDisplay(
                id = daily.id,
                dateDisplay = dateLabel(daily.date),
                flowLabel = daily.flow
                    ?.let { name -> FlowLevel.entries.firstOrNull { it.name == name }?.label }
                    ?: "Not set",
                energyLabel = daily.energy
                    ?.let { name -> EnergyLevel.entries.firstOrNull { it.name == name }?.label }
                    ?: "Not set",
                moodLabel = decodeMoods(daily.moods)
                    .takeIf { it.isNotEmpty() }
                    ?.joinToString(", ") { it.label }
                    ?: "Not set",
            )
        }

    fun setStartDate(v: String) { _state.value = _state.value.copy(startDate = v, message = null) }
    fun setEndDate(v: String) { _state.value = _state.value.copy(endDate = v, message = null) }
    fun clearEndDate() { _state.value = _state.value.copy(endDate = null, message = null) }

    fun save() {
        val s = _state.value
        val end = s.endDate
        // ISO dates compare correctly as strings.
        if (end != null && end < s.startDate) {
            _state.value = s.copy(message = "The end date can't be before the start date.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            repo.saveCycle(id = cycleId, startDate = s.startDate, endDate = end)
            _state.value = _state.value.copy(done = true)
        }
    }

    fun delete() {
        viewModelScope.launch(Dispatchers.IO) {
            repo.deleteCycleEntry(cycleId) // also removes its daily entries
            _state.value = _state.value.copy(done = true)
        }
    }
}

class CycleEditScreen(
    sealedActivity: SealedLightActivity,
    private val repo: TrackerRepository,
    private val cycleId: Long,
) : LightScreen<Unit, CycleEditViewModel>(sealedActivity) {

    override val viewModelClass: Class<CycleEditViewModel>
        get() = CycleEditViewModel::class.java

    override fun createViewModel() = CycleEditViewModel(repo, cycleId)

    @Composable
    override fun Content() {
        val state by viewModel.state.collectAsState()

        LaunchedEffect(state.done) {
            if (state.done) goBack()
        }

        ScreenScaffold(
            title = "Edit cycle",
            onBack = { goBack() },
            bottomItems = editBottomItems(
                onSave = { viewModel.save() },
                onDelete = {
                    navigateTo(
                        screenFactory = {
                            ConfirmResetScreen(
                                it,
                                "Delete this cycle and all of its logged days? This cannot be undone.",
                                title = "Confirm deletion",
                                confirmLabel = "DELETE",
                            )
                        },
                        resultCallback = { confirmed ->
                            if (confirmed == true) viewModel.delete()
                        },
                    )
                },
            ),
        ) {
            LightTextField(
                label = "Start date",
                value = dateLabel(state.startDate),
                placeholder = "",
                onClick = {
                    navigateTo(
                        screenFactory = { DatePickerScreen(it, state.startDate) },
                        resultCallback = { result -> if (result != null) viewModel.setStartDate(result) },
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(1f.gridUnitsAsDp()))
            LightTextField(
                label = "End date",
                value = state.endDate?.let { dateLabel(it) } ?: "Ongoing",
                placeholder = "",
                onClick = {
                    navigateTo(
                        screenFactory = { DatePickerScreen(it, state.endDate ?: state.startDate) },
                        resultCallback = { result -> if (result != null) viewModel.setEndDate(result) },
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.endDate != null) {
                LightText(
                    text = "Mark as ongoing",
                    variant = LightTextVariant.Copy,
                    lighten = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .lightClickable { viewModel.clearEndDate() }
                        .padding(vertical = 0.75f.gridUnitsAsDp()),
                )
            }

            state.message?.let { message ->
                Spacer(modifier = Modifier.height(1f.gridUnitsAsDp()))
                LightText(text = message, variant = LightTextVariant.Fine, lighten = true)
            }

            Spacer(modifier = Modifier.height(1.5f.gridUnitsAsDp()))
            ReviewLink(text = "Add day", onClick = {
                navigateTo(screenFactory = { CycleDayEditScreen(it, repo, cycleId, null) })
            })
            if (state.days.isNotEmpty()) {
                Spacer(modifier = Modifier.height(1f.gridUnitsAsDp()))
                LightText(text = "Logged days (tap to edit)", variant = LightTextVariant.Detail)
                state.days.forEach { day ->
                    ReviewRow(
                        title = day.dateDisplay,
                        subtitle = dayDetail(day),
                        onClick = {
                            navigateTo(screenFactory = { CycleDayEditScreen(it, repo, cycleId, day.id) })
                        },
                    )
                }
            }
        }
    }
}

// One logged day inside a cycle: date, Flow, Energy and (when the standalone Mood tracker is off)
// Mood. With dailyId == null the screen adds a new day to the cycle instead of editing one.

data class CycleDayEditState(
    val loaded: Boolean = false,
    val date: String = todayStr(),
    val flow: FlowLevel? = null,
    val energy: EnergyLevel? = null,
    val moods: List<Mood> = emptyList(),
    val moodFeatureEnabled: Boolean = false,
    // Moods logged in the Mood tracker for this day (shown when the Mood tracker is on).
    val trackerMoods: List<Mood> = emptyList(),
    val message: String? = null,
    val done: Boolean = false,
)

class CycleDayEditViewModel(
    private val repo: TrackerRepository,
    private val cycleId: Long,
    private val dailyId: Long?,
) : LightViewModel<Unit>() {
    private val _state = MutableStateFlow(CycleDayEditState())
    val state: StateFlow<CycleDayEditState> = _state.asStateFlow()

    private var loadedOnce = false

    // Re-reads the Mood tracker's moods for this day, so what was just logged there shows here.
    private fun refreshTrackerMoods() {
        viewModelScope.launch(Dispatchers.IO) {
            if (!_state.value.moodFeatureEnabled) return@launch
            val moods = repo.getMostRecentMoodEntryForDate(_state.value.date)
                ?.let { decodeMoods(it.moods) }
                ?: emptyList()
            _state.value = _state.value.copy(trackerMoods = moods)
        }
    }

    override fun onScreenShow(screen: SimpleLightScreen<Unit>) {
        if (loadedOnce) {
            refreshTrackerMoods()
            return
        }
        loadedOnce = true
        viewModelScope.launch(Dispatchers.IO) {
            val moodEnabled = repo.getMoodFeatureEnabled()
            if (dailyId == null) {
                // New day: today when it falls inside the cycle, otherwise the cycle's start date.
                val cycle = repo.getCycleEntry(cycleId)
                val today = todayStr()
                val date = when {
                    cycle == null -> today
                    today < cycle.startDate -> cycle.startDate
                    cycle.endDate != null && today > cycle.endDate -> cycle.startDate
                    else -> today
                }
                _state.value = CycleDayEditState(loaded = true, date = date, moodFeatureEnabled = moodEnabled)
                refreshTrackerMoods()
                return@launch
            }
            val entry = repo.getDailyCycleEntry(dailyId)
            if (entry == null) {
                _state.value = CycleDayEditState(done = true)
                return@launch
            }
            _state.value = CycleDayEditState(
                loaded = true,
                date = entry.date,
                flow = entry.flow?.let { name -> FlowLevel.entries.firstOrNull { it.name == name } },
                energy = entry.energy?.let { name -> EnergyLevel.entries.firstOrNull { it.name == name } },
                moods = decodeMoods(entry.moods),
                moodFeatureEnabled = moodEnabled,
            )
            refreshTrackerMoods()
        }
    }

    fun setDate(v: String) {
        _state.value = _state.value.copy(date = v, message = null)
        refreshTrackerMoods()
    }
    fun setFlow(v: FlowLevel) { _state.value = _state.value.copy(flow = v, message = null) }
    fun setEnergy(v: EnergyLevel) { _state.value = _state.value.copy(energy = v, message = null) }
    fun setMoods(v: List<Mood>) { _state.value = _state.value.copy(moods = v, message = null) }

    fun save() {
        val s = _state.value
        val moods = if (s.moodFeatureEnabled) emptyList() else s.moods
        if (s.flow == null && s.energy == null && moods.isEmpty()) {
            _state.value = s.copy(message = "Set at least one of flow, energy or mood.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val ok = if (dailyId == null) {
                repo.addDailyCycleEntry(cycleId, s.date, s.flow, s.energy, moods)
            } else {
                // Keeps any mood already stored when the mood field is hidden.
                val keepMoods = if (s.moodFeatureEnabled) s.moods else moods
                repo.updateDailyCycleEntry(dailyId, s.date, s.flow, s.energy, keepMoods)
            }
            _state.value = if (ok) {
                _state.value.copy(done = true)
            } else {
                _state.value.copy(message = "This cycle already has an entry for that date.")
            }
        }
    }

    fun delete() {
        val id = dailyId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repo.deleteDailyCycleEntry(id)
            _state.value = _state.value.copy(done = true)
        }
    }
}

class CycleDayEditScreen(
    sealedActivity: SealedLightActivity,
    private val repo: TrackerRepository,
    private val cycleId: Long,
    private val dailyId: Long?,
) : LightScreen<Unit, CycleDayEditViewModel>(sealedActivity) {

    override val viewModelClass: Class<CycleDayEditViewModel>
        get() = CycleDayEditViewModel::class.java

    override fun createViewModel() = CycleDayEditViewModel(repo, cycleId, dailyId)

    @Composable
    override fun Content() {
        val state by viewModel.state.collectAsState()

        LaunchedEffect(state.done) {
            if (state.done) goBack()
        }

        val bottomItems = if (dailyId == null) {
            listOf<LightBottomBarItem?>(
                LightBarButton.LightIcon(
                    icon = LightIcons.SAVE,
                    onClick = { viewModel.save() },
                    contentDescription = "Save",
                ),
            )
        } else {
            editBottomItems(
                onSave = { viewModel.save() },
                onDelete = {
                    navigateTo(
                        screenFactory = { deleteConfirmScreen(it, "logged day") },
                        resultCallback = { confirmed ->
                            if (confirmed == true) viewModel.delete()
                        },
                    )
                },
            )
        }

        ScreenScaffold(
            title = if (dailyId == null) "Add day" else "Edit day",
            onBack = { goBack() },
            bottomItems = bottomItems,
        ) {
            LightTextField(
                label = "Date",
                value = dateLabel(state.date),
                placeholder = "",
                onClick = {
                    navigateTo(
                        screenFactory = { DatePickerScreen(it, state.date) },
                        resultCallback = { result -> if (result != null) viewModel.setDate(result) },
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(1f.gridUnitsAsDp()))
            LightTextField(
                label = "Flow",
                value = state.flow?.label ?: "Not set",
                placeholder = "",
                onClick = {
                    navigateTo(
                        screenFactory = { FlowPickerScreen(it, state.flow) },
                        resultCallback = { result -> if (result != null) viewModel.setFlow(result) },
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(1f.gridUnitsAsDp()))
            LightTextField(
                label = "Energy",
                value = state.energy?.label ?: "Not set",
                placeholder = "",
                onClick = {
                    navigateTo(
                        screenFactory = { EnergyPickerScreen(it, state.energy) },
                        resultCallback = { result -> if (result != null) viewModel.setEnergy(result) },
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(1f.gridUnitsAsDp()))
            LightTextField(
                label = "Mood",
                value = when {
                    state.moodFeatureEnabled -> when {
                        state.trackerMoods.isNotEmpty() -> state.trackerMoods.joinToString(", ") { it.label }
                        state.moods.isNotEmpty() -> state.moods.joinToString(", ") { it.label }
                        else -> "Log in Mood tracker"
                    }
                    state.moods.isEmpty() -> "How are you today?"
                    else -> state.moods.joinToString(", ") { it.label }
                },
                placeholder = "",
                onClick = {
                    if (state.moodFeatureEnabled) {
                        // Mood tracking is on, so mood is logged there (for this day).
                        navigateTo(screenFactory = { MoodScreen(it, repo, initialDate = state.date) })
                    } else {
                        navigateTo(
                            screenFactory = { MoodMultiPickerScreen(it, state.moods) },
                            resultCallback = { result -> if (result != null) viewModel.setMoods(result) },
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 3,
            )
            state.message?.let { message ->
                Spacer(modifier = Modifier.height(1f.gridUnitsAsDp()))
                LightText(text = message, variant = LightTextVariant.Fine, lighten = true)
            }
        }
    }
}
