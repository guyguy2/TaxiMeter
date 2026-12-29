package com.happypuppy.taximeter.presentation.rates

import android.content.ActivityNotFoundException
import org.junit.Assert.assertEquals
import org.junit.Test

class RatesUrlLauncherTest {

    @Test
    fun openUrlSafely_launchesTrimmedHttpAndHttpsUrls() {
        val launched = mutableListOf<String>()
        var errorCount = 0

        openUrlSafely(
            url = "  https://www.nyc.gov/site/tlc/passengers/taxi-fare.page  ",
            launchUri = { uri -> launched.add(uri) },
            onError = { errorCount++ }
        )
        openUrlSafely(
            url = "http://example.com/rates",
            launchUri = { uri -> launched.add(uri) },
            onError = { errorCount++ }
        )

        assertEquals(
            listOf(
                "https://www.nyc.gov/site/tlc/passengers/taxi-fare.page",
                "http://example.com/rates"
            ),
            launched
        )
        assertEquals(0, errorCount)
    }

    @Test
    fun openUrlSafely_ignoresUnsupportedSchemesWithoutLaunchingOrShowingError() {
        val launched = mutableListOf<String>()
        var errorCount = 0

        openUrlSafely(
            url = "javascript:alert(1)",
            launchUri = { uri -> launched.add(uri) },
            onError = { errorCount++ }
        )
        openUrlSafely(
            url = "file:///etc/passwd",
            launchUri = { uri -> launched.add(uri) },
            onError = { errorCount++ }
        )

        assertEquals(emptyList<String>(), launched)
        assertEquals(0, errorCount)
    }

    @Test
    fun openUrlSafely_invokesOnErrorWhenNoBrowserAvailable() {
        val launched = mutableListOf<String>()
        var errorCount = 0

        openUrlSafely(
            url = "https://www.nyc.gov/site/tlc/passengers/taxi-fare.page",
            launchUri = { uri ->
                launched.add(uri)
                throw ActivityNotFoundException()
            },
            onError = { errorCount++ }
        )

        assertEquals(listOf("https://www.nyc.gov/site/tlc/passengers/taxi-fare.page"), launched)
        assertEquals(1, errorCount)
    }
}
