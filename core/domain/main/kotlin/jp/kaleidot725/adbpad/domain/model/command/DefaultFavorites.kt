package jp.kaleidot725.adbpad.domain.model.command

object DefaultFavorites {
    val KEYS: List<String> =
        listOf(
            NormalCommand.WifiOn(),
            NormalCommand.DarkThemeOn(),
            NormalCommand.LayoutBorderOn(),
            NormalCommand.PointerLocationOn(),
            NormalCommand.TapEffectOn(),
        ).map { it.favoriteKey }
}
