# Product Requirements Document (PRD): SymPal

**Event:** E-Konsulta Christmas Hackathon '26

**Team:** Aaron Dale Verceles & Micah Gabriel Ochoa

**Demo Day:** December 29, 2026, 9:00 AM PHT

**Platform:** Native Android (Android Studio, Kotlin, Jetpack Compose, SQLite)

## 1. Product Overview & Guardrails

### 1.1 Purpose

**SymPal** is an offline-first native Android companion app that helps patients record symptoms, medication adherence, optional light exercise, and doctor-ordered food restrictions between clinic visits. It compiles those honest records into a scannable, one-page A4 clinician brief (`Patient-Reported Regimen and Logs`) for the next appointment.

### 1.2 Core Philosophy

* **Pre-Check-Up Diary:** Captures baseline symptom attributes (onset, frequency, severity 1–5, triggers, remedies tried) before a first consultation. No medication tracker, no unsolicited reminders.

* **Post-Check-Up Diary:** Tracks doctor-ordered medications, optional light activity (simple toggle), ongoing symptoms, and exception-based food restrictions mapped to everyday Filipino dishes (e.g., *bagoong*, *tuyo*, *patis* for sodium; *halo-halo*, 3-in-1 coffee for sugar; *sisig*, *crispy pata* for saturated fat; *dinuguan*, sardines for purines).

* **Honest Progress (No Streaks):** Replaces consecutive-day streaks with a bounded **Treatment Map** calendar grid (taken, skipped with reason, unlogged) and a **Follow-Up Readiness** bar that rewards honest clinical context—including skipped doses with logged reasons.

### 1.3 Explicit Non-Goals (Out of Scope)

* No self-diagnosis, symptom screening trees, or open-ended AI medical chat.

* No unsolicited lifestyle nudges (hydration reminders, late-night alerts).

* No punitive streaks, badges, or celebratory confetti animations.

* No prescription photo OCR or Messenger webhooks.

* No cloud accounts, authentication, or multi-device syncing.

## 2. Shared Data Contract (Lock First Before Splitting)

Both tracks develop against the exact same Kotlin data classes and SQLite/Room entities so integration on Sunday evening is plug-and-play.

| Entity | Fields | 
| ----- | ----- | 
| **`Episode`** | `id`, `patientName`, `mode` (`PRE_VISIT` | `POST_VISIT`), `targetVisitDate`, `visitQuestions`, `createdAt` | 
| **`SymptomProfile`** | `id`, `episodeId`, `symptomName`, `onsetDate`, `typicalFrequency`, `knownTriggers` | 
| **`CareDirective`** | `id`, `episodeId`, `category` (`MEDICATION` | `FOOD_RESTRICTION` | `EXERCISE`), `label`, `scheduleTime`, `polarity` (`PERFORM` | `AVOID`), `foodCatalogKey` (nullable), `provenance` (`PATIENT_REPORTED`) | 
| **`DailyLog`** | `id`, `episodeId`, `logDate`, `symptomSeverity` (1–5), `symptomDelta` (`BETTER` | `UNCHANGED` | `WORSE`), `anomalyNote` (nullable String) | 
| **`DirectiveLog`** | `id`, `dailyLogId`, `directiveId`, `status` (`TAKEN` | `SKIPPED` | `LOGGED_EXCEPTION` | `DONE` | `UNLOGGED`), `skipReasonChip` (nullable), `exceptionDishTag` (nullable) | 
| **`FoodRestrictionCatalog`** | Bundled `res/raw/food_restrictions.json` mapping 5–6 outpatient restriction categories to common Filipino dishes | 

## 3. Track A: Backend, Data, AI & Logic

*Note: To verify backend features quickly without waiting on UI polish, Track A builds against a **barebones, unstyled structural template** (plain `Column`/`Row`, default `Text`, basic `Button`, raw `OutlinedTextField`—zero custom colors, zero theming, zero animations).*

### Slice A1: Local Database & Seed Data

* \[ \] **Step 1:** Set up Room (or `SQLiteOpenHelper`) with DAOs/queries for all 5 core tables (`Episode`, `SymptomProfile`, `CareDirective`, `DailyLog`, `DirectiveLog`).

* \[ \] **Step 2:** Bundle `res/raw/food_restrictions.json` and write a loader utility using `org.json` or `kotlinx.serialization`.

* \[ \] **Step 3:** Create a deterministic **Seed Data Manager** that populates a 10-day demo episode for **Marco** up through Day 9 (including realistic missed evening doses with reasons and 1–2 food exceptions).

* \[ \] **Step 4:** Add a `resetDemoState()` function wired to a plain debug button so Demo Day starts cleanly at Day 9.

### Slice A2: Deterministic Calculations & State Engine

