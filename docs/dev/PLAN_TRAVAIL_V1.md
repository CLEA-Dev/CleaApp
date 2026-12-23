# Plan de travail — CleaApp V1.0

> Base : `main` @ `a62fe72` (audit mobile V1, 32 %) · 28 issues ouvertes sur `CLEA-Dev/CleaApp` · 12/12/2026
> Ce document est le plan de référence : une issue = une branche = une PR = une validation GitHub.
>
> **Périmètre** : uniquement l'app Android. Le back-end Laravel est développé et déployé par une autre personne ; on ne touche à aucun fichier de `clea-backend`.

---

## 1. État des lieux vérifié le 12/12/2026

### 1.1 Chaîne de build

| Élément | Valeur constatée |
|---|---|
| JDK | 21.0.12 (LTS) |
| Gradle / AGP | wrapper du projet / AGP 9.1.1, Kotlin 2.1.0 |
| SDK | platform `android-37.0`, build-tools `37.0.0` |
| App | `applicationId = com.drcmind.cleaapp`, `minSdk 24`, `compileSdk/targetSdk 37` |
| Appareil | **Pixel 4a, API 33**, connecté en USB (`adb devices` OK), app déjà installée |
| Émulateur | AVD `Medium_Phone_API_37.0` disponible |
| Tests | 2 fichiers unitaires (`MenstrualMapperTest`, `MenstrualModelsTest`) + 1 test instrumenté d'exemple. **Aucune CI.** |

### 1.2 Blocages constatés (à lever avant les issues)

| # | Blocage | Preuve | Impact |
|---|---|---|---|
| **B1** | **API déployée partiellement accessible** (hors périmètre) | `https://clea.hercialabs.com/` répond 200 (Laravel), mais **toutes** les routes `/api/*`, `/sanctum/*`, `/up` renvoient un **404 nginx**. Diagnostic : `https://clea.hercialabs.com/index.php/api/user` renvoie bien `401 {"message":"Unauthenticated."}` → **le back-end fonctionne, c'est la réécriture nginx qui manque** (`try_files $uri $uri/ /index.php?$query_string;`). Second problème : certificat **auto-signé** (`issuer = subject = *.clea.hercialabs.com`), donc Android refusera le TLS même après correction nginx. | À transmettre au dev back-end (2 corrections serveur : réécriture nginx + certificat de confiance). **Aucun impact sur le code mobile** : on teste avec MockEngine/MockWebServer, et le test de bout en bout se fera dès que l'API répondra en HTTPS valide. |
| **B2** | Back-end local non utilisé | Décision : le back-end est géré par une autre personne (API déjà déployée). On n'installe pas Laravel en local. | Les tests mobile se font sans serveur local : `MockEngine` (unitaires) + `MockWebServer` (instrumentés). |
| **B3** | Build validé, réseau sensible | 1er `assembleDebug` : **7 min 30 s** (dont téléchargements), rebuild incrémental **~70 s**, APK debug **23,2 Mo**. Un échec DNS transitoire a été observé puis résolu. | La boucle code → appareil reste rapide ; relancer le build en cas d'erreur réseau passagère |
| **B4** | Aucune CI, très peu de tests | Pas de `.github/`, 2 tests unitaires | Pas de garde-fou automatique : les tests se font à la main sur l'appareil |
| **B5** | Deux design systems concurrents | ~~`ui/theme/Color.kt` = orange/teal/lime ; maquettes Stitch = wine/sage/terracotta~~ → **tranché : palette officielle Teal / Sauge / Corail** (`PALETTE.md`, commit `f567f6b`). Reste à embarquer **Plus Jakarta Sans** (`Type.kt` → `FontFamily.Default`) | Police à faire avec #33 |
| **B6** | ~~Pas d'écriture GitHub automatisée~~ → **levé** | `gh` **2.107.0** installé (`%LOCALAPPDATA%\gh-cli`) et authentifié avec le token Git existant (scopes `gist`, `repo`, `workflow`, droits `push`/`triage` sur le repo) | Je crée, merge et vérifie les PR moi-même ; tu gardes la validation visuelle |

