package com.formatforge.app

/** Pure conversion logic: no Android dependencies, unit-testable on JVM. */

enum class MediaKind { VIDEO, IMAGE, AUDIO }

enum class Quality { LOSSLESS_OR_NEAR, BALANCED, MAX_COMPRESS }

data class OutputFormat(
    val ext: String,
    val kind: MediaKind,
    val mime: String,
    /** Explicit FFmpeg muxer for `-f`, so output never depends on the
     *  file name (temp files used to end in .tmp and FFmpeg refused). */
    val ffmpegFormat: String,
    val lossless: Boolean = false,
)

object FormatCatalog {
    val video = listOf(
        OutputFormat("mp4", MediaKind.VIDEO, "video/mp4", "mp4"),
        OutputFormat("mkv", MediaKind.VIDEO, "video/x-matroska", "matroska"),
        OutputFormat("webm", MediaKind.VIDEO, "video/webm", "webm"),
        OutputFormat("mov", MediaKind.VIDEO, "video/quicktime", "mov"),
        OutputFormat("avi", MediaKind.VIDEO, "video/x-msvideo", "avi"),
        OutputFormat("3gp", MediaKind.VIDEO, "video/3gpp", "3gp"),
        OutputFormat("ts", MediaKind.VIDEO, "video/mp2t", "mpegts"),
        OutputFormat("gif", MediaKind.VIDEO, "image/gif", "gif"),
        OutputFormat("wmv", MediaKind.VIDEO, "video/x-ms-wmv", "asf"),
        OutputFormat("flv", MediaKind.VIDEO, "video/x-flv", "flv"),
        OutputFormat("mpg", MediaKind.VIDEO, "video/mpeg", "mpeg"),
        OutputFormat("m4v", MediaKind.VIDEO, "video/x-m4v", "ipod"),
        OutputFormat("ogv", MediaKind.VIDEO, "video/ogg", "ogg"),
        OutputFormat("vob", MediaKind.VIDEO, "video/dvd", "vob"),
    )
    val image = listOf(
        OutputFormat("jpg", MediaKind.IMAGE, "image/jpeg", "image2"),
        OutputFormat("png", MediaKind.IMAGE, "image/png", "image2", lossless = true),
        OutputFormat("webp", MediaKind.IMAGE, "image/webp", "image2"),
        OutputFormat("bmp", MediaKind.IMAGE, "image/bmp", "image2", lossless = true),
        OutputFormat("tiff", MediaKind.IMAGE, "image/tiff", "image2", lossless = true),
        OutputFormat("gif", MediaKind.IMAGE, "image/gif", "gif"),
        OutputFormat("ico", MediaKind.IMAGE, "image/x-icon", "ico"),
        OutputFormat("tga", MediaKind.IMAGE, "image/x-tga", "image2", lossless = true),
        OutputFormat("ppm", MediaKind.IMAGE, "image/x-portable-pixmap", "image2", lossless = true),
        OutputFormat("jp2", MediaKind.IMAGE, "image/jp2", "image2"),
    )
    val audio = listOf(
        OutputFormat("mp3", MediaKind.AUDIO, "audio/mpeg", "mp3"),
        OutputFormat("m4a", MediaKind.AUDIO, "audio/mp4", "ipod"),
        OutputFormat("aac", MediaKind.AUDIO, "audio/aac", "adts"),
        OutputFormat("ogg", MediaKind.AUDIO, "audio/ogg", "ogg"),
        OutputFormat("opus", MediaKind.AUDIO, "audio/opus", "opus"),
        OutputFormat("flac", MediaKind.AUDIO, "audio/flac", "flac", lossless = true),
        OutputFormat("wav", MediaKind.AUDIO, "audio/wav", "wav", lossless = true),
        OutputFormat("aiff", MediaKind.AUDIO, "audio/aiff", "aiff", lossless = true),
        OutputFormat("wma", MediaKind.AUDIO, "audio/x-ms-wma", "asf"),
        OutputFormat("amr", MediaKind.AUDIO, "audio/amr", "amr"),
        OutputFormat("spx", MediaKind.AUDIO, "audio/ogg", "ogg"),
    )
    fun forKind(kind: MediaKind): List<OutputFormat> = when (kind) {
        MediaKind.VIDEO -> video + audio // video can also extract audio
        MediaKind.IMAGE -> image
        MediaKind.AUDIO -> audio
    }
}

