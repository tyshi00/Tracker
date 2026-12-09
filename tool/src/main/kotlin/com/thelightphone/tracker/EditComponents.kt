package com.thelightphone.tracker

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightBottomBar
import com.thelightphone.sdk.ui.LightBottomBarItem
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

/**
 * Shared layout for the review/edit screens: themed background, back-arrow top bar, scrolling
 * content with standard padding, and a bottom bar. Mirrors the layout every other screen builds
 * by hand. When [emptyMessage] is set, it is shown centered instead of [content].
 */
@Composable
fun ScreenScaffold(
    title: String,
    onBack: () -> Unit,
    bottomItems: List<LightBottomBarItem?> = listOf(),
    emptyMessage: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val themeColors by LightThemeController.colors.collectAsState()

    LightTheme(colors = themeColors) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(LightThemeTokens.colors.background),
        ) {
            LightTopBar(
                leftButton = LightBarButton.LightIcon(
                    icon = LightIcons.BACK,
                    onClick = onBack,
                ),
                center = LightTopBarCenter.Text(title),
                modifier = Modifier.padding(bottom = 1f.gridUnitsAsDp()),
            )

            if (emptyMessage != null) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 1f.gridUnitsAsDp()),
                    contentAlignment = Alignment.Center,
                ) {
                    LightText(
                        text = emptyMessage,
                        variant = LightTextVariant.Copy,
                        lighten = true,
                    )
                }
            } else {
                LightScrollView(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 1f.gridUnitsAsDp()),
                ) {
                    content()
                }
            }

            LightBottomBar(items = bottomItems)
        }
    }
}

/** One tappable row in a review list: a title with an optional lighter subtitle. */
@Composable
fun ReviewRow(title: String, subtitle: String? = null, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .lightClickable(onClick = onClick)
            .padding(vertical = 0.75f.gridUnitsAsDp()),
    ) {
        LightText(text = title, variant = LightTextVariant.Copy)
        if (subtitle != null) {
            Spacer(modifier = Modifier.height(0.25f.gridUnitsAsDp()))
            LightText(
                text = subtitle,
                variant = LightTextVariant.Fine,
                lighten = true,
            )
        }
    }
}

/** A navigation-style row in the same size as stat values, used for "Review entries" links on history screens. */
@Composable
fun ReviewLink(text: String, onClick: () -> Unit) {
    LightText(
        text = text,
        variant = LightTextVariant.Copy,
        modifier = Modifier
            .fillMaxWidth()
            .lightClickable(onClick = onClick)
            .padding(vertical = 0.75f.gridUnitsAsDp()),
    )
}

/** The standard bottom bar for an edit screen: SAVE icon and a DELETE text button. */
fun editBottomItems(onSave: () -> Unit, onDelete: () -> Unit): List<LightBottomBarItem?> = listOf(
    LightBarButton.LightIcon(
        icon = LightIcons.SAVE,
        onClick = onSave,
        contentDescription = "Save",
    ),
    LightBarButton.Text(
        text = "DELETE",
        onClick = onDelete,
    ),
)

/** The confirmation screen every delete goes through. */
fun deleteConfirmScreen(
    activity: com.thelightphone.sdk.SealedLightActivity,
    what: String,
): ConfirmResetScreen = ConfirmResetScreen(
    activity,
    "Delete this $what? This cannot be undone.",
    title = "Confirm deletion",
    confirmLabel = "DELETE",
)

/**
 * A small section label ("Sleep", "Wake", "Steps") that sits directly above the first field of its
 * section. Fields carry their own top padding, so the header is nudged down to close that gap.
 */
@Composable
fun SectionHeader(text: String) {
    LightText(
        text = text,
        variant = LightTextVariant.Detail,
        modifier = Modifier.offset(y = 0.5f.gridUnitsAsDp()),
    )
}

/**
 * The gray, underlined "Mood: See Mood history" pointer. Mood is tracked in the Mood tracker, so
 * cycle screens point there. One component, used everywhere the pointer appears.
 */
@Composable
fun MoodHintLink(onClick: () -> Unit) {
    LightText(
        text = "Mood: See Mood history",
        variant = LightTextVariant.Fine,
        lighten = true,
        underline = true,
        modifier = Modifier
            .lightClickable(onClick = onClick)
            .padding(vertical = 0.5f.gridUnitsAsDp()),
    )
}
