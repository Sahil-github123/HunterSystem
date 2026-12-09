# Hunter System: project state

_Last updated: end of Phase 3 (v0.5.0), 9 Dec 2026_

Repo: github.com/Sahil-github123/HunterSystem (branch `main`).

## Decisions so far
- **Stack:** Kotlin + Jetpack Compose (Material 3), single `app` module. minSdk 26 (Android 8.0), target/compile SDK 35.
- **iOS path kept open:** all maths and rules live in `domain/` as plain Kotlin (no Android imports, kotlinx.serialization for JSON). Room also supports Kotlin Multiplatform, so a later move to Compose Multiplatform can reuse the logic.
- **Storage:** Room (SQLite), one file `hunter.db`, schema version 2. Full detail for 12 months; older weeks are rolled up into `weekly_summary` rows on app start, and the detail rows are deleted.
- **Backup:** no Google Sign-In. Android's built-in backup is on (`allowBackup=true`). Profile → Data: **Share backup** (share sheet), **Save to file** (system "Save as"), **Import backup** (checks the file, shows what's in it, asks before replacing everything), **Delete all data**.
- **Privacy:** the app has **no INTERNET permission**.
- **Training setup:** Gym / Home / Both picked at onboarding (default Both), editable in Profile.
- **Calories:** MET method, `kcal = MET × kg × hours`. Rep sets count as reps × 3 s + 60 s rest (no rest for the Warm-up & Stretching section). Only ticked sets count. Constants live in `domain/Methods.kt`, and the in-app explanation text is generated from them.
- **Warm-up / cool-down:** built only from Warm-up & Stretching library exercises. Doing one logs a "Warm-up routine" / "Cool-down routine" item whose MET is the time-weighted average of its steps, so its calories land in the session and daily totals.
- **Editing:** any finished workout (any day, via Train history or the calendar) can be edited or deleted. Totals, calendar dots and streaks recalculate from the stored data.
- **MET source:** 2024 Adult Compendium of Physical Activities (pacompendium.com). Each exercise stores its Compendium code in `metRef`.
- **Protein target:** 1.6 g/kg (build muscle / maintain) or 1.8 g/kg (lose weight), rounded to 5 g; can be overridden. Sources: ISSN position stand (Jäger 2017), Morton 2018 meta-analysis.
- **Water target:** 2.0 L (men) / 1.6 L (women) base from EFSA 2010 drinking-water share, +0.5 L on workout days; can be overridden. Glass = 250 ml, bottle = 500 ml.
- **Workout length:** asked when you finish (defaults to the time since you started), editable later by tapping the duration on any summary. Calories don't depend on it.
- **Recommender (Phase 3):** rules in `domain/Recommender.kt` (`PlanRules` holds every number).
  - Double progression: weighted 8–12 reps (build) / 12–15 (lose); +1 rep per session until every set hits the top, then +2.5 kg; 10% lighter if 3+ reps under the range. Bodyweight 8–15 / 12–20, then +1 set (max 5). Holds +5 s to 60 s, then +1 set. Cardio +2 min to 40 min.
  - Always starts from the last logged sets of that exercise (or the baseline test, or the bottom of the range). Manually added exercises get the same pre-fill.
  - Schedule: daily = every day; alternate = not two days in a row; X/week = rest after a training day unless the remaining sessions no longer fit. Split: ≤3/week full body, 4 upper/lower, 5+ push/pull/legs; the next day type is whichever key muscles rested longest in the log.
  - Exercise picks: fixed slots per day type with Gym and Home candidates; anything you did in the last 60 days wins. "Both" users get a Gym/Home switch (default: where the last workout was).
  - Sports: once a week (Saturday, else Sunday, else last planned day). Takes a training slot at 3+/week, otherwise a bonus on a weekend rest day. Skipped if a sport is already logged that week.
- **Sleep rating:** duration 7–9 h good, 6–7 / 9–10 h fair, else poor; timing by sleep midpoint (00:00–05:00 good). The timing window is an app rule of thumb. A night is filed under the day you woke up.

