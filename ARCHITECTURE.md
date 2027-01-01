# Chess Assets — Architecture

Technical design for the Android app. Product scope: [PRD.md](PRD.md). Visual design: [DESIGN.md](DESIGN.md).

---

## 1. Goals and constraints

- **Offline**: no backend. Everything runs on the device; sync is phone-to-phone.
- **Separated layers**: UI, controller, service, model, data — each testable on its own.
- **Pure-Kotlin core**: chess rules, clock, tournament logic run on the plain JVM, so most tests need no emulator.
- **Flexible**: every concept with several variants (pairing system, tiebreak, time control mode, board theme, piece set) is an interface with one implementation per variant. Adding a variant = adding a class.
- **Reuse proven components** for hard problems: Stockfish (engine), bbpPairings (FIDE Dutch pairing), chesslib (rules), Lichess open data (openings).
- **GPL-3.0** for the whole app (Stockfish).

## 2. Tech stack

| Concern | Choice |
|---|---|
| Language | Kotlin (latest stable 2.x), Java 21 toolchain |
| UI | Jetpack Compose, Material 3, Material 3 adaptive (window size classes), Navigation Compose (type-safe routes) |
| Controller | AndroidX ViewModel + `StateFlow` (unidirectional data flow) |
| Concurrency | Kotlin coroutines and Flow; dispatchers injected |
| DI | Hilt |
| Persistence | Room (app data), DataStore (settings), read-only SQLite (openings DB) |
| Serialisation | kotlinx.serialization (JSON) |
| Chess rules | `com.github.bhlangonijr:chesslib` (Apache-2.0) wrapped behind our own types |
| Engine | Stockfish 19, built from source with the NDK, run as a UCI child process |
| Swiss pairing | bbpPairings (Apache-2.0), built with the NDK, run as a child process with TRF files |
| Sync | Google Nearby Connections (`play-services-nearby`), QR via CameraX frames decoded and generated with ZXing core |
| Exports | Android `PdfDocument`, Compose-to-bitmap for PNG |
| Build | Gradle Kotlin DSL, version catalog `gradle/libs.versions.toml`, AGP latest stable |
| SDK | minSdk 26, target/compile latest stable |
| ABIs | arm64-v8a, x86_64 |
| Quality | ktlint, detekt, Android Lint |
| Tests | JUnit 5 (JVM modules), JUnit 4 runner for Android instrumented tests, Turbine, Compose UI test, Robolectric where needed |

## 3. Layers

```
┌───────────────────────────────────────────────┐
│ UI (Compose screens, design system)           │  :app  ui.*
├───────────────────────────────────────────────┤
│ Controller (ViewModels: UiState + onAction)   │  :app  feature.*.XxxViewModel
├───────────────────────────────────────────────┤
│ Service (domain logic, use cases, ports)      │  :core:*  (pure Kotlin)
├───────────────────────────────────────────────┤
│ Model (immutable data classes, value types)   │  :core:model
└───────────────────────────────────────────────┘
          ▲ implements ports
┌───────────────────────────────────────────────┐
│ Data / infrastructure                         │  :data  :engine  :pairing-native  :sync
│ Room, DataStore, files, Stockfish process,    │
│ bbpPairings process, Nearby Connections       │
└───────────────────────────────────────────────┘
```

**Dependency rule**: UI → Controller → Service → Model. Infrastructure modules depend on the service modules and implement their **ports** (interfaces such as `ChessEngine`, `DutchPairingEngine`, `TournamentRepository`, `SyncTransport`). Service code never imports Android, Room, or process APIs. Hilt binds ports to implementations in `:app`.

| Layer | Responsibility | Must not |
|---|---|---|
| UI | Render `UiState`, send actions, navigation, animation, accessibility | Hold business state, call services directly |
| Controller | Map actions to service calls, combine flows into one `UiState`, survive configuration changes, handle one-off events (snackbar, navigation) | Contain chess / tournament rules |
| Service | Rules, pairing, tiebreaks, clock math, analysis orchestration, sync protocol logic | Touch Android framework classes |
| Model | Data shapes, invariants in constructors (`require`) | Have behaviour beyond small pure helpers |
| Data | Persist and load, run native binaries, talk to radios | Make domain decisions |

