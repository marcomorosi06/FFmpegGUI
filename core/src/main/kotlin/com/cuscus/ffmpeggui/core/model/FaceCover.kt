package com.cuscus.ffmpeggui.core.model

/**
 * Faces covered on a picture ([ImageEdit.faces]): each [CoverArea] an ellipse
 * on the photo itself, before any turn, mirror, straighten or crop, so that
 * whatever is done to the picture afterwards, what was covered stays covered.
 * The cover is the first thing done to the picture (see
 * `core.image.ImageStage.FaceCover`), and it reaches every file made of it.
 *
 * The areas found by the face finder (`core.faces`) are already larger than
 * the faces (hair, ears, chin); one added by hand is as it was drawn.
 */
data class FaceCover(
    val areas: List<CoverArea> = emptyList(),
    val style: CoverStyle = CoverStyle.BLUR,
) {
    /** The areas that are covered. */
    val covered: List<CoverArea> get() = areas.filter { it.on }
}

/**
 * One area covered: an ellipse of centre [cx], [cy] and half-axes [rx], [ry],
 * as fractions of the photo's width (x, rx) and height (y, ry). [on] false:
 * found, but left as it is. [added]: drawn by hand rather than found.
 */
data class CoverArea(
    val cx: Float,
    val cy: Float,
    val rx: Float,
    val ry: Float,
    val on: Boolean = true,
    val added: Boolean = false,
)

/**
 * How an area is covered: blurred, in large blocks of colour, or filled with
 * black. Each is strong enough that a face cannot be made out again: a blur
 * as wide as a third of the area, blocks a sixth of its size.
 */
enum class CoverStyle { BLUR, PIXELS, FILL }
