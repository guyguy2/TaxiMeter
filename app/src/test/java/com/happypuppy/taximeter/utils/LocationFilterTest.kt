package com.happypuppy.taximeter.utils

import com.happypuppy.taximeter.domain.models.GpsFix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.math.cos
import kotlin.math.PI

class LocationFilterTest {

    private lateinit var filter: LocationFilter

    private val baseLat = 51.5
    private val baseLon = -0.12
    private val baseTime = 1_700_000_000_000L

    // Metres per degree of latitude on the sphere used by the filter.
    private val metersPerDegreeLat = EARTH_RADIUS_METERS * PI / 180.0

    private fun metersPerDegreeLon(atLat: Double) =
        metersPerDegreeLat * cos(Math.toRadians(atLat))

    /** A fix offset from the base point by the given metres north/east. */
    private fun fix(
        northMeters: Double = 0.0,
        eastMeters: Double = 0.0,
        secondsAfterStart: Int = 0,
        accuracy: Float = 5f,
        speed: Float? = null
    ) = GpsFix(
        latitude = baseLat + northMeters / metersPerDegreeLat,
        longitude = baseLon + eastMeters / metersPerDegreeLon(baseLat),
        accuracyMeters = accuracy,
        timestampMs = baseTime + secondsAfterStart * 1000L,
        speedMps = speed
    )

    @Before
    fun setUp() {
        filter = LocationFilter()
    }

    // --- haversine ---

    @Test
    fun haversine_samePoint_isZero() {
        assertEquals(0.0, haversineMeters(baseLat, baseLon, baseLat, baseLon), 1e-9)
    }

    @Test
    fun haversine_oneDegreeOfLatitude_isAbout111Km() {
        val d = haversineMeters(0.0, 0.0, 1.0, 0.0)
        assertEquals(111_195.0, d, 5.0)
    }

    // --- first fix ---

    @Test
    fun firstFix_initializesWithoutAddingDistance() {
        val added = filter.accept(fix())

        assertEquals(0.0, added, 0.0)
        assertEquals(0.0, filter.totalDistanceMeters, 0.0)
        assertTrue(filter.hasAnchor)
    }

    @Test
    fun firstFix_withBadAccuracy_doesNotInitialize() {
        val added = filter.accept(fix(accuracy = 120f))

        assertEquals(0.0, added, 0.0)
        assertTrue(!filter.hasAnchor)
    }

    // --- accuracy ---

    @Test
    fun badAccuracyFix_isDropped() {
        filter.accept(fix(secondsAfterStart = 0))
        // 500 m away but with terrible accuracy: must not count.
        val dropped = filter.accept(fix(northMeters = 500.0, secondsAfterStart = 60, accuracy = 80f))

        assertEquals(0.0, dropped, 0.0)
        assertEquals(0.0, filter.totalDistanceMeters, 0.0)
    }

    @Test
    fun fixAtAccuracyLimit_isAccepted() {
        filter.accept(fix(secondsAfterStart = 0))
        val added = filter.accept(
            fix(northMeters = 300.0, secondsAfterStart = 60, accuracy = MAX_ACCEPTABLE_ACCURACY_METERS)
        )

        assertEquals(300.0, added, 1.0)
    }

    @Test
    fun badAccuracyFix_doesNotMoveAnchor() {
        filter.accept(fix(secondsAfterStart = 0))
        filter.accept(fix(northMeters = 5_000.0, secondsAfterStart = 10, accuracy = 200f))
        val added = filter.accept(fix(northMeters = 100.0, secondsAfterStart = 20))

        // Measured from the original anchor, not from the dropped fix.
        assertEquals(100.0, added, 1.0)
    }

    // --- stationary jitter ---

