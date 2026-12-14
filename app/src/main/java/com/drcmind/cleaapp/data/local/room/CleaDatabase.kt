package com.drcmind.cleaapp.data.local.room

import androidx.room.Database
import androidx.room.RoomDatabase
import com.drcmind.cleaapp.data.local.room.dao.MenstrualDao
import com.drcmind.cleaapp.data.local.room.entity.*

@Database(
    entities = [
        CycleEntity::class,
        DayEntity::class,
        SymptomEntity::class,
        DaySymptomCrossRef::class,
        PredictionEntity::class,
        CalendarDayEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class CleaDatabase : RoomDatabase() {
    abstract val menstrualDao: MenstrualDao
}