## 4. Gradle modules

```
chess-assets/
├── app/                      Android app: UI + ViewModels + Hilt wiring
├── core/
│   ├── model/                Pure Kotlin: Player, Tournament config, TimeControl, Game metadata, ids
│   ├── chess/                Pure Kotlin: Position, Move, rules facade over chesslib, SAN, FEN, PGN, game tree, ChessEngine port
│   ├── clock/                Pure Kotlin: clock state machine, time control modes
│   └── tournament/           Pure Kotlin: events, reducer, commands, pairing systems, tiebreaks, TRF, standings
├── engine/                   Android lib: Stockfish binaries + UCI client (implements ChessEngine)
├── pairing-native/           Android lib: bbpPairings binaries + adapter (implements DutchPairingEngine)
├── data/                     Android lib: Room, DataStore, bundled openings.db and its reader, backup zip
├── sync/                     Android lib: sync protocol + Nearby Connections transport
├── tools/
│   └── opening-builder/      JVM CLI (not shipped): builds openings.db from Lichess games
├── native/                   Git submodules: Stockfish (tag sf_19), bbpPairings (pinned commit)
├── docker/                   CI Dockerfile
└── .github/workflows/        ci.yml, release.yml
```

Module dependencies:

```
app ──► core:model, core:chess, core:clock, core:tournament, engine, pairing-native, data, sync
engine ─────────► core:chess
pairing-native ─► core:tournament
data ───────────► core:model, core:chess, core:tournament
sync ───────────► core:model, core:tournament
core:tournament ► core:model
core:clock ─────► core:model
core:chess ─────► core:model, chesslib
tools:opening-builder ► core:chess
```

UI features are **packages** inside `:app`, not modules (one developer; module-per-feature adds build cost without benefit):

```
app/src/main/kotlin/io/github/nyavotiana23/chessassets/
├── ui/designsystem/   theme tokens, typography, components (buttons, steppers, result picker…)
├── ui/board/          ChessBoard composable, EvalBar, MoveList, piece/board theme rendering
├── feature/home/
├── feature/clock/
├── feature/tournament/   (list, wizard, players, rounds, standings, bracket, export)
├── feature/sync/
├── feature/play/         (local 2-player)
├── feature/bot/
├── feature/analysis/
├── feature/openings/
├── feature/manual/
├── feature/editor/
├── feature/library/
├── feature/settings/
└── di/                   Hilt modules binding ports to implementations
```

Package / application id: `io.github.nyavotiana23.chessassets`.

## 5. Model (`:core:model`)

Immutable data classes, ids as value classes:

```kotlin
@JvmInline value class PlayerId(val value: String)
@JvmInline value class TournamentId(val value: String)

data class Player(
    val id: PlayerId,
    val lastName: String,
    val firstName: String,
    val gender: Gender,
    val rating: Int?,            // null = unrated
    val title: Title?,
    val club: String?,
    val fideId: Long?,
    val birthYear: Int?,
)

enum class GameResult { WHITE_WINS, DRAW, BLACK_WINS, WHITE_FORFEIT_WIN, BLACK_FORFEIT_WIN, DOUBLE_FORFEIT }

data class Scoring(val win: Score, val draw: Score, val loss: Score,
                   val pairingBye: Score, val requestedBye: Score, val forfeitWin: Score)
```

`Score` is a value class over an `Int` of half-points (no floating point for scores).

## 6. Services

### 6.1 Chess rules (`:core:chess`)

- `Position`, `Move`, `Square`, `Piece` are our own types; chesslib is an implementation detail behind `Rules` (`legalMoves`, `play`, `isCheckmate`, `drawStatus`, `toFen`, `fromFen`, `san`).
- `GameTree`: nodes with a main line and variations; used by analysis, openings and the move list.
- `Pgn`: parse (multi-game, comments, NAGs, `[%eval]`) and write.
- `PositionKey`: 64-bit Zobrist key (from chesslib), ignoring move clocks; shared with the opening builder so app and DB agree.
- `PositionValidator`: editor rules (PRD F9.2).
- Port:

