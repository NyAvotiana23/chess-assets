---
id: CHESS-010
title: "Préparer la signature et publier la version 0.1.0"
status: todo
priority: high
type: task
labels: [release]
created: 2026-12-31
updated: 2026-12-31
order: 100
depends: [CHESS-002, CHESS-004, CHESS-005]
source: .github/workflows/release.yml
---

`release.yml` construit les APK et l'AAB signés sur un tag `v*` et exige quatre secrets GitHub (`SIGNING_*`). Jalon M7 du PRD. L'AAB local du 2026-12-30 ne contient pas les bibliothèques Stockfish : ne pas le diffuser.

## Résultat attendu

- [ ] Clé de signature créée et sauvegardée hors du dépôt, secrets GitHub renseignés
- [ ] La release contient APK, AAB, sommes SHA-256, licences et références des sources
- [ ] L'AAB et les APK contiennent `libstockfish.so` et `libbbppairings.so`
- [ ] L'APK signé s'installe et le bot répond
