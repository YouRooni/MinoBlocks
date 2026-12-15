package dev.rooni.tessera.platform

import dev.rooni.tessera.engine.HapticLevel

interface HapticEngine {
    fun onPickUp(level: HapticLevel)
    fun onCellHover(level: HapticLevel)
    fun onLinePreviewReady(level: HapticLevel)
    fun onPlace(level: HapticLevel)
    fun onReturnToTray(level: HapticLevel)
    fun onLineClear(level: HapticLevel, lines: Int, combo: Int, isFullClear: Boolean)
    fun onGameOver(level: HapticLevel)
    fun onUiTap(level: HapticLevel)
}

expect fun createHapticEngine(): HapticEngine
