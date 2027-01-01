# Chess Assets — Product Requirements Document

| | |
|---|---|
| **Product** | Chess Assets (working name, will be renamed) |
| **Platform** | Android only (phones first, tablets supported) |
| **Language** | Kotlin, Jetpack Compose |
| **License** | GPL-3.0-or-later (required by the embedded Stockfish engine) |
| **Status** | Implemented, before beta |
| **Last update** | 2026-12-30 |

Related documents: [DESIGN.md](DESIGN.md) (visual and interaction design), [ARCHITECTURE.md](ARCHITECTURE.md) (technical design).

---

## 1. Vision

One offline Android app that holds every practical tool a chess player, club or arbiter needs: a precise chess clock, a tournament manager that does the pairings for you, a rules manual, an opening explorer, a game analysis board, local two-player games and a full-strength engine opponent.

The tournament manager is the core reason for the app: organising a club or school tournament by hand is slow and error-prone, especially the pairings. Chess Assets makes creating a tournament, entering players, pairing rounds, entering results and reading standings fast and correct, on one phone, with no internet.

## 2. Product principles

1. **Offline first.** Every feature works in airplane mode. The only radio use is local phone-to-phone sync (Bluetooth / Wi-Fi Direct). No accounts, no backend, no analytics, no ads.
2. **No AI explanations.** No language model anywhere. Explanations (rules, tactics, systems, tiebreaks) are static texts written by us. Engine output is shown as numbers, arrows and symbols only.
3. **One strong engine.** Stockfish (latest stable, currently Stockfish 19) powers both the bot and the analysis. The bot always plays at full strength.
4. **Flexible everywhere.** Board orientation, board colours, piece sets, input method, sounds, engine resources, tournament rules, scoring, tiebreak order and clock modes are all user-configurable.
5. **Correct before clever.** Pairings follow FIDE rules (Dutch system, Berger tables). Tiebreaks follow FIDE C.07. Clock modes follow the FIDE Laws of Chess.
6. **Bilingual.** French and English, switchable in the app (default: system language).
7. **Open source.** GPL-3.0, public repository, reproducible builds.

## 3. Users

| Persona | Need | Key features |
|---|---|---|
| **Arbiter / organiser** (club, school, open) | Run a tournament from a phone without errors or paper | Tournament manager, sync, clock, export |
| **Club player** | Prepare openings, analyse own games, train against a strong opponent | Openings, analysis, bot, game library |
| **Beginner / learner** | Learn the rules and basic tactics | Rules manual with interactive boards and exercises |
| **Casual pair of players** | Play on one phone, with or without a clock | Local 2-player, clock |

## 4. Scope overview

| ID | Feature | Priority |
|---|---|---|
| F1 | Chess clock | Must |
| F2 | Tournament manager | Must |
| F3 | Tournament and game sync by QR code | Must |
| F4 | Rules manual and basic tactics | Must |
| F5 | Opening explorer | Must |
| F6 | Game analysis | Must |
| F7 | Local two-player game | Must |
| F8 | Play against the bot | Must |
| F9 | Position editor and game library | Must |
| F10 | Settings and customisation | Must |
| F11 | Backup and restore | Should |

The home screen is a hub with one entry per feature (see DESIGN.md §5.1).

---

## 5. Feature requirements

Requirement IDs (`F1.3`, …) are referenced by tests and issues.

### F1 — Chess clock

**Time control modes** (FIDE Laws of Chess, 2023 edition, Art. 6.3):

| Mode | Behaviour |
|---|---|
| **Sudden death** | Fixed time, no addition. |
| **Fischer increment** (cumulative) | After each move, the increment is added to the player's time. |
| **Bronstein delay** | After each move, the time used is added back, up to the delay amount. The clock counts down from the start of the move. |
| **Simple (US) delay** | When the player's turn starts, a delay countdown runs first; the main time only starts when the delay is used up. |
| **Hourglass** | Time used by one player is added to the opponent. |
| **Multi-period** | A sequence of periods, each with a move count (or "rest of game"), base time and its own increment/delay. Example FIDE standard: 90 min for 40 moves, then 30 min for the rest of the game, +30 s per move from move 1. |

Bronstein and simple delay give the same final result but show the time differently, so both are offered.

