package com.formatforge.app

import org.junit.Assert.*
import org.junit.Test

class EngineTest {
    private fun fmt(ext: String) =
        (FormatCatalog.video + FormatCatalog.image + FormatCatalog.audio)
            .first { it.ext == ext }

    @Test fun fastPlanRemuxesCompatibleCodecsFirst() {
        val plan = Engine.plan(
            "/in/a.mkv", "/out/a.mp4", fmt("mp4"), Quality.BALANCED,
            MediaKind.VIDEO, SourceInfo("h264", "aac", 6_000_000), fast = true,
        )
        assertEquals(AttemptKind.REMUX, plan.first().kind)
        assertTrue(plan.first().command.contains("-c:v copy"))
        // Full re-encode is always the last resort.
        assertEquals(AttemptKind.FULL, plan.last().kind)
        assertTrue(plan.last().command.contains("libx264"))
    }

    @Test fun fastPlanReencodesIncompatibleCodecs() {
        val plan = Engine.plan(
            "/in/a.webm", "/out/a.mp4", fmt("mp4"), Quality.BALANCED,
            MediaKind.VIDEO, SourceInfo("vp9", "opus", 2_000_000), fast = true,
        )
        assertFalse(plan.any { it.kind == AttemptKind.REMUX })
        assertEquals(AttemptKind.FULL, plan.last().kind)
    }

    @Test fun maxCompressNeverRemuxes() {
        val plan = Engine.plan(
            "/in/a.mkv", "/out/a.mp4", fmt("mp4"), Quality.MAX_COMPRESS,
            MediaKind.VIDEO, SourceInfo("h264", "aac", 6_000_000), fast = true,
        )
        assertEquals(1, plan.size)
        assertEquals(AttemptKind.FULL, plan.single().kind)
    }

    @Test fun fastOffIsSingleFullEncode() {
        val plan = Engine.plan(
            "/in/a.mkv", "/out/a.mp4", fmt("mp4"), Quality.BALANCED,
            MediaKind.VIDEO, SourceInfo("h264", "aac", 6_000_000), fast = false,
        )
        assertEquals(listOf(AttemptKind.FULL), plan.map { it.kind })
    }

    @Test fun planHasNoDuplicateCommands() {
        // Image conversion: fast-software == full, must not run twice.
        val plan = Engine.plan(
            "/in/a.jpg", "/out/a.png", fmt("png"), Quality.BALANCED,
            MediaKind.IMAGE, SourceInfo(null, null, null), fast = true,
        )
        assertEquals(plan.size, plan.map { it.command }.distinct().size)
        assertEquals(AttemptKind.FULL, plan.last().kind)
    }

    @Test fun audioExtractionRemuxOnlyWhenCodecFits() {
        val ok = Engine.plan(
            "/in/v.mp4", "/out/v.m4a", fmt("m4a"), Quality.BALANCED,
            MediaKind.VIDEO, SourceInfo("h264", "aac", 6_000_000), fast = true,
        )
        assertEquals(AttemptKind.REMUX, ok.first().kind)
        val no = Engine.plan(
            "/in/v.mkv", "/out/v.mp3", fmt("mp3"), Quality.BALANCED,
            MediaKind.VIDEO, SourceInfo("h264", "aac", 6_000_000), fast = true,
        )
        assertFalse(no.any { it.kind == AttemptKind.REMUX })
    }

    @Test fun remuxReencodesOnlyIncompatibleAudio() {
        val cmd = Engine.remux(
            "/in/a.mkv", "/out/a.mp4", fmt("mp4"),
            SourceInfo("h264", "opus", 6_000_000),
        )!!
        assertTrue(cmd.contains("-c:v copy"))
        assertTrue(cmd.contains("-c:a aac"))
    }
}
