#!/usr/bin/env python3
"""
Transfer-learning script for an optional custom LiteRT / TFLite INT8 scene classifier.
Architecture: MobileNetV3-Small (224x224) fine-tuned on your local directory dataset:

    dataset_dir/
      train/
        architecture/ food/ indoor/ landscape/ macro/ night/ product/ document/ ...
      val/
        architecture/ food/ indoor/ landscape/ macro/ night/ product/ document/ ...

Exports:
  - scene_classifier_int8.tflite   (Full integer quantized for Helio G99 CPU/NEON)
  - scene_labels.txt               (Ordered label names matching output logits)

No fabricated metrics or hidden downloads. Run with your licensed dataset.
"""
import argparse
import os
import pathlib
import numpy as np
import tensorflow as tf


def representative_dataset_gen(dataset, num_batches=50):
    for images, _ in dataset.take(num_batches):
        for i in range(images.shape[0]):
            sample = tf.expand_dims(tf.cast(images[i], tf.float32), axis=0)
            yield [sample]


def build_model(num_classes: int, input_size: int) -> tf.keras.Model:
    base = tf.keras.applications.MobileNetV3Small(
        input_shape=(input_size, input_size, 3),
        include_top=False,
        weights="imagenet",
        minimalistic=False,
    )
    base.trainable = False

    inputs = tf.keras.Input(shape=(input_size, input_size, 3))
    x = tf.keras.applications.mobilenet_v3.preprocess_input(inputs)
    x = base(x, training=False)
    x = tf.keras.layers.GlobalAveragePooling2D()(x)
    x = tf.keras.layers.Dropout(0.25)(x)
    outputs = tf.keras.layers.Dense(num_classes, activation="softmax")(x)
    return tf.keras.Model(inputs, outputs)


def main():
    parser = argparse.ArgumentParser(description="Train & INT8-quantize scene classifier for LiteRT.")
    parser.add_argument("--data-dir", required=True, help="Root folder containing train/ and val/.")
    parser.add_argument("--out-dir", default="out_model", help="Output directory for .tflite and labels.")
    parser.add_argument("--img-size", type=int, default=224)
    parser.add_argument("--batch-size", type=int, default=32)
    parser.add_argument("--epochs", type=int, default=12)
    parser.add_argument("--fine-tune-epochs", type=int, default=6)
    args = parser.parse_args()

    out_dir = pathlib.Path(args.out_dir)
    out_dir.mkdir(parents=True, exist_ok=True)

    train_ds = tf.keras.utils.image_dataset_from_directory(
        os.path.join(args.data_dir, "train"),
        image_size=(args.img_size, args.img_size),
        batch_size=args.batch_size,
        label_mode="categorical",
    )
    val_ds = tf.keras.utils.image_dataset_from_directory(
        os.path.join(args.data_dir, "val"),
        image_size=(args.img_size, args.img_size),
        batch_size=args.batch_size,
        label_mode="categorical",
    )

    class_names = train_ds.class_names
    print(f"Found {len(class_names)} classes: {class_names}")

    labels_path = out_dir / "scene_labels.txt"
    labels_path.write_text("\n".join(class_names) + "\n", encoding="utf-8")

    AUTOTUNE = tf.data.AUTOTUNE
    aug = tf.keras.Sequential([
        tf.keras.layers.RandomFlip("horizontal"),
        tf.keras.layers.RandomRotation(0.08),
        tf.keras.layers.RandomBrightness(0.15),
    ])
    train_ds = train_ds.map(lambda x, y: (aug(x, training=True), y), num_parallel_calls=AUTOTUNE).prefetch(AUTOTUNE)
    val_ds_pref = val_ds.prefetch(AUTOTUNE)

    model = build_model(len(class_names), args.img_size)
    model.compile(
        optimizer=tf.keras.optimizers.Adam(1e-3),
        loss="categorical_crossentropy",
        metrics=["accuracy"],
    )
    model.fit(train_ds, validation_data=val_ds_pref, epochs=args.epochs)

    # Optional fine-tuning of top layers
    if args.fine_tune_epochs > 0:
        base_layer = model.layers[2]
        base_layer.trainable = True
        for layer in base_layer.layers[:-30]:
            layer.trainable = False
        model.compile(
            optimizer=tf.keras.optimizers.Adam(1e-4),
            loss="categorical_crossentropy",
            metrics=["accuracy"],
        )
        model.fit(train_ds, validation_data=val_ds_pref, epochs=args.fine_tune_epochs)

    # Convert to INT8 LiteRT / TFLite
    converter = tf.lite.TFLiteConverter.from_keras_model(model)
    converter.optimizations = [tf.lite.Optimize.DEFAULT]
    converter.representative_dataset = lambda: representative_dataset_gen(val_ds)
    converter.target_spec.supported_ops = [tf.lite.OpsSet.TFLITE_BUILTINS_INT8]
    converter.inference_input_type = tf.uint8
    converter.inference_output_type = tf.uint8
    tflite_model = converter.convert()

    tflite_path = out_dir / "scene_classifier_int8.tflite"
    tflite_path.write_bytes(tflite_model)
    size_mb = len(tflite_model) / (1024 * 1024)
    print(f"Saved quantized model: {tflite_path} ({size_mb:.2f} MB)")
    print(f"Copy {tflite_path.name} and {labels_path.name} into app/src/main/assets/models/")


if __name__ == "__main__":
    main()
