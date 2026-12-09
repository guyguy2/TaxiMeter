package com.happypuppy.taximeter.domain.models

/** Unit system used by a city's distance rate and speed threshold. */
enum class DistanceUnit {
    MILE,
    KM;

    companion object {
        fun fromStored(value: String?): DistanceUnit = when (value?.uppercase()) {
            "MILE" -> MILE
            else -> KM
        }
    }
}
