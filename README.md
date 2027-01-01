# Chess Assets

An offline Android toolkit for chess players, clubs and arbiters. Kotlin + Jetpack Compose. Working name — it will be renamed.

> **Status: feature complete, not released yet.** Every feature below works; the next step is a beta on real devices.

## Features

- **Chess clock** — every FIDE mode: sudden death, Fischer increment, Bronstein delay, simple delay, hourglass, multi-period controls, asymmetric times.
- **Tournament manager** — Swiss (FIDE Dutch, optional Baku acceleration), round robin, double round robin and knockout. Automatic pairings, late entries, withdrawals, byes, forfeits, manual pairing edits, FIDE tiebreaks, standings by category, TRF / PDF / PNG / CSV export.
- **Phone-to-phone sync** — scan a QR code to follow a tournament live or help as deputy arbiter. No internet needed (Bluetooth / Wi-Fi Direct).
- **Rules manual** — rules, basic tactics and checkmates with interactive boards and exercises.
- **Opening explorer** — bundled opening tree up to 20 moves deep, built from strong Lichess games.
- **Game analysis** — Stockfish evaluation, best moves, multiple lines, full game review.
- **Local two-player** — one phone, fixed / auto-flip / table orientation, optional clock.
- **Bot** — Stockfish at full strength.
- Fully customisable board themes and piece sets, French and English, dark and light themes.

Everything works offline. No accounts, no ads, no analytics, no AI explanations.

## Build

Needs JDK 21, the Android SDK (platform 36) and, for the native scripts, Linux with NDK 27 in `ANDROID_NDK_HOME`. `docker/Dockerfile` has all of it; see [native/README.md](native/README.md).

```bash
git submodule update --init --recursive
for target in arm64-v8a x86_64 host; do
  scripts/build-native-stockfish.sh $target
  scripts/build-native-bbp.sh $target
done
./gradlew assembleDebug                        # APKs in app/build/outputs/apk/debug
./gradlew ktlintCheck detekt lintDebug test koverVerify
./gradlew :app:connectedDebugAndroidTest       # smoke and end-to-end tests, on a device or emulator
```

## Documents

| Document | Content |
|---|---|
| [PRD.md](PRD.md) | Product requirements: features, rules, acceptance criteria, milestones |
| [DESIGN.md](DESIGN.md) | Visual and interaction design: tokens, board system, screens, responsive layouts |
| [ARCHITECTURE.md](ARCHITECTURE.md) | Technical design: layers, modules, services, data, testing, CI/CD |

## Built on

- [Stockfish](https://github.com/official-stockfish/Stockfish) — chess engine (GPL-3.0)
- [bbpPairings](https://github.com/BieremaBoyzProgramming/bbpPairings) — FIDE Dutch Swiss pairing (Apache-2.0)
- [chesslib](https://github.com/bhlangonijr/chesslib) — chess rules (Apache-2.0)
- [lichess-org/chess-openings](https://github.com/lichess-org/chess-openings) and the [Lichess open database](https://database.lichess.org/), filtered by the [Lichess Elite Database](https://database.nikonoel.fr/) — opening data (CC0)

## License

[GPL-3.0](LICENSE). Chess Assets embeds Stockfish, so the whole app is free software.
