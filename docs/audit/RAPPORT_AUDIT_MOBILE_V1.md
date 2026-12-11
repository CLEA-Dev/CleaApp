# Audit de l'application mobile CLEA — V1.0 « Essentials »

**Dépôt audité :** `mobile-app` — branche `main`, commit `7d20cea` (« commit d'amelioration »)
**Date de l'audit :** 2 décembre 2026
**Périmètre :** application Android native Kotlin / Jetpack Compose, V1.0 uniquement, avec vérification de la modularité pour les versions suivantes.
**Mode :** lecture seule. Aucun fichier du projet n'a été modifié, à l'exception de ce rapport. Aucune commande de build, de signature ou de publication n'a été exécutée (environnement sans JDK ni SDK Android — voir §16).

> **Convention de lecture.** Les faits observés sont cités avec leur chemin et, quand utile, leur numéro de ligne. Les recommandations sont explicitement introduites par « Recommandation ». Les points déduits du code back-end mais non exécutés sont signalés comme tels. Les statuts utilisés sont uniquement : ✅ Terminé, 🟡 Partiel, 🔴 Absent, ⚪ Non vérifié, ➕ Hors périmètre V1.

---

## 1. Résumé exécutif

**État global.** Squelette Compose crédible (auth, profil, cache Room, écrans cycle), jeton chiffré et R8 actif, mais V1 non utilisable de bout en bout.
**Avancement V1 : 32 %** (21 UC à 70 %, 7 ENF à 20 %, industrialisation à 10 % ; 2 ✅, 9 🟡, 10 🔴 ; méthode au §3).
**Cinq risques principaux :**
1. Module cycle sans `Authorization` → 401 sur tous les appels (`MenstrualApiService.kt`).
2. Contrat divergent (mood, stats nullables, confiance, PATCH/PUT) → dashboard, saisie et mot de passe cassés.
3. Room non chiffrée et déconnexion qui conserve les données de santé.
4. Aucune saisie hors ligne, synchronisation ni notification J-1.
5. Guides, planification familiale, consentement et mot de passe oublié absents.
**Verdict : loin d'être prêt** pour une bêta publique ; seuls connexion/inscription et consultation du profil sont démontrables.

---

## 2. Informations techniques relevées

### 2.1 Chaîne de build et versions

| Élément | Valeur observée | Preuve |
|---|---|---|
| Module Gradle | `:app` uniquement | `settings.gradle.kts:25-26` |
| Kotlin (catalogue) | `2.1.0` | `gradle/libs.versions.toml:9` |
| AGP | `9.1.1` | `gradle/libs.versions.toml:2` |
| Gradle wrapper | `9.3.1` | `gradle/wrapper/gradle-wrapper.properties` |
| JVM du daemon | `21` | `gradle/gradle-daemon-jvm.properties` |
| `compileSdk` / `targetSdk` | `37` / `37` | `app/build.gradle.kts:19,24` |
| `minSdk` | `24` | `app/build.gradle.kts:23` |
| `versionCode` / `versionName` | `1` / `1.0` | `app/build.gradle.kts:25-26` |
| Compose BOM | `2024.09.00` | `gradle/libs.versions.toml:10` |
| Navigation | Navigation 3 `1.1.4` + `navigation-compose 2.8.5` (les deux) | `gradle/libs.versions.toml:22-27` |
| Room | `2.8.4` | `gradle/libs.versions.toml:15` |
| Ktor client | `3.5.2` | `gradle/libs.versions.toml:14` |
| Koin | `4.2.2` | `gradle/libs.versions.toml:17` |
| DataStore Preferences | `1.2.1` | `gradle/libs.versions.toml:12` |
| Coil | `2.6.0` | `gradle/libs.versions.toml:13` |
| KSP | `2.1.0-1.0.29` | `gradle/libs.versions.toml:16` |
| Java source/target | `11` | `app/build.gradle.kts:51-54` |

**Constat.** Le projet compile en Java 11 alors que le daemon Gradle est en JDK 21 et que le wrapper est Gradle 9.3.1. Aucun `jvmTarget` Kotlin n'est déclaré. Avec AGP 9, le support Kotlin est intégré et le plugin `org.jetbrains.kotlin.android` n'est pas appliqué ; le catalogue déclare pourtant Kotlin 2.1.0. Les journaux `.kotlin/errors/*.log` (versionnés) mentionnent Kotlin **2.2.21** et des échecs de compilation incrémentale avec des chemins Windows (`F:\project\CleaApp\...`), ce qui révèle une dérive d'environnement. Les API Navigation 3 1.1.4 et `material3-adaptive-navigation3` 1.3.0-rc01 sont récentes ; leur compatibilité avec Compose BOM 2024.09 n'a pas été vérifiée par compilation. **La compilation n'a pas pu être vérifiée** (pas de JDK, pas de SDK, pas de `local.properties`). C'est un risque de build à traiter avant toute estimation de charge.

### 2.2 Dépendances principales et dépendances inutiles

Présentes et utilisées : Compose Material 3, Material 3 Adaptive Navigation Suite, Navigation 3, Kotlinx Serialization, Ktor Android + ContentNegotiation + Logging, Room + KSP, Koin, DataStore, Core Splashscreen.

Présentes mais **non utilisées ou redondantes** (constat, pas bloquant) :
- `coil-compose` : aucune occurrence de `AsyncImage`/`Coil` dans `app/src/main/java`.
- `androidx.navigation:navigation-compose` : le code utilise `NavDisplay` de Navigation 3 (`ui/navigation/AppNavigation.kt:6`), pas `NavHost`.
- `androidx.core:core-splashscreen` : aucune utilisation de `installSplashScreen()` ; le splash est un composable maison (`ui/auth/splash/SplashScreen.kt`).
- `androidx.compose.material3.adaptive:adaptive-core`, `adaptive-layout`, `adaptive-navigation` : seule la `adaptive-navigation-suite` est importée (`ui/home/MainScreen.kt:12`).
- `ktor-client-serialization` : la sérialisation passe par `ContentNegotiation` + `kotlinx-json` (`di/networkModule.kt:25-30`).
- `material-icons-extended` : très volumineux ; quelques icônes seulement sont utilisées. R8 peut en retirer une partie, mais le coût de compilation et le risque de taille restent.

**Absentes et pourtant nécessaires à la V1 :** WorkManager, Firebase Messaging / Google Services, SQLCipher (ou équivalent), bibliothèque de notifications, éventuellement Paging. Aucune dépendance de paiement, visioconférence, IA ou Marketplace n'est présente — c'est un point positif pour la légèreté.

### 2.3 Architecture et conventions

- **Un seul module**, paquets par couche : `data/`, `domain/`, `di/`, `ui/` (`app/src/main/java/com/drcmind/cleaapp/`). L'UI est ensuite organisée par fonctionnalité (`ui/auth`, `ui/menstrual`, `ui/profile`, `ui/home`).
- **MVVM** avec `StateFlow` dans les ViewModels ; **repository interfaces** dans `domain/repository` et implémentations dans `data/repository` ; **Koin** pour l'injection (`CleaApp.kt:13-20`, `di/AppModule.kt`).
- Pas de couche « use cases » ; la logique métier est répartie entre les ViewModels, les extensions de `domain/model/MenstrualModels.kt` et les repositories.
- Nommage : `SignInScreen`/`SignInViewModel` désignent en réalité l'**inscription** (le login est `LoginScreen`) — ambiguïté à corriger.
- Fichier `di/networkModule.kt` en minuscule, contraire à la convention des autres fichiers (`AppModule.kt`).
- Fichier parasite `test_nav3.kt` à la racine, encodé UTF-16, contenant une seule ligne `import androidx.navigation3.*` ; il n'est dans aucun source set mais pollue le dépôt.
- `.idea/` et `.kotlin/errors/` sont versionnés (voir `git ls-files`), ce qui n'est pas souhaitable.

### 2.4 Manifeste Android

`app/src/main/AndroidManifest.xml` (28 lignes) :
- Permission unique : `android.permission.INTERNET` (ligne 5).
- `android:allowBackup="false"` (ligne 9) — bon point.
- Une seule activité `MainActivity`, exportée, lanceur (lignes 15-25).
- **Aucune** permission `POST_NOTIFICATIONS`, aucun service `FirebaseMessagingService`, aucun receiver, aucun canal de notification, aucun `networkSecurityConfig`, aucun `usesCleartextTraffic`, aucun deep link `clea://`.
- Thème de démarrage : `@style/Theme.CleaApp`, parent `android:Theme.Material.Light.NoActionBar` (`res/values/themes.xml:4`), donc thème plateforme clair, pas de splash screen API.

### 2.5 Variantes, signature et R8

- Deux build types seulement, `debug` et `release` ; pas de flavors (`app/build.gradle.kts:41-50`).
- Release : `isMinifyEnabled = true`, `isShrinkResources = true` (lignes 43-44), ProGuard `proguard-android-optimize.txt` + règles maison.
- Signature release conditionnelle à l'existence de `keystore.properties` (lignes 10-15, 30-39) ; le fichier est ignoré par `.gitignore`, absent du dépôt. Aucune clé n'a été lue.
- `proguard-rules.pro` conserve les sérialiseurs Kotlinx et les numéros de ligne ; correct pour Ktor/serialization.
- `debuggable` n'est pas déclaré ; la valeur par défaut release est `false`.

### 2.6 Documentation existante

Un seul document : `README.md` (273 lignes). Il est **optimiste par rapport au code** :
- Il annonce `Target SDK 35` alors que le build déclare 37 (README:13 vs `app/build.gradle.kts:24`).
- Il décrit `HomeScreen.kt` et `TokenManager.kt`, qui n'existent pas dans l'arborescence réelle.
- Il affirme « DataStore chiffré » (README:227) alors que seul le champ jeton est chiffré ; le nom et l'e-mail sont en clair (`AuthDataStore.kt:51-56`).
- Il affirme « Offline-first : Room pour le cache local » (README:226), alors que les écritures sont exclusivement réseau et qu'aucune synchronisation n'existe.
- Il annonce des captures d'écran « à venir » (README:231-233). Aucun dossier `docs/` n'existait avant ce rapport.

---

## 3. Tableau de couverture des cas d'utilisation V1

### 3.1 Méthode de calcul de l'avancement

- **Fonctionnel (70 %)** : 21 UC de la section 3.1. Barème : ✅ = 1, 🟡 = 0,5, 🔴 = 0, ➕ exclu. Score : `(2 × 1 + 9 × 0,5) / 21 = 6,5 / 21 = 31,0 %`.
- **Non fonctionnel (20 %)** : 7 exigences. Barème : ✅ = 1, 🟡 = 0,5, 🔴 = 0 ; trois exigences très partielles (P2, E1 et T2) sont rétrogradées à 0,25 pour refléter l'absence de la partie critique. Score : `4 × 0,5 + 3 × 0,25 = 2,75 / 7 = 39,3 %`.
- **Industrialisation (10 %)** : tests automatisés, CI, préparation Play. Score estimé : `20 %` (18 tests unitaires, aucune CI, aucun livrable Play).
- **Score global** : `0,70 × 31,0 + 0,20 × 39,3 + 0,10 × 20 = 31,5 %`, arrondi à **32 %**.

Ce chiffre mesure le **code présent**, pas l'utilisabilité : à cause des bloqueurs P0 décrits plus bas, la part réellement démontrable de bout en bout est plus proche de 10-15 %.

### 3.2 Tableau UC

| Code | Statut | Preuves principales | Écarts constatés | Effort | Prio |
|---|---|---|---|---|---|
| **UC-APP-01** Ouvrir l'application | 🟡 | `ui/auth/splash/SplashScreen.kt:15-28` ; `SplashViewModel.kt:20-34` ; `AuthDataStore.kt:33-35` | Splash maison, pas l'API SplashScreen ; délai artificiel de 1 500 ms ; vérifie seulement la **présence** du jeton, pas sa validité ; un jeton expiré mène à Home ; `MutableSharedFlow` sans replay (course théorique) | S | P1 |
| **UC-APP-02** Consulter le tableau de bord | 🟡 | `ui/menstrual/MenstrualDashboardScreen.kt:87-320` ; `ui/menstrual/components/MenstrualComponents.kt:97-113` | Pas de cartes modules ; en V1 manquent au minimum Mon Cycle, Guides et Planning (Vie Sociale/Femme Leader relèvent de V2+) ; pas d'accès « compte » par menu mais par avatar ; astuce statique non quotidienne ; cloche notifications sans action (ligne 109) ; carte « Analyses » sans action (ligne 275) | M | P0 |
| **UC-APP-03** Naviguer entre les modules | 🟡 | `ui/navigation/AppDestination.kt:5-17` ; `AppNavigation.kt:17-76` ; `ui/home/MainScreen.kt:18-53` | 6 destinations seulement ; aucun écran guides/planning ; onglets Leadership/Tempo/Marché menant à un texte « en cours de développement » ; back stack `remember { mutableStateListOf }` non sauvegardable ; pas de deep links | M | P1 |
| **UC-AUTH-01** Créer un compte | 🟡 | `ui/auth/login/SignInScreen.kt` ; `SignInViewModel.kt:40-84` ; `AuthRepositoryImpl.kt:48-65` | Inscription réelle et jeton enregistré, mais retour à l'écran de connexion au lieu de l'accueil ; case CGU non persistée ni envoyée ; politique de mot de passe non expliquée côté client ; boutons Google/Apple sans action | M | P1 |
| **UC-AUTH-02** Se connecter | ✅ | `LoginScreen.kt` ; `LoginViewModel.kt:32-62` ; `AuthRepositoryImpl.kt:26-46` | Validation e-mail/mot de passe, chargement, erreurs de champ et globale, stockage du jeton. Reste à traiter ailleurs : expiration 401, messages réseau techniques, absence de test | — | — |
| **UC-AUTH-03** Récupérer son mot de passe | 🔴 | `LoginScreen.kt:116` (`onClick = { /* TODO */ }`) | Aucun écran, aucune destination, aucun appel API. Le back-end n'expose pas non plus de route de réinitialisation (`routes/api.php`) | M | P0 |
| **UC-AUTH-04** Se déconnecter | 🟡 | `ProfileViewModel.kt:72-77` ; `AuthRepositoryImpl.kt:84-97` | Le jeton et l'utilisateur sont effacés, retour à Login. **La base Room de santé, les cookies et d'éventuelles données en attente ne sont pas effacés** ; pas de confirmation | S | P0 |
| **UC-CYCLE-01** Enregistrer les données menstruelles | 🟡 | `MenstrualDashboardScreen.kt:198-250` ; `AddLogBottomSheet.kt` ; `CompleteCycleDialog.kt` ; `MenstrualRepositoryImpl.kt:25-102` | Démarrage limité à aujourd'hui, pas de sélecteur de date des dernières règles ; pas d'historique ; validation absente (nombres, plages) ; `CompleteCycleDialog` retombe silencieusement sur 28/5 ; la saisie quotidienne envoie `mood=NEUTRAL` refusé par le back-end (`NORMAL`) ; appels sans Bearer | L | P0 |
| **UC-CYCLE-02** Calculer les prédictions | 🟡 | `MenstrualRepositoryImpl.kt:145-181` ; `DashboardDto`/`PredictionDto` | Calcul **uniquement serveur** ; aucun moteur local testable ; prédictions non persistées ; hors ligne `predictions = null` (ligne 178) ; divergence de contrat sur les champs nullables et la confiance | L | P0 |
| **UC-CYCLE-03** Consulter le calendrier | 🟡 | `MenstrualCalendar.kt:21-137` ; `MenstrualDashboardScreen.kt:231-235` | Grille maison avec navigation mensuelle ; seulement deux pastilles (règles/fertilité), pas d'ovulation, pas de légende, information portée par la couleur seule ; `periodDays` reçoit **tous** les jours du cycle, pas seulement les jours de flux ; le tableau de bord back-end ne charge pas `cycle_days`, donc la liste est vide en pratique ; l'endpoint `/api/calendar` n'est pas utilisé | M | P0 |
| **UC-CYCLE-04** Configurer les alertes | 🔴 | Aucun écran ni préférence locale | Le back-end expose `/api/notification-preferences` et `reminder_lead_days`, mais le mobile n'a ni écran ni modèle ni appel | M | P0 |
| **UC-CYCLE-05** Recevoir une notification J-1 | 🔴 | `AndroidManifest.xml:5` (INTERNET seulement) | Pas de `POST_NOTIFICATIONS`, pas de canal, pas de FCM, pas de service, pas d'enregistrement de jeton, pas de notification locale, pas de deep link. Le back-end sait envoyer des FCM (`SendCycleReminders`, `FcmChannel`) mais le mobile n'est pas branché | L | P0 |
| **UC-CYCLE-06** Guide dysménorrhée | 🔴 | Aucun écran ni contenu | Contenu absent ; aucune API contenu côté mobile ; le back-end a une bibliothèque d'articles publiable | M | P0 |
| **UC-CYCLE-07** Guide d'hygiène globale | 🔴 | `MenstrualComponents.kt:97-113` (une seule astuce statique) | Pas d'écran de guide, pas de rotation quotidienne, pas de contenu embarqué/caché ; l'astuce est en dur dans le composable | M | P0 |
| **UC-PLAN-01** Ressources de planification familiale | 🔴 | Aucun écran ni contenu | Aucune API contenu côté mobile ; la catégorie `planning-familial` existe côté back-end (`ContentCategorySeeder.php`) mais n'est pas consommée | M | P0 |
| **UC-USER-01** Consulter les informations du compte | ✅ | `ProfileScreen.kt:90-125` ; `ProfileViewModel.kt:26-39` ; `AuthRepositoryImpl.kt:67-82` | Lecture réelle via `/api/user`, cache local en secours, états chargement/erreur. La modification du profil (V4) est déjà présente, ce qui est hors périmètre V1 | — | — |
| **UC-USER-05** Gérer les autorisations et le consentement | 🔴 | Aucun écran ; case CGU de `SignInScreen.kt:198-209` purement locale | Pas de permission notifications, pas de consentement enregistré, pas de lien politique de confidentialité, pas de gestion du refus, pas d'écran de paramètres | M | P0 |
| **UC-OFF-01** Calendrier hors ligne | 🟡 | `MenstrualRepositoryImpl.kt:151-180` ; `CleaDatabase.kt` | Repli Room pour le cycle actif et les statistiques ; **prédictions non persistées** donc pas de fertilité/ovulation hors ligne ; pas d'indicateur hors ligne ; calendrier réel vide (voir UC-CYCLE-03) | M | P0 |
| **UC-OFF-03** Modifier les données hors ligne | 🔴 | `MenstrualRepositoryImpl.kt:25-135` | Toutes les mutations sont réseau d'abord ; aucun identifiant client (UUID), aucune file d'attente, aucun brouillon local ; impossible de créer/modifier un cycle sans réseau | L | P0 |
| **UC-OFF-04** Synchroniser les données | 🔴 | Aucune dépendance WorkManager, aucun worker | Pas de contrainte réseau, pas de reprise, pas de backoff, pas de synchronisation au retour du réseau | L | P0 |
| **UC-OFF-05** Reprendre après reconnexion | 🔴 | Aucun code de conflit/statut | Pas de résolution de conflits, pas d'état par enregistrement, pas de feedback « non synchronisé », pas de reprise après coupure | L | P0 |

**Décompte :** 2 ✅, 9 🟡, 10 🔴 (21 UC). Les 10 UC absents sont tous des obligations V1.

---

## 4. Couverture des exigences non fonctionnelles

| Code | Statut | Preuves | Écarts | Effort | Prio |
|---|---|---|---|---|---|
| **ENF-S1 / S2** Chiffrement et confidentialité | 🟡 | Jeton : AES-GCM + Keystore (`TokenCipher.kt:12-57`, `AuthDataStore.kt:45-49`) ; `allowBackup=false` (`AndroidManifest.xml:9`) | **Base Room en clair** (`AppModule.kt:24-30`, `CleaDatabase.kt`), nom/e-mail en clair dans DataStore, déconnexion qui ne purge pas la santé, pas de `FLAG_SECURE`, pas de consentement, pas de politique de confidentialité, pas de `dataExtractionRules` | M | P0 |
| **ENF-S3** HTTPS/TLS | 🟡 | `ApiConfig.kt:4` (`https://clea.hercialabs.com`) ; logs HTTP `NONE` en release (`networkModule.kt:39`) | Pas de `networkSecurityConfig`, pas de `usesCleartextTraffic` explicite, pas de certificate pinning, pas de configuration par variante ; confiance dans le défaut Android (cleartext bloqué pour target 37) | S | P1 |
| **ENF-P1** Réactivité | 🟡 | Appels Ktor suspendus, Room suspendu, `async` pour les trois chargements (`MenstrualViewModel.kt:44-54`) | Délai artificiel de 1,5 s au splash ; aucun baseline profile ; aucun test de démarrage ; pas de timeouts explicites ; pas de mesure sur appareil modeste ; écran de chargement parfois remplacé par un faux état « Aucun cycle actif » | M | P1 |
| **ENF-P2** Mode déconnecté | 🟡 | Cache Room des cycles/jours/symptômes ; repli `getDashboard()` (`MenstrualRepositoryImpl.kt:151-180`) | Consultation partielle seulement : prédictions absentes, calendrier réel vide, aucune écriture hors ligne, aucune synchronisation, aucun indicateur d'état | L | P0 |
| **ENF-E1** Interface inclusive | 🟡 | Textes français, icônes, boutons 50-56 dp, `contentDescription` sur certains icônes, thème sombre défini (`Theme.kt:48-68`) | Textes majoritairement en dur (un seul `app_name` dans `strings.xml`) ; calendrier par couleur seule ; `contentDescription = null` sur des actions (cloche, ajout) ; contrastes cassés en mode sombre (carte blanche + texte clair, `OnboardingScreen.kt:141-180` ; bouton social blanc, `SocialLoginButton.kt:33-35`) ; emojis et libellés anglais (`AddLogBottomSheet.kt:139-156`) ; pas de test TalkBack ; pas de `imePadding` | M | P0 |
| **ENF-T1** APK léger | 🟡 | R8 + shrinkResources (`app/build.gradle.kts:43-44`) ; minSdk 24 ; pas de bibliothèque native ; ressources 296 Ko | Taille non mesurée (pas de build) ; dépendances inutiles (Coil, navigation-compose, adaptive extras, core-splashscreen, material-icons-extended) ; pas de baseline profile ; pas d'ABI split (aucune ABI native, donc peu d'impact) | S | P1 |
| **ENF-T2** Économie de données | 🟡 | Requêtes Ktor ponctuelles, pas de boucle de rafraîchissement | Trois appels réseau à chaque `refreshAll` (symptômes + dashboard + user) et à chaque mutation ; appel CSRF inutile (404) à chaque login/register/logout/update ; prédictions non cachées ; pas de synchronisation par lots ; pas de compression/config cache explicite ; pas de WorkManager | M | P1 |

