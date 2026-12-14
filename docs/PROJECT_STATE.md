# Hunter System: project state

_Last updated: v1.3.1 (rival radars), 14 Dec 2026_

Repo: github.com/Sahil-github123/HunterSystem (branch `main`).

## Decisions so far
- **Stack:** Kotlin + Jetpack Compose (Material 3), single `app` module. minSdk 26 (Android 8.0), target/compile SDK 35.
- **iOS path kept open:** all maths and rules live in `domain/` as plain Kotlin (no Android imports, kotlinx.serialization for JSON). Room also supports Kotlin Multiplatform, so a later move to Compose Multiplatform can reuse the logic.
- **Storage:** Room (SQLite), one file `hunter.db`, schema version 6. Full detail for 12 months; older weeks are rolled up into `weekly_summary` rows on app start, and the detail rows are deleted.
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
- **Hunter Rank (Phase 4):** rules in `domain/HunterRank.kt` (`ScoreRules`, `Ranks`), roster in `assets/rivals.json` (25 characters: id, name, series, colour, startXp, xpPerWeek, blurb, onPassed, onPassing).
  - Daily XP: workout day 50 + 1 per 5 kcal (cap 100); tracker pool 60/day split across enabled trackers (goal met = share; all off = pool on workout days). Weekly target met: +150 × consecutive weeks (max ×3).
  - Ranks: E 0 · D 1,500 · C 5,000 · B 11,000 · A 19,000 · S 30,000 · National 45,000 · Monarch 65,000. E–S have levels I–III.
  - Rivals: head start + XP/week × weeks since you started + a small wobble (never decreasing). At ~1,100 XP/week: Mumen Rider in days, Bakugo ~2 months, All Might ~8 months, Saitama/Sung Jinwoo ~13 months.
  - Custom rivals (name, XP/week, head start) in the app; avatar from the gallery (256 px copy in app storage).
  - System messages on Today and Rank for rank-ups and overtakes since you last looked.
  - Rivals' XP is computed to the minute (the screen refreshes every minute) and each row shows "+XP today".
  - Photos: your avatar and any rival can use a photo you pick from your gallery (stored as 256 px copies in app storage). No character art is bundled; default badges, rank emblems and medals are drawn in code.