* \[ \] **Step 1:** Write pure Kotlin calculator functions for:

  * **Adherence Rate:** `(TAKEN / totalDueDoses)` excluding unlogged future days.

  * **Follow-Up Readiness Score (0–100%):** Increments when daily logs, symptom attributes, or honest `SKIPPED` reasons are recorded. Never resets on a missed day.

  * **Bounded Treatment Map Grid:** Maps each day in the episode to a single status enum (`COMPLETE`, `PARTIAL_OR_SKIPPED_WITH_REASON`, `UNLOGGED`).

* \[ \] **Step 2:** Expose reactive `StateFlow` objects via a `SymPalViewModel` so any UI (barebones or styled) can observe changes immediately.

### Slice A3: Groq API Integration & Guardrails

* \[ \] **Step 1:** Configure `BuildConfig.GROQ_API_KEY` loaded from `local.properties` (excluded from Git).

* \[ \] **Step 2:** Build `GroqClient` using `OkHttp` (or `HttpURLConnection`) on `Dispatchers.IO` targeting Groq's OpenAI-compatible chat completions endpoint with JSON mode enabled.

* \[ \] **Step 3:** Implement **Role 1 (Post-Check-Up Parser):** System prompt converts raw doctor notes/patient text into structured JSON containing draft `CareDirective` items (linked to `foodCatalogKey`) and 2–3 bounded, non-diagnostic daily follow-up questions.

* \[ \] **Step 4:** Implement **Role 2 (Clinician Brief Synthesizer):** Passes deterministic Kotlin numbers + dated `anomalyNote` strings to Groq to populate the narrative summary slot of the brief. Keep all math out of the prompt.

* \[ \] **Step 5:** Build a **Deterministic Offline Fallback** that returns clean template strings if the network fails, times out, or hits a rate limit during Demo Day.

### Slice A4: Local Notifications & Scheduling

* \[ \] **Step 1:** Register Android API 26+ notification channels (`medication_reminders`, `daily_checkin`).

* \[ \] **Step 2:** Handle Android 13+ (`POST_NOTIFICATIONS`) runtime permission check safely.

* \[ \] **Step 3:** Wire `WorkManager` / `AlarmManager` to trigger a local heads-up notification via `NotificationCompat.Builder`, plus a plain "Test Notification Now" button for Demo Day verification.

### Slice A5: One-Page A4 PDF Export

* \[ \] **Step 1:** Implement `BriefPdfGenerator` using Android's native `PdfDocument` API formatted to A4 portrait dimensions (`595 x 842` points).

* \[ \] **Step 2:** Render deterministic sections: Episode Header, **"Patient-Reported Regimen and Logs"** stamp, Adherence Totals, Bounded Grid Snapshot, Symptom Trajectory values, Food Exceptions, and Groq-drafted Narrative Summary.

* \[ \] **Step 3:** Configure `FileProvider` in `AndroidManifest.xml` and expose an `Intent.ACTION_SEND` / `PrintManager` launcher.

### Slice A6: Barebones Backend Verification Shell

* \[ \] **Step 1:** Create a single unstyled `DebugTestScreen` containing only plain buttons and raw text dumps to test:

  1. Reset Marco Seed (Day 9)

  2. Test Groq Post-Visit Parse (raw text box -> JSON dump)

  3. Log Mock Day 10 Check-In (updates raw readiness % and counts)

  4. Trigger Local Notification

  5. Generate & Share PDF

## 4. Track B: UI Essence

SymPal's interface feels calm, warm, and clinically trustworthy—using generous whitespace, soft rounded cards, and gentle, non-judgmental colors to make daily health logging feel effortless and serious rather than loud or gamified. Every interaction stays light and tap-driven, turning brief under-one-minute check-ins and honest missed-dose notes into a clear, reassuring visual record built for the next doctor's visit.

## 5. Integration & Demo Day Milestones

| Milestone | Target Window | Acceptance Criteria | 
| ----- | ----- | ----- | 
| **Contract Lock** | Dec 26 (Night) | Kotlin entities, `food_restrictions.json`, and Marco's 9-day seed structure committed to repo. | 
| **Parallel Build** | Dec 27 (Day) | Track A passes all steps in `DebugTestScreen`; Track B completes the styled interface using mock state data. | 
| **Integration Hookup** | Dec 27 (Night) | Swap Track B's mock data for Track A's `SymPalViewModel`. Logging Day 10 updates calendar dots, readiness bar, chart, and exported PDF. | 
| **Hardening & Freeze** | Dec 28 (4:00 PM) | Notification trigger verified on device/emulator. Offline Groq fallback tested. Backup screen recording saved. | 
| **Demo Day** | Dec 29 (9:00 AM) | Reset Marco to Day 9, run the 7-minute Google Meet pitch & live walkthrough. | 