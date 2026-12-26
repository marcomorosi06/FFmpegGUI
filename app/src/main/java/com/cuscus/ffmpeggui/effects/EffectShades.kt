package com.cuscus.ffmpeggui.effects

import com.cuscus.ffmpeggui.ImageOverlay
import com.cuscus.ffmpeggui.core.model.Effects
import com.cuscus.ffmpeggui.core.model.FootageShade
import com.cuscus.ffmpeggui.core.timeline.Clip
import com.cuscus.ffmpeggui.pictureLook
import com.cuscus.ffmpeggui.preview.outputClock

/**
 * How the video gets darker under the effects of light among [images] (those
 * laid by hand and those of the transitions), on the exported video's clock.
 * The export and the preview both take it from here, so they always agree.
 * [clips] are those that play, in order, and [whole] the effects of the whole
 * video: they say where it ends, as an effect that ends with it keeps its shade
 * to its last frame.
 */
fun footageShades(images: List<ImageOverlay>, clips: List<Clip>, whole: Effects): List<FootageShade> {
    val lights = images.filter { it.shade > 0f && it.isEffect && it.pictureLook == null && it.clipId == null && !it.hidden }
    if (lights.isEmpty()) return emptyList()
    val videoMs = outputClock(clips, whole, 0L).outputDurationMs
    return lights.mapNotNull {
        FootageShade.under(it.startMs, it.endMs, it.shade, it.opacity, it.fadeInSeconds, it.fadeOutSeconds, videoMs)
    }
}