---

## 5. Inventaire des écrans et de la navigation

### 5.1 Graphe de navigation

`AppDestination` (`ui/navigation/AppDestination.kt:5-17`) déclare : `Splash`, `Onboarding`, `Login`, `SignIn` (inscription), `Home`, `Profile`. Le back stack est une `mutableStateListOf` initialisée sur `Splash` (`AppNavigation.kt:17`). Les transitions sont :
`Splash → Onboarding|Login|Home` ; `Onboarding → Login` ; `Login → Home` ou `SignIn` ; `SignIn → Login` ; `Home → Profile` ; `Profile → Login` (logout) ou retour.

Aucun argument de navigation, aucun deep link, aucun nested graph. `NavDisplay` est utilisé sans `rememberNavBackStack` ni état sauvegardable ; le comportement du bouton retour système n'a pas pu être testé sur appareil (⚪ non vérifié), mais l'état est perdu à la mort du processus.

### 5.2 Tableau des écrans

| Écran / composant | Fichier | ViewModel | Source de données | Atteignable | Statut |
|---|---|---|---|---|---|
| Splash | `ui/auth/splash/SplashScreen.kt` | `SplashViewModel` | `AuthDataStore` (jeton, onboarding) | Oui, au lancement | 🟡 |
| Onboarding | `ui/auth/onboarding/OnboardingScreen.kt` | Aucun (DataStore injecté directement) | `AuthDataStore` + 3 pages en dur | Oui si onboarding non terminé | 🟡 (illustrations « Illustration ») |
| Connexion | `ui/auth/login/LoginScreen.kt` | `LoginViewModel` | `AuthRepository` → Ktor | Oui | ✅ |
| Inscription | `ui/auth/login/SignInScreen.kt` | `SignInViewModel` | `AuthRepository` → Ktor | Oui depuis Login | 🟡 |
| Coquille accueil | `ui/home/MainScreen.kt` | Aucun (état local) | 4 onglets, 1 seul contenu | Oui après login | 🟡 |
| Tableau de bord cycle | `ui/menstrual/MenstrualDashboardScreen.kt` | `MenstrualViewModel` | `MenstrualRepository` → Ktor + Room | Oui, onglet Cycle | 🟡 |
| Profil | `ui/profile/ProfileScreen.kt` | `ProfileViewModel` | `AuthRepository` → Ktor + cache | Oui via avatar | ✅ (lecture) / ➕ (édition V4) |
| Feuille « Noter ma journée » | `ui/menstrual/components/AddLogBottomSheet.kt` | Parent `MenstrualViewModel` | API `POST /days` | Oui si cycle actif | 🟡 |
| Dialogue « Terminer le cycle » | `ui/menstrual/components/CompleteCycleDialog.kt` | Parent `MenstrualViewModel` | API `POST /complete` | Oui si cycle actif | 🟡 |
| Calendrier | `ui/menstrual/components/MenstrualCalendar.kt` | Aucun (props) | Jours du cycle + prédictions | Intégré au dashboard | 🟡 |
| Onglets Leadership / Tempo / Marché | `MainScreen.kt:43-52` | Aucun | Texte en dur « en cours de développement » | Oui depuis la barre | ➕ (V2+) mais **placeholders visibles** |

### 5.3 Écrans manquants pour la V1

