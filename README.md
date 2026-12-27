# SymPal

SymPal is an offline-first Android companion app for recording symptoms and doctor-ordered care between clinic visits. Its planned output is a one-page, patient-reported brief for the next appointment. The app is intended to feel calm, clear, and supportive while making daily check-ins easy to complete and review.

The [product requirements document](sympal_product_requirements_document.md) describes the two diaries and the clinician brief. The current Android build includes the backend and a temporary test screen.

## Start a diary

Choose **Start a new diary**. Enter your name, choose whether you’re preparing for a visit or following a care plan, and pick your next visit date. The diary starts today by default. You can choose an earlier start date.

Tap **Next**. If the calendar opens, confirm the visit date to continue. For a post-visit diary, enter your doctor's instructions in **Your care plan**. You can add medicines, activities and food restrictions manually or review suggestions from Groq. Set the first and last day for each instruction. Choose the same date twice for a single day.

Enter one daily question per line. **Customize questions for a date** replaces the usual questions on that day. **Reminders** enables the medication schedule and a daily check-in time. Android may delay delivery.

The last step asks what you are feeling, when it began, how often it happens and how strong it feels. You can describe it in your own words or browse examples by body area and feeling. **Add details for your doctor** lets you include triggers, remedies and a question for the visit. Tap **Start diary** to review two short daily questions tailored to those details. You can use local questions or choose Groq suggestions when a key is available. **Plan** lets you edit or tailor the questions later. **Today** contains check-ins and diary switching. **More** contains PDF export, diary management and demo tools.

The large **+** above the bottom tabs opens the current day's check-in. Choose a severity and tap the outcomes for doses taken or skipped. **Later** keeps a dose unlogged. Daily questions accept a quick Yes/No choice or a short answer; their dated responses contribute to the clinician brief. Notes are optional. Saving works offline. The **Today** tab shows food guidance and planned activity as reminders for post-visit diaries. **Set daily alert** opens a time picker for a daily notification. Use **History and earlier dates** to review or correct a day.

Completing or archiving a diary pauses reminders and makes the entries read-only. Reopen it to resume editing. A new visit can have its own episode.

## Try the demo

Run the debug app in Android Studio. Marco starts with nine days recorded. Tap **+**, choose headache severity and the two dose outcomes, then save. A typical entry should take 30–60 seconds. A skipped dose can include a reason. The food and walking reminders appear on Today.

**Log Mock Day 10 Check-In** fills the final day with sample data. **Reset Marco Seed** restores the nine-day example. The demo uses fixed dates and treats each recorded day as finished.

| Demo | Doses taken | Readiness |
| --- | --- | --- |
| Day 9 | 16/18 | 91% |
| Mock Day 10 | 18/20 | 100% |

Readiness counts five symptom details, one check-in per day and one record per scheduled dose across the episode. A reason for a skipped dose earns the same documentation credit as a taken dose. Adherence counts doses taken out of doses due.

## Optional Groq access

Use **Personal Groq key** to store a key on this device. Release builds use the personal key. For development, the debug build can also read `GROQ_API_KEY` from local.properties. Keep that file and any debug APK containing the key private.

The care parser sends entered doctor instructions to Groq after you choose **Send**. Tailored question suggestions send the symptom details and questions you entered after you choose **Suggest with Groq**. **Generate & share PDF** uses a local summary. **Share PDF with Groq summary** asks before sending calculated totals and dated notes. Use sample data for testing.

## Local storage

The encrypted diary and personal key are tied to this app installation through Android Keystore. Clearing app storage or uninstalling deletes access to them. PDF exports are ordinary readable files in private cache, shared through temporary read grants. The app clears cached briefs older than one hour at startup. Copies saved by other apps follow their own storage settings.

Use **Test Notification Now** to check delivery and the scheduled test to exercise a one-time alarm. Android controls alert presentation and may delay scheduled delivery.

The project is planned for the E-Konsulta Christmas Hackathon 2026.
