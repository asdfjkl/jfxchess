# AGENTS.md

## Project overview

JFXChess is a GPL-2.0-or-later cross-platform chess GUI. It is a Java 21
Swing application built with Maven. The runnable application entry point is
`org.asdfjkl.jfxchess.gui.App`; Maven packages an executable fat JAR at
`target/jfxchess-jar-with-dependencies.jar`.

The application supports tabbed game sessions, UCI engine integration
(bundled Stockfish 18 and Stockfish 5 bots), opening book exploration
(Polyglot binary format), and transactional PGN database editing.

## Repository layout

| Path | Purpose |
| --- | --- |
| `src/main/java/org/asdfjkl/jfxchess/lib` | Chess domain logic: 10x12 mailbox board, legal move generation, game tree (`Game`, `GameNode`), FEN/PGN parsing/printing, Polyglot opening books, and test suite. Keep this package independent of Swing. |
| `src/main/java/org/asdfjkl/jfxchess/gui` | Swing presentation and application layer. Manages workspaces, tabbed game sessions, controllers, dialogs, engine processes, and user preferences. |
| `src/main/resources` | Runtime classpath assets: SVG/PNG icons, piece vector sets (Merida, Old, USCF), and bot portraits. Preserve paths and attributions. |
| `build` | Platform packaging scripts and manifests: Linux `.deb`, AppImage, universal `.tar.gz` installer, macOS `.dmg`, and Windows `jpackage` / Inno Setup (`winSetup.iss`). |
| `docs` | Static GitHub Pages documentation and project website. |
| `target` | Maven build output; generated and ignored. Never edit or commit it. |

## Core architecture

### Workspace and session model

The GUI is structured around a clean, tabbed session and workspace architecture:

- **`ApplicationModel`**: Top-level model holding the shared `Workspace`, user
  preferences, default board styles, and theme settings.
- **`Workspace`**: Manages the collection of active `GameSession` instances,
  the active session pointer, and a canonical cache of open `PgnDocument`
  instances.
- **`GameSession`**: Owns per-game/per-tab mutable state:
  - The `Game` variation tree.
  - Per-session UI states: board orientation (`flipBoard`), mode (`MODE_ENTER_MOVES`,
    `MODE_ANALYSIS`, `MODE_PLAY_WHITE`, etc.), engine evaluation metrics, and
    thinking time.
  - Session lifecycle flags: `dirty` (user has unpersisted changes), `stale`
    (underlying file was modified externally or by another tab), and
    `pgnSourceReference` (identifying file path, `PgnGameId`, and document revision).
  - Dedicated `EngineSession` worker.
- **`Model_JFXChess`**: Compatibility and coordinator facade that delegates
  active session operations to `workspace.getActiveSession()` while exposing
  global settings (themes, custom font sizes, global engine catalogue, screen geometry).
- **`View_GameTab`**: Self-contained Swing panel for each tab, hosting the
  chessboard (`View_Chessboard`), move list (`View_Moves`), opening book (`View_Book`),
  evaluation bar (`View_Eval`), and engine output (`View_EngineOutput`).
- **`Controller_Board`**: Bound to a specific tab's `GameSession` (`new Controller_Board(model, session)`),
  ensuring user board interactions (clicks, drags, moves) modify only that tab's game tree.
- **Tabbed event routing**: In the single-window tabbed interface, only the active
  tab is visible and interactable. Tab switching synchronizes `workspace.setActiveSession()`
  and `model.setGameSession()`, guaranteeing menus, toolbars, shortcuts, and views
  always operate on the currently active tab.

### Concurrency and engine integration

- **Engine lifecycle (`EngineSession` & `EngineThread`)**: Each `GameSession`
  lazily creates its own `EngineSession`, which spawns a dedicated daemon
  `EngineThread`. Commands are dispatched asynchronously via a `BlockingQueue<String>`,
  communicating over standard UCI protocol streams. Closing a session cleanly stops
  its engine thread.
