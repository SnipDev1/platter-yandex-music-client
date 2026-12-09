package com.platter.music.ui.components

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import com.platter.music.platform.tracksKeyboardShortcutFocus
import java.util.concurrent.atomic.AtomicInteger

object TextInputFocusRegistry {
    private val activeCount = AtomicInteger(0)

    val isFocused: Boolean
        get() = activeCount.get() > 0

    internal fun increment() {
        activeCount.incrementAndGet()
    }

    internal fun decrement() {
        activeCount.updateAndGet { current -> if (current > 0) current - 1 else 0 }
    }
}

fun Modifier.trackTextInputFocus(): Modifier {
    if (!tracksKeyboardShortcutFocus()) return this
    return composed {
        var wasFocused by remember { mutableStateOf(false) }
        DisposableEffect(Unit) {
            onDispose {
                if (wasFocused) {
                    wasFocused = false
                    TextInputFocusRegistry.decrement()
                }
            }
        }
        onFocusChanged { state ->
            val now = state.isFocused
            if (now != wasFocused) {
                wasFocused = now
                if (now) {
                    TextInputFocusRegistry.increment()
                } else {
                    TextInputFocusRegistry.decrement()
                }
            }
        }
    }
}