> **B1 est hors de notre périmètre** : l'app ne peut pas dépasser l'écran de connexion en production tant que le déploiement n'est pas corrigé (nginx + certificat), **mais** ce n'est pas un défaut du code mobile. On avance donc avec des tests locaux sans serveur (MockEngine / MockWebServer) et on réserve la validation bout-en-bout au moment où l'API sera joignable en HTTPS valide. Message à transmettre au dev back-end : `try_files $uri $uri/ /index.php?$query_string;` + certificat non auto-signé.

### 1.3 Ce que je peux vérifier moi-même sur l'appareil

Je ne « vois » pas les pixels, mais je peux prouver un comportement sans capture d'écran :

- `adb logcat` (logs Ktor, exceptions, cycles de vie)
- `adb shell uiautomator dump` → arbre d'UI (textes, boutons, états)
- `adb shell dumpsys activity` / `am start` / `force-stop`
- `adb shell run-as com.drcmind.cleaapp` → inspection des fichiers Room/DataStore
- `adb shell input tap/text` → scénarios reproductibles
- tests instrumentés Compose (`connectedDebugAndroidTest`) exécutés sur le Pixel 4a
- requêtes `curl` directes sur l'API pour comparer avec ce que voit l'app

Ta validation visuelle reste la dernière étape (je te dis exactement quoi regarder).

---

## 2. Définition de « terminé » (DoD) — la boucle par issue

### 2.1 Les 8 étapes

1. **Lire** l'issue + ses critères d'acceptation (et l'écart d'audit correspondant).
2. **Préparer** : `git switch main && git pull --ff-only && git switch -c <type>/<n>-<slug>`.
3. **Coder** le minimum qui satisfait les critères, **sans** élargir le périmètre.
4. **Tester** : tests unitaires ajoutés/mis à jour, puis scénario manuel sur le Pixel 4a.
5. **Prouver** : logs/arbre d'UI/commandes dans la description de PR.
6. **Commit + push** : `git commit -m "feat(scope): ... (#n)"` puis `git push -u origin <branche>`.
7. **PR** : `Closes #n`, cases d'acceptation recopiées, preuves, captures si utile.
8. **Merger** (squash) → vérifier que l'issue passe en *Closed as completed*.

### 2.2 Conventions

- Branche : `feat/<n>-<slug>` · `fix/<n>-<slug>` · `chore/<n>-<slug>` · `docs/<n>-<slug>`
- Commit : Conventional Commits + numéro d'issue, ex. `fix(auth): send bearer on cycle calls (#2)`
- PR : titre identique au commit, corps avec `Closes #n`, checklist et preuves
- Merge : **squash only** (historique lisible), suppression de la branche

### 2.3 Validation GitHub — pas à pas

1. Pousser la branche : un bandeau GitHub affiche **« Compare & pull request »** → cliquer.
2. Base `main`, titre `…(#n)`, description :

   ```markdown
   ## Contexte
   Issue #n — <titre>

   ## Changements
   - …

   ## Critères d'acceptation
   - [x] …
   - [x] …

   ## Preuves de test
   - Appareil : Pixel 4a (API 33), build debug
   - Scénario : 1) … 2) …
   - Résultat : …
   - Logs : `adb logcat -s Ktor` → `200 OK` sur /api/cycles

   Closes #n
   ```

