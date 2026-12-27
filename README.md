# SymPal

SymPal is an offline-first Android companion app for recording symptoms and doctor-ordered care between clinic visits. It creates a one-page, patient-reported brief for the next appointment. The app is intended to feel calm, clear, and supportive while making daily check-ins easy to complete and review.

The [product requirements document](sympal_product_requirements_document.md) describes the two diaries and the clinician brief.

## Start a diary

Open **More** and choose **Start a new diary**. Enter your name, choose whether you’re preparing for a visit or following a care plan, and pick your next visit date. The diary starts today by default. You can choose an earlier start date.

Tap **Next**. For a post-visit diary, enter your doctor's instructions in **Your care plan**. You can add medicines, activities and food restrictions manually or review suggestions from Groq. Set the first and last day for each instruction. Choose the same date twice for a single day.

Enter one daily question per line. **Customize questions for a date** replaces the usual questions on that day. After starting a post-visit diary, open **Plan** and tap **Reminders** to turn on dose reminders and set a daily check-in time. Android may delay delivery.

The last step asks what you are feeling, when it began, how often it happens and how strong it feels. You can describe it in your own words or browse examples by body area and feeling. **Add details for your doctor** lets you include triggers, remedies and a question for the visit. Tap **Start diary**. If you haven’t entered daily questions, you can review two suggestions. **Plan** lets you edit or tailor your questions later.

## Check in and review your diary

Tap **+ Check in** in the bottom bar from any tab in an active diary. Choose how strong your symptom feels, then tap **Save check-in**. Saving works offline.

For a post-visit diary, choose **Taken**, **Skipped** or **Later** for each dose. A skipped dose can include a reason. **Later** keeps the dose unlogged. Food guidance and planned activity appear alongside your medicines on **Today**. For longer care plans, tap **Food limits** or **Activities** to see all instructions in that group. Tap the item count at the top of **Today’s care** to see the full schedule.

The **Treatment map** shows a week at a glance. Tap **Full month** to browse earlier dates. Tap a past date to review an entry. Choose **Edit check-in** to correct it or **Add past entry** to fill in a missing day. Open **Brief** to review trends and share the PDF. Tap the name at the top of the screen to switch diaries.

Completing or archiving a diary pauses reminders and makes the entries read-only. Reopen it to resume editing. A new visit can have its own episode.

## Try the demo

Run the debug app in Android Studio. Aaron starts with nine days recorded. Tap **+**, choose headache severity and the two dose outcomes, then save. A typical entry should take 30–60 seconds. A skipped dose can include a reason. On **Today**, tap **Food limits (3)** to review sodium, sugar and purine limits, or **Activities (3)** to see light walking, stretching and breathing exercises.

In **More**, expand **Demo & testing tools**. **Log Mock Day 10 Check-In** fills the final day with sample data. **Reset Aaron’s demo** restores the nine-day example. The demo uses fixed dates and treats each recorded day as finished.

| Demo | Doses taken | Readiness |
| --- | --- | --- |
| Day 9 | 16/18 | 91% |
| Mock Day 10 | 18/20 | 100% |

Readiness counts five symptom details, one check-in per day and one record per scheduled dose across the episode. A reason for a skipped dose earns the same documentation credit as a taken dose. Adherence counts doses taken out of doses due.

## Optional Groq access

Use **Personal Groq key** to store a key on this device. Release builds use the personal key. For development, the debug build can also read `GROQ_API_KEY` from local.properties. Keep that file and any debug APK containing the key private.

The care parser sends entered doctor instructions to Groq after you choose **Send to Groq**. Tailored question suggestions send the symptom details and questions you entered after you choose **Send to Groq**. With a key configured, saving a check-in with answers or notes can also send symptom details, responses and recent observations to Groq to adapt the next day’s questions. **Generate & share PDF** uses a local summary. **Share PDF with Groq summary** asks before sending calculated totals and dated notes. Use sample data for testing.

## Local storage

The encrypted diary and personal key are tied to this app installation through Android Keystore. Clearing app storage or uninstalling deletes access to them. PDF exports are ordinary readable files in private cache, shared through temporary read grants. The app clears cached briefs older than one hour at startup. Copies saved by other apps follow their own storage settings.

Use **Test Notification Now** to check delivery and the scheduled test to exercise a one-time alarm. Android controls alert presentation and may delay scheduled delivery.

The project is planned for the E-Konsulta Christmas Hackathon 2026.
