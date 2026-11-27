package com.oncheck.app.ui.screens.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.oncheck.app.domain.model.ExtractedReceiptData
import com.oncheck.app.ui.common.UiState
import java.io.File
import java.io.InputStream
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_IMAGE_DIMENSION = 2048

@Composable
fun ScannerScreen(
    onBack: () -> Unit,
    onReceiptReady: (ExtractedReceiptData) -> Unit,
    viewModel: ScannerViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var cameraEnabled by remember { mutableStateOf(false) }
    var selectedImage by remember { mutableStateOf<Uri?>(null) }
    val permissionRequest = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        cameraEnabled = granted
        if (!granted) viewModel.showError("A permissão da câmera foi negada.")
    }
    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            selectedImage = uri
            scope.launch {
                val bitmap = withContext(Dispatchers.IO) {
                    decodeSampledBitmap { context.contentResolver.openInputStream(uri) }
                }
                if (bitmap != null) {
                    viewModel.analyzeReceipt(bitmap)
                } else {
                    viewModel.showError("Não foi possível abrir a imagem selecionada.")
                }
            }
        }
    }

    LaunchedEffect(uiState) {
        val result = uiState
        if (result is UiState.Success) {
            viewModel.consumeResult()
            onReceiptReady(result.data)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Analisar recibo", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        Text("Fotografe ou selecione uma imagem para extrair os dados com Gemini.")
        Spacer(Modifier.height(16.dp))
        selectedImage?.let { uri ->
            AsyncImage(
                model = uri,
                contentDescription = "Imagem do recibo selecionado",
                modifier = Modifier.size(180.dp),
            )
            Spacer(Modifier.height(12.dp))
        }
        if (cameraEnabled && uiState !is UiState.Loading) {
            CameraCapturePreview(
                modifier = Modifier.fillMaxWidth().weight(1f),
                onCapture = { bitmap, uri ->
                    selectedImage = uri
                    viewModel.analyzeReceipt(bitmap)
                },
                onError = viewModel::showError,
            )
        }
        when (val state = uiState) {
            UiState.Loading -> {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text("Analisando imagem…")
            }
            is UiState.Error -> {
                Text(state.message, color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(12.dp))
                Button(onClick = viewModel::retry) { Text("Tentar novamente") }
            }
            else -> {
                Button(onClick = { galleryPicker.launch("image/*") }) {
                    Text("Selecionar imagem")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            cameraEnabled = true
                        } else {
                            permissionRequest.launch(Manifest.permission.CAMERA)
                        }
                    },
                ) {
                    Text(if (cameraEnabled) "Câmera ativa" else "Abrir câmera")
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = onBack) { Text("Voltar") }
    }
}

@Composable
private fun CameraCapturePreview(
    modifier: Modifier,
    onCapture: (Bitmap, Uri) -> Unit,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember { PreviewView(context) }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }
    val cameraProviderFuture = remember { ProcessCameraProvider.getInstance(context) }

    DisposableEffect(cameraProviderFuture, lifecycleOwner) {
        val listener = Runnable {
            runCatching {
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageCapture,
                )
            }.onFailure { onError(it.message ?: "Não foi possível iniciar a câmera.") }
        }
        cameraProviderFuture.addListener(listener, ContextCompat.getMainExecutor(context))
        onDispose {
            if (cameraProviderFuture.isDone) {
                runCatching { cameraProviderFuture.get().unbindAll() }
            }
            cameraExecutor.shutdown()
        }
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxWidth().weight(1f),
        )
        Button(
            onClick = {
                val outputFile = File(context.cacheDir, "receipt-${System.currentTimeMillis()}.jpg")
                val outputOptions = ImageCapture.OutputFileOptions.Builder(outputFile).build()
                imageCapture.takePicture(
                    outputOptions,
                    cameraExecutor,
                    object : ImageCapture.OnImageSavedCallback {
                        override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                            cameraExecutor.execute {
                                val bitmap = decodeSampledBitmap { outputFile.inputStream() }
                                if (bitmap != null) {
                                    onCapture(bitmap, Uri.fromFile(outputFile))
                                } else {
                                    onError("Não foi possível abrir a foto capturada.")
                                }
                            }
                        }

                        override fun onError(exception: ImageCaptureException) {
                            onError(exception.message ?: "Não foi possível capturar a foto.")
                        }
                    },
                )
            },
        ) {
            Text("Tirar foto")
        }
    }
}

private fun decodeSampledBitmap(openStream: () -> InputStream?): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    openStream()?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return null
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sampleSize = 1
    while (bounds.outWidth / sampleSize > MAX_IMAGE_DIMENSION ||
        bounds.outHeight / sampleSize > MAX_IMAGE_DIMENSION
    ) {
        sampleSize *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    return openStream()?.use { BitmapFactory.decodeStream(it, null, options) }
}
