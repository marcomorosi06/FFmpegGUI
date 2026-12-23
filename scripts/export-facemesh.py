#!/usr/bin/env python3
"""
Converts MediaPipe Face Mesh (Google, Apache 2.0) to the ONNX file inside the
app, which tells how a head is turned and how open its eyes are for the light
from the eyes (see app/.../faces/FaceMeshModel.kt, core/faces/FaceMesh.kt):

  face_mesh_192.onnx
      in   face    float32 [1, 3, 192, 192]  a face, upright, red green blue, 0..1
      out  points  float32 [1, 1404]         468 points: x, y in the input's
                                             pixels, z as large, less towards
                                             the viewer
      out  score   float32 [1, 1]            how sure it is that there is a
                                             face (a logit: 0 is even)

Google publishes the model for TensorFlow Lite. Its file is read here as it is
(a FlatBuffer: read() below, no TensorFlow needed) and each of its operations
written as the ONNX one that does the same; the channels go first, as ONNX
has them. The weights stay the half floats of the original, bit for bit, made
floats as the file is loaded. Nothing is trained or changed.

Usage:
  scripts/export-facemesh.py --weights FILE --licence FILE --out DIR [--check]

--weights: face_landmark.tflite out of the wheel pinned in
scripts/facemesh-onnx.lock; --licence: MediaPipe's LICENSE at the pinned commit.
Needs the Python packages of scripts/model-export-requirements.txt (onnx,
onnxruntime, numpy). With --check, also ai-edge-litert (any version; a tool for
this check alone), to compare the answers with the original's on random input.

Next to the file: LICENSE and NOTICE, which are also inside it. Copy the three
to app/src/main/assets/models/facemesh/ and assets/licenses/facemesh/
(as LICENSE.txt and NOTICE.txt), and pin the file in the lock and in the app.
"""

import argparse
import hashlib
import os
import struct
import sys

LOCK = os.path.join(os.path.dirname(os.path.abspath(__file__)), "facemesh-onnx.lock")

NOTICE = """MediaPipe Face Mesh, ONNX file of FFmpeg GUI
https://github.com/marcomorosi06/FFmpegGUI

%(file)s is the face landmark model of MediaPipe by Google
(https://github.com/google-ai-edge/mediapipe, release %(release)s, commit
%(commit)s; face_landmark.tflite, SHA-256
%(weights_sha256)s),
under the Apache License, Version 2.0: see LICENSE, next to it. It must go
together with that LICENSE wherever it is copied.

What was done to it (scripts/export-facemesh.py of FFmpeg GUI):
- The TensorFlow Lite file was converted to ONNX, opset %(opset)s: each
  operation as the one that does the same, the channels first.
- The weights are the original's half floats, unchanged. Nothing was trained,
  fine-tuned, pruned or quantised.

FFmpeg GUI also carries the places of a few points of MediaPipe's average face
(canonical_face_model.obj, same repository, commit and licence), in
core/faces/FaceMesh.kt: turned upright and measured in eye distances.

Google has not reviewed or endorsed this file. It comes with no warranty (see
LICENSE).
"""


