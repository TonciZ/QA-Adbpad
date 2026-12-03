package jp.kaleidot725.adbpad.domain.repository

interface CustomCommandRepository {
    suspend fun execute(
        args: List<String>,
        onOutput: suspend (String) -> Unit,
    ): Int
}
