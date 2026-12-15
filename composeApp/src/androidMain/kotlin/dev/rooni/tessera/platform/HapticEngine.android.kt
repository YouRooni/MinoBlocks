package dev.rooni.tessera.platform

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import dev.rooni.tessera.engine.HapticLevel

object AndroidContextHolder {
    lateinit var appContext: Context
}

private class AndroidHapticEngine(context: Context) : HapticEngine {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        manager?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private val hasThud: Boolean
    private val hasTick: Boolean
    private val hasLowTick: Boolean
    private val hasClick: Boolean
    private val hasQuickRise: Boolean
    private val hasQuickFall: Boolean
    private val hasSpin: Boolean

    init {
        val v = vibrator
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && v != null) {
            val primitives = mutableListOf(
                VibrationEffect.Composition.PRIMITIVE_CLICK,
                VibrationEffect.Composition.PRIMITIVE_TICK,
                VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                VibrationEffect.Composition.PRIMITIVE_QUICK_FALL
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                primitives.add(VibrationEffect.Composition.PRIMITIVE_THUD)
                primitives.add(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)
                primitives.add(VibrationEffect.Composition.PRIMITIVE_SPIN)
            }
            val supported = runCatching {
                v.arePrimitivesSupported(*primitives.toIntArray())
            }.getOrNull()

            hasClick = supported?.getOrNull(0) == true
            hasTick = supported?.getOrNull(1) == true
            hasQuickRise = supported?.getOrNull(2) == true
            hasQuickFall = supported?.getOrNull(3) == true
            hasThud = supported?.getOrNull(4) == true
            hasLowTick = supported?.getOrNull(5) == true
            hasSpin = supported?.getOrNull(6) == true
        } else {
            hasThud = false
            hasTick = false
            hasLowTick = false
            hasClick = false
            hasQuickRise = false
            hasQuickFall = false
            hasSpin = false
        }
    }

    override fun onPickUp(level: HapticLevel) {
        if (level == HapticLevel.OFF) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasClick) {
            val comp = VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.72f)
            if (level == HapticLevel.RICH && hasTick) {
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.45f, 18)
            }
            play(v, comp.compose())
        } else {
            playFallback(v, 16L, 145)
        }
    }

    override fun onCellHover(level: HapticLevel) {
        if (level != HapticLevel.RICH) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasTick) {
            val effect = VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.44f)
                .compose()
            play(v, effect)
        }
    }

    override fun onLinePreviewReady(level: HapticLevel) {
        if (level != HapticLevel.RICH) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hasLowTick && hasTick) {
            val effect = VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.58f)
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.72f, 20)
                .compose()
            play(v, effect)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasTick) {
            val effect = VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.65f)
                .compose()
            play(v, effect)
        }
    }

    override fun onPlace(level: HapticLevel) {
        if (level == HapticLevel.OFF) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hasThud) {
            val comp = VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.86f)
            if (level == HapticLevel.RICH && hasLowTick) {
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.52f, 18)
            }
            play(v, comp.compose())
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            play(v, VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        } else {
            playFallback(v, 22L, 180)
        }
    }

    override fun onReturnToTray(level: HapticLevel) {
        if (level != HapticLevel.RICH) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasQuickFall) {
            val effect = VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_FALL, 0.52f)
                .compose()
            play(v, effect)
        }
    }

    override fun onLineClear(level: HapticLevel, lines: Int, combo: Int, isFullClear: Boolean) {
        if (level == HapticLevel.OFF) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasQuickRise && (hasThud || hasClick)) {
            val impact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hasThud) {
                VibrationEffect.Composition.PRIMITIVE_THUD
            } else {
                VibrationEffect.Composition.PRIMITIVE_CLICK
            }

            if (level == HapticLevel.NORMAL) {
                val comp = VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.78f)
                    .addPrimitive(impact, 0.96f, 24)
                if (lines >= 2 || isFullClear) {
                    comp.addPrimitive(impact, 0.85f, 36)
                }
                play(v, comp.compose())
                return
            }

            val comp = VibrationEffect.startComposition()
            if (isFullClear) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hasSpin) {
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_SPIN, 0.95f)
                }
                if (hasTick) {
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.70f, 24)
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.85f, 22)
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.95f, 22)
                }
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 1.0f, 26)
                comp.addPrimitive(impact, 1.0f, 26)
                comp.addPrimitive(impact, 0.92f, 44)
            } else if (lines >= 2) {
                val burstCount = minOf(lines + 1, 5)
                if (hasTick) {
                    for (i in 0 until burstCount) {
                        val s = (0.58f + i * 0.10f).coerceAtMost(1.0f)
                        comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, s, if (i == 0) 0 else 20)
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hasSpin) {
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_SPIN, 0.85f, 20)
                }
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 1.0f, 24)
                comp.addPrimitive(impact, 1.0f, 26)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hasLowTick) {
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.75f, 34)
                }
            } else {
                if (hasTick) {
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.62f)
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.76f, 22)
                }
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.88f, 22)
                comp.addPrimitive(impact, 1.0f, 26)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hasLowTick) {
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.60f, 30)
                }
            }
            play(v, comp.compose())
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val pattern = if (isFullClear || lines >= 2) {
                longArrayOf(0L, 20L, 22L, 30L, 22L, 48L)
            } else {
                longArrayOf(0L, 20L, 22L, 36L)
            }
            val amps = if (isFullClear || lines >= 2) {
                intArrayOf(0, 175, 0, 225, 0, 255)
            } else {
                intArrayOf(0, 175, 0, 240)
            }
            play(v, VibrationEffect.createWaveform(pattern, amps, -1))
        } else {
            playFallback(v, 40L, 220)
        }
    }

    override fun onGameOver(level: HapticLevel) {
        if (level == HapticLevel.OFF) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasQuickFall) {
            val comp = VibrationEffect.startComposition()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hasThud) {
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.82f)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_FALL, 0.78f, 65)
                if (level == HapticLevel.RICH && hasLowTick) {
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.56f, 55)
                }
            } else {
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_FALL, 0.78f)
            }
            play(v, comp.compose())
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            play(
                v,
                VibrationEffect.createWaveform(
                    longArrayOf(0L, 38L, 55L, 55L),
                    intArrayOf(0, 185, 0, 125),
                    -1
                )
            )
        } else {
            playFallback(v, 52L, 175)
        }
    }

    override fun onUiTap(level: HapticLevel) {
        if (level == HapticLevel.OFF) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasTick) {
            play(
                v,
                VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.52f)
                    .compose()
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            play(v, VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
        } else {
            playFallback(v, 10L, 100)
        }
    }

    private fun play(v: Vibrator, effect: VibrationEffect) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(effect)
            }
        }
    }

    private fun playFallback(v: Vibrator, durationMs: Long, amplitude: Int) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(durationMs)
            }
        }
    }
}

actual fun createHapticEngine(): HapticEngine = AndroidHapticEngine(AndroidContextHolder.appContext)