- **Thread safety**:
  - Chess domain structures (`Board`, `Game`, `GameNode`) are mutable and NOT
    thread-safe. They must only be accessed or modified on the Swing Event
    Dispatch Thread (EDT).
  - Background operations (PGN file scanning, game replacements, engine output parsing)
    must run off the EDT (via `SwingWorker`, `CompletableFuture`, or `EngineThread`)
    and publish results back to the EDT via `SwingUtilities.invokeLater` or
    property change listeners.

### PGN document management and file synchronization

- **`PgnDocument`**: Provides transactional, indexed access to PGN files.
  Games are keyed by unique `PgnGameId` with computed SHA fingerprints and
  monotonically increasing document revisions.
- **Atomic file writes**: File modifications (`replaceGame`, `appendGame`,
  `deleteGame`) write to temporary files with atomic move fallbacks and notify
  registered `PgnDocumentListener`s.
- **Synchronization semantics**:
  - When a document changes, `Workspace` notifies affected sessions.
  - If a session is **clean**, it automatically reloads the updated game from the document.
  - If a session is **dirty** (user modified), it is marked **stale** rather than
    overwritten, allowing the user to resolve conflicts without losing work.

## Build and run

- **Prerequisites**: JDK 21. Configured with `maven.compiler.release=21`.
- **Compile and package**:
  ```powershell
  mvn clean package
  ```
  Produces `target/jfxchess.jar` and `target/jfxchess-jar-with-dependencies.jar`.
- **Launch GUI**:
  ```powershell
  java -jar target/jfxchess-jar-with-dependencies.jar
  ```
- **Windows development note**: If Maven is not installed in the system PATH,
  the IntelliJ IDEA bundled Maven binary can be used:
  `"C:\Program Files\JetBrains\IntelliJ IDEA Community Edition ...\plugins\maven\lib\maven3\bin\mvn.cmd"`.

## Development conventions

- **Code style**: Four-space indentation, braces on the same line (K&R style),
  explicit types where existing code uses them. Do not reformat unrelated files.
- **GPL license headers**: Preserve the GNU GPL header at the top of all Java
  source files. Use copyright year `2020-2026 Dominik Klein` on new or modified files.
- **Component separation**:
  - Keep chess domain logic (`Board`, `Move`, `Game`, `PgnReader`, `PgnPrinter`, `Polyglot`)
    strictly in `org.asdfjkl.jfxchess.lib` with zero Swing/AWT UI imports.
  - Keep UI components, dialogs, controllers, preferences, and engine process execution
    in `org.asdfjkl.jfxchess.gui`.
- **State updates**: Route user actions through session-scoped controllers (`Controller_Board`)
  and coordinator controllers (`Controller_Engine`, `Controller_Pgn`, `Controller_UI`).
  Notify views via `PropertyChangeListener` events.
- **Preferences persistence**: `Model_JFXChess` delegates config persistence to
  `AppConfigStore`, which writes `config.json` (schema v1) and `sessions.pgn`
  atomically into the OS config directory (Windows `%APPDATA%\JFXChess`, macOS
  `~/Library/Application Support/JFXChess`, Linux `${XDG_CONFIG_HOME:-~/.config}/jfxchess`).
  Override with `-Djfxchess.config.dir=<path>` for tests or portable runs.
- **Asset path resolution**: Internal engine (`engine/stockfish.exe`, `engine/stockfish5.exe`),
  opening book (`book/extbook.bin`), and splash assets resolve relative to the packaged
  JAR directory (`Model_JFXChess.getJarPath()`). Keep packaging script layouts aligned.

## Packaging