- **Recap (Phase 5):** `domain/Recap.kt`. Periods: last 6 months, this year (1 Jan to today), last year. Swipeable slides: quests cleared, energy (samosas), kg lifted (small cars), signature moves, rhythm (streak, favourite day, active weeks), game days and recovery, Hunter class (Relentless/Steady/Awakening + Iron Vanguard / Calisthenics Ronin / Shadow Runner / Arena Champion / Balanced Hunter) and XP earned. Older weeks come from weekly summaries.
- **About & Methods (Phase 5):** Profile → About & Methods. Every method text is generated from the same constants as the maths. Licences list is maintained by hand from the version catalog (no extra plugin, keeps the APK small).
- **Light mode:** not built. The Solo Leveling look is designed dark, and a second theme doubles testing; revisit after Phase 6 if wanted.
- **Progress & records (Phase 7):** rules in `domain/Progress.kt`. Weighted exercises chart the estimated 1-rep max (Epley: kg × (1 + reps/30), only sets of 12 reps or fewer); bodyweight exercises chart most reps in a set; holds the longest hold; cardio the longest session. A record only counts against earlier workouts, so the first time you do an exercise sets no record. All-time bests are kept in `exercise_record` so they survive the 12-month roll-up.
- **Body weight (Phase 7):** one entry per day (logging again replaces it). The chart shows a 7-day average. The newest entry also becomes the profile weight used for calories and targets.
- **Rest timer (Phase 7):** starts when you tick a set in a live workout. Defaults in `RestRules`: weighted 90 s (build muscle) / 60 s (other goals), bodyweight 60 / 45 s, holds 45 s, cardio none. ±15 s and Skip. Vibrates three times when it ends (alarm vibration on Android 13+, so it works on silent). App-wide, so it keeps running in the picker.
- **Quest completion (Phase 8, reworked in 9):** a finished workout stores how many sets were left unticked (`workout_session.missedSets`, routines excluded); planned = sets it holds + missed. Deleting sets or exercises while editing lowers both; sets added while editing count as making up missed ones. A day's quest is cleared when one workout has no missed sets, or the day's ticked sets reach the biggest workout's planned total. Otherwise Today shows "Quest incomplete: X of Y sets", the week strip shows ◐ and the finish summary says how many sets were left undone. Workouts from before v1.2.0 count as cleared. (`plannedSets` from v1.2.0 is kept but no longer read.)
- **Tab bar (Phase 8):** tapping a tab always opens that tab's main page (inner screens like Progress or Calendar are closed).
- **Hunter stats (Phase 8):** `domain/Stats.kt`. Six 0–100 scores for the last 28 days (at least 7 for a new user), drawn as a radar on the Rank tab with the previous 28 days as a dashed outline. STR 16 strength sets/week, STA 150 min cardio+sport/week, FLX 30 min warm-up/cool-down/stretch/week, DIS workout days vs weekly target, VIT share of days hitting protein/water/good sleep (only trackers that are on; hidden if all off), GRW 1.5 records/week. Grades S 90+, A 75+, B 60+, C 40+, D 20+, E. Separate from XP.
- **Reminders (Phase 8):** `domain/Reminders.kt` (settings + next-time maths) and `reminders/` (alarms, notifications, receivers). Settings live in `meta` under key `reminders` as JSON, so backups carry them. All off by default. Workout (on TRAIN/SPORT days if not trained, default 18:00), water (every 2 h 09:00–21:00 until target), protein (20:00 if short), log sleep (09:00 if not logged), weigh-in (Mondays 08:00 if not logged). Inexact alarms (`setAndAllowWhileIdle`), so no exact-alarm permission; may arrive a few minutes late. Re-booked on app start, settings change, reboot, update and clock change. Needs POST_NOTIFICATIONS on Android 13+.
- **System challenges (Phase 9):** `domain/Challenges.kt`. One daily (+25 XP) and one weekly (+100 XP) challenge, picked from the date (shuffled blocks, never the same daily challenge two days running) and checked against the logs, so nothing is stored or claimed. Daily pool (all doable on rest days): protein target, water target, good sleep, 10 min mobility, 20 min cardio (30 if losing weight). Weekly pool: protein/water on 5 days, good sleep 4 nights, cardio minutes (90/150), strength sets (50 build / 35 other), 45 min mobility, workout kcal (1500/2000). Trackers that are off are left out. XP is part of Hunter Rank (`ScoreBreakdown.challengeXp`) and of the 12-month archive. Recap's "XP earned" doesn't include it yet.
- **Rival roster v2 (v1.3.1):** head starts re-tiered by canon power, so each character starts in their rank: E Mumen Rider; D Yoo Jinho; C Ochaco, Nobara; B Megumi; A Nanami, Yuji, Shoto, Maki, Bakugo, Genos; S Izuku, Baek Yoonho, Cha Hae-In, Go Gunhee, Endeavor, Toji; National All Might, Thomas Andre, Tatsumaki, Garou, Sukuna, Gojo; Monarch Sung Jinwoo, Saitama. Paces 250–750 XP/week. Each has a `stats` profile (STR, STA, FLX, DIS, VIT, GRW, 0–100) shown as a radar when you tap them, with your own stats as a dashed outline. Custom rivals get an even profile from their pace (pace ÷ 9, 15–95).
- **Theme (Phase 9):** Profile → Appearance: Dark (default), Light, Follow phone. Stored in SharedPreferences (`AppSettings`), not the database, so it applies before the first frame and isn't in backups. `HunterColors` are theme-aware getters; accents are darker on light. Recap slides and the widget stay dark by design.
- **Widget (Phase 9):** `widget/HunterWidget.kt` (RemoteViews, no extra library). Shows rank + XP bar, today's quest line, daily challenge + bar, kcal/protein/water, and a "+ 250 ml" button that logs water. Refreshes every 30 min, when you leave the app, and after the button.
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
  app/src/main/assets/rivals.json      Hunter Rank roster (edit to add/rename rivals or change their pace)
  app/src/main/res/xml/backup_paths.xml  FileProvider path for sharing backups
  app/src/main/java/app/huntersystem/
    HunterApp.kt                       Application + AppContainer (manual wiring), runs the roll-up on start
    MainActivity.kt
    domain/                            pure Kotlin: models, calories, routines, trackers, retention
      Exercise.kt Profile.kt Workout.kt Methods.kt CalorieCalculator.kt Routines.kt ExerciseLibrary.kt
      Trackers.kt (foods, targets, sleep rules)  Retention.kt (weekly roll-up)  Recommender.kt (plan rules)  HunterRank.kt (XP, ranks, rivals, badges)  Recap.kt  Progress.kt (records, e1RM, rest, weight trend)  Quest.kt  Stats.kt (radar)  Reminders.kt  Challenges.kt
    data/                              Room database + repositories
      Entities.kt Daos.kt HunterDatabase.kt Repositories.kt TrackerRepository.kt DataRepository.kt PlanRepository.kt RankRepository.kt RecapRepository.kt ProgressRepository.kt StatsRepository.kt
    reminders/                         alarms + notifications (Reminders.kt, ReminderReceiver.kt)
    RestTimer.kt                       app-wide rest countdown + vibration
    AppSettings.kt                     theme setting (SharedPreferences)
    widget/                            home-screen widget (HunterWidget.kt) + res/layout/widget_hunter.xml
    ui/
      theme/ components/ nav/ onboarding/ today/ train/ profile/ calendar/ trackers/ rank/ recap/ about/ progress/ reminders/
  app/src/test/.../DomainTest.kt       32 unit tests for the maths, routines, trackers, roll-up, recommender, Hunter Rank, Recap, progress, quests, stats, reminders, challenges and rivals
  docs/PROJECT_STATE.md                this file