- Mot de passe oublié (UC-AUTH-03).
- Paramètres des alertes menstruelles (UC-CYCLE-04).
- Écran des permissions et du consentement (UC-USER-05).
- Guide dysménorrhée, liste + détail (UC-CYCLE-06).
- Guide d'hygiène, liste + détail (UC-CYCLE-07).
- Ressources de planification familiale, liste + détail (UC-PLAN-01).
- Historique des cycles et édition d'un cycle (UC-CYCLE-01).
- Calendrier plein écran avec légende et accès aux détails d'un jour (UC-CYCLE-03).
- Indicateur/écran de synchronisation et de données en attente (UC-OFF-04/05).
- Menu compte/paramètres avec politique de confidentialité, CGU, suppression de compte (UC-USER-05 + exigence Play).
- Cartes modules du tableau de bord (UC-APP-02).

---

## 6. Données locales et réseau

### 6.1 Room

**Base** : `data/local/room/CleaDatabase.kt:8-20`, version `1`, `exportSchema = false`, aucune migration, aucun chiffrement.

| Table | Entité | Champs | Remarques |
|---|---|---|---|
| `cycles` | `CycleEntity.kt:6-15` | `id` (PK String), `startDate`, `endDate?`, `cycleLength?`, `periodLength?`, `status` (String), `notes?` | Pas d'index sur `startDate`/`status` ; identifiant généré par le serveur (ULID), donc inutilisable pour une création hors ligne |
| `cycle_days` | `DayEntity.kt:8-31` | `id`, `cycleId` (FK CASCADE, index), `date`, `flow`, `painLevel?`, `mood?`, `temperature?`, `weight?`, `medications?`, `notes?` | Pas d'index unique `(cycleId, date)` alors que le serveur refuse les doublons |
| `symptoms` | `SymptomEntity.kt:6-13` | `id`, `name`, `slug`, `description?`, `icon?` | Catalogue global, non lié à un utilisateur |
| `day_symptoms` | `DaySymptomCrossRef.kt:7-29` | `dayId`, `symptomId` (PK composite, FK CASCADE, index) | Table et méthode `insertDaySymptomCrossRef` **jamais utilisées** par les repositories |

**DAO** (`MenstrualDao.kt:8-72`) : lectures `getCyclesFlow` (jamais collecté par l'UI), `getAllCycles`, `getCycleById`, `getActiveCycle`, `getCompletedCycles`, `getActiveCycleDays`, `getDaysForCycle`, `getAllSymptoms`, `getSymptomsForDay` ; écritures `insertCycles`, `insertCycle`, `insertDays`, `insertDay`, `insertSymptoms`, `insertDaySymptomCrossRef` ; suppressions `deleteCycle`, `deleteDay`. Aucun `TypeConverter` (les enums sont convertis en `String` par les mappers). Aucune table de synchronisation, aucun champ `updatedAt`/`dirty`/`pending`, aucun `@Transaction` pour les écritures multi-tables.

**Constats/écarts** :
- Chiffrement absent : le fichier `clea_db` est lisible sur un appareil rooté ou via une sauvegarde physique. Pour des données de cycle, c'est un risque critique (ENF-S1/S2).
- `exportSchema=false` et version 1 : aucune histoire de schéma, aucune migration. Toute évolution (chiffrement, outbox, prédictions) devra être anticipée maintenant.
- Les cycles distants sont insérés mais les cycles locaux supprimés côté serveur ne sont jamais purgés ; les jours retirés côté serveur non plus. Risque de données fantômes.
- Les prédictions ne sont pas des entités Room ; elles ne sont jamais persistées.
- Le mapper `CycleDto.toEntity()` (`MenstrualMapper.kt:82-92`) ignore `cycleDays` : les jours ne sont donc jamais persistés par `getCycles()`, et `getDashboard()` les reçoit vides (voir §6.4.7).
- Les `Flow` ne sont pas utilisés pour observer les changements : l'UI doit rappeler `refreshAll`, ce qui casse la réactivité et la source de vérité unique.

### 6.2 Réseau

- Client Ktor Android (`di/networkModule.kt:20-52`), base URL `https://clea.hercialabs.com` (`ApiConfig.kt:4`), JSON `ignoreUnknownKeys`, `prettyPrint`, cookies `AcceptAllCookiesStorage`.
- **Aucun intercepteur d'authentification global.** `AuthApi` ajoute manuellement `Authorization: Bearer` pour `/api/user`, `/api/user/password` et `/api/logout` (`AuthApi.kt:63-102`). **`MenstrualApiService` n'ajoute jamais d'en-tête** (`MenstrualApiService.kt:13-68`).
- Timeouts non configurés (valeurs par défaut de Ktor), aucun retry, aucun backoff, aucune gestion centralisée des 401/422/429/5xx, aucun rafraîchissement de jeton.
- Logging Ktor : `LogLevel.ALL` en debug, `NONE` en release (`networkModule.kt:33-40`). En debug, les corps de requête (identifiants, données de santé) sont journalisés.
- Cookies : `AcceptAllCookiesStorage` en mémoire ; le client ne les persiste pas et ne les nettoie pas à la déconnexion.
- `getCsrfToken()` appelle `GET /sanctum/csrf-token` (`AuthApi.kt:26-39`) ; cette route n'existe pas dans `routes/api.php` du back-end (la route standard Sanctum est `/sanctum/csrf-cookie`). L'appel est donc un 404 silencieux, coûteux et inutile pour une API à jeton.

### 6.3 Endpoints appelés par le mobile et comparaison au back-end

Le back-end Laravel 13 est disponible dans `../backend` ; il a été lu sans lire `.env` ni secrets.

| # | Appel mobile | Fichier mobile | Route back-end | Verdict |
|---|---|---|---|---|
| 1 | `GET /sanctum/csrf-token` | `AuthApi.kt:28` | Absente de `routes/api.php` (standard : `/sanctum/csrf-cookie`) | 🔴 404 / inutile |
| 2 | `POST /api/login` | `AuthApi.kt:42` | `POST /api/login` | ✅ |
| 3 | `POST /api/register` | `AuthApi.kt:53` | `POST /api/register` | ✅ |
| 4 | `GET /api/user` | `AuthApi.kt:64` | `GET /api/user` | ✅ |
| 5 | `PATCH /api/user` | `AuthApi.kt:71` | `PATCH /api/user` | ✅ |
| 6 | `PATCH /api/user/password` | `AuthApi.kt:83` | **`PUT /api/user/password`** (`routes/api.php:34`) | 🔴 405 |
| 7 | `POST /api/logout` | `AuthApi.kt:95` | `POST /api/logout` | ✅ |
| 8 | `GET /api/cycles` | `MenstrualApiService.kt:13` | `GET /api/cycles` | ✅ route, 🔴 sans Bearer |
| 9 | `POST /api/cycles` | ligne 15 | `POST /api/cycles` | ✅ route, 🔴 sans Bearer |
| 10 | `GET /api/cycles/{id}` | ligne 20 | `GET /api/cycles/{cycle}` | ✅ route, 🔴 sans Bearer |
| 11 | `PUT /api/cycles/{id}` | ligne 22 | `PUT /api/cycles/{cycle}` | ✅ route, 🔴 sans Bearer |
| 12 | `DELETE /api/cycles/{id}` | ligne 27 | `DELETE /api/cycles/{cycle}` | ✅ route, 🔴 sans Bearer |
| 13 | `POST /api/cycles/{id}/complete` | ligne 29 | `POST /api/cycles/{cycle}/complete` | ✅ route, 🔴 sans Bearer |
| 14 | `GET /api/cycles/{id}/days` | ligne 40 | `GET /api/cycles/{cycle}/days` | ✅ route, 🔴 sans Bearer |
| 15 | `POST /api/cycles/{id}/days` | ligne 42 | `POST /api/cycles/{cycle}/days` | ✅ route, 🔴 sans Bearer |
| 16 | `PUT /api/cycles/{id}/days/{dayId}` | ligne 47 | `PUT /api/cycles/{cycle}/days/{day}` | ✅ route, 🔴 sans Bearer |
| 17 | `DELETE /api/cycles/{id}/days/{dayId}` | ligne 53 | `DELETE /api/cycles/{cycle}/days/{day}` | ✅ route, 🔴 sans Bearer |
| 18 | `POST /api/cycles/{id}/days/{dayId}/symptoms` | ligne 55 | `POST /api/cycles/{cycle}/days/{day}/symptoms` | ✅ route, 🔴 sans Bearer |
| 19 | `GET /api/symptoms` | ligne 62 | `GET /api/symptoms` | ✅ route, 🔴 sans Bearer |
| 20 | `GET /api/predictions` | ligne 65 | `GET /api/predictions` | ✅ route, 🔴 sans Bearer |
| 21 | `GET /api/dashboard/cycle` | ligne 68 | `GET /api/dashboard/cycle` | ✅ route, 🔴 sans Bearer |

**Endpoints back-end disponibles mais non consommés par le mobile** : `GET /api/calendar` (calendrier complet avec période/fertilité/ovulation), `GET /api/dashboard` (message du jour, prochaines règles, article recommandé), `GET /api/content/categories`, `GET /api/content/articles`, `POST/DELETE /api/device-tokens`, `GET/PATCH /api/notification-preferences`, `GET /api/notifications`, `GET/POST /api/agenda/items`. C'est un gisement de fonctionnalités V1/V2 déjà prêt côté serveur.

### 6.4 Écarts de contrat détaillés

1. **Authentification absente sur le module cycle (bloquant).** `MenstrualApiService` n'ajoute jamais `Authorization`. Le back-end protège toutes les routes `/api/cycles`, `/api/symptoms`, `/api/predictions`, `/api/dashboard/cycle` par `auth:sanctum` (`routes/api.php:30-59`). Les cookies ne sauvent pas la mise : `bootstrap/app.php` n'active pas `statefulApi()`, donc l'authentification par session Sanctum n'est pas appliquée aux requêtes API. Résultat attendu : **401 sur tous les appels cycle**, y compris après un login réussi. Le jeton est pourtant bien stocké et utilisé pour `/api/user`.

2. **Mood incompatible (bloquant pour la saisie quotidienne).** Le mobile envoie `Mood.NEUTRAL` (`data/model/Mood.kt:7-13`, `AddLogBottomSheet.kt:41-42,105`). Le back-end n'accepte que `VERY_BAD`, `BAD`, `NORMAL`, `GOOD`, `VERY_GOOD` (`app/Domains/Health/MenstrualCycle/Enums/Mood.php`). `NEUTRAL` déclenche une 422 ; à l'inverse, un jour renvoyé avec `NORMAL` ne peut pas être désérialisé par l'enum mobile. Le test back-end utilise bien `NORMAL` (`tests/Feature/MenstrualCycleModuleTest.php:207`).

3. **Statistiques nullables côté serveur, non nullables côté mobile.** `DashboardResource` renvoie `average_cycle_length`, `average_period_length` et `cycle_variation` à partir de `$this->predictions?->...` ; pour un nouvel utilisateur sans prédiction, ces champs valent `null`. Le DTO mobile les déclare `Int` non nullables avec valeur par défaut (`StatisticsDto.kt:8-11`). Kotlinx Serialization n'applique pas les valeurs par défaut à un `null` explicite et lève une exception. **Le premier chargement du tableau de bord d'un nouvel utilisateur échoue donc à la désérialisation** (déduit du code back-end, non exécuté).

4. **Confiance sur une échelle 0-100 côté serveur, 0-1 côté mobile.** `PredictionService::calculateConfidence` retourne `round($base * ..., 2)` avec `$base` déjà multiplié par 100 ; la valeur peut valoir 45,0. Le mobile affiche `${(conf * 100).toInt()}%` (`MenstrualComponents.kt:83-91`), soit **4500 %** si le serveur renvoie 45. Les tests mobiles utilisent 0,8/0,85 (`MenstrualModelsTest.kt:32`, `MenstrualMapperTest.kt:165`), ce qui masque l'écart.

5. **Dates de prédiction nullables côté serveur, non nullables côté mobile.** `PredictionResource` peut renvoyer `null` pour `predicted_period_start`, `predicted_period_end`, `predicted_ovulation`, `fertility_start`, `fertility_end` (notamment après suppression du dernier cycle, quand une prédiction vide est persistée). `PredictionDto.kt:11-15` les déclare `String` non nullables. Même problème de désérialisation.

6. **Méthode de mise à jour du mot de passe.** Mobile : `PATCH /api/user/password` (`AuthApi.kt:83`). Back-end : `PUT` (`routes/api.php:34`). 405 attendu.

7. **Journées de cycle absentes du tableau de bord.** `DashboardController` charge le cycle actif via `findActiveForUser()` qui ne fait pas `with('cycleDays')` (`MenstrualCycleRepository.php:18-23`). `CycleResource` n'émet `cycle_days` que si la relation est chargée (`whenLoaded`). Le mobile reçoit donc `cycle_days` absent → `emptyList()` par défaut. Or l'UI calcule les jours de règles depuis `activeCycle.cycleDays` (`MenstrualDashboardScreen.kt:233`). **Le calendrier n'affiche aucun jour de règles réel** dans le flux actuel, et le FAB « Noter ma journée » reste visible (`todayLogged` faux tant que `cycleDays` est vide, ligne 135). Le mobile ne compense pas en appelant `GET /api/cycles/{id}/days` ni `GET /api/calendar`.

8. **Règles vs jours loggés.** Même si les jours étaient présents, le mobile marque **tous** les jours du cycle comme jours de règles (`periodDays = cycleDays.map { it.date }`), alors que le back-end ne considère comme période que `flow != NONE` (`CalendarService.php:35`). Un jour sans flux serait donc affiché à tort comme jour de règles.

9. **CSRF.** L'appel `/sanctum/csrf-token` est un 404 ; l'en-tête `X-XSRF-TOKEN` n'apporte rien à une API Sanctum par jeton. À supprimer ou à remplacer par le mécanisme réellement retenu.

10. **Cycle complet : types.** Le mobile envoie `cycle_length` et `period_length` sous forme de chaînes (`MenstrualApiService.kt:29-37`). Laravel accepte généralement les chaînes numériques pour la règle `integer`, mais il faut le vérifier par un test de contrat ; l'idéal est d'envoyer des entiers.

11. **Statut `CANCELLED`.** L'enum mobile contient `CANCELLED` (`CycleStatus.kt:10`), le back-end seulement `ACTIVE`/`COMPLETED`. Inoffensif tant que le mobile ne l'envoie pas, mais source de divergence.

12. **Champs ignorés.** Le back-end renvoie `median_cycle_length`, `luteal_phase_length`, `method`, `calculated_at`, `user_id`, `created_at`, `updated_at`, `is_active` ; le mobile les ignore grâce à `ignoreUnknownKeys`. Ce n'est pas bloquant, mais le mobile perd des informations utiles (méthode de calcul, longueur lutéale).

### 6.5 Stratégie offline-first réelle

Le repository est **réseau d'abord avec repli lecture** :
- `getCycles`, `getCycle`, `getCycleDays`, `getSymptoms`, `getDashboard` : appel réseau, puis écriture Room ; en cas d'échec, lecture Room (`MenstrualRepositoryImpl.kt:16-23,33-43,77-83,137-143,151-181`).
- Toutes les mutations (`createCycle`, `updateCycle`, `deleteCycle`, `completeCycle`, `addCycleDay`, `updateCycleDay`, `deleteCycleDay`, `attachSymptomsToDay`) appellent l'API **avant** d'écrire en local (`lignes 25-135`). Sans réseau, elles échouent et rien n'est conservé.
- Aucun identifiant généré côté client : les IDs sont des ULID serveur. Un enregistrement créé hors ligne ne peut donc pas être réconcilié simplement.
- Aucun outbox, aucun statut `pending`, aucun `updatedAt`, aucune politique de conflit.
- Aucun indicateur de synchronisation dans l'UI.
- Le premier lancement hors ligne après login affiche un tableau de bord vide et le bouton « Démarrer mon cycle », qui échouera.

---

## 7. Audit détaillé des modules

### 7.1 Authentification

**Ce qui existe et fonctionne (statiquement) :**
- Formulaire de connexion avec validation e-mail par regex (`LoginViewModel.kt:17-19,32-41`), champs obligatoires, mot de passe masqué avec bascule, action clavier, indicateur de chargement (`CleaButton.kt:46-51`), erreurs de champ et erreur globale (`LoginScreen.kt:67-132`).
- Inscription avec nom, e-mail, mot de passe, confirmation, case CGU, validation locale de l'e-mail et de l'égalité des mots de passe (`SignInViewModel.kt:40-56`), erreurs serveur mappées par champ (`AuthRepositoryImpl.kt:149-170`).
- Jeton Sanctum stocké chiffré : AES/GCM/NoPadding, clé AES dans AndroidKeyStore (`TokenCipher.kt:23-56`), IV aléatoire concaténé puis Base64 (`ligne 28`), déchiffrement avec tag 128 bits (`lignes 31-42`). C'est un point fort.
- Déconnexion : appel `POST /api/logout`, puis suppression du jeton et de l'utilisateur (`AuthRepositoryImpl.kt:84-97`), même si l'appel échoue.

**Écarts :**
- **Aucune gestion de l'expiration/révocation.** `isLoggedIn()` ne vérifie que la présence du jeton (`AuthRepositoryImpl.kt:130`). Sur 401, `getUser()` retourne l'utilisateur en cache (`lignes 67-82`) et l'utilisatrice reste apparente connectée. Aucun retour forcé à l'écran de connexion.
- **Déconnexion incomplète** : la base Room, les cookies et les données en attente restent. Pour des données intimes, c'est un défaut de confidentialité.
- **Mot de passe oublié absent** (`LoginScreen.kt:116`), et aucune route back-end.
- **Inscription** : le jeton est enregistré mais l'UI revient à Login (`SignInScreen.kt:47-51`) ; l'utilisatrice doit se reconnecter. La case CGU n'est ni liée à une politique, ni persistée, ni envoyée (`lignes 198-227`). Les boutons Google/Apple sont des `TODO` (`lignes 158-172`) et trompent l'utilisatrice.
- **Politique de mot de passe** : le back-end exige 8 caractères, lettres, chiffres et symboles (`RegisterRequest.php`) ; le mobile ne l'affiche pas et se contente de relayer l'erreur 422. Pour un public à faible littératie numérique, c'est une friction.
- **Messages réseau** : `AuthRepositoryImpl.kt:44` expose `e.message` (souvent en anglais technique), pas un message actionnable.
- **CSRF inutile** : voir §6.4.9.
- **Pas de tests** sur les ViewModels d'authentification ni sur le repository.

### 7.2 Cycle menstruel

**Saisie (UC-CYCLE-01).**
- Démarrage d'un cycle : bouton « Démarrer mon cycle » (`MenstrualComponents.kt:116-134`), appelle `startNewCycle()` avec la date du jour (`MenstrualViewModel.kt:73-85`). Aucun sélecteur de date, donc impossible de déclarer « mes dernières règles ont commencé il y a 3 jours ».
- Clôture : dialogue avec deux champs texte « Durée des règles » et « Durée totale du cycle », valeurs par défaut 5 et 28 (`CompleteCycleDialog.kt:19-42`). Pas de clavier numérique, pas de validation de plage, `toIntOrNull() ?: 28/5` masque les saisies invalides (`ligne 48`), date de fin forcée à aujourd'hui.
- Journal quotidien : flux, humeur, douleur 0-10, symptômes (`AddLogBottomSheet.kt`). **Défaut de flux par défaut `MEDIUM`** même si la personne n'a pas ses règles (`ligne 41`), ce qui fausse les données. **Humeur par défaut `NEUTRAL`** refusée par le serveur.
- Pas d'historique, pas d'édition, pas de suppression, pas de sélection de date. Les méthodes `updateCycleDay`, `deleteCycleDay`, `deleteCycle` existent dans le repository mais ne sont exposées par aucun écran.

**Prédictions (UC-CYCLE-02).**
- Le calcul est **exclusivement côté serveur** : `GET /api/dashboard/cycle` renvoie `predictions` ; `GET /api/predictions` existe mais n'est pas utilisé par l'UI (`MenstrualRepositoryImpl.kt:145-149`).
- Aucune classe de domaine `PredictionEngine`, aucun test de calcul, aucune gestion des cycles irréguliers côté mobile. Le back-end, lui, a un algorithme documenté (moyenne/médiane, exclusion des outliers, phase lutéale, confiance) dans `PredictionService.php`.
- Hors ligne, `predictions = null` (`MenstrualRepositoryImpl.kt:178`) : pas de prochaines règles, pas d'ovulation, pas de fenêtre fertile.
- La confiance est mal affichée (échelle 0-100 vs 0-1).
- La phase est calculée dans `MenstrualModels.kt:84-104` à partir de la date d'ovulation serveur ; sans prédiction, elle retombe sur J14. La description affichée est **toujours** « Votre énergie est au sommet. Moment idéal pour briller et diriger. » (`MenstrualDashboardScreen.kt:212`), y compris en phase menstruelle : information trompeuse.
- Les tests existants couvrent `getCurrentDay`, `getPhaseName` et `getFertilityRange` (9 tests) mais **pas** l'algorithme de prédiction, qui n'existe pas côté mobile.

**Calendrier (UC-CYCLE-03).**
- Composant maison `MenstrualCalendar.kt`, grille 7 colonnes, navigation mois précédent/suivant, en-têtes L M M J V S D.
- Deux pastilles de 6 dp : rouge pour les règles, jaune pour la fertilité (`lignes 130-136`). Pas de marqueur d'ovulation, pas de légende, pas de texte explicatif, pas de `contentDescription`, pas de sélection de jour. L'information est portée par la couleur seule, ce qui est inaccessible aux daltoniennes et à TalkBack.
- `periodDays` est alimenté par **tous** les jours du cycle, et cette liste est vide en pratique à cause du contrat du dashboard (voir §6.4.7). Le calendrier affiche donc au mieux la fenêtre fertile, jamais les règles réelles.
- Aucune utilisation de `GET /api/calendar`, qui fournit pourtant `period`, `fertile`, `ovulation`, `flow`, `type` et `source` par jour (`CalendarService.php`). C'est la source de vérité la plus fiable et elle est ignorée.
- Performance : grille de 42 cellules, pas de problème apparent ; mais le calcul du mois et la mutation de `Calendar` pendant la composition mériteraient un `remember`/état dédié.

**Alertes et notifications (UC-CYCLE-04/05).**
- **Rien côté mobile** : pas de permission `POST_NOTIFICATIONS`, pas de canal, pas de FCM, pas de service, pas d'enregistrement de jeton, pas de préférences, pas de notification locale, pas de deep link.
- Le back-end est prêt : `SendCycleReminders` planifié chaque jour à 07:00 (`routes/console.php`), `PeriodReminderNotification` (J-X) et `PeriodStartingNotification` (jour J), `FcmChannel`, endpoints `device-tokens` et `notification-preferences`. Le délai par défaut est de **2 jours**, pas J-1 ; il est configurable de 0 à 7 jours. La V1 attend J-1 : il faudra régler la préférence par défaut ou l'écran de configuration.
- Le deep link généré est `clea://calendar?month=YYYY-MM` (`PeriodStartingNotification.php`) ; le manifeste n'a **aucun** `intent-filter` pour `clea://` et la navigation n'a pas de destination calendrier. Un clic sur la notification n'ouvrirait pas le bon écran.
- Aucun fallback local : si FCM n'est pas disponible (appareil sans Google Play, économie d'énergie agressive), aucune alerte. Aucun `BroadcastReceiver` `BOOT_COMPLETED`, aucun `AlarmManager`, aucun `WorkManager` pour replanifier des rappels après redémarrage ; aucun dialogue d'exemption d'optimisation de batterie. Le comportement après reboot dépend donc entièrement de FCM/Google Play Services.
- La cloche de l'écran cycle est un bouton sans action (`MenstrualDashboardScreen.kt:109-111`), ce qui suggère à tort une boîte de notifications.

