---
id: CHESS-009
title: "Vérifier la compilation des binaires natifs par Docker sous Windows"
status: todo
priority: normal
type: task
labels: [build]
created: 2026-12-31
updated: 2026-12-31
order: 90
depends: []
source: docker/Dockerfile
---

`native/README.md` propose de compiler aussi la cible `host` dans le conteneur. Les scripts appellent `g++` pour cette cible, mais `docker/Dockerfile` installe `make` et `clang` sans `g++` : à vérifier. Le README racine demande un SDK et un NDK Linux et ne donne que la commande `./gradlew`.

## Résultat attendu

- [ ] Depuis un clone neuf avec sous-modules, les cibles `arm64-v8a`, `x86_64` et `host` se compilent dans le conteneur
- [ ] La commande sous Windows est documentée dans le README
