package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.RectF
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import android.media.ExifInterface
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

private enum class CropDragMode {
    NONE, MOVE, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, LEFT, TOP, RIGHT, BOTTOM
}

data class CropPixelRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    fun width(): Int = right - left
    fun height(): Int = bottom - top
}

/**
 * Pure normalized crop rectangle math tested by unit tests as well as UI.
 */
object PhotoCropMath {
    const val MIN_CROP_FRACTION = 0.14f

    fun adjustNormalizedCrop(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        dxFrac: Float,
        dyFrac: Float,
        modeIndex: Int
    ): FloatArray {
        var l = left
        var t = top
        var r = right
        var b = bottom
        when (modeIndex) {
            1 -> { // MOVE
                val w = r - l
                val h = b - t
                l = (l + dxFrac).coerceIn(0f, 1f - w)
                t = (t + dyFrac).coerceIn(0f, 1f - h)
                r = l + w
                b = t + h
            }
            2 -> { // TOP_LEFT
                l = (l + dxFrac).coerceIn(0f, r - MIN_CROP_FRACTION)
                t = (t + dyFrac).coerceIn(0f, b - MIN_CROP_FRACTION)
            }
            3 -> { // TOP_RIGHT
                r = (r + dxFrac).coerceIn(l + MIN_CROP_FRACTION, 1f)
                t = (t + dyFrac).coerceIn(0f, b - MIN_CROP_FRACTION)
            }
            4 -> { // BOTTOM_LEFT
                l = (l + dxFrac).coerceIn(0f, r - MIN_CROP_FRACTION)
                b = (b + dyFrac).coerceIn(t + MIN_CROP_FRACTION, 1f)
            }
            5 -> { // BOTTOM_RIGHT
                r = (r + dxFrac).coerceIn(l + MIN_CROP_FRACTION, 1f)
                b = (b + dyFrac).coerceIn(t + MIN_CROP_FRACTION, 1f)
            }
            6 -> l = (l + dxFrac).coerceIn(0f, r - MIN_CROP_FRACTION) // LEFT
            7 -> t = (t + dyFrac).coerceIn(0f, b - MIN_CROP_FRACTION) // TOP
            8 -> r = (r + dxFrac).coerceIn(l + MIN_CROP_FRACTION, 1f) // RIGHT
            9 -> b = (b + dyFrac).coerceIn(t + MIN_CROP_FRACTION, 1f) // BOTTOM
        }
        return floatArrayOf(l, t, r, b)
    }

    fun computeVisibleCropRect(
        imageWidth: Int,
        imageHeight: Int,
        normLeft: Float,
        normTop: Float,
        normRight: Float,
        normBottom: Float,
        zoomScale: Float
    ): CropPixelRect {
        val safeZoom = zoomScale.coerceIn(0.75f, 2.5f)
        val cx = (normLeft + normRight) * 0.5f
        val cy = (normTop + normBottom) * 0.5f
        val halfW = ((normRight - normLeft) * 0.5f) / safeZoom
        val halfH = ((normBottom - normTop) * 0.5f) / safeZoom

        val zl = (cx - halfW).coerceIn(0f, 1f)
        val zt = (cy - halfH).coerceIn(0f, 1f)
        val zr = (cx + halfW).coerceIn(zl + 0.05f, 1f)
        val zb = (cy + halfH).coerceIn(zt + 0.05f, 1f)

        val pxLeft = (zl * imageWidth).roundToInt().coerceIn(0, (imageWidth - 2).coerceAtLeast(0))
        val pxTop = (zt * imageHeight).roundToInt().coerceIn(0, (imageHeight - 2).coerceAtLeast(0))
        val pxRight = (zr * imageWidth).roundToInt().coerceIn(pxLeft + 1, imageWidth)
        val pxBottom = (zb * imageHeight).roundToInt().coerceIn(pxTop + 1, imageHeight)
        return CropPixelRect(pxLeft, pxTop, pxRight, pxBottom)
    }
}

