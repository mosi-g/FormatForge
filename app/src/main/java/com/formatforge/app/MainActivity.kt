package com.formatforge.app

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegSession
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Remove temp files orphaned by a process death mid-conversion.
        Thread { cleanupStaleTemps() }.start()
        setContent {
            FormatForgeTheme {
                Surface(
                    Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    ConverterScreen()
                }
            }
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun ConverterScreen() {
        // Saveable state: rotation / process recreation must not lose the
        // picked file or the chosen options. Enums are stored by name.
        var picked by rememberSaveable { mutableStateOf<Uri?>(null) }
        var fileName by rememberSaveable { mutableStateOf("") }
        var kindName by rememberSaveable { mutableStateOf<String?>(null) }
        var sniffed by rememberSaveable { mutableStateOf<String?>(null) }
        var inputSize by rememberSaveable { mutableLongStateOf(0L) }
        var targetExt by rememberSaveable { mutableStateOf<String?>(null) }
        var qualityName by rememberSaveable { mutableStateOf(Quality.BALANCED.name) }
        var fast by rememberSaveable { mutableStateOf(true) }
        var status by rememberSaveable { mutableStateOf("") }
        // Subtitle codecs of the picked file, comma-joined; null =
        // not probed (SAF copy not yet made), "" = probed, none.
        var subtitleCodecs by rememberSaveable { mutableStateOf<String?>(null) }
        var statusIsError by rememberSaveable { mutableStateOf(false) }

        var progress by remember { mutableFloatStateOf(-1f) }
        var converting by remember { mutableStateOf(false) }
        var session by remember { mutableStateOf<FFmpegSession?>(null) }
        var fullAccess by remember { mutableStateOf(hasFullAccess()) }
        var pickGeneration by remember { mutableIntStateOf(0) }
        val scope = rememberCoroutineScope()

        val kind = kindName?.let { runCatching { MediaKind.valueOf(it) }.getOrNull() }
        val quality = runCatching { Quality.valueOf(qualityName) }
            .getOrDefault(Quality.BALANCED)
        val target = kind?.let { k ->
            FormatCatalog.forKind(k).firstOrNull { it.ext == targetExt }
        }

        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner) {
            val obs = LifecycleEventObserver { _, e ->
                if (e == Lifecycle.Event.ON_RESUME) fullAccess = hasFullAccess()
            }
            lifecycleOwner.lifecycle.addObserver(obs)
            onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
        }

        val legacyPermLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { fullAccess = hasFullAccess() }

        val picker = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            // Keep read access across recreation; SAF grants are otherwise
            // tied to this activity instance.
            runCatching {
                contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val generation = ++pickGeneration
            picked = uri; status = ""; statusIsError = false
            subtitleCodecs = null
            progress = -1f; targetExt = null
            scope.launch(Dispatchers.IO) {
                val name = queryName(uri)
                val head = runCatching {
                    contentResolver.openInputStream(uri)?.use { readHead(it) }
                }.getOrNull() ?: ByteArray(0)
                val sn = Sniffer.sniff(head)
                val k = Sniffer.kindOf(sn, contentResolver.getType(uri))
                val size = querySize(uri)
                // Probe subtitles up front when the real path is
                // readable, so the UI can warn before converting if
                // the chosen container cannot carry them.
                val subs = if (k == MediaKind.VIDEO && ffmpegSupported()) {
                    resolveRealPath(uri)?.takeIf { it.isFile && it.canRead() }
                        ?.let { f ->
                            runCatching {
                                FFprobeKit.getMediaInformation(f.absolutePath)
                                    .mediaInformation?.streams
                                    ?.filter { it.type == "subtitle" }
                                    ?.mapNotNull { it.codec }
                                    ?.joinToString(",")
                            }.getOrNull()
                        }
                } else {
                    null
                }
                withContext(Dispatchers.Main) {
                    // A newer pick supersedes this one's metadata.
                    if (generation != pickGeneration) return@withContext
                    fileName = name; sniffed = sn; kindName = k?.name
                    subtitleCodecs = subs
                    inputSize = size
                    if (k == null) {
                        status = getString(R.string.unsupported)
                        statusIsError = true
                    } else {
                        // Sensible default target: the common format for
                        // this kind, unless the file already is that.
                        val formats = FormatCatalog.forKind(k)
                        targetExt = formats.firstOrNull { it.ext != sn }?.ext
                            ?: formats.firstOrNull()?.ext
                    }
                }
            }
        }

        Column(
            Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header: forge mark + name + one-line promise.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier.size(56.dp)
                        .background(
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.shapes.large,
                        )
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                            MaterialTheme.shapes.large,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "FF",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Column {
                    Text(
                        stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        stringResource(R.string.tagline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!ffmpegSupported()) {
                Text(
                    stringResource(R.string.abi_unsupported),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Text(
                stringResource(R.string.formats_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Simple file-access row, like other apps (per user request).
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(
                        if (fullAccess) R.string.file_access_on
                        else R.string.file_access,
                    ),
                    modifier = Modifier.weight(1f),
                )
                if (!fullAccess) {
                    OutlinedButton(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= 30) {
                                requestFullAccess()
                            } else {
                                legacyPermLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.READ_EXTERNAL_STORAGE,
                                        Manifest.permission.WRITE_EXTERNAL_STORAGE,
                                    ),
                                )
                            }
                        },
                        enabled = !converting,
                    ) { Text(stringResource(R.string.grant)) }
                }
            }
            if (!fullAccess) {
                Text(
                    stringResource(R.string.file_access_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SectionTitle(stringResource(R.string.step_pick))
            Button(
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = MaterialTheme.shapes.large,
                onClick = {
                    picker.launch(
                        arrayOf(
                            "video/*", "image/*", "audio/*",
                            "application/octet-stream",
                        ),
                    )
                },
                enabled = !converting,
            ) { Text(stringResource(R.string.pick_file)) }

            if (picked == null) {
                Text(
                    stringResource(R.string.no_file_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (picked != null && fileName.isNotEmpty()) {
                Card(
                    Modifier.fillMaxWidth()
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                            MaterialTheme.shapes.medium,
                        ),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                ) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(fileName, fontWeight = FontWeight.SemiBold)
                        Text(
                            stringResource(
                                R.string.real_format_size,
                                sniffed ?: "?", humanSize(inputSize),
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            kind?.let { k ->
                SectionTitle(stringResource(R.string.step_format))
                Text(
                    stringResource(R.string.output_format),
                    style = MaterialTheme.typography.titleMedium,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FormatCatalog.forKind(k).forEach { fmt ->
                        FilterChip(
                            selected = target == fmt,
                            onClick = { targetExt = fmt.ext },
                            enabled = !converting,
                            label = { Text(fmt.ext.uppercase()) },
                        )
                    }
                }
                Text(
                    stringResource(R.string.quality),
                    style = MaterialTheme.typography.titleMedium,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        Quality.LOSSLESS_OR_NEAR to R.string.quality_near,
                        Quality.BALANCED to R.string.quality_balanced,
                        Quality.MAX_COMPRESS to R.string.quality_max,
                    ).forEach { (q, labelRes) ->
                        FilterChip(
                            selected = quality == q,
                            onClick = { qualityName = q.name },
                            enabled = !converting,
                            label = { Text(stringResource(labelRes)) },
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.fast_mode),
                        Modifier.weight(1f),
                    )
                    Switch(
                        checked = fast,
                        onCheckedChange = { fast = it },
                        enabled = !converting,
                    )
                }
                Text(
                    stringResource(
                        if (fast && quality != Quality.MAX_COMPRESS) {
                            R.string.fast_on_note
                        } else {
                            R.string.fast_off_note
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                target?.let { t ->
                    if (k == MediaKind.VIDEO && t.kind == MediaKind.VIDEO) {
                        val codecs = subtitleCodecs?.let {
                            if (it.isEmpty()) emptyList() else it.split(",")
                        }
                        val plan = Subtitles.plan(t, codecs)
                        Text(
                            stringResource(
                                when (plan.outcome) {
                                    SubtitleOutcome.KEPT_COPY ->
                                        R.string.subs_kept_copy
                                    SubtitleOutcome.KEPT_CONVERTED ->
                                        R.string.subs_kept_converted
                                    SubtitleOutcome.PARTIAL ->
                                        R.string.subs_partial
                                    SubtitleOutcome.DROPPED ->
                                        R.string.subs_dropped
                                    SubtitleOutcome.NONE ->
                                        R.string.subs_none
                                    SubtitleOutcome.UNKNOWN ->
                                        if (plan.encoder != null) {
                                            R.string.subs_unknown_kept
                                        } else {
                                            R.string.subs_unknown_dropped
                                        }
                                },
                                plan.droppedCount,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (
                                plan.outcome == SubtitleOutcome.PARTIAL ||
                                plan.outcome == SubtitleOutcome.DROPPED
                            ) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    Text(
                        stringResource(
                            when (CommandBuilder.qualityNote(t, quality)) {
                                "lossless" -> R.string.note_lossless
                                "near-lossless" -> R.string.note_near
                                else -> R.string.note_lossy
                            },
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            SectionTitle(stringResource(R.string.step_convert))
            if (converting) {
                if (progress > 0f) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        stringResource(
                            R.string.progress_percent,
                            (progress * 100).toInt(),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    // Duration unknown (image / some audio): honest
                    // indeterminate progress instead of a stuck 0%.
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                OutlinedButton(onClick = { session?.cancel() }) {
                    Text(stringResource(R.string.cancel))
                }
            } else {
                Button(
                    enabled = picked != null && target != null && ffmpegSupported(),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    onClick = {
                        val uri = picked ?: return@Button
                        val fmt = target ?: return@Button
                        converting = true
                        progress = 0f
                        statusIsError = false
                        status = if (inputSize > 1_000_000_000L) {
                            getString(
                                R.string.large_file, humanSize(inputSize),
                            ) + "\n" + getString(R.string.converting)
                        } else {
                            getString(R.string.converting)
                        }
                        scope.launch(Dispatchers.IO) {
                            runCatching {
                                convert(uri, fmt, quality, kind, fast, inputSize) { p, s ->
                                    scope.launch(Dispatchers.Main) {
                                        if (p >= 0f) progress = p
                                        if (s != null) session = s
                                    }
                                }
                            }.onSuccess { (outSize, method, subNote) ->
                                withContext(Dispatchers.Main) {
                                    converting = false; progress = -1f
                                    session = null; statusIsError = false
                                    status = getString(
                                        R.string.done,
                                        humanSize(inputSize),
                                        humanSize(outSize),
                                        getString(methodLabelRes(method)),
                                    ) + if (subNote.isNotEmpty()) {
                                        "\n" + subNote
                                    } else {
                                        ""
                                    }
                                }
                            }.onFailure { e ->
                                withContext(Dispatchers.Main) {
                                    converting = false; progress = -1f
                                    session = null; statusIsError = true
                                    status = getString(
                                        R.string.error_line,
                                        "${e.javaClass.simpleName}: " +
                                            (e.message
                                                ?: getString(R.string.err_unknown)),
                                    ) + (e.cause?.let {
                                        "\n" + getString(
                                            R.string.cause_line,
                                            "${it.javaClass.simpleName}: ${it.message}",
                                        )
                                    } ?: "")
                                }
                            }
                        }
                    },
                ) { Text(stringResource(R.string.convert)) }
            }
            if (status.isNotEmpty()) {
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (statusIsError) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                    ),
                ) {
                    Text(
                        status,
                        Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (statusIsError) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    @Composable
    private fun SectionTitle(text: String) {
        // Step strings look like "1 · Pick a file" / "۱ · انتخاب فایل":
        // the number becomes a badge, the rest is the heading.
        val number = text.substringBefore('·').trim()
        val title = text.substringAfter('·', text).trim()
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.semantics { heading() },
        ) {
            Box(
                Modifier.size(28.dp)
                    .background(
                        MaterialTheme.colorScheme.primary,
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    number,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
    }

    /**
     * The pinned FFmpegKit AAR ships native libraries only for
     * arm64-v8a and x86_64 (verified from the AAR). The armeabi-v7a
     * and x86 APKs therefore cannot convert; say so instead of
     * crashing with UnsatisfiedLinkError on the first FFmpeg call.
     */
    private fun ffmpegSupported(): Boolean {
        val abi = Build.SUPPORTED_ABIS.firstOrNull()
        return android.os.Process.is64Bit() &&
            abi in setOf("arm64-v8a", "x86_64")
    }

    private fun methodLabelRes(kind: AttemptKind): Int = when (kind) {
        AttemptKind.REMUX -> R.string.method_remux
        AttemptKind.HARDWARE -> R.string.method_hardware
        AttemptKind.FAST_SOFTWARE -> R.string.method_fast_software
        AttemptKind.FULL -> R.string.method_full
    }

    /**
     * Convert with FFmpeg and save the verified output. Fast mode may
     * remux when the codecs already fit the target container; otherwise
     * (and always for maximum compression) it really re-encodes. The
     * output format is proven from its content before saving.
     */
    private suspend fun convert(
        uri: Uri, fmt: OutputFormat, quality: Quality, kind: MediaKind?,
        fast: Boolean, inputSize: Long,
        onProgress: (Float, FFmpegSession?) -> Unit,
    ): Triple<Long, AttemptKind, String> = withContext(Dispatchers.IO) {
        val base = OutputNaming.sanitizeBase(
            queryName(uri).substringBeforeLast('.'),
        )
        // No extra copy when the real path is resolvable (all-files access,
        // external-storage documents, media store rows). Otherwise stream
        // the SAF copy with a large buffer; never load the file into memory.
        val directIn = resolveRealPath(uri)?.takeIf { it.isFile && it.canRead() }
        // With all-files access FFmpeg writes straight to the final folder
        // (temp name, renamed after verification); otherwise cache + MediaStore.
        val directDir = if (hasFullAccess()) publicDirFor(saveKind(fmt)) else null
        val outDir = directDir ?: cacheDir
        // Preflight BEFORE copying anything in: peak usage is the input
        // copy (when needed) plus the output, and on the MediaStore path
        // the cache output and its MediaStore copy coexist briefly.
        fun preflight(knownInputSize: Long, includeCopy: Boolean) {
            if (knownInputSize <= 0) return
            val outputEstimate = when {
                fmt.kind == MediaKind.AUDIO && kind == MediaKind.VIDEO ->
                    if (fmt.lossless) knownInputSize / 2 else knownInputSize / 10
                fmt.kind == MediaKind.IMAGE ->
                    if (fmt.lossless) minOf(knownInputSize * 4, 128_000_000L)
                    else minOf(knownInputSize, 64_000_000L)
                fmt.lossless -> knownInputSize * 3
                quality == Quality.MAX_COMPRESS -> knownInputSize * 3 / 5
                quality == Quality.BALANCED -> knownInputSize * 6 / 5
                else -> knownInputSize * 9 / 5
            }
            val needed = (if (includeCopy && directIn == null) knownInputSize else 0L) +
                outputEstimate * (if (directDir == null) 2 else 1)
            val free = runCatching {
                StatFs(outDir.absolutePath).availableBytes
            }.getOrDefault(Long.MAX_VALUE)
            check(free >= needed) {
                getString(
                    R.string.err_free_space,
                    humanSize(free), humanSize(needed),
                )
            }
        }
        preflight(
            if (inputSize > 0) inputSize else directIn?.length() ?: 0L,
            includeCopy = true,
        )
        val copiedIn = if (directIn == null) {
            File.createTempFile("input-", ".bin", cacheDir).also { tmp ->
                try {
                    contentResolver.openInputStream(uri)?.use { input ->
                        tmp.outputStream().buffered(1 shl 20).use {
                            input.copyTo(it, 1 shl 20)
                        }
                    } ?: error(getString(R.string.err_read))
                } catch (e: Exception) {
                    tmp.delete()
                    throw e
                }
            }
        } else {
            null
        }
        val inFile = directIn ?: copiedIn!!
        try {
            // The picker size can be missing/wrong; re-check with the
            // real input length before encoding.
            preflight(inFile.length(), includeCopy = false)
        } catch (e: Exception) {
            copiedIn?.delete()
            throw e
        }
        // Temp name keeps the real extension last (.tmp.avi, not .avi.tmp)
        // on BOTH save paths; CommandBuilder also passes explicit -f.
        // A unique suffix avoids colliding with a leftover temp file.
        val outFile = File(
            outDir,
            OutputNaming.tempName(
                base, fmt, System.nanoTime().toString(36),
            ),
        )
        var method: AttemptKind? = null
        try {
            val info = FFprobeKit.getMediaInformation(inFile.absolutePath)
                .mediaInformation
            val durationMs = info?.duration?.toDoubleOrNull()?.times(1000) ?: 0.0
            fun codec(type: String) =
                info?.streams?.firstOrNull { it.type == type }?.codec
            val inputSubs = info?.streams
                ?.filter { it.type == "subtitle" }
                ?.mapNotNull { it.codec }
            val source = SourceInfo(
                codec("video"), codec("audio"),
                info?.bitrate?.toLongOrNull(),
                // Probe failed entirely: unknown, map generically.
                subtitles = if (info == null) null else inputSubs.orEmpty(),
            )
            val attempts = Engine.plan(
                inFile.absolutePath, outFile.absolutePath,
                fmt, quality, kind, source, fast,
            )
            var lastError = getString(R.string.err_unknown)
            for (attempt in attempts) {
                outFile.delete()
                onProgress(0f, null)
                val done = CompletableDeferred<FFmpegSession>()
                val sess = FFmpegKit.executeAsync(
                    attempt.command,
                    { done.complete(it) },
                    null,
                ) { stats ->
                    if (durationMs > 0) {
                        onProgress(
                            (stats.time / durationMs).toFloat()
                                .coerceIn(0f, 1f),
                            null,
                        )
                    }
                }
                onProgress(-1f, sess)
                val result = done.await()
                // Cancel stops everything: never fall through to the
                // next attempt.
                check(!ReturnCode.isCancel(result.returnCode)) {
                    getString(R.string.err_cancelled)
                }
                if (!ReturnCode.isSuccess(result.returnCode)) {
                    lastError = getString(
                        R.string.err_ffmpeg,
                        sanitizeLog(
                            result.allLogsAsString?.takeLast(300) ?: "",
                            inFile, outFile,
                        ),
                    )
                    continue
                }
                if (!outFile.exists() || outFile.length() == 0L) {
                    lastError = getString(R.string.err_no_output)
                    continue
                }
                // Prove the output really is the target format, from
                // its content.
                val actual = Sniffer.sniff(
                    outFile.inputStream().use { readHead(it) },
                )
                if (!Sniffer.matches(actual, fmt)) {
                    lastError = getString(R.string.err_verify, actual ?: "?")
                    continue
                }
                method = attempt.kind
                break
            }
            check(method != null) { lastError }
            // Probe before saving: the direct path renames outFile.
            val outSubs = runCatching {
                FFprobeKit.getMediaInformation(outFile.absolutePath)
                    .mediaInformation?.streams
                    ?.count { it.type == "subtitle" }
            }.getOrNull()
            val outLen = outFile.length()
            if (directDir != null) {
                val dest = uniqueFile(directDir, base, fmt.ext)
                check(outFile.renameTo(dest)) { getString(R.string.err_save) }
                // Make it visible to gallery apps.
                runCatching {
                    MediaScannerConnection.scanFile(
                        this@MainActivity, arrayOf(dest.absolutePath),
                        arrayOf(fmt.mime), null,
                    )
                }
            } else {
                saveToMediaStore(outFile, OutputNaming.finalName(base, fmt), fmt)
            }
            // Report subtitle fate from the actual output, so a
            // dropped subtitle is never silent.
            val subNote = when {
                fmt.kind != MediaKind.VIDEO || fmt.ext == "gif" -> ""
                inputSubs.isNullOrEmpty() -> ""
                outSubs == null -> ""
                outSubs >= inputSubs.size -> getString(
                    R.string.subs_result_kept, outSubs,
                )
                outSubs == 0 -> getString(
                    R.string.subs_result_dropped, inputSubs.size,
                )
                else -> getString(
                    R.string.subs_result_partial,
                    outSubs, inputSubs.size - outSubs,
                )
            }
            Triple(outLen, method!!, subNote)
        } finally {
            // Never leave temp copies behind, on success or failure.
            // After a direct rename outFile no longer exists, so this
            // delete is a no-op for the saved file itself.
            outFile.delete()
            copiedIn?.delete()
        }
    }

    /** FFmpeg logs can contain full file paths; keep them out of the UI. */
    private fun sanitizeLog(log: String, vararg files: File): String {
        var out = log
        for (f in files) {
            out = out.replace(f.absolutePath, f.name)
            f.parent?.let { out = out.replace(it, "…") }
        }
        return out
    }

    private fun cleanupStaleTemps() {
        val cutoff = System.currentTimeMillis() - 60 * 60 * 1000L
        val dirs = mutableListOf(cacheDir)
        for (kind in MediaKind.values()) {
            runCatching { publicDirFor(kind) }.getOrNull()?.let { dirs += it }
        }
        for (dir in dirs) {
            runCatching {
                dir.listFiles()?.forEach { f ->
                    val isTemp = f.name.startsWith(".") &&
                        f.name.contains(".tmp.") ||
                        f.name.startsWith("input-") && f.name.endsWith(".bin")
                    if (isTemp && f.lastModified() < cutoff) f.delete()
                }
            }
        }
    }

    private fun hasFullAccess(): Boolean = when {
        Build.VERSION.SDK_INT >= 30 -> Environment.isExternalStorageManager()
        // Android 9/10: direct public-folder writes need the legacy
        // storage permission (with requestLegacyExternalStorage on 10).
        else -> checkSelfPermission(
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestFullAccess() {
        if (Build.VERSION.SDK_INT < 30) return
        runCatching {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:$packageName"),
                ),
            )
        }.onFailure {
            runCatching {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
                )
            }
        }
    }

    /**
     * Real file behind a picker Uri, when storage access allows it.
     * The resolved path is canonicalized and must stay under a storage
     * root, so a crafted document id cannot point elsewhere.
     */
    private fun resolveRealPath(uri: Uri): File? {
        fun underStorage(file: File): File? {
            val canonical = runCatching { file.canonicalFile }.getOrNull()
                ?: return null
            val path = canonical.absolutePath
            return if (path == "/storage" || path.startsWith("/storage/")) {
                canonical
            } else {
                null
            }
        }
        // SAF external-storage document: primary:Download/x.mkv, SD too.
        if (DocumentsContract.isDocumentUri(this, uri) &&
            uri.authority == "com.android.externalstorage.documents"
        ) {
            val docId = DocumentsContract.getDocumentId(uri)
            val split = docId.split(":", limit = 2)
            if (split.size == 2) {
                val root = if (split[0] == "primary") {
                    Environment.getExternalStorageDirectory()
                } else {
                    File("/storage/${split[0]}")
                }
                return underStorage(File(root, split[1]))
            }
        }
        // MediaStore row: DATA column (readable with all-files access).
        runCatching {
            contentResolver.query(
                uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    c.getString(0)?.let { return underStorage(File(it)) }
                }
            }
        }
        if (uri.scheme == "file") uri.path?.let { return underStorage(File(it)) }
        return null
    }

    private fun publicDirFor(kind: MediaKind): File? {
        val type = when (kind) {
            MediaKind.IMAGE -> Environment.DIRECTORY_PICTURES
            MediaKind.VIDEO -> Environment.DIRECTORY_MOVIES
            MediaKind.AUDIO -> Environment.DIRECTORY_MUSIC
        }
        val dir = File(
            Environment.getExternalStoragePublicDirectory(type), "FormatForge",
        )
        // Only use the direct path when it is really writable;
        // otherwise fall back to MediaStore instead of failing.
        return if ((dir.exists() || dir.mkdirs()) && dir.canWrite()) dir else null
    }

    private fun uniqueFile(dir: File, base: String, ext: String): File {
        var f = File(dir, "$base.$ext")
        var i = 1
        while (f.exists()) {
            f = File(dir, "$base ($i).$ext")
            i++
        }
        return f
    }

    /** GIF from video is still an image file for storage purposes. */
    private fun saveKind(fmt: OutputFormat): MediaKind =
        if (fmt.mime.startsWith("image/")) MediaKind.IMAGE else fmt.kind

    private fun saveToMediaStore(file: File, name: String, fmt: OutputFormat) {
        val collection = when (saveKind(fmt)) {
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
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    when (saveKind(fmt)) {
                        MediaKind.IMAGE ->
                            Environment.DIRECTORY_PICTURES + "/FormatForge"
                        MediaKind.VIDEO ->
                            Environment.DIRECTORY_MOVIES + "/FormatForge"
                        MediaKind.AUDIO ->
                            Environment.DIRECTORY_MUSIC + "/FormatForge"
                    },
                )
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        val uri = contentResolver.insert(collection, values)
            ?: error(getString(R.string.err_save))
        try {
            contentResolver.openOutputStream(uri)?.use { out ->
                file.inputStream().buffered(1 shl 20).use {
                    it.copyTo(out, 1 shl 20)
                }
            } ?: error(getString(R.string.err_save))
            if (Build.VERSION.SDK_INT >= 29) {
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                check(contentResolver.update(uri, values, null, null) > 0) {
                    getString(R.string.err_save)
                }
            }
        } catch (e: Exception) {
            // Do not leave a pending/partial row behind on failure.
            runCatching { contentResolver.delete(uri, null, null) }
            throw e
        }
    }

    private fun queryName(uri: Uri): String =
        runCatching {
            contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
            }
        }.getOrNull() ?: "file"

    private fun querySize(uri: Uri): Long =
        runCatching {
            contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && c.moveToFirst()) c.getLong(idx) else 0L
            }
        }.getOrNull() ?: 0L

    private fun readHead(input: java.io.InputStream): ByteArray {
        val buf = ByteArray(512)
        var read = 0
        while (read < 512) {
            val n = input.read(buf, read, 512 - read)
            if (n < 0) break
            read += n
        }
        return buf.copyOf(read)
    }

    private fun humanSize(bytes: Long): String = when {
        bytes >= 1_000_000_000 -> "%.2f GB".format(Locale.US, bytes / 1e9)
        bytes >= 1_000_000 -> "%.1f MB".format(Locale.US, bytes / 1_000_000.0)
        bytes >= 1_000 -> "%.1f KB".format(Locale.US, bytes / 1_000.0)
        else -> "$bytes B"
    }
}
