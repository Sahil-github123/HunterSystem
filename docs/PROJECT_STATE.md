# Hunter System: project state

_Last updated: end of Phase 1 (v0.1.0), 8 Dec 2026_

## Decisions so far
- **Stack:** Kotlin + Jetpack Compose (Material 3), single `app` module. minSdk 26 (Android 8.0), target/compile SDK 35.
- **iOS path kept open:** all maths and rules live in `domain/` as plain Kotlin (no Android imports, kotlinx.serialization for JSON). Room also supports Kotlin Multiplatform, so a later move to Compose Multiplatform can reuse the logic.
- **Storage:** Room (SQLite) in one file, `hunter.db`. Retention (Phase 2): full detail for 12 months, then weekly summaries, plus manual export/import.
- **Backup:** no Google Sign-In. Android's built-in backup is on (`allowBackup=true`), and Phase 2 adds an export/import file you can save via the share sheet.
- **Privacy:** the app has **no INTERNET permission**.
- **Training setup:** Gym / Home / Both picked at onboarding (default Both), editable in Profile.
- **Calories:** MET method, `kcal = MET × kg × hours`. Rep sets count as reps × 3 s + 60 s rest. Constants live in `domain/Methods.kt`, and the in-app explanation text is generated from them.
- **MET source:** 2024 Adult Compendium of Physical Activities (pacompendium.com). Each exercise stores its Compendium code in `metRef`.

## Library versions
AGP 8.7.3 · Gradle 8.11.1 · Kotlin 2.1.0 · KSP 2.1.0-1.0.29 · Compose BOM 2024.12.01 · Room 2.6.1 · Navigation 2.8.5 · Lifecycle 2.8.7 · kotlinx.serialization 1.7.3. These are a known-good set; we can upgrade once the app builds on your machine.

## Folder structure
```
HunterSystem/
  gradle/libs.versions.toml        all library versions
  app/build.gradle.kts             app config (ids, SDK levels, dependencies)
  app/src/main/assets/exercises.json   150 exercises, one per line (edit to extend)
  app/src/main/java/app/huntersystem/
    HunterApp.kt                   Application + AppContainer (manual wiring)
    MainActivity.kt
    domain/                        pure Kotlin: models, calories, routines, library parsing
      Exercise.kt Profile.kt Workout.kt Methods.kt CalorieCalculator.kt Routines.kt ExerciseLibrary.kt
    data/                          Room database + repositories
      Entities.kt Daos.kt HunterDatabase.kt Repositories.kt
    ui/
      theme/  components/  nav/  onboarding/  today/  train/  profile/
  app/src/test/.../DomainTest.kt   unit tests for the maths and the JSON library
  docs/PROJECT_STATE.md            this file
```

## Data model (Room, version 1)
- `profile` (single row): name, sex, age, height, weight, goal, frequency, days/week, training setup, favourite sports, tracker toggles
- `baseline`: exerciseId → reps / hold seconds / kg
- `workout_session`: start/end, ACTIVE/DONE, body weight snapshot, warm-up state, kcal, volume, epochDay
- `session_exercise`: exercises in a session (ordered)
- `exercise_set`: reps, kg, seconds, km, done flag
- `favourite`: kind (EXERCISE/FOOD) + item id
- `custom_exercise`: user-created exercises

## What works (Phase 1)
- Onboarding: body, goal, frequency, setup, up to 3 sports, baseline test, tracker toggles
- Today: kcal today, sessions this week vs target, day streak, start/resume, recent workouts
- Workout: warm-up card, add exercises (multi-select), sets pre-filled from last time → baseline → defaults, ± steppers (tap the number to type it), tick sets done, "add set" copies the last one, live calorie estimate with "how is this calculated", discard
- Finish: unticked sets dropped, summary (kcal, duration, sets, volume, reps, distance) and cool-down matched to the muscles worked
- Library: search, section filters, favourites (heart), "Frequently done" row, exercise details with MET source, create custom exercises
- History: Train tab lists all workouts; open one to see details or delete it
- Profile: edit everything from onboarding, plus a short About/privacy/disclaimer

## Roadmap
- Phase 2: protein / water / sleep trackers, calendar + backfill, 12-month roll-up into weekly summaries (keeping what Recap needs: per-exercise counts, sports, volume, kcal, tracker averages), export/import
- Phase 3: recommender (double progression, schedule, rest days, sports slots)
- Phase 4: Hunter Rank, leaderboard and rivals config, badges, titles
- Phase 5: About & Methods, **Recap** (6-month and yearly "Wrapped"-style summary, viewable any time), UI polish, light mode, gallery avatar
- Phase 6: signed release APK, shrinking, sharing, updates without data loss
