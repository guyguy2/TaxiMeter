package com.happypuppy.taximeter.fakes

import com.happypuppy.taximeter.services.TripServiceController

class FakeTripServiceController : TripServiceController {
    var startCalls = 0
        private set
    var stopCalls = 0
        private set

    override fun startTracking() {
        startCalls++
    }

    override fun stopTracking() {
        stopCalls++
    }
}
