package com.happypuppy.taximeter.data.database.entities

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ActiveTripSnapshotTest {

    @Test
    fun `encodeSurchargeIds deduplicates and sorts ids`() {
        val encoded = ActiveTripSnapshot.encodeSurchargeIds(listOf(5, 2, 5, 1))
        assertEquals("1,2,5", encoded)
    }

    @Test
    fun `parsedLatchedSurchargeIds parses valid ids and ignores blanks or malformed tokens`() {
        val snapshot = ActiveTripSnapshot(
            cityId = 1,
            startTimeMs = 1_000L,
            lastUpdatedMs = 2_000L,
            elapsedMillis = 1_000L,
            totalDistanceMeters = 100.0,
            distanceFare = 1.0,
            waitingFare = 0.0,
            lastDistanceMeters = 100.0,
            lastElapsedMillis = 1_000L,
            latchedSurchargeIds = " 3, bad, 1, , 3 "
        )

        assertEquals(setOf(1, 3), snapshot.parsedLatchedSurchargeIds())
    }

    @Test
    fun `parsedLatchedSurchargeIds returns empty set for empty string`() {
        val snapshot = ActiveTripSnapshot(
            cityId = 1,
            startTimeMs = 0L,
            lastUpdatedMs = 0L,
            elapsedMillis = 0L,
            totalDistanceMeters = 0.0,
            distanceFare = 0.0,
            waitingFare = 0.0,
            lastDistanceMeters = 0.0,
            lastElapsedMillis = 0L,
            latchedSurchargeIds = ""
        )

        assertTrue(snapshot.parsedLatchedSurchargeIds().isEmpty())
    }
}
