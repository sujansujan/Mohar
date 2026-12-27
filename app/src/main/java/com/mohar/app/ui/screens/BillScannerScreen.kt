package com.mohar.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import com.mohar.app.ui.components.MoharIcons
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mohar.app.data.ocr.MlKitReceiptScanner
import com.mohar.app.data.ocr.OcrScanResult
import com.mohar.app.ui.OcrDraft
import com.mohar.app.ui.components.LedgerCard
import com.mohar.app.ui.components.TabularAmountText
import com.mohar.app.ui.components.rememberMoharHaptics
import com.mohar.app.ui.theme.MoharTheme
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillScannerScreen(
    receiptScanner: MlKitReceiptScanner,
    onUseDraft: (OcrDraft) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val haptics = rememberMoharHaptics()

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var isProcessing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var scanResult by remember { mutableStateOf<OcrScanResult?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPerm = granted
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isProcessing = true
                errorMessage = null
                runCatching { receiptScanner.scanUri(uri, saveThumbnail = true) }
                    .onSuccess { scanResult = it }
                    .onFailure { errorMessage = it.localizedMessage ?: "Failed to read image" }
                isProcessing = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Scan Receipt") },
                navigationIcon = {
                    IconButton(onClick = {
                        haptics.tap()
                        onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // CameraX Preview Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MoharTheme.colors.cardSurface),
                contentAlignment = Alignment.Center
            ) {
                if (hasCameraPerm) {
                    CameraPreviewView(
                        lifecycleOwner = lifecycleOwner,
                        onImageCaptureReady = { imageCapture = it }
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Camera permission needed to scan paper VAT/PAN bills",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Button(onClick = { cameraPermLauncher.launch(Manifest.permission.CAMERA) }) {
                            Text("Enable Camera")
                        }
                        Text(
                            text = "Or pick an eSewa/Fonepay payment screenshot from Gallery below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MoharTheme.colors.textSecondary
                        )
                    }
                }

                if (isProcessing) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.7f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("Reading receipt...", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            errorMessage?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MoharTheme.colors.expense
                )
            }

            // Extracted Result Preview Card
            scanResult?.let { result ->
                val parsed = result.parsedReceipt
                LedgerCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = parsed.merchantName.ifBlank { "Merchant not detected" },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = buildString {
                                        if (parsed.detectedDateRaw.isNotBlank()) append(parsed.detectedDateRaw)
                                        if (parsed.panVatNumber.isNotBlank()) {
                                            if (isNotEmpty()) append(" · ")
                                            append("PAN ${parsed.panVatNumber}")
                                        }
                                        if (isEmpty()) append("Extracted from receipt")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MoharTheme.colors.textSecondary
                                )
                            }
                            if (parsed.totalAmountPaisa != null) {
                                TabularAmountText(
                                    paisa = parsed.totalAmountPaisa,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MoharTheme.colors.expense
                                )
                            } else {
                                Text(
                                    text = "Total?",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MoharTheme.colors.transfer
                                )
                            }
                        }

                        Button(
                            onClick = {
                                haptics.confirm()
                                onUseDraft(OcrDraft(parsed, result.thumbnailPath))
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Check, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pre-fill Transaction Form")
                        }
                    }
                }
            }

            // Capture & Gallery Action Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        haptics.tap()
                        galleryLauncher.launch("image/*")
                    },
                    modifier = Modifier.weight(1f),
                    enabled = !isProcessing
                ) {
                    Icon(MoharIcons.PhotoLibrary, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Gallery / Screenshot")
                }

                Button(
                    onClick = {
                        val capture = imageCapture ?: return@Button
                        haptics.keypad()
                        isProcessing = true
                        errorMessage = null
                        val tempFile = File(context.cacheDir, "mohar_scan_${System.currentTimeMillis()}.jpg")
                        val outputOptions = ImageCapture.OutputFileOptions.Builder(tempFile).build()
                        capture.takePicture(
                            outputOptions,
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                    scope.launch {
                                        runCatching {
                                            receiptScanner.scanUri(Uri.fromFile(tempFile), saveThumbnail = true)
                                        }.onSuccess {
                                            scanResult = it
                                        }.onFailure {
                                            errorMessage = it.localizedMessage ?: "OCR failed"
                                        }
                                        tempFile.delete()
                                        isProcessing = false
                                    }
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    errorMessage = exception.localizedMessage ?: "Capture error"
                                    isProcessing = false
                                }
                            }
                        )
                    },
                    modifier = Modifier.weight(1f),
                    enabled = hasCameraPerm && !isProcessing && imageCapture != null
                ) {
                    Icon(MoharIcons.CameraAlt, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Capture Bill")
                }
            }
        }
    }
}

@Composable
private fun CameraPreviewView(
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    onImageCaptureReady: (ImageCapture) -> Unit
) {
    val context = LocalContext.current
    val cameraProviderFuture = remember { ProcessCameraProvider.getInstance(context) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { cameraProviderFuture.get().unbindAll() }
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            cameraProviderFuture.addListener({
                runCatching {
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val capture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        capture
                    )
                    onImageCaptureReady(capture)
                }
            }, ContextCompat.getMainExecutor(ctx))
            previewView
        }
    )
}
