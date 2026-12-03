package com.happypuppy.taximeter.ui.theme

import androidx.compose.ui.graphics.toArgb
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SplashThemeGuardTest {

    private fun resolveAppPath(relativePath: String): File {
        val direct = File(relativePath)
        return if (direct.exists()) direct else File("app/$relativePath")
    }

    private fun parseColorHex(relativePath: String, name: String): Int {
        val file = resolveAppPath(relativePath)
        assertTrue("Missing ${file.path}", file.isFile)
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("color")
        for (i in 0 until nodes.length) {
            val node = nodes.item(i)
            if (node.attributes.getNamedItem("name").nodeValue == name) {
                val hex = node.textContent.trim().removePrefix("#")
                val argbHex = if (hex.length == 6) "FF$hex" else hex
                return argbHex.toLong(16).toInt()
            }
        }
        error("Color $name not found in ${file.path}")
    }

    @Test
    fun splashBackgroundColor_matchesMeterBackground() {
        assertEquals(
            MeterBackground.toArgb(),
            parseColorHex("src/main/res/values/colors.xml", "splash_background"),
        )
    }

    @Test
    fun startingTheme_setsSplashBackgroundIconBrandingAndPostSplashTheme() {
        val themes = resolveAppPath("src/main/res/values/themes.xml").readText()
        assertTrue("Theme.TaxiMeter must use dark Material.NoActionBar parent", "android:Theme.Material.NoActionBar" in themes)
        assertTrue("Theme.TaxiMeter must set windowBackground", "android:windowBackground" in themes)
        assertTrue("Theme.TaxiMeter.Starting missing in values/themes.xml", "Theme.TaxiMeter.Starting" in themes)
        assertTrue("parent Theme.SplashScreen missing", "Theme.SplashScreen" in themes)
        assertTrue("windowSplashScreenBackground missing", "windowSplashScreenBackground" in themes)
        assertTrue("windowSplashScreenAnimatedIcon missing", "@drawable/ic_launcher_foreground" in themes)
        assertTrue("windowSplashScreenBrandingImage missing", "android:windowSplashScreenBrandingImage" in themes)
        assertTrue("Branding image drawable reference missing", "@drawable/splash_branding_happy_puppy" in themes)
        assertTrue("postSplashScreenTheme missing", "@style/Theme.TaxiMeter" in themes)
    }

    @Test
    fun manifest_wiresMainActivityToThemeTaxiMeterStarting() {
        val manifest = resolveAppPath("src/main/AndroidManifest.xml").readText()
        assertTrue("Application must use Theme.TaxiMeter", "android:theme=\"@style/Theme.TaxiMeter\"" in manifest)
        assertTrue("MainActivity must use Theme.TaxiMeter.Starting", "android:theme=\"@style/Theme.TaxiMeter.Starting\"" in manifest)
    }

    @Test
    fun brandingWebpAsset_existsInDrawableXxxhdpiOnly() {
        val xxxhdpiWebp = resolveAppPath("src/main/res/drawable-xxxhdpi/splash_branding_happy_puppy.webp")
        val nodpiWebp = resolveAppPath("src/main/res/drawable-nodpi/splash_branding_happy_puppy.webp")

        assertTrue("Missing xxxhdpi branding WebP", xxxhdpiWebp.isFile && xxxhdpiWebp.length() > 0)
        assertFalse("Splash branding WebP must not live in drawable-nodpi", nodpiWebp.exists())
    }
}