**Requirements**

- F1.1 Presets: Bullet (1+0, 2+1), Blitz (3+0, 3+2, 5+0, 5+3), Rapid (10+0, 10+5, 15+10, 25+10), Classical (60+30, 90+30, 90/40 + 30 +30 s).
- F1.2 Custom time control builder: any mode above, any number of periods, values in hours / minutes / seconds.
- F1.3 Asymmetric time: each side can have a different time control (handicap / odds games).
- F1.4 Custom time controls can be named, saved, edited, deleted and reordered.
- F1.5 Move counter per side; period changes happen automatically at the configured move count.
- F1.6 Pause / resume; reset; swap sides.
- F1.7 Arbiter correction: while paused, edit either side's remaining time and move count.
- F1.8 Low-time warning (configurable threshold, default 10 s): colour change, optional beep.
- F1.9 Flag fall: the side's half turns red, a sound plays, the clock stops; the other side's time is frozen.
- F1.10 Tenths of a second are shown below a configurable threshold (default 20 s).
- F1.11 Sounds and vibration on press, on low time and on flag fall; each can be turned off.
- F1.12 Screen stays on while the clock runs. Full screen in portrait and landscape. The top half is rotated 180° in portrait so the opponent can read it.
- F1.13 Accidental-press protection: a press on the side that is not running is ignored; a press is debounced (≈150 ms).
- F1.14 Timing uses a monotonic clock. Drift must be below 50 ms over 1 hour.
- F1.15 If the app is backgrounded or killed while the clock runs, the clock is restored **paused** with the correct remaining times.
- F1.16 The clock can be opened standalone, from a local game (F7), from a bot game (F8) or from a tournament pairing (F2.30).

### F2 — Tournament manager

#### F2.A — Creation wizard

Steps:

1. **General**: name, location (optional), dates (optional), arbiter name (optional).
2. **System**: Swiss (Dutch), Swiss accelerated (Baku), Round robin, Double round robin, Knockout. Each option has an (i) button with a short explanation and "when to use it" (texts in §5.F2.F).
3. **Rounds**: for Swiss, the number of rounds, with a suggestion based on the expected number of players (see §5.F2.F). Round robin and knockout compute rounds from the number of players.
4. **Time control**: pick a preset or a saved custom control (F1). Used to launch the clock from a pairing.
5. **Scoring**: win / draw / loss points (default 1 / ½ / 0; alternative 3 / 1 / 0), points for a pairing-allocated bye (default = a win, as in FIDE rules), points for a requested bye (default ½), points for a forfeit win (default = a win).
6. **Tiebreaks**: ordered list, drag to reorder, with defaults per system (see §5.F2.G).
7. **Expected number of players** (optional; used for the round suggestion only — the real number is the number of players entered).
8. **Summary** and create.

- F2.1 Every setting except the system can be changed before round 1 is paired. After that, only the name, metadata, tiebreak order and the number of remaining rounds (Swiss) can change.
- F2.2 The initial colour of the top seed for round 1 (White / Black / random) is configurable for Swiss.

#### F2.B — Players

- F2.3 Add players one by one. Required: last name, first name, gender (male / female / other — used only for prize categories). Optional: Elo rating, club, FIDE ID, title (GM, IM, FM, CM, WGM, WIM, WFM, WCM), birth year.
- F2.4 A player without Elo is "unrated" and is sorted after rated players, then alphabetically.
- F2.5 The starting rank (seeding) is computed by Elo descending, then title, then name. The arbiter can reorder manually before round 1.
- F2.6 Edit and delete players before round 1. After round 1, deleting becomes "withdraw" (F2.13).
- F2.7 Duplicate detection: warn when name + first name already exist.
- F2.8 Fast entry: after saving a player the form stays open and empty for the next one, with the keyboard up.
- F2.9 Import players from a TRF file or from CSV (last name, first name, gender, Elo, club, FIDE ID).

#### F2.C — Rounds, pairings and results

