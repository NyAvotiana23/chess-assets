# Chess Assets — Design

Visual and interaction design for the Android app. Product scope: [PRD.md](PRD.md). Implementation: [ARCHITECTURE.md](ARCHITECTURE.md).

---

## 1. Direction

**"Tournament hall."** The app should feel like the calm, focused room of a serious chess event: dark wood tables, brass clock buttons, paper score sheets. It is a tool, not a game lobby.

- **Calm surfaces, one warm accent.** Graphite backgrounds, warm off-white text, a single brass accent for the primary action and the active clock side. No decorative gradients, no glow, no glassmorphism.
- **Real photos at the doors, never at the table.** Photos show the features on the home hub, set-up screens and empty states. Screens with a board, a clock or a table have none.
- **The board is the hero.** Everything else gets out of its way: thin panels, quiet chrome, generous size for the board.
- **Numbers are first-class.** Clocks, scores, ratings and evaluations use tabular figures and are aligned so columns read like a score sheet.
- **Big, honest touch targets.** Arbiters tap results standing up, players hit the clock in time trouble. Targets are generous and spaced.
- **Flexible by default.** Every board-related visual (colours, pieces, coordinates, highlights, orientation) is a user setting with a live preview.

Default theme: dark. Light and system modes are available.

## 2. Design tokens

All tokens live in one Kotlin theme file in the `ui.designsystem` package of `:app` (see ARCHITECTURE.md §3). Material 3 colour roles are mapped from these tokens; components never use raw hex values.

### 2.1 Colour — dark (default)

| Token | Hex | Use |
|---|---|---|
| `bg` | `#131416` | App background |
| `surface` | `#1C1E21` | Cards, sheets, panels |
| `surface-raised` | `#26292D` | Selected rows, menus, dialogs |
| `outline` | `#363A3F` | Dividers, field borders |
| `text` | `#ECE9E2` | Primary text (warm off-white) |
| `text-muted` | `#A3A099` | Secondary text, labels |
| `accent` | `#C9A45C` | Brass: primary buttons, active clock, focus, selected tab |
| `on-accent` | `#1A1608` | Text on accent |
| `success` | `#6FAF6B` | White wins / positive eval tint, confirmations |
| `danger` | `#E0604F` | Flag fall, blunder, destructive actions |
| `warning` | `#E3A93B` | Low time, mistakes, rule-break warnings |
| `info` | `#7FA7C9` | Inaccuracy, neutral notices |

### 2.2 Colour — light

| Token | Hex |
|---|---|
| `bg` | `#F5F3EE` |
| `surface` | `#FFFFFF` |
| `surface-raised` | `#ECE8DF` |
| `outline` | `#D6D1C6` |
| `text` | `#1B1C1E` |
| `text-muted` | `#5F5C55` |
| `accent` | `#8A6A2B` |
| `on-accent` | `#FFFFFF` |
| `success` | `#3E7D3A` |
| `danger` | `#B83A2B` |
| `warning` | `#9A6A10` |
| `info` | `#3F6E95` |

All text / background pairs meet WCAG AA (4.5:1 for body text, 3:1 for large text and icons). The contrast check is part of the design-system unit tests.

### 2.3 Typography

- **UI font: Inter** (SIL OFL), bundled. Tabular figures (`tnum`) enabled for every number.
- **Clock digits: Inter Display, tabular, weight 600**, scaled to fill the clock half.
- No second display font. Hierarchy comes from size and weight.

| Style | Size / line | Weight | Use |
|---|---|---|---|
| `display` | 40 / 48 | 600 | Clock-free big numbers (scores on result screen) |
| `title-l` | 24 / 32 | 600 | Screen titles |
| `title-m` | 18 / 24 | 600 | Section headers, card titles |
| `body` | 16 / 24 | 400 | Body text, manual |
| `body-s` | 14 / 20 | 400 | Secondary text, table cells |
| `label` | 13 / 16 | 500 | Buttons, chips, column headers (sentence case, no all-caps) |
| `mono-move` | 15 / 22 | 500 | Move lists (Inter tabular, not a monospace font) |

Text sizes follow system font scaling. Layouts are tested at 200 % scale.

### 2.4 Spacing, shape, elevation

- Spacing scale (dp): 4, 8, 12, 16, 24, 32, 48. Screen side padding 16 (phone), 24 (tablet).
- Corner radius: 8 (fields, chips), 12 (cards, sheets), 0 (board squares, clock halves).
- Elevation: no drop shadows in dark mode; separation by surface colour steps. Light mode: 1 dp shadow on sheets only.
- Minimum touch target 48 × 48 dp; result-entry buttons and clock halves are much larger (see screens).

