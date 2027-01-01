# AGENTS.md : Chess Assets

Application Android hors ligne (Kotlin, Jetpack Compose) pour joueurs d'échecs, clubs et arbitres. Licence GPL-3.0, dépôt public.

## Commandes

Sous Windows (`cmd.exe`), JDK 21 et SDK Android 36 :

| Action | Commande |
|---|---|
| APK de debug | `gradlew.bat assembleDebug` |
| Tests JVM et couverture | `gradlew.bat test koverVerify` |
| Contrôles de code | `gradlew.bat ktlintCheck detekt lintDebug` |
| Tests sur appareil (émulateur dédié : l'application et ses données sont effacées) | `gradlew.bat :app:connectedDebugAndroidTest` |

Les binaires natifs se compilent sous Linux (Docker) : voir [native/README.md](native/README.md). Sans eux, moteur et appariement suisse ne fonctionnent pas.

## Structure

- `app/` : interface, ViewModels, injection Hilt (`feature/<nom>`, `ui/`)
- `core/` : Kotlin pur (`model`, `chess`, `clock`, `tournament`)
- `engine/`, `pairing-native/` : processus Stockfish et bbpPairings
- `data/` : Room, DataStore, base d'ouvertures, sauvegarde
- `sync/` : protocole et Nearby Connections
- `tools/`, `scripts/`, `native/` : générateurs, compilation native, sous-modules
- `testdata/` : fichiers de référence PGN et TRF

## Conventions

- Lire [PRD.md](PRD.md), [ARCHITECTURE.md](ARCHITECTURE.md) et [DESIGN.md](DESIGN.md) avant de changer un comportement.
- Dépendances : interface → contrôleur → service → modèle ; le code de `core/` n'importe rien d'Android.
- Les tests des modules `core` gardent au moins 90 % de couverture de lignes (`core:model` excepté).
- Toute chaîne visible existe en anglais (`values/`) et en français (`values-fr/`).
- Aucun accès Internet, aucune télémétrie.
- Commits au format `type(portée): message`.
- Ne jamais commiter de clé de signature ni de `local.properties`.

<!-- aio:start -->
## Suivi du projet

Ce projet est suivi par all-in-one. Sources : `.aio/project.json`, `.aio/tickets/`, `PRD.md`, `CHANGELOG.md`.

1. Avant de coder : lire le ticket concerné, ou le créer avec `aio ticket add "<titre>"`, puis `aio ticket move <ID> doing`.
2. Pendant : si une commande, un port, une technologie ou un artefact change, corriger `.aio/project.json`. Si le périmètre change, corriger `PRD.md`.
3. Après : ajouter une ligne sous « Non publié » dans `CHANGELOG.md`, puis `aio ticket move <ID> review`, `aio update` et `aio check`.

Ne jamais écrire de secret dans `.aio/`. Ne pas modifier `stats.json` ni `history.jsonl`. Laisser le statut du projet et la colonne « Terminé » à l'utilisateur. Ne pas commiter sans demande.
<!-- aio:end -->
