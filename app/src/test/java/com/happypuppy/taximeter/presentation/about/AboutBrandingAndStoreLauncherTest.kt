package com.happypuppy.taximeter.presentation.about

import android.content.ActivityNotFoundException
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class AboutBrandingAndStoreLauncherTest {

    private fun resolveAppPath(relativePath: String): File {
        val direct = File(relativePath)
        return if (direct.exists()) direct else File("app/$relativePath")
    }

    private fun readStringResource(name: String): String? {
        val file = resolveAppPath("src/main/res/values/strings.xml")
        assertTrue("Missing ${file.path}", file.isFile)
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val strings = doc.getElementsByTagName("string")
        for (i in 0 until strings.length) {
            val element = strings.item(i) as Element
            if (element.getAttribute("name") == name) {
                return element.textContent.trim()
            }
        }
        return null
    }

    @Test
    fun openPrivacyPolicy_launchesTrimmedHttpsUrl() {
        val launched = mutableListOf<String>()
        var unavailableCount = 0

        openPrivacyPolicy(
            url = "  https://guyguy2.github.io/TaxiMeter/privacy.html  ",
            launchUri = { uri -> launched.add(uri) },
            onUnavailable = { unavailableCount++ }
        )

        assertEquals(listOf("https://guyguy2.github.io/TaxiMeter/privacy.html"), launched)
        assertEquals(0, unavailableCount)
    }

    @Test
    fun openPrivacyPolicy_fallsBackWhenNoBrowserAvailable() {
        val launched = mutableListOf<String>()
        var unavailableCount = 0

        openPrivacyPolicy(
            url = "https://guyguy2.github.io/TaxiMeter/privacy.html",
            launchUri = { uri ->
                launched.add(uri)
                throw ActivityNotFoundException()
            },
            onUnavailable = { unavailableCount++ }
        )

        assertEquals(listOf("https://guyguy2.github.io/TaxiMeter/privacy.html"), launched)
        assertEquals(1, unavailableCount)
    }

    @Test
    fun openPrivacyPolicy_fallsBackOnSecurityExceptionOrInvalidScheme() {
        var securityFallbackCount = 0
        openPrivacyPolicy(
            url = "https://guyguy2.github.io/TaxiMeter/privacy.html",
            launchUri = { throw SecurityException("Blocked") },
            onUnavailable = { securityFallbackCount++ }
        )
        assertEquals(1, securityFallbackCount)

        val launched = mutableListOf<String>()
        var invalidSchemeFallbackCount = 0
        openPrivacyPolicy(
            url = "file:///android_asset/privacy.html",
            launchUri = { uri -> launched.add(uri) },
            onUnavailable = { invalidSchemeFallbackCount++ }
        )
        assertEquals(emptyList<String>(), launched)
        assertEquals(1, invalidSchemeFallbackCount)
    }

    @Test
    fun openPlayStore_launchesMarketUriFirst() {
        val launched = mutableListOf<String>()
        var errorCount = 0

        openPlayStore(
            packageName = "com.happypuppy.taximeter",
            launchUri = { uri -> launched.add(uri) },
            onError = { errorCount++ }
        )

        assertEquals(listOf("market://details?id=com.happypuppy.taximeter"), launched)
        assertEquals(0, errorCount)
    }

    @Test
    fun openPlayStore_fallsBackToHttpsWhenMarketUnavailable() {
        val launched = mutableListOf<String>()
        var errorCount = 0

        openPlayStore(
            packageName = "com.happypuppy.taximeter",
            launchUri = { uri ->
                launched.add(uri)
                if (uri.startsWith("market://")) {
                    throw ActivityNotFoundException()
                }
            },
            onError = { errorCount++ }
        )

        assertEquals(
            listOf(
                "market://details?id=com.happypuppy.taximeter",
                "https://play.google.com/store/apps/details?id=com.happypuppy.taximeter"
            ),
            launched
        )
        assertEquals(0, errorCount)
    }

    @Test
    fun openPlayStore_invokesOnErrorWhenBothUnavailable() {
        val launched = mutableListOf<String>()
        var errorCount = 0

        openPlayStore(
            packageName = "com.happypuppy.taximeter",
            launchUri = { uri ->
                launched.add(uri)
                throw ActivityNotFoundException()
            },
            onError = { errorCount++ }
        )

        assertEquals(
            listOf(
                "market://details?id=com.happypuppy.taximeter",
                "https://play.google.com/store/apps/details?id=com.happypuppy.taximeter"
            ),
            launched
        )
        assertEquals(1, errorCount)
    }

    @Test
    fun happyPuppyLogoBadge_existsInDrawableNodpiAsValidWebp() {
        val logoFile = resolveAppPath("src/main/res/drawable-nodpi/happy_puppy_logo_badge.webp")
        assertTrue("Missing drawable-nodpi/happy_puppy_logo_badge.webp", logoFile.isFile)
        assertTrue("happy_puppy_logo_badge.webp must be non-empty", logoFile.length() > 1_000L)

        val bytes = logoFile.readBytes()
        assertEquals("RIFF", String(bytes, 0, 4, Charsets.US_ASCII))
        assertEquals("WEBP", String(bytes, 8, 4, Charsets.US_ASCII))
    }

    @Test
    fun rateStarIcon_isOutlinedVectorMatchingSiblingApps() {
        val starFile = resolveAppPath("src/main/res/drawable/ic_star.xml")
        assertTrue("Missing ${starFile.path}", starFile.isFile)

        val doc = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }.newDocumentBuilder().parse(starFile)
        val paths = doc.getElementsByTagName("path")
        assertTrue("Expected at least one path in ic_star.xml", paths.length >= 1)

        val pathElement = paths.item(0) as Element
        val pathData = pathElement.getAttributeNS(ANDROID_NS, "pathData")
        val moveCommands = pathData.count { it == 'M' || it == 'm' }
        assertTrue(
            "ic_star.xml should use an outlined star with outer and inner subpaths (StarOutline), found $moveCommands",
            moveCommands >= 2
        )
    }

    @Test
    fun aboutStrings_matchOptionAStandardsWithoutEmDashes() {
        val trustBadge = readStringResource("about_trust_badge")
        val storeError = readStringResource("about_store_unavailable")
        val studioBrand = readStringResource("about_studio_brand")
        val copyright = readStringResource("about_copyright")
        val aboutCd = readStringResource("about_content_description")

        assertEquals("Offline \u00B7 Ad-free \u00B7 No data collected", trustBadge)
        assertNotNull("Missing about_store_unavailable string", storeError)
        assertTrue("about_store_unavailable must not be blank", storeError!!.isNotBlank())
        assertEquals("Happy Puppy Apps", studioBrand)
        assertEquals("\u00A9 2026 Happy Puppy Apps", copyright)
        assertNotNull("Missing about_content_description string", aboutCd)
        assertTrue("about_content_description must not be blank", aboutCd!!.isNotBlank())

        listOf(trustBadge, storeError, studioBrand, copyright, aboutCd).forEach { value ->
            assertFalse("Copy must not contain em dash (U+2014): $value", value!!.contains('\u2014'))
        }
    }

    @Test
    fun aboutScreen_pairsDecorativeLogoWithPublisherTextAndStoreError() {
        val source = resolveAppPath(
            "src/main/java/com/happypuppy/taximeter/presentation/about/AboutScreen.kt"
        ).readText()

        assertTrue(
            "AboutScreen must render happy_puppy_logo_badge",
            source.contains("R.drawable.happy_puppy_logo_badge")
        )
        assertTrue(
            "Decorative logo paired with visible publisher text must use contentDescription = null",
            source.contains("R.drawable.happy_puppy_logo_badge),\n                    contentDescription = null")
        )
        assertTrue(
            "AboutScreen must surface dedicated store unavailable snackbar string",
            source.contains("R.string.about_store_unavailable")
        )
        assertEquals(
            "https://guyguy2.github.io/TaxiMeter/privacy.html",
            readStringResource("about_privacy_policy_url")
        )
        assertTrue(
            "AboutScreen must load live privacy policy URL from strings.xml",
            source.contains("R.string.about_privacy_policy_url")
        )
        assertTrue(
            "AboutScreen must keep Rate on Google Play action row",
            source.contains("R.string.about_rate_app")
        )
    }

    private companion object {
        const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
    }
}
