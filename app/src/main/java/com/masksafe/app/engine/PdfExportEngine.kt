package com.masksafe.app.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

object PdfExportEngine {

    /**
     * Creates a high-fidelity PDF document containing the masked and watermarked document.
     * Dimensions match standard A4 page (595 x 842 points) with margin.
     */
    suspend fun exportToPdfStream(
        bitmap: Bitmap,
        outputStream: OutputStream
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val pdfDoc = PdfDocument()
        try {
            // Standard A4 dimensions in PostScript points (72 points per inch)
            val a4Width = 595
            val a4Height = 842

            // Orientation check: if bitmap is landscape, rotate page
            val isLandscape = bitmap.width > bitmap.height
            val pageWidth = if (isLandscape) a4Height else a4Width
            val pageHeight = if (isLandscape) a4Width else a4Height

            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
            val page = pdfDoc.startPage(pageInfo)
            val canvas: Canvas = page.canvas

            // Fill page background with crisp white
            val bgPaint = Paint().apply { color = Color.WHITE }
            canvas.drawRect(0f, 0f, pageWidth.toFloat(), pageHeight.toFloat(), bgPaint)

            // Calculate destination rect with 24pt margins
            val margin = 24f
            val availWidth = pageWidth - (margin * 2)
            val availHeight = pageHeight - (margin * 2)

            val imgWidth = bitmap.width.toFloat()
            val imgHeight = bitmap.height.toFloat()

            val scale = minOf(availWidth / imgWidth, availHeight / imgHeight)
            val destWidth = imgWidth * scale
            val destHeight = imgHeight * scale

            val destLeft = margin + (availWidth - destWidth) / 2f
            val destTop = margin + (availHeight - destHeight) / 2f

            val destRect = Rect(
                destLeft.toInt(),
                destTop.toInt(),
                (destLeft + destWidth).toInt(),
                (destTop + destHeight).toInt()
            )

            val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            canvas.drawBitmap(bitmap, null, destRect, paint)

            pdfDoc.finishPage(page)
            pdfDoc.writeTo(outputStream)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            pdfDoc.close()
        }
    }

    /**
     * Writes PDF to cache directory for direct sharing (WhatsApp, Gmail, Print).
     */
    suspend fun exportToCachePdf(context: Context, bitmap: Bitmap): Result<File> = withContext(Dispatchers.IO) {
        try {
            val cacheDir = File(context.cacheDir, "shared_docs")
            if (!cacheDir.exists()) cacheDir.mkdirs()

            val pdfFile = File(cacheDir, "MaskPro_Document_${System.currentTimeMillis()}.pdf")
            FileOutputStream(pdfFile).use { fos ->
                val result = exportToPdfStream(bitmap, fos)
                if (result.isFailure) return@withContext Result.failure(result.exceptionOrNull()!!)
            }
            Result.success(pdfFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Writes PDF to a user-selected Storage Access Framework URI.
     */
    suspend fun exportToUri(context: Context, bitmap: Bitmap, uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                exportToPdfStream(bitmap, stream)
            } ?: Result.failure(Exception("Failed to open output stream for URI: $uri"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
