package dev.rooni.tessera.platform

import dev.rooni.tessera.engine.GameSettings
import dev.rooni.tessera.engine.HapticLevel
import dev.rooni.tessera.engine.SavedGameState
import dev.rooni.tessera.engine.ThemeMode
import dev.rooni.tessera.engine.TraySlot

interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
}

expect fun createKeyValueStore(): KeyValueStore

class GameRepository(private val store: KeyValueStore) {
    fun loadGame(): SavedGameState? {
        val raw = store.getString(KEY_GAME) ?: return null
        return runCatching { decodeGame(raw) }.getOrNull()
    }

    fun saveGame(state: SavedGameState) {
        runCatching {
            store.putString(KEY_GAME, encodeGame(state))
        }
    }

    fun loadSettings(): GameSettings {
        val raw = store.getString(KEY_SETTINGS) ?: return GameSettings()
        return runCatching { decodeSettings(raw) }.getOrDefault(GameSettings())
    }

    fun saveSettings(settings: GameSettings) {
        runCatching {
            store.putString(KEY_SETTINGS, encodeSettings(settings))
        }
    }

    private fun encodeGame(state: SavedGameState): String {
        val board = state.boardColors.joinToString(",")
        val tray = state.tray.joinToString(";") { "${it.pieceId}:${it.colorIndex}:${if (it.placed) 1 else 0}" }
        val bag = state.bagIds.joinToString(",")
        return listOf(
            board,
            tray,
            state.score.toString(),
            state.bestScore.toString(),
            state.combo.toString(),
            state.movesSinceClear.toString(),
            state.totalLines.toString(),
            state.prngState.toString(),
            bag,
            if (state.isGameOver) "1" else "0"
        ).joinToString("|")
    }

    private fun decodeGame(raw: String): SavedGameState {
        val parts = raw.split("|")
        require(parts.size == 10)
        val board = parts[0].split(",").map { it.toInt() }
        val tray = if (parts[1].isEmpty()) {
            emptyList()
        } else {
            parts[1].split(";").map { item ->
                val p = item.split(":")
                TraySlot(p[0].toInt(), p[1].toInt(), p[2] == "1")
            }
        }
        val bag = if (parts[8].isEmpty()) {
            emptyList()
        } else {
            parts[8].split(",").map { it.toInt() }
        }
        return SavedGameState(
            boardColors = board,
            tray = tray,
            score = parts[2].toInt(),
            bestScore = parts[3].toInt(),
            combo = parts[4].toInt(),
            movesSinceClear = parts[5].toInt(),
            totalLines = parts[6].toInt(),
            prngState = parts[7].toLong(),
            bagIds = bag,
            isGameOver = parts[9] == "1"
        )
    }

    private fun encodeSettings(s: GameSettings): String {
        return listOf(
            s.hapticLevel.name,
            s.themeMode.name,
            s.languageCode,
            if (s.dynamicColor) "1" else "0",
            s.dragSensitivity.toString()
        ).joinToString("|")
    }

    private fun decodeSettings(raw: String): GameSettings {
        val parts = raw.split("|")
        require(parts.size >= 4)
        return GameSettings(
            hapticLevel = HapticLevel.valueOf(parts[0]),
            themeMode = ThemeMode.valueOf(parts[1]),
            languageCode = parts[2],
            dynamicColor = parts[3] == "1",
            dragSensitivity = parts.getOrNull(4)?.toFloatOrNull()?.coerceIn(1.0f, 2.0f) ?: 1.0f
        )
    }

    companion object {
        private const val KEY_GAME = "mino_game_v1"
        private const val KEY_SETTINGS = "mino_settings_v1"
    }
}
