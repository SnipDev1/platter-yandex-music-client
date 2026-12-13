package com.platter.music.ui.theme

import android.app.Activity
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.Display
import android.view.View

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
    val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
    if (powerManager?.isPowerSaveMode == true) {
        val attrs = window.attributes
        if (attrs.preferredDisplayModeId != 0 || attrs.preferredRefreshRate != 0f) {
            attrs.preferredDisplayModeId = 0
            attrs.preferredRefreshRate = 0f
            window.attributes = attrs
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            window.decorView.requestedFrameRate = View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT
        }
        return
    }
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
        // Lock peak same-resolution refresh mode so OEMs (MIUI/OneUI/ColorOS) don't cap continuous vinyl/scroll frames to 60 Hz.
        attrs.preferredDisplayModeId = best.modeId
        attrs.preferredRefreshRate = best.refreshRateHz
        window.attributes = attrs
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
        window.decorView.requestedFrameRate = best.refreshRateHz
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
            val activeId = activeDisplay()?.displayId
            if (activeId == null || displayId == activeId) {
                applyPreferredHighRefreshRate()
            }
        }

        override fun onDisplayRemoved(displayId: Int) = Unit

        override fun onDisplayChanged(displayId: Int) {
            val activeId = activeDisplay()?.displayId
            if (activeId == null || displayId == activeId) {
                applyPreferredHighRefreshRate()
            }
        }
    }
    dm.registerDisplayListener(listener, handler)
    return { dm.unregisterDisplayListener(listener) }
}
