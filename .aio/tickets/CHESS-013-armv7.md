---
id: CHESS-013
title: "Ajouter l'ABI armeabi-v7a"
status: idea
priority: low
type: feature
labels: [android]
created: 2026-12-31
updated: 2026-12-31
order: 130
depends: []
source: PRD.md#L325
---

Le PRD limite les ABI à arm64-v8a et x86_64 et évoque armv7 pour plus tard. `app/build.gradle.kts` et les scripts natifs l'excluent.

## Résultat attendu

- [ ] Décision prise selon les téléphones visés
- [ ] Si oui : Stockfish et bbpPairings compilés et testés sur un appareil armv7