```kotlin
interface ChessEngine {
    fun analyse(request: AnalysisRequest): Flow<AnalysisInfo>   // MultiPV lines, depth, nps; cancel = stop
    suspend fun bestMove(request: SearchRequest): EngineMove       // movetime or clock-based
    suspend fun configure(options: EngineOptions)                  // threads, hash
}
```

- `GameReviewService`: walks a game, calls `bestMove`/`analyse` per position with a time limit, computes win% and classifies moves (PRD F6.4), emits progress.
- `BotPlayer`: wraps `ChessEngine` for F8 (time policy, draw-offer policy).

### 6.2 Clock (`:core:clock`)

A pure state machine; time comes from an injected `TimeSource` (monotonic nanoseconds), so tests use a fake clock.

```kotlin
sealed interface TimeControlMode {
    data object SuddenDeath : TimeControlMode
    data class Fischer(val increment: Duration) : TimeControlMode
    data class Bronstein(val delay: Duration) : TimeControlMode
    data class SimpleDelay(val delay: Duration) : TimeControlMode
    data object Hourglass : TimeControlMode
}
data class Period(val moves: Int?, val base: Duration, val mode: TimeControlMode) // moves = null: rest of game
data class TimeControl(val name: String, val white: List<Period>, val black: List<Period>) // asymmetric allowed

class ChessClock(control: TimeControl, time: TimeSource) {
    val state: StateFlow<ClockState>
    fun start(); fun press(side: Side); fun pause(); fun resume()
    fun adjust(side: Side, remaining: Duration, moves: Int)   // arbiter correction
}
```

Each mode implements how time is charged and added (`onTurnStart`, `onTurnEnd`). Period changes trigger on the move count. The UI ticks with `withFrameNanos`; the state is derived from timestamps, never from summing ticks (no drift). `ClockState` is persisted on pause / background (PRD F1.15).

### 6.3 Board UI component (`:app` `ui.board`)

Not a library: a Compose `Canvas` board, because flexibility (themes, table mode, arrows, a11y) is a core requirement.

```kotlin
@Composable
fun ChessBoard(
    state: BoardUiState,          // position, orientation, highlights, arrows, legal targets, last move
    appearance: BoardAppearance,  // BoardTheme + PieceSet + coordinates + highlight colours
    onMove: (MoveIntent) -> Unit,
    modifier: Modifier = Modifier,
)
```

- `BoardTheme` (sealed: `Colors(light, dark)`, `Texture(lightRes, darkRes)`) and `PieceSet` (id + vector drawables) are data, so new themes are assets plus one entry.
- Piece SVGs are converted to Android VectorDrawables at build time (Gradle task over the SVG sources), loaded as `ImageVector`.
- Semantics: one semantics node per square for TalkBack.

### 6.4 Tournament (`:core:tournament`)

**Event-sourced core.** A tournament is the fold of an append-only list of events. This gives undo, an audit log (PRD F2.24), result corrections with recalculation (F2.16) and trivial sync (F3: send events).

```kotlin
sealed interface TournamentEvent {
    val seq: Long
    val at: Instant
}
// TournamentCreated(config) · SettingsChanged(...) · PlayerAdded(player) · PlayerUpdated(player)
// PlayerRemoved(id) · SeedingChanged(order) · TournamentStarted
// RoundPaired(round, boards, byes) · RoundUnpaired(round) · PairingEdited(round, edit, warnings)
// ResultRecorded(round, board, result) · ResultCorrected(round, board, old, new)
// PlayerWithdrawn(id, fromRound) · ByeRequested(id, round) · LateEntry(id, missedRoundPoints)
// KnockoutGameRecorded(matchId, gameIndex, result) · TournamentFinished

fun reduce(state: TournamentState, event: TournamentEvent): TournamentState   // pure
```

- `TournamentService` validates **commands** (`AddPlayer`, `PairNextRound`, `RecordResult`, …) against the current state, returns events or a typed error (`DomainError.RoundIncomplete(boards)`), and appends them through the `TournamentRepository` port.
- `TournamentState` is cached as a snapshot every N events for fast loading.

**Pairing systems** — one interface, one class per system:

```kotlin
interface PairingSystem {
    val id: PairingSystemId                      // SWISS_DUTCH, ROUND_ROBIN, DOUBLE_ROUND_ROBIN, KNOCKOUT
    suspend fun pair(state: TournamentState): PairingOutcome   // next round, or all rounds for RR
}
```

