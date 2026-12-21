# Synchronisation hors ligne — #6

## Objectif
Permettre la création/modification/clôture d'un cycle et la journalisation d'une journée
sans connexion, sans perte locale, puis synchroniser automatiquement au retour du réseau.

## Principe (local-first)
- **Source de vérité UI** : Room (SQLCipher). L'UI observe Room ; aucun écran ne dépend
  d'un aller-retour réseau pour afficher une saisie réussie.
- **Écriture** : la mutation est appliquée immédiatement dans Room avec `syncStatus=PENDING`
  et un UUID local (`remoteId` nul tant que le serveur n'a pas confirmé).
- **File de synchronisation** : table `outbox_operations` (Room v4), une opération par
  entité (`entityType` + `entityId` unique, coalescée). Ordre FIFO par priorité
  (`CYCLE` avant `DAY`) puis date de création.
- **Planification** : `WorkManagerSyncScheduler` enfile un `OneTimeWorkRequest` avec
  contrainte `NetworkType.CONNECTED`, politique `KEEP` (pas de doublon de worker) et
  backoff exponentiel (10 s). Un déclenchement immédiat est aussi tenté après chaque écriture.
- **Rejeu** : `SyncEngine` lit la file en boucle bornée (5 passes) pour prendre en compte
  les saisies arrivées pendant un envoi. Une panne réseau/5xx marque la tentative comme
  transitoire et programme un nouvel essai ; un 4xx métier marque l'opération `FAILED`
  (visible, rejouable manuellement).

## Cas couverts
| Cas | Comportement |
|---|---|
| Créer/modifier/clôturer un cycle hors ligne | Écrit en Room, `PENDING`, enfilé |
| Journaliser/modifier/supprimer une journée hors ligne | Écrit en Room, `PENDING`, enfilé |
| Retour réseau | Worker envoie la file ; succès → `SYNCED` + `remoteId` serveur |
| Réponse perdue après création (5xx/timeout après commit serveur) | Réconciliation par `start_date` (cycle) / `date` dans le cycle (jour) avant recréation |
| Refus métier (4xx) | Opération `FAILED`, bannière + bouton « Réessayer » |
| Doublon de jour local existant | La réconciliation réutilise la ligne locale existante (upsert) |

## Idempotence / limites (contrat back-end)
- Le client envoie un en-tête `Idempotency-Key` (UUID stable de l'opération outbox) sur
  `POST /cycles` et `POST /cycles/{id}/days`. **Le back-end actuel ne le consomme pas**
  (aucun champ/contrôle vu dans le contrat). La sécurité réelle contre les doublons repose
  donc sur la réconciliation côté client (GET cycles + correspondance par date) et sur les
  contraintes métier serveur.
- Pour une idempotence bout-en-bout robuste, le back-end devrait persister/contraindre
  `Idempotency-Key` (ou `client_id`) sur les créations. À traiter côté API (hors périmètre).

## Fichiers principaux
- `data/local/room/entity/OutboxEntity.kt`, `domain/model/SyncModels.kt` — modèle outbox.
- `data/local/room/DatabaseMigrations.kt` — migration Room v3→v4.
- `data/local/room/dao/MenstrualDao.kt` — transactions outbox + promotion remoteId.
- `domain/sync/SyncEngine.kt` — moteur pur (testable JVM).
- `data/sync/ApiSyncRemote.kt` — envoi HTTP + réconciliation.
- `data/sync/WorkManagerSyncScheduler.kt`, `SyncWorker.kt` — planification réseau.
- `data/repository/MenstrualRepositoryImpl.kt` — écritures local-first.
- `ui/components/SyncStatusBanner.kt` — bannière tertiaire accessible (phase 11 UI).

## Tests
- `domain/sync/SyncEngineTest.kt` : succès, retry, refus définitif, dépendance différée,
  saisie pendant l'envoi.
- `data/repository/OfflineWriteTest.kt` : mode avion (cycle+journée+clôture), un seul envoi
  après retour réseau, réconciliation après réponse perdue, refus métier visible/rejouable.
- `androidTest/.../PredictionCacheDeviceTest.kt` : migration v1→v4 (historique conservé,
  colonnes sync + table outbox présentes).