## Library versions
AGP 8.7.3 · Gradle 8.11.1 · Kotlin 2.1.0 · KSP 2.1.0-1.0.29 · Compose BOM 2024.12.01 · Room 2.6.1 · Navigation 2.8.5 · Lifecycle 2.8.7 · kotlinx.serialization 1.7.3.

## Folder structure
```
HunterSystem/
  gradle/libs.versions.toml            all library versions
  app/build.gradle.kts                 app config (ids, SDK levels, dependencies)
  app/src/main/assets/exercises.json   175 exercises (Gym 61, Bodyweight 47, Cardio & Sports 42, Warm-up & Stretching 25)
  app/src/main/assets/foods.json       23 common foods with protein per serving
  app/src/main/res/xml/backup_paths.xml  FileProvider path for sharing backups
  app/src/main/java/app/huntersystem/
    HunterApp.kt                       Application + AppContainer (manual wiring), runs the roll-up on start
    MainActivity.kt
    domain/                            pure Kotlin: models, calories, routines, trackers, retention
      Exercise.kt Profile.kt Workout.kt Methods.kt CalorieCalculator.kt Routines.kt ExerciseLibrary.kt
      Trackers.kt (foods, targets, sleep rules)  Retention.kt (weekly roll-up)  Recommender.kt (plan rules)
    data/                              Room database + repositories
      Entities.kt Daos.kt HunterDatabase.kt Repositories.kt TrackerRepository.kt DataRepository.kt PlanRepository.kt
    ui/
      theme/ components/ nav/ onboarding/ today/ train/ profile/ calendar/ trackers/
  app/src/test/.../DomainTest.kt       21 unit tests for the maths, routines, trackers, roll-up and recommender
  docs/PROJECT_STATE.md                this file
```

## Data model (Room, version 2)
- `profile` (single row): body, goal, frequency, setup, sports, tracker toggles, protein/water target overrides (0 = automatic)
- `baseline`: exerciseId → reps / hold seconds / kg
- `workout_session`: start/end, ACTIVE/DONE, body weight snapshot, warm-up state, kcal, volume, epochDay
- `session_exercise`, `exercise_set`: what was done (reps, kg, seconds, km, done flag)
- `favourite` (EXERCISE/FOOD), `custom_exercise`
- `food` (edits to bundled foods + custom foods), `food_log`, `water_log`, `sleep_log`
- `weekly_summary`: per Monday-week totals kept after 12 months (workouts, days, kcal, volume, reps, cardio time, km, per-exercise counts as JSON, protein/water/sleep totals and good nights). This is what Recap will read for older periods.
- Migration v1 → v2 keeps all existing data.

## What works
- **Phase 1:** onboarding; Today (kcal, weekly sessions vs target, streak); workout logging with warm-up card, multi-select picker, smart pre-fill, steppers, live kcal, finish summary with matched cool-down; library with search, favourites, frequently done, custom exercises; history; profile.
- **Phase 2:** warm-up/cool-down calories; edit/delete any workout; calendar with month grid and dots (workout, protein, water, sleep); day view with "add a missed workout" and trackers for that day; protein tracker (quick picks, food list, custom foods, editable values, undo); water tracker (glass/bottle/custom ml, undo); sleep tracker (bed/wake times, duration + timing rating, tip); 12-month roll-up; backup share/save/import; delete all data.
- **Phase 3:** Today's quest card with the week strip (✓ done, ● planned, ★ sport, – rest), today's exercises with sets/reps/kg and the reason for each, time and kcal estimate, one-tap start that pre-fills the workout, rest-day reason with "Train anyway", Gym/Home switch, "How your plan works" info.

## Roadmap
- **Phase 4 (next):** Hunter Rank, leaderboard and rivals config, badges, titles
- Phase 5: About & Methods page, **Recap** (6-month and yearly "Wrapped"-style summary, viewable any time), UI polish, light mode, gallery avatar
- Phase 6: signed release APK, shrinking, updates without data loss

## How it's verified
Google's Maven repo isn't reachable from the build sandbox, so every delivery is checked by (1) compiling all app sources against desktop Compose plus small Android stubs, (2) running the domain unit tests on the JVM, and (3) running the Room SQL (queries and migrations) in SQLite. The first real Android build happens on Sahil's machine with `./gradlew installDebug`.