@Composable
fun PhotoProblemEditor(
    sourceUri: Uri,
    displayName: String,
    onCancel: () -> Unit,
    onCropConfirmed: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    BackHandler(enabled = true) { onCancel() }

    var previewBitmap by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
    var loadError by remember(sourceUri) { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    var rotationSteps by remember(sourceUri) { mutableIntStateOf(0) } // multiples of 90 deg
    var zoomScale by remember(sourceUri) { mutableFloatStateOf(1f) }
    var showScaleControls by remember { mutableStateOf(true) }

    // Normalized crop bounds inside the displayed image box [0f..1f]
    var cropLeft by remember(sourceUri) { mutableFloatStateOf(0.08f) }
    var cropTop by remember(sourceUri) { mutableFloatStateOf(0.24f) }
    var cropRight by remember(sourceUri) { mutableFloatStateOf(0.92f) }
    var cropBottom by remember(sourceUri) { mutableFloatStateOf(0.76f) }

    LaunchedEffect(sourceUri, rotationSteps) {
        loadError = null
        val loaded = withContext(Dispatchers.IO) {
            decodeOrientedBitmap(context, sourceUri, rotationSteps * 90f, maxDim = 1600)
        }
        if (loaded == null) {
            loadError = "Unable to open $displayName."
        }
        previewBitmap = loaded
    }

    val accentOrange = Color(0xFFFF6D1F)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Top Header Bar ("X", "Edit Photo", "✓")
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onCancel,
                        enabled = !isSaving,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("crop_cancel_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Cancel photo edit"
                        )
                    }
                    Text(
                        text = "Edit Photo",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                }

                IconButton(
                    onClick = {
                        if (isSaving || previewBitmap == null) return@IconButton
                        isSaving = true
                        scope.launch {
                            val croppedUri = saveCroppedBitmap(
                                context = context,
                                sourceUri = sourceUri,
                                extraRotationDeg = rotationSteps * 90f,
                                cropLeft = cropLeft,
                                cropTop = cropTop,
                                cropRight = cropRight,
                                cropBottom = cropBottom,
                                zoomScale = zoomScale
                            )
                            isSaving = false
                            if (croppedUri != null) {
                                onCropConfirmed(croppedUri)
                            } else {
                                loadError = "Could not crop image. Please retry."
                            }
                        }
                    },
                    enabled = !isSaving && previewBitmap != null,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("crop_confirm_button")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Confirm crop"
                        )
                    }
                }
            }
        }

        // Crop Canvas Area
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            val bmp = previewBitmap
            if (loadError != null) {
                Text(
                    text = loadError!!,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(24.dp)
                )
            } else if (bmp == null) {
                CircularProgressIndicator(color = Color.White)
            } else {
                val containerW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val containerH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                val fitScale = min(containerW / bmp.width.toFloat(), containerH / bmp.height.toFloat())
                val drawnW = bmp.width * fitScale
                val drawnH = bmp.height * fitScale
                val offsetX = (containerW - drawnW) * 0.5f
                val offsetY = (containerH - drawnH) * 0.5f

                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Problem photo to crop",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = zoomScale,
                                scaleY = zoomScale
                            )
                    )

                    var activeDragMode by remember { mutableStateOf(CropDragMode.NONE) }

                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(drawnW, drawnH, offsetX, offsetY) {
                                detectDragGestures(
                                    onDragStart = { pos ->
                                        val rect = RectF(
                                            offsetX + cropLeft * drawnW,
                                            offsetY + cropTop * drawnH,
                                            offsetX + cropRight * drawnW,
                                            offsetY + cropBottom * drawnH
                                        )
                                        val tol = 46f
                                        activeDragMode = detectCropDragMode(pos, rect, tol)
                                    },
                                    onDragEnd = { activeDragMode = CropDragMode.NONE },
                                    onDragCancel = { activeDragMode = CropDragMode.NONE },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        if (activeDragMode != CropDragMode.NONE) {
                                            val dxFrac = dragAmount.x / drawnW.coerceAtLeast(1f)
                                            val dyFrac = dragAmount.y / drawnH.coerceAtLeast(1f)
                                            val updated = PhotoCropMath.adjustNormalizedCrop(
                                                left = cropLeft,
                                                top = cropTop,
                                                right = cropRight,
                                                bottom = cropBottom,
                                                dxFrac = dxFrac,
                                                dyFrac = dyFrac,
                                                modeIndex = activeDragMode.ordinal
                                            )
                                            cropLeft = updated[0]
                                            cropTop = updated[1]
                                            cropRight = updated[2]
                                            cropBottom = updated[3]
                                        }
                                    }
                                )
                            }
                    ) {
                        val cLeft = offsetX + cropLeft * drawnW
                        val cTop = offsetY + cropTop * drawnH
                        val cRight = offsetX + cropRight * drawnW
                        val cBottom = offsetY + cropBottom * drawnH
                        val cWidth = (cRight - cLeft).coerceAtLeast(1f)
                        val cHeight = (cBottom - cTop).coerceAtLeast(1f)

                        val cropHole = Path().apply {
                            addRect(androidx.compose.ui.geometry.Rect(cLeft, cTop, cRight, cBottom))
                        }
                        clipPath(cropHole, clipOp = ClipOp.Difference) {
                            drawRect(color = Color.Black.copy(alpha = 0.64f))
                        }

                        // Outer crisp border
                        drawRect(
                            color = Color.White,
                            topLeft = Offset(cLeft, cTop),
                            size = Size(cWidth, cHeight),
                            style = Stroke(width = 3f)
                        )

                        // Rule of thirds hairlines
                        val gridColor = Color.White.copy(alpha = 0.55f)
                        for (i in 1..2) {
                            val gx = cLeft + (cWidth * i / 3f)
                            drawLine(gridColor, Offset(gx, cTop), Offset(gx, cBottom), strokeWidth = 1.5f)
                            val gy = cTop + (cHeight * i / 3f)
                            drawLine(gridColor, Offset(cLeft, gy), Offset(cRight, gy), strokeWidth = 1.5f)
                        }

                        // Thick white corner handles
                        val handleLen = min(36f, min(cWidth, cHeight) * 0.35f)
                        val handleStroke = 7f
                        // Top-Left
                        drawLine(Color.White, Offset(cLeft, cTop), Offset(cLeft + handleLen, cTop), handleStroke)
                        drawLine(Color.White, Offset(cLeft, cTop), Offset(cLeft, cTop + handleLen), handleStroke)
                        // Top-Right
                        drawLine(Color.White, Offset(cRight - handleLen, cTop), Offset(cRight, cTop), handleStroke)
                        drawLine(Color.White, Offset(cRight, cTop), Offset(cRight, cTop + handleLen), handleStroke)
                        // Bottom-Left
                        drawLine(Color.White, Offset(cLeft, cBottom), Offset(cLeft + handleLen, cBottom), handleStroke)
                        drawLine(Color.White, Offset(cLeft, cBottom - handleLen), Offset(cLeft, cBottom), handleStroke)
                        // Bottom-Right
                        drawLine(Color.White, Offset(cRight - handleLen, cBottom), Offset(cRight, cBottom), handleStroke)
                        drawLine(Color.White, Offset(cRight, cBottom - handleLen), Offset(cRight, cBottom), handleStroke)
                    }
                }
            }
        }

        // Scale Slider Card
        if (showScaleControls) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val pct = (zoomScale * 100f).roundToInt()
                    Text(
                        text = "$pct%",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = accentOrange
                    )
                    Slider(
                        value = zoomScale,
                        onValueChange = { zoomScale = it },
                        valueRange = 0.85f..2.2f,
                        colors = SliderDefaults.colors(
                            thumbColor = accentOrange,
                            activeTrackColor = accentOrange
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("crop_scale_slider")
                    )
                }
            }
        }

        // Bottom Dark Tool Row (Rotate + Scale)
        Surface(
            color = Color(0xFF1A222E),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        rotationSteps = (rotationSteps + 1) % 4
                    },
                    modifier = Modifier
                        .defaultMinSize(minWidth = 56.dp, minHeight = 52.dp)
                        .testTag("crop_rotate_button")
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.RotateRight,
                            contentDescription = "Rotate 90 degrees",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Rotate",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }

                IconButton(
                    onClick = { showScaleControls = !showScaleControls },
                    modifier = Modifier
                        .defaultMinSize(minWidth = 56.dp, minHeight = 52.dp)
                        .testTag("crop_scale_toggle")
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.CropFree,
                            contentDescription = "Toggle scale slider",
                            tint = if (showScaleControls) accentOrange else Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Scale",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (showScaleControls) accentOrange else Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }
    }
}

