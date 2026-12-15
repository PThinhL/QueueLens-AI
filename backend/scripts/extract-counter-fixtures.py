"""Convert labeled test images to vectors for the counter matching benchmark."""

import argparse
import json
from pathlib import Path
from time import perf_counter

from ai_edge_litert.interpreter import Interpreter
import numpy as np
from PIL import Image, ImageOps


def extract_image(runtime, input_index, output_index, path):
    with Image.open(path) as source:
        upright = ImageOps.exif_transpose(source)
        image = upright.convert("RGB").resize((224, 224), Image.Resampling.BILINEAR)
        pixels = np.asarray(image, dtype=np.float32)[None, ...] / 255
    started = perf_counter()
    runtime.set_tensor(input_index, pixels)
    runtime.invoke()
    vector = runtime.get_tensor(output_index).reshape(1024)
    norm = np.linalg.norm(vector.astype(np.float64))
    if not np.isfinite(norm) or norm <= 0:
        raise ValueError(f"Invalid MobileNet embedding for {path}")
    return (vector / norm).tolist(), (perf_counter() - started) * 1000


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("manifest", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    model = (
        Path(__file__).resolve().parents[2]
        / "android/app/src/main/assets/MobileNetV3-Small-F32.tflite"
    )
    runtime = Interpreter(model_path=str(model), num_threads=2)
    runtime.allocate_tensors()
    input_tensor, = runtime.get_input_details()
    output_tensor, = runtime.get_output_details()
    if input_tensor["shape"].tolist() != [1, 224, 224, 3] or output_tensor["shape"].tolist() != [1, 1024]:
        raise ValueError("Unexpected MobileNet tensor shape")

    data = json.loads(args.manifest.read_text(encoding="utf-8-sig"))
    timings = []
    for group in ("references", "scans"):
        for row in data[group]:
            name = row.pop("image", None)
            if name:
                row["embedding_vector"], elapsed = extract_image(
                    runtime, input_tensor["index"], output_tensor["index"], args.manifest.parent / name
                )
                timings.append(elapsed)
    args.output.write_text(json.dumps(data), encoding="utf-8")
    if timings:
        print(f"Images: {len(timings)}, host inference p50: {np.percentile(timings, 50):.2f} ms, "
              f"p95: {np.percentile(timings, 95):.2f} ms")


if __name__ == "__main__":
    main()
