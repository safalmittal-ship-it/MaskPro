package com.masksafe.app.ui.screens

import android.graphics.RectF
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.masksafe.app.data.RedactionBox
import com.masksafe.app.data.RedactionType
import com.masksafe.app.data.WatermarkConfig
import com.masksafe.app.ui.MainUiState
import com.masksafe.app.ui.components.ExportSheet
import com.masksafe.app.ui.components.RedactionCanvas
import com.masksafe.app.ui.components.WatermarkSheet
import com.masksafe.app.ui.theme.BgDark
import com.masksafe.app.ui.theme.CardBorder
import com.masksafe.app.ui.theme.CardElevated
import com.masksafe.app.ui.theme.CyberCyan
import com.masksafe.app.ui.theme.DangerRed
import com.masksafe.app.ui.theme.EmeraldPrimary
import com.masksafe.app.ui.theme.SurfaceDark
import com.masksafe.app.ui.theme.TextMuted
import com.masksafe.app.ui.theme.TextPrimary
import com.masksafe.app.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onUndo: () -> Unit,
    onClearAll: () -> Unit,
    onAddBox: (RectF) -> Unit,
    onToggleBox: (String) -> Unit,
    onRemoveBox: (String) -> Unit,
    onSetRedactionType: (RedactionType) -> Unit,
    onSetDrawingMode: (Boolean) -> Unit,
    onUpdateWatermark: (WatermarkConfig) -> Unit,
    onSaveToGallery: () -> Unit,
    onExportPdfToUri: (Uri) -> Unit,
    onShareImage: () -> Unit,
    onSharePdf: () -> Unit
) {
    val context = LocalContext.current
    var showWatermarkSheet by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }

    // SAF PDF Save Launcher
    val pdfCreateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        uri?.let { onExportPdfToUri(it) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .statusBarsPadding()
    ) {
        // Top App Bar
        TopAppBar(
            title = {
                Text(
                    text = "Mask Pro Editor",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = TextPrimary
                    )
                }
            },
            actions = {
                // Undo Button
                IconButton(
                    onClick = onUndo,
                    enabled = uiState.canUndo
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = "Undo",
                        tint = if (uiState.canUndo) TextPrimary else TextMuted
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                // Export & Share Pill Button
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { showExportSheet = true },
                    shape = RoundedCornerShape(20.dp),
                    color = EmeraldPrimary,
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.IosShare,
                            contentDescription = null,
                            tint = BgDark,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Export",
                            color = BgDark,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = BgDark
            )
        )

        // Status / Security Info Banner
        uiState.statusMessage?.let { status ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, CardBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Center Workstation Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            val bitmap = uiState.previewBitmap ?: uiState.originalBitmap
            if (bitmap != null) {
                RedactionCanvas(
                    bitmap = bitmap,
                    redactionBoxes = uiState.redactionBoxes,
                    isDrawingMode = uiState.isDrawingMode,
                    onAddBox = onAddBox,
                    modifier = Modifier.fillMaxSize()
                )

                // Instruction banner when drawing mode is ON
                if (uiState.isDrawingMode) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp),
                        shape = RoundedCornerShape(20.dp),
                        color = BgDark.copy(alpha = 0.90f),
                        border = BorderStroke(1.dp, EmeraldPrimary)
                    ) {
                        Text(
                            text = "✍️ Drag your finger to redact any area (signature/photo/text)",
                            color = EmeraldPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            } else {
                CircularProgressIndicator(color = EmeraldPrimary)
            }
        }

        // Bottom Controls Container
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            color = SurfaceDark,
            border = BorderStroke(1.dp, CardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                // Row 1: Detected Items Chips (Scrollable)
                if (uiState.redactionBoxes.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Redactions (${uiState.redactionBoxes.count { it.isEnabled }}):",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )

                        uiState.redactionBoxes.forEach { box ->
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onToggleBox(box.id) },
                                shape = RoundedCornerShape(16.dp),
                                color = if (box.isEnabled) EmeraldPrimary.copy(alpha = 0.15f) else CardElevated,
                                border = BorderStroke(
                                    1.dp,
                                    if (box.isEnabled) EmeraldPrimary.copy(alpha = 0.5f) else CardBorder
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (box.isEnabled) Icons.Default.Check else Icons.Default.Close,
                                        contentDescription = null,
                                        tint = if (box.isEnabled) EmeraldPrimary else TextMuted,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = box.label,
                                        fontSize = 11.sp,
                                        color = if (box.isEnabled) TextPrimary else TextMuted,
                                        fontWeight = if (box.isEnabled) FontWeight.Medium else FontWeight.Normal
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Remove",
                                        tint = DangerRed.copy(alpha = 0.8f),
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clickable { onRemoveBox(box.id) }
                                    )
                                }
                            }
                        }

                        // Clear all text button
                        Text(
                            text = "Clear All",
                            color = DangerRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clickable(onClick = onClearAll)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                }

                // Row 2: Action Control Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Manual Draw Button
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSetDrawingMode(!uiState.isDrawingMode) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (uiState.isDrawingMode) EmeraldPrimary else CardElevated,
                        border = BorderStroke(
                            1.dp,
                            if (uiState.isDrawingMode) EmeraldPrimary else CardBorder
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Brush,
                                contentDescription = null,
                                tint = if (uiState.isDrawingMode) BgDark else TextPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (uiState.isDrawingMode) "Done" else "Draw Box",
                                color = if (uiState.isDrawingMode) BgDark else TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    // Redaction Style (Black / Blur)
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                val nextType = when (uiState.activeRedactionType) {
                                    RedactionType.BLACKOUT -> RedactionType.BLUR
                                    RedactionType.BLUR -> RedactionType.WHITEOUT
                                    RedactionType.WHITEOUT -> RedactionType.BLACKOUT
                                }
                                onSetRedactionType(nextType)
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = CardElevated,
                        border = BorderStroke(1.dp, CardBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Style: ${uiState.activeRedactionType.name.lowercase().replaceFirstChar { it.uppercase() }}",
                                color = CyberCyan,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    // Watermark Config Button
                    Surface(
                        modifier = Modifier
                            .weight(1.2f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showWatermarkSheet = true },
                        shape = RoundedCornerShape(12.dp),
                        color = CardElevated,
                        border = BorderStroke(1.dp, CardBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = if (uiState.watermarkConfig.isEnabled) EmeraldPrimary else TextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (uiState.watermarkConfig.isEnabled) "Watermark: ON" else "Watermark",
                                color = if (uiState.watermarkConfig.isEnabled) EmeraldPrimary else TextSecondary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }

    // Watermark Bottom Sheet
    if (showWatermarkSheet) {
        WatermarkSheet(
            config = uiState.watermarkConfig,
            onConfigChange = onUpdateWatermark,
            onDismiss = { showWatermarkSheet = false }
        )
    }

    // Export Bottom Sheet
    if (showExportSheet) {
        ExportSheet(
            isExporting = uiState.isExporting,
            onSaveToGallery = {
                onSaveToGallery()
                showExportSheet = false
            },
            onSaveAsPdf = {
                showExportSheet = false
                val defaultPdfName = "Masked_${System.currentTimeMillis()}.pdf"
                pdfCreateLauncher.launch(defaultPdfName)
            },
            onShareImage = {
                onShareImage()
                showExportSheet = false
            },
            onSharePdf = {
                onSharePdf()
                showExportSheet = false
            },
            onDismiss = { showExportSheet = false }
        )
    }
}
