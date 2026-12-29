package com.formatforge.app

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.provider.DocumentsContract
import android.provider.Settings
import android.content.pm.PackageManager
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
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
        var fast by remember { mutableStateOf(true) }
        var pendingPick by remember { mutableStateOf(false) }
        var fullAccess by remember { mutableStateOf(hasFullAccess()) }
        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner) {
            val obs = LifecycleEventObserver { _, e ->
                if (e == Lifecycle.Event.ON_RESUME) fullAccess = hasFullAccess()
            }
            lifecycleOwner.lifecycle.addObserver(obs)
            onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
        }
        var launchPicker: () -> Unit = {}
        val permLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { grants ->
            if (grants.values.all { it }) {
                if (pendingPick) launchPicker()
            } else {
                status = "مجوز فایل‌ها داده نشد؛ برای خواندن و ذخیره‌ی فایل تبدیل‌شده لازم است. " +
                    "از تنظیمات گوشی به FormatForge مجوز فایل/رسانه بده. / " +
                    "File permission denied; grant FormatForge file/media access in Settings."
            }
            pendingPick = false
        }
        fun neededPermissions(): Array<String> = when {
            Build.VERSION.SDK_INT >= 33 -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO)
            Build.VERSION.SDK_INT >= 29 -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
        fun hasPermissions(): Boolean = neededPermissions().all {
            checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
        }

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

        launchPicker = { picker.launch(arrayOf("video/*", "image/*", "audio/*")) }

        Column(
            Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("FormatForge", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
            Text("تبدیل واقعی فرمت روی گوشی، بدون آپلود / Real on-device conversion, no upload")
            Text(stringResource(R.string.formats_note), style = MaterialTheme.typography.bodySmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (fullAccess) "دسترسی به فایل‌ها فعال است ✅ / File access is on"
                    else "دسترسی به فایل‌ها / File access",
                    modifier = Modifier.weight(1f))
                if (!fullAccess && Build.VERSION.SDK_INT >= 30) {
                    OutlinedButton(onClick = { requestFullAccess() }) {
                        Text("دادن دسترسی / Grant")
                    }
                }
            }
            if (!fullAccess) {
                Text("برای خواندن فایل از هر پوشه‌ای / To read files from any folder",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Button(onClick = { launchPicker() }) { Text("انتخاب فایل / Pick file") }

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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("⚡ حالت سریع / Fast mode", Modifier.weight(1f))
                    Switch(checked = fast, onCheckedChange = { fast = it })
                }
                Text(if (fast && quality != Quality.MAX_COMPRESS)
                    "اگر فرمت سازگار باشد فقط کانتینر عوض می‌شود. برای تغییر کدک، حالت سریع را خاموش کن."
                    else "کدک‌ها دوباره انکد می‌شوند (کندتر).",
                    style = MaterialTheme.typography.bodySmall)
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
                            runCatching { convert(uri, fmt, quality, kind, fast) { p, s ->
                                scope.launch(Dispatchers.Main) {
                                    if (p >= 0f) progress = p
                                    if (s != null) session = s
                                }
                            } }.onSuccess { (outSize, method) ->
                                withContext(Dispatchers.Main) {
                                    progress = -1f
                                    status = "تمام شد ✅ حجم: ${humanSize(inputSize)} ← ${humanSize(outSize)}" +
                                        " (در گالری/پوشه‌ی FormatForge ذخیره شد)\nروش: $method"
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
        uri: Uri, fmt: OutputFormat, quality: Quality, kind: MediaKind?, fast: Boolean,
        onProgress: (Float, FFmpegSession?) -> Unit,
    ): Pair<Long, String> = withContext(Dispatchers.IO) {
        val base = queryName(uri).substringBeforeLast('.').ifBlank { "converted" }
        // No extra copy when the real path is resolvable (all-files access,
        // external-storage documents, media store rows). Otherwise stream
        // the SAF copy with a large buffer; never load the file into memory.
        val directIn = resolveRealPath(uri)?.takeIf { it.isFile && it.canRead() }
        val inFile = directIn ?: File(cacheDir, "input.bin").also { tmp ->
            contentResolver.openInputStream(uri)?.use { input ->
                tmp.outputStream().buffered(1 shl 20).use { input.copyTo(it, 1 shl 20) }
            } ?: error("فایل خوانده نشد")
        }
        // With all-files access FFmpeg writes straight to the final folder
        // (temp name, renamed after verification); otherwise cache + MediaStore.
        val directDir = if (hasFullAccess()) publicDirFor(fmt.kind) else null
        // Temp name keeps the real extension last (.tmp.avi, not .avi.tmp)
        // on BOTH save paths; CommandBuilder also passes explicit -f.
        val outFile = File(directDir ?: cacheDir, OutputNaming.tempName(base, fmt))
        val info = FFprobeKit.getMediaInformation(inFile.absolutePath).mediaInformation
        val durationMs = info?.duration?.toDoubleOrNull()?.times(1000) ?: 0.0
        fun codec(type: String) = info?.streams?.firstOrNull { it.type == type }?.codec
        val source = SourceInfo(codec("video"), codec("audio"), info?.bitrate?.toLongOrNull())
        val attempts = Engine.plan(inFile.absolutePath, outFile.absolutePath, fmt, quality, kind, source, fast)
        var method: String? = null
        var lastError = ""
        try {
            for (attempt in attempts) {
                outFile.delete()
                onProgress(0f, null)
                val done = CompletableDeferred<FFmpegSession>()
                val sess = FFmpegKit.executeAsync(attempt.command, { done.complete(it) }, null) { stats ->
                    if (durationMs > 0) onProgress(
                        (stats.time / durationMs).toFloat().coerceIn(0f, 1f), null)
                }
                onProgress(-1f, sess)
                val result = done.await()
                // Cancel stops everything: never fall through to the next attempt.
                check(!ReturnCode.isCancel(result.returnCode)) { "لغو شد" }
                if (!ReturnCode.isSuccess(result.returnCode)) {
                    lastError = "FFmpeg خطا داد: " + (result.allLogsAsString?.takeLast(300) ?: "")
                    continue
                }
                if (!outFile.exists() || outFile.length() == 0L) {
                    lastError = "خروجی ساخته نشد"
                    continue
                }
                // Prove the output really is the target format, from its content.
                val actual = Sniffer.sniff(outFile.inputStream().use { readHead(it) })
                if (!Sniffer.matches(actual, fmt)) {
                    lastError = "فرمت خروجی تأیید نشد ($actual)"
                    continue
                }
                method = attempt.label
                break
            }
            check(method != null) { lastError }
        } finally {
            if (method == null) {
                outFile.delete()
                if (directIn == null) inFile.delete()
            }
        }
        val outLen = outFile.length()
        if (directDir != null) {
            val dest = uniqueFile(directDir, base, fmt.ext)
            check(outFile.renameTo(dest)) { "ذخیره‌سازی ممکن نشد" }
            // Make it visible to gallery apps.
            sendBroadcast(Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE, Uri.fromFile(dest)))
        } else {
            saveToMediaStore(outFile, OutputNaming.finalName(base, fmt), fmt)
        }
        if (directIn == null) inFile.delete()
        outLen to method!!
    }

    private fun hasFullAccess(): Boolean =
        Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager()

    private fun requestFullAccess() {
        if (Build.VERSION.SDK_INT < 30) return
        runCatching {
            startActivity(Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:$packageName")))
        }.onFailure {
            runCatching {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        }
    }

    /** Real file behind a picker Uri, when storage access allows it. */
    private fun resolveRealPath(uri: Uri): File? {
        // SAF external-storage document: primary:Download/x.mkv, SD cards too.
        if (DocumentsContract.isDocumentUri(this, uri) &&
            uri.authority == "com.android.externalstorage.documents") {
            val docId = DocumentsContract.getDocumentId(uri)
            val split = docId.split(":", limit = 2)
            if (split.size == 2) {
                val root = if (split[0] == "primary")
                    Environment.getExternalStorageDirectory()
                else File("/storage/${split[0]}")
                return File(root, split[1])
            }
        }
        // MediaStore row: DATA column (readable with all-files access).
        runCatching {
            contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA),
                null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.let { return File(it) }
            }
        }
        if (uri.scheme == "file") uri.path?.let { return File(it) }
        return null
    }

    private fun publicDirFor(kind: MediaKind): File? {
        val type = when (kind) {
            MediaKind.IMAGE -> Environment.DIRECTORY_PICTURES
            MediaKind.VIDEO -> Environment.DIRECTORY_MOVIES
            MediaKind.AUDIO -> Environment.DIRECTORY_MUSIC
        }
        val dir = File(Environment.getExternalStoragePublicDirectory(type), "FormatForge")
        return if (dir.exists() || dir.mkdirs()) dir else null
    }

    private fun uniqueFile(dir: File, base: String, ext: String): File {
        var f = File(dir, "$base.$ext"); var i = 1
        while (f.exists()) { f = File(dir, "$base ($i).$ext"); i++ }
        return f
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
                // Each collection only allows its own primary directories:
                // Images -> Pictures, Video -> Movies, Audio -> Music.
                // (Download under Images threw IllegalArgumentException.)
                put(MediaStore.MediaColumns.RELATIVE_PATH, when (fmt.kind) {
                    MediaKind.IMAGE -> Environment.DIRECTORY_PICTURES + "/FormatForge"
                    MediaKind.VIDEO -> Environment.DIRECTORY_MOVIES + "/FormatForge"
                    MediaKind.AUDIO -> Environment.DIRECTORY_MUSIC + "/FormatForge"
                })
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