- F2.10 **Swiss**: the arbiter taps "Pair round N" when the previous round is complete. Pairings are produced by the FIDE Dutch system (bbpPairings, 2025 rules in force from 2026). Pairing a 200-player round must take under 2 s on a mid-range phone.
- F2.11 **Round robin / double round robin**: all rounds are generated at once from the FIDE Berger tables (C.05 Annex 1) when the arbiter starts the tournament. With an odd number of players, a "bye" slot is added.
- F2.12 **Knockout**: the bracket is generated at the start (see §5.F2.H).
- F2.13 Pairings view per round: board number, White (name, rating, points), Black (same), result field. Byes listed at the end.
- F2.14 Result entry: tap a board, choose `1-0`, `½-½`, `0-1`, `+/-` (White wins by forfeit), `-/+` (Black wins by forfeit), `-/-` (double forfeit). Large touch targets; one tap per result.
- F2.15 A round is complete when every board has a result. "Pair next round" is enabled only then.
- F2.16 Results can be corrected at any time. Standings are recomputed. If later rounds are already paired, the app warns that those pairings were made with the old result and are **not** redone.

#### F2.D — Dynamic management

- F2.17 **Late entry**: add a player after round 1. The player enters with 0 points (or ½ / 1 points per missed round, configurable per entry, as requested byes).
- F2.18 **Withdrawal**: withdraw a player from round N onward. Not paired anymore; results kept.
- F2.19 **Requested bye**: a player can ask not to be paired for a given future round, with the configured requested-bye points.
- F2.20 **Pairing-allocated bye**: automatic when the number of players to pair is odd (Swiss: chosen by the Dutch rules; round robin: by the Berger table).
- F2.21 **Forfeit**: entered as a result (`+/-`, `-/+`, `-/-`). In Swiss, a player who forfeits without notice is withdrawn from the next round unless the arbiter says otherwise (prompt).
- F2.22 **Manual pairing edit**: swap players between boards, swap colours, or pair two players manually. The app warns on rule breaks: players already met, colour rule broken (3 same colours in a row or colour difference > 2), a player paired twice, or a withdrawn player paired. The arbiter can confirm anyway; the edit is logged.
- F2.23 **Undo last pairing**: delete the pairings of the last round if no result was entered yet.
- F2.24 Every change is logged with a timestamp (audit log screen).

#### F2.E — Standings and exports

- F2.25 Standings: rank, name, rating, points, each tiebreak in the configured order, games played. Ties that remain after all tiebreaks share the rank (e.g. "3–4").
- F2.26 Standings after any past round ("after round N" selector).
- F2.27 Category filters: women, juniors by birth year (U8, U10, U12, U14, U16, U18, U20), rating brackets (configurable), unrated, club.
- F2.28 Player card: all games of the player with opponent, colour, result, running score, and performance rating.
- F2.29 Cross table (round robin) and progress table (Swiss).
- F2.30 From a pairing, "Start clock" opens F1 with the tournament time control. When the clock stops (flag or manual stop), the app asks for the result and fills the board.
- F2.31 Exports: pairings and standings as image (PNG, shareable) and PDF; full tournament as TRF-2026 file; standings as CSV.
- F2.32 Import a TRF file to continue a tournament started in another program.
- F2.33 Tournament list: active and finished tournaments, search, duplicate (copy settings and players), archive, delete (with confirmation).

#### F2.F — Pairing systems explained

These texts (FR and EN) are shown in the wizard (i) buttons, in the manual (F4 chapter "Tournament systems") and here.

