package com.oncheck.app.ui.screens.scanner

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.oncheck.app.R
import com.oncheck.app.domain.model.ExtractedReceiptData
import com.oncheck.app.domain.receipt.AnalysisStep
import com.oncheck.app.domain.receipt.ExtractionMode
import com.oncheck.app.ui.common.UiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

private const val MAX_IMAGE_DIMENSION = 2048

@Composable
fun ScannerScreen(
    onBack: () -> Unit,
    onReceiptReady: (ExtractedReceiptData) -> Unit,
    onManualEntry: () -> Unit,
    viewModel: ScannerViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val cameraPermissionDeniedMessage = stringResource(R.string.scanner_camera_permission_denied)
    val cameraStartFailedMessage = stringResource(R.string.scanner_camera_start_failed)
    val cameraCaptureFailedMessage = stringResource(R.string.scanner_camera_capture_failed)
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val analysisStep by viewModel.analysisStep.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val imageCache = remember(context) { ReceiptImageCache(context) }
    val debugModeEnabled = viewModel.canChangeExtractionMode
    var cameraEnabled by remember { mutableStateOf(false) }
    var selectedImage by remember { mutableStateOf<Uri?>(null) }

    val analyzeImage: (Uri) -> Unit = { uri ->
        selectedImage = uri
        scope.launch {
            try {
                val cachedImage = imageCache.copyToCache(uri)
                val bitmap =
                    withContext(Dispatchers.IO) {
                        decodeSampledBitmap(context, Uri.fromFile(cachedImage))
                    }
                viewModel.analyzeReceipt(bitmap, cachedImage.path)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                viewModel.showError(resources.getString(scannerImageReadErrorResource(exception)))
            }
        }
    }

    val permissionRequest =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { granted ->
            cameraEnabled = granted
            if (!granted) viewModel.showError(cameraPermissionDeniedMessage)
        }
    val galleryPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) analyzeImage(uri)
        }

    LaunchedEffect(uiState) {
        val result = uiState
        if (result is UiState.Success) {
            viewModel.consumeResult()
            onReceiptReady(result.data)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(R.string.scanner_title),
                modifier =
                    Modifier.pointerInput(debugModeEnabled, uiState) {
                        if (debugModeEnabled && uiState != UiState.Loading) {
                            detectTapGestures(
                                onLongPress = {
                                    val mode = viewModel.advanceExtractionMode()
                                    scope.launch {
                                        snackbarHostState.showSnackbar(resources.getString(mode.labelResource()))
                                    }
                                },
                            )
                        }
                    },
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.scanner_hint))
            Spacer(Modifier.height(16.dp))
            selectedImage?.let { uri ->
                AsyncImage(
                    model = uri,
                    contentDescription = stringResource(R.string.scanner_selected_image_description),
                    modifier = Modifier.size(180.dp),
                )
                Spacer(Modifier.height(12.dp))
            }
            if (cameraEnabled && uiState !is UiState.Loading) {
                CameraCapturePreview(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    onCapture = analyzeImage,
                    onError = viewModel::showError,
                    cameraStartFailedMessage = cameraStartFailedMessage,
                    cameraCaptureFailedMessage = cameraCaptureFailedMessage,
                )
            }
            when (val state = uiState) {
                UiState.Loading -> {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(
                            if (analysisStep == AnalysisStep.READING_TEXT) {
                                R.string.scanner_step_reading_text
                            } else {
                                R.string.scanner_step_interpreting
                            },
                        ),
                    )
                }
                is UiState.Error -> {
                    Text(state.message, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = viewModel::retry) { Text(stringResource(R.string.action_retry)) }
                    TextButton(onClick = onManualEntry) {
                        Text(stringResource(R.string.scanner_fill_manually))
                    }
                }
                else -> {
                    Button(
                        onClick = {
                            galleryPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                    ) {
                        Text(stringResource(R.string.scanner_select_image))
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
                        Text(
                            stringResource(
                                if (cameraEnabled) R.string.scanner_camera_active else R.string.scanner_open_camera,
                            ),
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = onBack) { Text(stringResource(R.string.action_back)) }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(24.dp),
        )
    }
}

private fun ExtractionMode.labelResource(): Int =
    when (this) {
        ExtractionMode.IMAGE_AND_TEXT -> R.string.scanner_mode_image_and_text
        ExtractionMode.IMAGE_ONLY -> R.string.scanner_mode_image_only
        ExtractionMode.TEXT_ONLY -> R.string.scanner_mode_text_only
    }

@Composable
private fun CameraCapturePreview(
    modifier: Modifier,
    onCapture: (Uri) -> Unit,
    onError: (String) -> Unit,
    cameraStartFailedMessage: String,
    cameraCaptureFailedMessage: String,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }
    val imageCapture =
        remember {
            ImageCapture
                .Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()
        }
    val cameraProviderFuture = remember { ProcessCameraProvider.getInstance(context) }

    DisposableEffect(cameraProviderFuture, lifecycleOwner) {
        val listener =
            Runnable {
                runCatching {
                    val cameraProvider = cameraProviderFuture.get()
                    val preview =
                        Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageCapture,
                    )
                }.onFailure { onError(it.message ?: cameraStartFailedMessage) }
            }
        cameraProviderFuture.addListener(listener, ContextCompat.getMainExecutor(context))
        onDispose {
            if (cameraProviderFuture.isDone) {
                runCatching { cameraProviderFuture.get().unbindAll() }
            }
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
                    ContextCompat.getMainExecutor(context),
                    object : ImageCapture.OnImageSavedCallback {
                        override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                            onCapture(Uri.fromFile(outputFile))
                        }

                        override fun onError(exception: ImageCaptureException) {
                            onError(exception.message ?: cameraCaptureFailedMessage)
                        }
                    },
                )
            },
        ) {
            Text(stringResource(R.string.scanner_take_photo))
        }
    }
}

internal fun decodeSampledBitmap(
    context: Context,
    uri: Uri,
): Bitmap {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val source =
            if (uri.scheme == "file") {
                val path = uri.path ?: throw FileNotFoundException(uri.toString())
                ImageDecoder.createSource(File(path))
            } else {
                ImageDecoder.createSource(context.contentResolver, uri)
            }
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            var sampleSize = 1
            while (info.size.width / sampleSize > MAX_IMAGE_DIMENSION ||
                info.size.height / sampleSize > MAX_IMAGE_DIMENSION
            ) {
                sampleSize *= 2
            }
            decoder.setTargetSampleSize(sampleSize)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }

    return decodeSampledBitmapWithBitmapFactory(context, uri)
}

internal fun decodeSampledBitmapWithBitmapFactory(
    context: Context,
    uri: Uri,
): Bitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    // Com inJustDecodeBounds o decodeStream devolve nulo, então o retorno do use não diz se o
    // arquivo abriu: a abertura é conferida antes dele.
    val boundsStream =
        context.contentResolver.openInputStream(uri)
            ?: throw FileNotFoundException(uri.toString())
    boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        throw IOException("O arquivo não contém uma imagem válida.")
    }

    var sampleSize = 1
    while (bounds.outWidth / sampleSize > MAX_IMAGE_DIMENSION ||
        bounds.outHeight / sampleSize > MAX_IMAGE_DIMENSION
    ) {
        sampleSize *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val stream =
        context.contentResolver.openInputStream(uri)
            ?: throw FileNotFoundException(uri.toString())
    val bitmap = stream.use { BitmapFactory.decodeStream(it, null, options) }
    return bitmap ?: throw IOException("O formato da imagem não é compatível.")
}
