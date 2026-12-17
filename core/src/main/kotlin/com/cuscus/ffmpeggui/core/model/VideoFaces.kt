package com.cuscus.ffmpeggui.core.model

/**
 * Faces covered on a clip ([Effects.faces]): each [FaceTrack] one face as it
 * moves through the clip's file, covered in [style]. The cover is applied to
 * the clip's own frames before anything else is done to them (see
 * `core.faces.FaceMasks`), in every file made of the clip: a video, a GIF,
 * frames saved as pictures; a clip with faces covered is never copied as it
 * is (stream copy).
 */
data class VideoFaces(
    val tracks: List<FaceTrack> = emptyList(),
    val style: CoverStyle = CoverStyle.BLUR,
    /** The part of the clip's file looked at for faces, in its milliseconds: beyond it, nothing was looked for. */
    val searchedFromMs: Long = 0L,
    val searchedToMs: Long = 0L,
) {
    /** True when the part [fromMs]..[toMs] of the file was looked at whole. */
    fun searched(fromMs: Long, toMs: Long): Boolean = fromMs >= searchedFromMs && toMs <= searchedToMs

    /** The tracks that are covered and have somewhere to be. */
    val covered: List<FaceTrack> get() = tracks.filter { it.on && it.keys.isNotEmpty() }
}

/**
 * One face through the clip: where it is at each of [keys] (in between, it
 * moves in a straight line; a little before the first and after the last it
 * stays where it is, see `core.faces.FaceMasks`). [on] false: found, but left
 * as it is. [added]: drawn by hand rather than found.
 */
data class FaceTrack(
    val keys: List<FaceKey>,
    val on: Boolean = true,
    val added: Boolean = false,
)

/**
 * Where a face is at [ms] of the clip's file (not of the edited video, so
 * that trimming or splitting the clip keeps it in place): an ellipse of centre
 * [cx], [cy] and half-axes [rx], [ry], as fractions of the frame's width (x,
 * rx) and height (y, ry), the frame as the file shows it (turned upright).
 */
data class FaceKey(
    val ms: Long,
    val cx: Float,
    val cy: Float,
    val rx: Float,
    val ry: Float,
)
