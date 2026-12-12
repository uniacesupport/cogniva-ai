package com.example.domain.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import com.example.domain.model.AttachmentInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object DocumentAttachmentProcessor {

    suspend fun inspectAttachment(context: Context, uri: Uri): Result<AttachmentInfo> =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val mimeType = resolver.getType(uri) ?: "application/octet-stream"
                var displayName = uri.lastPathSegment ?: "academic_attachment"
                var sizeBytes = 0L

                resolver.query(uri, null, null, null, null)?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (cursor.moveToFirst()) {
                        if (nameIdx >= 0) {
                            displayName = cursor.getString(nameIdx) ?: displayName
                        }
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            sizeBytes = cursor.getLong(sizeIdx)
                        }
                    }
                }

                val isPdf = mimeType.equals("application/pdf", ignoreCase = true) ||
                    displayName.endsWith(".pdf", ignoreCase = true)

                val pageCount = if (isPdf) {
                    countPdfPages(context, uri)
                } else {
                    1
                }

                Result.success(
                    AttachmentInfo(
                        uriString = uri.toString(),
                        displayName = displayName,
                        mimeType = mimeType,
                        sizeBytes = sizeBytes,
                        isPdf = isPdf,
                        pageCount = pageCount
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun countPdfPages(context: Context, uri: Uri): Int {
        return try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    renderer.pageCount.coerceAtLeast(1)
                }
            } ?: 1
        } catch (_: Exception) {
            1
        }
    }

    suspend fun renderPdfFirstPagePreview(context: Context, uri: Uri, maxWidthPx: Int = 900): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        if (renderer.pageCount <= 0) return@withContext null
                        renderer.openPage(0).use { page ->
                            val scale = maxWidthPx.toFloat() / page.width.coerceAtLeast(1)
                            val targetW = (page.width * scale).toInt().coerceAtLeast(1)
                            val targetH = (page.height * scale).toInt().coerceAtLeast(1)
                            val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(android.graphics.Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bitmap
                        }
                    }
                }
            } catch (_: Exception) {
                null
            }
        }

    data class PdfPagesResult(
        val bitmaps: List<Bitmap>,
        val totalPages: Int,
        val renderedPages: Int
    )

    suspend fun renderPdfPages(
        context: Context,
        uri: Uri,
        maxPages: Int = 6,
        maxWidthPx: Int = 1280
    ): PdfPagesResult? = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val total = renderer.pageCount
                    if (total <= 0) return@withContext null
                    val count = minOf(total, maxPages.coerceAtLeast(1))
                    val pages = ArrayList<Bitmap>(count)
                    for (i in 0 until count) {
                        renderer.openPage(i).use { page ->
                            val scale = maxWidthPx.toFloat() / page.width.coerceAtLeast(1)
                            val targetW = (page.width * scale).toInt().coerceAtLeast(1)
                            val targetH = (page.height * scale).toInt().coerceAtLeast(1)
                            val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(android.graphics.Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            pages.add(bitmap)
                        }
                    }
                    PdfPagesResult(
                        bitmaps = pages,
                        totalPages = total,
                        renderedPages = pages.size
                    )
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    data class TextReadResult(
        val content: String,
        val truncated: Boolean,
        val totalLength: Int
    )

    suspend fun readTextAttachment(
        context: Context,
        uri: Uri,
        maxChars: Int = 24_000
    ): TextReadResult? = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                val full = reader.readText()
                val truncated = full.length > maxChars
                TextReadResult(
                    content = if (truncated) full.take(maxChars) else full,
                    truncated = truncated,
                    totalLength = full.length
                )
            }
        } catch (_: Exception) {
            null
        }
    }
}
