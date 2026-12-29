# Dataset Documentation & Licensing

No datasets or training metrics have been fabricated for this project.
If you choose to train the optional custom `scene_classifier_int8.tflite` model using `ml/train_scene_classifier.py`, the following public datasets cover the 18 scene categories:

| Dataset | Covered Scenes | License / Usage Notes |
| --- | --- | --- |
| **Places365-Standard** | Outdoor, Landscape, Architecture, Indoor, Night, Sunset/Sunrise | Research/academic use (check MIT CSAIL license before commercial redistribution) |
| **Food-101** | Food photography | Academic/research distribution (ETH Zurich) |
| **MIT Indoor Scenes (67)** | Indoor photography | Research use |
| **Oxford Flowers 102** | Flowers & Plants, Macro | Non-commercial research use |
| **Open Images V7 (subsets)** | Animals, Products, Portraits, Documents | Images are CC BY 2.0 (verify individual attribution); annotations CC BY 4.0 |

## Important Privacy & Commercial Note
- For commercial app distribution, use only datasets whose licenses explicitly permit commercial model weights or collect your own consented photography set.
- All inference runs **locally on the device**. End-user photographs are never collected or uploaded for training.
