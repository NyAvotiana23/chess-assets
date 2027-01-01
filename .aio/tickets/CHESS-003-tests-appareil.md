---
id: CHESS-003
title: "Passer tous les tests sur émulateur, parcours complets compris"
status: doing
priority: high
type: task
labels: [tests]
created: 2026-12-31
updated: 2027-01-01
order: 30
depends: []
source: app/src/androidTest/kotlin/io/github/nyavotiana23/chessassets/AppTest.kt
---

Le seul rapport local de tests sur appareil (`app/build/outputs/androidTest-results/`) couvre les 4 tests de `smoke/`. Rien n'y montre un passage des parcours de `e2e/`. Le rapport local de `testReleaseUnitTest` contient des échecs antérieurs à sa désactivation dans `app/build.gradle.kts`.

## Résultat attendu

- [x] `gradlew.bat test koverVerify` passe
- [x] `gradlew.bat :app:connectedDebugAndroidTest` passe (smoke et e2e) sur un émulateur dédié
- [ ] Les tests Stockfish et bbpPairings, ignorés hors Linux, passent sous Linux (CI ou conteneur)
