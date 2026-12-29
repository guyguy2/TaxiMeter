package com.happypuppy.taximeter.fakes

import com.happypuppy.taximeter.services.MeterSoundEvent
import com.happypuppy.taximeter.services.MeterSoundPlayer

/** Recording test double for [MeterSoundPlayer] used in JVM unit tests. */
class FakeMeterSoundPlayer : MeterSoundPlayer {
    val playedEvents = mutableListOf<MeterSoundEvent>()
    val enabledHistory = mutableListOf<Boolean>()
    var isEnabled: Boolean = false
        private set
    var releaseCalls: Int = 0
        private set

    override fun play(event: MeterSoundEvent) {
        playedEvents.add(event)
    }

    override fun setEnabled(enabled: Boolean) {
        isEnabled = enabled
        enabledHistory.add(enabled)
    }

    override fun release() {
        releaseCalls++
    }

    fun clearEvents() {
        playedEvents.clear()
    }
}
