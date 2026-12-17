package com.cuscus.ffmpeggui.core.faces

import com.cuscus.ffmpeggui.core.faces.FaceFinder.Found
import com.cuscus.ffmpeggui.core.model.FaceKey
import com.cuscus.ffmpeggui.core.model.FaceTrack
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Faces found on frames of a clip ([Sample]s, in time order) joined into
 * tracks, one per face as it moves. Pure.
 *
 * Each face found is given to the track it most overlaps (or, when none does,
 * whose last place its middle is nearest, within a face's size), if that
 * track was seen at most [MAX_GAP_MS] before; else it starts a new track. A
 * face found once is a track too: a face seen for a moment is still a face.
 * Between its keys a track moves in a straight line, and it is covered a
 * little before and after them (see FaceMasks), so a frame where the face was
 * not found (turned away, blurred by motion) is covered all the same.
 */
object FaceTracker {

    /** Longest time a face may go unfound and still be the same track. */
    const val MAX_GAP_MS = 1_500L

    /** Two places are the same face when they overlap this much (intersection over union)... */
    private const val SAME_IOU = 0.2

    /** ...or when the new middle is this near the last, in face sizes. */
    private const val NEAR = 0.8

    /** The faces found on one frame, at [ms] of the clip's file, in the pixels of a [width] x [height] frame. */
    data class Sample(val ms: Long, val faces: List<Found>, val width: Int, val height: Int)

    private class Open(val keys: MutableList<FaceKey>, var last: Found, var lastMs: Long)

    /** The tracks of [samples]. */
    fun track(samples: List<Sample>): List<FaceTrack> {
        val open = mutableListOf<Open>()
        val closed = mutableListOf<Open>()
        for (sample in samples.sortedBy { it.ms }) {
            // Tracks not seen for too long end.
            open.filter { sample.ms - it.lastMs > MAX_GAP_MS }.forEach { closed += it; open -= it }
            // Best pairs first: the most overlapping, then the nearest.
            val pairs = mutableListOf<Triple<Double, Int, Open>>()
            sample.faces.forEachIndexed { i, face ->
                for (track in open) {
                    val score = likeness(track.last, face)
                    if (score > 0.0) pairs += Triple(score, i, track)
                }
            }
            val usedFaces = HashSet<Int>()
            val usedTracks = HashSet<Open>()
            for ((_, i, track) in pairs.sortedByDescending { it.first }) {
                if (i in usedFaces || track in usedTracks) continue
                usedFaces += i
                usedTracks += track
                val face = sample.faces[i]
                track.keys += key(face, sample)
                track.last = face
                track.lastMs = sample.ms
            }
            sample.faces.forEachIndexed { i, face ->
                if (i !in usedFaces) open += Open(mutableListOf(key(face, sample)), face, sample.ms)
            }
        }
        return (closed + open).sortedBy { it.keys.first().ms }.map { FaceTrack(it.keys.toList()) }
    }

    /**
     * How much [b] is the same face as [a]: its overlap (above [SAME_IOU]), or
     * failing that a smaller score as its middle is near (within [NEAR] face
     * sizes); 0 when it is another face.
     */
    private fun likeness(a: Found, b: Found): Double {
        val iw = min(a.x + a.w, b.x + b.w) - max(a.x, b.x)
        val ih = min(a.y + a.h, b.y + b.h) - max(a.y, b.y)
        val iou = if (iw > 0 && ih > 0) iw * ih / (a.area + b.area - iw * ih) else 0.0
        if (iou > SAME_IOU) return 1.0 + iou
        val size = max(max(a.w, a.h), max(b.w, b.h))
        val distance = hypot((a.x + a.w / 2) - (b.x + b.w / 2), (a.y + a.h / 2) - (b.y + b.h / 2)) / size
        return if (distance < NEAR) 1.0 - distance / NEAR else 0.0
    }

    /** The key of [face] found on [sample]: its area to cover, as the photo's (see FaceFinder.coverAreas). */
    private fun key(face: Found, sample: Sample): FaceKey {
        val area = FaceFinder.coverAreas(listOf(face), sample.width, sample.height).single()
        return FaceKey(sample.ms, area.cx, area.cy, area.rx, area.ry)
    }
}
