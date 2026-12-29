package com.formatforge.app

import org.junit.Assert.*
import org.junit.Test

class ConvertLogicTest {
    @Test fun sniffDetectsByContentNotName() {
        assertEquals("jpg", Sniffer.sniff(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0)))
        assertEquals("png", Sniffer.sniff(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0, 0, 0, 0)))
        assertEquals("flac", Sniffer.sniff("fLaC".toByteArray() + ByteArray(8)))
        val mp4 = ByteArray(4) + "ftypisom".toByteArray()
        assertEquals("mp4", Sniffer.sniff(mp4))
        val heic = ByteArray(4) + "ftypheic".toByteArray()
        assertEquals("heic", Sniffer.sniff(heic))
        assertNull(Sniffer.sniff(byteArrayOf(1, 2, 3)))
    }

    @Test fun kindFromSniffed() {
        assertEquals(MediaKind.IMAGE, Sniffer.kindOf("heic", null))
        assertEquals(MediaKind.AUDIO, Sniffer.kindOf("mp3", null))
        assertEquals(MediaKind.VIDEO, Sniffer.kindOf("mkv/webm", null))
    }

    @Test fun videoCommandReencodesNotCopies() {
        val cmd = CommandBuilder.build("/in/a.mkv", "/out/a.mp4",
            FormatCatalog.video[0], Quality.BALANCED)
        assertTrue(cmd.contains("libx264"))
        assertTrue(cmd.contains("-crf 23"))
        assertFalse(cmd.contains("-c copy"))
        assertFalse(cmd.contains("copy"))
    }

    @Test fun qualityChangesCompression() {
        val near = CommandBuilder.build("/i", "/o", FormatCatalog.video[0], Quality.LOSSLESS_OR_NEAR)
        val max = CommandBuilder.build("/i", "/o", FormatCatalog.video[0], Quality.MAX_COMPRESS)
        assertTrue(near.contains("-crf 16"))
        assertTrue(max.contains("-crf 30"))
    }

    @Test fun audioExtractionAndLossless() {
        val flac = FormatCatalog.audio.first { it.ext == "flac" }
        val cmd = CommandBuilder.build("/in/v.mp4", "/out/v.flac", flac, Quality.BALANCED)
        assertTrue(cmd.contains("-vn"))
        assertEquals("lossless", CommandBuilder.qualityNote(flac, Quality.MAX_COMPRESS))
        assertEquals("near-lossless",
            CommandBuilder.qualityNote(FormatCatalog.video[0], Quality.LOSSLESS_OR_NEAR))
    }

    @Test fun webpLosslessAtTopQuality() {
        val webp = FormatCatalog.image.first { it.ext == "webp" }
        assertTrue(CommandBuilder.build("/i", "/o", webp, Quality.LOSSLESS_OR_NEAR)
            .contains("-lossless 1"))
    }

    @Test fun sniffNewFormatsByContent() {
        assertEquals("gif", Sniffer.sniff("GIF89a".toByteArray() + ByteArray(8)))
        assertEquals("bmp", Sniffer.sniff("BM".toByteArray() + ByteArray(12)))
        assertEquals("tiff", Sniffer.sniff(byteArrayOf(0x49, 0x49, 0x2A, 0x00) + ByteArray(8)))
        assertEquals("avi", Sniffer.sniff("RIFF".toByteArray() + ByteArray(4) + "AVI ".toByteArray()))
        assertEquals("flv", Sniffer.sniff("FLV".toByteArray() + ByteArray(8)))
        assertEquals("amr", Sniffer.sniff("#!AMR\n".toByteArray() + ByteArray(8)))
        val ts = ByteArray(512); ts[0] = 0x47; ts[188] = 0x47; ts[376] = 0x47
        assertEquals("ts", Sniffer.sniff(ts))
        val gp = ByteArray(4) + "ftyp3gp4".toByteArray()
        assertEquals("3gp", Sniffer.sniff(gp))
        assertEquals(MediaKind.VIDEO, Sniffer.kindOf("avi", null))
        assertEquals(MediaKind.IMAGE, Sniffer.kindOf("bmp", null))
        assertEquals(MediaKind.AUDIO, Sniffer.kindOf("opus", null))
    }

    @Test fun aviCommandReallyReencodes() {
        val avi = FormatCatalog.video.first { it.ext == "avi" }
        val cmd = CommandBuilder.build("/in/a.mp4", "/out/a.avi", avi, Quality.BALANCED)
        assertTrue(cmd.contains("-c:v mpeg4"))
        assertTrue(cmd.contains("libmp3lame"))
        assertFalse(cmd.contains("copy"))
    }

    @Test fun everyCatalogFormatBuildsReencodeCommand() {
        for (f in FormatCatalog.video + FormatCatalog.image + FormatCatalog.audio) {
            for (q in Quality.values()) {
                val cmd = CommandBuilder.build("/in/x", "/out/y.${f.ext}", f, q, f.kind)
                assertTrue("${f.ext}/$q", cmd.contains("-c:") || cmd.contains("-q:v") ||
                    cmd.contains("-vf"))
                assertFalse("${f.ext}/$q", cmd.contains("copy"))
            }
        }
    }

    @Test fun gifFromVideoIsAnimatedPalette() {
        val gif = FormatCatalog.video.first { it.ext == "gif" }
        val cmd = CommandBuilder.build("/in/v.mp4", "/out/v.gif", gif,
            Quality.MAX_COMPRESS, MediaKind.VIDEO)
        assertTrue(cmd.contains("palettegen=max_colors=128"))
        assertTrue(cmd.contains("fps=8"))
    }

    @Test fun tempNameKeepsRealExtensionLast() {
        // Regression: ".name.avi.tmp" made FFmpeg refuse the output
        // ("Unable to choose an output format ... .tmp").
        for (f in FormatCatalog.video + FormatCatalog.image + FormatCatalog.audio) {
            val tmp = OutputNaming.tempName("movie", f)
            assertEquals(".movie.tmp.${f.ext}", tmp)
            assertTrue(tmp.endsWith(".${f.ext}"))
            assertFalse(tmp.endsWith(".tmp"))
            assertEquals("movie.${f.ext}", OutputNaming.finalName("movie", f))
        }
    }

    @Test fun everyCommandPassesExplicitMuxer() {
        for (f in FormatCatalog.video + FormatCatalog.image + FormatCatalog.audio) {
            assertTrue("${f.ext} muxer", f.ffmpegFormat.isNotBlank())
            // Even a .tmp output name must work: -f decides, not the name.
            val cmd = CommandBuilder.build("/in/x", "/out/.y.tmp", f,
                Quality.BALANCED, f.kind)
            assertTrue("${f.ext}: $cmd", cmd.contains("-f ${f.ffmpegFormat} "))
            assertEquals("${f.ext} one -f", 1,
                cmd.split(" -f ").size - 1)
            assertTrue(cmd.endsWith("'/out/.y.tmp'"))
        }
        // The two reported failures, explicitly:
        val avi = FormatCatalog.video.first { it.ext == "avi" }
        assertTrue(CommandBuilder.build("/in/a.mp4",
            "/out/.a.tmp.avi", avi, Quality.BALANCED).contains("-f avi "))
        val gif = FormatCatalog.image.first { it.ext == "gif" }
        assertTrue(CommandBuilder.build("/in/a.jpg",
            "/out/.a.tmp.gif", gif, Quality.BALANCED, MediaKind.IMAGE)
            .contains("-f gif "))
    }

    @Test fun outputMatchesByContent() {
        val wmv = FormatCatalog.video.first { it.ext == "wmv" }
        assertTrue(Sniffer.matches("asf", wmv))
        assertFalse(Sniffer.matches("mp4", wmv))
        val avi = FormatCatalog.video.first { it.ext == "avi" }
        assertTrue(Sniffer.matches("avi", avi))
        assertFalse(Sniffer.matches(null, avi))
    }

    @Test fun sanitizeBaseBlocksPathTraversal() {
        assertEquals("passwd", OutputNaming.sanitizeBase("../../etc/passwd"))
        assertEquals("converted", OutputNaming.sanitizeBase("..."))
        assertEquals("converted", OutputNaming.sanitizeBase(""))
        assertEquals("c.mp4", OutputNaming.sanitizeBase("a/b\\c.mp4"))
        assertTrue(OutputNaming.sanitizeBase("x".repeat(300)).length <= 120)
        assertTrue(OutputNaming.sanitizeBase("😀".repeat(100))
            .toByteArray(Charsets.UTF_8).size <= 120)
        val tmp = OutputNaming.tempName("../../evil", FormatCatalog.video[0], "abc")
        assertEquals(".evil-abc.tmp.mp4", tmp)
        assertFalse(tmp.contains("/"))
    }

    @Test fun catalogIsConsistent() {
        val all = FormatCatalog.video + FormatCatalog.image + FormatCatalog.audio
        assertEquals(35, all.size)
        for (f in all) {
            assertTrue(f.ext, f.ext.matches(Regex("[a-z0-9]+")))
            assertTrue(f.ext, f.mime.contains("/"))
            assertTrue(f.ext, f.ffmpegFormat.isNotBlank())
        }
        // No duplicate extension inside one kind (gif exists as both
        // video and image on purpose).
        for (list in listOf(FormatCatalog.video, FormatCatalog.image,
            FormatCatalog.audio)) {
            assertEquals(list.size, list.map { it.ext }.distinct().size)
        }
    }

    @Test fun kindOfCoversEveryCatalogExtension() {
        for (f in FormatCatalog.video) {
            if (f.ext in setOf("mkv", "webm", "wmv", "gif")) continue // sniff aliases; gif sniffs as image
            assertEquals(f.ext, MediaKind.VIDEO, Sniffer.kindOf(f.ext, null))
        }
        for (f in FormatCatalog.image) {
            assertEquals(f.ext, MediaKind.IMAGE, Sniffer.kindOf(f.ext, null))
        }
        for (f in FormatCatalog.audio) {
            if (f.ext == "wma") continue // ASF alias
            assertEquals(f.ext, MediaKind.AUDIO, Sniffer.kindOf(f.ext, null))
        }
    }

    @Test fun commandQuotesPathsWithSpacesAndQuotes() {
        val cmd = CommandBuilder.build(
            "/in/my file's.mkv", "/out/my file.mp4",
            FormatCatalog.video[0], Quality.BALANCED,
        )
        assertTrue(cmd.contains("'/in/my file'\\''s.mkv'"))
        assertTrue(cmd.endsWith("'/out/my file.mp4'"))
    }
}
