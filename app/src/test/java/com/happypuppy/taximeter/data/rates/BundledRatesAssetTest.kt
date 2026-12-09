package com.happypuppy.taximeter.data.rates

import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.SurchargeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BundledRatesAssetTest {

    private fun readBundledJson(): String {
        val candidates = listOf(
            File("src/main/assets/rates/cities.json"),
            File("app/src/main/assets/rates/cities.json")
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate assets/rates/cities.json from ${File(".").absolutePath}")
        return file.readText()
    }

    @Test
    fun `bundled cities json parses cleanly and contains all 13 verified cities`() {
        val dataset = BundledRatesParser.parse(readBundledJson())

        assertEquals(1, dataset.dataVersion)
        assertEquals("2026-12-08", dataset.verifiedOn)
        assertEquals(13, dataset.cities.size)
        assertEquals(
            dataset.cities.size,
            dataset.cities.map { "${it.cityName}|${it.countryCode}" }.distinct().size
        )

        dataset.cities.forEach { city ->
            assertTrue("${city.cityName} must have valid latitude", city.latitude in -90.0..90.0 && city.latitude != 0.0)
            assertTrue("${city.cityName} must have valid longitude", city.longitude in -180.0..180.0 && city.longitude != 0.0)
            assertTrue("${city.cityName} baseFare > 0", city.baseFare > 0.0)
            assertTrue("${city.cityName} minimumFare >= baseFare", city.minimumFare >= city.baseFare)
            assertTrue("${city.cityName} perMinuteWait > 0", city.perMinuteWait > 0.0)
            assertTrue("${city.cityName} speedThreshold > 0", city.speedThreshold > 0.0)
            assertTrue("${city.cityName} includedInitialDistanceMeters >= 0", city.includedInitialDistanceMeters >= 0.0)
            assertTrue("${city.cityName} sourceUrl must be https", city.sourceUrl.startsWith("https://"))
            assertTrue("${city.cityName} verifiedOn must be YYYY-MM-DD", Regex("""\d{4}-\d{2}-\d{2}""").matches(city.verifiedOn))
            assertTrue(city.distanceUnit in setOf(DistanceUnit.MILE, DistanceUnit.KM))
            city.surcharges.forEach { surcharge ->
                assertTrue(surcharge.name.isNotBlank())
                assertTrue(surcharge.value > 0.0)
                assertTrue(surcharge.type in setOf(SurchargeType.FIXED, SurchargeType.PERCENTAGE))
            }
        }

        val tokyo = dataset.cities.single { it.cityName == "Tokyo" }
        assertEquals(1000.0, tokyo.includedInitialDistanceMeters, 0.001)
        assertEquals(DistanceUnit.KM, tokyo.distanceUnit)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `parser rejects dataset with invalid dataVersion`() {
        BundledRatesParser.parse("""{"dataVersion": 0, "verifiedOn": "2026-12-08", "cities": []}""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `parser rejects negative fare rates`() {
        BundledRatesParser.parse(
            """
            {
              "dataVersion": 1,
              "verifiedOn": "2026-12-08",
              "cities": [{
                "cityName": "Test",
                "countryCode": "US",
                "latitude": 40.0,
                "longitude": -74.0,
                "currency": "$",
                "baseFare": -1.0,
                "perMileRate": 2.0,
                "perKmRate": 1.2,
                "perMinuteWait": 0.5,
                "minimumFare": 3.0,
                "distanceUnit": "MILE",
                "speedThreshold": 12.0,
                "sourceUrl": "https://example.com",
                "verifiedOn": "2026-12-08"
              }]
            }
            """.trimIndent()
        )
    }
}
