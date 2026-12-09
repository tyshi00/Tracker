package com.thelightphone.tracker

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewModelScope
import com.thelightphone.sdk.LightFileShare
import com.thelightphone.sdk.LightScreen
import com.thelightphone.sdk.LightViewModel
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.SimpleLightScreen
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
import com.thelightphone.sdk.ui.lightClickable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class DataManagementState(
    val lastBackup: String? = null,
    val message: String? = null,
)

class DataManagementViewModel(
    private val repo: TrackerRepository,
    private val fileShare: LightFileShare,
) : LightViewModel<Unit>() {
    private val _state = MutableStateFlow(DataManagementState())
    val state: StateFlow<DataManagementState> = _state.asStateFlow()

    override fun onScreenShow(screen: SimpleLightScreen<Unit>) {
        viewModelScope.launch(Dispatchers.IO) {
            _state.value = _state.value.copy(lastBackup = readBackupTimestamp(fileShare))
        }
    }

    fun exportNow() {
        viewModelScope.launch(Dispatchers.IO) {
            repo.exportBackup(fileShare, force = true)
            _state.value = DataManagementState(readBackupTimestamp(fileShare), "Backup saved")
        }
    }

    fun restoreNow() {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = repo.restoreBackupReplacing(fileShare)
            _state.value = DataManagementState(
                readBackupTimestamp(fileShare),
                if (ok) "Data restored" else "No backup found",
            )
        }
    }

    fun resetAll() {
        viewModelScope.launch(Dispatchers.IO) {
            repo.resetAll()
            _state.value = _state.value.copy(message = "Data reset")
        }
    }
}

class DataManagementScreen(
    sealedActivity: SealedLightActivity,
    private val repo: TrackerRepository,
) : LightScreen<Unit, DataManagementViewModel>(sealedActivity) {

    override val viewModelClass: Class<DataManagementViewModel>
        get() = DataManagementViewModel::class.java

    override fun createViewModel() = DataManagementViewModel(repo, lightContext.fileShare)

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
                LightTopBar(
                    leftButton = LightBarButton.LightIcon(
                        icon = LightIcons.BACK,
                        onClick = { goBack() },
                    ),
                    center = LightTopBarCenter.Text("Data Management"),
                    modifier = Modifier.padding(bottom = 1f.gridUnitsAsDp()),
                )

                LightScrollView(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 1f.gridUnitsAsDp()),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .lightClickable { viewModel.exportNow() }
                            .padding(vertical = 0.75f.gridUnitsAsDp()),
                    ) {
                        LightText(text = "Export backup now", variant = LightTextVariant.Heading)
                        LightText(
                            text = state.message
                                ?: state.lastBackup?.let { "Last backup: $it" }
                                ?: "No backup yet",
                            variant = LightTextVariant.Fine,
                            lighten = true,
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .lightClickable {
                                navigateTo(
                                    screenFactory = {
                                        ConfirmResetScreen(
                                            it,
                                            "Restore from backup? This replaces all current data with the last backup.",
                                            title = "Confirm restore",
                                            confirmLabel = "RESTORE",
                                        )
                                    },
                                    resultCallback = { confirmed ->
                                        if (confirmed == true) viewModel.restoreNow()
                                    },
                                )
                            }
                            .padding(vertical = 0.75f.gridUnitsAsDp()),
                    ) {
                        LightText(text = "Restore from backup", variant = LightTextVariant.Heading)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .lightClickable {
                                navigateTo(
                                    screenFactory = {
                                        ConfirmResetScreen(
                                            it,
                                            "Reset all data? This will permanently clear all tracked data.",
                                        )
                                    },
                                    resultCallback = { confirmed ->
                                        if (confirmed == true) viewModel.resetAll()
                                    },
                                )
                            }
                            .padding(vertical = 0.75f.gridUnitsAsDp()),
                    ) {
                        LightText(
                            text = "Reset all data",
                            variant = LightTextVariant.Heading,
                            lighten = true,
                        )
                    }
                }

                LightBottomBar(items = listOf())
            }
        }
    }
}