/** Detect the real container from magic bytes, never from the file name. */
object Sniffer {
    // ASF header GUID, shared by WMV and WMA.
    private val ASF_GUID = intArrayOf(
        0x30, 0x26, 0xB2, 0x75, 0x8E, 0x66, 0xCF, 0x11,
        0xA6, 0xD9, 0x00, 0xAA, 0x00, 0x62, 0xCE, 0x6C,
    )

    fun sniff(head: ByteArray): String? {
        fun ascii(from: Int, len: Int) =
            if (head.size >= from + len) String(head, from, len, Charsets.US_ASCII) else ""
        fun bytes(vararg b: Int) =
            head.size >= b.size && b.indices.all { head[it] == b[it].toByte() }
        fun containsAscii(needle: String): Boolean {
            val n = needle.toByteArray(Charsets.US_ASCII)
            if (head.size < n.size) return false
            outer@ for (i in 0..head.size - n.size) {
                for (j in n.indices) if (head[i + j] != n[j]) continue@outer
                return true
            }
            return false
        }
        return when {
            bytes(0xFF, 0xD8, 0xFF) -> "jpg"
            bytes(0x89, 0x50, 0x4E, 0x47) -> "png"
            ascii(0, 6) == "GIF87a" || ascii(0, 6) == "GIF89a" -> "gif"
            ascii(0, 2) == "BM" && head.size >= 14 -> "bmp"
            bytes(0x49, 0x49, 0x2A, 0x00) || bytes(0x4D, 0x4D, 0x00, 0x2A) -> "tiff"
            bytes(0x00, 0x00, 0x01, 0x00) -> "ico"
            bytes(0x00, 0x00, 0x00, 0x0C, 0x6A, 0x50, 0x20, 0x20) -> "jp2"
            ascii(0, 2) in setOf("P6", "P3") && head.size > 2 &&
                (head[2] == ' '.code.toByte() || head[2] == '\n'.code.toByte()) -> "ppm"
            ascii(0, 4) == "RIFF" && ascii(8, 4) == "WEBP" -> "webp"
            ascii(0, 4) == "RIFF" && ascii(8, 4) == "WAVE" -> "wav"
            ascii(0, 4) == "RIFF" && ascii(8, 4).startsWith("AVI") -> "avi"
            ascii(0, 4) == "FORM" && ascii(8, 4).startsWith("AIF") -> "aiff"
            ascii(0, 4) == "fLaC" -> "flac"
            ascii(0, 4) == "OggS" -> when {
                containsAscii("OpusHead") -> "opus"
                containsAscii("theora") -> "ogv"
                containsAscii("Speex") -> "spx"
                else -> "ogg"
            }
            ascii(0, 3) == "ID3" || bytes(0xFF, 0xFB) || bytes(0xFF, 0xF3) ||
                bytes(0xFF, 0xF2) -> "mp3"
            // ADTS AAC syncword (0xFFF, layer bits 00) vs MP3 frame sync.
            head.size >= 2 && head[0] == 0xFF.toByte() &&
                (head[1].toInt() and 0xF6) == 0xF0 -> "aac"
            ascii(0, 6) == "#!AMR\n" || ascii(0, 9) == "#!AMR-WB\n" -> "amr"
            bytes(*ASF_GUID) -> "asf" // wmv or wma; kind comes from MIME
            ascii(0, 3) == "FLV" -> "flv"
            bytes(0x1A, 0x45, 0xDF, 0xA3) -> "mkv/webm"
            // MPEG-TS: 0x47 sync byte every 188 bytes.
            head.size >= 377 && head[0] == 0x47.toByte() &&
                head[188] == 0x47.toByte() && head[376] == 0x47.toByte() -> "ts"
            bytes(0x00, 0x00, 0x01, 0xBA) || bytes(0x00, 0x00, 0x01, 0xB3) -> "mpg"
            ascii(4, 4) == "ftyp" -> when (ascii(8, 4).trim()) {
                "qt" -> "mov"
                "heic", "heix", "mif1", "msf1" -> "heic"
                "avif", "avis" -> "avif"
                "M4A" -> "m4a"
                "M4V" -> "m4v"
                "3gp4", "3gp5", "3gp6", "3gpp", "3g2a" -> "3gp"
                else -> "mp4"
            }
            else -> null
        }
    }

