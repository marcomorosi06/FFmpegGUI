package com.cuscus.ffmpeggui.media

import android.util.Log
import com.arthenica.ffmpegkit.FFprobeKit
import com.cuscus.ffmpeggui.core.command.assumedMatrix
import com.cuscus.ffmpeggui.core.engine.ColourProbe

/** [ColourProbe] backed by ffprobe: it reads the file's header only. */
class FfmpegColourProbe : ColourProbe {

    override fun missingMatrix(path: String): String? = try {
        val video = FFprobeKit.getMediaInformation(path).getMediaInformation()?.getStreams()?.firstOrNull { it.getType() == "video" }
        val facts = video?.getAllProperties()
        val said = facts?.optString("color_space").orEmpty()
        when {
            facts == null || said.isNotEmpty() && said !in UNSAID -> null
            // Its numbers are RGB, whose colours need no matrix.
            facts.optString("pix_fmt").let { it.startsWith("gbr") || it.startsWith("rgb") || it.startsWith("bgr") || it.startsWith("pal") } -> null
            else -> assumedMatrix(facts.optInt("width"), facts.optInt("height"))
        }
    } catch (e: Exception) {
        // Read as FFmpeg reads it.
        Log.w(TAG, "Could not read a video's colours: ${e.message}")
        null
    }

    private companion object {
        const val TAG = "FfmpegColourProbe"
        val UNSAID = setOf("unknown", "unspecified", "reserved")
    }
}
