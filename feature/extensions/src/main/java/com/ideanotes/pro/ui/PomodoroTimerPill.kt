package com.ideanotes.pro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

enum class PomodoroMode(val label: String, val focusMinutes: Int, val breakMinutes: Int) {
    CLASSIC("25/5", 25, 5),
    DEEP("50/10", 50, 10)
}

data class PomodoroUiState(
    val mode: PomodoroMode = PomodoroMode.CLASSIC,
    val isBreakPhase: Boolean = false,
    val isRunning: Boolean = false,
    val remainingSeconds: Int = PomodoroMode.CLASSIC.focusMinutes * 60,
    val completedSessions: Int = 0,
    val customFocusMinutes: Int? = null,
    val customBreakMinutes: Int? = null
) {
    val effectiveFocusMinutes: Int
        get() = customFocusMinutes?.coerceIn(1, 180) ?: mode.focusMinutes

    val effectiveBreakMinutes: Int
        get() = customBreakMinutes?.coerceIn(1, 60) ?: mode.breakMinutes

    val modeLabel: String
        get() = if (customFocusMinutes != null) {
            "$effectiveFocusMinutes/$effectiveBreakMinutes"
        } else {
            mode.label
        }
}

object PomodoroStateMachine {

    fun toggleRunning(state: PomodoroUiState): PomodoroUiState =
        state.copy(isRunning = !state.isRunning)

    fun toggleMode(state: PomodoroUiState): PomodoroUiState {
        if (state.isRunning) return state
        val nextMode = if (state.mode == PomodoroMode.CLASSIC) {
            PomodoroMode.DEEP
        } else {
            PomodoroMode.CLASSIC
        }
        val nextSeconds = (if (state.isBreakPhase) nextMode.breakMinutes else nextMode.focusMinutes) * 60
        return state.copy(
            mode = nextMode,
            customFocusMinutes = null,
            customBreakMinutes = null,
            remainingSeconds = nextSeconds
        )
    }

    fun setCustomMinutes(
        state: PomodoroUiState,
        focusMinutes: Int,
        breakMinutes: Int = (focusMinutes / 5).coerceIn(1, 30)
    ): PomodoroUiState {
        val safeFocus = focusMinutes.coerceIn(1, 180)
        val safeBreak = breakMinutes.coerceIn(1, 60)
        return state.copy(
            isRunning = false,
            isBreakPhase = false,
            customFocusMinutes = safeFocus,
            customBreakMinutes = safeBreak,
            remainingSeconds = safeFocus * 60
        )
    }

    fun reset(state: PomodoroUiState): PomodoroUiState =
        state.copy(
            isRunning = false,
            isBreakPhase = false,
            remainingSeconds = state.effectiveFocusMinutes * 60
        )

    fun tickOneSecond(state: PomodoroUiState): Pair<PomodoroUiState, String?> {
        if (!state.isRunning) return state to null
        val nextSeconds = state.remainingSeconds - 1
        if (nextSeconds > 0) {
            return state.copy(remainingSeconds = nextSeconds) to null
        }
        return if (!state.isBreakPhase) {
            val nextBreakMinutes = state.effectiveBreakMinutes
            state.copy(
                isBreakPhase = true,
                remainingSeconds = nextBreakMinutes * 60,
                completedSessions = state.completedSessions + 1
            ) to "Focus session complete! Time for a ${nextBreakMinutes}m break."
        } else {
            val nextFocusMinutes = state.effectiveFocusMinutes
            state.copy(
                isBreakPhase = false,
                remainingSeconds = nextFocusMinutes * 60
            ) to "Break complete! Ready for a ${nextFocusMinutes}m focus session."
        }
    }
}

fun formatCountdown(totalSeconds: Int): String {
    val clamped = totalSeconds.coerceAtLeast(0)
    val minutes = (clamped / 60).toString().padStart(2, '0')
    val seconds = (clamped % 60).toString().padStart(2, '0')
    return "$minutes:$seconds"
}

