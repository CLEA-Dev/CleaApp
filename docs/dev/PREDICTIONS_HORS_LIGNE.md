# Prédictions hors ligne

Issue : **#31 — T07 Calculer et mettre en cache les prédictions pour le mode hors ligne**.

## 1. Objectif

Une utilisatrice doit retrouver ses prédictions (prochaines règles, ovulation,
fenêtre fertile) même sans réseau. Le calcul ne doit plus être une boîte noire
côté back-end : il existe un moteur de domaine testable, une copie locale
persistée, et un repli explicite lorsque l'API est injoignable.

## 2. Architecture

```
API (GET /api/predictions, /api/dashboard/cycle)
        │
        ▼
PredictionDto ──► Prediction (domaine) ──► PredictionEntity (Room chiffrée)
                        │                          │
                        │                          ▼
                        │                  prediction_cache (1 ligne)
                        ▼
                PredictionBanner (confiance + limites)

Réseau indisponible / 5xx
        │
        ▼
cache Room ──► sinon PredictionEngine.predict(cycles locaux)
        │
        ▼
PredictionSource.CACHE ou LOCAL (affiché « Hors ligne »)
```

Décisions :

- **moteur pur** : `domain/prediction/PredictionEngine.kt` ne dépend ni de Room,
  ni de Ktor, ni d'Android. `today` et la date de référence sont injectés, donc
  les tests sont déterministes ;
- **une seule source de vérité en ligne** : la prédiction du back-end est
  conservée telle quelle, avec ses métadonnées (`method`, `median`, `luteal`) ;
- **cache mono-ligne** : une seule prédiction concerne le compte courant ; la
  clé fixe `id = 1` simplifie les lectures et évite les doublons ;
- **cache purgé à la déconnexion** comme le reste des données de santé (#15) ;
- **pas de recalcul local si le serveur répond explicitement « pas de
  prédiction »** : une réponse 200 vide (dernier cycle supprimé) efface le
  cache au lieu de ressusciter une estimation obsolète.

## 3. Algorithme

Aligné sur la documentation API (`MENSTRUAL_CYCLES.md`, §4.1) :

| Étape | Règle |
|---|---|
| Longueurs valides | 15 à 60 jours, `null`/0/200 ignorés |
| Moins de 3 cycles | moyenne (`mean`) |
| 3 cycles ou plus | médiane (`median`) |
| Valeurs aberrantes | IQR × 1,5 sur les longueurs triées (`median_robust`) |
| Prochaine période | début de référence + longueur retenue |
| Fin des règles | début + durée moyenne − 1 |
| Ovulation | prochaine période − phase lutéale (10–16, défaut 14) |
| Fenêtre fertile | ovulation − 5 jours → ovulation + 1 jour |
| Échantillon < 3 | malus de confiance + mention « fiabilité limitée » |
| Cycle atypique | malus de confiance + nombre de cycles écartés |

La date de référence est le début du cycle actif s'il existe, sinon le début
du dernier cycle complété. Si la date calculée est passée (historique ancien),
elle est avancée par pas de longueur de cycle jusqu'à la prochaine occurrence
future, avec une borne de sécurité.

### Confiance

`confidence` reste sur 0–100 et baisse avec :

- un petit échantillon (1 cycle : −35, 2 : −20, 3–5 : −8) ;
- la variation observée (`variation × 5`, plafond 30) ;
- des cycles atypiques exclus (−10).

La formule exacte du back-end n'est pas publiée. La fixture officielle donne
`83,5 %` pour son exemple ; le moteur local produit sa propre estimation,
**volontairement documentée comme approximation**. Les dates, longueurs,
méthode et exclusion d'outliers, eux, sont comparés à la fixture et identiques.

## 4. Persistance

`PredictionEntity` (`prediction_cache`) stocke :

- les dates et longueurs affichées ;
- `method`, `medianCycleLength`, `lutealPhaseLength` ;
- `sampleSize`, `outliersExcluded` (contexte de confiance) ;
- `source` (`REMOTE` ou `LOCAL`) et `updatedAt`.

La base Room passe en **version 2** avec `MIGRATION_1_2` : ajout de table
uniquement, aucune donnée existante touchée. Aucun
`fallbackToDestructiveMigration` : perdre l'historique n'est pas acceptable.

Lecture : une entrée `REMOTE` relue devient `CACHE` ; une entrée `LOCAL` reste
`LOCAL`. L'UI peut donc distinguer « dernière estimation synchronisée » de
« calcul hors ligne ».

## 5. Politique de repli

`MenstrualRepositoryImpl` ne bascule sur le cache que pour :

- panne réseau / DNS (`NETWORK`) ;
- timeout (`TIMEOUT`) ;
- 5xx (`SERVER`).

Un **401, 403, 404 ou 422 remonte tel quel**. Masquer une expiration de session
derrière un cache donnerait une fausse impression de sécurité. Le cache est
également effacé lorsqu'un dashboard réussi ne contient plus de prédiction.

Correction associée : `MenstrualApiService` vérifie désormais le statut HTTP
avant de désérialiser. Sans cela, un 401 Laravel (`{"message":"Unauthenticated."}`)
devenait un dashboard vide « réussi ».

## 6. Incertitude visible

Le bandeau affiche :

- la date des prochaines règles ;
- les dates de la fenêtre fertile ;
- la fiabilité en pourcentage ;
- une phrase de contexte (`Prediction.uncertaintyNote()`) :
  - « Estimation basée sur 4 cycles » ;
  - « … : fiabilité limitée » si moins de 3 cycles ;
  - « 1 cycle atypique écarté » si outlier ;
  - « calcul hors ligne » ou « dernière estimation synchronisée » selon la source.

## 7. Preuves

Tests JVM :

- `PredictionEngineTest` : cycles réguliers, irréguliers, < 3 cycles, outliers,
  données incomplètes, longueurs invalides, phase lutéale bornée, passage
  d'année, avancement d'une date passée, fenêtre fertile de 7 jours, confiance ;
- `PredictionParityTest` : fixture officielle `predictions_reference.json`,
  cohérence arithmétique et parité des dates/longueurs avec le moteur ;
- `PredictionUncertaintyTest` : textes d'incertitude ;
- `MenstrualRepositoryOfflineTest` : cache relu, recalcul local persisté,
  échec sans données, dashboard hors ligne, cache d'un dashboard reçu,
  effacement sur réponse vide, 401 non masqué, 5xx servi depuis le cache.

Tests instrumentés (Pixel 4a, API 33) :

- `PredictionCacheDeviceTest` : cache chiffré relu après réouverture, aucune
  date en clair dans le fichier, migration v1 → v2 avec conservation des
  cycles/jours ;
- `SessionPurgeTest` : la déconnexion efface aussi `prediction_cache`.

Commandes :

```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:connectedDebugAndroidTest
```

## 8. Limites connues

- La confiance locale est une approximation : elle n'est pas certifiée
  identique à celle du back-end.
- Les cycles complétés ne sont mis en cache que via `GET /api/cycles` ou le
  dashboard ; un historique jamais synchronisé reste invisible hors ligne.
- Une estimation locale peut différer de la prochaine prédiction serveur ;
  elle est remplacée dès la première synchronisation réussie.
- La phase lutéale personnalisée n'est connue hors ligne que si une prédiction
  précédente a déjà été mise en cache ; sinon 14 jours par défaut.