**Guides (UC-CYCLE-06/07).**
- Aucun écran, aucune donnée, aucun cache. Le seul contenu est une carte statique « Boire de l'eau tiède aide à détendre les muscles utérins. » (`MenstrualComponents.kt:97-113`), sans source, sans rotation quotidienne, sans mention de prudence.
- Le back-end possède une bibliothèque de contenu (`/api/content/categories`, `/api/content/articles`) avec une catégorie « Santé menstruelle » et « Planning familial » (`ContentCategorySeeder.php`). Le mobile ne la consomme pas.
- Aucun contenu médical sensible (molécule, dosage) n'a été trouvé dans le code mobile. La seule affirmation médicale est l'astuce ci-dessus, bénigne mais non sourcée.

### 7.3 Notifications

Voir §7.2. En résumé : **absent côté mobile**, prêt côté back-end. Les prérequis Android 13+ (`POST_NOTIFICATIONS`), le canal, le service FCM, l'enregistrement du jeton, le deep link et les préférences sont tous manquants. C'est un UC obligatoire et un bloqueur de sortie.

### 7.4 Contenus éducatifs

- **Guides dysménorrhée et hygiène** : absents. Aucune vue, aucun modèle, aucun repository, aucune API.
- **Planification familiale** : absente. La catégorie back-end existe, aucun article n'est seedé dans `database/seeders` (seules les catégories le sont) ; il faudra rédiger/valider le contenu et le publier.
- **Astuce quotidienne** : statique, non rotative, non liée à une date. Le back-end fournit `clea_message` dans `/api/dashboard` et un `CleaMessageSeeder` avec des messages FR/EN ; le mobile ignore cet endpoint.
- **Accessibilité du contenu** : aucun texte long, aucune image, aucun mode « lire à voix haute », aucune taille de police dédiée. Pour un public à faible littératie, les guides devront être courts, illustrés et testés.
- **Gouvernance médicale** : aucun avertissement « ceci ne remplace pas un avis médical », aucune source, aucune date de revue. À corriger avant publication, surtout pour la dysménorrhée et la planification familiale.

### 7.5 Tableau de bord

- Le « dashboard » réel est l'écran `MenstrualDashboardScreen`, premier onglet de `MainScreen`. Il contient : salutation, carte astuce, carte cycle, bannière de prédiction, calendrier, bouton de clôture, deux cartes d'action.
- **Pas de cartes modules** telles que prévues par le SDD. En V1, il manque au minimum Mon Cycle, Guides et Planning Familial ; Vie Sociale et Femme Leader relèvent de V2+. Les onglets Leadership/Tempo/Marché sont des placeholders ; « Planning Familial » n'existe nulle part.
- L'accès au compte se fait par l'avatar, pas par un menu de paramètres. La cloche ne fait rien. La carte « Analyses » ne fait rien.
- L'astuce n'est pas quotidienne. Les prévisions ne s'affichent que si le réseau a répondu et si le décodage ne casse pas.
- En cas d'échec du dashboard sans cache, l'UI affiche la carte « Aucun cycle actif » au lieu d'un état d'erreur/hors ligne (`MenstrualDashboardScreen.kt:198-201`), ce qui est trompeur.

