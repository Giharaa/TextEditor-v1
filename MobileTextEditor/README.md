# Mobile Text Editor (IS2205 Mini-Project)

A lightweight Android text editor with Kotlin/Markdown syntax highlighting,
crash-recovery autosave, and a delta-based (non-duplicating) version control
system.

## Tech stack
- Kotlin, Jetpack Compose (Material 3)
- Room (SQLite) for file/version metadata
- [java-diff-utils](https://github.com/java-diff-utils/java-diff-utils) for diff/patch generation
- Kotlin Coroutines for autosave + async I/O
- Android Storage Access Framework (SAF) for Open/Save/Save As

## Project structure
```
app/src/main/java/com/example/mobiletexteditor/
├── MainActivity.kt                 # app entry point, SAF launchers, navigation
├── ui/
│   ├── EditorViewModel.kt          # central state holder wiring all subsystems
│   └── EditorScreen.kt             # main editor UI + recent files sidebar
├── editor/
│   ├── FileManager.kt              # Open/New/Save/Save As via SAF
│   └── UndoRedoManager.kt          # in-memory, session-level undo/redo stack
├── autosave/
│   └── AutosaveManager.kt          # 10s periodic crash-recovery cache
├── highlighting/
│   ├── Keywords.kt                 # Kotlin keyword list (the "keyword file")
│   ├── KotlinHighlighter.kt        # regex tokenizer -> AnnotatedString spans
│   └── MarkdownHighlighter.kt      # headers/bold/italic/code/link highlighting
├── data/
│   ├── FileEntity.kt / FileDao.kt          # Room: file metadata + recents
│   └── VersionEntity.kt / VersionDao.kt    # Room: version/patch storage
│   └── AppDatabase.kt
└── versioncontrol/
    ├── DeltaManager.kt             # core delta/version-control engine
    └── DiffViewScreen.kt           # version history + line-by-line diff UI
```

## How the delta version control works
1. The first time a file is opened/created, its full text is stored once as
   **version 0** (`DeltaManager.createBaseVersion`).
2. Every subsequent save diffs the current buffer against the reconstructed
   previous version using `java-diff-utils`, and stores **only the unified
   diff patch** — not the full file (`DeltaManager.saveNewVersion`).
3. To view or restore any version, the engine starts at v0 and replays
   patches forward (`DeltaManager.reconstructVersion`).
4. `DiffViewScreen` lets the user pick two versions, see a colored
   line-by-line diff, and restore ("rollback") to any prior state.

Undo/redo (`UndoRedoManager`) is intentionally separate: it's an in-memory,
per-session stack for granular edits, cleared when the file closes — not
part of the persisted version history.

## Setup
1. Open the project root in Android Studio (Koala/2024.1+ recommended).
2. Let Gradle sync — dependencies (Compose, Room, java-diff-utils) are
   declared in `app/build.gradle.kts`.
3. Run on an emulator or device (minSdk 24).

## Known simplifications / next steps
- Markdown *preview* panel (rendering to styled HTML) is stubbed as a future
  enhancement — highlighting inside the editor is implemented; the toggleable
  preview pane is not yet wired up.
- The diff view's "Compare" button currently needs its coroutine call wired
  to `EditorViewModel.diffBetween(from, to)` and the result assigned to
  `diffLines` — left as a small integration step so it's exercised inside a
  proper `LaunchedEffect`/`rememberCoroutineScope` rather than fired blind.
- Kotlin code auto-formatting (optional requirement) is not included; a
  library such as `ktlint` could be invoked here.
