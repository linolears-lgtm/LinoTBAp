package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.util.DoPhotoStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Compact card for attaching, replacing, viewing, or removing 1 primary documentation photo
 * for Tunda Antar (D/O) sales or partial Nota Antaran D/O deliveries.
 *
 * Uses:
 * - In-app CameraX dialog (with Front/Back camera switch + runtime CAMERA permission)
 * - Zero-permission Android Photo Picker (ActivityResultContracts.PickVisualMedia)
 * - Local compressed JPEG storage + silent Google Drive backup (zero Firestore photo blobs)
 */
@Composable
fun DocumentationPhotoPickerCard(
    title: String,
    subtitle: String,
    photoFileName: String,
    driveFileId: String = "",
    filePrefix: String = "do",
    readOnly: Boolean = false,
    onPhotoSelected: (fileName: String) -> Unit = {},
    onRemovePhoto: () -> Unit = {},
    onDownloadFromDrive: (suspend (fileName: String, driveFileId: String) -> Result<Boolean>)? = null,
    onUploadToDriveNow: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "do_photo"
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showCameraDialog by remember { mutableStateOf(false) }
    var showFullScreenViewer by remember { mutableStateOf(false) }
    var isProcessingPick by remember { mutableStateOf(false) }
    var thumbnailBitmap by remember(photoFileName) { mutableStateOf<Bitmap?>(null) }

    val hasPhotoRef = photoFileName.isNotBlank() || driveFileId.isNotBlank()

    // Load thumbnail from local storage (or download from Drive if missing locally)
    LaunchedEffect(photoFileName, driveFileId) {
        if (!hasPhotoRef) {
            thumbnailBitmap = null
            return@LaunchedEffect
        }
        val localBmp = withContext(Dispatchers.IO) {
            DoPhotoStorageManager.loadBitmap(context, photoFileName, maxEdge = 420)
        }
        if (localBmp != null) {
            thumbnailBitmap = localBmp
        } else if (driveFileId.isNotBlank() && onDownloadFromDrive != null) {
            val resolvedName = photoFileName.ifBlank { "${filePrefix}_${driveFileId.take(12)}.jpg" }
            val dl = onDownloadFromDrive(resolvedName, driveFileId)
            if (dl.isSuccess) {
                thumbnailBitmap = withContext(Dispatchers.IO) {
                    DoPhotoStorageManager.loadBitmap(context, resolvedName, maxEdge = 420)
                }
            }
        }
    }

    // Zero-permission Android Photo Picker (Google Play policy compliant)
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isProcessingPick = true
                val res = withContext(Dispatchers.IO) {
                    DoPhotoStorageManager.saveFromUri(context, uri, prefix = filePrefix)
                }
                isProcessingPick = false
                res.onSuccess { savedName ->
                    onPhotoSelected(savedName)
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        err.localizedMessage ?: "Gagal memproses foto dari galeri.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .testTag("${testTagPrefix}_card")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (hasPhotoRef) {
                    val isSyncedDrive = driveFileId.isNotBlank()
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (isSyncedDrive) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (isSyncedDrive) Icons.Default.CloudDone else Icons.Default.PhoneAndroid,
                                contentDescription = null,
                                tint = if (isSyncedDrive) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                },
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (isSyncedDrive) "Drive OK" else "Lokal",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isSyncedDrive) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                }
                            )
                        }
                    }
                }
            }

            if (isProcessingPick) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(
                        text = "Mengompresi foto dokumentasi...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (hasPhotoRef) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                            .clickable { showFullScreenViewer = true }
                            .testTag("${testTagPrefix}_thumbnail"),
                        contentAlignment = Alignment.Center
                    ) {
                        val bmp = thumbnailBitmap
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Pratinjau foto dokumentasi",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Visibility,
                                contentDescription = "Lihat foto",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = photoFileName.ifBlank { "Foto di Google Drive" },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { showFullScreenViewer = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("${testTagPrefix}_view_btn")
                            ) {
                                Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Lihat", fontSize = 11.sp)
                            }
                            if (!readOnly) {
                                TextButton(
                                    onClick = onRemovePhoto,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("${testTagPrefix}_remove_btn")
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Hapus Foto",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text("Hapus", fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                        if (driveFileId.isBlank() && onUploadToDriveNow != null) {
                            TextButton(
                                onClick = onUploadToDriveNow,
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("${testTagPrefix}_upload_drive_btn")
                            ) {
                                Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Upload ke Google Drive", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            if (!readOnly) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showCameraDialog = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("${testTagPrefix}_camera_btn")
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (hasPhotoRef) "Foto Ulang" else "Kamera", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("${testTagPrefix}_gallery_btn")
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Galeri", fontSize = 12.sp)
                    }
                }
            }
        }
    }

    if (showCameraDialog) {
        InAppCameraCaptureDialog(
            filePrefix = filePrefix,
            onPhotoCaptured = { savedName ->
                showCameraDialog = false
                onPhotoSelected(savedName)
            },
            onDismiss = { showCameraDialog = false }
        )
    }

    if (showFullScreenViewer && hasPhotoRef) {
        FullScreenPhotoViewerDialog(
            title = title,
            photoFileName = photoFileName,
            driveFileId = driveFileId,
            onDownloadFromDrive = onDownloadFromDrive,
            onDismiss = { showFullScreenViewer = false }
        )
    }
}

