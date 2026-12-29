package com.happypuppy.taximeter.services

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.util.Log
import androidx.annotation.RawRes
import com.happypuppy.taximeter.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Production [MeterSoundPlayer] backed by [SoundPool] with sonification [AudioAttributes] so
 * playback respects system ringer/silent/vibrate state and does not steal media audio focus.
 *
 * Lazily initializes [SoundPool] and decodes raw resources only when sound effects are enabled,
 * keeping cold startup free of audio allocation while sounds are off by default.
 */
@Singleton
class SoundPoolMeterSoundPlayer @Inject constructor(
    @ApplicationContext private val context: Context
) : MeterSoundPlayer {

    private val lock = Any()
    private var soundPool: SoundPool? = null
    private val eventToSoundId = HashMap<MeterSoundEvent, Int>(MeterSoundEvent.entries.size)
    private val loadedSoundIds = HashSet<Int>(MeterSoundEvent.entries.size)
    private var enabled: Boolean = false
    private var released: Boolean = false
    private var hardwareUnavailable: Boolean = false

    override fun setEnabled(enabled: Boolean) {
        synchronized(lock) {
            if (released || hardwareUnavailable) return
            this.enabled = enabled
            if (enabled) {
                ensureLoadedLocked()
            }
        }
    }

    override fun play(event: MeterSoundEvent) {
        val pool: SoundPool
        val soundId: Int
        synchronized(lock) {
            if (released || hardwareUnavailable || !enabled) return
            ensureLoadedLocked()
            pool = soundPool ?: return
            soundId = eventToSoundId[event] ?: return
            if (soundId !in loadedSoundIds) return
        }
        try {
            pool.play(
                soundId,
                PLAYBACK_VOLUME,
                PLAYBACK_VOLUME,
                STREAM_PRIORITY,
                NO_LOOP,
                NORMAL_RATE
            )
        } catch (e: RuntimeException) {
            Log.w(TAG, "Unable to play meter sound event $event", e)
        }
    }

    override fun release() {
        val poolToRelease: SoundPool?
        synchronized(lock) {
            if (released) return
            released = true
            enabled = false
            poolToRelease = soundPool
            soundPool = null
            eventToSoundId.clear()
            loadedSoundIds.clear()
        }
        try {
            poolToRelease?.release()
        } catch (e: RuntimeException) {
            Log.w(TAG, "Unable to release SoundPool", e)
        }
    }

    internal fun loadedSampleCount(): Int = synchronized(lock) { loadedSoundIds.size }

    private fun ensureLoadedLocked() {
        if (soundPool != null || released || hardwareUnavailable) return
        var pool: SoundPool? = null
        try {
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val created = SoundPool.Builder()
                .setMaxStreams(MAX_STREAMS)
                .setAudioAttributes(attributes)
                .build()
            pool = created
            created.setOnLoadCompleteListener { _, sampleId, status ->
                if (status == LOAD_STATUS_OK) {
                    synchronized(lock) {
                        if (!released && soundPool === created) {
                            loadedSoundIds.add(sampleId)
                        }
                    }
                } else {
                    Log.w(TAG, "Failed to load sound sample $sampleId (status=$status)")
                }
            }
            MeterSoundEvent.entries.forEach { event ->
                val sampleId = created.load(context, rawResFor(event), LOAD_PRIORITY)
                if (sampleId != 0) {
                    eventToSoundId[event] = sampleId
                }
            }
            soundPool = created
        } catch (e: RuntimeException) {
            Log.w(TAG, "Audio hardware unavailable; disabling sound effects for this session", e)
            hardwareUnavailable = true
            enabled = false
            runCatching { pool?.release() }
            soundPool = null
            eventToSoundId.clear()
            loadedSoundIds.clear()
        }
    }

    companion object {
        private const val TAG = "MeterSoundPlayer"
        private const val MAX_STREAMS = 4
        private const val LOAD_PRIORITY = 1
        private const val LOAD_STATUS_OK = 0
        private const val PLAYBACK_VOLUME = 1.0f
        private const val STREAM_PRIORITY = 1
        private const val NO_LOOP = 0
        private const val NORMAL_RATE = 1.0f

        @RawRes
        internal fun rawResFor(event: MeterSoundEvent): Int = when (event) {
            MeterSoundEvent.TRIP_START -> R.raw.sfx_trip_start
            MeterSoundEvent.TRIP_RESUME -> R.raw.sfx_trip_resume
            MeterSoundEvent.TRIP_STOP -> R.raw.sfx_trip_stop
            MeterSoundEvent.TRIP_RESET -> R.raw.sfx_trip_reset
            MeterSoundEvent.FARE_TICK -> R.raw.sfx_fare_tick
            MeterSoundEvent.SURCHARGE_ADDED -> R.raw.sfx_surcharge
            MeterSoundEvent.CITY_SWITCH -> R.raw.sfx_city_switch
            MeterSoundEvent.GPS_LOST -> R.raw.sfx_gps_lost
            MeterSoundEvent.GPS_RESTORED -> R.raw.sfx_gps_restored
        }
    }
}
