package com.drcmind.cleaapp.ui.menstrual

import com.drcmind.cleaapp.domain.model.AuthResult
import com.drcmind.cleaapp.domain.model.CalendarDay
import com.drcmind.cleaapp.domain.model.CalendarDayType
import com.drcmind.cleaapp.domain.model.CycleDay
import com.drcmind.cleaapp.domain.model.MenstrualCycle
import com.drcmind.cleaapp.domain.model.MenstrualDashboard
import com.drcmind.cleaapp.domain.model.MenstrualStats
import com.drcmind.cleaapp.domain.model.Prediction
import com.drcmind.cleaapp.domain.model.Symptom
import com.drcmind.cleaapp.domain.model.User
import com.drcmind.cleaapp.domain.repository.AuthRepository
import com.drcmind.cleaapp.domain.repository.MenstrualRepository

/**
 * Doublures minimales pour tester la navigation du calendrier (#11) sans
 * Android, Room ni réseau.
 */
class FakeMenstrualRepository : MenstrualRepository {

    var calendarHandler: (String) -> Result<List<CalendarDay>> = { Result.success(emptyList()) }
    var dashboardResult: Result<MenstrualDashboard> = Result.success(
        MenstrualDashboard(
            activeCycle = null,
            predictions = null,
            stats = MenstrualStats(0, 28, 5, 0)
        )
    )
    val requestedMonths = mutableListOf<String>()
    val updatedCycleIds = mutableListOf<String>()
    val deletedCycleIds = mutableListOf<String>()
    val createdStartDates = mutableListOf<String>()

    var cyclesHandler: () -> Result<List<MenstrualCycle>> = { Result.success(emptyList()) }
    var cycleHandler: (String) -> Result<MenstrualCycle> =
        { Result.failure(UnsupportedOperationException("Non utilisé")) }
    var createCycleHandler: (String, String?) -> Result<MenstrualCycle> =
        { _, _ -> Result.failure(UnsupportedOperationException("Non utilisé")) }
    var updateCycleHandler: (
        id: String,
        startDate: String?,
        endDate: String?,
        cycleLength: Int?,
        periodLength: Int?,
        status: String?,
        notes: String?
    ) -> Result<MenstrualCycle> =
        { _, _, _, _, _, _, _ -> Result.failure(UnsupportedOperationException("Non utilisé")) }
    var deleteCycleHandler: (String) -> Result<Unit> =
        { Result.failure(UnsupportedOperationException("Non utilisé")) }

    override suspend fun getCalendar(month: String): Result<List<CalendarDay>> {
        requestedMonths += month
        return calendarHandler(month)
    }

    override suspend fun getDashboard(): Result<MenstrualDashboard> = dashboardResult
    override suspend fun getSymptoms(): Result<List<Symptom>> = Result.success(emptyList())
    override suspend fun getPredictions(): Result<Prediction> =
        Result.failure(UnsupportedOperationException("Non utilisé"))

    override suspend fun getCycles(): Result<List<MenstrualCycle>> = cyclesHandler()

    override suspend fun createCycle(startDate: String, notes: String?): Result<MenstrualCycle> {
        createdStartDates += startDate
        return createCycleHandler(startDate, notes)
    }

    override suspend fun getCycle(id: String): Result<MenstrualCycle> = cycleHandler(id)

    override suspend fun updateCycle(
        id: String,
        startDate: String?,
        endDate: String?,
        cycleLength: Int?,
        periodLength: Int?,
        status: String?,
        notes: String?
    ): Result<MenstrualCycle> {
        updatedCycleIds += id
        return updateCycleHandler(id, startDate, endDate, cycleLength, periodLength, status, notes)
    }

    override suspend fun deleteCycle(id: String): Result<Unit> {
        deletedCycleIds += id
        return deleteCycleHandler(id)
    }

    override suspend fun completeCycle(
        id: String,
        endDate: String,
        cycleLength: Int,
        periodLength: Int
    ): Result<MenstrualCycle> = Result.failure(UnsupportedOperationException("Non utilisé"))

    override suspend fun getCycleDays(cycleId: String): Result<List<CycleDay>> =
        Result.failure(UnsupportedOperationException("Non utilisé"))

    override suspend fun addCycleDay(
        cycleId: String,
        date: String,
        flow: String,
        painLevel: Int?,
        mood: String?,
        temperature: Float?,
        weight: Float?,
        medications: String?,
        notes: String?,
        symptomIds: List<String>?
    ): Result<CycleDay> = Result.failure(UnsupportedOperationException("Non utilisé"))

    override suspend fun updateCycleDay(
        cycleId: String,
        dayId: String,
        flow: String?,
        painLevel: Int?,
        mood: String?,
        temperature: Float?,
        weight: Float?,
        medications: String?,
        notes: String?
    ): Result<CycleDay> = Result.failure(UnsupportedOperationException("Non utilisé"))

    override suspend fun deleteCycleDay(cycleId: String, dayId: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("Non utilisé"))

    override suspend fun attachSymptomsToDay(
        cycleId: String,
        dayId: String,
        symptoms: List<Pair<String, Int>>
    ): Result<Unit> = Result.failure(UnsupportedOperationException("Non utilisé"))
}

class FakeAuthRepository : AuthRepository {

    override suspend fun getUser(): AuthResult<User> =
        AuthResult.Success(User(name = "Amina", email = "amina@clea.test"))

    override suspend fun login(email: String, password: String): AuthResult<Unit> =
        AuthResult.Success(Unit)

    override suspend fun register(
        name: String,
        email: String,
        password: String,
        passwordConfirmation: String
    ): AuthResult<Unit> = AuthResult.Success(Unit)

    override suspend fun logout(): AuthResult<Unit> = AuthResult.Success(Unit)

    override suspend fun updateProfile(name: String, email: String): AuthResult<Unit> =
        AuthResult.Success(Unit)

    override suspend fun updatePassword(
        currentPassword: String,
        newPassword: String,
        newPasswordConfirmation: String
    ): AuthResult<Unit> = AuthResult.Success(Unit)

    override suspend fun isLoggedIn(): Boolean = true
}

fun calendarDay(date: String, type: CalendarDayType = CalendarDayType.NEUTRAL) =
    CalendarDay(
        date = date,
        type = type,
        isPeriod = type == CalendarDayType.ACTUAL_PERIOD ||
            type == CalendarDayType.PREDICTED_PERIOD,
        isFertile = type == CalendarDayType.FERTILE || type == CalendarDayType.OVULATION,
        isOvulation = type == CalendarDayType.OVULATION
    )
