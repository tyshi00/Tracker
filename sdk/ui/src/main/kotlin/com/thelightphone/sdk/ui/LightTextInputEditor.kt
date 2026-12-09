package com.thelightphone.sdk.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.thelightphone.sdk.ContextLightVibrator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.thelightphone.lp3Keyboard.ui.*
import com.thelightphone.lp3Keyboard.ui.layout.EnQwerty
import com.thelightphone.lp3Keyboard.ui.layout.Layout
import com.thelightphone.lp3Keyboard.ui.viewmodel.EnBaseViewModel
import com.thelightphone.lp3Keyboard.ui.viewmodel.Lp3KeyboardViewModel
import com.thelightphone.lp3Keyboard.ui.viewmodel.Lp3RepeatableKeyboardCallback
import com.thelightphone.lp3Keyboard.ui.viewmodel.TextFieldKeyboardCallback
import com.thelightphone.lp3Keyboard.ui.viewmodel.defaultEmojis
import com.thelightphone.sdk.ui.keyboard.LightEmbeddedLp3Keyboard
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow


@Composable
fun LightTextInputEditor(
    title: String,
    state: TextFieldState,
    onSubmit: (CharSequence) -> Unit,
    onBack: () -> Unit,
    keyboardOptionsFlow: StateFlow<KeyboardOptions>,
    modifier: Modifier = Modifier,
    submitLabel: String = "SUBMIT",
    submitIcon: LightIconConfiguration? = null,
    showBackButton: Boolean = true,
    editorKey: Any = title,
    initialLayout: Layout = EnQwerty.LowerCaseLayout,
    showUnderline: Boolean = true,
    singleLine: Boolean = false,
    autoCapitalize: Boolean = true,
) {
    val currentOnSubmit by rememberUpdatedState(onSubmit)
    val hapticsEnabled = LocalHapticsEnabled.current
    val context = LocalContext.current
    val currentOnHaptic by rememberUpdatedState {
        if (hapticsEnabled) ContextLightVibrator(context).click()
    }
    // the keyboard view model takes the callback, so the callback reaches it through this
    val capsTarget = remember { mutableStateOf<Lp3KeyboardViewModel<*>?>(null) }
    val keyboardCallback = remember(state, singleLine, autoCapitalize) {
        TextFieldKeyboardCallback(
            state = state,
            singleLine = singleLine,
            onReturn = { currentOnSubmit(state.text) },
            onHaptic = { currentOnHaptic() },
            onCapsModeChange = if (autoCapitalize) { caps -> capsTarget.value?.setCapsMode(caps) } else null,
        )
    }

    val keyboardViewModel: Lp3KeyboardViewModel<*> = viewModel<TrackerKeyboardViewModel>(
        key = "LightTextInputEditor-$editorKey",
        factory = factory(keyboardCallback, keyboardOptionsFlow, initialLayout),
    )
    capsTarget.value = keyboardViewModel
    // the callback updates caps as the user types; this covers the initial text and the user
    // moving the cursor by touching the text, which doesn't go through the callback
    LaunchedEffect(keyboardCallback) {
        snapshotFlow { state.selection to state.text.toString() }.collect { keyboardCallback.updateCapsMode() }
    }

    LightTextInputEditor(
        title,
        state,
        onSubmit,
        onBack,
        keyboardViewModel,
        modifier,
        submitLabel,
        submitIcon,
        showBackButton,
        showUnderline,
    )
}

/**
 * Full-screen text entry matching LightOS `DisplayWithKeyboardPortrait`
 *
 * - Top bar with back button + title
 * - Remaining space shows underlined heading-style input (top-aligned)
 * - Embedded LP3 keyboard, and [LightBottomBar] below it
 */
