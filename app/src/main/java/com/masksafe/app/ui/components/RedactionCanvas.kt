package com.masksafe.app.ui.components

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.masksafe.app.data.RedactionBox
import com.masksafe.app.ui.theme.EmeraldPrimary
import kotlin.math.max
import kotlin.math.min

@Composable
fun RedactionCanvas(
    bitmap: Bitmap,
    redactionBoxes: List<RedactionBox>,
    isDrawingMode: Boolean,
    onAddBox: (RectF) -> Unit,
    modifier: Modifier = Modifier
) {
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragCurrent by remember { mutableStateOf<Offset?>(null) }

    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }

    Box(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isDrawingMode, bitmap) {
                    if (!isDrawingMode) return@pointerInput

                    detectDragGestures(
                        onDragStart = { offset ->
                            dragStart = offset
                            dragCurrent = offset
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            dragCurrent = change.position
                        },
                        onDragEnd = {
                            val start = dragStart
                            val current = dragCurrent
                            if (start != null && current != null) {
                                val canvasWidth = size.width.toFloat()
                                val canvasHeight = size.height.toFloat()
                                val imgWidth = bitmap.width.toFloat()
                                val imgHeight = bitmap.height.toFloat()

                                // Compute scaling and centering offsets of the drawn bitmap
                                val scale = min(canvasWidth / imgWidth, canvasHeight / imgHeight)
                                val drawWidth = imgWidth * scale
                                val drawHeight = imgHeight * scale
                                val offsetX = (canvasWidth - drawWidth) / 2f
                                val offsetY = (canvasHeight - drawHeight) / 2f

                                // Convert touch coordinates to image bitmap coordinates
                                val touchLeft = min(start.x, current.x)
                                val touchTop = min(start.y, current.y)
                                val touchRight = max(start.x, current.x)
                                val touchBottom = max(start.y, current.y)

                                val imgLeft = ((touchLeft - offsetX) / scale).coerceIn(0f, imgWidth)
                                val imgTop = ((touchTop - offsetY) / scale).coerceIn(0f, imgHeight)
                                val imgRight = ((touchRight - offsetX) / scale).coerceIn(0f, imgWidth)
                                val imgBottom = ((touchBottom - offsetY) / scale).coerceIn(0f, imgHeight)

                                if (imgRight - imgLeft > 15f && imgBottom - imgTop > 15f) {
                                    onAddBox(RectF(imgLeft, imgTop, imgRight, imgBottom))
                                }
                            }
                            dragStart = null
                            dragCurrent = null
                        },
                        onDragCancel = {
                            dragStart = null
                            dragCurrent = null
                        }
                    )
                }
        ) {
            val canvasWidth = size.width
            val canvasHeight = size.height
            val imgWidth = bitmap.width.toFloat()
            val imgHeight = bitmap.height.toFloat()

            val scale = min(canvasWidth / imgWidth, canvasHeight / imgHeight)
            val drawWidth = imgWidth * scale
            val drawHeight = imgHeight * scale
            val offsetX = (canvasWidth - drawWidth) / 2f
            val offsetY = (canvasHeight - drawHeight) / 2f

            // 1. Draw centered bitmap
            drawImage(
                image = imageBitmap,
                dstOffset = IntOffset(offsetX.toInt(), offsetY.toInt()),
                dstSize = IntSize(drawWidth.toInt(), drawHeight.toInt())
            )

            // 2. Draw live selection rectangle if currently dragging
            val start = dragStart
            val current = dragCurrent
            if (isDrawingMode && start != null && current != null) {
                val left = min(start.x, current.x)
                val top = min(start.y, current.y)
                val width = max(start.x, current.x) - left
                val height = max(start.y, current.y) - top

                // Highlight border
                drawRect(
                    color = EmeraldPrimary,
                    topLeft = Offset(left, top),
                    size = Size(width, height),
                    style = Stroke(width = 4f)
                )

                // Semi-transparent interior
                drawRect(
                    color = EmeraldPrimary.copy(alpha = 0.25f),
                    topLeft = Offset(left, top),
                    size = Size(width, height)
                )
            }
        }
    }
}
