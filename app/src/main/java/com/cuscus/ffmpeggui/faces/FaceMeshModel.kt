package com.cuscus.ffmpeggui.faces

/**
 * MediaPipe Face Mesh: how a head is turned and how open its eyes are, for the
 * light from the eyes (core's FaceMesh reads its points). Inside the app like
 * YuNet ([FaceModel]), 1.2 MB, for the same reason: at once, offline, and
 * nobody told.
 *
 * By Google (MediaPipe v0.10.21, commit cad7f3ab99ebf175947e40c5252c642612aae927),
 * converted to ONNX by scripts/export-facemesh.py, its weights unchanged. Its
 * SHA-256 is checked before every load: a file that does not match is never
 * run (docs/MODELS.md, scripts/facemesh-onnx.lock, scripts/check-model-pins.py).
 */
object FaceMeshModel {
    /** Where the model lies among the app's assets. */
    const val ASSET = "models/facemesh/face_mesh_192.onnx"

    /** Its SHA-256, as the export script writes it. */
    const val SHA256 = "5cf707b7e362936ee588e6358ca962e6ad742ef772f3401a68146d3a6fcdac46"

    /** Its size in bytes. */
    const val SIZE = 1_237_374L

    /** Its licence, bundled with the notice of what was done to it in assets/licenses/facemesh/. */
    const val LICENCE = "Apache 2.0"

    const val INPUT = "face"
    const val POINTS = "points"
    const val SCORE = "score"
}