@Composable
fun LightTextInputEditor(
    title: String,
    state: TextFieldState,
    onSubmit: (CharSequence) -> Unit,
    onBack: () -> Unit,
    viewModel: Lp3KeyboardViewModel<*>,
    modifier: Modifier = Modifier,
    submitLabel: String = "SUBMIT",
    submitIcon: LightIconConfiguration? = null,
    showBackButton: Boolean = true,
    showUnderline: Boolean = true,
) {
    val colors = LightThemeTokens.colors
    val inputStyle = lightInputTextStyle(showUnderline)
    var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }

    Surface {
        Column(modifier = modifier.fillMaxSize()) {
            LightTopBar(
                leftButton = if (showBackButton) {
                    LightBarButton.LightIcon(
                        icon = LightIcons.BACK,
                        onClick = onBack,
                    )
                } else {
                    null
                },
                center = LightTopBarCenter.Text(title),
                modifier = Modifier.padding(bottom = 1f.gridUnitsAsDp()),
            )

            val scrollState = rememberScrollState()
            val scrollBarScope = rememberCoroutineScope()
            var viewportHeightPx by remember { mutableStateOf(0) }

            // Keeps the cursor in view as text is typed or edited — without
            // this, typing past the bottom of the visible area leaves the
            // cursor invisible below the fold with no indication anything
            // was typed.
            LaunchedEffect(state.text.toString(), state.selection) {
                val layout = textLayout ?: return@LaunchedEffect
                if (viewportHeightPx <= 0) return@LaunchedEffect
                val cursorPos = state.selection.min.coerceIn(0, layout.layoutInput.text.length)
                val rect = layout.getCursorRect(cursorPos)
                val viewTop = scrollState.value
                val viewBottom = viewTop + viewportHeightPx
                when {
                    rect.bottom > viewBottom -> {
                        scrollState.animateScrollTo((rect.bottom - viewportHeightPx).toInt().coerceAtLeast(0))
                    }
                    rect.top < viewTop -> {
                        scrollState.animateScrollTo(rect.top.toInt().coerceAtLeast(0))
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onSizeChanged { viewportHeightPx = it.height },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 2f.gridUnitsAsDp())
                        .verticalScroll(scrollState)
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                textLayout?.let { layout ->
                                    state.edit {
                                        selection =
                                            TextRange(layout.getOffsetForPosition(down.position))
                                    }
                                }
                                // Deliberately not consuming further drag
                                // movement here (and not tracking drag into
                                // a text selection) — this Box also has
                                // verticalScroll applied, and consuming the
                                // drag for text selection left nothing for
                                // scrolling to respond to. A tap still places
                                // the cursor; a drag now scrolls instead of
                                // extending a selection.
                            }
                        },
                    contentAlignment = Alignment.TopStart,
                ) {
                    BasicText(
                        text = state.text.toString(),
                        style = inputStyle,
                        onTextLayout = { textLayout = it },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    textLayout?.let { layout ->
                        val cursorPos = state.selection.min.coerceIn(0, layout.layoutInput.text.length)
                        val rect = layout.getCursorRect(cursorPos)
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(rect.left.toInt(), rect.top.toInt()) }
                                .width(2.dp)
                                .height(with(LocalDensity.current) { rect.height.toDp() })
                                .background(colors.content),
                        )
                    }
                }
                if (scrollState.maxValue > 0) {
                    LightScrollBar(
                        scrollValue = scrollState.value.toFloat(),
                        maxScrollValue = scrollState.maxValue.toFloat(),
                        onScrollTo = { target ->
                            scrollBarScope.launch { scrollState.scrollTo(target.roundToInt()) }
                        },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight(),
                    )
                }
            }

            // The bottom bar sits inside the keyboard's own area, as in the SDK.
            val bottomBar = @Composable {
                LightBottomBar(
                    items = listOf(
                        when (val icon = submitIcon) {
                            null -> LightBarButton.Text(
                                text = submitLabel,
                                onClick = { onSubmit(state.text) },
                            )
                            else -> LightBarButton.LightIcon(
                                icon = icon,
                                onClick = { onSubmit(state.text) },
                                contentDescription = submitLabel,
                            )
                        },
                    ),
                )
            }
            LightEmbeddedLp3Keyboard(
                viewModel = viewModel,
                additionalBottomHeight = 5f.gridUnitsAsDp(),
                bottomBar = bottomBar,
            )
        }
    }
}

/**
 * The library's English QWERTY view model, but with a settable starting layout (e.g. the number
 * pad for [NumberEditorScreen]); EnQwertyLp3KeyboardViewModel always starts on lowercase letters.
 */
internal class TrackerKeyboardViewModel(
    callback: Lp3RepeatableKeyboardCallback,
    keyboardOptionsFlow: StateFlow<KeyboardOptions>,
    initialLayout: Layout,
    optionsForLayout: (Layout) -> LayoutOptions,
) : EnBaseViewModel<Unit>(
    passedCallback = callback,
    swipeCallback = null,
    optionsForLayout = optionsForLayout,
    keyboardOptionsFlow = keyboardOptionsFlow,
    initialLayout = initialLayout,
    lowerCaseLayout = EnQwerty.LowerCaseLayout,
    upperCaseLayout = EnQwerty.UpperCaseLayout,
    capsLockedLayout = EnQwerty.CapsLockedLayout,
)

private fun factory(
    callback: Lp3RepeatableKeyboardCallback,
    keyboardOptionsFlow: StateFlow<KeyboardOptions>,
    initialLayout: Layout = EnQwerty.LowerCaseLayout,
): ViewModelProvider.Factory =
    object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TrackerKeyboardViewModel(
                callback,
                keyboardOptionsFlow = keyboardOptionsFlow,
                initialLayout = initialLayout,
                optionsForLayout = {
                    val showCloseButton = !it.isRootLayout
                    LayoutOptions(showCloseButton)
                },
            ) as T
        }

    }

@Composable
private fun lightInputTextStyle(showUnderline: Boolean = true): TextStyle {
    val colors = LightThemeTokens.colors
    val t = LightThemeTokens.typography
    return t.heading
        .copy(
            color = colors.content,
            textDecoration = if (showUnderline) TextDecoration.Underline else TextDecoration.None,
        )
        .scaledForScreenHeight()
}

@Preview(widthDp = 1080 / 3, heightDp = 1240 / 3, showBackground = true)
@Composable
private fun PreviewLightTextInputEditorDark() {
    val state = rememberTextFieldState("hi")
    LightTheme(colors = LightThemeColors.Dark) {
        LightTextInputEditor(
            title = "Name",
            state = state,
            keyboardOptionsFlow = MutableStateFlow(defaultKeyboardOptions()),
            onSubmit = {},
            onBack = {},
        )
    }
}

fun defaultKeyboardOptions() = KeyboardOptions(
    defaultEmojis,
    displayReturn = true,
    displayVoice = false, // dictation not available in LP3 keyboard as of 0.0.19
    enableKeyAnimation = true,
    swipeEnabled = false
)