    fun kindOf(sniffed: String?, mime: String?): MediaKind? = when {
        sniffed in setOf("jpg", "png", "webp", "heic", "avif", "bmp", "tiff",
            "gif", "ico", "tga", "ppm", "jp2") -> MediaKind.IMAGE
        sniffed in setOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav",
            "aiff", "amr", "spx") -> MediaKind.AUDIO
        sniffed in setOf("mp4", "mov", "mkv/webm", "avi", "3gp", "ts", "flv",
            "mpg", "m4v", "ogv", "vob") -> MediaKind.VIDEO
        mime?.startsWith("image/") == true -> MediaKind.IMAGE
        mime?.startsWith("audio/") == true -> MediaKind.AUDIO
        mime?.startsWith("video/") == true -> MediaKind.VIDEO
        // ASF with no MIME hint: assume video (WMV far more common as input).
        sniffed == "asf" -> MediaKind.VIDEO
        else -> null
    }

    /** Does a sniffed output prove it really is [target]? */
    fun matches(sniffed: String?, target: OutputFormat): Boolean = when {
        // TGA has no magic bytes; verified by successful encode + non-empty.
        target.ext == "tga" -> true
        sniffed == null -> false
        sniffed == target.ext -> true
        target.ext in setOf("mkv", "webm") && sniffed == "mkv/webm" -> true
        target.ext in setOf("wmv", "wma") && sniffed == "asf" -> true
        target.ext == "vob" && sniffed == "mpg" -> true // VOB is MPEG-PS
        else -> false
    }
}

/**
 * Output file naming. The temp file keeps the real extension last
 * (".name.tmp.avi", never ".name.avi.tmp") so anything that does look
 * at the name still sees the true format; it is renamed to the final
 * name only after the content check passes.
 */
object OutputNaming {
    /**
     * A display name is untrusted input: it can contain path separators,
     * "..", control characters or be absurdly long. Reduce it to a safe
     * single file-name component before it ever touches the file system.
     */
    fun sanitizeBase(raw: String): String {
        val cleaned = raw.substringAfterLast('/').substringAfterLast('\\')
            .map { c -> if (c.isISOControl() || c in "/\\:*?\"<>|") '_' else c }
            .joinToString("")
            .trim(' ', '.')
        // Cap by UTF-8 bytes, not chars, so the temp name (with its
        // suffix and extension) stays under the 255-byte file-name limit.
        val capped = StringBuilder()
        var bytes = 0
        var i = 0
        while (i < cleaned.length) {
            val cp = cleaned.codePointAt(i)
            val chars = Character.charCount(cp)
            val piece = cleaned.substring(i, i + chars)
            val n = piece.toByteArray(Charsets.UTF_8).size
            if (bytes + n > 120) break
            capped.append(piece); bytes += n
            i += chars
        }
        val result = capped.toString().trim(' ', '.')
        return result.ifBlank { "converted" }
    }

    fun tempName(base: String, target: OutputFormat, unique: String = ""): String {
        val suffix = if (unique.isBlank()) "" else "-$unique"
        return ".${sanitizeBase(base)}$suffix.tmp.${target.ext}"
    }
    fun finalName(base: String, target: OutputFormat) =
        "${sanitizeBase(base)}.${target.ext}"
}

/**
 * Subtitle carrying, per target container. Verified with system
 * FFmpeg (see REVIEW-v11.md): MKV copies every subtitle (text and
 * bitmap) plus attachments; MP4/MOV/M4V/3GP carry text as mov_text;
 * WebM carries text as webvtt; TS copies DVB bitmap subtitles;
 * MPG/VOB copy DVD bitmap subtitles; AVI/FLV/WMV/OGV/GIF cannot
 * carry subtitle streams at all in FFmpeg. Language/title metadata
 * and default/forced dispositions ride along with mapped streams
 * (MP4 drops the title tag, keeps language + disposition).
 */
enum class SubtitleOutcome { NONE, KEPT_COPY, KEPT_CONVERTED, PARTIAL, DROPPED, UNKNOWN }

