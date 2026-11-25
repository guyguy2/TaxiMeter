package com.happypuppy.taximeter.utils

import com.happypuppy.taximeter.domain.models.GpsFix
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Fixes reporting an accuracy radius worse than this are discarded. */
const val MAX_ACCEPTABLE_ACCURACY_METERS = 50f

/**
 * Below this speed a device is treated as stationary, so displacement smaller than the
 * fix accuracy is attributed to GPS jitter rather than movement.
 */
const val STATIONARY_SPEED_MPS = 0.5f

/** Implied speed between consecutive accepted fixes above this is a GPS glitch (about 252 km/h). */
const val MAX_PLAUSIBLE_SPEED_MPS = 70.0

/**
 * After this many consecutive implausible fixes that agree with each other, the new position is
 * taken as the anchor (a real relocation, e.g. a long tunnel or a stale anchor) instead of
 * being dropped forever.
 */
const val REANCHOR_AFTER_CONSECUTIVE_REJECTS = 3

/** Mean Earth radius used by the haversine formula. */
const val EARTH_RADIUS_METERS = 6_371_000.0

/**
 * Great-circle distance in meters. Differs from android.location.Location.distanceBetween
 * (WGS84 ellipsoid) by well under 1 percent, which is negligible at taxi-trip scale.
 */
fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val phi1 = Math.toRadians(lat1)
    val phi2 = Math.toRadians(lat2)
    val dPhi = Math.toRadians(lat2 - lat1)
    val dLambda = Math.toRadians(lon2 - lon1)
    val a = sin(dPhi / 2) * sin(dPhi / 2) +
        cos(phi1) * cos(phi2) * sin(dLambda / 2) * sin(dLambda / 2)
    return 2 * EARTH_RADIUS_METERS * asin(min(1.0, sqrt(a)))
}

/** True when the fix reports a usable accuracy radius (0 means unknown, NaN is invalid). */
fun GpsFix.hasAcceptableAccuracy(): Boolean =
    !accuracyMeters.isNaN() && accuracyMeters > 0f && accuracyMeters <= MAX_ACCEPTABLE_ACCURACY_METERS

/**
 * Stateful filter that turns a stream of GPS fixes into accepted distance increments.
 *
 * A fix is dropped (contributes 0 and leaves the anchor untouched) when it:
 * 1. has an accuracy worse than [MAX_ACCEPTABLE_ACCURACY_METERS] (or NaN),
 * 2. has a timestamp not after the anchor's,
 * 3. implies a speed above [MAX_PLAUSIBLE_SPEED_MPS] since the anchor (but see below), or
 * 4. is displaced less than its own accuracy from the anchor while the device is stationary
 *    (reported speed below [STATIONARY_SPEED_MPS], or no speed reported).
 *
 * Because the anchor only moves on accepted fixes, slow genuine movement is not lost: it
 * accumulates until the displacement from the anchor exceeds the accuracy radius. A bad
 * anchor self-heals, since the implied speed to later fixes falls as time passes.
 *
 * Implausible fixes are only dropped while they stay isolated: after
 * [REANCHOR_AFTER_CONSECUTIVE_REJECTS] consecutive implausible fixes that each follow plausibly
 * from the previous one, the position is taken as a genuine relocation and becomes the anchor
 * without adding the jump distance.
 *
 * Not thread safe.
 */
class LocationFilter {

    private var anchor: GpsFix? = null

    /** Last implausible fix and how many mutually consistent implausible fixes ended in it. */
    private var pendingJump: GpsFix? = null
    private var pendingJumpCount = 0

    /** Sum of all accepted increments since construction or the last [reset]. */
    var totalDistanceMeters: Double = 0.0
        private set

    /** True once a first acceptable fix has been seen. */
    val hasAnchor: Boolean get() = anchor != null

    /** The last accepted position (the fix distance is currently measured from), or null. */
    val anchorFix: GpsFix? get() = anchor

    /** Feeds one fix and returns the distance in meters it adds (0.0 if dropped or first). */
    fun accept(fix: GpsFix): Double {
        // Location.getAccuracy() returns 0 when the accuracy is unknown, so 0 is not a perfect fix.
        if (!fix.hasAcceptableAccuracy()) return 0.0
        val previous = anchor
        if (previous == null) {
            anchor = fix
            return 0.0
        }

        val elapsedSeconds = (fix.timestampMs - previous.timestampMs) / 1000.0
        if (elapsedSeconds <= 0.0) return 0.0

        val distance = haversineMeters(
            previous.latitude, previous.longitude, fix.latitude, fix.longitude
        )
        if (distance / elapsedSeconds > MAX_PLAUSIBLE_SPEED_MPS) {
            if (noteImplausible(fix)) {
                anchor = fix
                clearPendingJump()
            }
            return 0.0
        }
        clearPendingJump()

        val stationary = fix.speedMps?.takeUnless { it.isNaN() || it < 0f }
            ?.let { it < STATIONARY_SPEED_MPS } ?: true
        if (stationary && distance < fix.accuracyMeters) return 0.0

        anchor = fix
        totalDistanceMeters += distance
        return distance
    }

    /** Records an implausible fix; true once enough consistent ones have piled up to re-anchor. */
    private fun noteImplausible(fix: GpsFix): Boolean {
        val pending = pendingJump
        val agrees = pending != null && run {
            val seconds = (fix.timestampMs - pending.timestampMs) / 1000.0
            seconds > 0.0 && haversineMeters(
                pending.latitude, pending.longitude, fix.latitude, fix.longitude
            ) / seconds <= MAX_PLAUSIBLE_SPEED_MPS
        }
        pendingJumpCount = if (agrees) pendingJumpCount + 1 else 1
        pendingJump = fix
        return pendingJumpCount >= REANCHOR_AFTER_CONSECUTIVE_REJECTS
    }

    private fun clearPendingJump() {
        pendingJump = null
        pendingJumpCount = 0
    }

    fun reset() {
        anchor = null
        clearPendingJump()
        totalDistanceMeters = 0.0
    }
}

/** Total accepted distance in meters for a chronologically ordered sequence of fixes. */
fun filteredDistanceMeters(fixes: List<GpsFix>): Double {
    val filter = LocationFilter()
    fixes.forEach { filter.accept(it) }
    return filter.totalDistanceMeters
}
