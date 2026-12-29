package com.offlineaicamera.perception

/**
 * All 18 required scene categories with human-readable labels.
 */
enum class SceneType(val displayName: String) {
    PORTRAIT_SINGLE("Portrait"),
    PORTRAIT_GROUP("Group Portrait"),
    PORTRAIT_FULL_BODY("Full Body"),
    INDOOR("Indoor"),
    OUTDOOR("Outdoor"),
    LANDSCAPE("Landscape"),
    ARCHITECTURE("Architecture"),
    FOOD("Food"),
    PRODUCT("Product"),
    MACRO("Macro / Close-up"),
    DOCUMENT("Document"),
    NIGHT("Night / Low Light"),
    ACTION_MOVING("Moving Subject"),
    ANIMAL("Animal"),
    FLOWER_PLANT("Flowers & Plants"),
    SUNSET_SUNRISE("Sunset / Sunrise"),
    GENERAL("General Auto"),
    VIDEO("Video")
}
