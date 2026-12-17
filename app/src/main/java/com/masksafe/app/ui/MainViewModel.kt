package com.masksafe.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.RectF
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.masksafe.app.data.EntityType
import com.masksafe.app.data.RedactionBox
import com.masksafe.app.data.RedactionType
import com.masksafe.app.data.WatermarkConfig
import com.masksafe.app.data.WatermarkPreset
import com.masksafe.app.engine.IdDetectionEngine
import com.masksafe.app.engine.ImageProcessor
import com.masksafe.app.engine.PdfExportEngine
import com.masksafe.app.engine.TextRecognizerEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MainUiState(
    val originalBitmap: Bitmap? = null,
    val previewBitmap: Bitmap? = null,
    val redactionBoxes: List<RedactionBox> = emptyList(),
    val watermarkConfig: WatermarkConfig = WatermarkConfig(),
    val activeRedactionType: RedactionType = RedactionType.BLACKOUT,
    val isAnalyzing: Boolean = false,
    val isExporting: Boolean = false,
    val statusMessage: String? = null,
    val canUndo: Boolean = false,
    val isDrawingMode: Boolean = false
)

class MainViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val textRecognizer = TextRecognizerEngine()
    private val undoStack = mutableListOf<List<RedactionBox>>()

    fun loadDocument(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzing = true, statusMessage = "Loading document...") }
            val bitmap = ImageProcessor.decodeBitmapFromUri(context, uri)
            if (bitmap == null) {
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        statusMessage = "Could not load image. Please select another file."
                    )
                }
                return@launch
            }

            undoStack.clear()
            _uiState.update {
                it.copy(
                    originalBitmap = bitmap,
                    redactionBoxes = emptyList(),
                    statusMessage = "Scanning for Aadhaar, PAN, and sensitive IDs...",
                    canUndo = false
                )
            }

            // Perform 100% offline OCR & Aadhaar/PAN detection
            val ocrResult = textRecognizer.processImage(bitmap)
            val detectedBoxes = if (ocrResult.isSuccess) {
                IdDetectionEngine.scanDocument(ocrResult.getOrThrow())
            } else {
                emptyList()
            }

            pushUndoState(emptyList())

            val status = if (detectedBoxes.isNotEmpty()) {
                val aadhaarCount = detectedBoxes.count { it.entityType == EntityType.AADHAAR_FIRST_8 }
                val panCount = detectedBoxes.count { it.entityType == EntityType.PAN_CARD }
                if (aadhaarCount > 0) {
                    "Protected! Aadhaar first 8 digits masked (UIDAI compliant). ${detectedBoxes.size} sensitive items redacted."
                } else if (panCount > 0) {
                    "Protected! PAN Card number detected and masked. ${detectedBoxes.size} items redacted."
                } else {
                    "Auto-redacted ${detectedBoxes.size} sensitive items (Phone/DOB/Email)."
                }
            } else {
                "Document ready. Tap or drag to redact, or apply an anti-misuse watermark below."
            }

            _uiState.update {
                it.copy(
                    redactionBoxes = detectedBoxes,
                    isAnalyzing = false,
                    statusMessage = status,
                    canUndo = undoStack.isNotEmpty()
                )
            }

            renderPreview()
        }
    }

    private fun pushUndoState(boxes: List<RedactionBox>) {
        undoStack.add(boxes)
        if (undoStack.size > 20) undoStack.removeAt(0)
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val previous = undoStack.removeAt(undoStack.lastIndex)
        _uiState.update {
            it.copy(
                redactionBoxes = previous,
                canUndo = undoStack.isNotEmpty(),
                statusMessage = "Action undone"
            )
        }
        renderPreview()
    }

    fun toggleRedactionBox(boxId: String) {
        val currentBoxes = _uiState.value.redactionBoxes
        pushUndoState(currentBoxes)

        val updated = currentBoxes.map {
            if (it.id == boxId) it.copy(isEnabled = !it.isEnabled) else it
        }
        _uiState.update { it.copy(redactionBoxes = updated, canUndo = true) }
        renderPreview()
    }

    fun addManualRedactionBox(rect: RectF) {
        val currentBoxes = _uiState.value.redactionBoxes
        pushUndoState(currentBoxes)

        val newBox = RedactionBox(
            rect = rect,
            type = _uiState.value.activeRedactionType,
            label = "Manual Redaction",
            entityType = EntityType.MANUAL_SELECTION
        )
        _uiState.update {
            it.copy(
                redactionBoxes = currentBoxes + newBox,
                canUndo = true,
                statusMessage = "Custom redaction added"
            )
        }
        renderPreview()
    }

    fun removeRedactionBox(boxId: String) {
        val currentBoxes = _uiState.value.redactionBoxes
        pushUndoState(currentBoxes)

        val updated = currentBoxes.filterNot { it.id == boxId }
        _uiState.update { it.copy(redactionBoxes = updated, canUndo = true) }
        renderPreview()
    }

    fun clearAllRedactions() {
        val currentBoxes = _uiState.value.redactionBoxes
        if (currentBoxes.isEmpty()) return
        pushUndoState(currentBoxes)

        _uiState.update {
            it.copy(
                redactionBoxes = emptyList(),
                canUndo = true,
                statusMessage = "All redactions cleared"
            )
        }
        renderPreview()
    }

    fun setRedactionType(type: RedactionType) {
        _uiState.update { it.copy(activeRedactionType = type) }
    }

    fun setDrawingMode(enabled: Boolean) {
        _uiState.update { it.copy(isDrawingMode = enabled) }
    }

    fun updateWatermark(config: WatermarkConfig) {
        _uiState.update { it.copy(watermarkConfig = config) }
        renderPreview()
    }

    fun applyWatermarkPreset(preset: WatermarkPreset) {
        val current = _uiState.value.watermarkConfig
        val newText = if (preset == WatermarkPreset.CUSTOM) current.text else preset.purposeText
        val updated = current.copy(text = newText, isEnabled = true)
        updateWatermark(updated)
    }

    private fun renderPreview() {
        val original = _uiState.value.originalBitmap ?: return
        viewModelScope.launch {
            val rendered = ImageProcessor.renderFinalBitmap(
                original = original,
                boxes = _uiState.value.redactionBoxes,
                watermark = _uiState.value.watermarkConfig
            )
            _uiState.update { it.copy(previewBitmap = rendered) }
        }
    }

    fun saveToGallery(context: Context, onComplete: (Boolean, String) -> Unit) {
        val preview = _uiState.value.previewBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            val result = ImageProcessor.saveToGallery(context, preview)
            _uiState.update { it.copy(isExporting = false) }
            if (result.isSuccess) {
                onComplete(true, "Saved securely to Pictures/MaskSafe")
            } else {
                onComplete(false, result.exceptionOrNull()?.message ?: "Failed to save image")
            }
        }
    }

    fun shareImage(context: Context) {
        val preview = _uiState.value.previewBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            val result = ImageProcessor.saveToCacheForShare(context, preview)
            _uiState.update { it.copy(isExporting = false) }

            result.onSuccess { file ->
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/jpeg"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Share Masked ID"))
            }.onFailure {
                _uiState.update { state -> state.copy(statusMessage = "Could not prepare image for sharing") }
            }
        }
    }

    fun sharePdf(context: Context) {
        val preview = _uiState.value.previewBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            val result = PdfExportEngine.exportToCachePdf(context, preview)
            _uiState.update { it.copy(isExporting = false) }

            result.onSuccess { file ->
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Share Masked Document (PDF)"))
            }.onFailure {
                _uiState.update { state -> state.copy(statusMessage = "Failed to create PDF") }
            }
        }
    }

    fun exportPdfToUri(context: Context, uri: Uri, onComplete: (Boolean, String) -> Unit) {
        val preview = _uiState.value.previewBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            val result = PdfExportEngine.exportToUri(context, preview, uri)
            _uiState.update { it.copy(isExporting = false) }
            if (result.isSuccess) {
                onComplete(true, "PDF exported successfully!")
            } else {
                onComplete(false, result.exceptionOrNull()?.message ?: "Export failed")
            }
        }
    }

    fun closeDocument() {
        _uiState.update {
            MainUiState()
        }
        undoStack.clear()
    }

    override fun onCleared() {
        super.onCleared()
        textRecognizer.close()
    }
}