### 2.5 Iconography

Material Symbols Rounded, weight 400, 24 dp. Feature icons on the home hub are simple outlined chess pieces / objects drawn in the same stroke weight. No emoji, no illustration mascots.

### 2.6 Photography

- Real chess scenes with warm wood and dark backgrounds. No abstract stock, no AI images.
- WebP in `drawable-nodpi`, at most 1200 px wide and about 75 KB. `tools/assets/prepare_photos.py` crops and grades them.
- Photos are decorative: no content description, same look in both themes. Text on a photo always sits on the scrim of `PhotoTile`.
- Sources and credits are in `THIRD_PARTY_NOTICES.md`.

## 3. Board system

The chessboard is one reusable component used by F4–F9 (see ARCHITECTURE.md §6.3).

### 3.1 Board themes

Presets (light square / dark square):

| Name | Light | Dark |
|---|---|---|
| Brown (default) | `#F0D9B5` | `#B58863` |
| Green | `#EEEED2` | `#769656` |
| Blue | `#DEE3E6` | `#8CA2AD` |
| Slate | `#D9D9D9` | `#7D8796` |
| Olive | `#E8E6C8` | `#8F9A5B` |
| Coral | `#F3E3D3` | `#C77C6B` |
| Ice | `#E8F0F5` | `#9DB7C9` |
| Sand | `#F2E6CF` | `#C9A877` |
| Night | `#5A6270` | `#353B45` |
| Tournament (vinyl) | `#F4F1E4` | `#5E8C61` |

Plus:

- **Custom**: two colour pickers (HSV wheel + hex field), saved as a user theme. Contrast warning if the two squares are too similar for piece readability.
- **Textures**: Wood and Marble (made by us or CC0, 512 px tiles, light/dark variants), more can be added as assets.

### 3.2 Piece sets

Default **cburnett**. Available: cburnett, merida, chessnut, fantasy, spatial, celtic, rhosgfx, kiwen-suwi, firi, mpchess (license-checked, see PRD §9). Picker shows each set on the current board theme. Attribution for CC BY sets is shown in Settings → About.

### 3.3 Overlays and highlights

| Element | Default (dark mode) | Configurable |
|---|---|---|
| Last move (from / to) | Accent `#C9A45C` at 40 % over the square | Colour, opacity |
| Selected square | Accent at 60 % | Colour |
| Legal move | Dot, 28 % of square, `#000` at 25 %; capture = ring | On/off, colour |
| Check | Radial red `#E0604F` under the king | Colour |
| Engine best move | Arrow `#6FAF6B` at 80 %, 2nd/3rd lines thinner and lighter | Colour, on/off |
| User arrows / circles | Long-press-drag to draw arrows, tap to circle (analysis only); 4 colours | — |
| Premove | `#7FA7C9` at 50 % | Colour |

Coordinates: off / inside (small, in the corner of edge squares, colour = opposite square) / outside (around the board).

### 3.4 Interaction

