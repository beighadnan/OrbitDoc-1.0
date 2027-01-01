package com.example.pdfeditor

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object PdfFileManager {
    private const val PREFS = "pdf_editor_prefs"
    private const val KEY_RECENT = "recent_pdfs"
    private const val MAX_RECENT = 20

    fun getFileMeta(context: Context, uri: Uri): Pair<String, Long> {
        var name = "Document.pdf"
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
        return name to size
    }

    /** Copies a picked content:// URI to app cache so PdfRenderer/PdfBox get a seekable File. */
    fun copyUriToWorkingFile(context: Context, uri: Uri): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val (name, _) = getFileMeta(context, uri)
        val safeName = name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val dest = File(dir, "working_$safeName")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(dest).use { output -> input.copyTo(output) }
        } ?: error("Unable to open selected PDF stream.")
        return dest
    }

    fun recordRecent(context: Context, uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) { /* temporary grant only */ }
        val (name, size) = getFileMeta(context, uri)
        val existing = loadRecent(context).filterNot { it.uriString == uri.toString() }
        val updated = (listOf(RecentPdf(uri.toString(), name, size, System.currentTimeMillis())) + existing)
            .take(MAX_RECENT)
        val arr = JSONArray().apply {
            updated.forEach {
                put(JSONObject().apply {
                    put("uri", it.uriString)
                    put("name", it.displayName)
                    put("size", it.sizeBytes)
                    put("ts", it.lastOpenedMillis)
                })
            }
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_RECENT, arr.toString()).apply()
    }

    fun loadRecent(context: Context): List<RecentPdf> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_RECENT, null) ?: return emptyList()
        val arr = JSONArray(raw)
        return (0 until arr.length()).mapNotNull { i ->
            val obj = arr.optJSONObject(i) ?: return@mapNotNull null
            RecentPdf(
                uriString = obj.getString("uri"),
                displayName = obj.getString("name"),
                sizeBytes = obj.optLong("size", 0L),
                lastOpenedMillis = obj.optLong("ts", 0L)
            )
        }
    }

    fun sharePdf(context: Context, pdfFile: File) {
        val uri = FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", pdfFile
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share PDF"))
    }

    fun printPdf(context: Context, pdfFile: File) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: android.os.CancellationSignal?,
                callback: LayoutResultCallback,
                extras: android.os.Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled(); return
                }
                val info = PrintDocumentInfo.Builder(pdfFile.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out android.print.PageRange>,
                destination: android.os.ParcelFileDescriptor,
                cancellationSignal: android.os.CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(android.print.PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(pdfFile.nameWithoutExtension, adapter, null)
    }
}