| System | How it works | Rounds | Best for | Weak points |
|---|---|---|---|---|
| **Swiss (Dutch, FIDE)** | Players are never eliminated. Each round, players with the same score are grouped; inside a group the top half plays the bottom half by starting rank (1st of top half vs 1st of bottom half…). Two players never meet twice. Colours are balanced and alternated. | Fixed by the organiser, much fewer than the number of players. Rule of thumb: at least log₂(players) + 1 (e.g. 16 players → 5 rounds, 64 → 7). | Many players, few rounds (opens, club evenings, school events). | Early rounds give one-sided games (strong vs weak). The winner is less certain than in a round robin. |
| **Swiss accelerated (Baku, FIDE)** | Same as Swiss, but during the first rounds the top half of the starting list (group A) gets virtual points: typically +1 in the first half of the accelerated rounds and +½ in the second half. Strong players meet each other sooner. The virtual points are used only for pairing, never in standings. | Same as Swiss. Accelerated rounds configurable (default: first 2 rounds). | Large fields (≈ 50+ players) with few rounds. | Slightly more complex to explain to players. |
| **Round robin (Berger)** | Everyone plays everyone once. All pairings are fixed in advance by the FIDE Berger tables, which also balance colours. | N − 1 rounds for N players (N rounds if N is odd, one player rests each round). | Small groups (4–14 players), championships, closed events. | Too many rounds for large groups. |
| **Double round robin** | Everyone plays everyone twice, once with each colour. Second cycle = first cycle with colours reversed. | 2 × (N − 1) | Very small groups (4–8), team selection, training groups. | Long. |
| **Knockout** | Players are paired in a bracket; the loser of each match is eliminated. Each match can be 1, 2 or 4 games, with tiebreak games if equal. | log₂(N) rounded up (16 players → 4 rounds). | Fast events, cups, finals after a qualifying Swiss. | Harsh: one bad game ends the event. Only the winner (and finalists) are clearly ranked. |

#### F2.G — Tiebreaks explained (FIDE C.07, 2024 edition with amendments in force on 2026-03-01)

Unplayed games (byes, forfeits, withdrawals) are handled exactly as C.07 defines for each tiebreak. Explanations shown in the app:

| Code | Name | Meaning |
|---|---|---|
| DE | **Direct encounter** | Among tied players, the points they scored in games between themselves. Applies only if all tied players have played each other. |
| BH | **Buchholz** | Sum of the scores of all opponents. Rewards having faced stronger opponents. |
| BH-C1 | **Buchholz Cut-1** | Buchholz without the lowest-scoring opponent. Reduces the effect of one weak opponent. |
| BH-C2 | **Buchholz Cut-2** | Buchholz without the two lowest-scoring opponents. |
| BH-M1 | **Median Buchholz** | Buchholz without the highest and the lowest opponent scores. |
| SB | **Sonneborn-Berger** | Sum of the scores of the opponents a player beat, plus half the scores of the opponents a player drew with. Rewards results against strong opponents. Not used when unrated players make it meaningless (C.07 recommendation). |
| KS | **Koya** (round robin) | Points scored against the players who finished with at least 50 % of the maximum score. |
| WIN | **Number of wins** | Games won, including wins by forfeit. |
| WON | **Games won over the board** | Games won by actually playing. |
| BPG | **Games played with Black** | More Black games is considered harder. |
| BWG | **Games won with Black** | Wins with the Black pieces. |
| ARO | **Average rating of opponents** | Mean Elo of opponents met over the board. |
| TPR | **Tournament performance rating** | Rating that the results correspond to (FIDE formula). |
| PS | **Progressive score** | Sum of the running scores after each round. Rewards winning early. |

Default orders:

- Swiss: BH-C1, BH, DE, WIN.
- Round robin / double round robin: DE, SB, WIN, KS.
- Knockout: not applicable (matches are decided by tiebreak games).

The arbiter can add, remove and reorder any of them.

#### F2.H — Knockout details (standard FIDE World Cup style, configurable)

- F2.34 Seeding by starting rank. Standard bracket placement: seed 1 meets seed 2 only in the final, seeds 1–4 only in the semi-finals, etc. (1 vs N, 2 vs N−1 in slots that keep top seeds apart).
- F2.35 If the number of players is not a power of 2, the top seeds get a bye in round 1, so that round 2 has a power-of-2 number of players.
- F2.36 Match length per round: 1, 2 or 4 games (default 2). Colours alternate inside a match; the higher seed gets White in game 1 (configurable: random).
- F2.37 Tiebreak sequence if the match is equal (each step configurable, can be removed): 2 rapid games (15+10) → 2 rapid games (10+10) → 2 blitz games (5+3) → Armageddon (White 5 min, Black 4 min, +2 s from move 61; a draw qualifies Black). The arbiter records each game; the app shows which game comes next.
- F2.38 Optional third-place match between the semi-final losers.
- F2.39 Bracket view: zoomable tree, tap a match to open its games and result entry.

### F3 — Sync by QR code

Phone-to-phone, no internet, similar to Xender: one phone shows a QR code, the other scans it.

