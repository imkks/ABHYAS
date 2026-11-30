# Architecture Overview — Abhyas / PranaFlow (Android Native)

The application is built with **native Android (Kotlin)** using a **100% local, offline-first two-module Gradle architecture** (`/android`), keeping domain rules and timers cleanly separated from platform drivers and presentation.

## 1. Pure Kotlin Domain Engine (`android/engine` — Gradle module `:engine`)

Zero Android, Flutter, or network dependencies (`kotlin("jvm")`), unit-tested directly on the JVM:

* **Monotonic Clock Abstraction (`clock/MonotonicClock.kt`)**: `MonotonicClock`, `SystemMonotonicClock`, and `FakeMonotonicClock` eliminate wall-clock drift during breath holds and timed sequences.
* **Versioned Config & Seed Defaults (`config/`)**:
  * `ConfigModels.kt`: `PracticeConfig`, `SopanaLevel`, `KapalbhatiConfig`, `ParikshaConfig`, `WeaningConfig` loaded dynamically with zero hard-coded practice parameters in engine logic.
  * `SeedConfig.kt` & `ConfigValidator.kt`: Schema-validates configs and structural invariants (`hold_cap_fraction_of_cht`, `bahya <= antar`, `weaning` stages). Levels 3–7 use `"advisory"` gates in `SeedConfig` so Sopanas act as a progressive guide without blocking users.
* **Open Advisory Access & Cap Calibrator (`safety/SafetyRulesEngine.kt`)**:
  * Evaluates `SafetyRulesEngine.evaluatePracticeAccess(...)` with `openAccessMode = true` and `teacherGatingEnabled = false` by default: **all trainable pranayama and Dhyan practices remain open** while returning helpful `recommendedLevel` and `advisoryNote` hints for advanced Sopanas (`Khechari` remains non-trainable information-only).
  * `SafetyRulesEngine.clampRatioToSafeCaps(...)` continues to honor configured CHT scaling (`min(levelCap, floor(CHT * holdCapFractionOfCht))`) and the `bahya <= antar` structural invariant.
* **Pranayama & Audio Engines (`player/`)**:
  * `PlayerEngine.kt`: Breath phase state machine (`PracticePhase`, `PracticePhaseFrame`) driven by `MonotonicClock`.
  * `CycleSequencer.kt`: Multi-step daily and custom sequence orchestrator (`RoutinePreset`, `RoutineIntensity`, `CycleStepItem`, `RoutineCatalog`) with a 10-second posture/breathing transition gap between exercises.
  * `AudioGuidanceEngine.kt`: 5-stage progressive autonomy/weaning model (`AudioGuidanceLevel`, `AudioCueEvent`, `HandsFreeAction`) across 4 traditional sound palettes (`SoundPalette`).
  * `YogaNidraPlayer.kt`: Deep-relaxation audio session state machine.
* **Dhyan & Japa Engines (`meditation/`)**:
  * `MeditationEngine.kt`: `ProgressiveJapaEngine` (`JapaStage`), `PranaDharanaEngine` (`BreathAnchor`), and `DigitalMalaEngine` (`MalaAdvanceResult`) for 108-bead japa, breath awareness, and focused contemplation.
* **Progression & Calm Gamification (`progression/`)**:
  * `ProgressionEngine.kt`: Computes `UserProgression` across 7 Sopana ranks (`SopanaRankInfo`), private Tapas points, 108 Mala milestone (`MalaProgress`), non-punitive Vishrama rest days, `WeaningProgress`, comfort ratio ladder stepping (`RatioProgressionDecision`), and post-session `SelfCheckEvaluation`—all progressing freely in open mode without teacher gates.
  * `GuruAnumatiWorkflow.kt`: Optional workflow defaulted to `teacherGatingEnabled = false` so all 7 Sopana ranks are open by default.

## 2. Android Data & Platform Services Layer (`android/app` — Gradle module `:app`)

Package namespace `com.pranaflow.abhyas` (preserving `applicationId = "come.evertrail.pranaflow"` in `android/app/build.gradle.kts`, `minSdk = 26`, `targetSdk = 36`):

* **Dependency Injection Container (`core/di/AbhyasContainer.kt`)**: Wires `:engine` workflows (open advisory mode, no remote backend gating), Jetpack DataStore repositories, audio/haptic drivers, and `ContentRepository` asset loading without third-party analytics, ads, or remote cloud SDKs.
* **Local Persistence (`data/store/`, `data/models/`, `data/repositories/`)**:
  * `KeyValueStore.kt`: `DataStoreKeyValueStore` (Jetpack `datastore-preferences-android`) and `InMemoryKeyValueStore` for fast unit testing.
  * `DataModels.kt`: Serializable models (`SessionRecord`, `CheckinEntry`, `ChtMeasurement`, `CustomMantra`, `SavedCustomRoutine`, `ReminderSettings`, `AudioPreferences`, `UserProfileSettings`).
  * Repositories: `UserRepository`, `SessionRepository`, `MantraAndRoutineRepository`, `ConfigRepository`, and `ContentRepository` running 100% locally on device.
