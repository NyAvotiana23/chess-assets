---
id: CHESS-012
title: "Aligner ARCHITECTURE.md sur le code"
status: idea
priority: low
type: docs
labels: [docs]
created: 2026-12-31
updated: 2026-12-31
order: 120
depends: []
source: ARCHITECTURE.md#L359
---

Écarts constatés : le document annonce DataStore Proto alors que `gradle/libs.versions.toml` ne déclare que `datastore-preferences` ; il cite Material 3 adaptive, absent des dépendances, et des tests Hilt alors que `HiltTestRunner.kt` est supprimé dans le travail en cours.

## Résultat attendu

- [ ] Les sections 2, 7 et 10 décrivent ce que le code utilise