### 7.6 Hors ligne et synchronisation

- **Lecture** : partielle. Room contient les cycles/jours/symptômes, mais les prédictions ne sont pas persistées, le calendrier réel est vide, et l'UI n'indique jamais qu'elle est hors ligne.
- **Écriture** : inexistante hors ligne. Toutes les mutations sont réseau d'abord. Aucun outbox, aucun UUID client, aucun statut par enregistrement.
- **Déclenchement** : aucun WorkManager, aucune contrainte réseau, aucun backoff, aucune reprise après coupure.
- **Conflits** : aucun. Le serveur gagne implicitement, mais sans comparaison de versions ni journal.
- **Feedback** : aucun badge « non synchronisé », aucune liste des échecs, aucun bouton « réessayer ».
- **Erreurs masquées** : les 401 et erreurs réseau sont converties en succès avec cache (`getCycles`, `getDashboard`) ; l'utilisatrice ne sait pas que sa session a expiré ou que les données sont périmées.
- **Premier lancement sans réseau** : l'utilisatrice voit un dashboard vide et un bouton qui échoue. **Déconnexion avec données non synchronisées** : impossible aujourd'hui puisqu'aucune donnée ne peut être créée hors ligne ; le jour où l'outbox existera, il faudra décider de conserver ou purger.

---

## 8. Sécurité et confidentialité

### 8.1 Constats classés par gravité

| Gravité | Constat | Fichier / preuve | Risque | Correctif recommandé |
|---|---|---|---|---|
| **Critique** | Base Room non chiffrée contenant cycles, flux, douleurs, humeurs (et champs prévus pour température, poids, médicaments) | `di/AppModule.kt:24-30` ; `CleaDatabase.kt:8-20` ; entités `CycleEntity`, `DayEntity` | Lecture des données de santé par un attaquant avec accès au stockage (appareil rooté/compromis, extraction physique, malware), non-conformité ENF-S1/S2 | SQLCipher (ou chiffrement de champs sensibles) avec clé dérivée/Keystore ; migration ; test d'ouverture sans clé |
| **Critique** | La déconnexion ne supprime pas les données de santé locales ni les cookies | `AuthRepositoryImpl.kt:84-97` ; `AuthDataStore.kt:58-69` | Une personne qui reprend le téléphone après déconnexion peut retrouver l'historique de cycle | Purger les tables Room, les caches, les cookies et l'outbox à la déconnexion ; conserver uniquement l'onboarding si souhaité ; confirmation explicite |
| **Critique** | Aucun consentement explicite ni politique de confidentialité accessible ; la case CGU n'est pas persistée | `SignInScreen.kt:198-209` | Collecte de données de santé sans base légale/consentement démontrable ; risque Play et juridique | Écran de consentement versionné, politique de confidentialité, journal de consentement, possibilité de retrait |
| **Élevée** | Appels cycle non authentifiés | `MenstrualApiService.kt:13-68` ; `routes/api.php:30-59` | 401 systématiques ; fonctionnalité cœur inutilisable ; risque de mauvais correctif (ex. désactiver `auth:sanctum`) | Intercepteur Ktor global ajoutant `Bearer` ; tests d'intégration ; gestion 401 |
| **Élevée** | Aucune gestion de session expirée | `AuthRepositoryImpl.kt:67-82,130` | L'utilisatrice reste « connectée » avec un jeton mort ; les données en cache sont affichées comme si elles étaient à jour | Valider le jeton au démarrage (`/api/user`) ; sur 401, purger la session et rediriger vers Login |
| **Élevée** | Logs HTTP `ALL` en debug, incluant les corps de requête (identifiants, données de santé) | `di/networkModule.kt:33-40` | Fuite de données via logcat ou builds debug distribués | Filtrer les en-têtes/corps sensibles ; logger uniquement méthode/URL/statut ; jamais les bodies |
| **Moyenne** | Pas de `networkSecurityConfig` ni de pinning ; pas de configuration explicite du cleartext | `AndroidManifest.xml` ; `ApiConfig.kt` | Dépend du défaut Android ; pas de défense contre un CA compromis | `network_security_config.xml` avec `cleartextTrafficPermitted=false` ; pinning si l'exploitation peut le maintenir |
| **Moyenne** | L'onboarding affirme que les données de santé sont cryptées « avec les standards les plus stricts » alors que Room est en clair | `OnboardingPage.kt:20-23` ; `AppModule.kt:24-30` | Déclaration trompeuse, perte de confiance, risque de conformité | Corriger le texte ou chiffrer réellement la base |
| **Moyenne** | Nom et e-mail en clair dans DataStore | `AuthDataStore.kt:51-56` | Fuite d'identité en plus des données de santé | Chiffrer ces champs ou les stocker dans la base chiffrée |
| **Moyenne** | Pas de `FLAG_SECURE` sur les écrans de santé | `MainActivity.kt` | Captures d'écran et aperçus récents exposent le cycle | `FLAG_SECURE` sur les écrans sensibles (à évaluer avec l'UX) |
| **Moyenne** | Cookies acceptés sans restriction et non purgés | `di/networkModule.kt:42-44` | Cookies de session résiduels, surface d'attaque si plusieurs comptes | Stockage de cookies limité au domaine, purge à la déconnexion |
| **Moyenne** | Pas de suppression de compte in-app | Aucun écran ; back-end sans route self-service | Exigence Google Play pour les apps avec création de compte | Route + écran de suppression, délai de grâce, suppression des données |
| **Faible** | Pas de verrouillage applicatif (PIN/biométrie) | Aucun | Accès direct aux données intimes si le téléphone est déverrouillé | Option V1.1/V2 : verrouillage biométrique |
| **Faible** | Pas de détection root / d'intégrité | Aucun | Contournement facilité sur appareil rooté | Optionnel ; ne pas bloquer l'app sur les appareils modestes |
| **Faible** | Dépendances inutiles et journaux `.kotlin` versionnés | `libs.versions.toml`, `.kotlin/errors/*.log` | Bruit, taille, fuite de chemins internes | Nettoyage |

### 8.2 Points positifs de sécurité

- Jeton chiffré par AES-GCM avec clé non exportable dans AndroidKeyStore (`TokenCipher.kt`).
- `allowBackup="false"` (`AndroidManifest.xml:9`), ce qui empêche la sauvegarde cloud par défaut.
- Aucun secret versionné trouvé : pas de `google-services.json`, pas de `local.properties`, pas de `keystore.properties`, pas de `.jks`/`.keystore`, pas de clé API en dur. `ApiConfig.BASE_URL` est une URL publique, pas un secret.
- R8 et `shrinkResources` actifs en release ; `proguard-rules.pro` protège la sérialisation.
- HTTPS exclusif dans la configuration actuelle ; pas de trafic HTTP en dur.
- Aucun analytics ni crash reporting tiers : pas de partage de données à des tiers, mais pas de supervision de crash (à ajouter avec discernement).
- Aucune dépendance de paiement, messagerie, IA ou visioconférence : surface d'attaque réduite et APK plus léger.

---

## 9. Performance, taille et ergonomie

### 9.1 Taille estimée

Aucun APK/AAB n'a pu être produit : pas de JDK (`java` absent), pas de SDK (`ANDROID_HOME` vide), pas de `local.properties`, et aucune commande Gradle n'a été lancée. Les dossiers `build/` sont absents. La taille ne peut donc pas être mesurée.

**Estimation indicative** (à remplacer par une mesure réelle) : les ressources pèsent 296 Ko (`du -sh app/src/main/res`), l'icône Play Store 244 Ko. Les dépendances Compose + Material 3 + Navigation 3 + Ktor + Room + Koin + DataStore + Coil (inutilisé) + `material-icons-extended` suggèrent un APK release R8 de l'ordre de **8 à 12 Mo**, et un debug de l'ordre de **18 à 25 Mo**. L'AAB téléchargé serait probablement autour de 7-10 Mo. Aucune bibliothèque native n'est incluse, donc pas de multiplication par ABI. `minSdk 24` est adapté aux appareils d'entrée de gamme.

**Recommandations** : mesurer avec `./gradlew assembleRelease` puis `apkanalyzer`/Play Console ; supprimer Coil, `navigation-compose`, les modules adaptive non utilisés et `ktor-client-serialization` ; remplacer `material-icons-extended` par les icônes réellement utilisées ; activer un baseline profile ; envisager l'App Bundle avec splits de langue (français seulement en V1).

### 9.2 Performance et réactivité

- Pas de travail lourd évident sur le thread principal : Ktor et Room sont suspendus ; `async` parallélise les trois chargements du dashboard (`MenstrualViewModel.kt:44-54`).
- Le splash impose 1 500 ms de délai artificiel (`SplashViewModel.kt:22-23`), ce qui pénalise le démarrage à froid sur téléphone modeste.
- Trois appels réseau à chaque `refreshAll` (symptômes, dashboard, utilisateur), et un `refreshAll` après chaque mutation. Sur réseau coûteux, cela multiplie latence et data.
- Timeouts non configurés, pas de retry, pas de cache HTTP, pas de configuration de compression ; un réseau qui pend laisse l'écran en chargement.
- Le calendrier est une grille de 42 cellules, peu coûteuse ; mais il est recalculé à chaque recomposition et mute un `Calendar` pendant la composition.
- Pas de baseline profile, pas de macrobenchmark, pas de test de démarrage à froid, pas de mesure sur appareil 1-2 Go de RAM. **Non vérifié.**
- `collectAsState` au lieu de `collectAsStateWithLifecycle` : la collecte continue en arrière-plan, consommation mineure mais évitable.
- Coroutines : appels dans `viewModelScope` (annulés à la destruction), pas de dispatcher explicite ni de gestion fine des annulations ; Ktor/Room suspenduent, pas de fuite évidente.
- Batterie : aucun travail de fond (pas de WorkManager/AlarmManager/FCM), donc pas de réveil caché, mais aucune sync ni rappel en arrière-plan.

### 9.3 Accessibilité et inclusion (ENF-E1)

**Points favorables :** textes en français, icônes pour les modules, boutons de 50-56 dp, thème sombre défini, typographie lisible (16 sp pour le corps), `contentDescription` sur certains icônes de navigation.

**Écarts observables :**
- **Couleur seule** pour le calendrier : pastilles rouge/jaune de 6 dp, sans légende, sans motif, sans texte. Pour une personne daltonienne ou malvoyante, l'information est perdue.
- **Mode sombre cassé** : carte d'onboarding blanche en dur (`OnboardingScreen.kt:141`) avec du texte `onSurface` clair (`ligne 170`) ; bouton social blanc en dur (`SocialLoginButton.kt:33-35`) avec `onSurface` clair. Contraste insuffisant, voire illisible.
- **Textes en dur** : seul `app_name` est dans `strings.xml` ; tous les autres textes sont dans le code Kotlin. Impossible de traduire, de faire relire le contenu ou d'adapter le ton sans recompiler.
- **Descriptions manquantes** : cloche (`contentDescription = null`), icône d'ajout, icône de dépôt, icône ampoule. Certaines sont décoratives, mais la cloche est actionnable.
- **Emojis et anglais** : le sélecteur d'humeur affiche `very_bad`, `bad`, `neutral`, `good`, `very_good` (`AddLogBottomSheet.kt:139-156`), incompréhensible pour le public cible ; les emojis ne sont pas lus de la même façon par TalkBack.
- **Pas de `imePadding`** : les formulaires longs (inscription, profil) peuvent être masqués par le clavier sur petits écrans.
- **Tailles** : `bodySmall` à 12 sp et `labelSmall` à 11 sp sont petits pour des utilisatrices à faible littératie ; les tailles système sont respectées (`sp`), mais les composants denses du calendrier restent à 14 sp.
- **Pas de test TalkBack, pas de test de contraste, pas de test de police système agrandie.**
- **Pas de contenu audio** ni d'illustrations pour les guides (qui n'existent pas).

### 9.4 Adaptation aux téléphones d'entrée et milieu de gamme

`minSdk 24` couvre une large base. L'absence de bibliothèques natives et de SDK lourds est adaptée. En revanche, l'APK n'est pas mesuré, les dépendances inutiles ne sont pas retirées, et aucun test n'a été fait sur un appareil à faible RAM. Le `LazyVerticalGrid` avec `minSize = 340.dp` affiche une seule colonne sur la plupart des téléphones, ce qui est correct mais peu dense. Le calendrier et le dashboard devront être testés sur un écran 5 pouces et avec la police système agrandie.

---

## 10. Tests et qualité

### 10.1 État actuel

