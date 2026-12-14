package com.drcmind.cleaapp.data.local.room

import android.content.Context
import android.util.Log
import androidx.room.Room
import com.drcmind.cleaapp.data.local.security.DatabaseKeyProvider
import com.drcmind.cleaapp.data.local.security.DatabaseKeyUnavailableException
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File
import java.io.FileInputStream

/**
 * Ouvre la base Room **chiffrée par SQLCipher** (#3).
 *
 * Trois responsabilités, dans cet ordre :
 * 1. récupérer la phrase secrète protégée par Android Keystore ;
 * 2. migrer une éventuelle base v1 en clair vers SQLCipher sans perdre de
 *    lignes (`sqlcipher_export`) ;
 * 3. ouvrir la base et, si elle est illisible, la mettre en quarantaine plutôt
 *    que de la supprimer silencieusement.
 */
class EncryptedDatabaseFactory(
    private val context: Context,
    private val keyProvider: DatabaseKeyProvider,
    private val databaseName: String = DEFAULT_DATABASE_NAME
) {

    fun create(): CleaDatabase {
        val databaseFile = context.getDatabasePath(databaseName)
        databaseFile.parentFile?.mkdirs()

        val passphrase = resolvePassphrase(databaseFile)
        migratePlaintextIfNeeded(databaseFile, passphrase)

        return openVerified(databaseFile, passphrase)
    }

    /**
     * Récupère la clé. Si le Keystore ne peut plus la déchiffrer, la base
     * existante est mise en quarantaine (jamais supprimée) et une nouvelle clé
     * est générée : l'app reste utilisable, les données restent récupérables.
     */
    private fun resolvePassphrase(databaseFile: File): String {
        return try {
            keyProvider.passphrase()
        } catch (e: DatabaseKeyUnavailableException) {
            Log.w(TAG, "Clé de base locale illisible : quarantaine puis nouvelle clé", e)
            quarantine(databaseFile, e)
            keyProvider.reset()
            keyProvider.passphrase()
        }
    }

    /**
     * Migration v1 (SQLite en clair) → SQLCipher.
     *
     * La base d'origine n'est supprimée qu'après la réussite complète de
     * l'export. En cas d'échec, elle reste intacte et l'exception remonte :
     * mieux vaut un démarrage bloqué qu'une perte silencieuse de l'historique.
     */
    private fun migratePlaintextIfNeeded(databaseFile: File, passphrase: String) {
        if (!databaseFile.exists() || !isPlaintext(databaseFile)) return

        val target = File(databaseFile.parentFile, "$databaseName.enc-migration")
        target.delete()

        Log.i(TAG, "Base en clair détectée : migration vers SQLCipher")
        try {
            val plain = SQLiteDatabase.openOrCreateDatabase(databaseFile, "", null, null)
            try {
                plain.rawExecSQL(
                    "ATTACH DATABASE '${escapeSql(target.absolutePath)}' AS encrypted " +
                        "KEY '${escapeSql(passphrase)}'"
                )
                plain.rawExecSQL("SELECT sqlcipher_export('encrypted')")
                plain.rawExecSQL("DETACH DATABASE encrypted")
            } finally {
                plain.close()
            }

            // L'export a réussi : on peut remplacer l'ancienne base.
            check(databaseFile.delete()) {
                "Impossible de supprimer l'ancienne base en clair"
            }
            check(target.renameTo(databaseFile)) {
                "Impossible d'installer la base chiffrée"
            }
            walFile(databaseFile).delete()
            shmFile(databaseFile).delete()
            Log.i(TAG, "Migration SQLCipher terminée")
        } catch (e: Exception) {
            target.delete()
            Log.e(TAG, "Migration SQLCipher échouée : base en clair conservée", e)
            throw DatabaseMigrationException("Migration de la base chiffrée impossible", e)
        }
    }

    private fun openVerified(databaseFile: File, passphrase: String): CleaDatabase {
        val database = build(passphrase)
        return try {
            // Force l'ouverture : sans clé valide, SQLCipher échoue ici.
            database.openHelper.writableDatabase
            database
        } catch (e: Exception) {
            database.close()
            Log.w(TAG, "Base chiffrée illisible : mise en quarantaine", e)
            quarantine(databaseFile, e)
            build(passphrase).also { it.openHelper.writableDatabase }
        }
    }

    private fun build(passphrase: String): CleaDatabase {
        val factory = SupportOpenHelperFactory(passphrase.toByteArray(Charsets.UTF_8))
        return Room.databaseBuilder(context, CleaDatabase::class.java, databaseName)
            .openHelperFactory(factory)
            .addMigrations(*ALL_MIGRATIONS)
            .build()
    }

    /**
     * Déplace une base illisible et ses journaux WAL/SHM vers un fichier
     * horodaté. Aucune donnée n'est effacée.
     */
    private fun quarantine(databaseFile: File, cause: Throwable) {
        if (!databaseFile.exists()) return

        var destination = File(databaseFile.parentFile, "${databaseFile.name}$QUARANTINE_SUFFIX")
        var attempt = 1
        while (destination.exists()) {
            destination = File(
                databaseFile.parentFile,
                "${databaseFile.name}$QUARANTINE_SUFFIX-${System.currentTimeMillis()}-$attempt"
            )
            attempt++
        }

        if (databaseFile.renameTo(destination)) {
            // Les journaux WAL/SHM restent attachés à la base mise de côté.
            moveIfExists(walFile(databaseFile), File(destination.path + "-wal"))
            moveIfExists(shmFile(databaseFile), File(destination.path + "-shm"))
            Log.e(TAG, "Base mise en quarantaine : ${destination.name}", cause)
        } else {
            Log.e(TAG, "Impossible de mettre la base en quarantaine", cause)
        }
    }

    private fun moveIfExists(source: File, destination: File) {
        if (source.exists() && !source.renameTo(destination)) {
            Log.w(TAG, "Journal non déplacé : ${source.name}")
        }
    }

    private fun isPlaintext(file: File): Boolean {
        return try {
            FileInputStream(file).use { input ->
                val header = ByteArray(SQLITE_HEADER.size)
                val read = input.read(header)
                read == header.size && header.contentEquals(SQLITE_HEADER)
            }
        } catch (e: Exception) {
            false
        }
    }

    private fun walFile(databaseFile: File) = File(databaseFile.path + "-wal")

    private fun shmFile(databaseFile: File) = File(databaseFile.path + "-shm")

    private fun escapeSql(value: String) = value.replace("'", "''")

    companion object {
        private const val TAG = "EncryptedDatabase"
        const val DEFAULT_DATABASE_NAME = "clea_db"
        private const val QUARANTINE_SUFFIX = ".unreadable"
        private val SQLITE_HEADER = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
    }
}

class DatabaseMigrationException(
    message: String,
    cause: Throwable? = null
) : IllegalStateException(message, cause)