    @Test
    fun stationaryNoise_withNullSpeed_addsZeroDistance() {
        filter.accept(fix(accuracy = 10f))
        // Deterministic pseudo-random wobble within +/- 3 m on each axis (< 10 m accuracy).
        val wobble = doubleArrayOf(2.1, -1.4, 3.0, -2.7, 0.6, -3.0, 1.8, 2.9, -0.5, -2.2)
        for (i in 1..60) {
            val n = wobble[i % wobble.size]
            val e = wobble[(i * 7) % wobble.size]
            filter.accept(fix(northMeters = n, eastMeters = e, secondsAfterStart = i, accuracy = 10f))
        }

        assertEquals(0.0, filter.totalDistanceMeters, 0.0)
    }

    @Test
    fun unknownAccuracyOfZero_isTreatedAsBadFix() {
        // Location.getAccuracy() returns 0 when the accuracy is unknown.
        val added = filter.accept(fix(accuracy = 0f))

        assertEquals(0.0, added, 0.0)
        assertEquals(false, filter.hasAnchor)
    }

    @Test
    fun nanSpeed_isTreatedAsUnknownSoJitterIsStillIgnored() {
        filter.accept(fix(accuracy = 10f))
        val added = filter.accept(
            fix(northMeters = 3.0, secondsAfterStart = 1, accuracy = 10f, speed = Float.NaN)
        )

        assertEquals(0.0, added, 0.0)
    }

    @Test
    fun stationaryNoise_withZeroSpeed_addsZeroDistance() {
        filter.accept(fix(accuracy = 10f, speed = 0f))
        val wobble = doubleArrayOf(2.1, -1.4, 3.0, -2.7, 0.6, -3.0, 1.8, 2.9, -0.5, -2.2)
        for (i in 1..60) {
            val n = wobble[i % wobble.size]
            val e = wobble[(i * 3) % wobble.size]
            filter.accept(
                fix(northMeters = n, eastMeters = e, secondsAfterStart = i, accuracy = 10f, speed = 0.1f)
            )
        }

        assertEquals(0.0, filter.totalDistanceMeters, 0.0)
    }

    @Test
    fun displacementBelowAccuracy_isCountedWhenSpeedReportsMoving() {
        filter.accept(fix(accuracy = 10f, speed = 8f))
        val added = filter.accept(fix(northMeters = 8.0, secondsAfterStart = 1, accuracy = 10f, speed = 8f))

        assertEquals(8.0, added, 0.5)
    }

    @Test
    fun displacementAboveAccuracy_isCountedEvenWhenSpeedNearZero() {
        filter.accept(fix(accuracy = 5f, speed = 0f))
        // Reported speed is ~0 but the position moved well beyond the accuracy radius.
        val added = filter.accept(fix(northMeters = 100.0, secondsAfterStart = 20, accuracy = 5f, speed = 0f))

        assertEquals(100.0, added, 1.0)
    }

    @Test
    fun slowCreep_isNotLost_onceItExceedsAccuracy() {
        filter.accept(fix(accuracy = 10f))
        var total = 0.0
        // 1 m per second for 30 s: each step is below accuracy, but the anchor stays put so
        // the accumulated displacement is released once it exceeds the accuracy radius.
        for (i in 1..30) {
            total += filter.accept(fix(northMeters = i.toDouble(), secondsAfterStart = i, accuracy = 10f))
        }

        assertTrue("expected most of the creep to be counted, got $total", total >= 10.0)
        assertEquals(total, filter.totalDistanceMeters, 1e-9)
    }

    // --- implausible jumps ---

    @Test
    fun implausibleJump_isDropped() {
        filter.accept(fix(secondsAfterStart = 0))
        // 10 km in one second (10,000 m/s).
        val jump = filter.accept(fix(northMeters = 10_000.0, secondsAfterStart = 1))

        assertEquals(0.0, jump, 0.0)
        assertEquals(0.0, filter.totalDistanceMeters, 0.0)
    }

    @Test
    fun afterAJump_normalFixesAreMeasuredFromLastAcceptedFix() {
        filter.accept(fix(secondsAfterStart = 0))
        filter.accept(fix(northMeters = 10_000.0, secondsAfterStart = 1))
        val added = filter.accept(fix(northMeters = 20.0, secondsAfterStart = 2))

        assertEquals(20.0, added, 0.5)
    }