* **Triple-Channel Audio, Haptics & Background Service (`core/`)**:
  * `AudioService.kt` & `PracticeAudioService.kt`: Concurrent triple-channel playback (voice prompts, phase bell cues, continuous Tanpura/ambient bed) via `AudioPlaybackDriver` (`AndroidAudioPlaybackDriver` with audio focus handling, plus `RecordingAudioPlaybackDriver` for deterministic tests).
  * `HapticService.kt`: Eyes-closed tactile phase cue driver (`AndroidHapticDriver`, `HapticPattern`, plus `NoOpHapticDriver`).
  * `PracticePlaybackService.kt`: Android foreground service (`foregroundServiceType="mediaPlayback"`, `WAKE_LOCK`) so timed sessions continue reliably when the screen locks.
  * `ReminderScheduler.kt`: Local offline practice reminder calculator (`ScheduledReminder`) for Morning, Evening, and Bedtime windows (`POST_NOTIFICATIONS`).
* **Bundled Assets (`android/app/src/main/assets/`)**: Traditional audio cues/tracks under `assets/audio/` and content manifest/items under `assets/content/` (`manifest.json`, `instructions/`, `lessons/`, `mantras/`).

## 3. Modules Intentionally Removed in Native Migration

* **Panchang & Astrological Scheduling Removed**: Legacy Flutter modules for solar/lunar calculations (`PanchangEngine`, `SolarCalculator`, Tithi, Nakshatra, Choghadiya, Svara orientation) and location permissions were removed to eliminate clutter and keep daily practice focused on core Pranayama, Dhyan, and personal growth.
* **Remote Backend Control & Health Disclaimer Removed**: Supabase DB migrations/server gating and mandatory medical disclaimer banners are omitted so practice stays 100% local, offline, and open, with Sopana levels acting as an encouraging guide rather than hard blockers.

## 4. Presentation Layer (Jetpack Compose — `android/app/.../ui/`)

Implements the **Quiet Precision** minimalist redesign (`Stitch` project `14623329126300817696`, design system `assets/16865713941595456525`) directly atop `AbhyasContainer` and `:engine`:
* **Theme & Components (`ui/theme/`, `ui/components/`)**: `AbhyasColors` (`#0B0B0D` warm obsidian, `#141417` card surface, `#DFB47E` sandalwood accent, `#F3EFE8` warm alabaster primary CTA), `AbhyasTypography`, `QuietPrecisionTheme`, `QuietBottomBar` (3-tab minimal shell with zero top bar chrome), `PillSegmentedControl`, `AlabasterPrimaryButton`, `ExerciseGlyphIcon`, `MinimalCheckinDialog`, and `MinimalPreferencesDialog`.
* **State & Navigation (`ui/state/`, `ui/navigation/`)**: `AbhyasViewModel` orchestrates editable Morning & Night circuits persisted locally in `MantraAndRoutineRepository`, unified Pranayama (6) & Dhyan (5) individual exercise configs with per-exercise `GuidanceMode` (`Voice + Sound` / `Sound Only` / `Silent`) & `SoundPalette`, real-time multi-mode playback, and monthly/weekly progress snapshots; `AbhyasApp` hosts the 3-tab shell (`Today`, `Explore`, `Progress`) plus full-screen `EditCircuit`, `ExerciseConfig`, and `PracticePlayer` flows.
* **Screens (`ui/screens/`)**:
  1. `TodayScreen`: Zero-chrome editorial greeting, `Morning | Night` pill toggle, centerpiece editable circuit card with hairline step preview and `Begin Circuit` CTA, plus quiet preview pill for the opposite circuit.
  2. `EditCircuitScreen`: Full customization of Morning or Night circuit — reorder steps, add any Pranayama or Dhyan exercise, delete steps, configure any step's parameters/audio, reset to default, and persist offline.
  3. `ExploreScreen`: Unified `Pranayama | Dhyan` individual practice browser with thin-stroke geometric glyphs and concise tabular config tags.
  4. `ExerciseConfigScreen`: Context-specific setup (breath ratio/strokes/rounds/mantra/anchor) + `Voice + Sound | Sound Only | Silent` guidance mode, `Bowl · Bell · Flute · Chime` tones, Gentle Haptics toggle, and optional `(i)` technique tip sheet.
  5. `PracticePlayerScreen`: `#070709` distraction-free canvas with luminous concentric Pranayama breathing halo, 108-bead Naam Japa dotted ring with dead-center mantra & tap-to-count, 10s calm transition view, live audio switcher, and understated `Return to natural breath` release.
  6. `ProgressScreen`: Minimalist 3-stat strip (`Total Time`, `Sessions`, `Rhythm`), judgment-free interactive monthly dot-matrix calendar, `This Week` vertical cadence bars, hairline-divided recent practice log, and a single quiet gear icon for default audio & reminders.