| Implementation | How |
|---|---|
| `SwissDutchPairing` | Writes the state as TRF-2026 (with acceleration records when Baku is on), calls the `DutchPairingEngine` port (bbpPairings), parses the output into boards; colours and byes come from bbpPairings. |
| `RoundRobinPairing` | FIDE Berger tables (C.05 Annex 1) generated by the standard rotation algorithm; odd N adds a bye slot. Verified against the published tables for N = 3…16. |
| `DoubleRoundRobinPairing` | Round robin, then the same cycle with colours reversed. |
| `KnockoutPairing` | Seeded bracket (standard placement), byes to top seeds, match state machine (games, tiebreak stages, Armageddon). |

**Tiebreaks** — one interface, one class per FIDE C.07 code:

```kotlin
interface Tiebreak {
    val code: String                 // "BH", "BH-C1", "SB", "DE", ...
    fun compute(ctx: TiebreakContext): Map<PlayerId, TiebreakValue>
}
```

`TiebreakContext` exposes the cross results, unplayed-round handling per C.07, and the round limit (for "standings after round N"). `StandingsCalculator` sorts by points then the configured tiebreak list, and assigns shared ranks.

**TRF**: `TrfWriter` / `TrfReader` (TRF-2026) for bbpPairings, import and export.

### 6.5 Openings

- Read-only SQLite file `openings.db` shipped in the assets of `:data`, copied to app storage when its build stamp (`openings.db.build`) changes, and opened read-only.
- Schema:

```sql
CREATE TABLE position (
  key INTEGER PRIMARY KEY,      -- PositionKey (64-bit)
  eco TEXT, name TEXT,          -- only for named positions (lichess chess-openings)
  cp INTEGER, mate INTEGER, depth INTEGER   -- from Stockfish, White's point of view, nullable
);
CREATE TABLE move (
  key INTEGER NOT NULL, uci TEXT NOT NULL,
  white INTEGER NOT NULL, draws INTEGER NOT NULL, black INTEGER NOT NULL,
  avg_rating INTEGER NOT NULL,
  PRIMARY KEY (key, uci)
) WITHOUT ROWID;
CREATE TABLE opening (eco TEXT, name TEXT, pgn TEXT, key INTEGER);  -- for search and family browsing
CREATE TABLE meta (k TEXT PRIMARY KEY, v TEXT);                      -- build date, filters, source months
```

- `OpeningExplorer` service (port `OpeningBook`, implemented in `:data`): `moves(key)`, `named(key)`, `search(text)`, `family(ecoLetter)`. The name of the current position = deepest named ancestor on the path.

**Builder** (`tools/opening-builder`, JVM CLI, run manually, not in CI):

1. Read the names and lines of `lichess-org/chess-openings` (`--names`, or the latest commit).
2. Read PGN files (`--games`): keep rated Rapid + Classical games, both players ≥ 2200, and replay their first 40 plies with `:core:chess`.
3. Keep the positions reached in ≥ 30 games, and count W/D/B and the average rating of each move. Named lines stay even without games.
4. Evaluate every position with a UCI engine (`--engine`), one single-threaded process per core, at depth 15.
5. Write `openings.db` and record its metadata. Target ≤ 50 MB.

