package com.example.domain.audio

import com.example.domain.model.DialogueLine

object AudioDramaParser {

    private val SPEAKER_LINE_REGEX = Regex("""^([^:：ঃ\n]{1,28})[:：ঃ]\s*(.+)$""")

    /**
     * Parses dialogue scripts formatted as "Speaker: line text" (supports Bengali 'ঃ' / ':' and English ':').
     * Lines without a speaker label inherit the previous speaker (or defaultSpeaker).
     */
    fun parseScript(script: String, defaultSpeaker: String = "বর্ণনাকারী"): List<DialogueLine> {
        val lines = script
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (lines.isEmpty()) return emptyList()

        val result = mutableListOf<DialogueLine>()
        var currentSpeaker = defaultSpeaker

        for (line in lines) {
            val match = SPEAKER_LINE_REGEX.matchEntire(line)
            if (match != null) {
                val speaker = match.groupValues[1].trim()
                val text = match.groupValues[2].trim()
                if (speaker.isNotEmpty() && text.isNotEmpty()) {
                    currentSpeaker = speaker
                    result.add(DialogueLine(speaker = speaker, text = text))
                }
            } else {
                result.add(DialogueLine(speaker = currentSpeaker, text = line))
            }
        }
        return result
    }

    /**
     * Returns unique speaker names in order of first appearance.
     */
    fun detectSpeakers(script: String, defaultSpeaker: String = "বর্ণনাকারী"): List<String> {
        return parseScript(script, defaultSpeaker)
            .map { it.speaker }
            .distinct()
    }
}
