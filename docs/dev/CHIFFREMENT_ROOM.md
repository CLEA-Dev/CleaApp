# Chiffrement de la base Room (SQLCipher)

Issue : **#3 — T03 Chiffrer les données de santé stockées dans Room**.

## Objectif

L'historique de santé (cycles, jours, flux, douleurs, humeurs, symptômes,
notes, traitements) est stocké localement pour le mode hors ligne. Avant cette
évolution, la base `clea_db` était un fichier SQLite en clair : une extraction
du stockage de l'appareil suffisait à lire ces données.

Désormais la base est chiffrée par **SQLCipher for Android** et sa phrase
secrète n'existe en clair ni sur disque ni dans les logs.

## Architecture

| Élément | Rôle |
|---|---|
| `CleaApp.onCreate` | `System.loadLibrary("sqlcipher")` — SQLCipher n'expose pas de chargement implicite. |
| `DatabaseKeyProvider` | Génère 32 octets aléatoires (`SecureRandom`), les encode en Base64 URL sans padding, puis les **chiffre avec AES-GCM** via `TokenCipher` (alias Keystore `clea_db_key`). |
| `EncryptedDatabaseFactory` | Migration éventuelle, ouverture Room avec `SupportOpenHelperFactory`, vérification d'ouverture, quarantaine en cas d'échec. |
| `AppModule` | Fournit `CleaDatabase` via `EncryptedDatabaseFactory`. |

La phrase chiffrée est conservée dans les préférences privées
`clea_db_security` (`database_passphrase`). La clé AES correspondante vit dans
**Android Keystore** : elle n'est pas exportable et ne quitte pas l'appareil.
Le fichier `.db` et le fichier de préférences sont donc inutiles l'un sans
l'autre.

## Migration depuis la base v1 en clair

Au premier démarrage après mise à jour :

1. `EncryptedDatabaseFactory` vérifie l'en-tête du fichier `clea_db`.
2. Si l'en-tête est `SQLite format 3`, la base est en clair :
   - ouverture avec SQLCipher sans clé ;
   - `ATTACH DATABASE '<clea_db.enc-migration>' AS encrypted KEY '<phrase>'` ;
   - `SELECT sqlcipher_export('encrypted')` puis `DETACH` ;
   - fermeture, remplacement de l'ancienne base par la base chiffrée.
3. Si la moindre étape échoue, la base d'origine **n'est pas touchée** :
   l'erreur est journalisée et `DatabaseMigrationException` est levée. La
   migration sera retentée au prochain lancement ; aucune ligne n'est perdue
   silencieusement.

La migration ne modifie pas le schéma Room (version 1) : `sqlcipher_export`
copie les tables et `room_master_table`, donc l'identité du schéma reste
valide.

## Échec de clé et quarantaine

Deux cas sont distingués :

- **La clé Keystore ne déchiffre plus la phrase** (Keystore réinitialisé,
  restauration sur un autre appareil) : la base existante est renommée en
  `clea_db.unreadable[-<horodatage>]`, ses journaux `-wal`/`-shm` suivent, une
  nouvelle phrase est générée et une base vide est créée. L'app reste
  utilisable et les données restent récupérables par un outil de récupération
  si la clé est retrouvée.
- **La base ne s'ouvre pas** (fichier corrompu, clé incohérente) : même
  quarantaine, puis nouvelle base. Aucun fichier n'est supprimé
  automatiquement.

Les messages sont visibles dans logcat avec le tag `EncryptedDatabase`.

## Rotation de clé

`DatabaseKeyProvider.reset()` supprime la phrase stockée. Une rotation
complète nécessiterait ensuite de ré-encoder la base avec l'ancienne clé puis
`PRAGMA rekey`. Ce n'est pas encore automatisé : une réinitialisation entraîne
la quarantaine décrite ci-dessus. La rotation planifiée fera l'objet d'une
tâche séparée si le besoin produit se confirme.

## Vérifications

Tests instrumentés `DatabaseEncryptionDeviceTest` (Pixel 4a, API 33) :

- base créée → aucun texte de santé (`Crampes`, `2026-12-01`) dans le fichier
  principal ni dans les journaux WAL/SHM ; réouverture avec la même clé OK ;
- ouverture avec une mauvaise clé → la lecture échoue ;
- base v1 en clair → migration, lignes conservées, fichier ensuite chiffré ;
- clé perdue → base mise en quarantaine, nouvelle base vide, fichier
  d'origine toujours présent ;
- phrase stable entre deux instances, longueur 43, jamais stockée en clair.

Tests JVM : inchangés (la couche Room reste derrière les DAO).

Commande :

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:connectedDebugAndroidTest
```

## Limites connues

- Les noms de tables et la structure du schéma restent visibles dans les
  métadonnées SQLCipher ; seules les valeurs sont chiffrées.
- La phrase est en mémoire le temps de l'ouverture de la base, comme toute
  clé applicative.
- Une base mise en quarantaine n'est pas proposée à l'utilisatrice ; sa
  récupération est manuelle et documentée pour le support.