- **Input**: drag-and-drop and tap-tap (select, then tap target); both enabled by default.
- Drag: the piece lifts (scale 1.1, follows the finger offset above it so the finger does not hide it); target square highlighted.
- Illegal drop: the piece slides back (150 ms), light haptic tick.
- **Promotion**: a vertical picker over the promotion file (queen first). Auto-queen setting skips it.
- Animation: piece moves 180 ms ease-out (setting: off / fast 100 ms / normal 180 ms / slow 300 ms). Captures fade the captured piece. Castling animates both pieces.
- **Orientation modes** (PRD F7.2): fixed, auto-flip (board rotates 300 ms after the move animation), table mode (top player's pieces, clock and buttons rotated 180°).
- Board size: as large as the layout allows, a multiple of 8 px for crisp squares.

### 3.5 Evaluation bar

Vertical bar on the left of the board (horizontal above it in compact landscape). White fills from the bottom (from White's view; follows orientation). Scale: win% curve (PRD F6.4), not linear centipawns. Label at the end of the bar: `+0.8`, `−2.3`, `M3`. Animates 250 ms.

## 4. Components

| Component | Notes |
|---|---|
| **Primary button** | Accent fill, `on-accent` label, 48 dp high, radius 8. One primary per screen. |
| **Secondary button** | Outline `outline`, text `text`. |
| **Text button** | Accent text, for low-emphasis actions. |
| **Destructive button** | `danger` text (outline style); confirmation dialog for irreversible actions. |
| **Segmented control** | For short exclusive choices (colour: White / Random / Black; orientation modes). |
| **Stepper field** | Minus / value / plus, long-press to repeat; for times, increments, rounds, points. |
| **Result picker** | Three large buttons `1-0`, `½-½`, `0-1` (≥ 64 dp high) + "More" for forfeits (`+/-`, `-/+`, `-/-`). |
| **Player row** | Rank, title chip, name, rating, points, tiebreaks — tabular, sticky header, horizontally scrollable tiebreak columns on phones. |
| **Pairing card** | Board number, White (light dot) vs Black (dark dot), scores; result chip on the right; warning icon if a manual edit broke a rule. |
| **Move list** | Phone: horizontal scrolling strip under the board. Tablet / landscape: two-column table (White / Black) with variations indented. Current move highlighted with accent. |
| **Info sheet** | Bottom sheet for (i) explanations (systems, tiebreaks), max 60 % height, scrollable. |
| **QR card** | Large QR (min 240 dp) on white background (required for scanning even in dark mode), session name, connected guests list. |
| **Snackbar** | For undoable actions ("Result corrected — Undo"). |
| **Empty states** | One sentence + one action ("No players yet — Add player"). No illustrations. |

## 5. Screens

Layouts below are for compact (phone portrait). Medium / expanded layouts are in §6.

### 5.1 Home hub

```
┌──────────────────────────────┐
│ Chess Assets            ⚙    │
│ ┌──────────────────────────┐ │
│ │ (photo)                  │ │  Four photo tiles: name + one-line hint
│ │ Clock                    │ │  on a dark scrim (AA on any photo)
│ └──────────────────────────┘ │
│ ┌────────────┐ ┌───────────┐ │
│ │ Tournament │ │ (photo)   │ │
│ └────────────┘ │           │ │
│ ┌────────────┐ │           │ │
│ │ Play       │ │ Bot       │ │
│ └────────────┘ └───────────┘ │
│ Continue: Club Open R4  ›    │  Last active tournament / game
│ ┌──────────────────────────┐ │
│ │ ◦ Analysis               │ │  The other tools as one list:
│ │ ◦ Openings …             │ │  icon + name + hint
│ └──────────────────────────┘ │
└──────────────────────────────┘
```

Expanded: the clock photo is on the left, the three others on the right. Tiles grow with the font size.

### 5.2 Clock

- Two halves filling the screen, top half rotated 180°. Running side: accent fill, dark digits. Waiting side: `surface`, muted digits. Low time: `warning`. Flag: `danger` + flag icon.
- Centre strip (48 dp): pause/resume, reset, settings, sound toggle, move counters on both sides of the strip.
- Landscape: halves side by side, no rotation.
- Time control picker: preset chips by category, "Custom" opens the builder (period list with steppers; mode segmented control: Fischer / Bronstein / Delay / Hourglass / None).
- Arbiter edit (paused): tap a time to edit with steppers.

### 5.3 Tournament

1. **List**: active / finished tabs, cards with name, system, round "4 / 7", players count. FAB "New tournament".
2. **Wizard**: one step per screen, progress indicator "Step 2 of 8", Back / Next; each choice has (i) opening the info sheet.
3. **Tournament home**: tabs **Players · Rounds · Standings · More** (More = cross table, audit log, export, sync, settings).
4. **Players**: list + FAB "Add player"; add form as a full-height sheet (last name, first name, gender segmented, Elo stepper/field, optional fields collapsed under "More details"). "Save and add another" is the primary button.
5. **Rounds**: round selector chips (R1 … R7), pairing cards, primary action at the bottom: "Pair round 5" (disabled with a reason until results are complete). Tap a card → result picker sheet + "Start clock" + "Edit pairing".
6. **Standings**: "after round" selector, category filter chips, player rows; tap → player card.
7. **Knockout**: bracket view replaces Rounds: horizontal scroll by round, pinch to zoom; match cards show game scores; tap → match detail with games and tiebreak steps.
8. **Sync**: "Share" shows the QR card and connected guests with role chips; "Join" opens the camera scanner.

### 5.4 Play (local) and Bot

- Board centred, player bars above and below: name, captured material (+2), clock if enabled.
- Bottom action bar: takeback, draw offer, resign, flip, settings. Bot screen: no evaluation, no hints (PRD F8.6); "Thinking…" indicator on the bot's bar.
- Table mode: the top bar and its actions are rotated 180°.
- Game end: a sheet with result and reason ("Checkmate", "Flag fall"…), buttons Analyse / Rematch / Share.

### 5.5 Analysis

- Board with evaluation bar, engine lines panel below (each line: eval chip + moves; tap a move to preview), move list strip, toolbar (engine on/off, MultiPV, flip, review, import, export).
- Review mode: evaluation graph (full width, 96 dp high, area above/below 50 % tinted White/Black), move symbols coloured (`??` danger, `?` warning, `?!` info), per-player counts.

### 5.6 Openings

- Search bar + ECO family chips (A–E) on the entry screen; list of opening families → variations.
- Explorer: opening name + ECO above the board; below, a table of continuation moves: move (SAN), games, W/D/B stacked bar (`#ECE9E2` / `#8A8A8A` / `#2B2B2B` with labels), eval chip. Tap a row to play it. "Analyse this position" as the primary button.

### 5.7 Manual

- Chapter list (Rules · Tactics · Checkmates · Tournament systems) with progress ticks.
- Lesson: text sections interleaved with interactive diagrams (step buttons, arrows); exercises at the end with the board in "find the move" mode: feedback banner (success / try again), "Show solution".

### 5.8 Position editor

- Board + piece palette (two rows: white / black pieces, plus eraser) + options sheet (side to move segmented, castling checkboxes, en passant field, FEN field with copy/paste). Validation errors inline under the board. Actions: Analyse / Play vs bot / Play locally.

### 5.9 Settings

- Sections: Board, Gameplay, Sound, Engine, App, Data (backup), About.
- Board section has a live sample board at the top that updates as options change (like chess.com's theme screen).

## 6. Responsive layouts

Window size classes (Material 3 adaptive):

| Class | Layout |
|---|---|
| **Compact** (phone portrait, < 600 dp wide) | Single pane: board on top, panels below. |
| **Medium** (600–840 dp, phone landscape, small tablet) | Two panes: board left (height-limited square), side panel right (moves, engine lines, controls). |
| **Expanded** (> 840 dp, tablets) | Two panes with a navigation rail; tournament screens show list + detail side by side (e.g. rounds list + standings). |

Rules:

- The board is always a square sized to the smaller available dimension.
- No horizontal scrolling of whole screens; only tables (tiebreak columns) and the bracket scroll horizontally.
- Clock is full screen in every class.
- Rotation keeps state (no lost games or form inputs).

## 7. Motion

- Durations: 100 ms (feedback), 180 ms (piece moves, toggles), 250 ms (sheets, eval bar), 300 ms (board flip).
- Easing: standard Material emphasised decelerate for entering, accelerate for leaving.
- No decorative or looping animations. No pulsing.
- Respect the system "Remove animations" setting: moves and flips become instant.

## 8. Sound and haptics

- Sounds: move, capture, check, castle, promote, game start/end, clock press, low time, flag fall. Short, wooden, recorded or synthesised by us (CC0).
- Haptics: light tick on move and clock press; stronger on flag fall and illegal move.
- All individually switchable (PRD F10.3).

## 9. Accessibility

- TalkBack: each square announces coordinate + piece ("e4, white pawn"); moves are announced in words ("Knight from g1 to f3, check"); clock halves announce remaining time on focus.
- Focus order follows reading order; board squares navigable with a11y focus.
- Results, eval symbols and pairings never rely on colour alone (always a symbol or text).
- Minimum 48 dp targets; result picker and clock halves larger.
- Font scaling up to 200 % without clipped text (tables reflow or scroll).
- Contrast AA (tested).

## 10. Content and tone

- FR and EN, short sentences, neutral and precise ("Pair round 5", "Apparier la ronde 5").
- Chess terms follow FIDE usage in each language (FR: "ronde", "appariement", "départage", "pendule", "cadence").
- Opening names stay in their original form (English, from Lichess data).
- No exclamation marks in UI copy, no jokes, no emoji.
- Errors say what happened and what to do ("Round 4 has 2 boards without a result. Enter them to pair round 5.").

## 11. App identity

- Name: **Chess Assets** (temporary, will be renamed).
- Icon: brass clock button over a dark square, simple geometric shape; adaptive icon with monochrome layer for themed icons.
- Splash: icon on `bg`, no text.
