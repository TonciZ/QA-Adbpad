package jp.kaleidot725.adbpad.domain.model.command

object CustomCommandParser {
    private const val DEFAULT_ADB_PORT = 5555

    private val HOST_COMMANDS =
        setOf(
            "connect",
            "disconnect",
            "pair",
            "devices",
            "kill-server",
            "start-server",
            "version",
            "help",
            "mdns",
            "keygen",
        )

    fun parse(input: String): List<List<String>> =
        input
            .lines()
            .map { tokenize(it) }
            .map { tokens -> if (tokens.firstOrNull()?.lowercase() in setOf("adb", "adb.exe")) tokens.drop(1) else tokens }
            .filter { it.isNotEmpty() }

    fun tokenize(line: String): List<String> {
        val tokens = mutableListOf<String>()
        val current = StringBuilder()
        var quote: Char? = null
        var hasToken = false
        var index = 0
        while (index < line.length) {
            val char = line[index]
            when {
                quote == null && char.isWhitespace() -> {
                    if (hasToken) tokens.add(current.toString())
                    current.clear()
                    hasToken = false
                }

                quote == null && (char == '"' || char == '\'') -> {
                    quote = char
                    hasToken = true
                }

                quote != null && char == quote -> {
                    quote = null
                }

                quote == '"' && char == '\\' && line.getOrNull(index + 1) == '"' -> {
                    current.append('"')
                    index++
                }

                else -> {
                    current.append(char)
                    hasToken = true
                }
            }
            index++
        }
        if (hasToken) tokens.add(current.toString())
        return tokens
    }

    fun withDevice(
        args: List<String>,
        serial: String?,
    ): List<String> {
        val first = args.firstOrNull() ?: return args
        if (serial.isNullOrBlank() || first.startsWith("-") || first in HOST_COMMANDS) return args
        return listOf("-s", serial) + args
    }

    fun connectTarget(args: List<String>): String? {
        if (args.size != 2 || args[0] != "connect") return null
        val target = args[1]
        return if (target.contains(':')) target else "$target:$DEFAULT_ADB_PORT"
    }

    fun display(args: List<String>): String =
        (listOf("adb") + args).joinToString(" ") { arg ->
            if (arg.isEmpty() || arg.any { it.isWhitespace() }) "\"$arg\"" else arg
        }
}
