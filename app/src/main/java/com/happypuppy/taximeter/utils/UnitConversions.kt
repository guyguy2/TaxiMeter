package com.happypuppy.taximeter.utils

/** Physical unit conversion constants and helpers shared by fare, speed, and display code. */
object UnitConversions {
    /** Meters in one international mile (rounded to the precision the app has always used). */
    const val METERS_PER_MILE = 1609.34

    /** Kilometers per hour in one meter per second. */
    const val KMH_PER_MS = 3.6

    /** Meters per second in one mile per hour. */
    const val MS_PER_MPH = 0.44704

    fun metersToMiles(meters: Double): Double = meters / METERS_PER_MILE

    fun kmhToMs(kmh: Double): Double = kmh / KMH_PER_MS

    fun mphToMs(mph: Double): Double = mph * MS_PER_MPH
}
