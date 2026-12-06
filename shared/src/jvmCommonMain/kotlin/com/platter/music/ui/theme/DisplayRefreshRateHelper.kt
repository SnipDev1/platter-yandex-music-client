package com.platter.music.ui.theme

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
    var best: DisplayModeSpec? = null
    for (mode in modes) {
        if (mode.width == active.width && mode.height == active.height) {
            if (best == null || mode.refreshRateHz > best.refreshRateHz) {
                best = mode
            }
        }
    }
    return best
}
