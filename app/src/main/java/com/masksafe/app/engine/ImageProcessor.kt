package com.masksafe.app.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.masksafe.app.data.RedactionBox
import com.masksafe.app.data.RedactionType
import com.masksafe.app.data.WatermarkConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import kotlin.math.cos
import kotlin.math.sin

object ImageProcessor {

    /**
     * Decodes and auto-rotates bitmap from URI, downscaling if necessary to preserve memory.
     */
    suspend fun decodeBitmapFromUri(
        context: Context,
        uri: Uri,
        maxDimension: Int = 2560
    ): Bitmap? = withContext(Dispatchers.IO) {
        try {
            // First decode bounds
            var inputStream: InputStream? = context.contentResolver.openInputStream(uri)
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeStream(inputStream, null, options)
            inputStream?.close()

            val srcWidth = options.outWidth
            val srcHeight = options.outHeight
            if (srcWidth <= 0 || srcHeight <= 0) return@withContext null

            // Calculate sample size
            var inSampleSize = 1
            var maxDim = maxOf(srcWidth, srcHeight)
            while (maxDim > maxDimension) {
                inSampleSize *= 2
                maxDim /= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }

            inputStream = context.contentResolver.openInputStream(uri)
            val rawBitmap = BitmapFactory.decodeStream(inputStream, null, decodeOptions)
            inputStream?.close()

            if (rawBitmap == null) return@withContext null

            // Check EXIF orientation
            val orientation = getExifOrientation(context, uri)
            rotateBitmap(rawBitmap, orientation)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun getExifOrientation(context: Context, uri: Uri): Int {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (e: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun rotateBitmap(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }

        val rotated = Bitmap.createBitmap(
            bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true
        )
        if (rotated != bitmap) {
            bitmap.recycle()
        }
        return rotated
    }

    /**
     * Renders enabled redaction boxes and watermarks onto the base bitmap.
     */
    suspend fun renderFinalBitmap(
        original: Bitmap,
        boxes: List<RedactionBox>,
        watermark: WatermarkConfig
    ): Bitmap = withContext(Dispatchers.Default) {
        val result = original.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(result)

        // 1. Render Redaction Boxes
        applyRedactions(canvas, result, boxes)

        // 2. Render Watermark Overlay
        if (watermark.isEnabled && watermark.text.isNotBlank()) {
            applyWatermark(canvas, result.width, result.height, watermark)
        }

        result
    }

    private fun applyRedactions(canvas: Canvas, bitmap: Bitmap, boxes: List<RedactionBox>) {
        val blackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.FILL
        }

        val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }

        for (box in boxes) {
            if (!box.isEnabled) continue
            val r = box.rect

            // Clamp rect to bitmap boundaries
            val left = r.left.coerceIn(0f, bitmap.width.toFloat())
            val top = r.top.coerceIn(0f, bitmap.height.toFloat())
            val right = r.right.coerceIn(0f, bitmap.width.toFloat())
            val bottom = r.bottom.coerceIn(0f, bitmap.height.toFloat())

            if (right <= left || bottom <= top) continue

            when (box.type) {
                RedactionType.BLACKOUT -> {
                    canvas.drawRect(left, top, right, bottom, blackPaint)
                }
                RedactionType.WHITEOUT -> {
                    canvas.drawRect(left, top, right, bottom, whitePaint)
                }
                RedactionType.BLUR -> {
                    applyMosaicBlur(canvas, bitmap, left.toInt(), top.toInt(), (right - left).toInt(), (bottom - top).toInt())
                }
            }
        }
    }

    private fun applyMosaicBlur(
        canvas: Canvas,
        bitmap: Bitmap,
        x: Int,
        y: Int,
        width: Int,
        height: Int
    ) {
        if (width <= 0 || height <= 0 || x + width > bitmap.width || y + height > bitmap.height) return

        try {
            val crop = Bitmap.createBitmap(bitmap, x, y, width, height)
            val pixelateScale = 0.12f // 12% scale down for mosaic
            val smallWidth = maxOf(2, (width * pixelateScale).toInt())
            val smallHeight = maxOf(2, (height * pixelateScale).toInt())

            val small = Bitmap.createScaledBitmap(crop, smallWidth, smallHeight, false)
            val blurred = Bitmap.createScaledBitmap(small, width, height, false)

            canvas.drawBitmap(blurred, x.toFloat(), y.toFloat(), null)

            crop.recycle()
            small.recycle()
            blurred.recycle()
        } catch (e: Exception) {
            // Fallback to solid blackout if mosaic fails
            val fallbackPaint = Paint().apply { color = Color.BLACK }
            canvas.drawRect(x.toFloat(), y.toFloat(), (x + width).toFloat(), (y + height).toFloat(), fallbackPaint)
        }
    }

    private fun applyWatermark(
        canvas: Canvas,
        width: Int,
        height: Int,
        watermark: WatermarkConfig
    ) {
        val alphaInt = (watermark.opacity.coerceIn(0.1f, 0.9f) * 255).toInt()
        val baseSize = (width * 0.045f).coerceIn(24f, 72f)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(alphaInt, 220, 38, 38) // Crimson with alpha
            textSize = baseSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((alphaInt * 0.6f).toInt(), 255, 255, 255)
            textSize = baseSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }

        val text = watermark.fullDisplayText

        canvas.save()
        if (watermark.isRepeated) {
            // Diagonal grid of watermarks across the document
            canvas.rotate(watermark.rotationDegrees, width / 2f, height / 2f)

            val stepX = (width * 0.65f).coerceAtLeast(300f)
            val stepY = (height * 0.20f).coerceAtLeast(140f)

            val startX = -width * 0.5f
            val endX = width * 1.5f
            val startY = -height * 0.5f
            val endY = height * 1.5f

            var y = startY
            var row = 0
            while (y < endY) {
                val offsetX = if (row % 2 == 1) stepX / 2f else 0f
                var x = startX + offsetX
                while (x < endX) {
                    canvas.drawText(text, x, y, shadowPaint)
                    canvas.drawText(text, x, y, textPaint)
                    x += stepX
                }
                y += stepY
                row++
            }
        } else {
            // Single bold central banner
            canvas.rotate(watermark.rotationDegrees, width / 2f, height / 2f)
            val bannerPaint = Paint().apply {
                textSize = baseSize * 1.35f
                color = Color.argb(alphaInt, 220, 38, 38)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(text, width / 2f, height / 2f, bannerPaint)
        }
        canvas.restore()
    }

    /**
     * Saves bitmap to MediaStore under Pictures/MaskSafe.
     */
    suspend fun saveToGallery(context: Context, bitmap: Bitmap): Result<Uri> = withContext(Dispatchers.IO) {
        try {
            val filename = "MaskPro_${System.currentTimeMillis()}.jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/MaskPro")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext Result.failure(Exception("Failed to create MediaStore entry"))

            resolver.openOutputStream(uri)?.use { stream ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)
            } ?: return@withContext Result.failure(Exception("Failed to open output stream"))

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }

            Result.success(uri)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Saves bitmap to app cache for instant sharing via FileProvider.
     */
    suspend fun saveToCacheForShare(context: Context, bitmap: Bitmap): Result<File> = withContext(Dispatchers.IO) {
        try {
            val cacheDir = File(context.cacheDir, "shared_docs")
            if (!cacheDir.exists()) cacheDir.mkdirs()

            val shareFile = File(cacheDir, "MaskSafe_Redacted_${System.currentTimeMillis()}.jpg")
            FileOutputStream(shareFile).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)
            }
            Result.success(shareFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
