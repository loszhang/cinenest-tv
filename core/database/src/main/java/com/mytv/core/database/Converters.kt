package com.mytv.core.database

import androidx.room.TypeConverter
import com.mytv.core.model.MediaType

class Converters {
    @TypeConverter
    fun mediaTypeToString(type: MediaType): String = type.name

    @TypeConverter
    fun stringToMediaType(value: String): MediaType = MediaType.valueOf(value)
}
