package com.cuscus.ffmpeggui.faces

/**
 * YuNet, the face finder: with [FaceMeshModel] the only AI model inside the app
 * (a quarter of a megabyte), so that faces can be covered at once, offline, without a
 * download that would tell anyone what the user is about to do.
 *
 * By Wei Wu, Hanyang Peng and Shiqi Yu (OpenCV Zoo,
 * models/face_detection_yunet, commit f12e12798e8314f7c074a6656816c048dcc95b7a),
 * unchanged. Its SHA-256 is checked before every load: a file that does not
 * match is never run (docs/MODELS.md, scripts/check-model-pins.py).
 */
object FaceModel {
    /** Where the model lies among the app's assets. */
    const val ASSET = "models/yunet/face_detection_yunet_2023mar.onnx"

    /** Its SHA-256, as OpenCV Zoo publishes it (the Git LFS object of the commit above). */
    const val SHA256 = "8f2383e4dd3cfbb4553ea8718107fc0423210dc964f9f4280604804ed2552fa4"

    /** Its size in bytes. */
    const val SIZE = 232_589L

    /** Its licence, bundled as assets/licenses/yunet/LICENSE.txt. */
    const val LICENCE = "MIT"
}