data class SubtitlePlan(
    /** Input subtitle indices to map; null = map all (codecs unknown). */
    val keptIndices: List<Int>?,
    /** Output subtitle codec for kept streams, null when none kept. */
    val encoder: String?,
    val droppedCount: Int,
    val outcome: SubtitleOutcome,
    val keepAttachments: Boolean,
) {
    fun args(): List<String> {
        val out = mutableListOf<String>()
        if (keptIndices == null) {
            out += listOf("-map", "0:s?")
        } else {
            for (i in keptIndices) out += listOf("-map", "0:s:$i")
        }
        if (encoder != null && (keptIndices == null || keptIndices.isNotEmpty())) {
            out += listOf("-c:s", encoder)
        }
        if (keepAttachments) out += listOf("-map", "0:t?")
        return out
    }
}

object Subtitles {
    private val textCodecs = setOf(
        "subrip", "srt", "ass", "ssa", "webvtt", "mov_text", "text",
        "ttml", "microdvd", "mpl2", "vplayer", "stl", "sami",
    )

    fun isText(codec: String) = codec.lowercase() in textCodecs

    /**
     * [codecs] = input subtitle codecs in stream order, or null when
     * probing failed and the count/codecs are unknown.
     */
    fun plan(target: OutputFormat, codecs: List<String>?): SubtitlePlan {
        if (target.kind != MediaKind.VIDEO || target.ext == "gif") {
            val n = codecs?.size ?: 0
            return SubtitlePlan(
                emptyList(), null, n,
                if (codecs == null) SubtitleOutcome.UNKNOWN
                else if (n == 0) SubtitleOutcome.NONE
                else SubtitleOutcome.DROPPED,
                keepAttachments = false,
            )
        }
        val keepAttachments = target.ext == "mkv"
        if (codecs == null) {
            // Unknown source: map whatever subtitles exist when the
            // container can carry them at all.
            val encoder = when (target.ext) {
                "mkv" -> "copy"
                "mp4", "mov", "m4v", "3gp" -> "mov_text"
                "webm" -> "webvtt"
                else -> null
            }
            return SubtitlePlan(
                if (encoder == null) emptyList() else null,
                encoder, 0, SubtitleOutcome.UNKNOWN, keepAttachments,
            )
        }
        if (codecs.isEmpty()) {
            return SubtitlePlan(
                emptyList(), null, 0, SubtitleOutcome.NONE, keepAttachments,
            )
        }
        val (kept, encoder) = when (target.ext) {
            "mkv" -> codecs.indices.toList() to "copy"
            "mp4", "mov", "m4v", "3gp" ->
                codecs.indices.filter { isText(codecs[it]) } to "mov_text"
            "webm" ->
                codecs.indices.filter { isText(codecs[it]) } to "webvtt"
            "ts" ->
                codecs.indices.filter { codecs[it] == "dvb_subtitle" } to "copy"
            "mpg", "vob" ->
                codecs.indices.filter { codecs[it] == "dvd_subtitle" } to "copy"
            else -> emptyList<Int>() to null // avi, flv, wmv, ogv
        }
        val dropped = codecs.size - kept.size
        val outcome = when {
            kept.isEmpty() -> SubtitleOutcome.DROPPED
            dropped > 0 -> SubtitleOutcome.PARTIAL
            encoder == "copy" -> SubtitleOutcome.KEPT_COPY
            else -> SubtitleOutcome.KEPT_CONVERTED
        }
        return SubtitlePlan(
            kept, if (kept.isEmpty()) null else encoder,
            dropped, outcome, keepAttachments,
        )
    }
}

object CommandBuilder {
    // yuv420p encoders reject odd dimensions ("width not divisible by 2").
    private const val EVEN_SCALE = "scale=trunc(iw/2)*2:trunc(ih/2)*2"

    private fun q(path: String) = "'" + path.replace("'", "'\\''") + "'"

