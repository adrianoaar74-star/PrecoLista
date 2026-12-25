package com.precolista.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AddShoppingCart
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Scale
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.precolista.app.model.CurrencyFormatter
import com.precolista.app.ocr.ParsedPriceTag
import com.precolista.app.ocr.PriceTagParser
import com.precolista.app.ocr.RecognizedLine
import kotlinx.coroutines.delay
import java.util.concurrent.Executors

@Composable
fun ScannerScreen(
    cartCount: Int,
    voiceEnabled: Boolean,
    onToggleVoice: () -> Unit,
    onBack: () -> Unit,
    onAddScanned: (ParsedPriceTag, Long) -> Unit,
    onEditScanned: (ParsedPriceTag, Long) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequested by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        permissionRequested = true
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val textRecognizer = remember {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose {
            textRecognizer.close()
            cameraExecutor.shutdown()
        }
    }

    var camera by remember { mutableStateOf<Camera?>(null) }
    var flashEnabled by remember { mutableStateOf(false) }
    var isFrozen by remember { mutableStateOf(false) }
    var detectedTag by remember { mutableStateOf<ParsedPriceTag?>(null) }
    var selectedPriceCents by remember { mutableStateOf<Long?>(null) }
    var lastAddedBanner by remember { mutableStateOf<String?>(null) }
    var lastProcessTimestamp by remember { mutableLongStateOf(0L) }
    var galleryError by remember { mutableStateOf<String?>(null) }
    var isAnalyzingGallery by remember { mutableStateOf(false) }

    LaunchedEffect(lastAddedBanner) {
        if (lastAddedBanner != null) {
            delay(2200)
            lastAddedBanner = null
        }
    }

    LaunchedEffect(galleryError) {
        if (galleryError != null) {
            delay(2800)
            galleryError = null
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isAnalyzingGallery = true
        galleryError = null
        runCatching {
            val image = InputImage.fromFilePath(context, uri)
            textRecognizer.process(image)
                .addOnSuccessListener { visionText ->
                    val parsed = parseVisionText(
                        visionText = visionText,
                        imageWidth = image.width,
                        imageHeight = image.height,
                        restrictToCenter = false
                    )
                    if (parsed != null) {
                        detectedTag = parsed
                        selectedPriceCents = parsed.primaryPriceCents
                        isFrozen = true
                    } else {
                        galleryError = "Não foi possível identificar um preço nessa imagem."
                    }
                    isAnalyzingGallery = false
                }
                .addOnFailureListener {
                    galleryError = "Erro ao ler a imagem selecionada."
                    isAnalyzingGallery = false
                }
        }.onFailure {
            galleryError = "Não foi possível abrir a imagem."
            isAnalyzingGallery = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (hasCameraPermission) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val previewView = PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                    cameraProviderFuture.addListener({
                        val cameraProvider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.setSurfaceProvider(previewView.surfaceProvider)
                        }
                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            .also { imageAnalysis ->
                                imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                                    val now = System.currentTimeMillis()
                                    if (isFrozen || now - lastProcessTimestamp < 320L) {
                                        imageProxy.close()
                                        return@setAnalyzer
                                    }
                                    lastProcessTimestamp = now
                                    analyzeCameraFrame(
                                        imageProxy = imageProxy,
                                        recognizer = textRecognizer,
                                        onResult = { parsed ->
                                            if (!isFrozen && parsed != null) {
                                                detectedTag = parsed
                                                selectedPriceCents = parsed.primaryPriceCents
                                            }
                                        }
                                    )
                                }
                            }

                        runCatching {
                            cameraProvider.unbindAll()
                            camera = cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                analysis
                            )
                        }
                    }, ContextCompat.getMainExecutor(ctx))
                    previewView
                }
            )

            // Viewfinder scrim & M3 rounded scan window
            ScanOverlayMask(
                detected = detectedTag != null,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            PermissionDeniedContent(
                permanentlyDenied = permissionRequested,
                onRequestAgain = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                onOpenSettings = {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null)
                    )
                    context.startActivity(intent)
                },
                onPickFromGallery = { galleryLauncher.launch("image/*") },
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(32.dp)
            )
        }

        // Top controls bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.45f)
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Voltar",
                        tint = Color.White
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.45f)
            ) {
                Text(
                    text = if (cartCount == 1) "1 item na lista" else "$cartCount itens na lista",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.45f)
                ) {
                    IconButton(onClick = onToggleVoice) {
                        Icon(
                            imageVector = if (voiceEnabled) {
                                Icons.AutoMirrored.Outlined.VolumeUp
                            } else {
                                Icons.AutoMirrored.Outlined.VolumeOff
                            },
                            contentDescription = "Alternar voz",
                            tint = Color.White
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.45f)
                ) {
                    IconButton(onClick = { galleryLauncher.launch("image/*") }) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoLibrary,
                            contentDescription = "Escanear foto da galeria",
                            tint = Color.White
                        )
                    }
                }
                if (hasCameraPermission) {
                    Surface(
                        shape = CircleShape,
                        color = if (flashEnabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            Color.Black.copy(alpha = 0.45f)
                        }
                    ) {
                        IconButton(
                            onClick = {
                                val next = !flashEnabled
                                flashEnabled = next
                                camera?.cameraControl?.enableTorch(next)
                            }
                        ) {
                            Icon(
                                imageVector = if (flashEnabled) Icons.Outlined.FlashOn else Icons.Outlined.FlashOff,
                                contentDescription = "Lanterna",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }

        // Confirmation / Error toast pill
        AnimatedVisibility(
            visible = lastAddedBanner != null || galleryError != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 68.dp, start = 24.dp, end = 24.dp)
        ) {
            val isError = galleryError != null
            Surface(
                shape = RoundedCornerShape(50),
                color = if (isError) MaterialTheme.colorScheme.errorContainer
                else MaterialTheme.colorScheme.primaryContainer,
                tonalElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!isError) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = galleryError ?: lastAddedBanner.orEmpty(),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isError) MaterialTheme.colorScheme.onErrorContainer
                        else MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Bottom Material 3 Sheet showing detected price + ALL extracted tag info
        ScannerResultSheet(
            detectedTag = detectedTag,
            selectedPriceCents = selectedPriceCents,
            isFrozen = isFrozen,
            isAnalyzingGallery = isAnalyzingGallery,
            onSelectPrice = { selectedPriceCents = it },
            onToggleFreeze = {
                if (isFrozen) {
                    isFrozen = false
                    detectedTag = null
                    selectedPriceCents = null
                } else {
                    isFrozen = true
                }
            },
            onEdit = {
                val tag = detectedTag ?: return@ScannerResultSheet
                val price = selectedPriceCents ?: tag.primaryPriceCents
                onEditScanned(tag, price)
            },
            onAdd = {
                val tag = detectedTag ?: return@ScannerResultSheet
                val price = selectedPriceCents ?: tag.primaryPriceCents
                onAddScanned(tag, price)
                val label = tag.suggestedName.ifBlank { "Item" }
                lastAddedBanner = "$label (${CurrencyFormatter.formatCents(price)}) adicionado!"
                isFrozen = false
                detectedTag = null
                selectedPriceCents = null
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScannerResultSheet(
    detectedTag: ParsedPriceTag?,
    selectedPriceCents: Long?,
    isFrozen: Boolean,
    isAnalyzingGallery: Boolean,
    onSelectPrice: (Long) -> Unit,
    onToggleFreeze: () -> Unit,
    onEdit: () -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 3.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            // M3 bottom sheet drag handle
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )

            Spacer(modifier = Modifier.height(14.dp))

            when {
                isAnalyzingGallery -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Lendo etiqueta da foto…",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                detectedTag == null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Aponte para a etiqueta de preço",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "O app lê automaticamente nome, peso, preço por kg/L, ofertas e código.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                else -> {
                    val activePrice = selectedPriceCents ?: detectedTag.primaryPriceCents

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isFrozen) "Leitura travada" else "Etiqueta identificada",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = CurrencyFormatter.formatCents(activePrice),
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        TextButton(onClick = onToggleFreeze) {
                            Icon(
                                imageVector = if (isFrozen) Icons.Outlined.Refresh else Icons.Outlined.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isFrozen) "Nova leitura" else "Travar")
                        }
                    }

                    Text(
                        text = detectedTag.suggestedName.ifBlank { "Produto sem nome detectado" },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                        color = if (detectedTag.suggestedName.isNotBlank()) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    // Show ALL extracted metadata right inside the scanner preview sheet
                    val hasExtras = detectedTag.weightOrUnit.isNotBlank() ||
                        detectedTag.pricePerUnitLabel.isNotBlank() ||
                        detectedTag.tagDetails.isNotBlank() ||
                        detectedTag.barcodeOrCode.isNotBlank()

                    if (hasExtras) {
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (detectedTag.weightOrUnit.isNotBlank()) {
                                DetectedInfoChip(
                                    icon = Icons.Outlined.Scale,
                                    text = detectedTag.weightOrUnit
                                )
                            }
                            if (detectedTag.pricePerUnitLabel.isNotBlank()) {
                                DetectedInfoChip(
                                    text = detectedTag.pricePerUnitLabel,
                                    highlighted = true
                                )
                            }
                            if (detectedTag.tagDetails.isNotBlank()) {
                                DetectedInfoChip(
                                    icon = Icons.Outlined.LocalOffer,
                                    text = detectedTag.tagDetails
                                )
                            }
                            if (detectedTag.barcodeOrCode.isNotBlank()) {
                                DetectedInfoChip(
                                    icon = Icons.Outlined.QrCode2,
                                    text = "Cód. ${detectedTag.barcodeOrCode}"
                                )
                            }
                        }
                    }

                    // Candidate prices when more than one price appears on the tag (e.g. Atacado vs Varejo)
                    if (detectedTag.candidatePricesCents.size > 1) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Outros preços na etiqueta:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            detectedTag.candidatePricesCents.forEach { price ->
                                FilterChip(
                                    selected = price == activePrice,
                                    onClick = { onSelectPrice(price) },
                                    label = { Text(CurrencyFormatter.formatCents(price)) }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onEdit,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Editar")
                        }
                        Button(
                            onClick = onAdd,
                            modifier = Modifier
                                .weight(1.4f)
                                .height(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AddShoppingCart,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Adicionar")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetectedInfoChip(
    text: String,
    icon: ImageVector? = null,
    highlighted: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (highlighted) {
            MaterialTheme.colorScheme.tertiaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = if (highlighted) {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = if (highlighted) {
                    MaterialTheme.colorScheme.onTertiaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ScanOverlayMask(
    detected: Boolean,
    modifier: Modifier = Modifier
) {
    val frameColor = if (detected) Color(0xFF79D8BE) else Color.White.copy(alpha = 0.85f)

    Canvas(
        modifier = modifier.graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
        }
    ) {
        drawRect(color = Color.Black.copy(alpha = 0.45f))

        val boxWidth = size.width * 0.86f
        val boxHeight = size.height * 0.30f
        val left = (size.width - boxWidth) / 2f
        val top = size.height * 0.25f
        val rect = Rect(left, top, left + boxWidth, top + boxHeight)

        drawRoundRect(
            color = Color.Transparent,
            topLeft = Offset(rect.left, rect.top),
            size = Size(rect.width, rect.height),
            cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
            blendMode = BlendMode.Clear
        )

        drawRoundRect(
            color = frameColor,
            topLeft = Offset(rect.left, rect.top),
            size = Size(rect.width, rect.height),
            cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
            style = Stroke(width = 3.dp.toPx())
        )
    }
}

@Composable
private fun PermissionDeniedContent(
    permanentlyDenied: Boolean,
    onRequestAgain: () -> Unit,
    onOpenSettings: () -> Unit,
    onPickFromGallery: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Outlined.VideocamOff,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Permissão de câmera necessária",
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Para escanear etiquetas de preço no supermercado, permita o acesso à câmera ou escolha uma foto da galeria.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(onClick = if (permanentlyDenied) onOpenSettings else onRequestAgain) {
            Text(if (permanentlyDenied) "Abrir configurações" else "Permitir câmera")
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(onClick = onPickFromGallery) {
            Icon(
                imageVector = Icons.Outlined.PhotoLibrary,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Escolher foto da galeria")
        }
    }
}

@OptIn(ExperimentalGetImage::class)
private fun analyzeCameraFrame(
    imageProxy: ImageProxy,
    recognizer: com.google.mlkit.vision.text.TextRecognizer,
    onResult: (ParsedPriceTag?) -> Unit
) {
    val mediaImage = imageProxy.image
    if (mediaImage == null) {
        imageProxy.close()
        return
    }
    val rotation = imageProxy.imageInfo.rotationDegrees
    val inputImage = InputImage.fromMediaImage(mediaImage, rotation)

    val rotatedWidth = if (rotation == 90 || rotation == 270) mediaImage.height else mediaImage.width
    val rotatedHeight = if (rotation == 90 || rotation == 270) mediaImage.width else mediaImage.height

    recognizer.process(inputImage)
        .addOnSuccessListener { visionText ->
            val parsed = parseVisionText(
                visionText = visionText,
                imageWidth = rotatedWidth,
                imageHeight = rotatedHeight,
                restrictToCenter = true
            )
            onResult(parsed)
        }
        .addOnCompleteListener {
            imageProxy.close()
        }
}

private fun parseVisionText(
    visionText: Text,
    imageWidth: Int,
    imageHeight: Int,
    restrictToCenter: Boolean
): ParsedPriceTag? {
    val allLines = buildList {
        for (block in visionText.textBlocks) {
            for (line in block.lines) {
                val box = line.boundingBox
                add(
                    RecognizedLine(
                        text = line.text,
                        left = box?.left ?: 0,
                        top = box?.top ?: 0,
                        right = box?.right ?: imageWidth,
                        bottom = box?.bottom ?: 20
                    )
                )
            }
        }
    }

    if (allLines.isEmpty()) return null

    if (restrictToCenter && imageWidth > 0 && imageHeight > 0) {
        // Focus on the shelf tag inside the rounded viewfinder area first
        val minY = imageHeight * 0.14f
        val maxY = imageHeight * 0.72f
        val minX = imageWidth * 0.04f
        val maxX = imageWidth * 0.96f
        val centered = allLines.filter {
            it.centerY in minY..maxY && it.centerX in minX..maxX
        }
        if (centered.isNotEmpty()) {
            val centeredResult = PriceTagParser.parse(centered, imageWidth, imageHeight)
            if (centeredResult != null) return centeredResult
        }
    }

    return PriceTagParser.parse(allLines, imageWidth, imageHeight)
}