/**
 * In-app CameraX capture dialog with explicit Front/Back camera switch button
 * and runtime CAMERA permission handling.
 */
@Composable
fun InAppCameraCaptureDialog(
    filePrefix: String = "do",
    onPhotoCaptured: (fileName: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDeniedOnce by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) permissionDeniedOnce = true
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var useFrontCamera by remember { mutableStateOf(false) }
    var isCapturing by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    val previewView = remember { PreviewView(context) }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }
    var cameraProviderRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    LaunchedEffect(hasCameraPermission, useFrontCamera) {
        if (!hasCameraPermission) return@LaunchedEffect
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener(
            {
                runCatching {
                    val provider = providerFuture.get()
                    cameraProviderRef = provider
                    val desiredSelector = if (useFrontCamera) {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    } else {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    }
                    val actualSelector = when {
                        provider.hasCamera(desiredSelector) -> desiredSelector
                        provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                        provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                        else -> {
                            cameraError = "Kamera tidak tersedia pada perangkat ini."
                            return@runCatching
                        }
                    }
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    provider.unbindAll()
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        actualSelector,
                        preview,
                        imageCapture
                    )
                    cameraError = null
                }.onFailure { err ->
                    Log.e("DoCameraCapture", "Failed to bind CameraX", err)
                    cameraError = "Gagal membuka kamera: ${err.localizedMessage ?: "Coba pilih dari Galeri."}"
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { cameraProviderRef?.unbindAll() }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (hasCameraPermission && cameraError == null) {
                    AndroidView(
                        factory = { previewView },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = cameraError ?: if (permissionDeniedOnce) {
                                "Izin kamera ditolak. Berikan izin kamera di pengaturan atau pilih foto dari Galeri."
                            } else {
                                "Memerlukan izin kamera untuk mengambil foto dokumentasi."
                            },
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (!hasCameraPermission) {
                            Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                                Text("Izinkan Kamera")
                            }
                        }
                        OutlinedButton(onClick = onDismiss) {
                            Text("Tutup", color = Color.White)
                        }
                    }
                }

                // Top bar: Close & Camera Lens label
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
                        modifier = Modifier.testTag("do_camera_close_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup Kamera")
                    }
                    Text(
                        text = if (useFrontCamera) "Kamera Depan" else "Kamera Belakang",
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    FilledTonalIconButton(
                        onClick = { useFrontCamera = !useFrontCamera },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("do_camera_switch_lens_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Cameraswitch,
                            contentDescription = "Ganti Kamera Depan/Belakang"
                        )
                    }
                }

                // Bottom bar: Shutter + Switch lens
                if (hasCameraPermission && cameraError == null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 24.dp, vertical = 22.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text("Batal", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }

                        Box(
                            modifier = Modifier
                                .size(74.dp)
                                .clip(CircleShape)
                                .border(4.dp, Color.White, CircleShape)
                                .background(if (isCapturing) Color.Gray else Color.White.copy(alpha = 0.9f))
                                .clickable(enabled = !isCapturing) {
                                    isCapturing = true
                                    val tempFile = File(context.cacheDir, "tmp_do_${System.currentTimeMillis()}.jpg")
                                    val outputOptions = ImageCapture.OutputFileOptions.Builder(tempFile).build()
                                    imageCapture.takePicture(
                                        outputOptions,
                                        ContextCompat.getMainExecutor(context),
                                        object : ImageCapture.OnImageSavedCallback {
                                            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                                scope.launch {
                                                    val saveRes = withContext(Dispatchers.IO) {
                                                        val res = DoPhotoStorageManager.saveFromTempFile(
                                                            context = context,
                                                            tempFile = tempFile,
                                                            prefix = filePrefix
                                                        )
                                                        runCatching { tempFile.delete() }
                                                        res
                                                    }
                                                    isCapturing = false
                                                    saveRes.onSuccess { savedName ->
                                                        onPhotoCaptured(savedName)
                                                    }.onFailure { err ->
                                                        Toast.makeText(
                                                            context,
                                                            err.localizedMessage ?: "Gagal menyimpan foto.",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                }
                                            }

                                            override fun onError(exception: ImageCaptureException) {
                                                isCapturing = false
                                                runCatching { tempFile.delete() }
                                                Toast.makeText(
                                                    context,
                                                    "Gagal memotret: ${exception.localizedMessage ?: "Coba lagi."}",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    )
                                }
                                .testTag("do_camera_shutter_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isCapturing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    strokeWidth = 3.dp,
                                    color = Color.Black
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.CameraAlt,
                                    contentDescription = "Ambil Foto",
                                    tint = Color.Black,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = { useFrontCamera = !useFrontCamera },
                            colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Cameraswitch,
                                contentDescription = "Tukar Kamera",
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full-screen zoomable viewer for documentation photos.
 * Reads local compressed file first; if missing locally and driveFileId is present,
 * fetches from user's Google Drive and caches locally automatically.
 */
@Composable
fun FullScreenPhotoViewerDialog(
    title: String,
    photoFileName: String,
    driveFileId: String = "",
    onDownloadFromDrive: (suspend (fileName: String, driveFileId: String) -> Result<Boolean>)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var bitmap by remember(photoFileName, driveFileId) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(photoFileName, driveFileId) { mutableStateOf(true) }
    var errorMsg by remember(photoFileName, driveFileId) { mutableStateOf<String?>(null) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(photoFileName, driveFileId) {
        isLoading = true
        errorMsg = null
        val localBmp = withContext(Dispatchers.IO) {
            DoPhotoStorageManager.loadBitmap(context, photoFileName, maxEdge = 1600)
        }
        if (localBmp != null) {
            bitmap = localBmp
            isLoading = false
        } else if (driveFileId.isNotBlank() && onDownloadFromDrive != null) {
            val resolvedName = photoFileName.ifBlank { "do_${driveFileId.take(12)}.jpg" }
            val dl = onDownloadFromDrive(resolvedName, driveFileId)
            if (dl.isSuccess) {
                val downloaded = withContext(Dispatchers.IO) {
                    DoPhotoStorageManager.loadBitmap(context, resolvedName, maxEdge = 1600)
                }
                if (downloaded != null) {
                    bitmap = downloaded
                } else {
                    errorMsg = "Foto selesai diunduh dari Drive namun tidak dapat dibuka."
                }
            } else {
                errorMsg = dl.exceptionOrNull()?.localizedMessage
                    ?: "Foto belum ada di HP ini. Hubungkan Google Drive di menu Backup untuk mengunduh foto."
            }
            isLoading = false
        } else {
            errorMsg = "Foto tidak ditemukan di penyimpanan perangkat ini."
            isLoading = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                val bmp = bitmap
                when {
                    isLoading -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(color = Color.White)
                            Text("Memuat foto dokumentasi...", color = Color.White, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    bmp != null -> {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectTransformGestures { _, pan, zoom, _ ->
                                        val nextScale = (zoomScale * zoom).coerceIn(1f, 4f)
                                        zoomScale = nextScale
                                        if (nextScale > 1f) {
                                            offsetX += pan.x
                                            offsetY += pan.y
                                        } else {
                                            offsetX = 0f
                                            offsetY = 0f
                                        }
                                    }
                                }
                                .graphicsLayer(
                                    scaleX = zoomScale,
                                    scaleY = zoomScale,
                                    translationX = offsetX,
                                    translationY = offsetY
                                )
                        )
                    }
                    else -> {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = errorMsg ?: "Foto tidak tersedia.",
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            OutlinedButton(onClick = onDismiss) {
                                Text("Tutup", color = Color.White)
                            }
                        }
                    }
                }

                // Header bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(Color.Black.copy(alpha = 0.6f))
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (driveFileId.isNotBlank()) "Terbackup di Google Drive • Cubit untuk zoom" else "Tersimpan lokal • Cubit untuk zoom",
                            color = Color.White.copy(alpha = 0.78f),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
                        modifier = Modifier.testTag("do_photo_viewer_close_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup Foto")
                    }
                }
            }
        }
    }
}
