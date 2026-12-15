package dev.rooni.tessera.i18n

interface AppStrings {
    val appName: String
    val appSubtitle: String
    val play: String
    val continueGame: String
    val newGame: String
    val scoreLabel: String
    val bestLabel: String
    val comboLabel: String
    val fullClearBanner: String
    val monoClearBanner: String
    val newBestBanner: String
    val gameOverTitle: String
    val playAgain: String
    val restart: String
    val settingsTitle: String
    val back: String
    val hapticsSection: String
    val hapticsOff: String
    val hapticsNormal: String
    val hapticsRich: String
    val sensitivitySection: String
    val languageSection: String
    val languageSystem: String
    val themeSection: String
    val themeSystem: String
    val themeLight: String
    val themeDark: String
    val dynamicColorLabel: String
    val linesClearedLabel: String
    val confirmRestartTitle: String
    val confirmRestartBody: String
    val cancel: String
    val confirm: String
    val awesomeWords: List<String>
}

enum class AppLanguage(
    val code: String,
    val nativeName: String
) {
    SYSTEM("system", "System"),
    EN("en", "English"),
    RU("ru", "Русский");

    companion object {
        fun fromCode(code: String): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: SYSTEM
    }
}

fun resolveStrings(
    language: AppLanguage,
    systemLanguageCode: String
): AppStrings = when (language) {
    AppLanguage.EN -> StringsEn
    AppLanguage.RU -> StringsRu
    AppLanguage.SYSTEM -> {
        val normalized = systemLanguageCode
            .trim()
            .substringBefore('-')
            .substringBefore('_')
            .lowercase()
        when (normalized) {
            "ru" -> StringsRu
            else -> StringsEn
        }
    }
}
