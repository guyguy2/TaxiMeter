package com.happypuppy.taximeter.data.database

import androidx.room.TypeConverter
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.SurchargeType

class TaxiMeterTypeConverters {

    @TypeConverter
    fun fromDistanceUnit(unit: DistanceUnit): String = unit.name

    @TypeConverter
    fun toDistanceUnit(value: String?): DistanceUnit = DistanceUnit.fromStored(value)

    @TypeConverter
    fun fromSurchargeType(type: SurchargeType): String = type.name

    @TypeConverter
    fun toSurchargeType(value: String?): SurchargeType = SurchargeType.fromStored(value)
}