- F3.1 **Host** = the phone that owns the tournament (usually the arbiter's). Host is the single source of truth.
- F3.2 "Share tournament" shows a QR code. A guest scans it with the in-app scanner; the guest receives the full tournament and then live updates (pairings, results, standings) as long as both phones stay connected.
- F3.3 Transport: Google Nearby Connections (Bluetooth + Wi-Fi Direct, no shared Wi-Fi network needed). Requires Google Play services.
- F3.4 Guest roles chosen by the host when accepting:
  - **Viewer**: read-only.
  - **Deputy arbiter**: can enter results; each result is sent to the host as a proposal, and the host accepts or rejects it (or enables auto-accept for that deputy).
- F3.5 Several guests can be connected at the same time (target: 8).
- F3.6 Reconnection: a guest that loses the connection resynchronises automatically from the last update it received.
- F3.7 **Host transfer**: the host can hand the host role to a connected guest (e.g. battery low). If the host phone is lost, any guest holding a full copy can "take over as host"; a new QR code is shown for the others.
- F3.8 **Game sharing**: send one or more games (PGN) from the game library to another phone through the same QR flow.
- F3.9 Security: the QR code contains a single-use random session token; connections without it are rejected. Data never leaves the local radio link.
- F3.10 Clear permission prompts (Nearby devices / Bluetooth / location on older Android) with an explanation screen before the system dialog.

### F4 — Rules manual and basic tactics

Static content written by us, FR and EN, based on the FIDE Laws of Chess (edition in force since 2023-01-01). Every lesson uses interactive boards (diagrams with arrows and highlighted squares; step through moves).

- F4.1 **Chapters — Rules**: the board and setup; how each piece moves (king, queen, rook, bishop, knight, pawn); captures; check, checkmate, stalemate; castling (all conditions); en passant; promotion; draws (agreement, stalemate, threefold repetition, fifty-move rule, insufficient material, dead position, 75-move and fivefold automatic draws); touch-move rule; illegal moves; the chess clock (flag fall, increment and delay); notation (algebraic, PGN, FEN basics).
- F4.2 **Chapters — Basic tactics**: fork, pin (absolute / relative), skewer, discovered attack, discovered check, double check, deflection, decoy, overloading, removing the defender, back-rank mate, zwischenzug, x-ray.
- F4.3 **Chapters — Basic checkmates**: king + queen, king + rook, two rooks (ladder), king + two bishops (overview), plus classic patterns (smothered mate, Anastasia, Arabian, Boden, epaulette).
- F4.4 **Chapter — Tournament systems and tiebreaks** (texts of §5.F2.F and §5.F2.G).
- F4.5 Each lesson ends with 1–3 "find the move" exercises: the user plays the move on the board; right / wrong feedback; "show solution". Progress is saved (lesson read, exercises solved).
- F4.6 Every diagram can be opened in the analysis board (F6) or the position editor (F9).
- F4.7 Search across lessons.

### F5 — Opening explorer

- F5.1 **Data**, bundled, offline:
  - Opening names and ECO codes from `lichess-org/chess-openings` (CC0), kept in their original names (no translation).
  - Opening tree built by us from the Lichess open database (CC0), through its Lichess Elite Database subset: rated Rapid and Classical games where both players are rated 2200+, up to ply 40 (20 moves), keeping positions reached in at least ~30 games. Target size ≤ 50 MB.
  - Position evaluations computed by us with Stockfish when the tree is built.
- F5.2 **Browse**: by ECO family (A–E) and opening name, or by playing moves on the board from the start position.
- F5.3 **Search** by name or ECO code (e.g. "Najdorf", "B90").
- F5.4 For the current position show: opening name + ECO (deepest named position on the path), all continuation moves in the tree (the variations) sorted by number of games, each with game count, White / draw / Black percentages (bar), average rating and evaluation.
- F5.5 Move list with navigation (back, forward, start, jump to a move), board flip.
- F5.6 When the position has no more book moves: "Out of book" label.
- F5.7 "Analyse this position" button at any point, opening F6 with the moves played so far. Also "Play vs bot from here" (F8) and "Play locally from here" (F7).
- F5.8 Favourites: save openings / positions to a "My repertoire" list.
- F5.9 Optional live engine evaluation toggle (Stockfish, short search) when the bundled evaluation is missing.

### F6 — Game analysis

- F6.1 **Inputs**: paste PGN, import a `.pgn` file (multi-game files: choose a game), paste FEN, enter moves manually on the board, position editor (F9), a position from the openings (F5), a game from the library (F9) including games played in F7 and F8, a manual diagram (F4).
- F6.2 **Live analysis**: evaluation bar (centipawns or mate-in-N), best move arrow, 1 to 5 best lines (MultiPV, default 3) with depth, nodes per second; infinite analysis or fixed time / depth.
- F6.3 Play moves on the board to create variations; the move list is a tree (main line + side lines); promote a variation to main line; delete a variation.
- F6.4 **Game review** of a whole game: Stockfish evaluates every position (default 1 s per move, configurable), then shows:
  - an evaluation graph (tap a point to jump there),
  - symbols on moves: `??` blunder, `?` mistake, `?!` inaccuracy, and a "best move" marker,
  - counts of each per player.
  Classification uses the drop in winning chances of the mover, where win% = 50 + 50 × (2 / (1 + e^(−0.00368208 × cp)) − 1): drop ≥ 15 % → `??`, ≥ 10 % → `?`, ≥ 5 % → `?!` (thresholds configurable). No textual explanation.
- F6.5 Review runs with a progress bar and can be cancelled; results are saved with the game.
- F6.6 Export the analysed game as PGN with evaluations as comments (`{[%eval 0.35]}`) and symbols; share via Android share sheet or F3.
- F6.7 "Play vs bot from here" and "Continue locally from here".

### F7 — Local two-player game

- F7.1 Start from the initial position or any position (F5, F6, F9).
- F7.2 **Board orientation modes** (setting, also changeable during the game):
  - Fixed (White at the bottom, or Black at the bottom),
  - Auto-flip (the board turns after each move to face the player to move),
  - Table mode (phone flat between the players: no rotation; pieces and the top player's UI are drawn upside-down for the player sitting opposite).
- F7.3 Optional clock (any F1 time control) shown above and below the board; flag fall ends the game.
- F7.4 Takeback (both players confirm in table mode, one tap otherwise — configurable).
- F7.5 Draw offer, resign, claim draw. Threefold repetition and the fifty-move rule are detected and offered as claims; fivefold repetition and the 75-move rule end the game automatically. Stalemate, checkmate and insufficient material end the game automatically.
- F7.6 Every game is saved automatically to the library (F9), with players' names (optional) and result.
- F7.7 At the end: "Analyse game" (F6), "Rematch" (colours swapped), "Share PGN".

### F8 — Play against the bot

- F8.1 Engine: Stockfish, full strength only (no skill levels, no weakening). Single bot.
- F8.2 Choose colour: White, Black, random.
- F8.3 Start from the initial position or any position (F5, F6, F9).
- F8.4 Thinking time: without a clock, fixed time per move (default 2 s, configurable 0.5–30 s); with a clock (any F1 time control), the bot uses its clock (`wtime` / `btime` / increments).
- F8.5 Takeback allowed (takes back the bot's reply and the user's move).
- F8.6 **No hints** during the game: no evaluation bar, no best-move arrow, no threats.
- F8.7 Resign, offer a draw (the bot accepts only if its own evaluation is ≤ +0.15 from its side).
- F8.8 Game saved automatically; at the end "Analyse game" (F6), "Rematch".

### F9 — Position editor and game library

- F9.1 **Position editor**: drag or tap pieces from a palette onto squares, remove pieces, clear board, initial position, flip board; set side to move, castling rights, en passant square; paste / copy FEN.
- F9.2 Validation before use: exactly one king per side, no pawn on rank 1 or 8, the side not to move is not in check, castling rights consistent with king and rook squares, en passant square consistent. Errors are shown inline.
- F9.3 From the editor: analyse (F6), play vs bot (F8), play locally (F7), save as favourite.
- F9.4 **Game library**: all games from F7, F8, imports and sync. List with players, result, date, source, opening name. Filter by source, result, opening; search by player.
- F9.5 Open, rename players, delete, export (single PGN or all as one PGN file), share.

### F10 — Settings and customisation

Global settings screen + quick settings sheet on every board screen. Changes preview live on a sample board.

- F10.1 **Board**: board theme (≈ 10 colour presets + custom two-colour picker + 2–3 textures: wood, marble), piece set (license-compatible sets, see §9), coordinates (off / inside / outside), highlight colours (last move, check, selected square, legal-move dots), show legal moves on/off, arrows colour.
- F10.2 **Gameplay**: orientation mode default (F7.2), move input (drag, tap-tap, both), auto-queen on promotion, move confirmation, animation speed (off / fast / normal / slow), premoves vs bot (off by default).
- F10.3 **Sound and haptics**: move, capture, check, castle, game end, clock sounds; volume; vibration.
- F10.4 **Engine**: threads (default: number of cores − 1), hash size (default 128 MB, capped by device memory), default bot time per move, default MultiPV, review time per move.
- F10.5 **App**: language (system / Français / English), theme (system / light / dark), keep screen on during games.
- F10.6 **About**: version, licenses, third-party credits (Stockfish, bbpPairings, chesslib, Lichess data, piece sets), link to source code (GPL obligation).

### F11 — Backup and restore

- F11.1 "Export my data" creates one `.zip`: tournaments (JSON), games (PGN), custom time controls, settings, repertoire, manual progress.
- F11.2 "Import" restores from that file (merge or replace, with confirmation).
- F11.3 No cloud. Files go through the Android share sheet / file picker.

---

## 6. Non-functional requirements

| Area | Requirement |
|---|---|
| **Offline** | All features work in airplane mode, except F3 which needs Bluetooth / Wi-Fi radios (not internet). |
| **Privacy** | No accounts, no analytics, no crash-reporting SDK, no ads, no internet calls. |
| **Devices** | Android 8.0 (API 26) and newer. ABIs: arm64-v8a (devices), x86_64 (emulator / CI). armv7 may be added later. |
| **Performance** | Cold start < 1.5 s on a mid-range phone. Board animations at 60 fps. First engine info line < 300 ms. Swiss pairing of 200 players < 2 s. Opening explorer move list < 100 ms. |
| **Size** | Download per device ≤ 150 MB (Stockfish with embedded NNUE ≈ 70–110 MB, openings database ≤ 50 MB in the app assets). |
| **Reliability** | No data loss on process death: every tournament change is persisted before the UI confirms it. |
| **Responsive** | Phone portrait first; landscape and tablets use two-pane layouts (board + side panel). Clock full screen in both orientations. |
| **Accessibility** | TalkBack labels (every square: "e4, white pawn"), touch targets ≥ 48 dp, WCAG AA contrast, system font scaling, no information carried by colour only. |
| **Localisation** | FR and EN for every string; per-app language (Android 13+ system setting and in-app). Opening names stay in their original English form. |
| **Code quality** | Layered architecture, pure-Kotlin domain, tests at every level (see §7). |

## 7. Quality and delivery

### 7.1 Test strategy (details in ARCHITECTURE.md §10)

| Level | Scope | Runs |
|---|---|---|
| **Unit** | Rules, PGN/FEN, clock state machine, pairing systems (Berger tables, knockout bracket, TRF read/write), tiebreaks, tournament reducer, ViewModels | JVM, every push |
| **Integration** | Room database, real Stockfish binary over UCI, real bbpPairings binary on reference TRF files, sync protocol over a fake transport, Hilt graph | JVM + emulator, every push / PR |
| **Smoke** | End-to-end UI flows on an emulator: create tournament → 4 players → pair → results → standings; bot game; clock | Emulator, every PR |
| **End to end** | Whole user journeys on an emulator: game → library → analysis, tournament from creation to final standings, manual, settings, backup and restore | Emulator, every PR |
| **Container** | Every build and test runs inside one Docker image (JDK, Android SDK, NDK, emulator) so local runs and CI are identical | Local + CI |

### 7.2 CI/CD (GitHub Actions)

- Public repository `NyAvotiana23/chess-assets`.
- `ci.yml` (on push and pull request): lint (ktlint, detekt, Android Lint) → unit + JVM integration tests → native builds (Stockfish, bbpPairings, cached) → emulator smoke tests (pull requests and `main`).
- `release.yml` (on tag `v*`): build signed AAB + per-ABI APKs, create a GitHub Release with the artifacts, the Stockfish and bbpPairings source references and the license texts.
- The CI Docker image is published to GitHub Container Registry.
- Signing secrets (never committed): `SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`. The release key is used as the **upload key** with Google Play App Signing.
- Branch protection on `main` (required CI checks) is turned on once the CI exists.
- Workflow files and the Dockerfile are added together with the Gradle project (milestone M1), so the CI is never red on an empty repository.

## 8. Out of scope (for now)

- Online play, accounts, cloud sync, ratings.
- Multiple bot levels or engine personalities.
- AI / language-model explanations.
- iOS, web, desktop.
- Burstein / Lim / other Swiss systems (bbpPairings' Burstein is not FIDE-endorsed).
- Team tournaments.
- FIDE rating reports and official federation uploads (the TRF export makes this possible later).
- Web viewer for spectators without the app (possible later: local HTTP server option).
- Puzzle database beyond the manual exercises.
- Blindfold / screen-reader-first play mode.

## 9. Licensing and third-party content

| Component | License | Notes |
|---|---|---|
| Chess Assets | GPL-3.0-or-later | Whole app is open source. |
| Stockfish 19 | GPL-3.0 | Built from the `sf_19` tag; source reference shipped with each release. |
| bbpPairings | Apache-2.0 | FIDE Dutch system, 2025 rules. |
| chesslib (bhlangonijr) | Apache-2.0 | Move generation, SAN, FEN, PGN. |
| lichess-org/chess-openings | CC0 | Opening names, ECO. |
| Lichess open database (Elite subset) | CC0 | Opening tree. |
| Piece sets | cburnett, merida (GPLv2+), chessnut (Apache-2.0), fantasy, spatial, celtic (MIT), rhosgfx (CC0), kiwen-suwi, firi (CC BY 4.0, attribution), mpchess (GPLv3+), pixel (AGPLv3+ — evaluate) | Non-commercial sets (staunty, california, maestro…) and non-free sets (alpha, leipzig) are **excluded**. |
| Board textures | Made by us or CC0 | Lichess board images (AGPL) are not used. |
| Fonts | SIL OFL | See DESIGN.md. |

## 10. Milestones

| # | Content | Exit criteria |
|---|---|---|
| M0 | Specs (PRD, DESIGN, ARCHITECTURE, README), public repo, signing secrets | Done when this document is merged |
| M1 | Gradle project, CI + Docker image, design system, chessboard component, local 2-player (F7), clock (F1), position editor (F9.1–9.3) | Smoke tests green |
| M2 | Stockfish integration: bot (F8), analysis (F6), game library (F9.4–9.5) | Engine integration tests green |
| M3 | Tournament manager: round robin, double round robin, knockout, Swiss via bbpPairings, tiebreaks, exports (F2) | Tournament smoke flow green; pairing golden tests green |
| M4 | Opening database builder + explorer (F5) | DB ≤ 50 MB, explorer < 100 ms |
| M5 | Rules manual + exercises (F4), FR and EN content | All chapters written and reviewed |
| M6 | Sync by QR (F3) | Two-device manual test + protocol tests green |
| M7 | Backup (F11), accessibility pass, performance pass, first public release | Release workflow produces a signed AAB |

## 11. Risks

| Risk | Mitigation |
|---|---|
| bbpPairings has no documented Android NDK build | Build it as a standalone executable with the NDK toolchain in the Docker image early in M3; fallback: port the Dutch rules to Kotlin with bbpPairings as the test oracle. |
| APK size (Stockfish net + openings DB) | Per-ABI splits via AAB; openings DB in the app assets; prune the tree threshold if needed. |
| Opening tree quality from 2200+ online games differs from "master theory" | Tune the rating / time-control filter and threshold in the builder; show game counts so users judge popularity. |
| Nearby Connections reliability across brands | Automatic reconnection and resync from the last received update; manual "send snapshot again". |
| Tiebreak edge cases (unplayed rounds) | Implement C.07 literally; golden tests from the C.07 worked examples. |
| GPL compliance | Whole app GPL-3.0; source link in About; release notes reference exact Stockfish / bbpPairings sources. |
