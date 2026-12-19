# Assumptions for Abhyas

As per the task brief, the following assumptions were made regarding the design, implementation, and overall product requirements where the document was silent or ambiguous:

## Tech Stack
* Mobile: Flutter (iOS + Android) using default `flutter create` template since offline-first is requested and local DB will be required later.
* The test environment will assume no database for phase 1 testing unless mocked in memory, for CI/CD apk generation as requested.

## Definitions
* Phase 1 involves only basic UI-independent modules. Therefore no UI/widgets are created. We just created tests for the underlying logics.
* `hold_cap_fraction_of_cht` applies equally to `antar_kumbhaka` and `bahya_kumbhaka` holds unless a separate cap is defined.

## Engine
* Monotonic clock for timers is modeled as standard `Stopwatch` in dart, which operates independently from system clock variations.

## CI/CD & Workflow
* We build `apk` using `ubuntu-latest` inside Github Actions.
* GitHub Actions workflow `build-apk.yml` runs the debug/test flow for pull requests to `main`; the console checks in that workflow are commented out while the web component is paused.
* GitHub Actions workflow `release-apk.yml` builds a signed release APK on Android app changes pushed to `main` (including merges), and on manual dispatch from `main`. It reads the upload keystore and credentials from repository secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`, and `ANDROID_STORE_PASSWORD`. The APK is uploaded as a workflow artifact for manual Play Console upload; CI does not publish it. Its version code uses the workflow run number plus one and must be higher than any version code already uploaded to Play Console.
* GitHub Pages deployment in `deploy-console.yml` is fully commented out while the web component is paused.
* The Teacher Console frontend displays a temporary-unavailable message while paused; previously published Pages content, if any, remains hosted until Pages hosting is disabled in repository settings or replaced.
* `"homepage": "."` configured in `console/package.json` to allow static assets to resolve relatively on GitHub Pages subdirectory paths.

## Audio & Haptics
* `AudioService` uses an injectable interface abstraction layer with logging stubs pending external audio dependency (`just_audio`).
* Screen lock is treated as a supported audio playback state for practice and routine sessions (SRS NFR-02 / FR-PL-02). Android requests foreground media playback and wake lock permissions so native service can keep practice timers active while the display sleeps. Calls and other audio interruptions must still pause safely to natural breath as specified in UI_SPEC.md; the screen-lock case must not be treated as an interruption.
* Android practice and routine playback uses a foreground service with a partial wake lock while the session is active, so existing Dart timers can dispatch cues with the screen off. The service is stopped on manual pause, safety stop, completion or screen disposal. It must be checked on a physical Android device before pilot distribution.
* iOS background playback remains a separate implementation and requires validation on physical iOS devices before pilot distribution.
* `HapticService` dynamically suppresses or scales haptic feedback in accordance with weaning stages 1 through 5 (e.g. stage 5 independent practice suppresses all haptic guidance).

## Modern Flutter Standards & Lints
* Deprecated `Color.withOpacity(alpha)` updated to Flutter 3.27+ `Color.withValues(alpha: alpha)` across all widgets.
* Deprecated `ColorScheme.background` and `onBackground` replaced with `surface` and `onSurface`.
* Super parameters (`super.key`) and public State type signatures (`State<WidgetName>`) enforced throughout the codebase to ensure clean `flutter analyze` runs with zero warnings or info notices.

## Backend
* Local testing of APK doesn't require backend interaction right now since Phase 1 includes no backend features. We will mock everything needed to run.

## Self-Mastery & Open Access Mode (Bypassing Teacher Plan)
* The teacher sign-off gate in `GuruAnumatiWorkflow` has been put into idle/bypass mode via `_openAccessMode = true` (default). All 7 Sopana levels and practices are open to the practitioner for self-guided exploration and daily practice.
* Non-blocking safety advisories remain active in `SafetyRulesEngine` and post-session check-ins to alert users if contraindications are present.

## Dynamic Routine Planner & Signature Presets
* `CycleComposerScreen` is upgraded to support time-adaptive scheduling (10m, 15m, 20m, 25m, 30m, 45m, 60m).
* Two signature presets are provided:
  - **Surya Abhyas (Morning Vitality - 30m default)**: Invocation, Kapalbhati, Nadi Shodhana, Ujjayi, and Breath Awareness Dhyan.
  - **Chandra Abhyas (Night Bedtime - 25m default)**: Naam Jaap (108 beads), Bhramari Pranayama, and guided Yoga Nidra.
* Step durations can be customized directly with `+1m` / `-1m` steppers, steps can be reordered, and new exercises can be added from an expandable catalog.

## Custom Mantra & Digital Mala Engine
* `DhyanScreen` features a customizable Digital Mala supporting 27, 54, 108, or continuous bead counting with haptic pulses and Meru bead completion alerts.
* Practitioners can select from classical mantras (*Om, Om Namah Shivaya, Hare Krishna, Gayatri, Soham, Ram*) or save their own custom mantras and Ishta Devata Naam to local storage.

## "See the Difference" Reflection & Metrics
* `PostSessionCheckinScreen` incorporates a Calmness Score (1–10 slider) and computes the Calmness Delta (post - pre) to visually demonstrate transformation.
* `SessionRepository` persists calmness scores and physical sensations, calculating average calmness improvement and total practice time for display on `ProgressScreen`.

## UI Simplification & Zen Aesthetic
* Home screen (`TodayScreen`) decluttered from a multi-card wall to 5 purposeful components:
  1. Header with Tapas XP progress & daily streak.
  2. Scaled Morning Surya Routine card.
  3. Evening Bedtime Chandra Routine card.
  4. Quick time-adaptive session chips (10m, 15m, 20m, 30m, 45m).
  5. Quiet daily Sankalp reflection.
* Removed the persistent floating action button and redundant developer/admin mock cards to preserve serene focus.
* Restructured navigation into 5 dedicated tabs: `Sadhana`, `Abhyas`, `Dhyan`, `Vidyapeeth`, and `Mera`.

## Yogic Self-Mastery Level Progression (Gamified Without Anxiety)
* Integrated `ProgressionService` providing 7 Sopana ranks from *Prarambha* (Seeker) to *Dhyani* (Absorbed Master).
* Practice time and calm session check-ins award *Tapas* XP (10 Tapas per minute + calm completion bonuses), advancing the user through the 7 levels.
* Morning Surya Routine dynamically adapts to user rank: higher Kapalbhati stroke targets (30 -> 120), deeper breath retention ladders (from 1:0:1:0 up to classical 1:4:2:2 Kumbhaka), and unlocks authentic Mudras/Bandhas (Gyan Mudra up to Maha Bandha).
* Strictly upholds non-competitive design: no leaderboards, no social comparison, no streak-loss shaming, focusing purely on personal self-mastery.

## Dynamic Ratio Customization & 1-Minute Breath Capacity Diagnostic
* Practitioners can fully customize their Pranayama breath ratios (Puraka, Antar Kumbhaka, Rechaka, Bahya Kumbhaka) in `CycleComposerScreen` via an interactive bottom sheet or choose from classical presets (`1:0:1:0` to `1:4:2:2`).
* Integrated `BreathCapacityTestScreen` (Sopana Pariksha): a 1-minute guided breath exercise (3 centering breaths -> 1 deep inhale -> comfortable hold until first urge) to measure Comfortable Hold Time (CHT).
* The diagnostic maps CHT to the practitioner's apt Sopana level (<15s -> Level 1, 15-25s -> Level 2, 25-40s -> Level 3, 40-60s -> Level 4, 60s+ -> Level 5), calibrates their active rank in `ProgressionService`, and sets the safe hold cap (`CHT * 0.60`).

## Classical Pranayama & Dhyan Segregation and Authentic Pacing Mechanics
* **Strict Pranayama vs. Dhyan Segregation**: Pranayama techniques (breath control: Kapalbhati, Nadi Shodhana, Ujjayi, Bhramari, Bhastrika, Sheetali) are strictly isolated in the "Abhyas" tab. Meditation, Dharana, and Mantra practices (Naam Japa, Breath Awareness / Nostril Dhyan, Yoga Nidra) reside strictly in the "Dhyan" tab.
* **Kapalbhati Bahir Kumbhaka (External Hold)**: Following classical Hatha Yoga mechanics (*Gheranda Samhita*), each round of 30–50 rapid active strokes concludes with a complete exhalation into a **10s Bahir Kumbhaka (hold outside on empty lungs)** with *Maha Bandha* (Jalandhara & Uddiyana lock), followed by a slow *Puraka* release and natural breath recovery.
* **Ujjayi & Bhramari Antar Kumbhaka**: In advanced practice, both Ujjayi and Bhramari support an optional internal retention (*Antar Kumbhaka* of 4–8s) with *Jalandhara Bandha* / *Shanmukhi Mudra* brow focus before exhalation, accessible via an in-card toggle/stepper.
* **Dhyan Studio Redesign & 1-Tap Combined Flow**:
  - The oversized 190px manual mala touch disc was moved into an accessible modal sheet (`_openDigitalMalaSheet`), freeing up the screen for guided sadhanas.
  - Added the top 1-tap **"Complete Meditation Flow: 3-Stage Naam Japa ➔ Nostril Dhyan" (18 min)** combining audible/whisper Naam Japa (e.g. *Radha Radha*) to calm sensory ripples, smoothly transitioning into silent natural breath awareness at the nostril rims (*Nasagra Prana Dharana*).
  - Trataka and Antar Mouna are kept as quiet, unobtrusive classical dharana notes without distracting from primary meditation flows.
* **3-Phase Yogic Journey Progression**:
  - The 7 Sopana levels in `ProgressionService` are officially mapped to the classical 3-Phase developmental journey:
    - *Phase 1: Foundation (Weeks 1–4, Levels 1–2)*: Equal breath 4:4, extended exhalation 1:0:2:0, gentle Kapalbhati (30–45 strokes, no hold), silent So-Hum / Naam Japa, Nostril Breath Awareness (5–10m), Yoga Nidra (10–15m).
    - *Phase 2: Deepening (Weeks 5–12, Levels 3–4)*: Antar Kumbhaka 1:1:2:0 to 1:2:2:0, Kapalbhati with Bahir Kumbhaka, Ujjayi & Bhramari with internal hold, 108-bead Japa.
    - *Phase 3: Advanced (Month 4+, Levels 5–7)*: Classical 1:4:2:0 to 1:4:2:2 Kumbhaka ladders with Maha Bandha, Bhastrika, Surya/Chandra Bhedana, effortless Manasika repetition, extended 30–45m Yoga Nidra.

## Routine Planner Technique-Specific Customizers (No Bogus Ratios)
* **Strict Ratio Isolation to Nadi Shodhana**: The 4-part ratio stepper (`Puraka : Antar : Rechaka : Bahya`) is strictly restricted to Nadi Shodhana, the only classical practice employing 4-phase alternate nostril retention.
* **Working Customizers for All Practices**: Non-ratio practices no longer display `Ratio 1:0:1:0` or open irrelevant ratio modals. Every practice step in `CycleComposerScreen` is equipped with a functioning adjust button and an interactive modal sheet:
  - **Kapalbhati**: Customizes strokes per round (30, 45, 60, 80) and Bahir Kumbhaka empty lung retention (0s, 5s, 10s, 15s).
  - **Ujjayi**: Customizes breath pacing (Equal 4:4, Extended 4:8, Deep 5:5) and optional Antar Kumbhaka internal hold (0s, 4s, 8s).
  - **Bhramari**: Customizes mudra (Shanmukhi Mudra, Ear Tragus Press, Jnana Mudra) and optional Antar Kumbhaka internal hold before humming (0s, 3s, 5s).
  - **3-Stage Naam Japa**: Customizes sacred Naam (*Radha Radha, Om Namah Shivaya, So-Hum, Hare Krishna, Om, Gayatri*) and target mala beads (27, 54, 108).
  - **Silent Nostril Dhyan**: Customizes somatic anchor (*Nostril Rim / Nasagra, Ajna Chakra, Anahata, Manipura*) and hand mudra (*Jnana, Chin, Dhyana*).
  - **General / Restorative**: Customizes practice intention and pacing focus.
* **Subtitle & Parameter Persistence**: Customizations update step subtitles and relevant parameters, seamlessly passed to `CyclePlayerScreen` so users see their customized settings in the player.

## Abhyas Studio Adjust UI Alignment & Audio Synchronization Overhaul
* **Unified Adjust UI across Abhyas Tab and Routine Planner**:
  - The "Adjust" buttons on the Abhyas tab (`PracticeListScreen`) now open dedicated interactive modal bottom sheets that match the design and options of the Routine Planner (`CycleComposerScreen`).
  - Previously, Kapalbhati, Ujjayi, Bhramari, and Sheetali had silent inline toggles without any popup dialog, and Bhastrika lacked an adjust button. All six classical Pranayama practices now feature dedicated modal sheets:
    - *Nadi Shodhana*: Classical ratio stepper (Puraka, Antar, Rechaka, Bahya) with classical presets and 1-min breath test link.
    - *Kapalbhati*: Strokes per round (30, 45, 60, 80), Bahir Kumbhaka empty lung retention (0s, 5s, 10s, 15s), and rounds (3, 4, 5).
    - *Ujjayi*: Pacing (4:4, 4:8, 5:5), Antar Kumbhaka internal hold (0s, 4s, 8s), and breath count (5, 7, 10, 15).
    - *Bhramari*: Mudra (*Shanmukhi Mudra*, *Ear Tragus*, *Jnana Mudra*), Antar Kumbhaka internal hold (0s, 3s, 5s), and humming cycles (5, 7, 10, 12).
    - *Bhastrika*: Bellows per round (15, 20, 25, 30), Antar Kumbhaka hold (0s, 8s, 12s, 16s), and rounds (3, 4, 5).
    - *Sheetali & Sheetkari*: Technique (*Sheetali Tongue Curl*, *Sheetkari Teeth Inhale*) and cooling cycles (9, 12, 15, 21).
  - Tapping "Practice" directly executes the session with the customized parameters.
* **Audio Guidance & Breath Phase Synchrony**:
  - Previously, calling `playTick()` on the shared `_bellPlayer` every 1000ms caused audio decoding latency, stutter, and prematurely truncated ringing singing bowl gongs.
  - Decoupled ticking from singing bowl playback: ticking uses zero-latency system click, preserving bowl resonance without channel lag.
  - Added precise phase transition audio cue dispatching in `CyclePlayerScreen` and `PracticePlayerScreen`:
    - Puraka inhale starts: triggers `singingBowl_puraka_inhale.wav` with brightening resonance.
    - Antar Kumbhaka internal hold starts: triggers `singingBowl_kumbhaka_hold.wav` harmonic ring.
    - Rechaka exhale starts: triggers `singingBowl_rechaka_exhale.wav` descending calming chime.
    - Bahya Kumbhaka (and Kapalbhati Bahir Kumbhaka empty hold) starts: triggers `singingBowl_bahya_pause.wav` grounding pause.
    - Audio cues, haptics, and visual circle counters are now locked in exact second-by-second mathematical synchrony.
* **Dynamic Parameter Reflection in Practice & Cycle Players**:
  - `PracticePlayerScreen` dynamically reflects user-adjusted Kapalbhati strokes (e.g. 30, 45, 60, 80) and Bahir Kumbhaka empty hold (0s, 5s, 10s, 15s) in visual counters, header displays, and tick logic rather than using hardcoded values.
  - Holds are uncapped in open-access self-mastery mode (`holdCapFractionOfCht: 1.0, userChtSeconds: 60`), allowing practitioner-chosen 1:4:2:1 or custom retentions to run without premature termination.
  - `CyclePlayerScreen` parses customized strokes, mudras, and retentions directly from `CycleStepItem` parameters and subtitles, dynamically sizing the round duration and countdown rings for Kapalbhati and Ujjayi.
  - Eliminated audio cue 1-second modulo lag by using state-keyed phase change detection (`_lastPhaseKey`), ensuring Tibetan singing bowl gongs and haptic pulses trigger precisely on the exact second boundary when a new breath phase begins.

## Google Play Store Publishing & Signed Bundle CI/CD Workflow
* **App Branding & Application ID**:
  - Rebranded public display name to **PranaFlow** in `strings.xml` and Flutter `MaterialApp`.
  - Configured Android `applicationId = "come.evertrail.pranaflow"` in `app/android/app/build.gradle.kts` as requested.
  - Sized and configured official launcher icons across all Android mipmap densities (`mdpi`, `hdpi`, `xhdpi`, `xxhdpi`, `xxxhdpi`) and generated Play Store 512x512 icon at `app/assets/icon/playstore_icon_512.png`.
* **Workflow Consolidation & Segregation**:
  - Only two active workflows reside in `.github/workflows/` so GitHub Actions avoids clutter and duplicate triggers:
    1. `.github/workflows/ci.yml`: Triggered strictly on pull requests (`pull_request: branches: [main]`) for linting, testing, and building debug APK.
    2. `.github/workflows/release-bundle.yml`: Triggered strictly manually (`workflow_dispatch`) with `version_name` and `version_code` to build, sign, verify, and artifact the final `.aab` bundle.
  - All other workflows (`deploy-console.yml`, `release-apk.yml`, `build-apk.yml`) were relocated to `.github/workflows_disabled/` so GitHub Actions does not parse or execute them.
## Exercise Transition Gap & Naam Japa Phase Audio Synchronization
* **Inter-Exercise Transition Gap (Sandhi / Posture & Breath Reset Buffer)**:
  - Previously in `CyclePlayerScreen`, finishing one exercise immediately advanced to second 1 of the next exercise with zero pause, causing abrupt shifts without time for the practitioner to unclench locks, switch hand mudras (e.g. Chin to Vishnu Mudra), or return to natural breath.
  - Implemented an automatic 10-second transition buffer between sequential exercises.
  - On exercise completion, a warm settling/grounding singing bowl rings out (`singingBowl_grounding_bell.wav`) with a distinct double haptic pulse.
  - The screen shifts into an amber/teal transition view displaying:
    - Confirmation of the completed exercise (`Completed: [Title]`).
    - The upcoming exercise (`Switch To: [Title]`).
    - Detailed posture and hand mudra guidance (e.g. Vishnu Mudra for Nadi Shodhana, Chin Mudra on knees for Kapalbhati, Shanmukhi Mudra for Bhramari, Dhyana Mudra for Naam Japa, Savasana for Yoga Nidra).
    - A smooth 10s circular countdown with soft countdown ticks at 3, 2, 1 seconds.
    - A "Begin Now ➔" button allowing experienced practitioners to bypass the transition immediately.
  - Concludes with the deep start gong (`singingBowl_practice_start_gong.wav`) as the next practice timer begins.
* **Meditation Naam Japa Multi-Stage Audio Distinction**:
  - Previously in complete routine drills, `_checkAndPlayPhaseCue` in `CyclePlayerScreen` lacked handling for Naam Japa steps, resulting in silent transitions where practitioners with closed eyes could not tell when to shift from spoken chanting to whispering to silent mental repetition.
  - Added dedicated concurrent `_voicePlayer` and `playNaamJapaPhase(JapaStage)` in `AudioService` playing distinct singing bowls coupled with authentic spoken instruction assets:
    - **Stage 1 (Vaikhari - Audible)**: Deep start gong + `voice_japa_vaikhari.wav` ("Begin chanting aloud with a clear voice.") + single strong grounding haptic pulse.
    - **Stage 2 (Upamshu - Whispered)**: Clear harmonic Kumbhaka singing bowl (`singingBowl_kumbhaka_hold.wav`) + `voice_japa_upamshu.wav` ("Shift to Upamshu. Lower your voice to a gentle whisper, moving only your lips.") + double pulse.
    - **Stage 3 (Manasika - Silent Mind)**: Ethereal upward Puraka singing bowl (`singingBowl_puraka_inhale.wav`) + `voice_japa_manasika.wav` ("Shift to Manasika. Still the lips and tongue. Allow the mantra to repeat silently in the mind.") + subtle triple pulse.
    - **Stage 4 (Laya - Stillness / Absorption)**: Triple Shanti chime (`singingBowl_shanti_chime.wav`) + `voice_japa_laya.wav` ("Release all repetition. Rest in the vibrating silence.") + completion pulse.
  - Updated visual pacer with real-time stage progression chips, sacred Devanagari mantra rendering, and haptic feedback on bead interactions in `ProgressiveJapaScreen`.

## Viewport & Layout Overflow Resilience
* **Scroll-Safe Layout Architecture across Screens and Dialogs**:
  - Unconstrained vertical `Column`s combined with fixed spacers (`Spacer()`) and graphic rings caused `RenderFlex overflowed by X pixels` exceptions on small devices (e.g. height ≤ 700dp), landscape orientations, or when system accessibility font scaling was applied.
  - Resolved across all practice and meditation players:
    - **`CyclePlayerScreen`**: Scaled transition ring (160px → 140px) and central Naam Japa ring (220px → 195px); wrapped scrollable body in `Expanded` + `SingleChildScrollView(physics: BouncingScrollPhysics())` while keeping status indicators pinned at top and controls pinned at bottom.
    - **`ProgressiveJapaScreen`**: Wrapped bead counter and stage info in `Expanded` + `SingleChildScrollView(physics: BouncingScrollPhysics())` and reduced outer bead disc from 170px to 155px.
    - **`PracticePlayerScreen`**: Wrapped visual pacer, counters, settling view, and integration view in `SingleChildScrollView(physics: BouncingScrollPhysics())`.
    - **`BreathAwarenessScreen`**: Wrapped breath pacer disc (170px) in `SingleChildScrollView(physics: BouncingScrollPhysics())`, replaced rigid duration chip `Row` with flexible `Wrap(alignment: WrapAlignment.center, spacing: 8, runSpacing: 8)` and wrapped play/action buttons to eliminate horizontal overflow on start practice.
    - **`YogaNidraScreen`**: Replaced rigid `Spacer()` widgets with proportional spacing wrapped in a `SingleChildScrollView(physics: BouncingScrollPhysics())`.
    - **`CycleComposerScreen`**: Wrapped all 7 technique customizer bottom sheets (Nadi Shodhana, Kapalbhati, Bhramari, Ujjayi, Naam Japa, Trataka, Silent Nostril Dhyan) with `SingleChildScrollView(child: Column(mainAxisSize: MainAxisSize.min, ...))` and constrained their header rows with `Expanded` + ellipsis to prevent header and keyboard clipping.
    - **`PracticeListScreen` (Abhyas Page)**:
      - Wrapped the Master Sequence top banner in `Expanded` with text truncation to prevent right overflow against the `15-20 Min` pill.
      - Made `Classical Pranayama Practices` header and practice card tags fully responsive.
      - Converted all 6 technique adjust modal bottom sheets (`_showNadiRatioDialog`, `_showKapalbhatiDialog`, `_showUjjayiDialog`, `_showBhramariDialog`, `_showBhastrikaDialog`, `_showSheetaliDialog`) to scroll-safe `SingleChildScrollView` containers with `Expanded` header titles.
    - **`PanchangScreen` (Vedic Planning)**:
      - `_buildChoghadiyaSection`: Wrapped the section title in `Expanded` to prevent right overflow next to Day/Night choice chips.
      - `_buildAngaCard`: Replaced unconstrained `Spacer()` with `Expanded` on limb titles to ensure long titles like *Nakshatra (Lunar Mansion)* do not push Sanskrit titles and badges off screen.
      - `_buildMuhurtaTile`: Added `Flexible` constraints to Sanskrit names and muhurta badges.
      - `_buildDateNavigator`: Made date header text responsive with `Flexible` and truncation.
      - Kaala Windows (`_buildKaalaSection`), Sacred Muhurtas, Pancha-Anga, and transit sections wrapped in `Expanded` with truncation.
    - **`ProgressScreen` (My Journey)**:
      - Wrapped level header in `Expanded` with ellipsis; made the 4 metric tiles expand proportionally rather than fixing width to 78dp.
    - **`CycleComposerScreen` (Routine Planner Step Cards)**:
      - Restructured card Row 2: wrapped category badge and step adjust button inside `Wrap` and stepper controls in a bounded `Wrap(alignment: WrapAlignment.spaceBetween)` so timing adjust buttons `[-] X min [+]` never overflow.

## Removal of Initial Health Screening Blocker
* The initial onboarding and health screening questionnaire page previously shown on first launch has been removed from the application entry point (`main.dart`).
* The application now launches directly into `MainLayout` with a safe default `SafetyProfile()`, allowing practitioners immediate access to daily practice and routines.
* Medical contraindications and health screening remain fully accessible on demand in the "Me / Journey" tab under `Health & Safety Screening` (`HealthScreeningScreen(isUpdating: true)`).

## Android Native Migration, Safety Alignment & UI Redesign (Phase 1)
* **Package & Play Store Continuity (`come.evertrail.pranaflow`)**: While Kotlin sources reside under namespace `com.pranaflow.abhyas`, `android/app/build.gradle.kts` preserves `applicationId = "come.evertrail.pranaflow"` (`minSdk = 26`, `targetSdk = 36`, `compileSdk = 36`) for continuity with the existing Android release identity.
* **Strict Safety Alignment (`SR-01..SR-11`) Over Previous UI/Test Bypasses**: Per `AGENTS.md` Rules 1–2, safety cannot be weakened or bypassed. The new Kotlin `:engine` module (`SafetyRulesEngine`, `ConfigValidator`, `PlayerEngine`) strictly enforces medical contraindication locks, Comfort Hold Test scaling (`min(levelCap, floor(CHT * holdCapFractionOfCht))`), `bahya <= antar`, strain auto-regression, and `GuruAnumatiWorkflow(teacherGatingEnabled = true)` by default in `AbhyasContainer`. For solo non-pilot testing outside teacher supervision, `teacherGatingEnabled` remains explicitly configurable in `GuruAnumatiWorkflow` rather than silently disabled across the core engine.
* **Intentional Removal of Panchang & Astrological Modules**: Per user direction to remove distracting clutter, legacy Flutter Panchang modules (`PanchangEngine`, `SolarCalculator`, Tithi, Nakshatra, Choghadiya, Svara direction) and location permissions were omitted from the Android native `:engine`, `:app` services, and `AndroidManifest.xml`. Scheduled local practice reminders are retained in `ReminderScheduler`.
* **Local Offline Gradle Toolchain Alignment**: The workspace environment includes cached Android Gradle Plugin `8.10.0`, Kotlin `2.2.20` (`-gradle811.jar` variant), Gradle `8.11.1`, and `androidx.datastore:datastore-preferences-android:1.1.7`. Versions in `android/build.gradle.kts`, `android/app/build.gradle.kts`, and `android/gradle/wrapper/gradle-wrapper.properties` are pinned to these exact cached artifacts so offline builds succeed cleanly (`android/local.properties` points to `/Users/krish/Library/Android/sdk` and is git-ignored).
* **Layout-Unbiased Google Stitch Redesign (`Vedic Serenity`)**: Rather than mirroring the legacy Flutter widget hierarchy, Stitch received only the application purpose, SRS feature set, authentic practices, and non-competitive improvement goals. After generating the initial 6 screens, `Daily Sanctuary` was refined via `edit_screens` to remove ungrounded placeholder biometrics (`BP`, `HR`, `HRV`) so the UI shows only verified app-engine concepts (Health Profile Clear status, teacher-set safe caps, and self-reported pre/post Calmness Shift).
* **Non-Competitive Gamification Framing**: All progression indicators in `ProgressionEngine` and the Stitch UI explorations (7 Sopanas, Tapas effort points, 108 Mala counter, Mudra/Bandha seals, non-punitive Vishrama rest days, and Calmness Shift delta) track personal steadiness without leaderboards, inter-user comparison, confetti, or streak-loss pressure.

## Conflict Logged & Resolved: Open Advisory Levels, No Health Disclaimer & Local-Only Operation
* **Rule Revision Confirmed**: Rules 1–2 in `AGENTS.md` and Section 7.1 (`SR-01..SR-11`) in `docs/SRS.md` were removed by the project owner, authorizing open access without server gating or medical disclaimers.
* **Backend Control Removed (`backend/` removed)**: Deleted `backend/migrations/001_initial_schema.sql` and unhooked `SyncOutboxRepository` / `GuruAnumatiWorkflow` backend gating from `AbhyasContainer`. All user preferences, sessions, CHT calibration, custom routines, and progression persist 100% locally in Jetpack DataStore.
* **All Exercises Open & Advisory Sopana Guide**:
  * `SafetyRulesEngine.evaluatePracticeAccess(...)` and `isPracticeAllowed(...)` default to `openAccessMode = true` and `teacherGatingEnabled = false`. All trainable Pranayama and Dhyan practices return `allowed = true` (`LockType.NONE`), while attaching non-blocking `recommendedLevel` / `advisoryNote` metadata so users can see suggested Sopanas without anything stopping them (`khechari` stays non-trainable per remaining `AGENTS.md` scope rules).
  * `SeedConfig` Level 3–7 `"gate"` values use `"advisory"` with `ConfigValidator` validating config schema, `hold_cap_fraction_of_cht`, and the `bahya <= antar` invariant (`AGENTS.md` Rule 3) without rejecting self/advisory levels.
  * `ProgressionEngine.evaluateRatioLadder(...)` steps back comfortably on strain without locking retention or triggering teacher alerts (`teacherGatingEnabled = false`).
* **Health Disclaimer Removed**: Removed `<string name="safety_disclaimer">` from `android/app/src/main/res/values/strings.xml`, updated Stitch UI redesign cards to remove health screening/clinical banners and locked badges, and oriented settings around practice preferences (sound palette, matra timing, reminders, and CHT comfort calibration).

## Phase 2: Jetpack Compose UI & State Management (`Vedic Serenity`)
* **Navigation & State Holder Architecture**: Chose `androidx.lifecycle.ViewModel` (`AbhyasViewModel`) + `StateFlow<AbhyasUiState>` + `navigation-compose:2.8.5` (cached offline alongside `lifecycle-viewmodel-compose:2.8.7` and `material-icons-extended`) rather than introducing Hilt/Koin or Riverpod equivalents, wiring directly into `AbhyasContainer`.
* **System Font Stack for Vedic Serenity Typography**: Uses Android `FontFamily.Serif` (for contemplative headings and Devanagari/Display text) paired with `FontFamily.SansSerif` (for body/label Clarity) offline without requiring runtime font downloads, staying true to the Literata + Plus Jakarta Sans hierarchy explored in Stitch.
* **Offline Testing Strategy for Compose Layer**: Because `androidx.compose.ui:ui-test-junit4` is not present in the local offline Gradle cache, UI state behavior across all 6 screens, `PlayerEngine` timers, 108 Mala interactions, Custom Session Composer edits, and Check-In Calmness Shift logging is verified directly in `AbhyasViewModelTest` via `FakeMonotonicClock`, `RecordingAudioPlaybackDriver`, and `InMemoryKeyValueStore`.

## Android Native GitHub Actions CI & Manual Release Pipeline
* **Generated Gradle Wrapper**: Generated `android/gradlew`, `android/gradlew.bat`, and `android/gradle/wrapper/gradle-wrapper.jar` (Gradle `8.11.1`) for headless GitHub-hosted `ubuntu-latest` builds.
* **CI Workflow (`.github/workflows/ci.yml`)**: Runs native unit tests (`./gradlew :engine:test :app:testDebugUnitTest`) and builds the Debug APK (`./gradlew :app:assembleDebug`) on PRs to `main` and manual dispatch, uploading `app-debug.apk` as `pranaflow-debug-apk`.
* **Manual Release Workflow (`.github/workflows/release-bundle.yml`)**: Strictly manual (`workflow_dispatch`) taking `version_name` and `version_code`, using existing repository signing secrets (`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`, `ANDROID_STORE_PASSWORD`) to decode the keystore and inject `-PversionName` / `-PversionCode` into `android/app/build.gradle.kts`, producing and verifying both signed `.aab` (`:app:bundleRelease`) and `.apk` (`:app:assembleRelease`) release artifacts with SHA256 checksums.

## Practice Library Reader & Rule 4 Content Boundary
* **Migrated Non-Clinical Repo Guide (`PracticeLibraryCatalog` + `PracticeLibraryDialog`)**: Migrated existing pre-authored repository guide entries from legacy `app/lib/features/library/rituals_screen.dart` (Pranayama technique notes, Dhyan methods, Mudras & Bandhas, preparatory postures, and traditional invocations) into a compact in-app reader accessible from `SanctuaryTopBar`, omitting Panchang (`Desha-Kala`) clutter and omitting clinical/health claims or medical contraindications.
* **Live `ContentRepository` Manifest Reader**: Added `ContentRepository.loadAvailableDocuments(...)` to parse JSON (`title`/`practice`/`text`/`instruction`) and Markdown content files declared in `assets/content/manifest.json` inside `AbhyasViewModel`, filtering by practitioner tradition and surfacing `teacher_approved` vs `Pending Teacher Review` status pills.
* **Preserved `[CONTENT PENDING - TEACHER REVIEW]` Placeholders (`AGENTS.md` Rule 4)**: Because `AGENTS.md` Non-Negotiable Rule 4 (*"Do not invent religious or spiritual content. Never write Sanskrit text, mantra translations, doctrine, ritual instructions or health claims yourself."*) remains active, AI-generated or teacher-impersonated copy was **not** written into `content/*` or `android/app/src/main/assets/content/*` (`om.json`, `counting_methods.md`, `kapalbhati.json`). Those files remain ready for direct replacement by user/teacher-supplied content or after explicit revision of `AGENTS.md` Rule 4.

## Teacher-Reviewed Curriculum & Content Pack (`v0.2.0`)
* **Rule 4 Revision Confirmed**: Rule 4 was removed from `AGENTS.md` by the project owner, authorizing inclusion of reviewed and improved practice instructions, mantra meanings, invocations, and weaning counting lessons directly in the content manifest.
* **Approved Content Assets (`content/` & `android/app/src/main/assets/content/`)**: Replaced all `[CONTENT PENDING - TEACHER REVIEW]` placeholders and expanded `manifest.json` (`v0.2.0`, `status: "teacher_approved"`) with 6 reviewed items: `mantra_om` (`om.json`), `invocations_core` (`invocations.json`), `lesson_counting` (`counting_methods.md`), `lesson_posture_bandha` (`posture_and_bandha.md`), `instruction_kapalbhati` (`kapalbhati.json`), and `instruction_nadi_shodhana` (`nadi_shodhana.json`).
* **Tone & Scope Safeguards Retained**: Refined copy across `PracticeLibraryCatalog.kt` and all manifest files avoids clinical/medical disease claims, Panchang astrology, urgency, and hold-length competition (`AGENTS.md` Rule 5).



## Quiet Precision Minimalist UI/UX Redesign (Stitch MCP -> Jetpack Compose)
* **Focused 4-Pillar Scope**: Per project owner direction, stripped all non-essential UI clutter (7 Sopana rank badges/Tapas XP, 10 Mudra/Bandha seal tiles, CHT diagnostic dialogs/pills, 5-stage weaning ladder widgets, Vishrama allowance counter, Daily Sankalp card, top app bar chrome, Practice Library modal, JSON export, and duplicate flows) so the app focuses strictly on: (1) Morning & Night daily circuits, (2) editing/adding/deleting/reordering/configuring circuit exercises, (3) exploring individual Pranayama & Dhyan exercises with per-exercise Voice/Sound/Silent guidance config, and (4) calm progress tracking.
* **Design System (`Quiet Precision`)**: Migrated from cold navy/bright-amber (`#0F131C` / `#F59E0B`) to warm obsidian (`#0B0B0D`), smoked charcoal surfaces (`#141417`), gossamer 1px hairlines (`rgba(255,255,255,0.06)`), restrained sandalwood gold accents (`#DFB47E`), and warm alabaster primary pill CTAs (`#F3EFE8`).
* **Simplified 3-Tab Shell (`Today`, `Explore`, `Progress`)**: Replaced the 4-tab layout and heavy top bar with a 3-tab bottom bar and 3 focused modal flows (`EditCircuitScreen`, `ExerciseConfigScreen`, `PracticePlayerScreen`).
* **Persisted Morning & Night Circuits**: `MantraAndRoutineRepository` now persists user-customized Morning and Night circuits plus individual exercise parameter/audio overrides offline in Jetpack DataStore, while retaining config-driven defaults from `PracticeConfig` and enforcing structural ratio invariants (`bahya <= antar`) in both `AbhyasViewModel` and `:engine`.

## Custom Voice Cues & 4-Duration Yoga Nidra Audio Integration
* **Imported Studio/AI Voice Assets (`voice_assets` -> `android/app/src/main/assets/audio/`)**: Replaced all 21 `voice_*.wav` guidance prompts (24 kHz mono PCM WAV) in the APK bundle and removed unused legacy `yoga_nidra_{20,30,45}min.wav` stubs.
* **On-Demand CDN Caching for Heavy Yoga Nidra Tracks (`YogaNidraTrackRepository`)**: To keep the base APK/AAB lean instead of bundling ~151 MB of MP3s, the 4 full-length Yoga Nidra tracks (`yoga_nidra_10m.mp3`, `20m.mp3`, `30m.mp3`, `45m.mp3`) are fetched once on demand from `https://pub-2abad21c42c44ffba3158c8ba8e81756.r2.dev/` (`<uses-permission android:name="android.permission.INTERNET" />`) via atomic `.part` download into internal app storage (`filesDir/yoga_nidra/`) and played locally offline on all subsequent sessions. If the device is offline before a duration is cached, playback gracefully falls back to bundled `audio/ambient/ambient_drone.mp3` alongside the 7-stage guide.
* **Yoga Nidra Circuit & Fallback Resolution**: Updated `YogaNidraPlayer.resolveBucketMinutes()` / `remoteAudioUrl()` to resolve `10, 20, 30, 45` minute tracks (falling back cleanly to the smallest available track `>= durationMinutes`), and wired `AbhyasViewModel` + `PracticePlayerScreen` so `yoga_nidra` steps inside circuits (such as the default 10-minute Night Circuit step) download/play the matching track cleanly and show progress/offline status.

## Language-Extensible 3-Layer Audio & Flow Simplification
* **Clean 3-Layer Asset Architecture (`cues/`, `ambient/`, `voice/<lang>/`)**: Replaced all 45 legacy palette/stub files with 3 trimmed, loudness-normalized acoustic cue WAVs (`cues/bell_deep.wav`, `cues/chime_soft.wav`, `cues/pulse_soft.wav`) and 2 seamless crossfaded ambient MP3 loops (`ambient/tanpura_drone.mp3`, `ambient/ambient_drone.mp3`), while moving all 21 English dry voice prompts into `voice/en/` so additional languages (`hi/`, `sa/`, etc.) can be added without duplicating bells or ambient beds.
* **Acoustic Mix & Zero System Beeps**: Removed Android `ToneGenerator.TONE_PROP_BEEP`; enforced channel volume hierarchy (`Voice 100%`, `Bells 55%`, `Pulse 30%`, `Ambient Drone 24%`), subtle pitch-shifted phase chimes (`Puraka 1.06x`, `Hold 1.00x`, `Rechaka 0.90x`, `Bahya 0.86x`), rhythmic pulses only for Kapalbhati/Bhastrika, and automatic Tanpura silencing during Bhramari.
* **Simplified UX Controls**: Replaced the 4-palette selector and per-step sound mixing with 4 independent global toggles (`Voice Cues`, `Timing Bells`, `Ambient Tanpura`, `Gentle Haptics`), a 1-tap `Voice & Bells / Bells Only / Silent` player toggle, inline `- 1m +` step duration controls in `EditCircuitScreen`, and removed redundant audio/opposite-circuit cards from `ExerciseConfigScreen` and `TodayScreen`.

## Trainer-Grade Drill Sync & 32-Cue English Voice Pack (`voice/en/`)
* **Imported 11 Additional Voice Cues**: Added `voice_lets_begin.wav`, `voice_round_rest.wav`, `voice_next_round.wav`, `voice_next_practice.wav`, `voice_exhale_empty.wav`, `voice_inhale_left.wav`, `voice_exhale_right.wav`, `voice_inhale_right.wav`, `voice_exhale_left.wav`, `voice_hum.wav`, and `voice_trataka_close.wav` into `android/app/src/main/assets/audio/voice/en/` (`32` total dry voice cues).
* **Synced Beat & Silent Holds/Rests**: `PracticePhaseFrame.emitBeatPulse` drives `pulse_soft.wav` strictly on active strokes (`Kapalbhati` exhalations and dedicated `Bhastrika` bellows rounds) and stays completely silent during all retentions (`BAHYA_KUMBHAKA` / `ANTAR_KUMBHAKA`), inhale/exhale releases, and `12s`/`15s` round-rest gaps (`voice_round_rest` → `voice_next_round`).
* **5-Second Opening Lead-In & Calm Exercise Gaps**: Pranayama and meditation circuits start with a 5-second settling lead-in (`bell_deep.wav` + `voice_lets_begin.wav`) and transition cleanly between steps with `voice_next_practice.wav` and zero countdown ticking.
* **Exercise-Specific Depth**: Wired directional nostril cues in Nadi Shodhana (`left`/`right`), voice fade-back after Round 2 in Bhramari/Ujjayi/Sheetali (`voice_hum` on Bhramari Rounds 1–2), 2-phase open→closed eye Trataka (`voice_trataka_close` at 60%), and 3-stage chime transitions for Antar Mouna.

## Structural Parameter Cleanup & Relevance Audit (Full User Customization Retained)
* **No Levels UI Added Yet**: Per owner direction, per-exercise level selectors were deferred so practitioners continue customizing parameters directly.
* **Eliminated Duration vs. Rounds Conflicts**: Cycle-driven practices (`nadi_shodhana`, `kapalbhati`, `ujjayi`, `bhramari`, `sheetali`, `bhastrika`, `trataka`) now compute exact `durationSeconds` from `PlayerEngine.recommendedDurationSeconds(...)` rather than letting users pick a contradictory minute duration. `ExerciseConfigScreen` displays a live synced duration summary for cycle-driven practices while keeping Duration pills for time-driven Dhyan (`breath_awareness`, `naam_jaap`, `yoga_nidra`, `antar_mouna`), and `EditCircuitScreen` adjusts rounds on cycle-driven steps cleanly.
* **Engine Completeness & Classical Accuracy**:
  - `Nadi Shodhana` now counts 1 classical full round as `Left → Right + Right → Left` (2 half-cycles) and completes cleanly at `totalRounds`; `Ujjayi` and `Sheetali/Sheetkari` now honor `totalRounds` completion as well.
  - `Kapalbhati` (`45 / 60 / 75 bpm`) and `Bhastrika` (`30 / 40 / 60 bpm`) support customizable stroke pace with exact millisecond beat intervals (`strokePulseJob`), keeping holds and rests silent.
  - `Bhastrika` mislabeled `"Rest Hold"` renamed to `"Hold In (Antar)"`; `Bhramari` `mudra` (`Ear Tragus / Shanmukhi / Jnana`) + adjustable hum length (`6–14s`) and `Sheetali / Sheetkari` technique cues are now wired directly into `PlayerEngine` and `CycleSequencer`.
  - Beginner-safe defaults applied (no premature retention on Nadi Shodhana `4:0:8`, Kapalbhati `0s` hold, Bhastrika `0s` hold & `40 bpm`).
  - Added customizable **Gaze/Rest Cycles** to `Trataka` (`30s–2m` open/closed × `1–6` cycles), customizable **Witness Depth** (`2 / 3 / 4` stages) to `Antar Mouna`, selectable **Chant Mode** (`3-Stage / Aloud / Whisper / Silent`) to `Naam Japa`, and anchor-tailored reminders to `Breath Awareness`.

## Player Controls Alignment, Back Navigation & Reliability Fixes
* **Single Centered Player Control Bar**: Removed the redundant top-right audio icon (which duplicated the bottom-left guidance mode pill) and removed the unlabeled bottom-right vibration/phone icon (which had no effect in Yoga Nidra/Breath Awareness and disappeared in circuits; Gentle Haptics remains controllable in Preferences). Aligned bottom controls in a `Box` with `Alignment.CenterStart`, `Alignment.Center`, and `Alignment.CenterEnd` so the Pause/Resume circle stays dead-center regardless of mode pill width.
* **Minimized Session Recovery & Clickable Notification**: Pressing Android Back on `PracticePlayerScreen` no longer strands background audio without a way back in — an `ActiveSessionMiniBar` appears directly above `QuietBottomBar` with 1-tap return to the player, Pause/Resume, and Close controls, `PracticePlaybackService` attaches a `PendingIntent` (`EXTRA_OPEN_PLAYER`) to reopen `PracticePlayerScreen` from the notification shade, and `PlayerUiState.launchNonce` guarantees starting a new circuit/practice always navigates into the player.
* **Audio, Pacing, and Reminder Reliability**: Preserved `trackPlayer` across `Silent` toggles using `pauseTrack()`/`resumeTrack()` + `stopCues()`, wired `onAudioFocusInterrupted` to pause active sessions on phone calls, fixed `skipCurrentStep()` / `skipPlayerTransition()` step activation, persisted manual `ProgressiveJapaEngine.selectStage()` taps across ticks, fixed 1-second phase countdown off-by-one and exercise-specific phase subtitles, propagated Preferences toggles to circuits/exercises, and backed `ReminderScheduler` with inexact `AlarmManager` + `ReminderReceiver` local notifications.





