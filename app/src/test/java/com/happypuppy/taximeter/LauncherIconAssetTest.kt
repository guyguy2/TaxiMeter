package com.happypuppy.taximeter

import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherIconAssetTest {
    private val repoRoot: File by lazy {
        var dir: File = File(requireNotNull(System.getProperty("user.dir"))).canonicalFile
        while (dir.parentFile != null && !File(dir, "settings.gradle.kts").exists()) {
            dir = requireNotNull(dir.parentFile)
        }
        dir
    }

    private val appDir: File get() = File(repoRoot, "app")
    private val resDir: File get() = File(appDir, "src/main/res")

    @Test
    fun storeIcon512IsOpaqueRgbPngUnderOneMegabyteAndNoStalePlaystoreCopy() {
        val iconFile = File(repoRoot, "docs/store-assets/icon_512.png")
        assertTrue("docs/store-assets/icon_512.png must exist", iconFile.exists())
        assertTrue("icon_512.png exceeds 1 MB limit (${iconFile.length()} bytes)", iconFile.length() <= 1_048_576L)
        assertOpaqueRgbPng(iconFile, expectedWidth = 512, expectedHeight = 512)

        val playstoreFile = File(appDir, "src/main/ic_launcher-playstore.png")
        assertFalse("Stale app/src/main/ic_launcher-playstore.png should be removed", playstoreFile.exists())
    }

    @Test
    fun adaptiveLauncherIconsWireAllThreeLayersCleanly() {
        for (fileName in listOf("ic_launcher.xml", "ic_launcher_round.xml")) {
            val xmlFile = File(resDir, "mipmap-anydpi/$fileName")
            assertTrue("Expected mipmap-anydpi/$fileName (minSdk 31 avoids ObsoleteSdkInt)", xmlFile.exists())
            val xml = xmlFile.readText()
            assertTrue("$fileName must reference @drawable/ic_launcher_background", xml.contains("@drawable/ic_launcher_background"))
            assertTrue("$fileName must reference @mipmap/ic_launcher_foreground", xml.contains("@mipmap/ic_launcher_foreground"))
            assertTrue("$fileName must reference @drawable/ic_launcher_monochrome", xml.contains("@drawable/ic_launcher_monochrome"))
            assertFalse("Obsolete mipmap-anydpi-v26/$fileName should not exist on minSdk 31", File(resDir, "mipmap-anydpi-v26/$fileName").exists())
        }

        val expectedSizes = mapOf(
            "mdpi" to 108,
            "hdpi" to 162,
            "xhdpi" to 216,
            "xxhdpi" to 324,
            "xxxhdpi" to 432,
        )
        for ((bucket, expectedPx) in expectedSizes) {
            val fgFile = File(resDir, "mipmap-$bucket/ic_launcher_foreground.webp")
            assertTrue("Missing $bucket foreground mipmap: ${fgFile.path}", fgFile.exists())
            assertTrue("Foreground mipmap must be non-empty: ${fgFile.path}", fgFile.length() > 500L)
            val (width, height) = readWebpDimensions(fgFile)
            assertEquals("mipmap-$bucket foreground width", expectedPx, width)
            assertEquals("mipmap-$bucket foreground height", expectedPx, height)
        }
        assertFalse(
            "Shadowed flat drawable/ic_launcher_foreground.xml should be removed",
            File(resDir, "drawable/ic_launcher_foreground.xml").exists(),
        )

        val splashXml = File(resDir, "drawable/ic_splash.xml")
        assertTrue("Expected drawable/ic_splash.xml", splashXml.exists())
        assertTrue(
            "ic_splash.xml must reference @mipmap/ic_launcher_foreground",
            splashXml.readText().contains("@mipmap/ic_launcher_foreground"),
        )

        // Verify no stale legacy Bugdroid mipmaps remain on minSdk >= 26
        for (bucket in listOf("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi")) {
            for (ext in listOf("png", "webp")) {
                assertFalse(
                    "Legacy mipmap-$bucket/ic_launcher.$ext should not remain on minSdk >= 26",
                    File(resDir, "mipmap-$bucket/ic_launcher.$ext").exists(),
                )
            }
        }
    }

    @Test
    fun backgroundAndMonochromeVectorsUse108dpViewportAndSafeZone() {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        for (name in listOf("ic_launcher_background.xml", "ic_launcher_monochrome.xml")) {
            val doc = factory.newDocumentBuilder().parse(File(resDir, "drawable/$name"))
            val root = doc.documentElement
            assertEquals("$name root tag", "vector", root.tagName)
            assertEquals("$name viewportWidth", "108", root.getAttributeNS(ANDROID_NS, "viewportWidth"))
            assertEquals("$name viewportHeight", "108", root.getAttributeNS(ANDROID_NS, "viewportHeight"))
        }

        val monoDoc = factory.newDocumentBuilder().parse(File(resDir, "drawable/ic_launcher_monochrome.xml"))
        val safeRadius = 33.0
        var maxRadius = 0.0
        var pathCount = 0

        val children = monoDoc.documentElement.childNodes
        for (idx in 0 until children.length) {
            val node = children.item(idx) as? org.w3c.dom.Element ?: continue
            if (node.tagName != "path") continue
            pathCount++

            val fill = node.getAttributeNS(ANDROID_NS, "fillColor").uppercase()
            val stroke = node.getAttributeNS(ANDROID_NS, "strokeColor").uppercase()
            assertFalse(
                "Monochrome must never use opaque #000000 cutout paths",
                fill == "#000000" || fill == "#FF000000",
            )
            assertTrue(
                "Monochrome path must use canonical #FFFFFF fill or stroke",
                fill == "#FFFFFF" || fill == "#FFFFFFFF" || stroke == "#FFFFFF" || stroke == "#FFFFFFFF",
            )

            val d = node.getAttributeNS(ANDROID_NS, "pathData")
            val tokens = PATH_TOKEN_REGEX.findAll(d).map { it.value }.toList()
            var i = 0
            var cmd = ""
            var curX = 54.0
            var curY = 54.0
            while (i < tokens.size) {
                val tok = tokens[i]
                if (tok.length == 1 && tok[0].isLetter()) {
                    cmd = tok
                    i++
                    continue
                }
                when (cmd) {
                    "M", "L", "T" -> {
                        curX = tokens[i].toDouble()
                        curY = tokens[i + 1].toDouble()
                        maxRadius = maxOf(maxRadius, hypot(curX - 54.0, curY - 54.0))
                        i += 2
                    }
                    "H" -> {
                        curX = tokens[i].toDouble()
                        maxRadius = maxOf(maxRadius, hypot(curX - 54.0, curY - 54.0))
                        i += 1
                    }
                    "V" -> {
                        curY = tokens[i].toDouble()
                        maxRadius = maxOf(maxRadius, hypot(curX - 54.0, curY - 54.0))
                        i += 1
                    }
                    "Q" -> {
                        val cx = tokens[i].toDouble()
                        val cy = tokens[i + 1].toDouble()
                        curX = tokens[i + 2].toDouble()
                        curY = tokens[i + 3].toDouble()
                        maxRadius = maxOf(
                            maxRadius,
                            hypot(cx - 54.0, cy - 54.0),
                            hypot(curX - 54.0, curY - 54.0),
                        )
                        i += 4
                    }
                    "C" -> {
                        val c1x = tokens[i].toDouble()
                        val c1y = tokens[i + 1].toDouble()
                        val c2x = tokens[i + 2].toDouble()
                        val c2y = tokens[i + 3].toDouble()
                        curX = tokens[i + 4].toDouble()
                        curY = tokens[i + 5].toDouble()
                        maxRadius = maxOf(
                            maxRadius,
                            hypot(c1x - 54.0, c1y - 54.0),
                            hypot(c2x - 54.0, c2y - 54.0),
                            hypot(curX - 54.0, curY - 54.0),
                        )
                        i += 6
                    }
                    "A" -> {
                        curX = tokens[i + 5].toDouble()
                        curY = tokens[i + 6].toDouble()
                        maxRadius = maxOf(maxRadius, hypot(curX - 54.0, curY - 54.0))
                        i += 7
                    }
                    "a" -> {
                        val rx = tokens[i].toDouble()
                        val ry = tokens[i + 1].toDouble()
                        curX += tokens[i + 5].toDouble()
                        curY += tokens[i + 6].toDouble()
                        maxRadius = maxOf(maxRadius, hypot(curX - 54.0, curY - 54.0) + maxOf(rx, ry))
                        i += 7
                    }
                    else -> i++
                }
            }
        }

        assertTrue("ic_launcher_monochrome.xml must contain paths", pathCount > 0)
        assertTrue(
            "Monochrome geometry exceeds 66dp safe zone (r=${"%.2f".format(maxRadius)} > $safeRadius)",
            maxRadius <= safeRadius,
        )
    }

    private fun readWebpDimensions(file: File): Pair<Int, Int> {
        val bytes = file.readBytes()
        assertTrue("${file.name} must be a valid RIFF WEBP header", bytes.size >= 30)
        assertEquals("RIFF", String(bytes, 0, 4, Charsets.US_ASCII))
        assertEquals("WEBP", String(bytes, 8, 4, Charsets.US_ASCII))
        val chunk = String(bytes, 12, 4, Charsets.US_ASCII)
        return when (chunk) {
            "VP8X" -> {
                val width = (bytes[24].toInt() and 0xFF) or
                    ((bytes[25].toInt() and 0xFF) shl 8) or
                    ((bytes[26].toInt() and 0xFF) shl 16)
                val height = (bytes[27].toInt() and 0xFF) or
                    ((bytes[28].toInt() and 0xFF) shl 8) or
                    ((bytes[29].toInt() and 0xFF) shl 16)
                (width + 1) to (height + 1)
            }
            "VP8L" -> {
                assertEquals(0x2F, bytes[20].toInt() and 0xFF)
                val b0 = bytes[21].toInt() and 0xFF
                val b1 = bytes[22].toInt() and 0xFF
                val b2 = bytes[23].toInt() and 0xFF
                val b3 = bytes[24].toInt() and 0xFF
                val width = (b0 or ((b1 and 0x3F) shl 8)) + 1
                val height = (((b1 and 0xC0) shr 6) or (b2 shl 2) or ((b3 and 0x0F) shl 10)) + 1
                width to height
            }
            "VP8 " -> {
                val width = ((bytes[26].toInt() and 0xFF) or ((bytes[27].toInt() and 0xFF) shl 8)) and 0x3FFF
                val height = ((bytes[28].toInt() and 0xFF) or ((bytes[29].toInt() and 0xFF) shl 8)) and 0x3FFF
                width to height
            }
            else -> error("Unsupported WebP chunk type '$chunk' in ${file.name}")
        }
    }

    private fun assertOpaqueRgbPng(file: File, expectedWidth: Int, expectedHeight: Int) {
        DataInputStream(FileInputStream(file)).use { input ->
            val signature = ByteArray(8)
            input.readFully(signature)
            val expectedSig = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
            assertTrue("${file.name} must have PNG magic signature", signature.contentEquals(expectedSig))

            val ihdrLength = input.readInt()
            assertEquals("${file.name} IHDR chunk length must be 13", 13, ihdrLength)
            val chunkType = ByteArray(4)
            input.readFully(chunkType)
            assertEquals("IHDR", String(chunkType, Charsets.US_ASCII))

            val width = input.readInt()
            val height = input.readInt()
            val bitDepth = input.readUnsignedByte()
            val colorType = input.readUnsignedByte()

            assertEquals("${file.name} width", expectedWidth, width)
            assertEquals("${file.name} height", expectedHeight, height)
            assertEquals("${file.name} bit depth", 8, bitDepth)
            assertEquals("${file.name} must be opaque RGB (colorType=2, no alpha)", 2, colorType)
        }
    }

    private companion object {
        const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
        val PATH_TOKEN_REGEX = Regex("[A-Za-z]|[-+]?\\d*\\.?\\d+")
    }
}