def read_lock(path=LOCK):
    values = {}
    with open(path, encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if not line or line.startswith("#"):
                continue
            key, _, value = line.partition(" ")
            values[key] = value.strip()
    return values


def notice_of(lock):
    return NOTICE % lock


def sha256(path):
    with open(path, "rb") as f:
        return hashlib.sha256(f.read()).hexdigest()


# -- Reading a TensorFlow Lite file -----------------------------------------------------


class Table:
    """A table of a FlatBuffer: its fields by their number in the schema."""

    def __init__(self, data, at):
        self.data, self.at = data, at
        self.fields = at - struct.unpack_from("<i", data, at)[0]
        self.size = struct.unpack_from("<H", data, self.fields)[0]

    def _where(self, field):
        slot = 4 + 2 * field
        if slot >= self.size:
            return None
        offset = struct.unpack_from("<H", self.data, self.fields + slot)[0]
        return self.at + offset if offset else None

    def number(self, field, kind="i", default=0):
        at = self._where(field)
        return default if at is None else struct.unpack_from("<" + kind, self.data, at)[0]

    def _target(self, field):
        at = self._where(field)
        return None if at is None else at + struct.unpack_from("<I", self.data, at)[0]

    def table(self, field):
        at = self._target(field)
        return None if at is None else Table(self.data, at)

    def tables(self, field):
        at = self._target(field)
        if at is None:
            return []
        count = struct.unpack_from("<I", self.data, at)[0]
        starts = [at + 4 + 4 * i for i in range(count)]
        return [Table(self.data, s + struct.unpack_from("<I", self.data, s)[0]) for s in starts]

    def numbers(self, field, kind="i"):
        at = self._target(field)
        if at is None:
            return []
        count = struct.unpack_from("<I", self.data, at)[0]
        return list(struct.unpack_from("<%d%s" % (count, kind), self.data, at + 4))


ADD, CONV, DEPTHWISE, DEQUANTIZE, MAX_POOL, PAD, PRELU = 0, 3, 4, 6, 17, 34, 54
FLOAT32, FLOAT16, INT32 = 0, 1, 2
SAME = 0


def convert(data, lock, licence):
    """The ONNX model that does what the TensorFlow Lite file [data] does."""
    import numpy as np
    import onnx
    from onnx import TensorProto, helper, numpy_helper

    model = Table(data, struct.unpack_from("<I", data, 0)[0])
    graph, = model.tables(2)
    buffers = model.tables(4)
    codes = [max(c.number(0, "b"), c.number(3)) for c in model.tables(1)]
    tensors = graph.tables(0)
    shapes = [t.numbers(0) for t in tensors]
    kinds = {FLOAT32: np.float32, FLOAT16: np.float16, INT32: np.int32}

    def constant(i):
        raw = bytes(buffers[tensors[i].number(2, "I")].numbers(0, "B"))
        return np.frombuffer(raw, kinds[tensors[i].number(1, "b")]).reshape(shapes[i]) if raw else None

    nodes, weights = [], []
    # Constants made floats by a DEQUANTIZE, by the tensor that holds them after it.
    floats = {}

    def weight(i, turn):
        """Constant [i], turned to the order ONNX wants, as the name of a float tensor."""
        half = floats.get(i)
        value = turn(half if half is not None else constant(i))
        name = "w%d" % i
        if half is None:
            weights.append(numpy_helper.from_array(np.ascontiguousarray(value), name))
            return name
        weights.append(numpy_helper.from_array(np.ascontiguousarray(value), name + "_half"))
        nodes.append(helper.make_node("Cast", [name + "_half"], [name], to=TensorProto.FLOAT))
        return name

    def pads(padding, size, window, stride, dilation=(1, 1)):
        """What is added around for the output TensorFlow gives: more after than before when it is odd."""
        if padding != SAME:
            return [0, 0, 0, 0]
        before, after = [], []
        for n, k, s, d in zip(size, window, stride, dilation):
            total = max((-(-n // s) - 1) * s + (k - 1) * d + 1 - n, 0)
            before.append(total // 2)
            after.append(total - total // 2)
        return before + after

    def plain(activation):
        if activation:
            raise ValueError("an activation inside an operation (%d) is not read here" % activation)

    source, = graph.numbers(1)
    names = {source: "face"}
    for op in graph.tables(3):
        code = codes[op.number(0, "I")]
        ins, out = op.numbers(1), op.numbers(2)[0]
        options = op.table(4)
        name = names[out] = "t%d" % out
        if code == DEQUANTIZE:
            floats[out] = constant(ins[0])
            continue
        size = shapes[ins[0]][1:3]
        if code in (CONV, DEPTHWISE):
            deep = code == DEPTHWISE
            stride = [options.number(2), options.number(1)]
            dilation = [options.number(6 if deep else 5, default=1), options.number(5 if deep else 4, default=1)]
            plain(options.number(4 if deep else 3, "b"))
            window = shapes[ins[1]][1:3]
            # Output, height, width, input (depthwise: 1, height, width, output) to output, input, height, width.
            kernel = weight(ins[1], lambda w: w.transpose((3, 0, 1, 2) if deep else (0, 3, 1, 2)))
            nodes.append(helper.make_node(
                "Conv", [names[ins[0]], kernel, weight(ins[2], lambda b: b)], [name],
                kernel_shape=window, strides=stride, dilations=dilation,
                group=shapes[ins[0]][3] if deep else 1, pads=pads(options.number(0, "b"), size, window, stride, dilation)))
        elif code == PRELU:
            nodes.append(helper.make_node("PRelu", [names[ins[0]], weight(ins[1], lambda a: a.reshape(-1, 1, 1))], [name]))
        elif code == ADD:
            plain(options.number(0, "b") if options else 0)
            nodes.append(helper.make_node("Add", [names[ins[0]], names[ins[1]]], [name]))
        elif code == MAX_POOL:
            stride = [options.number(2), options.number(1)]
            window = [options.number(4), options.number(3)]
            plain(options.number(5, "b"))
            nodes.append(helper.make_node("MaxPool", [names[ins[0]]], [name], kernel_shape=window, strides=stride,
                                          pads=pads(options.number(0, "b"), size, window, stride)))
        elif code == PAD:
            by = constant(ins[1])[[0, 3, 1, 2]]
            weights.append(numpy_helper.from_array(np.concatenate([by[:, 0], by[:, 1]]).astype(np.int64), name + "_by"))
            nodes.append(helper.make_node("Pad", [names[ins[0]], name + "_by"], [name]))
        else:
            raise ValueError("operation %d is not read here" % code)

    outputs = {int(np.prod(shapes[i])): names[i] for i in graph.numbers(2)}
    for size, name in ((1404, "points"), (1, "score")):
        # One place by one, so the order of the channels is that of the numbers.
        nodes.append(helper.make_node("Flatten", [outputs[size]], [name]))
    made = helper.make_model(
        helper.make_graph(
            nodes, "face_mesh",
            [helper.make_tensor_value_info("face", TensorProto.FLOAT, [1, 3, 192, 192])],
            [helper.make_tensor_value_info("points", TensorProto.FLOAT, [1, 1404]),
             helper.make_tensor_value_info("score", TensorProto.FLOAT, [1, 1])],
            weights),
        opset_imports=[helper.make_opsetid("", int(lock["opset"]))], producer_name="FFmpeg GUI, scripts/export-facemesh.py")
    made.ir_version = 8
    helper.set_model_props(made, {"license": licence, "notice": notice_of(lock)})
    onnx.checker.check_model(made, full_check=True)
    return made


def compare(tflite, made):
    """The largest difference between the answers of the two, on random faces: noise, and smooth blobs."""
    import numpy as np
    import onnxruntime
    from ai_edge_litert.interpreter import Interpreter

    first = Interpreter(tflite, num_threads=1)
    first.allocate_tensors()
    second = onnxruntime.InferenceSession(made, providers=["CPUExecutionProvider"])
    random = np.random.default_rng(0)
    worst = 0.0
    for i in range(12):
        side = [192, 6, 3][i % 3]
        face = random.random((side, side, 3), np.float32).repeat(192 // side, 0).repeat(192 // side, 1)
        first.set_tensor(first.get_input_details()[0]["index"], face[None])
        first.invoke()
        want = sorted((first.get_tensor(d["index"]).ravel() for d in first.get_output_details()), key=len)
        got = sorted((o.ravel() for o in second.run(None, {"face": face.transpose(2, 0, 1)[None]})), key=len)
        worst = max(worst, max(float(np.abs(a - b).max()) for a, b in zip(want, got)))
    return worst


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--weights", required=True)
    parser.add_argument("--licence", required=True)
    parser.add_argument("--out", required=True)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    lock = read_lock()
    for path, key in ((args.weights, "weights_sha256"), (args.licence, "licence_sha256")):
        if sha256(path) != lock[key]:
            sys.exit("%s is not the file scripts/facemesh-onnx.lock pins" % path)
    with open(args.licence, encoding="utf-8") as f:
        licence = f.read()
    with open(args.weights, "rb") as f:
        made = convert(f.read(), lock, licence)
    os.makedirs(args.out, exist_ok=True)
    path = os.path.join(args.out, lock["file"])
    with open(path, "wb") as f:
        f.write(made.SerializeToString(deterministic=True))
    with open(os.path.join(args.out, "LICENSE"), "w", encoding="utf-8", newline="\n") as f:
        f.write(licence)
    with open(os.path.join(args.out, "NOTICE"), "w", encoding="utf-8", newline="\n") as f:
        f.write(notice_of(lock))
    if args.check:
        worst = compare(args.weights, path)
        print("largest difference from the original: %.2g" % worst)
        if worst > 0.01:
            sys.exit("the converted file does not answer as the original does")
    print("%s  %s (%d bytes)" % (sha256(path), lock["file"], os.path.getsize(path)))


if __name__ == "__main__":
    main()
