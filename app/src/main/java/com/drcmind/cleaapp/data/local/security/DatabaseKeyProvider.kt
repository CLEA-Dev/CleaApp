package com.drcmind.cleaapp.data.local.security

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import android.util.Log
import java.security.SecureRandom

/**
 * Fournit la phrase secrète de la base Room chiffrée (#3).
 *
 * La phrase est aléatoire (32 octets) et n'est jamais stockée en clair : elle
 * est chiffrée par [TokenCipher] avec une clé AES détenue par Android
 * Keystore, dans un fichier de préférences distinct de la base. Extraire le
 * fichier `.db` ne suffit donc pas à lire les données de santé.
 */
class DatabaseKeyProvider(private val preferences: SharedPreferences) {

    constructor(context: Context) : this(
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    )

    private val cipher = TokenCipher(DATABASE_KEY_ALIAS)

    /**
     * Phrase existante, ou nouvelle phrase générée puis persistée.
     *
     * @throws DatabaseKeyUnavailableException si la clé Keystore ne permet
     * plus de déchiffrer la phrase stockée (Keystore réinitialisé, sauvegarde
     * restaurée sur un autre appareil…).
     */
    fun passphrase(): String {
        preferences.getString(KEY_PASSPHRASE, null)?.let { encrypted ->
            return runCatching { cipher.decrypt(encrypted) }
                .getOrElse { error ->
                    throw DatabaseKeyUnavailableException(
                        "Impossible de déchiffrer la clé de la base locale",
                        error
                    )
                }
        }
        return generateAndStore()
    }

    /**
     * Supprime la phrase stockée. Utilisé après une mise en quarantaine d'une
     * base illisible : une nouvelle clé sera générée au prochain appel.
     */
    fun reset() {
        preferences.edit().remove(KEY_PASSPHRASE).commit()
    }

    private fun generateAndStore(): String {
        val random = ByteArray(KEY_SIZE_BYTES)
        SecureRandom().nextBytes(random)
        val passphrase = Base64.encodeToString(
            random,
            Base64.NO_WRAP or Base64.NO_PADDING or Base64.URL_SAFE
        )

        // commit() et non apply() : la clé doit être durable avant l'ouverture
        // de la base, sinon une fermeture brutale rendrait la base illisible.
        val stored = preferences.edit()
            .putString(KEY_PASSPHRASE, cipher.encrypt(passphrase))
            .commit()

        check(stored) { "Impossible de sauvegarder la clé de la base locale" }
        Log.i(TAG, "Nouvelle clé de base locale générée")
        return passphrase
    }

    companion object {
        private const val TAG = "DatabaseKeyProvider"
        const val PREFERENCES_NAME = "clea_db_security"
        const val KEY_PASSPHRASE = "database_passphrase"
        const val DATABASE_KEY_ALIAS = "clea_db_key"
        private const val KEY_SIZE_BYTES = 32
    }
}

class DatabaseKeyUnavailableException(
    message: String,
    cause: Throwable? = null
) : IllegalStateException(message, cause)