private fun detectCropDragMode(pos: Offset, rect: RectF, tol: Float): CropDragMode {
    val nearLeft = abs(pos.x - rect.left) <= tol
    val nearRight = abs(pos.x - rect.right) <= tol
    val nearTop = abs(pos.y - rect.top) <= tol
    val nearBottom = abs(pos.y - rect.bottom) <= tol
    val withinX = pos.x in (rect.left - tol)..(rect.right + tol)
    val withinY = pos.y in (rect.top - tol)..(rect.bottom + tol)

    return when {
        nearLeft && nearTop -> CropDragMode.TOP_LEFT
        nearRight && nearTop -> CropDragMode.TOP_RIGHT
        nearLeft && nearBottom -> CropDragMode.BOTTOM_LEFT
        nearRight && nearBottom -> CropDragMode.BOTTOM_RIGHT
        nearLeft && withinY -> CropDragMode.LEFT
        nearRight && withinY -> CropDragMode.RIGHT
        nearTop && withinX -> CropDragMode.TOP
        nearBottom && withinX -> CropDragMode.BOTTOM
        rect.contains(pos.x, pos.y) -> CropDragMode.MOVE
        else -> CropDragMode.NONE
    }
}

private fun decodeOrientedBitmap(
    context: Context,
    uri: Uri,
    extraRotationDeg: Float,
    maxDim: Int
): Bitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        val rawMax = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
        var sample = 1
        while (rawMax / sample > maxDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val base = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null

        val exifDeg = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                when (ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (_: Exception) {
            0f
        }

        val totalDeg = (exifDeg + extraRotationDeg) % 360f
        if (totalDeg == 0f) {
            base
        } else {
            val matrix = Matrix().apply { postRotate(totalDeg) }
            Bitmap.createBitmap(base, 0, 0, base.width, base.height, matrix, true).also {
                if (it !== base) base.recycle()
            }
        }
    } catch (_: Exception) {
        null
    }
}

