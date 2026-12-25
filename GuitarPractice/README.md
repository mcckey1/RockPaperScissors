# Guitar Practice

An Android app that plans your guitar practice, guides you through it and keeps track of how you're doing.
It works offline, needs no account, and runs on Android 8.0 and later.

- **Plans** arrive every day, every week, or at any interval up to four weeks. Each fills the session length
  you choose with a warm-up, core skills, something to learn and some music. You can swap any exercise.
- **Levels:** beginner, improver, intermediate and advanced, with 111 exercises in all.
- **Guitars:** acoustic, electric or both. Every plan has something written for each guitar you picked.
- **Practice screen:** tab, strumming patterns and chord diagrams that follow along as the app plays them, plus
  a metronome and a timer.
- **Progress:** streaks, time per week, skills mastered, speed history, and a nudge when you're ready to move up.
- **Reminders** on the days and at the time you choose.

## Build

Open this folder in Android Studio, or with the Android SDK installed:

```
./gradlew installDebug        # put it on a connected phone
./gradlew testDebugUnitTest   # run the tests
```

Add `-Pscreenshots=/some/folder` to the test command to save a picture of each screen.

## Where things are

| Folder (in `app/src/main`) | What it holds |
| --- | --- |
| `assets/exercises` | The exercises, one JSON file per level |
| `java/.../domain` | Planning, progress, scheduling and music theory, with no Android code |
| `java/.../data` | Practice history (Room) and settings (DataStore) |
| `java/.../audio` | The metronome and the synthesised guitar |
| `java/.../reminder` | Alarms and notifications |
| `java/.../ui` | Screens and components (Jetpack Compose) |

## Adding exercises

Add an entry to one of the files in `assets/exercises`. Never change or reuse an `id`, because practice history
refers to it. `Exercise` in `domain/Models.kt` lists the fields, and `Tab` and `Strum` in `domain/Notation.kt`
explain the notation. The tests check that bars are full, scales and chords use the right notes, and slurs are
playable. New chord shapes go in `domain/ChordLibrary.kt`.