```

## Data model (Room, version 6)
- `profile` (single row): body, goal, frequency, setup, sports, tracker toggles, protein/water target overrides (0 = automatic)
- `baseline`: exerciseId → reps / hold seconds / kg
- `workout_session`: start/end, ACTIVE/DONE, body weight snapshot, warm-up state, kcal, volume, epochDay
- `session_exercise`, `exercise_set`: what was done (reps, kg, seconds, km, done flag)
- `favourite` (EXERCISE/FOOD), `custom_exercise`
- `food` (edits to bundled foods + custom foods), `food_log`, `water_log`, `sleep_log`
- `weekly_summary`: per Monday-week totals kept after 12 months (workouts, days, kcal, volume, reps, cardio time, km, per-exercise counts as JSON, protein/water/sleep totals and good nights). This is what Recap will read for older periods.
- `custom_rival`, `meta` (key/value: rank clock start, last-seen rank and rivals), `weekly_summary.xp`.
- `body_weight` (one row per day: kg, logged time), `exercise_record` (all-time bests per exercise: heaviest kg, e1RM, most reps, longest hold/time/distance).
- `workout_session.plannedSets` (v5): sets the workout held at finish, for quest completion.
- `workout_session.missedSets` (v6): sets left unticked at finish. v5's `plannedSets` is converted on upgrade and no longer read.
- Migrations v1 → v2 → v3 → v4 → v5 → v6 keep all existing data.

## What works
- **Phase 1:** onboarding; Today (kcal, weekly sessions vs target, streak); workout logging with warm-up card, multi-select picker, smart pre-fill, steppers, live kcal, finish summary with matched cool-down; library with search, favourites, frequently done, custom exercises; history; profile.
- **Phase 2:** warm-up/cool-down calories; edit/delete any workout; calendar with month grid and dots (workout, protein, water, sleep); day view with "add a missed workout" and trackers for that day; protein tracker (quick picks, food list, custom foods, editable values, undo); water tracker (glass/bottle/custom ml, undo); sleep tracker (bed/wake times, duration + timing rating, tip); 12-month roll-up; backup share/save/import; delete all data.
- **Phase 3:** Today's quest card with the week strip (✓ done, ● planned, ★ sport, – rest), today's exercises with sets/reps/kg and the reason for each, time and kcal estimate, one-tap start that pre-fills the workout, rest-day reason with "Train anyway", Gym/Home switch, "How your plan works" info.
- **Phase 4:** Rank tab (status panel with rank, title, XP bar, weekly XP, pace, week streak; leaderboard with catch-up estimates; custom rivals; 14 badges; gallery avatar; "How scoring works"); system messages for rank-ups and overtakes.
- **Phase 5:** About & Methods page (calories, protein, water, sleep, plan, Hunter Rank, disclaimers, privacy, version and licences); Recap with three periods; live rival XP; photos for you and rivals; drawn emblems, badges and medals.
- **v1.3.1:** rival radar charts (tap a rival; your stats overlaid) and the roster re-ranked (Yuji now starts in A, Gojo/Sukuna National, Jinwoo/Saitama Monarch).
- **Phase 9 / v1.3.0:** quest tracking reworked (missed sets; edits and deletions move it correctly; finish summary no longer says "Quest complete" after a partial workout); daily and weekly System challenges on Today with XP; Light / Follow-phone theme; home-screen widget with "+ water".
- **Phase 8 / v1.2.0:** quest only "complete" when every set is ticked (else "Quest incomplete: X of Y sets", ◐ in the week strip); tab taps return to the tab's main page; Hunter stats radar on Rank; Profile → Reminders (5 reminders, test notification, notification-permission prompt); About & Methods gains stats and records/rest sections.
- **Phase 7 / v1.1.0:** Train → "Progress, records & body weight": body-weight log with a 7-day average chart and 30-day change; every exercise you've done with a tap-to-inspect trend chart, all-time records and full history; "New record" panel on the workout summary; rest timer between sets with ±15 s, Skip and vibration.
- **Phase 6 / v1.0.0:** release signing; "Restore from a backup file" on the first onboarding screen; debug build named "Hunter (debug)"; backups include rank settings; Hunter class shown on Rank; tab bar on every screen except onboarding and the workout editor; recent workouts removed from Today (they're in Train).

## Roadmap
- **Phase 6 (done):** signed release build (keystore.properties, R8 shrinking), install/update/share guide in `docs/RELEASE.md`.
- **Phase 7 (done):** progress charts, body-weight log, personal-record alerts, rest timer.
- **Phase 8 (done):** stats radar, reminders, quest-completion and tab fixes.
- **Phase 9 (done):** System challenges, light theme, home-screen widget.
- **Ideas for later:** light theme, more foods/exercises, home-screen widget, reminders (would need notification permission).

## How it's verified
Google's Maven repo isn't reachable from the build sandbox, so every delivery is checked by (1) compiling all app sources (MainActivity included) against desktop Compose plus small Android stubs, (2) running the domain unit tests on the JVM, and (3) running the Room SQL (queries and migrations) in SQLite. The first real Android build happens on Sahil's machine with `./gradlew installDebug`.
