# Palette officielle CLEA

## Décision

La documentation « CLEA - Spécifications écran par écran » (§2, points à
trancher) signale une contradiction entre la phase 1 des maquettes Stitch
(prune `#8E3B5E`) et les phases 2, 9, 10, 11 + `DESIGN.md` (Teal / Sauge /
Corail). La recommandation du document est la palette **Teal officielle** ;
elle a été retenue après arbitrage avec le Product Owner.

| Rôle | Couleur | Usage |
| --- | --- | --- |
| Primaire | `#006765` | actions principales, sélection, marqueurs de règles |
| Secondaire | `#2A6A46` | succès, fertilité, conseils bien-être |
| Tertiaire | `#B25D3D` | alertes douces, mode hors-ligne, ovulation |
| Surface | `#FAF9F7` | fonds clairs |
| Erreur | `#BA1A1A` | erreurs de formulaire et réseau |

Les tons intermédiaires (containers, fixed, surface containers, mode sombre)
sont dérivés sur les échelles Material 3 et centralisés dans
`ui/theme/Color.kt`. Aucun écran ne doit coder une couleur de marque en dur :
utiliser `MaterialTheme.colorScheme.*`.

## Corrections d'écrans

- `CleaButton` : orange `#F7931E` → `primary` / `onPrimary`.
- Carte de cycle, FAB « Noter ma journée », boutons de flux et de symptômes :
  prune `#913131` → `primary`.
- Bandeau de prédiction : jaune fixe → `tertiaryContainer` /
  `onTertiaryContainer`.
- Carte « Conseil bien-être » : vert fixe → `secondaryContainer` /
  `onSecondaryContainer`.
- Marqueurs du calendrier : `primary` (règles), `secondary` (fertilité),
  `tertiary` (ovulation).

## Vérification

- `:app:compileDebugKotlin` sans erreur.
- Les tests Compose existants ne dépendent pas des couleurs (aucune
  information portée par la couleur seule).
- Contrôle visuel : écran de connexion, tableau de bord, calendrier, bottom
  sheet de saisie.
