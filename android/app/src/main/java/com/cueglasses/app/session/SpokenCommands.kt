package com.cueglasses.app.session

object SpokenCommands {
    private val stopPhrases = setOf(
        "stop",
        "stop listening",
        "that's all",
        "thats all",
        "that is all",
        "goodbye",
        "good bye",
        "never mind",
        "nevermind",
        "cancel",
        "end session",
        "we're done",
        "were done",
    )

    private val lookPhrases = listOf(
        "look at this",
        "look at that",
        "what is this",
        "what's this",
        "whats this",
        "what am i looking at",
        "what do you see",
        "describe this",
        "describe that",
        "can you see this",
        "see this",
    )

    fun normalize(text: String): String {
        return text.lowercase()
            .replace(Regex("[^a-z0-9\\s']"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun isStop(text: String): Boolean {
        val normalized = normalize(text)
            .removeSuffix(" please")
            .removeSuffix(" cue")
            .trim()
        return stopPhrases.contains(normalized)
    }

    fun wantsPhoto(text: String): Boolean {
        val normalized = normalize(text)
        return lookPhrases.any { normalized.contains(it) }
    }
}
