package com.drcmind.cleaapp.data.remote

import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.IOException
import java.net.UnknownHostException

/** Nature d'un échec réseau/API, pour adapter le ton du message affiché. */
enum class ApiErrorKind {
    NETWORK,
    TIMEOUT,
    UNAUTHORIZED,
    FORBIDDEN,
    NOT_FOUND,
    VALIDATION,
    RATE_LIMITED,
    SERVER,
    UNEXPECTED
}

/**
 * Erreur API déjà traduite en message utilisateur.
 *
 * Aucun message technique (nom d'exception, URL, corps brut) ne doit
 * traverser cette classe : les ViewModels affichent directement [message].
 */
data class ApiError(
    val message: String,
    val kind: ApiErrorKind,
    val fieldErrors: Map<String, List<String>> = emptyMap(),
    val httpStatus: Int? = null
)

/**
 * Convertit une réponse HTTP ou une exception Ktor en message compréhensible.
 *
 * Centraliser ce mapping évite deux dérives : afficher `e.message` (fuite de
 * détails techniques, parfois d'une URL ou d'un identifiant) et traiter
 * différemment les 401/422/429/5xx selon l'écran.
 */
object ApiErrorMapper {

    private const val SESSION_EXPIRED =
        "Votre session a expiré. Veuillez vous reconnecter."
    private const val FORBIDDEN =
        "Vous n'avez pas accès à cette action."
    private const val NOT_FOUND =
        "Le contenu demandé est introuvable."
    private const val VALIDATION_FALLBACK =
        "Certaines informations sont invalides. Vérifiez votre saisie."
    private const val RATE_LIMITED =
        "Trop de tentatives. Réessayez dans quelques minutes."
    private const val SERVER_ERROR =
        "Le serveur est momentanément indisponible. Réessayez dans un instant."
    private const val NETWORK_ERROR =
        "Pas de connexion internet. Vérifiez votre réseau puis réessayez."
    private const val TIMEOUT =
        "Le serveur met trop de temps à répondre. Vérifiez votre connexion."
    private const val BAD_RESPONSE =
        "La réponse du serveur est illisible. Réessayez plus tard."
    private const val UNEXPECTED =
        "Une erreur inattendue est survenue. Réessayez."

    /** Messages génériques du back-end qui ne doivent pas être montrés tels quels. */
    private val technicalServerMessages = setOf(
        "The given data was invalid.",
        "Unauthenticated.",
        "Validation failed",
        "Server Error"
    )

    fun fromResponse(status: HttpStatusCode, body: String): ApiError {
        val statusCode = status.value
        return when {
            statusCode == HttpStatusCode.Unauthorized.value -> ApiError(
                message = SESSION_EXPIRED,
                kind = ApiErrorKind.UNAUTHORIZED,
                httpStatus = statusCode
            )

            statusCode == HttpStatusCode.Forbidden.value -> ApiError(
                message = FORBIDDEN,
                kind = ApiErrorKind.FORBIDDEN,
                httpStatus = statusCode
            )

            statusCode == HttpStatusCode.NotFound.value -> ApiError(
                message = NOT_FOUND,
                kind = ApiErrorKind.NOT_FOUND,
                httpStatus = statusCode
            )

            statusCode == HttpStatusCode.UnprocessableEntity.value -> {
                val payload = parsePayload(body)
                ApiError(
                    message = payload.userMessage ?: VALIDATION_FALLBACK,
                    kind = ApiErrorKind.VALIDATION,
                    fieldErrors = payload.fieldErrors,
                    httpStatus = statusCode
                )
            }

            statusCode == TOO_MANY_REQUESTS -> ApiError(
                message = RATE_LIMITED,
                kind = ApiErrorKind.RATE_LIMITED,
                httpStatus = statusCode
            )

            statusCode in 500..599 -> ApiError(
                message = SERVER_ERROR,
                kind = ApiErrorKind.SERVER,
                httpStatus = statusCode
            )

            else -> ApiError(
                message = UNEXPECTED,
                kind = ApiErrorKind.UNEXPECTED,
                httpStatus = statusCode
            )
        }
    }

    fun fromThrowable(throwable: Throwable): ApiError = when (throwable) {
        is HttpRequestTimeoutException,
        is ConnectTimeoutException,
        is java.net.SocketTimeoutException -> ApiError(TIMEOUT, ApiErrorKind.TIMEOUT)

        is UnknownHostException -> ApiError(NETWORK_ERROR, ApiErrorKind.NETWORK)

        is IOException -> ApiError(NETWORK_ERROR, ApiErrorKind.NETWORK)

        is SerializationException -> ApiError(BAD_RESPONSE, ApiErrorKind.UNEXPECTED)

        else -> ApiError(UNEXPECTED, ApiErrorKind.UNEXPECTED)
    }

    private data class Payload(
        val userMessage: String?,
        val fieldErrors: Map<String, List<String>>
    )

    /**
     * Lit le format d'erreur Laravel (`message` + `errors.<champ>[]`).
     * Le corps brut n'est jamais réaffiché : seuls les messages de validation
     * rédigés pour l'utilisateur sont conservés.
     */
    private fun parsePayload(body: String): Payload {
        val json = runCatching {
            Json.parseToJsonElement(body) as? JsonObject
        }.getOrNull() ?: return Payload(null, emptyMap())

        val fieldErrors = (json["errors"] as? JsonObject)
            ?.mapNotNull { (field, value) ->
                val messages = when (value) {
                    is JsonArray -> value.mapNotNull { it.primitiveContent() }
                    else -> listOfNotNull(value.primitiveContent())
                }
                field.takeIf { messages.isNotEmpty() }?.let { it to messages }
            }
            ?.toMap()
            .orEmpty()

        val serverMessage = json["message"]?.primitiveContent()
            ?.takeIf { it.isNotBlank() && it !in technicalServerMessages }

        return Payload(serverMessage, fieldErrors)
    }

    private fun JsonElement.primitiveContent(): String? =
        (this as? JsonPrimitive)?.takeIf { it.isString }?.content

    private const val TOO_MANY_REQUESTS = 429
}

/**
 * Échec API transporté par `Result.failure` : `message` est déjà utilisable
 * tel quel par l'UI, la cause technique reste disponible pour les logs.
 */
class ApiException(
    val error: ApiError,
    cause: Throwable? = null
) : Exception(error.message, cause)

/**
 * Convertit n'importe quel échec en [ApiException] sans jamais avaler
 * l'annulation d'une coroutine (changement d'écran, arrêt de l'app).
 */
fun Throwable.toApiException(): ApiException {
    if (this is CancellationException) throw this
    return this as? ApiException ?: ApiException(ApiErrorMapper.fromThrowable(this), this)
}