3. Onglet **Files changed** : relire le diff (taille, fichiers inattendus, secrets).
4. CI verte si elle existe (à partir de #29). Sinon, vérifier localement `gradlew testDebugUnitTest`.
5. **Squash and merge** → GitHub ferme automatiquement l'issue grâce à `Closes #n`.
6. Vérifier sur l'issue : statut **Closed as completed**, lien vers la PR, cases cochées.
7. Revenir sur `main` : `git switch main && git pull` puis relancer l'app pour confirmer la régression zéro.

> Pour cocher les critères dans l'issue elle-même : éditer la description (tu es propriétaire du repo) ou les cocher dans la PR. Le plus simple : tout cocher dans la PR, l'issue reste la référence.

### 2.4 Vérification après merge (ce que je fais)

Je peux relire l'état via l'API GitHub publique : issue fermée, PR mergée, commit présent sur `main`. Je te confirme « #n validée » et on enchaîne.

### 2.5 Automatisation GitHub — **en place**

```powershell
# installé : C:\Users\user\AppData\Local\gh-cli\bin\gh.exe  (v2.107.0)
$env:GH_TOKEN = (git credential fill → password)   # token Git existant, scopes repo/workflow
gh pr create … · gh pr merge … --squash --delete-branch · gh issue view …
```

Vérifié : `gh auth status` OK, `repos/CLEA-Dev/CleaApp.permissions` = `push: true`, `triage: true`. Je crée donc les PR, je les merge en squash (ce qui ferme l'issue via `Closes #n`) et je vérifie l'état final. Le token Git n'est jamais écrit dans un fichier du repo.

---

## 3. Séquencement

Effort indicatif = celui de l'audit, hors imprévus et hors dépendances back-end.

| Vague | Contenu | Issues | Effort |
|---|---|---|---|
| **S0** | Socle : build, stratégie de test sans back-end, CI minimale, design | — | ~ 2 j (réduit) |
| **V1** | Auth & contrats | #2 → #4 → #15 → #13 | ~ 7 j |
| **V2** | Données locales & offline (lecture) | #3 → #14 → #31 → #11 | ~ 10 j |
| **V3** | Offline (écriture), dashboard, notifications | #6 → #23 → #30 → #7 | ~ 16 j |
| **V4** | Parcours & contenus (dépendances back-end/éditoriales) | #12 → #8 → #5 | ~ 10 j |
| **V5** | Finitions P1 | #29 → #32 → #33 → #34 → #35 | ~ 12 j |
| **V6** | P2 (après la sortie) | #19 · #27 · #36 · #37 · #38 · #39 · #28 | ~ 8 j |

**Total indicatif : ~ 55-60 jours ouvrés** pour l'ensemble, dont **~ 40 j** pour le socle + P0. À un rythme d'une issue tous les 1-3 jours, la V1 « sortable » se situe vers fin février / mars 2027.

Ordre imposé par les dépendances (audit §14) :

```
S0 ──► #2 ──► #4 ──► #15 ──► #13
                │        └──► #14 ──► #3 ──► #6 ──► #23
                │                         └──► #31 ──► #11 ──► #7
                └──► #12 (back-end)  #8  #5 (contenu)  #30 (FCM)
```

---

## 4. Sprint 0 — Socle

| Tâche | Détail | Statut |
|---|---|---|
| **S0.1** Synchronisation | `git pull --ff-only` → `main` à jour (`a62fe72`) | ✅ fait |
| **S0.2** Build & script | `assembleDebug` **7 min 30 s** (1er build), rebuild incrémental **~70 s**, APK 23,2 Mo ; `installDebug` OK sur Pixel 4a | ✅ build validé · ⏳ script `scripts/dev.ps1` |
| **S0.3** Stratégie de test **sans back-end** | Pas de serveur local (hors périmètre). À la place : `ktor-client-mock` pour les tests unitaires réseau, `MockWebServer` pour un test instrumenté sur le Pixel, fixtures JSON inspirées des réponses réelles de l'API | ⏳ à poser avec #2 |
| **S0.4** Jeux de données | Fixtures JSON (cycle actif, cycle terminé, compte neuf) + fake `TokenProvider` réutilisables dans les tests | ⏳ avec #2 |
| **S0.5** CI minimale | `.github/workflows/android.yml` : `testDebugUnitTest` + `lint` sur PR ; gabarit de PR | ⏳ (préfigure #29) — l'API GitHub renvoie 403 sur la lecture des politiques Actions, à vérifier dans l'onglet Actions |
| **S0.6** Design system | Palette officielle **Teal / Sauge / Corail** (`PALETTE.md`, #51), thèmes clair + sombre complets. Reste : embarquer **Plus Jakarta Sans** (avec #33) | ✅ palette · ⏳ police |

> Le changement `BASE_URL` + cleartext debug est une **PR d'infra** séparée, référencée dans #14. Il ne doit jamais exposer le HTTP en release.

---

## 5. Fiches par issue

### Vague 1 — Auth & contrats

#### #2 — [P0] Authentifier tous les appels protégés du module cycle · S (~1 j) · **PROCHAINE**

- **Fichiers** : `di/networkModule.kt`, `data/remote/auth/` (nouveau : `TokenProvider`, `BearerAuth`, `AuthSessionManager`), `data/remote/api/AuthApi.kt`, `data/repository/AuthRepositoryImpl.kt`, `ui/navigation/AppNavigation.kt`, tests `data/remote/auth/`
- **Approche** :
  1. `TokenProvider` (interface) + implémentation lisant `AuthDataStore.authToken` → testable sans Android.
  2. Plugin Ktor `createClientPlugin` : ajoute `Authorization: Bearer <token>` **une seule fois** (supprime tout en-tête existant), ignore les routes publiques (`/sanctum/csrf-token`, `/api/login`, `/api/register`), et sur **401 avec jeton** vide la session + émet `AuthSessionManager.unauthorized`.
  3. Suppression des `header(Authorization, …)` manuels d'`AuthApi` (fin de la duplication).
  4. Logs : `LogLevel.HEADERS` en debug + `sanitizeHeader` sur `Authorization`/`Cookie` → plus aucun secret dans logcat.
  5. `AppNavigation` collecte `unauthorized` → retour à l'écran de connexion (pas de boucle).
- **Tests** : `MockEngine` → en-tête présent et unique sur `/api/cycles`, absent sans jeton, absent sur `/api/login`, 401 avec jeton → purge + événement, 401 de login → aucun événement. Test instrumenté `MockWebServer` pour prouver le comportement du vrai moteur Android.
- **Test appareil** : `adb logcat -s Ktor` doit montrer `Authorization: Bearer ***` (masqué) sur `/api/cycles` ; jeu de tests `testDebugUnitTest` + `connectedDebugAndroidTest` vert.
- **GitHub** : PR `fix(network): add global bearer auth (#2)` avec `Closes #2`.

#### #4 — [P0] Aligner les contrats API mobile/back-end · M (~2-3 j)

Checklist des 12 écarts d'audit (§6.4) :

- [ ] `Mood.NEUTRAL` → `NORMAL` (mapper, pas d'enum envoyée telle quelle)
- [ ] `StatisticsDto` : 3 champs nullables
- [ ] `PredictionDto` : 5 dates nullables
- [ ] Confiance : normaliser 0-1 ↔ 0-100 à l'affichage (`MenstrualComponents.kt`)
- [ ] `PATCH /api/user/password` → `PUT`
- [ ] `complete` : envoyer des entiers, pas des chaînes
- [ ] `cycle_days` absent du dashboard → appeler `GET /api/cycles/{id}/days` ou `/api/calendar`
- [ ] Jours de règles = `flow != NONE` (pas tous les jours)
- [ ] Supprimer l'appel CSRF inutile (`/sanctum/csrf-token`)
- [ ] `CycleStatus.CANCELLED` : à retirer ou documenter
- [ ] Activer `coerceInputValues` + tests de fixtures réelles
- [ ] Capturer les réponses réelles (`curl`) comme fixtures de test

- **Test appareil** : compte neuf sans cycle → le dashboard s'affiche (aujourd'hui : échec de désérialisation) ; saisie quotidienne → 201 ; mot de passe → 200.
- **GitHub** : PR `fix(api): align mobile/backend contracts (#4)`.

#### #15 — [P0] Purger les données sensibles à la déconnexion · S (~0,75 j)

- **Fichiers** : `AuthRepositoryImpl.logout`, `CleaDatabase`, `AuthDataStore`, `HttpCookies`
- **Approche** : `db.clearAllTables()`, purge du `DataStore` (jeton, user ; conserver l'onboarding), `cookiesStorage.clear()`, annulation des workers (préparer #6).
- **Test appareil** : compte A → données → logout → compte B → l'onglet Cycle ne montre **aucune** donnée de A ; `adb shell run-as … ls databases/` confirme la base vidée.
- **GitHub** : PR `fix(auth): purge local data on logout (#15)`.

#### #13 — [P1] Valider la session au démarrage et gérer les 401 · S (~1 j)

- **Approche** : au Splash, `GET /api/user` ; si 401 → purge + navigation Login. Handler global : `HttpResponseValidator` ou `refreshTokens` qui émet un événement `SessionExpired` collecté par la navigation.
- **Test appareil** : supprimer le token côté serveur (`php artisan tinker` → `PersonalAccessToken::query()->delete()`), relancer l'app → retour Login sans boucle.
- **GitHub** : PR `fix(auth): validate session and handle 401 (#13)`.

### Vague 2 — Données locales & offline (lecture)

#### #3 — [P0] Chiffrer les données de santé dans Room · M (~3-5 j)

- **Approche** : SQLCipher (`sqlcipher-android`) + passphrase générée et stockée dans Android Keystore ; `SupportOpenHelperFactory` ; `exportSchema = true` + `room.schemaLocation` ; migration 1→2 ; test de migration.
- **Risques** : compatibilité Room 2.8.4 / SQLCipher, taille APK, restauration de sauvegarde.
- **Test appareil** : `adb shell run-as com.drcmind.cleaapp cat databases/clea_db | head -c 16` ≠ `SQLite format 3`.
- **GitHub** : PR `feat(data): encrypt Room with SQLCipher (#3)`.

#### #14 — [P1] Durcir la configuration réseau et centraliser les erreurs · S/M (~1,5 j)

- Timeouts, retry/backoff, mapping d'erreurs (`ApiError` scellé), messages FR actionnables, `LogLevel` sans corps sensibles, HTTP en debug seulement, décision sur le certificate pinning (probablement non, à documenter).
- **Test** : mode avion → message clair ; 500 simulé → message générique + retry.
- **GitHub** : PR `feat(network): harden client and centralize errors (#14)`.

#### #31 — [P0] Calculer et mettre en cache les prédictions hors ligne · M (~2,5 j)

- **Approche** : table `predictions` (une ligne par utilisatrice) + algorithme local miroir de `PredictionService` (moyenne/médiane, exclusion des outliers, phase lutéale, confiance) ; écrire le cache à chaque réponse serveur ; fallback local si réseau absent.
- **Test** : charger en ligne → mode avion → relancer → prédictions toujours affichées avec badge « hors ligne ».
- **GitHub** : PR `feat(cycle): cache predictions offline (#31)`.

#### #11 — [P0] Compléter le calendrier menstruel et le rendre accessible · M (~2,5 j)

- **Approche** : écran plein écran alimenté par `GET /api/calendar` (+ cache), légende, marqueur d'ovulation, sélection d'un jour → détail, `contentDescription`, alternative à la couleur seule.
- **Test** : période/fertilité/ovulation visibles et correctes ; TalkBack annonce chaque jour ; navigation mois précédent/suivant.
- **GitHub** : PR `feat(calendar): full accessible calendar (#11)`.

### Vague 3 — Offline (écriture), dashboard, notifications

#### #6 — [P0] Écritures hors ligne + synchronisation idempotente · XL (~8 j)

Découper en 4 PR (même issue, commits successifs) :

1. **6a** : table `outbox` (`localId` UUID client, `entity`, `op`, `payload`, `status`, `attempts`, `updatedAt`) + migration.
2. **6b** : repository local-first (écrire en base puis enfiler) ; IDs client côté serveur (nécessite un accord back-end : accepter un `client_id` ou une `Idempotency-Key`).
3. **6c** : `WorkManager` (contrainte réseau, backoff exponentiel, reprise après redémarrage).
4. **6d** : UI — badge « en attente », liste des échecs, bouton « réessayer », statut par enregistrement.

- **Test** : mode avion → créer un cycle + un jour → badge « en attente » → réseau → synchro automatique sans doublon ; tuer l'app pendant la synchro → reprise sans perte.
- **Dépendance back-end** : idempotence + politique de conflit (à valider avec le dev API).

#### #23 — [P0] Tableau de bord V1 sans impasses · M (~2,5 j)

- Cartes modules (Mon Cycle, Guides, Planning familial), message du jour via `GET /api/dashboard`, statut de synchro (#6), états vide/erreur/hors ligne explicites, suppression des placeholders Leadership/Tempo/Marché.
- **Test** : compte neuf, compte avec cycle, mode avion → trois états distincts et compréhensibles.
- **GitHub** : PR `feat(home): v1 dashboard (#23)`.

#### #30 — [P0] Notifications de rappel J-1 · M/L (~3-4 j)

- **Prérequis externes** : projet Firebase + `google-services.json` (**absent aujourd'hui**), décision J-1 (le back-end est à J-2 par défaut).
- **Approche** : permission `POST_NOTIFICATIONS` (API 33+), canal, token FCM → `POST /api/device-tokens`, écran de préférences, deep link `clea://calendar?month=…` (avec #7), fallback local `WorkManager` si FCM indisponible.
- **Test** : déclencher `SendCycleReminders` en local → notification reçue → clic → calendrier du bon mois ; refus de permission → pas de crash ; reboot → rappel toujours planifié.

#### #7 — [P1] Deep links calendrier · S (~1 j)

- `intent-filter` `clea://calendar`, argument `month`, destination de navigation ; test avec `adb shell am start -a android.intent.action.VIEW -d "clea://calendar?month=2026-12"`.

### Vague 4 — Parcours & contenus

| Issue | Travail | Dépendance bloquante |
|---|---|---|
| **#12** [P0] Mot de passe oublié | Écrans demande + nouveau mot de passe, deep link `clea://reset-password` | **Route back-end absente** (`forgot-password`/`reset-password`) + fournisseur e-mail |
| **#8** [P0] Consentement, permissions, liens légaux | Écran de consentement à l'onboarding, persistance locale, liens CGU/confidentialité, rationnels de permission | Textes légaux validés + endpoint de consentement |
| **#5** [P0] Guides santé & planification familiale | Listes + détails via `/api/content/categories|articles`, cache, avertissement médical, sources | **Contenu non seedé** (seules les catégories existent) + validation médicale |

### Vague 5 — Finitions P1

| Issue | Travail | Test |
|---|---|---|
| **#29** Tests de contrat + CI | Workflow complet, tests `MockEngine` sur fixtures réelles, tests Compose, tests back-end | CI rouge sur régression volontaire |
| **#32** Cycles antérieurs | Sélecteur de date, édition/suppression, historique | Créer un cycle daté d'il y a 2 mois |
| **#33** Accessibilité / sombre / i18n | `strings.xml` FR/EN, contrastes, tailles de police, TalkBack, thème sombre | Audit TalkBack + passage en anglais |
| **#34** Suppression de compte | Écran + confirmation + purge | **Route `DELETE /api/user` absente** côté back-end |
| **#35** Bêta Google Play | Signature release, AAB, fiche Play, formulaire Data Safety, politique de confidentialité en ligne | Upload interne + testeurs |

### Vague 6 — P2 (après la sortie)

`#19` dépendances inutilisées · `#27` `FLAG_SECURE` · `#36` nettoyage (`test_nav3.kt`, `.idea`, docs) · `#37` illustrations · `#38` crash reporting respectueux (consentement + scrubbing) · `#39` Baseline Profile · `#28` modularisation (à ne pas faire avant la sortie).

---

## 6. Suivi

| Issue | Vague | Statut |
|---|---|---|
| #2 | V1 | à faire |
| #4 | V1 | à faire |
| #15 | V1 | à faire |
| #13 | V1 | à faire |
| #3 | V2 | à faire |
| #14 | V2 | à faire |
| #31 | V2 | à faire |
| #11 | V2 | à faire |
| #6 | V3 | à faire |
| #23 | V3 | à faire |
| #30 | V3 | à faire |
| #7 | V3 | à faire |
| #12 | V4 | à faire |
| #8 | V4 | à faire |
| #5 | V4 | à faire |
| #29 | V5 | à faire |
| #32 | V5 | à faire |
| #33 | V5 | à faire |
| #34 | V5 | à faire |
| #35 | V5 | à faire |
| #19 · #27 · #36 · #37 · #38 · #39 · #28 | V6 | à faire |

Légende : `à faire` → `en cours` → `PR ouverte` → `mergée / issue fermée`.

---

## 7. Décisions actées

| Sujet | Décision |
|---|---|
| Back-end | **Hors périmètre** : géré et déployé par une autre personne. Aucun fichier `clea-backend` modifié, aucun serveur local. Deux corrections à lui transmettre : réécriture nginx (`try_files … /index.php?$query_string`) et certificat TLS non auto-signé. |
| Design system | **Palette officielle Teal / Sauge / Corail** (`#006765` / `#2A6A46` / `#B25D3D`, cf. `PALETTE.md`, #51), thème clair + sombre. Police Plus Jakarta Sans à embarquer avec #33. |
| GitHub | **`gh` installé et authentifié** → je crée et merge les PR (squash), tu valides visuellement sur l'appareil. |
| Firebase (#30) | Projet + `google-services.json` à fournir le moment venu. |
| Contenus (#5, #8, #12) | Textes et validation médicale/légale à fournir par l'équipe produit. |
