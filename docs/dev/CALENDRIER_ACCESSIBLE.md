# Calendrier menstruel accessible (#11)

## Objectif

Le calendrier du tableau de bord doit être lisible, fiable et utilisable avec
TalkBack comme avec une police agrandie. L'issue #11 partait d'un défaut
fonctionnel : **tous les jours saisis étaient marqués comme des règles**, y
compris les journées sans saignement. Il n'y avait ni ovulation, ni légende,
ni sélection de jour, ni description vocale.

## Source de vérité

`GET /api/calendar?month=YYYY-MM&months=1&cycles=6` (documentation
`clea-api-docs/MENSTRUAL_CYCLES.md`, §6).

Chaque jour renvoyé porte :

| champ | rôle |
| --- | --- |
| `date` | `YYYY-MM-DD` |
| `type` | `actual_period`, `actual_logged`, `predicted_period`, `ovulation`, `fertile`, `neutral` |
| `source` | `actual` ou `predicted` |
| `period` / `fertile` / `ovulation` | drapeaux d'affichage |
| `cycle_id` / `cycle_day_id` | rattachement au suivi réel |
| `flow` | `NONE`, `SPOTTING`, `LIGHT`, `MEDIUM`, `HEAVY` |

Règles de lecture :

- le **réel prime sur le prédit** : un jour de flux réel ne devient jamais une
  estimation ;
- `actual_logged` est une journée suivie **sans** saignement : elle ne porte
  aucun marqueur de règles ;
- un `type` inconnu est ramené à `neutral` au lieu de casser tout le mois.

## Architecture

```
MenstrualApiService.getCalendar(month)
        │  CalendarDto / CalendarDayDto
        ▼
MenstrualRepository.getCalendar(month)      (interface domaine)
        │
        ├─ succès  → CalendarDay.toEntity() → Room (calendar_days) → UI
        ├─ panne réseau / timeout / 5xx
        │      ├─ cache du mois non vide → UI (source cache)
        │      └─ sinon reconstruction locale :
        │             jours de flux réels du cycle actif
        │           + règles/fertilité/ovulation de la prédiction en cache
        └─ 401 / 403 / 422 → échec explicite (jamais masqué)
```

La reconstruction locale est **approximative** : elle ne remplace pas le
moteur de prédiction, elle projette la dernière prédiction connue. Elle est
documentée comme telle dans l'UI (`source = local`, l'écran conserve le
bandeau de prédiction hors ligne de #31).

### Room v3

Nouvelle table `calendar_days` (clé primaire = `date`, index sur `month`) :

- un mois est remplacé en une transaction (`replaceCalendarMonth`) ;
- une réponse vide **efface** le cache du mois : le serveur fait foi ;
- la table vit dans la base chiffrée SQLCipher (#3) ;
- `SessionPurger` vide `calendar_days` à la déconnexion et sur 401 (#15) ;
- `MIGRATION_2_3` crée la table sans perte : la base v2 de l'appareil migre
  en place, aucun fallback destructif.

## Navigation et état

`MenstrualViewModel` expose :

- `calendarMonth` (`YYYY-MM`), `calendarDays`, `selectedCalendarDate` ;
- `isCalendarLoading`, `calendarError` ;
- `showCalendarMonth`, `showPreviousMonth`, `showNextMonth`,
  `showCurrentMonth`, `selectCalendarDay`, `loadCalendar`.

Le mois affiché et le jour sélectionné sont conservés dans
`SavedStateHandle` : ils survivent à une rotation et à une mort de process.
Le chargement précédent est annulé (`Job.cancel`) quand on change de mois ;
une `CancellationException` n'est jamais convertie en erreur utilisateur.

## Accessibilité

- **Formes distinctes**, pas seulement des couleurs :
  - cercle plein = règles constatées ;
  - cercle vide = règles prévues ;
  - carré = jour fertile ;
  - losange = ovulation.
- **Légende** explicite sous la grille.
- Chaque case expose une description TalkBack complète, par exemple
  « Lundi 3 août 2026, jour suivi, sans saignement » ou
  « Mardi 4 août 2026, règles constatées, flux moyen ».
- Rôle `Button`, état `selected`, action « Sélectionner ce jour ».
- Cible tactile ≥ 48 dp (`minimumInteractiveComponentSize`).
- Tailles typographiques Material (plus de `14.sp` figé) : le rendu reste
  lisible avec `fontScale = 2`.
- En-tête des jours abrégé (L M M J V S D) avec description longue complète.
- Sélection d'un jour → panneau de détail textuel (type, flux, rappel
  d'estimation), sans dépendre de la couleur.

## Tests

JVM (sans Android) :

- `CalendarMonthTest` : format, décalage d'année, libellé localisé ;
- `CalendarMapperTest` : mapping des types, tolérance aux valeurs inconnues,
  aller-retour cache, décodage d'une réponse réelle ;
- `MenstrualRepositoryCalendarTest` : cache, mois vide, repli réseau,
  reconstruction locale, priorité du flux réel, 401 non masqué ;
- `MenstrualViewModelTest` : restauration du mois et de la sélection,
  changement de mois, erreur visible.

Instrumentés (Pixel 4a, API 33) :

- `MenstrualCalendarDeviceTest` : légende, descriptions TalkBack, jour sans
  flux non marqué, sélection + détail, navigation mensuelle, police ×2 ;
- `PredictionCacheDeviceTest` : migration v1 → v3 (prédiction + calendrier) ;
- `SessionPurgeTest` : purge du cache calendrier à la déconnexion.

Preuves de la PR : captures non nécessaires, les tests Compose vérifient les
nœuds d'accessibilité réels.
