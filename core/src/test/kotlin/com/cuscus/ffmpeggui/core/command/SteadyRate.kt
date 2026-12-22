package com.cuscus.ffmpeggui.core.command

private val STEADY_RATE = Regex("""fps=fps='if\(between\(source_fps,1,[0-9.]+\),source_fps,[0-9/]+\)'""")

/**
 * These arguments as they would be without the filter that keeps the picture at
 * a frame rate that makes sense, which every video ends with: for the tests of
 * everything else (FrameRatesTest has its own).
 */
internal fun List<String>.withoutSteadyRate(): List<String> {
    val plain = map { arg ->
        val filter = STEADY_RATE.find(arg)?.value ?: return@map arg
        when {
            arg == filter -> ""
            "$filter," in arg -> arg.replace("$filter,", "")
            ",$filter" in arg -> arg.replace(",$filter", "")
            // Alone after the overlays, or in the graph of a single input.
            "[wend];[wend]$filter" in arg -> arg.replace("[wend];[wend]$filter", "")
            else -> arg.replace(filter, "null")
        }
    }
    val at = plain.indices.firstOrNull { plain[it] == "-vf" && plain.getOrNull(it + 1) == "" } ?: return plain
    return plain.filterIndexed { i, _ -> i != at && i != at + 1 }
}