private suspend fun saveCroppedBitmap(
    context: Context,
    sourceUri: Uri,
    extraRotationDeg: Float,
    cropLeft: Float,
    cropTop: Float,
    cropRight: Float,
    cropBottom: Float,
    zoomScale: Float
): Uri? = withContext(Dispatchers.IO) {
    try {
        val oriented = decodeOrientedBitmap(context, sourceUri, extraRotationDeg, maxDim = 2200)
            ?: return@withContext null
        val cropRect = PhotoCropMath.computeVisibleCropRect(
            imageWidth = oriented.width,
            imageHeight = oriented.height,
            normLeft = cropLeft,
            normTop = cropTop,
            normRight = cropRight,
            normBottom = cropBottom,
            zoomScale = zoomScale
        )
        val safeW = cropRect.width().coerceIn(2, oriented.width - cropRect.left)
        val safeH = cropRect.height().coerceIn(2, oriented.height - cropRect.top)
        val cropped = Bitmap.createBitmap(oriented, cropRect.left, cropRect.top, safeW, safeH)
        if (cropped !== oriented) oriented.recycle()

        val dir = File(context.cacheDir, "captured_problems").apply { mkdirs() }
        val outFile = File(dir, "cropped_${System.currentTimeMillis()}.jpg")
        FileOutputStream(outFile).use { fos ->
            cropped.compress(Bitmap.CompressFormat.JPEG, 92, fos)
        }
        cropped.recycle()
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
    } catch (_: Exception) {
        null
    }
}