    /**
     * Build a real decode+re-encode FFmpeg command. Never stream-copy for a
     * format change, so the output container/codecs truly match the target.
     * [sourceKind] matters only for GIF (animated from video, still from image).
     */
    fun build(
        input: String, output: String, target: OutputFormat, quality: Quality,
        sourceKind: MediaKind? = null,
        subtitles: List<String>? = emptyList(),
    ): String {
        val args = mutableListOf("-y", "-i", q(input))
        if (target.kind == MediaKind.VIDEO && target.ext != "gif") {
            // Explicit maps: FFmpeg's default stream selection keeps
            // only one audio track and drops subtitles/attachments.
            // Keep the first video, every audio track the container
            // can hold, and the subtitles Subtitles.plan allows.
            args += listOf("-map", "0:v:0")
            args += if (target.ext in setOf(
                    "mkv", "mp4", "mov", "m4v", "webm", "ts", "avi", "ogv",
                )
            ) listOf("-map", "0:a?") else listOf("-map", "0:a:0?")
            args += Subtitles.plan(target, subtitles).args()
            args += listOf("-map_metadata", "0", "-map_chapters", "0")
        }
        val crf = when (quality) {
            Quality.LOSSLESS_OR_NEAR -> 16
            Quality.BALANCED -> 23
            Quality.MAX_COMPRESS -> 30
        }
        // qscale for legacy codecs (mpeg4/flv/wmv/theora): lower is better.
        val qscale = when (quality) {
            Quality.LOSSLESS_OR_NEAR -> "3"
            Quality.BALANCED -> "7"
            Quality.MAX_COMPRESS -> "12"
        }
        when (target.kind) {
            MediaKind.VIDEO -> when (target.ext) {
                "webm" -> args += listOf("-vf", EVEN_SCALE, "-c:v", "libvpx-vp9", "-crf", crf.toString(),
                    "-b:v", "0", "-c:a", "libopus", "-b:a", audioBitrate(quality))
                "avi" -> args += listOf("-c:v", "mpeg4", "-q:v", qscale,
                    "-c:a", "libmp3lame", "-b:a", audioBitrate(quality))
                "3gp" -> args += listOf("-vf", EVEN_SCALE, "-c:v", "libx264", "-preset", "medium",
                    "-crf", crf.toString(), "-pix_fmt", "yuv420p",
                    "-c:a", "aac", "-b:a", audioBitrate(quality))
                "ts" -> args += listOf("-vf", EVEN_SCALE, "-c:v", "libx264", "-preset", "medium",
                    "-crf", crf.toString(), "-pix_fmt", "yuv420p",
                    "-c:a", "aac", "-b:a", audioBitrate(quality))
                "gif" -> {
                    val fps = when (quality) {
                        Quality.LOSSLESS_OR_NEAR -> 15
                        Quality.BALANCED -> 12
                        Quality.MAX_COMPRESS -> 8
                    }
                    val width = when (quality) {
                        Quality.LOSSLESS_OR_NEAR -> 640
                        Quality.BALANCED -> 480
                        Quality.MAX_COMPRESS -> 320
                    }
                    val colors = when (quality) {
                        Quality.LOSSLESS_OR_NEAR -> 256
                        Quality.BALANCED -> 192
                        Quality.MAX_COMPRESS -> 128
                    }
                    args += listOf("-vf", q(
                        "fps=$fps,scale='min($width,iw)':-1:flags=lanczos,split[s0][s1];" +
                            "[s0]palettegen=max_colors=$colors[p];" +
                            "[s1][p]paletteuse=dither=bayer"),
                        "-loop", "0", "-an")
                }
                "wmv" -> args += listOf("-c:v", "wmv2", "-q:v", qscale,
                    "-c:a", "wmav2", "-b:a", audioBitrate(quality))
                "flv" -> args += listOf("-c:v", "flv", "-q:v", qscale,
                    "-c:a", "libmp3lame", "-b:a", audioBitrate(quality))
                "mpg" -> args += listOf("-c:v", "mpeg2video", "-q:v", qscale,
                    "-c:a", "mp2", "-b:a", audioBitrate(quality))
                "vob" -> args += listOf("-c:v", "mpeg2video", "-q:v", qscale,
                    "-c:a", "ac3", "-b:a", audioBitrate(quality))
                "ogv" -> args += listOf("-c:v", "libtheora", "-q:v",
                    when (quality) {
                        Quality.LOSSLESS_OR_NEAR -> "9"
                        Quality.BALANCED -> "7"
                        Quality.MAX_COMPRESS -> "4"
                    },
                    "-c:a", "libvorbis", "-b:a", audioBitrate(quality))
                else -> { // mp4, mkv, mov, m4v
                    args += listOf("-vf", EVEN_SCALE, "-c:v", "libx264", "-preset", "medium",
                        "-crf", crf.toString(), "-pix_fmt", "yuv420p",
                        "-c:a", "aac", "-b:a", audioBitrate(quality))
                    if (target.ext in setOf("mp4", "mov", "m4v"))
                        args += listOf("-movflags", "+faststart")
                }
            }
            MediaKind.AUDIO -> {
                args += "-vn"
                when (target.ext) {
                    "mp3" -> args += listOf("-c:a", "libmp3lame", "-b:a", audioBitrate(quality))
                    "m4a", "aac" -> args += listOf("-c:a", "aac", "-b:a", audioBitrate(quality))
                    "ogg" -> args += listOf("-c:a", "libvorbis", "-b:a", audioBitrate(quality))
                    "opus" -> args += listOf("-c:a", "libopus", "-b:a",
                        when (quality) {
                            Quality.LOSSLESS_OR_NEAR -> "192k"
                            Quality.BALANCED -> "128k"
                            Quality.MAX_COMPRESS -> "64k"
                        }, "-vbr", "on")
                    "wma" -> args += listOf("-c:a", "wmav2", "-b:a", audioBitrate(quality))
                    "amr" -> args += listOf("-c:a", "libopencore_amrnb",
                        "-ar", "8000", "-ac", "1", "-b:a",
                        when (quality) {
                            Quality.LOSSLESS_OR_NEAR -> "12.2k"
                            Quality.BALANCED -> "10.2k"
                            Quality.MAX_COMPRESS -> "7.95k"
                        })
                    "spx" -> args += listOf("-c:a", "libspeex", "-b:a",
                        when (quality) {
                            Quality.LOSSLESS_OR_NEAR -> "32k"
                            Quality.BALANCED -> "24k"
                            Quality.MAX_COMPRESS -> "16k"
                        })
                    "flac" -> args += listOf("-c:a", "flac", "-compression_level",
                        if (quality == Quality.MAX_COMPRESS) "12" else "8")
                    "wav" -> args += listOf("-c:a", "pcm_s16le")
                    "aiff" -> args += listOf("-c:a", "pcm_s16be")
                }
            }
            MediaKind.IMAGE -> {
                args += listOf("-frames:v", "1")
                when (target.ext) {
                    "jpg" -> args += listOf("-q:v", when (quality) {
                        Quality.LOSSLESS_OR_NEAR -> "2"
                        Quality.BALANCED -> "5"
                        Quality.MAX_COMPRESS -> "10"
                    })
                    "png" -> args += listOf("-c:v", "png", "-compression_level",
                        if (quality == Quality.MAX_COMPRESS) "9" else "6")
                    "webp" -> if (quality == Quality.LOSSLESS_OR_NEAR)
                        args += listOf("-c:v", "libwebp", "-lossless", "1")
                    else args += listOf("-c:v", "libwebp", "-q:v",
                        if (quality == Quality.BALANCED) "82" else "60")
                    "bmp" -> args += listOf("-c:v", "bmp")
                    "tiff" -> args += listOf("-c:v", "tiff", "-compression_algo",
                        if (quality == Quality.MAX_COMPRESS) "deflate" else "lzw")
                    "gif" -> args += listOf("-vf",
                        q("scale='min(640,iw)':-1:flags=lanczos"), "-c:v", "gif")
                    "ico" -> args += listOf("-vf", q(
                        "scale='min(256,iw)':'min(256,ih)':force_original_aspect_ratio=decrease"),
                        "-c:v", "bmp")
                    "tga" -> args += listOf("-c:v", "targa", "-rle",
                        if (quality == Quality.MAX_COMPRESS) "1" else "0")
                    "ppm" -> args += listOf("-c:v", "ppm")
                    "jp2" -> args += listOf("-c:v", "jpeg2000", "-q:v", qscale)
                }
            }
        }
        // Explicit muxer: never let FFmpeg guess from the file name.
        // (The all-files temp name used to end in .tmp, which FFmpeg
        // rejected with "Unable to choose an output format".)
        args += listOf("-f", target.ffmpegFormat)
        args += q(output)
        return args.joinToString(" ")
    }

    private fun audioBitrate(quality: Quality) = when (quality) {
        Quality.LOSSLESS_OR_NEAR -> "256k"
        Quality.BALANCED -> "160k"
        Quality.MAX_COMPRESS -> "96k"
    }

    /** Honest quality note: absolute lossless only for lossless targets. */
    fun qualityNote(target: OutputFormat, quality: Quality): String = when {
        target.lossless -> "lossless"
        // WebP at top quality is encoded with -lossless 1.
        target.ext == "webp" && quality == Quality.LOSSLESS_OR_NEAR -> "lossless"
        quality == Quality.LOSSLESS_OR_NEAR -> "near-lossless"
        else -> "lossy"
    }
}
