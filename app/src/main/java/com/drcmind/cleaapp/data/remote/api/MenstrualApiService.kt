package com.drcmind.cleaapp.data.remote.api

import com.drcmind.cleaapp.data.remote.ApiErrorMapper
import com.drcmind.cleaapp.data.remote.ApiException
import com.drcmind.cleaapp.data.remote.dto.*
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*

/**
 * Endpoints du cycle menstruel.
 *
 * Chaque réponse est validée avant décodage (#14/#31) : sans cela, un 401
 * Laravel (`{"message":"Unauthenticated."}`) se désérialisait en dashboard vide
 * et un 500 devenait « aucune donnée » au lieu d'une erreur explicite.
 */
class MenstrualApiService(private val client: HttpClient) {

    // --- Cycles ---
    suspend fun getCycles(): List<CycleDto> = client.get("api/cycles").bodyOrThrow()

    suspend fun createCycle(
        startDate: String,
        notes: String?,
        idempotencyKey: String? = null
    ): CycleDto = client.post("api/cycles") {
        contentType(ContentType.Application.Json)
        idempotencyKey?.let { header("Idempotency-Key", it) }
        setBody(CreateCycleRequestDto(startDate = startDate, notes = notes))
    }.bodyOrThrow()

    suspend fun getCycle(id: String): CycleDto = client.get("api/cycles/$id").bodyOrThrow()

    suspend fun updateCycle(id: String, request: UpdateCycleRequestDto): CycleDto = client.put("api/cycles/$id") {
        contentType(ContentType.Application.Json)
        setBody(request)
    }.bodyOrThrow()

    suspend fun deleteCycle(id: String): HttpResponse = client.delete("api/cycles/$id").ensureSuccess()

    /** Envoie des entiers (et non des chaînes) pour `cycle_length` / `period_length`. */
    suspend fun completeCycle(id: String, endDate: String, cycleLength: Int, periodLength: Int): CycleDto =
        client.post("api/cycles/$id/complete") {
            contentType(ContentType.Application.Json)
            setBody(CompleteCycleRequestDto(
                endDate = endDate,
                cycleLength = cycleLength,
                periodLength = periodLength
            ))
        }.bodyOrThrow()

    // --- Cycle Days ---
    suspend fun getCycleDays(cycleId: String): List<CycleDayDto> =
        client.get("api/cycles/$cycleId/days").bodyOrThrow()

    suspend fun addCycleDay(
        cycleId: String,
        request: CycleDayRequestDto,
        idempotencyKey: String? = null
    ): CycleDayDto =
        client.post("api/cycles/$cycleId/days") {
            contentType(ContentType.Application.Json)
            idempotencyKey?.let { header("Idempotency-Key", it) }
            setBody(request)
        }.bodyOrThrow()

    suspend fun updateCycleDay(cycleId: String, dayId: String, request: CycleDayRequestDto): CycleDayDto =
        client.put("api/cycles/$cycleId/days/$dayId") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.bodyOrThrow()

    suspend fun deleteCycleDay(cycleId: String, dayId: String): HttpResponse =
        client.delete("api/cycles/$cycleId/days/$dayId").ensureSuccess()

    suspend fun attachSymptomsToDay(
        cycleId: String,
        dayId: String,
        symptoms: List<Pair<String, Int>>
    ): HttpResponse =
        client.post("api/cycles/$cycleId/days/$dayId/symptoms") {
            contentType(ContentType.Application.Json)
            setBody(AttachSymptomsRequestDto(
                symptoms = symptoms.map { SymptomSeverityDto(id = it.first, severity = it.second) }
            ))
        }.ensureSuccess()

    // --- Symptoms ---
    suspend fun getSymptoms(): List<SymptomDto> = client.get("api/symptoms").bodyOrThrow()

    // --- Predictions ---
    suspend fun getPredictions(): PredictionDto = client.get("api/predictions").bodyOrThrow()

    // --- Calendar (#11) ---
    suspend fun getCalendar(month: String): CalendarDto =
        client.get("api/calendar") {
            parameter("month", month)
            parameter("months", 1)
            parameter("cycles", 6)
        }.bodyOrThrow()

    // --- Dashboard ---
    suspend fun getDashboard(): DashboardDto = client.get("api/dashboard/cycle").bodyOrThrow()

    private suspend inline fun <reified T> HttpResponse.bodyOrThrow(): T {
        ensureSuccess()
        return body()
    }

    private suspend fun HttpResponse.ensureSuccess(): HttpResponse {
        if (!status.isSuccess()) {
            val rawBody = runCatching { bodyAsText() }.getOrDefault("")
            throw ApiException(ApiErrorMapper.fromResponse(status, rawBody))
        }
        return this
    }
}
