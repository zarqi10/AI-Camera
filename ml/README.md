# ML Pipeline Overview

The Android app already ships with **zero-config bundled offline AI** (ML Kit Face Detection + ML Kit Image Labeling + pure-Kotlin YUV analysis). You do **not** need to run Python training to build or use the APK.

If you want to add a custom quantized LiteRT scene classifier:

1. Prepare `train/` and `val/` folders with licensed images for your target classes.
2. Install dependencies:
   ```bash
   pip install -r ml/requirements.txt
   ```
3. Train and INT8-quantize MobileNetV3-Small:
   ```bash
   python3 ml/train_scene_classifier.py --data-dir ./my_dataset --out-dir ./out_model
   ```
4. Evaluate locally:
   ```bash
   python3 ml/evaluate_model.py \
     --model ./out_model/scene_classifier_int8.tflite \
     --labels ./out_model/scene_labels.txt \
     --val-dir ./my_dataset/val
   ```
5. Copy `scene_classifier_int8.tflite` and `scene_labels.txt` into `app/src/main/assets/models/` and rebuild the APK.
