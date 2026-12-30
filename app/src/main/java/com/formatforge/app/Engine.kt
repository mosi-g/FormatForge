package com.formatforge.app

/** Ordered conversion attempts: the first one that succeeds wins. Pure logic. */
enum class AttemptKind { REMUX, HARDWARE, FAST_SOFTWARE, FULL }

data class Attempt(val kind: AttemptKind, val command: String)

data class SourceInfo(
    val video: String?,
    val audio: String?,
    val bitrate: Long?,
    /** Subtitle codecs in stream order; null = probe failed, unknown. */
    val subtitles: List<String>? = emptyList(),
)

object Engine {
    private val videoCopy = mapOf(
        "mp4" to setOf("h264", "hevc", "mpeg4"),
        "mov" to setOf("h264", "hevc", "mpeg4"),
        "m4v" to setOf("h264"),
        "mkv" to setOf("h264", "hevc", "mpeg4", "vp8", "vp9", "av1", "mpeg2video"),
        "ts" to setOf("h264", "hevc", "mpeg2video"),
        "avi" to setOf("h264", "mpeg4"),
        "flv" to setOf("h264"),
        "3gp" to setOf("h264", "mpeg4", "h263"),
        "webm" to setOf("vp8", "vp9", "av1"),
    )
    private val audioCopy = mapOf(
        "mp4" to setOf("aac", "mp3"), "mov" to setOf("aac", "mp3"), "m4v" to setOf("aac"),
        "mkv" to setOf("aac", "mp3", "ac3", "opus", "vorbis", "flac"),
        "ts" to setOf("aac", "mp3", "ac3"), "avi" to setOf("mp3", "ac3"),
        "flv" to setOf("aac", "mp3"), "3gp" to setOf("aac", "amr_nb"),
        "webm" to setOf("opus", "vorbis"),
        "m4a" to setOf("aac"), "aac" to setOf("aac"), "mp3" to setOf("mp3"),
        "ogg" to setOf("vorbis"), "opus" to setOf("opus"), "flac" to setOf("flac"),
    )
    private val audioEncoder = mapOf(
        "mp4" to "aac", "mov" to "aac", "m4v" to "aac", "mkv" to "aac", "ts" to "aac",
        "avi" to "libmp3lame", "flv" to "libmp3lame", "3gp" to "aac", "webm" to "libopus",
    )

    private fun q(p: String) = "'" + p.replace("'", "'\\''") + "'"

    fun remux(input: String, output: String, t: OutputFormat, s: SourceInfo): String? {
        val args = mutableListOf("-y", "-i", q(input))
        val audioOk = s.audio != null && s.audio in audioCopy[t.ext].orEmpty()
        when (t.kind) {
            MediaKind.VIDEO -> {
                if (s.video == null || s.video !in videoCopy[t.ext].orEmpty()) return null
                // Remux keeps every audio track and every subtitle the
                // target container can carry (see Subtitles.plan).
                args += listOf("-map", "0:v:0", "-map", "0:a?")
                args += Subtitles.plan(t, s.subtitles).args()
                args += listOf("-map_metadata", "0", "-map_chapters", "0")
                args += listOf("-c:v", "copy")
                if (s.audio != null) {
                    args += if (audioOk) listOf("-c:a", "copy")
                    else listOf("-c:a", audioEncoder[t.ext] ?: "aac", "-b:a", "192k")
                }
                if (t.ext == "avi" && s.video == "h264") args += listOf("-bsf:v", "h264_mp4toannexb")
                if (s.video == "hevc" && t.ext in setOf("mp4", "mov")) args += listOf("-tag:v", "hvc1")
                if (t.ext in setOf("mp4", "mov", "m4v")) args += listOf("-movflags", "+faststart")
            }
            MediaKind.AUDIO -> {
                if (!audioOk) return null
                args += listOf("-map", "0:a:0", "-c:a", "copy")
            }
            MediaKind.IMAGE -> return null
        }
        args += listOf("-f", t.ffmpegFormat, q(output))
        return args.joinToString(" ")
    }

    fun plan(
        input: String, output: String, t: OutputFormat, quality: Quality,
        kind: MediaKind?, source: SourceInfo, fast: Boolean,
    ): List<Attempt> {
        val full = CommandBuilder.build(
            input, output, t, quality, kind, source.subtitles,
        )
        val fullAttempt = Attempt(AttemptKind.FULL, full)
        // Max compression must really re-encode with the efficient settings.
        if (!fast || quality == Quality.MAX_COMPRESS) {
            val only = mutableListOf(fullAttempt)
            if (source.subtitles == null && t.kind == MediaKind.VIDEO &&
                t.ext != "gif" && Subtitles.plan(t, null).encoder != null
            ) {
                only += Attempt(
                    AttemptKind.FULL,
                    CommandBuilder.build(
                        input, output, t, quality, kind, emptyList(),
                    ),
                )
            }
            return only
        }
        val out = mutableListOf<Attempt>()
        remux(input, output, t, source)?.let {
            out += Attempt(AttemptKind.REMUX, it)
        }
        val x264 = Regex("-c:v libx264 -preset medium -crf \\d+ -pix_fmt yuv420p")
        if (t.ext in setOf("mp4", "mkv", "mov", "m4v", "ts") && x264.containsMatchIn(full)) {
            val factor = if (quality == Quality.LOSSLESS_OR_NEAR) 1.3 else 1.0
            val rate = ((source.bitrate ?: 6_000_000L) * factor).toLong()
                .coerceIn(800_000L, 20_000_000L)
            out += Attempt(AttemptKind.HARDWARE,
                full.replace(x264, "-c:v h264_mediacodec -b:v $rate -pix_fmt nv12"))
        }
        out += Attempt(AttemptKind.FAST_SOFTWARE, full
            .replace("-preset medium", "-preset veryfast")
            .replace("-c:v libvpx-vp9", "-c:v libvpx-vp9 -deadline good -cpu-used 4 -row-mt 1"))
        // The plain full encode is always the last resort, so a failed
        // remux / hardware / fast attempt never ends the conversion.
        out += fullAttempt
        // Unknown subtitles were mapped generically; if that fails
        // (e.g. bitmap subtitles into MP4), one last attempt without
        // subtitles still converts. The result message reports the
        // dropped subtitles from the output probe, never silently.
        if (source.subtitles == null && t.kind == MediaKind.VIDEO &&
            t.ext != "gif" && Subtitles.plan(t, null).encoder != null
        ) {
            out += Attempt(
                AttemptKind.FULL,
                CommandBuilder.build(
                    input, output, t, quality, kind, emptyList(),
                ),
            )
        }
        // Dedupe keeping the LAST occurrence, so when the fast command
        // equals the full command the attempt is labelled FULL.
        return out.asReversed().distinctBy { it.command }.asReversed()
    }
}
