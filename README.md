# Sympal

**Sympal** is an offline-first Android companion app that helps patients record symptoms and doctor-ordered care between clinic visits, then compiles their history into a scannable, one-page A4 clinician brief (`Patient-Reported Regimen and Logs`) for the next appointment.

> **Disclaimer:** Sympal is a personal health-journaling companion—it does not diagnose, prescribe, or replace or override your doctor’s medical advice.

[![Download v1.0.0-beta.2 APK](https://img.shields.io/badge/Download-v1.0.0--beta.2%20APK-095D7E?style=for-the-badge)](https://github.com/aarndv/sympal/releases/tag/v1.0.0-beta.2)
[![All Releases](https://img.shields.io/badge/Releases-v1.0.0--beta.2-14967F?style=for-the-badge)](https://github.com/aarndv/sympal/releases)
[![License: MIT](https://img.shields.io/badge/License-MIT-074D59?style=for-the-badge)](LICENSE)

---

## Preview

<p align="center">
  <img src="docs/demo.gif" alt="Sympal walkthrough preview" width="280" />
</p>

## Screenshots

<p align="center">
  <img src="docs/screenshots/today.png" alt="Sympal Today screen" width="210" />
  &nbsp;
  <img src="docs/screenshots/checkin.png" alt="Sympal Daily Check-In sheet" width="210" />
  &nbsp;
  <img src="docs/screenshots/food_limits.png" alt="Sympal Food Limits examples" width="210" />
  &nbsp;
  <img src="docs/screenshots/brief.png" alt="Sympal Visit Brief screen" width="210" />
</p>

---

## How Sympal Works

### 1. Choose a Diary Mode
- **Before-Visit Diary:** Record baseline symptoms (what you feel, onset, frequency, severity 1–5, triggers, remedies tried) and questions for your upcoming consultation.
- **After-Visit Diary:** Track doctor-ordered medications, ongoing symptoms, and daily food and activity reminders—including everyday Filipino dish examples (such as *bagoong*, *tuyo*, and *patis* for sodium; *halo-halo* and 3-in-1 coffee for sugar; *dinuguan* and sardines for purines).
- **Seamless Transition:** Upgrade an active before-visit diary into an after-visit diary after your appointment while keeping your symptom history intact.

### 2. Fast Daily Check-Ins (30–60 Seconds)
- Tap **`+` Check in** from the bottom bar to log symptom severity (`1–5`), medication doses (`Taken`, `Skipped` with an optional reason, or `Later`), tailored daily questions, any new symptom, and an optional note.
- Check-ins work completely offline and can be reviewed or backdated from the **Treatment map**.

### 3. Honest Progress & Follow-Up Readiness
- **Treatment Map:** A bounded calendar view showing complete days, partial/skipped-with-reason days, and unlogged days at a glance—without punitive streaks.
- **Follow-Up Readiness:** Measures how complete your clinical record is for your next appointment, giving equal documentation credit for honest skipped-dose reasons.

### 4. One-Page A4 Clinician Brief
- Open the **Brief** tab to view your 10-day symptom severity trend and generate a native one-page A4 PDF (`Patient-Reported Regimen and Logs`) with an in-app preview before sharing or printing.

<p align="center">
  <img src="docs/sample_clinician_brief.jpg" alt="Sample one-page A4 clinician brief PDF" width="460" />
</p>

### 5. Optional AI Assistance (With Offline Fallbacks)
- Sympal runs completely offline by default. When an optional personal AI key is added in **More → Personal AI key**, Sympal can suggest draft care plans from pasted doctor instructions, tailor daily check-in questions (adapting next-day follow-ups based on your answers), and draft a short narrative summary for the clinician brief.
- Every AI suggestion is reviewed before saving, and deterministic local fallbacks apply whenever you are offline.

---

## Releases & Install

Browse all versions on the [GitHub Releases](https://github.com/aarndv/sympal/releases) page:

1. Download the latest **`Sympal-v1.0.0-beta.2.apk`** from [v1.0.0-beta.2](https://github.com/aarndv/sympal/releases/tag/v1.0.0-beta.2).
2. Open the APK on your Android device (Android 7.0 / API 24 or newer) and allow installation from your browser or files app if prompted.

## Build from Source

```bash
git clone https://github.com/aarndv/sympal.git
cd sympal
./gradlew assembleDebug
```

- **Local Storage & Privacy:** All diary entries are stored locally in an encrypted SQLite database (`SQLCipher`) protected by Android Keystore. No cloud account or login is required.
- **Built With:** Kotlin, Jetpack Compose (Material 3), SQLCipher, `kizitonwose` Calendar, Vico Charts, and Android `PdfDocument`.

## License

Licensed under the [MIT License](LICENSE).
