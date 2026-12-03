package com.platter.music.ui.theme

import android.app.Activity
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display

internal data class DisplayModeSpec(
    val modeId: Int,
    val width: Int,
    val height: Int,
    val refreshRateHz: Float,
)

/**
 * Picks the highest refresh-rate display mode matching the active physical resolution
 * so LTPO / 90Hz / 120Hz / 144Hz screens are never needlessly capped at 60Hz.
 */
internal fun selectHighestRefreshRateMode(
    modes: List<DisplayModeSpec>,
    currentModeId: Int,
): DisplayModeSpec? {
    if (modes.isEmpty()) return null
    val active = modes.firstOrNull { it.modeId == currentModeId } ?: modes.first()
    return modes
        .asSequence()
        .filter { it.width == active.width && it.height == active.height }
        .maxByOrNull { it.refreshRateHz }
}

private fun Activity.activeDisplay(): Display? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        display
    } else {
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay
    }

/**
 * Applies the active display's highest refresh-rate mode to this Activity window.
 */
fun Activity.applyPreferredHighRefreshRate() {
    val currentDisplay = activeDisplay() ?: return
    val currentMode = currentDisplay.mode ?: return
    val best = selectHighestRefreshRateMode(
        modes = currentDisplay.supportedModes.map {
            DisplayModeSpec(
                modeId = it.modeId,
                width = it.physicalWidth,
                height = it.physicalHeight,
                refreshRateHz = it.refreshRate,
            )
        },
        currentModeId = currentMode.modeId,
    ) ?: return

    val attrs = window.attributes
    if (attrs.preferredDisplayModeId != best.modeId || attrs.preferredRefreshRate != best.refreshRateHz) {
        attrs.preferredDisplayModeId = best.modeId
        attrs.preferredRefreshRate = best.refreshRateHz
        window.attributes = attrs
    }
}

/**
 * Registers a display listener that keeps the preferred highest refresh rate applied
 * across display switches or dynamic refresh-rate policy updates; invoke the returned lambda to unregister.
 */
fun Activity.registerHighRefreshDisplayListener(): () -> Unit {
    val dm = getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager ?: return {}
    val handler = Handler(Looper.getMainLooper())
    val listener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {
            applyPreferredHighRefreshRate()
        }

        override fun onDisplayRemoved(displayId: Int) = Unit

        override fun onDisplayChanged(displayId: Int) {
            applyPreferredHighRefreshRate()
        }
    }
    dm.registerDisplayListener(listener, handler)
    return { dm.unregisterDisplayListener(listener) }
}
