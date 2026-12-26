# SymPal

SymPal is an offline-first Android companion app for recording symptoms and doctor-ordered care between clinic visits. Its planned output is a one-page, patient-reported brief for the next appointment. The app is intended to feel calm, clear, and supportive while making daily check-ins easy to complete and review.

The [product requirements document](sympal_product_requirements_document.md) describes the two diaries and the clinician brief. The current Android build includes the backend and a temporary test screen.

## Try the demo

Run the debug app in Android Studio. Marco starts with nine days recorded. Open **Daily check-in**, choose headache severity and the two dose outcomes, then save. A typical entry should take 30–60 seconds. A skipped dose can include a reason. Activity, food exceptions and notes are optional.

**Log Mock Day 10 Check-In** fills the final day with sample data. **Reset Marco Seed** restores the nine-day example. The demo uses fixed dates and treats each recorded day as finished.

| Demo | Doses taken | Readiness |
| --- | --- | --- |
| Day 9 | 16/18 | 91% |
| Mock Day 10 | 18/20 | 100% |

Readiness counts five symptom details, one check-in per day and one record per scheduled dose across the episode. A reason for a skipped dose earns the same documentation credit as a taken dose. Adherence counts doses taken out of doses due.

## Optional Groq access

Add `GROQ_API_KEY=your_key_here` to the project's local.properties file and rebuild the debug app. Keep this file and any debug APK containing your key private. Use sample data. The parser sends the entered notes to Groq, and PDF generation sends calculated totals and dated notes. Offline mode provides review questions and a local summary. Parsed drafts are for review.

Use **Test Notification Now** to check delivery and the scheduled test to exercise a one-time alarm. Android controls alert presentation and may delay scheduled delivery.

The project is planned for the E-Konsulta Christmas Hackathon 2026.
