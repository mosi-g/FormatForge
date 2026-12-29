package com.formatforge.app

import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegSession
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import kotlinx.coroutines.*
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val dark = isSystemInDarkTheme()
            val scheme = if (dark) darkColorScheme(
                primary = Color(0xFFB7A6FF), onPrimary = Color(0xFF1D1440),
                background = Color(0xFF101018), onBackground = Color(0xFFF2F0FA),
                surface = Color(0xFF1A1A26), onSurface = Color(0xFFF2F0FA),
                surfaceVariant = Color(0xFF262638), onSurfaceVariant = Color(0xFFD8D4EC),
                secondaryContainer = Color(0xFF4A3FA3), onSecondaryContainer = Color(0xFFFFFFFF),
                outline = Color(0xFF8A86A8),
            ) else lightColorScheme(
                primary = Color(0xFF5B4BC4), onPrimary = Color(0xFFFFFFFF),
                background = Color(0xFFF6F5FB), onBackground = Color(0xFF17142A),
                surface = Color(0xFFFFFFFF), onSurface = Color(0xFF17142A),
                surfaceVariant = Color(0xFFE7E4F5), onSurfaceVariant = Color(0xFF37324F),
                secondaryContainer = Color(0xFFDCD4FF), onSecondaryContainer = Color(0xFF241A5E),
                outline = Color(0xFF6E6890),
            )
            MaterialTheme(colorScheme = scheme) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    ConverterScreen()
                }
            }
        }
    }

    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    @Composable
    private fun ConverterScreen() {
        var picked by remember { mutableStateOf<Uri?>(null) }
        var fileName by remember { mutableStateOf("") }
        var kind by remember { mutableStateOf<MediaKind?>(null) }
        var sniffed by remember { mutableStateOf<String?>(null) }
        var inputSize by remember { mutableLongStateOf(0L) }
        var target by remember { mutableStateOf<OutputFormat?>(null) }
        var quality by remember { mutableStateOf(Quality.BALANCED) }
        var progress by remember { mutableFloatStateOf(-1f) }
        var status by remember { mutableStateOf("") }
        var session by remember { mutableStateOf<FFmpegSession?>(null) }
        val scope = rememberCoroutineScope()

        val picker = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            picked = uri; status = ""; progress = -1f; target = null
            scope.launch(Dispatchers.IO) {
                val name = queryName(uri)
                val head = contentResolver.openInputStream(uri)?.use { readHead(it) }
                    ?: ByteArray(0)
                val sn = Sniffer.sniff(head)
                val k = Sniffer.kindOf(sn, contentResolver.getType(uri))
                val size = querySize(uri)
                withContext(Dispatchers.Main) {
                    fileName = name; sniffed = sn; kind = k; inputSize = size
                    if (k == null) status = "نوع فایل شناخته نشد / Unsupported file"
                }
            }
        }

        Column(
            Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("FormatForge", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
            Text("تبدیل واقعی فرمت روی گوشی، بدون آپلود / Real on-device conversion, no upload")
            Text(stringResource(R.string.formats_note), style = MaterialTheme.typography.bodySmall)
            Button(onClick = {
                picker.launch(arrayOf("video/*", "image/*", "audio/*"))
            }) { Text("انتخاب فایل / Pick file") }

            if (picked != null) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(fileName, fontWeight = FontWeight.SemiBold)
                        Text("فرمت واقعی (از روی محتوا): ${sniffed ?: "?"}  •  حجم: ${humanSize(inputSize)}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            kind?.let { k ->
                Text("فرمت خروجی / Output format", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FormatCatalog.forKind(k).forEach { fmt ->
                        FilterChip(
                            selected = target == fmt,
                            onClick = { target = fmt },
                            label = { Text(fmt.ext.uppercase()) }
                        )
                    }
                }
                Text("کیفیت / Quality", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        Quality.LOSSLESS_OR_NEAR to "بدون افت محسوس",
                        Quality.BALANCED to "متعادل",
                        Quality.MAX_COMPRESS to "حداکثر فشرده‌سازی",
                    ).forEach { (q, label) ->
                        FilterChip(selected = quality == q, onClick = { quality = q },
                            label = { Text(label) })
                    }
                }
                target?.let { t ->
                    Text(when (CommandBuilder.qualityNote(t, quality)) {
                        "lossless" -> "خروجی بدون اتلاف واقعی است (lossless)."
                        "near-lossless" -> "بدون افت محسوس؛ «بدون کاهش کیفیت» مطلق فقط برای فرمت‌های lossless ممکن است."
                        else -> "فشرده‌سازی با افت کیفیت کنترل‌شده."
                    })
                }
            }

            if (progress >= 0f) {
                LinearProgressIndicator(progress = { progress }, Modifier.fillMaxWidth())
                OutlinedButton(onClick = { session?.cancel() }) { Text("لغو / Cancel") }
            } else {
                Button(
                    enabled = picked != null && target != null,
                    onClick = {
                        val uri = picked!!; val fmt = target!!
                        if (inputSize > 1_000_000_000L) {
                            status = "⚠️ فایل بزرگه (${humanSize(inputSize)})؛ تبدیل روی گوشی طول می‌کشه و فضای خالی کافی لازم داره. / Large file: conversion may take a while and needs free space."
                        }
                        progress = 0f; status = "در حال تبدیل… / Converting…"
                        scope.launch(Dispatchers.IO) {
                            runCatching { convert(uri, fmt, quality, kind) { p, s ->
                                scope.launch(Dispatchers.Main) {
                                    if (p >= 0f) progress = p
                                    session = s
                                }
                            } }.onSuccess { outSize ->
                                withContext(Dispatchers.Main) {
                                    progress = -1f
                                    status = "تمام شد ✅ حجم: ${humanSize(inputSize)} ← ${humanSize(outSize)}" +
                                        " (در پوشه‌ی دانلود/گالری ذخیره شد)"
                                }
                            }.onFailure { e ->
                                withContext(Dispatchers.Main) {
                                    progress = -1f
                                    status = "خطا: ${e.javaClass.simpleName}: ${e.message ?: "تبدیل ناموفق بود"}" +
                                        (e.cause?.let { "\nعلت: ${it.javaClass.simpleName}: ${it.message}" } ?: "")
                                }
                            }
                        }
                    }
                ) { Text("تبدیل کن / Convert") }
            }
            if (status.isNotEmpty()) Card(Modifier.fillMaxWidth()) {
                Text(status, Modifier.padding(14.dp))
            }
        }
    }

    /** Copy in, really decode+re-encode with FFmpeg, save via MediaStore. */
    private suspend fun convert(
        uri: Uri, fmt: OutputFormat, quality: Quality, kind: MediaKind?,
        onProgress: (Float, FFmpegSession?) -> Unit,
    ): Long = withContext(Dispatchers.IO) {
        val base = queryName(uri).substringBeforeLast('.').ifBlank { "converted" }
        val inFile = File(cacheDir, "input.bin")
        contentResolver.openInputStream(uri)?.use { input ->
            inFile.outputStream().use { input.copyTo(it) }
        } ?: error("فایل خوانده نشد")
        val outFile = File(cacheDir, "$base.${fmt.ext}")
        val durationMs = FFprobeKit.getMediaInformation(inFile.absolutePath)
            .mediaInformation?.duration?.toDoubleOrNull()?.times(1000) ?: 0.0
        val command = CommandBuilder.build(inFile.absolutePath, outFile.absolutePath, fmt, quality, kind)
        val deferred = CompletableDeferred<Unit>()
        val sess = FFmpegKit.executeAsync(command, { s ->
            if (ReturnCode.isSuccess(s.returnCode)) deferred.complete(Unit)
            else deferred.completeExceptionally(
                IllegalStateException(
                    if (ReturnCode.isCancel(s.returnCode)) "لغو شد"
                    else "FFmpeg خطا داد: " + (s.allLogsAsString?.takeLast(300) ?: "")
                )
            )
        }, null) { stats ->
            if (durationMs > 0) onProgress(
                (stats.time / durationMs).toFloat().coerceIn(0f, 1f), null
            )
        }
        onProgress(-1f, sess)
        deferred.await()
        check(outFile.exists() && outFile.length() > 0) { "خروجی ساخته نشد" }
        // Prove the output really is the target format, from its content.
        val head = outFile.inputStream().use { readHead(it) }
        val actual = Sniffer.sniff(head)
        check(Sniffer.matches(actual, fmt)) {
            "فرمت خروجی تأیید نشد ($actual)"
        }
        saveToMediaStore(outFile, "$base.${fmt.ext}", fmt)
        outFile.length()
    }

    private fun saveToMediaStore(file: File, name: String, fmt: OutputFormat) {
        val collection = when (fmt.kind) {
            MediaKind.VIDEO -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            MediaKind.IMAGE -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            MediaKind.AUDIO -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, fmt.mime)
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.MediaColumns.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/FormatForge")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        val uri = contentResolver.insert(collection, values)
            ?: error("ذخیره‌سازی ممکن نشد")
        contentResolver.openOutputStream(uri)?.use { out ->
            file.inputStream().use { it.copyTo(out) }
        } ?: error("ذخیره‌سازی ممکن نشد")
        if (Build.VERSION.SDK_INT >= 29) {
            values.clear(); values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            contentResolver.update(uri, values, null, null)
        }
    }

    private fun queryName(uri: Uri): String =
        contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(
                c.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null
        } ?: "file"

    private fun querySize(uri: Uri): Long =
        contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getLong(
                c.getColumnIndexOrThrow(OpenableColumns.SIZE)) else 0L
        } ?: 0L

    private fun readHead(input: java.io.InputStream): ByteArray {
        val buf = ByteArray(512); var read = 0
        while (read < 512) {
            val n = input.read(buf, read, 512 - read)
            if (n < 0) break
            read += n
        }
        return buf.copyOf(read)
    }

    private fun humanSize(bytes: Long): String = when {
        bytes >= 1_000_000 -> "%.1f MB".format(bytes / 1_000_000.0)
        bytes >= 1_000 -> "%.1f KB".format(bytes / 1_000.0)
        else -> "$bytes B"
    }
}
