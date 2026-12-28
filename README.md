# JFXChess - Chess GUI

![alt text](https://raw.githubusercontent.com/asdfjkl/jerry/master/jfxchess.png)

## About
JFXChess is a cross-platform chess graphical user interface.

* based around one of the world's best chess program Stockfish
* play against the computer
* adjust strength levels to match your skill
* enter, edit and analyse games
* fully automatic game analysis
* read and save games in standard PGN format
* read and save games in SCID5 chess database format
* copy and paste FEN positions and pgn games from clipboard
* cross-platform: modern look on Linux and Windows
* handle large (i.e. 1 GB) PGN files
* easy and intuitive GUI
* free software (GNU GPL 2), no adware/spyware

## Download

Current Version: 27.1.1

* Windows
  - Exe [Installer](https://github.com/asdfjkl/jfxchess/releases)
  - Zip [Folder](https://github.com/asdfjkl/jfxchess/releases)
* Linux
  - install Ubuntu [.deb](https://github.com/asdfjkl/jfxchess/releases)
  - or [AppImage](https://github.com/asdfjkl/jfxchess/releases)
  - or [generic Linux installer](https://github.com/asdfjkl/jfxchess/releases)
* macOS
  - download [.dmg](https://github.com/asdfjkl/jfxchess/releases) 
 
JFXChess works with [Lumbra's Gigabase](https://lumbrasgigabase.com/en/) - download `.si5`

## Blog

Once in a while I blog about the development of JFXChess at my [blog](https://buildingjerry.wordpress.com).

## Changelog

Version 27.1.0 (January 2027)
 * player reports with Elo charts, opening statistics, and PDF/DOCX export
 * full read/write and import/export across .pgn and .si5 databases
 * live view (real-time position search) for .si5 databases
 * fast Polyglot opening book creation from databases
 * macOS (.dmg) and Linux AppImage support
 * various bugfixes

Version 26.12.0 (December 2026)
 * fast position search in large databases
 * improved .si5 read/write/search speed
 * improved .pgn read/write/search speed
 * bugfixes

Version 26.10.0 (October 2026)
 * read & write support for SCID5 database files (yes, you can use Lumbras Gigabase)
 * tab-support: Open & edit multiple games at once
 * faster startup
 * adjustable font sizes
 * various bugfixes

Version 5.0.0 (April 2026)
 * faster startup
 * non-blurry fonts
 * more UI themes
 * barchart for game evaluation
 * numerous bugfixes
 * more packaging formats

Version 4.6.0 (December 2025)
 * improved engine communication

Version 4.5.0 (October 2025)
 * new dark and light theme
 * packaged Stockfish 17.1
 * new bots to play against
 * more engine info
 * drag 'n' drop support (thanks @TTorell)
 * ability to select own opening book (can be created by e.g. [bookmaker](https://github.com/asdfjkl/bookmaker))
 * various bugfixes

Version 4.3.0 (December 2024)
 * improved drag'n'drop pieces to setup a new position
 * finer-grained centipawn threshold when analysing games
 * new opening book based on lichess master games
 * packaged stockfish 17
 * multipv up to 64 lines (for custom engines; for packaged engine 4 lines)
 * reworked the dialog to enter game information to prevent accidently entering wrong date formats
 * added ability to setup up header tags for White and Black's Elo
 * ability to setup en passant square when entering a new position
 * better word wrapping when entering text comments
 * when opening a PGN, always scroll to entry 0
 * better support for PGN files in UTF-8; removed support for legacy iso-latin-1 encodings
 * moved linux snap to core22
 * fixed a bug where pasting pgn or fen via clipboard did not work
 * fixed a bug where replacing (overwriting) a game in a PGN did not work
 * fixed a bug where the last save and open directory path where not remembered
 * fixed a bug where the game result was not stored in PGN despite being set in game information dialog

Version 4.2.1 (July 2022)
 * drag and drop when setting up a position (thx @TTorel)
 * adjust strength for any engine that supports 'uciLimitStrength'
 * flat style dialogs to better match theme
 * nicer looking opening book view
 * icon to indicate whose turn it is
 * computer's books moves are not selected randomly, but depend on chosen engine strength and opening
 * moves in bookview are shown in SAN notation instead of uci notation
 * some layout fixes
 * deleting games in database view
 * several bugfixes

Version 4.2.0 (Dec 2021)
 * opening book with statistics
 * dark mode
 * several bugfixes

Version 4.1.1 (Jan 2021)
 * fixed bug when starting a new game

Version 4.1.0 (Jan 2021)
 * several bugfixes (see issue tracker)
 * database: edit & save for large PGNs
 * colorize last move
 * drawing arrows & colorizing fields
 * keyboard shortcuts
 * fullscreen mode
 * option to hide toolbar

Version 4.0.0 (Oct 2020)
 * complete rewrite
 * position search even in very large PGN files

Version 3.2.1 (Dec 2019)
 * bug fix in displaying move and position annotations
 * ability to flip board when entering a new position

Version 3.2.0 (July 2019)
 * MultiPV up to 4 lines
 * ability to handle and search (metadata) of large (> 1 GB) PGN files
 * user defined font-sizes

## Donate

You can support the development of JFXChess by donating via PayPal.

[![paypal](https://www.paypalobjects.com/en_US/DK/i/btn/btn_donateCC_LG.gif)](https://www.paypal.com/donate?hosted_button_id=9K2JDF5YBDZT6)

## Contributing & Pull Request Policy

Contributions are welcome. To keep reviews fast and maintainable, every pull request must meet these requirements:

- **DISCUSS LARGE CHANGES FIRST**: Open an issue before starting multi-file or cross-cutting work (such as internationalization or new subsystems) to align on design. Try to understand my perspective: There is no lack of tokens. Prompting AI is cheap. Creating one new feature is easy. But having ten different, potentially contradicting views and feature-whises, while maintaining a coherent application is difficult.
- **One topic per PR (atomic scope)**: Submit separate PRs for unrelated changes (for example, a bug fix, a new opening-book feature, and translations must not be bundled together).
- **Target current `master` with a clean diff**: Branch or rebase on the latest `master`. Exclude unrelated formatting edits, local IDE/OS build hacks (e.g., local engine paths in `pom.xml`), and destructive overwrites of existing resources.
- **Follow architecture and code conventions**: See [`AGENTS.md`](AGENTS.md) for package boundaries (`org.asdfjkl.jfxchess.lib` must have zero Swing/AWT imports), GPL-2.0 license headers on new files, code style, and error handling (preserve exception messages in error dialogs).
- **Build and test verification**: `mvn clean package` and `mvn test-compile` must pass, existing tests must pass without weakening assertions, and bug fixes or new domain logic must include focused regression tests.
- **Accurate, concise PR description**: Provide one structured summary matching the **final** diff (update it after rebases/merges):
  - What changed and why.
  - Any config, file-format, or breaking behavior changes.
  - Exact build/test commands executed and manual GUI checks performed.
- **AI-assisted contributions**: Disclose if you used AI. State the model and version that you used (e.g. Opus 5.5). If you use AI tools, you remain responsible for reviewing every changed line, removing prompt/task artifacts, and verifying all project rules and tests.
 
## Keyboard Shortcuts

On macOS, use `Cmd` instead of `Ctrl` (and `Cmd + K` to stop the engine, since `Cmd + M` is reserved by macOS for minimizing windows).

- `Ctrl + O` (`Cmd + O`) : Open Database (`.pgn`, `.si5`)
- `Ctrl + S` (`Cmd + S`) : Save Game
- `Ctrl + C` (`Cmd + C`) : Copy Game (PGN) to clipboard
- `Ctrl + V` (`Cmd + V`) : Paste Game (PGN) or position (FEN) from clipboard
- `Ctrl + E` (`Cmd + E`) : Setup Position
- `Ctrl + F` (`Cmd + F`) : Flip Board
- `Ctrl + A` (`Cmd + A`) : Start Engine
- `Ctrl + M` (`Cmd + K`) : Stop Engine
- `Left Arrow` / `Right Arrow` : Move back / Move forward
- `Home` / `End` : Jump to start / end of game

## Build

Requires JDK 21 and Maven:
```bash
mvn clean package
```

### Version Bumps

`src/main/java/org/asdfjkl/jfxchess/lib/AppVersion.java` is the single source of truth for the version number. After editing `MAJOR`, `MINOR`, or `PATCH`, synchronize `pom.xml`, `README.md`, and all packaging scripts/manifests:
```bash
# Update all derived files from AppVersion.java
java build/SyncVersion.java

# Verify zero version drift (exits non-zero on mismatch)
java build/SyncVersion.java --check
```

## Running Tests

All unit, integration, SCID5/PGN database, and domain logic verification tests are located under `src/test/java` and test resources under `src/test/resources`. They are not packaged into production distribution JARs.

To compile test classes and run the test suite:

### Prerequisites
Run `mvn package` at least once so that `target/jfxchess-jar-with-dependencies.jar` exists to provide runtime dependencies:
```powershell
mvn clean package
```

### Windows (PowerShell / CMD)
```powershell
# Compile test sources and copy test database fixtures
mvn test-compile

# Run the complete test suite (Domain logic, PGN, SCID5, Session, and Perft)
java -cp "target/test-classes;target/classes;target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main --all-tests

# Run session lifecycle & database tests
java -cp "target/test-classes;target/classes;target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main --run-session-tests

# Run SCID5 database tests
java -cp "target/test-classes;target/classes;target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main --scid-tests

# Run individual focused regression tests
java -cp "target/test-classes;target/classes;target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main database-lifecycle-test
java -cp "target/test-classes;target/classes;target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main workspace-session-isolation-test
java -cp "target/test-classes;target/classes;target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main pgn-document-session-synchronization-test
java -cp "target/test-classes;target/classes;target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main browser-tab-behavior-test
java -cp "target/test-classes;target/classes;target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main pgn-game-info-surname-test
```

### Linux / macOS (Bash)
```bash
# Compile test sources and copy test database fixtures
mvn test-compile

# Run the complete test suite
java -cp "target/test-classes:target/classes:target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main --all-tests

# Run session tests
java -cp "target/test-classes:target/classes:target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main --run-session-tests

# Run individual test
java -cp "target/test-classes:target/classes:target/jfxchess-jar-with-dependencies.jar" org.asdfjkl.jfxchess.lib.Main database-lifecycle-test
```

## Roadmap
 
various ideas for future versions:

- opening book support
- [DONE] replace Stockfish skill level with UciLimitStrength (any engine)
- more options to edit/replace/add games in pgn files
- [DONE] visual representation (i.e. graph) of game progress
- ability to set default database
- ship a default database of a few thousand interesting games 
- option to show arrow that illustrates engine top-move in analysis
- [DONE] "drag" pieces in enter-position dialog
- [DONE] show more engine info: Tablebase Hits and Hash percentage
- ship with pre-configured 4-piece (size!) tablebases
- ability to click on engine lines 
- drag and drop for pgn files