- Run packaging scripts from within the `build/` directory (each target has a
  matching `clean_*.sh` / `clean_win.bat` script and a `*_files.txt` manifest
  listing manually placed engine/book binaries):
  - Linux DEB: `build/build_deb.sh` (cached Temurin 21 `jlink` + `jpackage` +
    dependency audit; output in `build/build_linux/output/`; clean via
    `build/clean_deb.sh [--purge-jdk]`; manifest: `build/linux_files.txt`)
  - Linux AppImage: `build/build_app_image.sh` (Ubuntu 22.04 + Temurin 21
    Docker container; output in `build/app-image/`; clean via
    `build/clean_app_image.sh`; manifest: `build/app_image_files.txt`)
  - Universal Linux installer: `build/build_linux_installer.sh` (creates
    `build/build_linux_installer/jfxchess-setup-linux.tar.gz`; clean via
    `build/clean_linux_installer.sh`; manifest: `build/linux_installer_files.txt`)
  - macOS DMG: `build/build_macos.sh` (macOS JDK 21 `jlink` + `jpackage`,
    extracts/signs FlatLaf dylib, ad-hoc or `MAC_SIGN_IDENTITY` signing; output
    in `build/build_macos/output/`; clean via `build/clean_macos.sh`; manifest:
    `build/macos_install_files.txt`)
  - Windows app-image & installer: `build/build_win.bat` (`jpackage` app-image
    in `build/build_win/output/`, installer via Inno Setup `build/winSetup.iss`;
    clean via `build/clean_win.bat`; manifest: `build/win_files.txt`)
- `src/main/java/org/asdfjkl/jfxchess/lib/AppVersion.java` is the single source of truth
  for the application version. After changing `MAJOR`, `MINOR`, or `PATCH`, run
  `java build/SyncVersion.java` to update `pom.xml`, `README.md`, `build/winSetup.iss`,
  `build/build_deb.sh`, `build/build_macos.sh`, and `build/build_win.bat`
  (`--check` verifies zero drift).
- Do not check in generated build outputs or manually placed engine/book binaries
  (`build/app-image`, `build/build_linux/runtime`, `build/build_linux/output/*.deb`,
  `build/build_linux/build/jar/*.jar`, `build/build_linux_installer/jfxchess-setup-linux.tar.gz`,
  `build/build_linux_installer/jfxchess/*.jar`, `build/build_win/output`,
  `build/build_win/jar/*.jar`, `build/build_win/JFXChessSetup`, `build/build_macos/staging`,
  `build/build_macos/runtime`, `build/build_macos/app-image`, `build/build_macos/output/*.dmg`).

## Change validation and testing

All verification tests and test runner logic reside under `src/test/java/org/asdfjkl/jfxchess/lib/`
(`TestCases.java` and `Main.java`), and test database fixtures reside under `src/test/resources/`.
They are excluded from the production distribution JAR.

Compile test classes via:
```powershell
mvn test-compile
```

### Fast regression test suite

Always run the focused, sub-second test suites after modifying session,
workspace, PGN, SCID5, or controller logic:

```powershell
# Verify database lifecycle, detachment, and modified timestamp tracking (PGN & SCID5)
java -cp "target/test-classes;target/classes;target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main database-lifecycle-test

# Verify session isolation, dirty tracking, and engine shutdown
java -cp "target/test-classes;target/classes;target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main workspace-session-isolation-test

# Verify transactional PGN document reloading, stale tracking, and cross-session sync
java -cp "target/test-classes;target/classes;target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main pgn-document-session-synchronization-test

# Verify browser-like tab context switching, left-tab selection, and single tab protection
java -cp "target/test-classes;target/classes;target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main browser-tab-behavior-test

# Verify PGN player surname extraction and versus title formatting
java -cp "target/test-classes;target/classes;target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main pgn-game-info-surname-test

# Verify game tree variations, promotions, deletions, and comment clearing
java -cp "target/test-classes;target/classes;target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main game-tree-variation-test

# Verify multi-session database event synchronization and stale/clean semantics
java -cp "target/test-classes;target/classes;target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main workspace-cross-session-sync-test

# Verify database sequential navigation (next / previous game)
java -cp "target/test-classes;target/classes;target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main database-sequential-nav-test

# Verify UCI position command string formatting for custom FEN positions
java -cp "target/test-classes;target/classes;target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main uci-position-custom-fen-test

# Verify targeted SAN disambiguation (file, rank, 3-queen coordinate, 3-knight, pin exemptions, promotions, LAN)
java -cp "target/test-classes;target/classes;target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main targeted-san-test

# Verify SAN resolver robustness, fuzzing, and crash immunity
java -cp "target/test-classes;target/classes;target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main san-robustness-test

# Verify corrupted and ill-formatted PGN safe recovery without crash
java -cp "target/test-classes;target/classes;target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main corrupted-pgn-test

# Verify database position search, wildcards, and SCID5 pre-filtering
java -cp "target/test-classes;target/classes;target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main database-position-search-test

# Verify AppVersion formatting and packaging version sync
java -cp "target/test-classes;target/classes;target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main version-sync-test

# Run all session tests in one suite
java -cp "target/test-classes;target/classes;target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main --run-session-tests

# Run SCID5 tests in one suite
java -cp "target/test-classes;target/classes;target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main --scid-tests
```

