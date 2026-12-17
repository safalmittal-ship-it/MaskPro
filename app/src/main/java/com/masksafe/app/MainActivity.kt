package com.masksafe.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.masksafe.app.billing.BillingManager
import com.masksafe.app.ui.MainViewModel
import com.masksafe.app.ui.screens.EditorScreen
import com.masksafe.app.ui.screens.HomeScreen
import com.masksafe.app.ui.theme.BgDark
import com.masksafe.app.ui.theme.MaskSafeTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private lateinit var billingManager: BillingManager

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        billingManager = BillingManager(this).apply { startConnection() }

        // Handle shared image from other apps (e.g. Gallery or WhatsApp)
        handleIncomingIntent(intent)

        setContent {
            MaskSafeTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = BgDark
                ) {
                    val uiState by viewModel.uiState.collectAsState()
                    val isPro by billingManager.isPro.collectAsState()
                    val proPrice by billingManager.formattedPrice.collectAsState()
                    val billingStatus by billingManager.statusMessage.collectAsState()

                    LaunchedEffect(billingStatus) {
                        billingStatus?.let { msg ->
                            Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                            billingManager.clearStatusMessage()
                        }
                    }

                    if (uiState.originalBitmap == null) {
                        HomeScreen(
                            onSelectImage = { uri ->
                                viewModel.loadDocument(this@MainActivity, uri)
                            },
                            isPro = isPro,
                            proPrice = proPrice,
                            onUpgradePro = {
                                billingManager.launchPurchaseFlow(this@MainActivity)
                            },
                            onRestorePurchases = {
                                billingManager.queryExistingPurchases()
                                Toast.makeText(this@MainActivity, "Checking Play Store purchases...", Toast.LENGTH_SHORT).show()
                            }
                        )
                    } else {
                        EditorScreen(
                            uiState = uiState,
                            onBack = { viewModel.closeDocument() },
                            onUndo = { viewModel.undo() },
                            onClearAll = { viewModel.clearAllRedactions() },
                            onAddBox = { rect -> viewModel.addManualRedactionBox(rect) },
                            onToggleBox = { id -> viewModel.toggleRedactionBox(id) },
                            onRemoveBox = { id -> viewModel.removeRedactionBox(id) },
                            onSetRedactionType = { type -> viewModel.setRedactionType(type) },
                            onSetDrawingMode = { drawing -> viewModel.setDrawingMode(drawing) },
                            onUpdateWatermark = { config -> viewModel.updateWatermark(config) },
                            onSaveToGallery = {
                                viewModel.saveToGallery(this@MainActivity) { success, msg ->
                                    Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                                }
                            },
                            onExportPdfToUri = { uri ->
                                viewModel.exportPdfToUri(this@MainActivity, uri) { success, msg ->
                                    Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                                }
                            },
                            onShareImage = { viewModel.shareImage(this@MainActivity) },
                            onSharePdf = { viewModel.sharePdf(this@MainActivity) }
                        )
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        if (::billingManager.isInitialized) {
            billingManager.endConnection()
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type?.startsWith("image/") == true) {
            val imageUri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            imageUri?.let {
                viewModel.loadDocument(this, it)
            }
        }
    }
}