The games come from the [Lichess Elite Database](https://database.nikonoel.fr/), a monthly subset of the Lichess open database with its strongest players: 2021-07 to 2021-11 and 2025-02 to 2025-11. The full Lichess dumps hold 20 to 30 GB a month for the same few percent of useful games, and the Lichess evaluation database is a 22 GB download. The built file is committed in `data/src/main/assets`.

### 6.6 Engine (`:engine`)

- Stockfish built from the `native/stockfish` submodule (tag `sf_19`) with the NDK for arm64-v8a and x86_64, NNUE net embedded. Output named `libstockfish.so` in `jniLibs/<abi>/`, with `useLegacyPackaging = true` so it is extracted to `nativeLibraryDir` (Android 10+ forbids executing files from app data; the native library dir is executable).
- `StockfishProcess`: `ProcessBuilder(nativeLibraryDir/libstockfish.so)`, one long-lived process, started lazily, stopped after 60 s idle or on `onTrimMemory`.
- `UciClient`: coroutine reader on stdout (`Dispatchers.IO`, single thread), writer for commands; parses `info` / `bestmove`. **Single-flight**: one search at a time; a new request sends `stop`, waits for `bestmove`, then starts. Crash → restart once, then surface `EngineError`.
- `StockfishEngine : ChessEngine` maps requests to `position fen … moves …` + `go movetime | depth | infinite | wtime btime winc binc` and `setoption Threads / Hash / MultiPV`.

### 6.7 Pairing native (`:pairing-native`)

- bbpPairings built from `native/bbpPairings` with the NDK clang toolchain (its Makefile, `CXX` pointed at the NDK) as an executable `libbbppairings.so`, same packaging trick as Stockfish.
- `BbpPairingEngine : DutchPairingEngine`: writes the TRF to cache, runs `libbbppairings.so --dutch in.trf -p out.txt`, parses the output, deletes temp files. Timeout 10 s; non-zero exit → `PairingError` with stderr text.
- For JVM tests, the same source is built for the host (Linux x86_64) in the Docker image and the adapter accepts the binary path.

### 6.8 Sync (`:sync`)

Pure protocol logic separated from the transport:

```kotlin
interface SyncTransport {                       // implemented by NearbyTransport; FakeTransport in tests
    fun advertise(session: SessionInfo): Flow<TransportEvent>
    fun connect(qr: QrPayload): Flow<TransportEvent>
    suspend fun send(peer: PeerId, message: ByteArray)
}
```

- **QR payload**: `chessassets://join?v=1&e=<endpointName>&t=<sessionToken>&k=<tournamentId>`. Token: 128-bit random, single session.
- **Nearby**: `Strategy.P2P_STAR`, service id `io.github.nyavotiana23.chessassets.sync`. Guest discovers the endpoint named in the QR, requests a connection; host accepts automatically only after the first message `Hello(token)` matches, otherwise disconnects.
- **Messages** (kotlinx.serialization JSON; `BYTES` payloads for small messages, `STREAM` payloads above 32 KB):

| Message | Direction | Content |
|---|---|---|
| `Hello` | guest → host | token, app version, device name |
| `Welcome` | host → guest | role (viewer / deputy), tournament id |
| `Events` | host → guests | `fromSeq`, list of `TournamentEvent` (the full log on join, then deltas) |
| `Ack` | guest → host | last applied `seq` (resync starts there after reconnect) |
| `ResultProposal` | deputy → host | round, board, result |
| `ProposalDecision` | host → deputy | accepted / rejected |
| `HostHandover` | host → guest | promotes the guest; others are told to reconnect to the new QR |
| `GameTransfer` | any → any | PGN text (F3.8) |

- Guests store the received events in their own Room DB, so any guest can take over as host (PRD F3.7).
- Permissions requested per API level: `BLUETOOTH_SCAN`, `BLUETOOTH_ADVERTISE`, `BLUETOOTH_CONNECT`, `NEARBY_WIFI_DEVICES` (33+), `ACCESS_FINE_LOCATION` (≤ 32), `CAMERA` for the scanner.

## 7. Data (`:data`)

**Room** (`ChessAssetsDatabase`), schema exported to `data/schemas/` and covered by migration tests:

| Table | Content |
|---|---|
| `tournament` | id, name, system, status, created/updated, snapshot JSON, snapshot seq |
| `tournament_event` | tournament id, seq, type, payload JSON, timestamp — PK (tournament id, seq) |
| `game` | id, PGN, white/black names, result, source (local, bot, import, sync, tournament), opening key, created |
| `game_review` | game id, per-ply evaluation and classification JSON |
| `time_control` | saved custom time controls (JSON) |
| `repertoire` | favourite positions / openings |
| `manual_progress` | lesson id, read flag, solved exercises |

**DataStore** (Proto) for settings: board appearance, gameplay, sound, engine, language, theme.

**Backup**: `BackupService` writes a zip (`manifest.json`, `tournaments/*.json` as event logs, `games.pgn`, `settings.json`, …) and restores it (merge or replace) inside one Room transaction.

**Writes are durable before the UI confirms**: commands append events in a transaction; the ViewModel updates only from the database flow.

## 8. Controller pattern (ViewModels)

```kotlin
@HiltViewModel
class RoundsViewModel @Inject constructor(
    private val tournaments: TournamentService,
    savedState: SavedStateHandle,
) : ViewModel() {
    val state: StateFlow<RoundsUiState> = ...      // combine(tournament flow, selected round)
    val effects: Flow<RoundsEffect> = ...          // snackbar, navigation (Channel-backed)
    fun onAction(action: RoundsAction) { ... }     // sealed interface of user actions
}
```

- One `UiState` data class per screen, one sealed `Action` type, one `Effect` stream.
- No Android `Context` in ViewModels.
- Screen composables take `state` + `onAction` only (previewable, testable without Hilt).

## 9. Cross-cutting

- **Errors**: domain errors are typed results (`sealed interface DomainError`), shown as messages that say what to do. Infrastructure failures (engine crash, pairing binary error, Nearby disconnect) are mapped to domain errors at the port boundary. No empty `catch` blocks; unexpected exceptions are logged with `Log.e` and surfaced as a generic error state.
- **Threading**: dispatchers (`Main`, `IO`, `Default`) are injected via a `DispatcherProvider` so tests use `StandardTestDispatcher`.
- **Localisation**: all strings in `values/strings.xml` (EN, default) and `values-fr/strings.xml`; `locales_config.xml` + `AppCompatDelegate.setApplicationLocales` for in-app switching. Manual content is stored as structured JSON per language in assets (`manual/en/*.json`, `manual/fr/*.json`): text blocks, diagrams (FEN, arrows, highlights), steps, exercises (FEN + solution moves).
- **Logging**: no third-party analytics; debug logs stripped from release via R8 rules.
- **R8**: enabled for release; keep rules for kotlinx.serialization and Room.

## 10. Testing

| Level | Location | Tools | What |
|---|---|---|---|
| **Unit** | `core/*/src/test`, `app/src/test` | JUnit 5, Turbine, kotlin-test | Rules and PGN/FEN (perft on standard positions, PGN round-trip), clock modes with a fake `TimeSource` (each mode, multi-period, hourglass, drift), Berger tables vs FIDE tables, knockout bracket placement and tiebreak stages, tiebreaks vs C.07 worked examples, reducer and command validation, TRF round-trip, standings with shared ranks, game-review classification, ViewModels with fake services |
| **Integration** | `*/src/test` (JVM) and `*/src/androidTest` | JUnit, Robolectric, AndroidX Test, Hilt testing | Room DAOs and migrations (in-memory), backup round-trip, real Stockfish binary (mate-in-2 returns the mating move; MultiPV returns N lines; `stop` during search), real bbpPairings on reference TRF files (golden pairings), sync protocol host ↔ 2 guests over `FakeTransport` (join, deltas, reconnect resync, proposal, handover), Hilt graph builds |
| **Smoke** | `app/src/androidTest/smoke` | Compose UI test on emulator | Create Swiss tournament → add 4 players → pair R1 → enter results → standings correct; play a bot game until the bot replies; start, press and pause the clock; open an opening and jump to analysis |
| **End to end** | `app/src/androidTest/e2e` | Compose UI test on emulator, Test Orchestrator | Whole user journeys: a local game to checkmate, library and analysis; an unfinished game after a restart; edited position, underpromotion and draw; the bot and the analysis find a mate (real Stockfish); PGN import, review, search, rename, delete; round robin from creation to final standings; a manual exercise; settings and language kept; backup, delete, restore |
| **Container** | `docker/Dockerfile` | Docker | The unit, integration and native builds run in one reproducible image; smoke tests need an emulator outside it |

Test data: `testdata/trf/` (reference tournaments), `testdata/pgn/`, `testdata/fen/`.

Rules: `:core:chess`, `:core:clock` and `:core:tournament` keep ≥ 90 % line coverage (`./gradlew koverVerify`); no test touches the network; flaky tests are fixed or deleted, never retried blindly. Device tests extend `AppTest`: each one starts with an app without data, waits for what the user sees and never for a delay, and leaves a screenshot in `app/build/outputs/connected_android_test_additional_output/` when it fails.

## 11. Build, container and CI/CD

### 11.1 Native builds

`scripts/build-native-stockfish.sh` and `scripts/build-native-bbp.sh` build Stockfish and bbpPairings with the NDK for one target (`arm64-v8a`, `x86_64` or `host`) and copy the outputs into `engine/src/main/jniLibs/<abi>/` and `pairing-native/src/main/jniLibs/<abi>/`. Outputs are cached in CI by submodule commit hash. Host builds (Linux x86_64) are produced for JVM integration tests.

### 11.2 Docker image (`docker/Dockerfile`)

- Base: `eclipse-temurin:21-jdk` (Ubuntu).
- Android command-line tools, platform, build-tools, NDK (pinned). No emulator: smoke tests need KVM, so CI runs them on the runner.
- `make`, `clang`, `zstd` for native host builds.
- Published to `ghcr.io/nyavotiana23/chess-assets-ci` by `ci-image.yml` when the Dockerfile changes on `main`.
- Local use:

```bash
docker run --rm -it -v "$PWD":/work -w /work \
  ghcr.io/nyavotiana23/chess-assets-ci:latest ./gradlew check
```

### 11.3 GitHub Actions

`ci.yml` — on push to `main` and on pull requests. The native binaries come from two composite actions (`build-stockfish`, `build-bbppairings`), cached by submodule commit.

1. `lint`: `./gradlew ktlintCheck detekt lintDebug`
2. `test`: `./gradlew test koverVerify` (unit + JVM integration, uses host binaries)
3. `build`: `./gradlew assembleDebug`
4. `smoke`: smoke and end-to-end tests on an emulator with KVM (API 35, Google APIs, so Play services are present), `./gradlew :app:connectedDebugAndroidTest`; reports, logs and screenshots are uploaded when it fails

`release.yml` — on tag `v*`:

1. Decode `SIGNING_KEYSTORE_BASE64` to a temp file; Gradle `signingConfigs.release` reads `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD` from the environment (local builds fall back to debug signing).
2. `./gradlew bundleRelease`, then `assembleRelease` (per-ABI APK splits). The tag gives the version name and code.
3. Create a GitHub Release with the AAB, APKs, SHA-256 sums, `LICENSE`, `THIRD_PARTY_NOTICES.md` and the exact Stockfish / bbpPairings source references (GPL compliance).

Secrets live only in GitHub repository secrets. The keystore is stored outside the repository; it is the **upload key** for Google Play App Signing. `.gitignore` excludes `*.jks`, `*.keystore`, `keystore.properties`, `local.properties`.

Branch protection on `main` (required checks: lint, test, build, smoke) is a repository setting.

## 12. Licensing compliance

- `LICENSE`: GPL-3.0 full text.
- `THIRD_PARTY_NOTICES.md` (added with the code): Stockfish (GPL-3.0), bbpPairings (Apache-2.0 + NOTICE), chesslib (Apache-2.0), Lichess data (CC0), each piece set with its license and attribution, Inter font (OFL).
- In-app Settings → About lists the same and links to the source code.

## 13. Decision log

| # | Decision | Reason |
|---|---|---|
| D1 | Stockfish as the only engine, full strength | Strongest free engine; "bot max level only" |
| D2 | GPL-3.0 for the whole app | Required to ship Stockfish |
| D3 | Engine and pairing as child processes, not JNI | Simpler build, crash isolation, same binary as upstream; Android allows executing from `nativeLibraryDir` |
| D4 | bbpPairings for the Dutch system | FIDE-rules implementation, Apache-2.0; JaVaFo has no redistribution license |
| D5 | Berger, double RR and knockout in Kotlin | Simple, fully specified algorithms |
| D6 | Event-sourced tournaments | Audit log, corrections with recalculation, and sync come from one mechanism |
| D7 | Own opening tree from Lichess CC0 games | No free deep opening book with a redistribution license; masters DB not downloadable |
| D8 | Nearby Connections for sync | Works without internet or shared Wi-Fi, like Xender |
| D9 | Feature packages, not feature modules | One developer; fewer modules, faster builds |
| D10 | Hilt for DI | Standard Android DI; easy test replacement across modules |
| D11 | Own Compose board | Themes, table mode, arrows and accessibility need full control |
| D12 | Docker image for build and tests | Same environment locally and in CI |
