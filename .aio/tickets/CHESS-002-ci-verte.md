---
id: CHESS-002
title: "Obtenir une CI verte sur GitHub et protéger main"
status: todo
priority: high
type: task
labels: [ci]
created: 2026-12-31
updated: 2026-12-31
order: 20
depends: [CHESS-001]
source: .github/workflows/ci.yml
---

Les workflows de `.github/workflows/` ne sont pas sur `origin/main` : ils n'ont jamais tourné sur ce code. La protection de `main` est prévue au PRD §7.2.

## Résultat attendu

- [ ] Les jobs `lint`, `test`, `build` et `smoke` passent sur `main`
- [ ] L'image `chess-assets-ci` est publiée par `ci-image.yml`
- [ ] Les vérifications de la CI sont obligatoires sur `main`
