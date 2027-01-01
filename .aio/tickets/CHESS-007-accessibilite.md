---
id: CHESS-007
title: "Passe d'accessibilité avant la première version"
status: todo
priority: normal
type: improvement
labels: [accessibilite]
created: 2026-12-31
updated: 2026-12-31
order: 70
depends: []
source: PRD.md#L394
---

Jalon M7 du PRD ; exigences au §6 (TalkBack, cibles ≥ 48 dp, contraste AA, taille de police système, pas d'information portée par la couleur seule). Des sémantiques existent dans `ui/board/ChessBoard.kt` et un test de contraste dans `ContrastTest.kt`.

## Résultat attendu

- [ ] Parcours principaux faisables avec TalkBack
- [ ] Écrans lisibles avec la police système au maximum
- [ ] Cibles tactiles et informations colorées vérifiées
