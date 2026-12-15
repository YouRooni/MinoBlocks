package dev.rooni.tessera.platform

import dev.rooni.tessera.engine.HapticLevel

@JsFun("(ms) => { try { if (navigator && navigator.vibrate) navigator.vibrate(ms); } catch (e) {} }")
private external fun jsVibrateSingle(ms: Int)

@JsFun("(a, b, c) => { try { if (navigator && navigator.vibrate) navigator.vibrate([a, b, c]); } catch (e) {} }")
private external fun jsVibrateTriple(a: Int, b: Int, c: Int)

private class WebHapticEngine : HapticEngine {
    override fun onPickUp(level: HapticLevel) {
        if (level != HapticLevel.OFF) jsVibrateSingle(10)
    }

    override fun onCellHover(level: HapticLevel) {
        if (level == HapticLevel.RICH) jsVibrateSingle(4)
    }

    override fun onLinePreviewReady(level: HapticLevel) {
        if (level == HapticLevel.RICH) jsVibrateTriple(6, 18, 8)
    }

    override fun onPlace(level: HapticLevel) {
        if (level != HapticLevel.OFF) jsVibrateSingle(16)
    }

    override fun onReturnToTray(level: HapticLevel) {
        if (level == HapticLevel.RICH) jsVibrateSingle(8)
    }

    override fun onLineClear(level: HapticLevel, lines: Int, combo: Int, isFullClear: Boolean) {
        if (level == HapticLevel.OFF) return
        if (isFullClear || lines >= 2) {
            jsVibrateTriple(20, 24, 38)
        } else {
            jsVibrateTriple(14, 20, 24)
        }
    }

    override fun onGameOver(level: HapticLevel) {
        if (level != HapticLevel.OFF) jsVibrateTriple(30, 50, 45)
    }

    override fun onUiTap(level: HapticLevel) {
        if (level != HapticLevel.OFF) jsVibrateSingle(8)
    }
}

actual fun createHapticEngine(): HapticEngine = WebHapticEngine()
