# Durcissement réseau et erreurs API

Issue : **#14 — T18 Durcir la configuration réseau et centraliser les erreurs API**.

## 1. Trafic en clair interdit

Deux verrous se complètent :

- `AndroidManifest.xml` : `android:usesCleartextTraffic="false"` et
  `android:networkSecurityConfig="@xml/network_security_config"` ;
- `res/xml/network_security_config.xml` : `base-config` avec
  `cleartextTrafficPermitted="false"` et pour seules ancres de confiance les
  certificats système (aucun certificat utilisateur n'est accepté).

Conséquences :

- une URL `http://` échoue avant toute connexion, y compris si un futur code
  oublie le `https://` ;
- installer une autorité de certification sur l'appareil ne suffit pas à
  intercepter le trafic de santé (contrairement à la configuration par défaut
  qui accepte les certificats utilisateur sur les versions récentes) ;
- `ApiConfig.BASE_URL` reste la seule source d'URL de l'API
  (`https://clea.hercialabs.com`).

Exception de debug, volontairement limitée : `src/debug/AndroidManifest.xml`
autorise le cleartext (`tools:replace`) et
`src/debug/res/xml/network_security_config.xml` ne le rouvre que pour
`localhost`, `127.0.0.1` et `10.0.2.2` (MockWebServer des tests instrumentés).
Tout autre domaine — dont celui de production — reste HTTPS, y compris en
debug. Les fichiers `src/main` (utilisés par la release) restent stricts.

## 2. Timeouts

Configurés une seule fois dans `di/NetworkModule.kt` via `HttpTimeout` :

| Paramètre | Valeur | Effet |
|---|---|---|
| `connectTimeoutMillis` | 15 s | échec rapide si le serveur est injoignable |
| `requestTimeoutMillis` | 30 s | borne la requête complète |
| `socketTimeoutMillis` | 30 s | borne l'inactivité entre deux paquets |

Sans ces valeurs, une requête pouvait rester bloquée très longtemps sur un
réseau mobile dégradé, en laissant l'écran en chargement.

## 3. Erreurs centralisées

`data/remote/ApiError.kt` contient `ApiErrorMapper`, unique endroit où un code
HTTP ou une exception devient un message affichable.

| Situation | `ApiErrorKind` | Message affiché |
|---|---|---|
| 401 | `UNAUTHORIZED` | « Votre session a expiré. Veuillez vous reconnecter. » |
| 403 | `FORBIDDEN` | « Vous n'avez pas accès à cette action. » |
| 404 | `NOT_FOUND` | « Le contenu demandé est introuvable. » |
| 422 | `VALIDATION` | message Laravel par champ, sinon « Certaines informations sont invalides… » |
| 429 | `RATE_LIMITED` | « Trop de tentatives. Réessayez dans quelques minutes. » |
| 5xx | `SERVER` | « Le serveur est momentanément indisponible… » |
| panne réseau / DNS | `NETWORK` | « Pas de connexion internet. Vérifiez votre réseau… » |
| timeout | `TIMEOUT` | « Le serveur met trop de temps à répondre… » |
| JSON illisible | `UNEXPECTED` | « La réponse du serveur est illisible… » |

Règles appliquées :

- aucun `e.message`, nom de classe, URL ou corps brut n'est affiché ;
- pour un 422, les `errors.<champ>` de Laravel restent associés au champ dans
  `AuthResult.Error.fieldErrors` (l'UI les place sous le bon champ) ;
- le 401 au **login** est traduit en « E-mail ou mot de passe incorrect » et non
  en session expirée ;
- les `CancellationException` sont propagées : quitter un écran n'affiche pas
  d'erreur réseau fantôme ;
- `MenstrualRepositoryImpl` transporte les échecs sous forme d'`ApiException`
  dont le `message` est déjà utilisateur ; les replis hors ligne existants
  (cycles, jours, symptômes, dashboard) sont conservés. Si aucune donnée locale
  n'existe, l'échec traduit remonte au lieu d'un écran vide.

## 4. Logs

- Le plugin Ktor `Logging` n'est installé **qu'en debug** (`BuildConfig.DEBUG`).
  En release, aucun trafic n'est écrit dans logcat.
- En debug, le niveau reste `HEADERS`. Les corps (identifiants, notes de santé)
  ne sont donc jamais journalisés.
- `SensitiveHeaders` masque `Authorization`, `Proxy-Authorization`, `Cookie`,
  `Set-Cookie`, `X-XSRF-TOKEN`, `X-CSRF-TOKEN`, sans dépendre de la casse.
- Les repositories ne journalisent ni corps de requête ni jeton ; les logs
  existants (purge, base chiffrée) ne contiennent que des états.

## 5. Certificate pinning : décision et plan de rotation

**Décision V1 : pinning désactivé.**

Raisons :

1. Le certificat de `clea.hercialabs.com` est géré par l'hébergeur ; aucune
   empreinte SPKI de secours ne nous a été transmise.
2. Un pin erroné ou non renouvelé coupe **toutes** les utilisatrices de l'app,
   sans repli possible côté client.
3. La configuration actuelle (HTTPS obligatoire, ancres système uniquement)
   bloque déjà l'interception par certificat utilisateur et le downgrade HTTP.

**Plan de rotation avant activation :**

1. Obtenir de l'exploitant les empreintes SHA-256 SPKI du certificat courant
   **et** du certificat de secours (chaîne complète, feuille + intermédiaires
   selon la stratégie retenue).
2. Ajouter un `<pin-set>` dans `network_security_config.xml` avec **deux pins**
   (courant + secours) et une date `expiration` légèrement postérieure au
   renouvellement prévu.
3. Tester sur un build interne : pin valide accepté, certificat inconnu rejeté,
   pin de secours accepté.
4. Déployer d'abord en piste interne, surveiller les erreurs TLS, puis
   promouvoir. Ne jamais activer un pin unique.
5. À chaque renouvellement : vérifier les pins au moins 30 jours avant
   l'expiration, publier la mise à jour **avant** le changement de certificat.
6. En cas d'incident : publier un correctif sans pin (procédure d'urgence
   documentée) plutôt que laisser l'app inutilisable.

Tant que les deux empreintes et la procédure de rotation ne sont pas fournies,
le pinning reste volontairement hors périmètre.

## 6. Vérifications

Tests JVM (`ApiErrorMapperTest`, `SensitiveHeadersTest`) :

- 401/403/404/422/429/5xx et code inattendu ;
- 422 avec erreurs par champ, message générique anglais masqué ;
- réseau, DNS, timeout Ktor, timeout de connexion, JSON illisible ;
- aucune fuite de classe, URL, hôte ni jeton dans les messages ;
- annulation de coroutine propagée, `ApiException` déjà traduit non remballé ;
- liste d'en-têtes sensibles insensible à la casse ;
- `LogSanitizationTest` : avec le plugin `Logging` réel, un jeton Bearer, un
  cookie et un jeton CSRF n'apparaissent jamais dans les messages de log.

Test instrumenté (`NetworkSecurityDeviceTest`, Pixel 4a API 33) :

- `NetworkSecurityPolicy.isCleartextTrafficPermitted("clea.hercialabs.com")` == `false` ;
- `isCleartextTrafficPermitted("example.com")` == `false` même en debug ;
- la ressource `network_security_config` est bien embarquée et référencée.

Commandes :

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:connectedDebugAndroidTest
```

## 7. Limites connues

- Le pinning n'est pas actif (voir §5) ; le HTTPS et les ancres système le sont.
- Les messages Laravel de validation sont affichés tels quels : ils sont
  rédigés pour l'utilisatrice, mais leur qualité dépend du back-end.
- Les replis hors ligne continuent de masquer une panne réseau lorsqu'un cache
  local existe ; le bandeau de fraîcheur (#13) reste la source d'information.
