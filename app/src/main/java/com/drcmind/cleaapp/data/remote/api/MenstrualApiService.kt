package com.drcmind.cleaapp.data.remote.api

import com.drcmind.cleaapp.data.remote.dto.*
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.client.statement.HttpResponse
import io.ktor.http.*

class MenstrualApiService(private val client: HttpClient) {

    // --- Cycles ---
    suspend fun getCycles(): List<CycleDto> = client.get("api/cycles").body()

    suspend fun createCycle(startDate: String, notes: String?): CycleDto = client.post("api/cycles") {
        contentType(ContentType.Application.Json)
        setBody(CreateCycleRequestDto(startDate = startDate, notes = notes))
    }.body()

    suspend fun getCycle(id: String): CycleDto = client.get("api/cycles/$id").body()

    suspend fun updateCycle(id: String, request: UpdateCycleRequestDto): CycleDto = client.put("api/cycles/$id") {
        contentType(ContentType.Application.Json)
        setBody(request)
    }.body()

    suspend fun deleteCycle(id: String): HttpResponse = client.delete("api/cycles/$id")

    /** Envoie des entiers (et non des chaînes) pour `cycle_length` / `period_length`. */
    suspend fun completeCycle(id: String, endDate: String, cycleLength: Int, periodLength: Int): CycleDto =
        client.post("api/cycles/$id/complete") {
            contentType(ContentType.Application.Json)
            setBody(CompleteCycleRequestDto(
                endDate = endDate,
                cycleLength = cycleLength,
                periodLength = periodLength
            ))
        }.body()

    // --- Cycle Days ---
    suspend fun getCycleDays(cycleId: String): List<CycleDayDto> = client.get("api/cycles/$cycleId/days").body()

    suspend fun addCycleDay(cycleId: String, request: CycleDayRequestDto): CycleDayDto =
        client.post("api/cycles/$cycleId/days") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    suspend fun updateCycleDay(cycleId: String, dayId: String, request: CycleDayRequestDto): CycleDayDto =
        client.put("api/cycles/$cycleId/days/$dayId") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    suspend fun deleteCycleDay(cycleId: String, dayId: String): HttpResponse = client.delete("api/cycles/$cycleId/days/$dayId")

    suspend fun attachSymptomsToDay(cycleId: String, dayId: String, symptoms: List<Pair<String, Int>>): HttpResponse =
        client.post("api/cycles/$cycleId/days/$dayId/symptoms") {
            contentType(ContentType.Application.Json)
            setBody(AttachSymptomsRequestDto(
                symptoms = symptoms.map { SymptomSeverityDto(id = it.first, severity = it.second) }
            ))
        }

    // --- Symptoms ---
    suspend fun getSymptoms(): List<SymptomDto> = client.get("api/symptoms").body()

    // --- Predictions ---
    suspend fun getPredictions(): PredictionDto = client.get("api/predictions").body()

    // --- Dashboard ---
    suspend fun getDashboard(): DashboardDto = client.get("api/dashboard/cycle").body()
}