### Full / legacy test suite

- Run `java -cp "target/test-classes;target/classes;target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main --all-tests`
  when validating core chess domain changes (FEN parsing, deep perft move generation,
  SAN, Zobrist hashing, and large PGN database scanning).
- For GUI and pre-release verification, execute the structured manual test protocol
  documented in `gui_test_protocol.txt` (covers tab switching, engine analysis,
  database operations, theme contrast, and preference persistence).


### Rules of Engagement

- When writing something intended for human consumption, (comment, commit message, reply to prompt) use as few words as possible. Pick every word meticulously to reduce the volume to a strict minimum. Be down to the point. Less is more.

- Avoid superlatives and praise. Stop telling me I am absolutely right. Give me the cold hard truth.

- Avoid magic numbers and strings by extracting recurring or meaningful values into descriptive constants (const) or enums. Keep self-explanatory, one-off values inline to avoid clutter. If a value comes from a spec (e.g. HTTP 200 OK), use a constant regardless.

- Reduce code indentation. Avoid Arrow Anti-Pattern. Leverage early return and continue.

- Keep function names short. Less than 30 characters.

- Use enums instead of booleans for function parameters.

- Let the reader of the code breathe. Add empty lines between logical blocks of code.

- Add a small, to the point, comment to explain *what* the block does and *why*. Use examples when possible. Propose ASCII drawings to explain complete systems.

- Treat member visibility changes as a breaking design shift. Keep all fields and functions private unless external access is strictly required by the design. Prompt the user for explicit approval before changing any access modifier from private to internal or public.

- Program to levels of abstraction. Lower-level mechanics (e.g., raw hardware I/O, sector parsing, direct socket streams) must be encapsulated in a dedicated driver/abstraction layer. Expose clean, high-level APIs to the rest of the application so calling code works with domain concepts, not raw implementation details.

- Don't touch blocks of code unrelated to the feature you implement. e.g. Don't add comments to a block of code if you did not create it or modify it. As much as possible try to minimize the number of changed lines when implementing a feature.

- Strictly adhere to the layered boundary hierarchy: each layer may only communicate with its immediate neighbor directly below it. Never "punch holes" through layers (e.g., controllers or UI components must never directly call database queries, raw hardware drivers, or low-level network clients; always route through the intermediate service/abstraction layer).

- Always use {}, even on a one-line "if" statement.

- don't use markdowns for sketching me ideas or plans or architectures. Instead use formatted plain text files

When you write a commit message, follow these 7 rules:
Rule 1: Separate the subject line from the body with a single blank line.
Rule 2: Limit the subject line to 50 characters (72 is the absolute hard limit).
Rule 3: Capitalize the first letter of the subject line.
Rule 4: Do not end the subject line with a period.
Rule 5: Use the imperative mood in the subject line (e.g., "Fix bug," "Add feature," 
        not "Fixed" or "Adds"). Test formula: It must complete the sentence: "If applied,
        this commit will [your subject line here]".
Rule 6: Wrap the body text manually at 72 characters to prevent Git formatting issues.
Rule 7: Use the body to explain what and why vs. how. Assume the code explains the how;
        the message must explain the context and reasoning. 