- **18 tests unitaires JVM** : 9 dans `app/src/test/java/com/drcmind/cleaapp/data/mapper/MenstrualMapperTest.kt`, 9 dans `app/src/test/java/com/drcmind/cleaapp/domain/model/MenstrualModelsTest.kt`.
- Couverture réelle : mapping DTO/domaine/entité, statuts, enums, champs nullables, `getCurrentDay`, `getPhaseName`, `getFertilityRange`.
- **Aucun test** de ViewModel, repository, DAO Room, synchronisation, notifications, contenu, navigation, ou UI Compose.
- **Aucun test de l'algorithme de prédiction** (il n'existe pas côté mobile).
- **Aucun test de contrat** avec le back-end (fixtures JSON réelles), ce qui aurait détecté les écarts Mood/statistiques/confiance.
- **Aucun test instrumenté utile** : `ExampleInstrumentedTest.kt` vérifie seulement le nom du package.
- **Aucun test Room** (in-memory), **aucun test WorkManager**, **aucun test Compose**.
- `MenstrualModelsTest.kt:54` utilise `assert(...)` (assertion JVM désactivée par défaut) au lieu de `assertTrue`/`assertEquals` : ce test peut passer sans rien vérifier.
- Les tests utilisent `java.time.LocalDate` alors que le code de production utilise `SimpleDateFormat`/`Calendar` ; la logique testée n'est pas exactement celle exécutée sur Android.

### 10.2 Qualité du code

**Points favorables :** séparation data/domain/ui, interfaces de repository, injection Koin, modèles immuables, `StateFlow`, usage de `Result`/`AuthResult`, commentaires rares mais utiles, code globalement lisible.

**Points à corriger :**
- Logique métier dans les composables : calcul de `todayLogged`, description de phase en dur, accès direct au DataStore dans `OnboardingScreen` (`lignes 29,48-50,105`), état d'onglet dans `MainScreen`.
- `MenstrualDashboardScreen.kt` fait 320 lignes et mélange UI, calculs de date et orchestration ; le `LazyVerticalGrid` n'utilise pas de `key` pour les items dynamiques (liste statique aujourd'hui, à corriger quand les cartes seront dynamiques).
- Couleurs en dur un peu partout (`Color(0xFF913131)`, `0xFFFFD54F`, etc.) au lieu des tokens du thème ; mode sombre incohérent.
- `remember` au lieu de `rememberSaveable` pour les formulaires du profil (`ProfileScreen.kt:31-36`), l'onglet courant (`MainScreen.kt:29`) et les dialogues ; perte à la rotation.
- Pas de `SavedStateHandle` dans les ViewModels ; perte à la mort du processus.
- Pas de `collectAsStateWithLifecycle`.
- `SimpleDateFormat`/`Calendar` avec locale/timezone par défaut ; risque d'écart d'un jour autour de l'heure d'été et selon la timezone de l'appareil.
- Duplication de la regex e-mail dans `LoginViewModel` et `SignInViewModel`.
- Noms trompeurs (`SignIn` = inscription), fichier `networkModule.kt` minuscule, fichier `test_nav3.kt` parasite.
- Pas de detekt/ktlint, pas de lint baseline, pas de CI (aucun `.github`, aucun `.gitlab-ci.yml`).
- `.kotlin/errors/*.log` et `.idea/` versionnés ; journaux de build obsolètes avec chemins Windows.
- README qui surestime l'état réel (voir §2.6).

### 10.3 Recommandations de qualité

1. Ajouter MockK, `kotlinx-coroutines-test`, `androidx.arch.core:core-testing`, Room in-memory, WorkManager test, Compose UI test.
2. Écrire des tests de contrat à partir de fixtures JSON exportées du back-end (login, dashboard nouvel utilisateur, cycle avec/sans prédiction, jour avec `NORMAL`, erreurs 422/401).
3. Tester l'algorithme de prédiction local sur des cas : cycle de 28 jours, cycle irrégulier, moins de 3 cycles, outliers, cycle sans `end_date`.
4. Ajouter `lint` + `detekt`/`ktlint` en CI, avec un seuil bloquant sur les erreurs.
5. Ajouter un test de démarrage à froid et un baseline profile.
6. Ajouter des tests de navigation (destinations atteignables, arguments, deep links).

---

## 11. Réponses aux 12 points d'attention

| # | Question | Réponse | Preuve / explication |
|---|---|---|---|
| 1 | Jeton stocké de façon chiffrée (Keystore / EncryptedSharedPreferences) ? | **Oui** | `TokenCipher.kt:23-56` : AES/GCM/NoPadding, clé dans AndroidKeyStore ; `AuthDataStore.kt:27-49` : chiffrement/déchiffrement du champ `auth_token`. Le nom et l'e-mail ne sont pas chiffrés. |
| 2 | La déconnexion supprime-t-elle réellement le jeton et les données locales sensibles ? | **Non** | `AuthRepositoryImpl.kt:84-97` supprime le jeton et l'utilisateur uniquement. La base Room `clea_db` (cycles, jours, symptômes) reste intacte ; les cookies ne sont pas purgés. |
| 3 | Les données de cycle sont-elles chiffrées en local ? | **Non** | `AppModule.kt:24-30` ouvre `Room.databaseBuilder(..., "clea_db").build()` sans SQLCipher ni chiffrement de champs. |
| 4 | L'application fonctionne-t-elle entièrement hors ligne pour la saisie et la consultation du calendrier ? | **Non** | Consultation partielle via Room (`MenstrualRepositoryImpl.kt:151-180`) mais prédictions absentes et calendrier réel vide ; toutes les écritures sont réseau d'abord (`lignes 25-135`). |
| 5 | La synchronisation est-elle automatique, idempotente et résistante aux coupures ? | **Non** | Aucune dépendance WorkManager, aucun worker, aucun outbox, aucun UUID client, aucun backoff. |
| 6 | Le calcul des prédictions est-il isolé dans une classe testable et couvert par des tests unitaires ? | **Non** | Calcul uniquement dans le back-end (`PredictionService.php`) ; côté mobile, `getPredictions()` appelle l'API et `MenstrualModels.kt` ne fait que dériver la phase. Aucun test de prédiction mobile. |
| 7 | La notification J-1 est-elle réellement planifiée ou reçue, avec gestion de la permission Android 13+ ? | **Non** | Aucune permission `POST_NOTIFICATIONS`, aucun canal, aucun FCM/service, aucun enregistrement de jeton dans le manifeste ou le code mobile. Le back-end sait envoyer des FCM, mais le mobile n'est pas branché. |
| 8 | Le trafic en clair est-il interdit en production et les logs HTTP désactivés en release ? | **Partiel** | URL HTTPS (`ApiConfig.kt:4`) et logs `NONE` en release (`networkModule.kt:39`) ; mais aucun `networkSecurityConfig`/`usesCleartextTraffic` explicite et aucun pinning. Le défaut Android pour `targetSdk 37` bloque le cleartext, mais ce n'est pas une politique explicite. |
| 9 | R8/minification est-il activé en release, et quelle est la taille estimée de l'APK ? | **Partiel** | `isMinifyEnabled = true`, `isShrinkResources = true` (`app/build.gradle.kts:43-44`). Taille non mesurée faute de build ; estimation 8-12 Mo release, à confirmer. |
| 10 | Les écrans, guides et contenus éducatifs sont-ils réellement présents (pas seulement des maquettes) ? | **Partiel** | Auth, profil et cycle ont des écrans réels reliés à des données ; les guides dysménorrhée/hygiène, la planification familiale et l'historique sont absents ; l'onboarding contient un placeholder « Illustration » ; l'astuce est statique. |
| 11 | L'interface respecte-t-elle ENF-E1 (peu de texte, contrastes, icônes, accessibilité) ? | **Partiel** | Français, icônes et cibles tactiles correctes ; mais calendrier par couleur seule, textes en dur, `contentDescription` manquants, mode sombre cassé sur l'onboarding et les boutons sociaux, emojis/libellés anglais, pas de tests d'accessibilité. |
| 12 | Le code est-il structuré pour accueillir les modules des versions suivantes sans refonte ? | **Partiel** | Paquets par fonctionnalité, interfaces de repository, Koin et Navigation 3 sont de bons points d'extension ; mais module unique, pas de couche use case, pas de synchronisation générique, pas de couche contenu/notification, navigation sans deep links. Une modularisation sera nécessaire pour V4-V5. |

---

## 12. Préparation des versions suivantes

### 12.1 Modularité actuelle

**Points favorables :**
- Découpage par fonctionnalité dans `ui/` (`auth`, `menstrual`, `profile`, `home`) et interfaces de repository dans `domain/repository`.
- Koin centralise l'injection ; ajouter un module Koin par fonctionnalité est simple.
- Navigation 3 avec `AppDestination` scellé : ajouter une destination est mécanique, même si le graphe devra être sauvegardable et deep-linkable.
- Ktor et Room sont réutilisables pour de nouveaux domaines ; les DTO/mappers sont isolés.
- Aucune dépendance lourde (paiement, vidéo, IA) n'est présente : la V1 reste légère.

