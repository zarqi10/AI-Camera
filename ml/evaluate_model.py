#!/usr/bin/env python3
"""
Evaluates a quantized LiteRT / TFLite scene classifier on a validation folder:
  - Top-1 accuracy
  - Macro F1 score
  - Model size (MB)
  - Host CPU inference latency (note: mobile latency will differ!)
"""
import argparse
import os
import time
import numpy as np
import tensorflow as tf
from sklearn.metrics import classification_report


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--model", required=True)
    parser.add_argument("--labels", required=True)
    parser.add_argument("--val-dir", required=True)
    parser.add_argument("--img-size", type=int, default=224)
    args = parser.parse_args()

    with open(args.labels, "r", encoding="utf-8") as f:
        labels = [line.strip() for line in f if line.strip()]

    interpreter = tf.lite.Interpreter(model_path=args.model)
    interpreter.allocate_tensors()
    in_det = interpreter.get_input_details()[0]
    out_det = interpreter.get_output_details()[0]

    val_ds = tf.keras.utils.image_dataset_from_directory(
        args.val_dir,
        image_size=(args.img_size, args.img_size),
        batch_size=1,
        shuffle=False,
    )

    y_true, y_pred, times_ms = [], [], []
    for img, lbl in val_ds:
        arr = img.numpy().astype(in_det["dtype"])
        interpreter.set_tensor(in_det["index"], arr)
        t0 = time.perf_counter()
        interpreter.invoke()
        times_ms.append((time.perf_counter() - t0) * 1000.0)
        out = interpreter.get_tensor(out_det["index"])[0]
        y_true.append(int(lbl.numpy()[0]))
        y_pred.append(int(np.argmax(out)))

    size_mb = os.path.getsize(args.model) / (1024 * 1024)
    print(f"Model: {args.model} ({size_mb:.2f} MB)")
    print(f"Samples evaluated: {len(y_true)}")
    print(f"Median host latency: {np.median(times_ms):.2f} ms (NOT a Redmi Note 14 benchmark)")
    print(classification_report(y_true, y_pred, target_names=labels, zero_division=0))


if __name__ == "__main__":
    main()
