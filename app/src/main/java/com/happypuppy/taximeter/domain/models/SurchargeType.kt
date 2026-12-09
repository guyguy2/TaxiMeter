package com.happypuppy.taximeter.domain.models

/** Whether a surcharge adds a fixed currency amount or a percentage of the fare subtotal. */
enum class SurchargeType {
    FIXED,
    PERCENTAGE;

    companion object {
        fun fromStored(value: String?): SurchargeType = when (value?.uppercase()) {
            "PERCENTAGE" -> PERCENTAGE
            else -> FIXED
        }
    }
}