**Points bloquants pour la suite :**
- **Un seul module Gradle** : à 4 300 lignes, ce n'est pas grave, mais V4-V5 (coachs, messagerie, réservation, paiement, visio) justifiera `:core:*` et `:feature:*` pour paralléliser les équipes et maîtriser les temps de build.
- **Pas de couche use case** : la logique V2 (chronogramme tripartite, indicateur d'équilibre) et V5 (paiement) va gonfler les ViewModels si elle n'est pas isolée.
- **Pas de synchronisation générique** : l'outbox devra être conçu par entité, pas seulement pour le cycle. Si la V1 code un sync spécifique cycle, la V2/V4 devra le refactorer.
- **Pas de couche contenu** : la bibliothèque d'articles back-end n'a aucun pendant mobile ; les guides V1 et les contenus V2+ nécessiteront un module `content` avec cache, favoris, recherche et pagination.
- **Pas de notifications** : FCM sera de toute façon nécessaire en V1 ; le même canal servira aux rappels d'agenda (V2) et aux notifications de coaching/messagerie (V4).
- **Pas de deep links** : le back-end en génère déjà (`clea://calendar`), le mobile ne les gère pas.
- **Pas de `SavedStateHandle`/navigation sauvegardable** : la reprise après mort de processus sera de plus en plus critique avec des parcours longs (paiement, réservation).
- **Pas de feature flags** : pour une distribution progressive sur Google Play, utiles dès la bêta.

### 12.2 Feuille de route technique par version

| Version | Besoin | Impact architecture | Verdict de préparation |
|---|---|---|---|
| **V2** Chronogramme tripartite, indicateur d'équilibre, leadership, charge mentale, conseils conjugaux (UC-PLAN-02), agenda | Nouveau domaine `agenda`/`balance`, écrans, sync | Back-end a déjà `/api/agenda/items` et un dashboard home ; mobile n'a ni modèle ni écran. Ajouter `feature:agenda`, outbox générique, cartes dashboard | 🟡 Faisable sans refonte majeure, mais la couche agenda est à créer |
| **V3** Assistant vocal STT natif | `SpeechRecognizer`/`RecognizerIntent`, permission `RECORD_AUDIO`, UI micro, éventuellement NLU | Aucun SDK IA lourd nécessaire ; l'architecture UI peut accueillir un bouton flottant ; pas de placeholder micro actuellement (toléré) | 🟡 Bonne base, ajouter un module `voice` et une politique de confidentialité audio |
| **V4** Profils coachs, messagerie, notifications étendues | Chat (WebSocket/HTTP), profils, notifications, médias | Nécessite un module `messaging`, un client temps réel, un stockage média, une modération, une sécurité renforcée. Le back-end n'a pas encore de messagerie. Le profil éditable existe déjà (avance) | 🟡 Partiel : architecture extensible, mais couche temps réel et modularisation à créer |
| **V5** Réservation, Mobile Money, chat/audio/vidéo | Paiement, booking, WebRTC, KYC, conformité | Nécessite des modules `booking`, `payment`, `call`, des secrets serveur, une sécurité forte, des tests de bout en bout. Aucun SDK n'est présent (bon pour la V1) | 🟡 Faisable, mais l'absence de use cases/modules rendra l'ajout coûteux |
| **V6** Abonnements | Facturation Play/Stripe/Mobile Money | Dépend de V5 et d'une gestion de droits | ⚪ Non évaluable à ce stade |

**Recommandation transversale :** profiter de la V1 pour poser trois fondations qui serviront toutes les versions : (1) un **outbox/sync générique** avec UUID client et idempotence ; (2) une **couche contenu** avec cache et favoris ; (3) des **deep links** et une navigation sauvegardable. Ces trois fondations sont plus difficiles à rétrofitter après la V1.

---

## 13. Avance sur les versions suivantes (code hors périmètre V1)

| Élément | Version cible | Preuve | Commentaire |
|---|---|---|---|
| Modification du profil (nom, e-mail) | V4 (UC-USER-02) | `ProfileScreen.kt:127-152` ; `AuthRepositoryImpl.kt:99-113` | Déjà implémenté, avec validation serveur mais sans validation locale ni gestion des erreurs de champ |
| Changement de mot de passe | V4 | `ProfileScreen.kt:154-208` ; `AuthRepositoryImpl.kt:115-128` | Déjà implémenté, mais méthode HTTP incorrecte (PATCH vs PUT) |
| Onglets Leadership / Tempo / Marché | V2 / V4 / V5 | `MainScreen.kt:18-23,43-52` | Placeholders visibles « en cours de développement » ; ne comptent pas dans la V1 et devraient être masqués ou désactivés |
| Boutons Google / Apple | Non planifié dans la V1 | `LoginScreen.kt:158-172` | `TODO` sans action ; trompeur pour l'utilisatrice |
| Onboarding « communauté bienveillante » | V4 (messagerie/communauté) | `OnboardingPage.kt:15-18` | Texte marketing sans fonctionnalité correspondante |
| Carte « Analyses » | Non spécifié | `MenstrualDashboardScreen.kt:273-277` | Bouton sans action ; à retirer ou à implémenter |
| Statut `CANCELLED` | Non présent back-end | `data/model/CycleStatus.kt:10` | Divergence mineure, inutilisée |
| Back-end agenda, contenu, notifications, dashboard home | V2+ / V1 | `../backend/routes/api.php` | Le back-end est en avance ; le mobile ne consomme pas ces API |
| Absence de SDK paiement/visio/IA | — | `app/build.gradle.kts` | Bon point : pas de poids inutile pour la V1 |

**Aucun module de paiement, messagerie, Marketplace, Escrow, séance audio/vidéo ou IA n'est présent côté mobile.** Le seul « avance » réellement codé est l'édition du profil et du mot de passe (V4), plus des placeholders d'onglets et des boutons sociaux sans action.

**Améliorations par rapport au SRS/SDD (à préserver) :** jeton chiffré par AndroidKeyStore (plus robuste qu'un simple DataStore), thème sombre défini (à corriger sur l'onboarding), `NavigationSuiteScaffold` adaptatif, R8 + `shrinkResources`, absence de SDK lourds, profil V4 déjà amorcé, back-end pré-équipé en contenu/notifications/agenda. Ces points ne compensent pas les manques V1 mais réduisent la dette future.

---

## 14. Travaux restants pour achever la V1

### 14.1 Backlog P0 (bloquants pour la sortie)

| ID | Titre | Description | Critères d'acceptation | UC/ENF | Effort | Dépendances |
|---|---|---|---|---|---|---|
| **T01** | Authentifier tous les appels cycle | Ajouter un intercepteur Ktor global qui lit le jeton et ajoute `Authorization: Bearer` à toutes les routes protégées ; supprimer les ajouts manuels ; gérer 401 | Après cold start, `GET /api/dashboard/cycle`, `/api/cycles`, `/api/symptoms` répondent 200 avec le jeton ; aucun appel protégé sans Bearer ; test d'intégration | UC-CYCLE-*, UC-OFF-* | S (1 j) | Back-end token |
| **T02** | Aligner le contrat mobile/back-end | Mapper `NORMAL`↔`NEUTRAL` ; rendre nullables les stats/dates de prédiction ou activer `coerceInputValues` ; aligner l'échelle de confiance ; corriger `PUT /api/user/password` ; envoyer des entiers pour `complete` ; tests de fixtures | Dashboard nouvel utilisateur décodé ; saisie quotidienne 201 ; mot de passe 200 ; confiance affichée 0-100 % ; tests de contrat verts | UC-AUTH-01/02, CYCLE-01/02, USER-01 | M (2-3 j) | Décision back-end sur l'échelle de confiance |
| **T03** | Chiffrer la base locale | SQLCipher ou chiffrement de champs sensibles ; clé protégée par Keystore ; migration de la base v1 ; tests d'ouverture | Le fichier `clea_db` n'est pas lisible sans clé ; migration des données existantes ; test instrumenté | ENF-S1/S2 | M/L (3-5 j) | Décision SQLCipher vs champs |
| **T04** | Purger les données à la déconnexion | Vider les tables Room, les caches, les cookies et l'outbox ; conserver l'onboarding ; confirmation | Après logout, aucune donnée de cycle lisible ; retour Login ; test | UC-AUTH-04, ENF-S2 | S (0,5-1 j) | T03 |
| **T05** | Réinitialiser le mot de passe | Écran mobile (e-mail, confirmation), route back-end, e-mail, gestion des erreurs | Demande envoyée ; e-mail reçu ; lien fonctionnel ; message clair ; pas d'énumération de comptes | UC-AUTH-03 | M (2-3 j) mobile + back-end | B01 |
| **T06** | Écritures hors ligne + synchronisation | UUID client, table outbox, repository local-first, WorkManager avec contrainte réseau, backoff, idempotence, conflits, statut par enregistrement, indicateur UI | En mode avion : créer un cycle, logger un jour, clôturer ; au retour réseau : sync exactement une fois ; reprise après coupure ; aucun doublon ; badge « non synchronisé » | UC-OFF-03/04/05, ENF-P2/T2 | XL (7-10 j) | T01, T02, T03 |
| **T07** | Moteur de prédiction local + cache | Classe de domaine testable, mêmes formules que le back-end (moyenne/médiane, outliers, lutéale, fenêtre fertile), persistance Room, tests | Prédictions disponibles hors ligne ; tests sur cycles réguliers/irréguliers/<3 cycles ; cohérence avec fixtures back-end | UC-CYCLE-02, ENF-P2 | L (3-5 j) | T02 |
| **T08** | Calendrier complet et accessible | Jours de règles réels (flow ≠ NONE), fertilité, ovulation, légende, marqueurs non colorés, navigation mensuelle sauvegardable, performance | Captures/validation : règles, fertilité, ovulation visibles avec légende ; accessible TalkBack ; fonctionne hors ligne | UC-CYCLE-03, ENF-E1/P2 | M (2-3 j) | T07 |
| **T09** | Notifications J-1 | Firebase Messaging + Google Services, permission Android 13 avec justification, canal, enregistrement du jeton, préférences, deep link, fallback local | Notification J-1 reçue sur Android 13 ; refus géré ; clic ouvre le calendrier ; jeton enregistré ; préférences persistées | UC-CYCLE-04/05 | L (3-5 j) | B02, T01 |
| **T10** | Guides et planification familiale | Client `/api/content`, cache, listes/détails dysménorrhée, hygiène, planning ; astuce quotidienne ; avertissement médical et sources | 3 parcours de contenu accessibles hors ligne après sync ; contenu réel (pas de mock) ; lisible et accessible ; validation médicale | UC-CYCLE-06/07, PLAN-01, APP-02 | L (3-5 j) | B03 |
| **T11** | Permissions et consentement | Écran de permissions/consentement, stockage versionné, liens politique/CGU, gestion du refus, retrait | Consentement enregistré et consultable ; permission notifications explicite ; refus géré ; lien politique accessible | UC-USER-05, ENF-S2 | M (2-3 j) | B05, textes légaux |
| **T12** | Tableau de bord modulaire | Cartes Mon Cycle, Guides, Planning, Compte ; astuce du jour ; prochaine règle ; badge sync ; masquer les modules futurs | Chaque carte mène à un écran réel ; aucune impasse ; placeholder futur masqué/désactivé | UC-APP-02/03 | M (2-3 j) | T08, T10 |

### 14.2 Backlog P1

| ID | Titre | Description | Critère d'acceptation | UC/ENF | Effort |
|---|---|---|---|---|---|
| T13 | Validation de session au démarrage | Vérifier le jeton via `/api/user` au splash ; 401 → purge + Login | Jeton expiré → Login ; jeton valide → Home | UC-APP-01 | S (1 j) |
| T14 | Historique et saisie de cycle | Sélecteur de date des dernières règles, date de fin, validation des plages, historique éditable | Saisie d'un cycle antérieur ; historique consultable ; erreurs compréhensibles | UC-CYCLE-01 | M (2-3 j) |
| T15 | Accessibilité, mode sombre, i18n | Strings resources, tokens de thème, `contentDescription`, contrastes, police système, `imePadding`, tests | Audit accessibilité ; mode sombre lisible ; textes externalisés | ENF-E1 | M (2-3 j) |
| T16 | Tests et CI | Tests ViewModel/repo/DAO/prédiction/sync/UI, lint/detekt, GitHub Actions, couverture | CI verte ; couverture core ≥ 60 % ; tests de contrat | ENF-P1/T1 | M/L (3-5 j) |
| T17 | Release et Play | Build release signé, mesure de taille, baseline profile, versionCode, politique de confidentialité, data safety, fiches Play, crash reporting, bêta | AAB signé mesuré ; fiche Play complète ; piste interne/fermée ; crash-free > 99 % | ENF-T1, Play | M (3-5 j) |
| T18 | Durcissement réseau | `networkSecurityConfig`, cleartext false explicite, timeouts, retry, mapping 401/422/429/5xx, pinning (décision) | Config explicite ; tests d'erreur ; pas de fuite de message technique | ENF-S3/P1 | S/M (1-2 j) |
| T19 | Deep links notifications | Intent filter `clea://calendar`, route de navigation, test de clic | Clic notification → écran calendrier du bon mois | UC-CYCLE-05 | S (1 j) |
| T20 | Suppression de compte | Écran + route back-end + suppression des données | Compte supprimé ; données purgées ; conforme Play | Play | M (2-3 j) |

### 14.3 Backlog P2

| ID | Titre | Description | Effort |
|---|---|---|---|
| T21 | `FLAG_SECURE` et verrouillage applicatif | Protection des captures ; PIN/biométrie optionnel | S/M |
| T22 | Modularisation | `:core:*` / `:feature:*` ; sync générique ; use cases | L |
| T23 | Nettoyage des dépendances | Retirer Coil, navigation-compose, adaptive extras, ktor-client-serialization ; réduire les icônes | S |
| T24 | Baseline profile et mesure de démarrage | Macrobenchmark sur appareil modeste | M |
| T25 | Nettoyage du dépôt | Retirer `.kotlin/errors`, `.idea`, `test_nav3.kt` ; mettre à jour le README | S |
| T26 | Illustrations d'onboarding | Remplacer le placeholder « Illustration » par de vraies illustrations légères | S |
| T27 | Crash reporting respectueux | Rapport de crash sans données de santé, avec consentement | S |

### 14.4 Dépendances back-end à planifier

| ID | Sujet | Pourquoi | Effort indicatif |
|---|---|---|---|
| B01 | Route + e-mail de réinitialisation de mot de passe | UC-AUTH-03 absente des deux côtés | M |
| B02 | Configuration FCM (service account, projet Firebase, `google-services.json` mobile) | UC-CYCLE-05 | M |
| B03 | Contenu éditorial et validation médicale (dysménorrhée, hygiène, planning) | UC-CYCLE-06/07, PLAN-01 | L (contenu) |
| B04 | Arbitrage du contrat : `NORMAL`/`NEUTRAL`, nullabilité des stats, échelle de confiance, `PUT` mot de passe | Bloque T02 | S |
| B05 | Consentement et suppression de compte | UC-USER-05 + Play | M |
| B06 | Tests d'intégration mobile/back-end (fixtures JSON, contrat OpenAPI) | Éviter les régressions de contrat | M |

### 14.5 Découpage en sprints de 2 semaines

Hypothèse : 2 développeurs Android, 1 développeur back-end, 1 designer/contenu, 1 relecture médicale ponctuelle. Si l'équipe est plus petite, doubler les durées.

| Sprint | Durée | Objectif | Livrables / critères de sortie |
|---|---|---|---|
| **S1 — Socle et contrat** | 2 semaines | Débloquer l'intégration et sécuriser la base | T01, T02, T03 (démarrage), T04, B04 ; dashboard nouvel utilisateur décodé ; appels cycle 200 ; chiffrement engagé |
| **S2 — Données locales et session** | 2 semaines | Poser l'offline-first | T06 (schéma outbox + repository local-first), T03 (fin), T13 ; création/édition locale ; purge logout ; base chiffrée ; session expirée |
| **S3 — Synchronisation et prédictions** | 2 semaines | Rendre le cycle utilisable hors ligne | T06 (WorkManager, idempotence, conflits), T07 ; mode avion complet ; sync sans doublon ; prédictions locales testées |
| **S4 — Calendrier et parcours cycle** | 2 semaines | Compléter l'UC cycle | T08, T14, T12 (démarrage) ; calendrier avec légende/ovulation hors ligne ; historique ; cartes dashboard |
| **S5 — Notifications, consentement, contenus** | 2 semaines | Compléter les UC obligatoires restants | T09, T11, T10 (démarrage), T19, B02, B05 ; notification J-1 sur Android 13 ; consentement ; premiers guides |
| **S6 — Contenus, accessibilité, bêta interne** | 2 semaines | Atteindre la complétude fonctionnelle | T10 (fin), T12 (fin), T15, T16 (démarrage), T17 (démarrage) ; 3 guides + planning ; accessibilité ; build bêta interne |
| **S7 — Bêta fermée et Play** | 2 semaines | Stabiliser et publier | T16, T17, T18, T20, corrections ; piste de test fermée Google Play ; crash-free > 99 % ; validation des politiques ; déploiement production progressif |

**Jalons :** fin S4 = démo interne du cycle complet ; fin S6 = feature-complete V1 et bêta interne ; fin S7 = bêta fermée puis production. Prévoir une marge de 2 semaines pour les aléas FCM/Play et la relecture médicale.

---

## 15. Questions ouvertes et hypothèses

1. **Back-end de référence.** Le dépôt `../backend` (Laravel 13) est-il bien la référence de production pour la V1 ? Il contient déjà agenda, contenu, notifications et dashboard home, que le mobile ignore. Faut-il aligner la V1 sur ces API ou prévoir des versions mobiles ultérieures ?
2. **Authentification.** Confirmez-vous que les routes cycle doivent être appelées avec un **Bearer token Sanctum** (recommandé) et non avec une session cookie ? Le mobile ne fait ni l'un ni l'autre aujourd'hui.
3. **Mood.** Qui fait foi : le back-end (`NORMAL`) ou le mobile (`NEUTRAL`) ? Faut-il renommer côté back-end (impact données existantes) ou mapper côté mobile ?
4. **Échelle de confiance.** Le back-end renvoie une valeur 0-100 ; le mobile l'interprète comme 0-1. Faut-il normaliser côté serveur (0-1) ou côté mobile ?
5. **Nullabilité du dashboard.** Le back-end renvoie `null` pour les statistiques d'un nouvel utilisateur. Acceptez-vous de rendre ces champs nullables côté mobile, ou le back-end doit-il renvoyer des valeurs par défaut ?
6. **Réinitialisation du mot de passe.** Quel fournisseur d'e-mail est configuré ? Qui rédige les gabarits ? La route doit-elle être ajoutée côté back-end ?
7. **FCM.** Le projet Firebase, le `google-services.json` et le service account sont-ils disponibles ? Quel comportement de secours pour les appareils sans Google Play ?
8. **Consentement et legal.** Qui fournit la politique de confidentialité, les CGU, la base légale et la durée de conservation ? Faut-il un consentement explicite avant toute saisie de cycle, ou un consentement par finalité ?
9. **Suppression de compte.** Google Play l'exige pour les apps avec création de compte. Souhaitez-vous une suppression immédiate ou un délai de grâce ? Quelles données conserver pour obligations légales ?
10. **Politique de conflit offline.** En cas de modification concurrente (mobile et site web), faut-il « dernier écrivain gagne », « serveur gagne », ou une résolution manuelle ? Cela conditionne l'outbox.
11. **Propriété du calcul des prédictions.** Faut-il dupliquer l'algorithme côté mobile (autonomie totale) ou cacher le résultat serveur (moins de divergence, mais dépend du dernier sync) ? La V1 exige le fonctionnement hors ligne ; un moteur local semble nécessaire.
12. **Périmètre du dashboard.** « Vie Sociale » et « Femme Leader » sont-ils réellement attendus en V1, ou seulement en V2 ? Le SDD les cite dans le menu, la feuille de route les place plus tard. Cela change le nombre de cartes à produire.
13. **Contenu médical.** Qui valide les textes dysménorrhée/hygiène/planification ? Quelles sources ? Faut-il un avertissement médical et une date de revue ?
14. **Cible d'appareils.** Quels sont les modèles/RAM minimum testés ? Quel budget de taille d'APK ? Faut-il prendre en charge les appareils sans Google Play (Huawei) avec des notifications locales ?
15. **Langues.** La V1 est-elle strictement française, ou faut-il prévoir l'anglais et les langues locales dès le stockage des chaînes ?
16. **Distribution.** Piste interne, bêta fermée ou bêta ouverte ? Quels comptes de test et quel calendrier de revue Play ?
17. **Multi-compte.** Une utilisatrice par appareil, ou plusieurs comptes possibles ? Cela impacte la purge à la déconnexion et le chiffrement.
18. **Build.** Quel JDK/AGP/Kotlin cible est réellement utilisé en CI ? Le couple AGP 9.1.1 / Kotlin 2.1.0 / Compose BOM 2024.09 est à valider ; les journaux `.kotlin` suggèrent une dérive.

---

## 16. Annexe

### 16.1 Fichiers analysés

Tous les fichiers Kotlin/Java du module `app` (62 principaux, 2 tests unitaires, 1 test instrumenté) ont été lus, ainsi que les fichiers de configuration, le manifeste et les ressources textuelles. Les ressources binaires (icônes) n'ont été inspectées que pour leur taille.

**Configuration et documentation**
- `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`
- `app/build.gradle.kts`, `app/proguard-rules.pro`, `app/.gitignore`
- `gradle/libs.versions.toml`, `gradle/wrapper/gradle-wrapper.properties`, `gradle/gradle-daemon-jvm.properties`
- `AndroidManifest.xml` (app/src/main)
- `README.md`, `.gitignore`, `test_nav3.kt` (inspection seule)

**Code Kotlin principal (62 fichiers, sous `app/src/main/java/com/drcmind/cleaapp/`)**
- `CleaApp.kt`, `MainActivity.kt`
- `data/local/datastore/AuthDataStore.kt`
- `data/local/room/CleaDatabase.kt`
- `data/local/room/dao/MenstrualDao.kt`
- `data/local/room/entity/CycleEntity.kt`, `DayEntity.kt`, `SymptomEntity.kt`, `DaySymptomCrossRef.kt`
- `data/local/security/TokenCipher.kt`
- `data/mapper/MenstrualMapper.kt`
- `data/model/CycleStatus.kt`, `FlowLevel.kt`, `Mood.kt`
- `data/remote/ApiConfig.kt`
- `data/remote/api/AuthApi.kt`, `MenstrualApiService.kt`
- `data/remote/dto/AuthDtos.kt`, `CycleDto.kt`, `CycleDayDto.kt`, `DashboardDto.kt`, `PredictionDto.kt`, `StatisticsDto.kt`, `SymptomDto.kt`
- `data/repository/AuthRepositoryImpl.kt`, `MenstrualRepositoryImpl.kt`
- `di/AppModule.kt`, `di/networkModule.kt`
- `domain/model/AuthResult.kt`, `MenstrualModels.kt`, `User.kt`
- `domain/repository/AuthRepository.kt`, `MenstrualRepository.kt`
- `ui/auth/login/LoginScreen.kt`, `LoginState.kt`, `LoginViewModel.kt`, `SignInScreen.kt`, `SignInState.kt`, `SignInViewModel.kt`
- `ui/auth/onboarding/OnboardingPage.kt`, `OnboardingScreen.kt`
- `ui/auth/splash/SplashScreen.kt`, `SplashViewModel.kt`
- `ui/components/CleaButton.kt`, `CleaLogo.kt`, `CleaTextField.kt`, `SocialLoginButton.kt`
- `ui/home/MainScreen.kt`
- `ui/menstrual/MenstrualDashboardScreen.kt`, `MenstrualViewModel.kt`
- `ui/menstrual/components/AddLogBottomSheet.kt`, `CompleteCycleDialog.kt`, `MenstrualCalendar.kt`, `MenstrualComponents.kt`
- `ui/navigation/AppDestination.kt`, `AppNavigation.kt`
- `ui/profile/ProfileScreen.kt`, `ProfileViewModel.kt`
- `ui/theme/Color.kt`, `Shape.kt`, `Theme.kt`, `Type.kt`

**Ressources (sous `app/src/main/res/`)**
- `values/strings.xml`, `values/colors.xml`, `values/themes.xml`
- `res/drawable/ic_launcher_background.xml`, `ic_launcher_foreground.xml`
- `res/mipmap-anydpi-v26/ic_launcher.xml`, `ic_launcher_round.xml`
- Icônes `mipmap-*` (inspection des tailles uniquement)

**Tests**
- `app/src/test/java/com/drcmind/cleaapp/data/mapper/MenstrualMapperTest.kt` (9 tests)
- `app/src/test/java/com/drcmind/cleaapp/domain/model/MenstrualModelsTest.kt` (9 tests)
- `app/src/androidTest/java/com/drcmind/cleaapp/ExampleInstrumentedTest.kt` (1 test d'exemple)

**Back-end (lecture seule, sans secrets)**
- `../backend/composer.json` (Laravel `^13.8`, PHP `^8.3`)
- `../backend/routes/api.php`, `routes/console.php`, `bootstrap/app.php`
- `../backend/app/Http/Controllers/AuthController.php`, `Users/ProfileController.php`
- `../backend/app/Http/Requests/LoginRequest.php`, `RegisterRequest.php`, `UpdateProfileRequest.php`
- `../backend/app/Domains/Health/MenstrualCycle/Enums/{CycleStatus,FlowLevel,Mood}.php`, `Http/Controllers/{MenstrualCycleController,CycleDayController,DashboardController,PredictionController,CalendarController}.php`, `Http/Requests/{StoreCycleRequest,CompleteCycleRequest,StoreCycleDayRequest,ShowCalendarRequest}.php`, `Http/Resources/{CycleResource,CycleDayResource,DashboardResource,PredictionResource,CalendarResource,CalendarDayResource,SymptomResource}.php`, `Services/{PredictionService,CyclePredictionService,CalendarService}.php`, `Repositories/MenstrualCycleRepository.php`, `Observers/MenstrualCycleObserver.php`, `Listeners/RecalculatePredictions.php`, `Actions/CompleteCycleAction.php`
- `../backend/app/Domains/Notifications/Http/Requests/StoreDeviceTokenRequest.php`, `Channels/FcmChannel.php`, `Notifications/{PeriodStartingNotification,PeriodReminderNotification}.php`, `Http/Resources/NotificationPreferenceResource.php`
- `../backend/app/Domains/Content/Http/Controllers/ArticleController.php`, `Http/Resources/{ArticleSummaryResource,ContentCategoryResource}.php`, `Models/Article.php`
- `../backend/app/Domains/Dashboard/Http/Controllers/DashboardHomeController.php`, `Http/Resources/HomeDashboardResource.php`, `Services/HomeDashboardService.php`
- `../backend/app/Console/Commands/SendCycleReminders.php`
- `../backend/database/seeders/{ContentCategorySeeder,CleaMessageSeeder,DatabaseSeeder}.php`
- `../backend/tests/Feature/MenstrualCycleModuleTest.php` (extrait Mood), `ProfileTest.php` (extrait méthode PUT)

**Non lus volontairement :** `local.properties` (absent), `keystore.properties` (absent), `*.jks`/`*.keystore` (absents), `google-services.json` (absent), `.env` du back-end, secrets FCM, clés de service.

### 16.2 Commandes exécutées et résultats

| Commande | Résultat |
|---|---|
| `pwd` | `/home/hermesoliho/DevProjects/clea/mobile-app` |
| `ls -la` | Projet présent, pas de dossier `build/`, `local.properties` absent |
| `git status --short` | Aucune modification (sauf ce rapport après rédaction) |
| `git branch --show-current` | `main` |
| `git log --oneline -5` | Dernier commit `7d20cea` |
| `find app/src -type f \( -name "*.kt" -o -name "*.java" \)` | 65 fichiers Kotlin/Java, dont 62 principaux, 2 tests unitaires, 1 test instrumenté |
| `wc -l` sur `app/src/main` | ~4 300 lignes Kotlin (data 1 178, domain 173, di 100, ui 2 807) |
| `grep -rn "TODO\|FIXME\|Bientôt\|en cours de développement\|mock\|fake"` | 6 occurrences : mot de passe oublié, boutons sociaux, analyse, onglets futurs, délai splash |
| `grep -rn "POST_NOTIFICATIONS\|WorkManager\|Firebase\|AlarmManager\|FLAG_SECURE\|SQLCipher\|networkSecurityConfig"` | Aucune occurrence pertinente (seule l'icône `Notifications` de l'UI) |
| `grep -rniE "api_key\|secret\|AIza\|BEGIN (RSA\|PRIVATE)"` | Aucun secret trouvé |
| `find` sur `google-services.json`, `*.jks`, `*.keystore`, `local.properties` | Aucun fichier |
| `java -version` | `zsh: command not found: java` |
| `echo $ANDROID_HOME` / `$ANDROID_SDK_ROOT` | Vide |
| `./gradlew test` / `lint` / `assembleDebug` | **Non exécutés** : JDK et SDK Android absents, `local.properties` absent. Aucune modification du projet. |
| `find . -name "*.apk" -o -name "*.aab"` | Aucun APK/AAB |
| `du -sh app/src/main/res` | 296 Ko |
| Lecture de `../backend/routes/api.php` et des contrôleurs/services | Contrat comparé ; écarts documentés au §6.4 |
| `grep` back-end sur `password reset`, `account delete` | Aucune route trouvée |

### 16.3 Limites de l'audit

- **Pas de build, pas de lint, pas de tests exécutés** : l'environnement ne contient ni JDK ni SDK Android. Tous les statuts sont issus de l'analyse statique. Un code qui paraît correct peut ne pas compiler (notamment AGP 9.1.1 / Kotlin 2.1.0 / JDK 11 vs 21).
- **Pas de test sur appareil** : navigation retour, rendu Compose, mode sombre, TalkBack, notifications, performances et taille ne sont pas mesurés.
- **Pas d'exécution du back-end** : les écarts de contrat sont déduits des fichiers de routes, requêtes, ressources et services ; ils n'ont pas été confirmés par des appels HTTP réels.
- **Contenu éditorial non audité** : les articles back-end ne sont pas seedés dans le dépôt ; leur qualité médicale n'a pas pu être évaluée.
- **Secrets non lus** : aucun fichier de configuration sensible n'a été ouvert.
- **Play Console non consultée** : les exigences Google Play citées (suppression de compte, data safety, politique de santé) sont des obligations générales, à revérifier à la date de publication.

---

*Fin du rapport. Document établi en lecture seule ; seule écriture autorisée : ce fichier.*
