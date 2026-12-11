package ru.futurecode.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.staticCompositionLocalOf

internal class ModalGate {
    private val depth = mutableIntStateOf(0)
    val blocked: Boolean get() = depth.intValue > 0
    fun enter() { depth.intValue++ }
    fun leave() { depth.intValue = (depth.intValue - 1).coerceAtLeast(0) }
}

internal val LocalModalGate = staticCompositionLocalOf<ModalGate?> { null }

@Composable
@Suppress("FunctionName")
internal fun GuardModal(open: Boolean = true) {
    val gate = LocalModalGate.current
    DisposableEffect(gate, open) {
        if (open) gate?.enter()
        onDispose { if (open) gate?.leave() }
    }
}
