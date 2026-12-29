package com.offlineaicamera.composition

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.offlineaicamera.perception.DetectedFaceInfo
import com.offlineaicamera.perception.SceneType

@Composable
fun CompositionOverlay(
    showGrid: Boolean,
    showGuides: Boolean,
    scene: SceneType,
    faces: List<DetectedFaceInfo>,
    guidance: CompositionGuidance,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Rule of thirds gridlines
        if (showGrid) {
            val gridColor = Color.White.copy(alpha = 0.28f)
            val stroke = 1.5f
            drawLine(gridColor, Offset(w / 3f, 0f), Offset(w / 3f, h), stroke)
            drawLine(gridColor, Offset(2f * w / 3f, 0f), Offset(2f * w / 3f, h), stroke)
            drawLine(gridColor, Offset(0f, h / 3f), Offset(w, h / 3f), stroke)
            drawLine(gridColor, Offset(0f, 2f * h / 3f), Offset(w, 2f * h / 3f), stroke)
        }

        if (!showGuides) return@Canvas

        // Horizon level indicator (green when level, amber when tilted)
        val levelColor = if (guidance.isHorizonLevel) Color(0xFF4CAF50) else Color(0xFFFFC107)
        val center = Offset(w / 2f, h / 2f)
        val halfLen = w * 0.14f
        drawLine(
            color = levelColor.copy(alpha = 0.55f),
            start = Offset(center.x - halfLen - 18f, center.y),
            end = Offset(center.x - halfLen, center.y),
            strokeWidth = 3f
        )
        drawLine(
            color = levelColor.copy(alpha = 0.55f),
            start = Offset(center.x + halfLen, center.y),
            end = Offset(center.x + halfLen + 18f, center.y),
            strokeWidth = 3f
        )
        rotate(degrees = -guidance.horizonRollDegrees.coerceIn(-25f, 25f), pivot = center) {
            drawLine(
                color = levelColor.copy(alpha = 0.85f),
                start = Offset(center.x - halfLen, center.y),
                end = Offset(center.x + halfLen, center.y),
                strokeWidth = 3.5f
            )
        }

        // Detected face/eye focus brackets
        faces.forEach { face ->
            val left = face.box.left * w
            val top = face.box.top * h
            val bw = face.box.width() * w
            val bh = face.box.height() * h
            val boxColor = if (guidance.subjectEdgeWarning) Color(0xFFFFB74D) else Color(0xFF69F0AE)
            drawRoundRect(
                color = boxColor,
                topLeft = Offset(left, top),
                size = Size(bw, bh),
                cornerRadius = CornerRadius(16f, 16f),
                style = Stroke(width = 3.5f)
            )
        }

        // Subtle framing guide for Document or Portrait scenes
        if (scene == SceneType.DOCUMENT) {
            val padX = w * 0.12f
            val padY = h * 0.18f
            drawRoundRect(
                color = Color.White.copy(alpha = 0.5f),
                topLeft = Offset(padX, padY),
                size = Size(w - padX * 2f, h - padY * 2f),
                cornerRadius = CornerRadius(20f, 20f),
                style = Stroke(width = 2.5f)
            )
        }
    }
}
