package dev.azm.grabby.data

/**
 * yt-dlp is chatty on failure: version nags, extractor warnings and a request to
 * file a GitHub issue all arrive alongside the one line that matters. This keeps
 * that line and adds the action worth taking.
 */
object Errors {

    private val NOISE = listOf(
        "please report this issue",
        "filling out the appropriate issue template",
        "confirm you are on the latest version",
        "it is strongly recommended",
        "to suppress this warning",
    )

    fun human(raw: String?): String {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return "Something went wrong."

        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }

        // Prefer the ERROR line; warnings above it are almost always noise.
        var message = lines.lastOrNull { it.startsWith("ERROR:", ignoreCase = true) }
            ?: lines.lastOrNull { !it.startsWith("WARNING:", ignoreCase = true) }
            ?: lines.last()

        message = message.replace(Regex("^ERROR:\\s*", RegexOption.IGNORE_CASE), "")
            .substringBefore(" (caused by")
            .substringBefore("; please report this issue")
            .trim()

        NOISE.forEach { noise ->
            val at = message.indexOf(noise, ignoreCase = true)
            if (at > 0) message = message.take(at).trim().trimEnd('.', ',', ';')
        }

        // Strip the extractor prefix; the source is already on screen.
        message = message.replace(Regex("^\\[[^\\]]+]\\s*"), "")
            .replace(Regex("^[A-Za-z0-9_-]{5,20}:\\s*"), "")

        return message + advice(message)
    }

    private fun advice(message: String): String {
        val lower = message.lowercase()
        return when {
            listOf("login required", "cookies", "private", "sign in", "log in")
                .any { lower.contains(it) } ->
                "\n\nThis one needs a signed-in session. Add a cookies.txt in " +
                    "Settings → Cookies file."

            listOf("403", "forbidden", "429", "rate-limit", "too many requests")
                .any { lower.contains(it) } ->
                "\n\nThe site is rate-limiting this connection. Wait a few minutes, " +
                    "or add a cookies.txt in Settings → Cookies file."

            lower.contains("unsupported url") ->
                "\n\nyt-dlp does not recognise that link."

            else -> ""
        }
    }
}