    @Test
    fun speedJustUnderLimit_isAccepted() {
        filter.accept(fix(secondsAfterStart = 0))
        val metres = MAX_PLAUSIBLE_SPEED_MPS * 10.0 * 0.95
        val added = filter.accept(fix(northMeters = metres, secondsAfterStart = 10))

        assertEquals(metres, added, 1.0)
    }

    @Test
    fun speedJustOverLimit_isDropped() {
        filter.accept(fix(secondsAfterStart = 0))
        val metres = MAX_PLAUSIBLE_SPEED_MPS * 10.0 * 1.05
        val added = filter.accept(fix(northMeters = metres, secondsAfterStart = 10))

        assertEquals(0.0, added, 0.0)
    }

    @Test
    fun nonIncreasingTimestamp_isDropped() {
        filter.accept(fix(secondsAfterStart = 10))
        val sameTime = filter.accept(fix(northMeters = 50.0, secondsAfterStart = 10))
        val earlier = filter.accept(fix(northMeters = 50.0, secondsAfterStart = 5))

        assertEquals(0.0, sameTime, 0.0)
        assertEquals(0.0, earlier, 0.0)
        assertEquals(0.0, filter.totalDistanceMeters, 0.0)
    }

    // --- straight drive ---

    @Test
    fun straightDrive_addsExpectedDistance_withNullSpeed() {
        // 15 m/s due north for 60 s, one fix per second.
        filter.accept(fix(secondsAfterStart = 0))
        for (i in 1..60) {
            filter.accept(fix(northMeters = 15.0 * i, secondsAfterStart = i))
        }

        assertEquals(900.0, filter.totalDistanceMeters, 1.0)
    }

    @Test
    fun straightDrive_addsExpectedDistance_withReportedSpeed() {
        filter.accept(fix(secondsAfterStart = 0, speed = 15f))
        for (i in 1..60) {
            filter.accept(fix(eastMeters = 15.0 * i, secondsAfterStart = i, speed = 15f))
        }

        assertEquals(900.0, filter.totalDistanceMeters, 1.0)
    }

    @Test
    fun straightDrive_withDroppedBadFixInTheMiddle_stillAddsFullDistance() {
        filter.accept(fix(secondsAfterStart = 0))
        for (i in 1..60) {
            val bad = i == 30
            filter.accept(
                fix(
                    northMeters = if (bad) 15.0 * i + 400.0 else 15.0 * i,
                    secondsAfterStart = i,
                    accuracy = if (bad) 150f else 5f
                )
            )
        }

        assertEquals(900.0, filter.totalDistanceMeters, 1.0)
    }

    // --- list helper and reset ---

    @Test
    fun filteredDistanceMeters_matchesStatefulFilter() {
        val fixes = listOf(fix(secondsAfterStart = 0)) +
            (1..10).map { fix(northMeters = 20.0 * it, secondsAfterStart = it) }

        assertEquals(200.0, filteredDistanceMeters(fixes), 0.5)
    }

    @Test
    fun filteredDistanceMeters_emptyAndSingle_areZero() {
        assertEquals(0.0, filteredDistanceMeters(emptyList()), 0.0)
        assertEquals(0.0, filteredDistanceMeters(listOf(fix())), 0.0)
    }

    @Test
    fun reset_clearsTotalAndAnchor() {
        filter.accept(fix(secondsAfterStart = 0))
        filter.accept(fix(northMeters = 100.0, secondsAfterStart = 10))
        filter.reset()

        assertEquals(0.0, filter.totalDistanceMeters, 0.0)
        assertTrue(!filter.hasAnchor)
        // Next fix initializes again rather than measuring from the old anchor.
        assertEquals(0.0, filter.accept(fix(northMeters = 5_000.0, secondsAfterStart = 11)), 0.0)
    }
}
