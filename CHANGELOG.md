# Changelog

Format inspiré de [Keep a Changelog](https://keepachangelog.com/fr/1.1.0/).

## [Non publié]

## [0.1.0] - 2027-01-01

Première version de test.

### Ajouté

- PRD, design, architecture et README.
- Squelette Gradle, modules, modèles partagés.
- Règles d'échecs, SAN, PGN, FEN ; échiquier Compose.
- Pendule : machine à états, cadences, constructeur, plein écran.
- Données : Room, DataStore, sauvegarde zip, base d'ouvertures.
- Moteur Stockfish 19 et client UCI ; appariement suisse par bbpPairings.
- Gestion de tournois : système à événements, appariements, écrans, mode invité synchronisé.
- Explorateur d'ouvertures, manuel bilingue, éditeur de position, bibliothèque de parties.
- Jeu à deux, jeu contre le bot, analyse.
- Synchronisation par QR avec Nearby Connections.
- Réglages : échiquier, jeu, son, moteur, application, sauvegarde.
- Tests des ViewModels et des règles.

### Corrigé

- Base d'ouvertures reconstruite avec la clé de position partagée.
- Doublures de test, copie des licences embarquées.
- Tournois : un joueur supprimé perd son exemption demandée ; annuler le départ d'un toutes rondes ou d'un tableau efface les retraits ; un tableau incomplet ne peut plus être clôturé.
- FEN : les compteurs de coups négatifs ou démesurés sont refusés au lieu de faire échouer le calcul des répétitions.
- Cadence modifiée depuis un préréglage : elle ne garde plus le nom du préréglage.
