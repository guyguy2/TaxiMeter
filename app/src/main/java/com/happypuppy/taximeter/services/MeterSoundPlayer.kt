package com.happypuppy.taximeter.services

/** Discrete meter lifecycle and telemetry events with optional short sound cues. */
enum class MeterSoundEvent {
    TRIP_START,
    TRIP_RESUME,
    TRIP_STOP,
    TRIP_RESET,
    FARE_TICK,
    SURCHARGE_ADDED,
    CITY_SWITCH,
    GPS_LOST,
    GPS_RESTORED
}

/**
 * Plays optional, off-by-default sound cues for meter events. Abstracted behind an interface
 * so [TripSessionManager] can be unit-tested on the JVM without Android audio hardware.
 */
interface MeterSoundPlayer {
    fun play(event: MeterSoundEvent)
    fun setEnabled(enabled: Boolean)
    fun release()
}
