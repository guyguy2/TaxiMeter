package com.happypuppy.taximeter.domain.models

/** Domain model for a city surcharge rule (fixed or percentage, optional time/day window). */
data class SurchargeRule(
    val id: Int = 0,
    val cityId: Int,
    val name: String,
    val type: SurchargeType,
    val value: Double,
    val startTime: String? = null,
    val endTime: String? = null,
    val daysOfWeek: String? = null,
    val isActive: Boolean = true
)