@Composable
fun PomodoroTimerPill(
    onPhaseFinished: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    state: PomodoroUiState? = null,
    onToggleRunning: (() -> Unit)? = null,
    onToggleMode: (() -> Unit)? = null,
    onReset: (() -> Unit)? = null,
    onSetCustomMinutes: ((Int, Int) -> Unit)? = null
) {
    var localState by remember { mutableStateOf(PomodoroUiState()) }
    var showCustomDialog by remember { mutableStateOf(false) }
    val currentOnPhaseFinished by rememberUpdatedState(onPhaseFinished)
    val isControlled = state != null
    val activeState = state ?: localState

    if (showCustomDialog) {
        var focusInput by remember { mutableStateOf(activeState.effectiveFocusMinutes.toString()) }
        var breakInput by remember { mutableStateOf(activeState.effectiveBreakMinutes.toString()) }
        val parsedFocus = focusInput.toIntOrNull()?.takeIf { it in 1..180 }
        val parsedBreak = breakInput.toIntOrNull()?.takeIf { it in 1..60 }
        AlertDialog(
            onDismissRequest = { showCustomDialog = false },
            title = { Text("Custom Timer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = focusInput,
                        onValueChange = { focusInput = it.filter(Char::isDigit).take(3) },
                        label = { Text("Focus minutes (1–180)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = breakInput,
                        onValueChange = { breakInput = it.filter(Char::isDigit).take(2) },
                        label = { Text("Break minutes (1–60)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = parsedFocus != null && parsedBreak != null,
                    onClick = {
                        val f = parsedFocus ?: return@Button
                        val b = parsedBreak ?: return@Button
                        if (isControlled) {
                            onSetCustomMinutes?.invoke(f, b)
                        } else {
                            localState = PomodoroStateMachine.setCustomMinutes(localState, f, b)
                        }
                        showCustomDialog = false
                    }
                ) { Text("Set") }
            },
            dismissButton = {
                TextButton(onClick = { showCustomDialog = false }) { Text("Cancel") }
            }
        )
    }

    LaunchedEffect(isControlled, localState.isRunning) {
        if (isControlled || !localState.isRunning) return@LaunchedEffect
        while (localState.isRunning) {
            delay(1000L)
            val (nextState, message) = PomodoroStateMachine.tickOneSecond(localState)
            localState = nextState
            if (message != null) {
                currentOnPhaseFinished(message)
            }
        }
    }

    val containerColor = if (activeState.isBreakPhase) {
        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
    }
    val contentColor = if (activeState.isBreakPhase) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }
    val phaseLabel = if (activeState.isBreakPhase) "Break" else "Focus"

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(1.dp, contentColor.copy(alpha = 0.14f))
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = !activeState.isRunning) {
                        if (isControlled) {
                            onToggleMode?.invoke()
                        } else {
                            localState = PomodoroStateMachine.toggleMode(localState)
                        }
                    }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Timer,
                    contentDescription = "Pomodoro mode ${activeState.modeLabel}",
                    modifier = Modifier.size(15.dp),
                    tint = contentColor
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "$phaseLabel ${formatCountdown(activeState.remainingSeconds)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor,
                    maxLines = 1
                )
                if (activeState.completedSessions > 0) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "· ${activeState.completedSessions}",
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor.copy(alpha = 0.75f),
                        maxLines = 1
                    )
                }
            }

            IconButton(
                onClick = {
                    if (isControlled) {
                        onToggleRunning?.invoke()
                    } else {
                        localState = PomodoroStateMachine.toggleRunning(localState)
                    }
                },
                modifier = Modifier.size(26.dp)
            ) {
                Icon(
                    imageVector = if (activeState.isRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (activeState.isRunning) "Pause timer" else "Start timer",
                    modifier = Modifier.size(16.dp),
                    tint = contentColor
                )
            }

            IconButton(
                onClick = {
                    if (isControlled) {
                        onReset?.invoke()
                    } else {
                        localState = PomodoroStateMachine.reset(localState)
                    }
                },
                modifier = Modifier.size(26.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Reset timer",
                    modifier = Modifier.size(16.dp),
                    tint = contentColor
                )
            }

            if (!isControlled || onSetCustomMinutes != null) {
                IconButton(
                    onClick = { showCustomDialog = true },
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Custom timer minutes",
                        modifier = Modifier.size(15.dp),
                        tint = contentColor
                    )
                }
            }
        }
    }
}
