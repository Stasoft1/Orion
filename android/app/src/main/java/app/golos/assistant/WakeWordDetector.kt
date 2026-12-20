package app.golos.assistant

import java.util.Locale

/**
 * Wake-word matching over system speech recognition output.
 *
 * This is text matching, not an on-device hotword model: the recognizer has to
 * transcribe the phrase first, so wake-word reliability depends on the installed
 * Android speech service (many devices use a network service for ru-RU).
 */
object WakeWordDetector {

    const val DISPLAY_PHRASE = "эй, Орион"

    private val VARIANTS = listOf(
        "эй орион", "окей орион", "о кей орион", "хей орион",
        "привет орион", "алло орион", "орион", "orion",
    )

    data class Hit(
        /** Command text after the wake phrase, or null when only the name was spoken. */
        val command: String?,
        val variant: String,
        val position: Int,
    )

    fun detect(rawText: String): Hit? {
        val text = normalize(rawText)
        if (text.isEmpty()) return null

        for (variant in VARIANTS.sortedByDescending { it.length }) {
            var searchFrom = 0
            while (true) {
                val index = text.indexOf(variant, searchFrom)
                if (index < 0) break
                searchFrom = index + 1

                val boundaryBefore = index == 0 || text[index - 1] == ' '
                val afterIndex = index + variant.length
                val boundaryAfter = afterIndex == text.length || text[afterIndex] == ' '
                if (!boundaryBefore || !boundaryAfter) continue

                val remainder = stripLeadingVariants(stripFillers(text.substring(afterIndex).trim()))
                return Hit(
                    command = remainder.takeIf { it.isNotBlank() },
                    variant = variant,
                    position = index,
                )
            }
        }
        return null
    }

    internal fun normalize(value: String): String =
        value.lowercase(Locale.forLanguageTag("ru"))
            .replace('ё', 'е')
            .replace(NON_WORD, " ")
            .replace(WHITESPACE, " ")
            .trim()

    /** Ignores «орион, орион, …» repeats so one utterance yields one command. */
    private fun stripLeadingVariants(input: String): String {
        var current = input.trim()
        var changed = true
        while (changed && current.isNotEmpty()) {
            changed = false
            for (variant in VARIANTS.sortedByDescending { it.length }) {
                if (current == variant) return ""
                if (current.startsWith("$variant ")) {
                    current = current.substring(variant.length + 1).trim()
                    changed = true
                    break
                }
            }
        }
        return current
    }

    private fun stripFillers(input: String): String =
        input.replace(FILLER_PREFIX, " ").replace(WHITESPACE, " ").trim()

    private val NON_WORD = Regex("[^\\p{L}\\p{N}\\s]")
    private val WHITESPACE = Regex("\\s+")
    private val FILLER_PREFIX = Regex("^(?:пожалуйста|слушай|слушай меня|а теперь|теперь|давай|ну|будь добр)+")
}
