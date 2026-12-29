# On-Device AI Models Directory

This app runs **100% offline** using a hybrid architecture:

1. **Bundled ML Kit Models (works immediately out-of-the-box with zero manual downloads)**:
   - `com.google.mlkit:face-detection:16.1.7` (bundled fast/landmark face detection, ~2.8 MB compressed)
   - `com.google.mlkit:image-labeling:17.0.9` (bundled 400+ class MobileNet-based scene/object labeler, ~1.2 MB compressed)
   - Both run locally with no network, no API key, and no Play Services download wait.

2. **Optional Custom LiteRT Scene Classifier (`scene_classifier_int8.tflite`)**:
   - Place a quantized INT8 `.tflite` file at `app/src/main/assets/models/scene_classifier_int8.tflite` and its label list at `app/src/main/assets/models/scene_labels.txt`.
   - `LiteRtSceneClassifier.kt` automatically detects and loads it when present. If absent, the app seamlessly uses the bundled ML Kit + mathematical YUV analyzer hybrid pipeline with zero errors or downtime.
   - To train or export your own model, see `ml/train_scene_classifier.py` and `ml/download_pretrained_models.sh`.
