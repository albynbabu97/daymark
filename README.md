# Daymark

Offline-first habits and reminders for Android 8 and up. Kotlin, Material 3, Compose and Room. No server is required.

![Today, Insights and Calendar with sample check-ins](docs/daymark.png)

## Install and update

Open [Releases](https://github.com/albynbabu97/daymark/releases) on Android. Choose a stable version, download the Daymark APK, open it and allow installations from that browser or file manager when Android asks. You can turn this permission off after installation. For upgrades, install the newer stable APK over the existing one. Keep the same signing key and package ID (`dev.daymark`). Back up before updating. Uninstalling erases local data.

## Daymark 2.2

### Getting updates

Install the signed 2.2 APK over your existing stable version once. From then on, Daymark checks the public GitHub Releases endpoint when Home opens, at most once per day after a successful check. Turn off **Check GitHub daily** or use **Check for updates** in Settings. Checks send no habit data or backups. GitHub receives a normal network request, including your IP address.

Tap Update and allow **Install unknown apps** for Daymark if Android asks. Daymark downloads the APK from this repository into its private cache. It checks the package name, version, higher build number and signing certificate against the installed app. Android asks for final installation approval. You can revoke install access afterward. Updates require the stable package and the same signing key. Changing the GitHub repository or APK naming convention requires updating the checker.

### Personalized reminders

Under **Settings → Reminders → Customize reminders**, use `Hi {name}, time for {habits}! 🌞` or include `{time}` for the scheduled time. Set your greeting name under Personal touches. Clear the template for rotating messages. Simultaneous habits appear in one notification. Tap to check them in separately. Biometric protection hides details by default. You can opt into visible messages in the editor, which exposes reminder details to anyone who can see your notifications.

**Test alarm in 1 minute** schedules a wake-up alarm and an independent backup job. Leave Daymark without force-stopping it. Return to Settings → Reminders to see which ran first and when. The instant test only checks notification posting. Android can delay both paths. If delivery is late, allow precise alarms and check Battery under Android’s app settings for Daymark.

**Insights → Consistency → Yearly totals** shows the last 365 days. Use Earlier to browse calendar years. Skipped and future days do not count.

**Settings → Full changelog** below the update controls lists changes by release offline. CI regenerates the bundled history from Git tags and commit subjects. Run `python3 scripts/changelog.py` from a full checkout before packaging locally.

### Quick check-in

![Quick check-in in light and dark themes](docs/quick.png)

When you open Daymark on Today, Quick check-in shows today's outstanding timed entries that are due and any untimed habits. It waits until you unlock Daymark if biometric protection is on. The automatic prompt excludes future reminders and previous dates. Tap **Check in** just below the Today greeting to browse all remaining cards, including read-only previews of later reminders.

- Swipe left or right, tap the edge of a neighboring card, or use the arrows to browse without recording anything. **View all** opens the pending list and highlights the current card. Tap any row to jump to that check-in.
- **Mark done** completes one check-in, including its full target. **Mark missed** records a miss for that check-in.
- **Skip day** excuses all slots for that habit today and preserves your streak. It is unavailable once you have logged progress on that habit today.
- **Undo** returns to the affected card and restores the previous entry, including partial progress. After the final card, you have a few seconds to undo before returning to Today.
- **Later**, **Go to Today** and Back leave pending cards unchanged. The automatic prompt waits for a new due item. Updating Daymark resets this dismissal for pending check-ins and respects the Settings toggle.
- Turn the feature off under **Settings → Personal touches → Quick check-in**.

### Goals and routines

![Morning, afternoon, evening and night greeting samples](docs/greetings.png)

- In the editor, expand **Goals, routine & icon**. Choose a target per check-in, unit and emoji. Tap **Set amount** to enter an exact total, use the + and − controls, or check the box to complete the entire target. The notification and quick widget also complete the entire check-in.
- For flexible schedules, set **Days per week** from 1 to 7 with a daily schedule and at most one alert. A week runs Monday through Sunday. The remaining dates become rest days after reaching the goal. Misses count when there are too few remaining dates. Streaks count completed days.
- Today groups habits by alert time unless you choose a routine. Use the up arrow in Habits to move a row up. Swipe an open item right to complete or left after its alert time to snooze ten minutes. Enable repeat alerts per habit for 30-minute reminders until check-in or midnight. Android may delay these in battery-saving modes.
- In Today or Calendar, select a date and tap **Skip day** on a habit before logging progress. All its check-ins for that date are excused. The streak stays intact, and reminders resume on the next scheduled date. Tap **Undo skip** on the same date to restore the schedule.
- **Pause from today** and save to suspend a habit. Resume in the same editor. Paused dates stay out of the schedule. On a missed date in Calendar, **Freeze streak** preserves the run without adding a day or marking the item complete. Freezes are reversible and don't increase adherence.
- Settings lets you change your greeting name and check-in haptics. The sky follows device time without location or weather access.

### Progress and care

- Back returns to Today from another tab or date. On Today, press Back twice within two seconds to exit. With a timer or When device locks selected, this backgrounds Daymark and follows the same lock policy as switching apps.
- Open Streaks → Milestones → View all and select a milestone to see eligible streaks. Share milestones at 7, 14, 21, 30, 50, 100 and 365 days. Perfect-week and perfect-month badges reflect the last full calendar periods. Choose Daylight, Midnight or Gold for award images.
- Insights compares the last seven days with the previous seven. Expand Monthly trends for 30-day comparisons or open Usage history for individual entries. Select a habit in Weekly report to filter the report and consistency heatmap. Check-in time analysis uses recorded completion timestamps. Backdated and legacy completions have no recorded time.
- For skincare, enter your product, routine and comma-separated steps. For supplements, record dosage in the instructions and choose meal timing. Each completed slot consumes **one use**, regardless of the numeric target. Edit Uses left when restocking. The default refill threshold is three uses. Expiry alerts cover the final week and expiry date. Enable notifications for these alerts.
- Usage history shows up to ten recent logged uses from the last 30 days. Same-day supplement warnings are based on existing entries for that habit. They cannot determine a safe dose.
- The Room migration preserves version 1 records. JSON and Drive restore accept both the old and new formats. Make a backup before upgrading. Older app versions cannot read the new format.

## Daily use

- Tap + to create a habit. Choose a category and add product steps or dosage notes. Use 24-hour alert times separated by commas. Each time has its own check-in. Empty times give one untimed check-in.
- Choose once, every 1–99 days, selected weekdays every 1–99 Monday-based weeks, or every 1–99 months. Monthly dates clamp to the last day of shorter months. The start and optional end dates are inclusive.
- Allow notifications. Done, Missed and 10-minute snooze work from notifications. Under Settings → Reminders, check the next scheduled time, open Android notification settings and send a test notification. On Android 12 or later, allow precise alarms for better timing. Without access Daymark falls back to inexact alarms. Android power management can delay delivery, especially in idle mode. Open Daymark again after a force stop or after revoking alarm access to restore scheduling. Snoozes expire at midnight. Do not rely on this app for time-critical medical alerts.
- Tap a name to edit. Changing dates or times recalculates the schedule and only matching historical check-ins count. Archiving stops scheduling from today. Resuming reinstates the original schedule including the archived period.
- Unfinished tasks become missed at local midnight. Open Calendar to correct earlier dates. A habit streak counts fully completed scheduled days. Rest days and an unfinished current day preserve the run. A missed day breaks it. Manual streaks count elapsed calendar days since the chosen date. Reset preserves the best duration.
- Insights compares completed check-ins with all scheduled opportunities through today, including pending items. The heatmap covers the current week and 15 prior weeks. Tap a missed date in Insights to review it.
- Add the Daymark widget from the launcher. Biometric lock hides notification details and guards the UI after leaving. It requires enrolled biometrics. Keep your enrollment available. The lock does not encrypt the database or exports.

## Share a streak

![Compact Streaks in both themes](docs/streaks.png)

Streaks opens on your longest active run. Select any entry in **My streaks** to see its mountain trail and next target. Milestone badges reflect your personal bests across all streaks. Use **+ New** to start a manual streak and its pencil to edit, reset or delete it.

Tap the share icon on the featured streak after at least one day. Pick **Post** (1080 × 1350) or **Story** (1080 × 1920). The preview follows your theme and hides the streak name unless you enable it. Tap **Share image** to choose an app in Android’s share sheet. Daymark creates the PNG on your device and grants read access to that file. It removes files older than a day the next time you share.
![Streaks, milestones, weekly report and usage history](docs/reports.png)


![Sample light post and dark story](docs/awards.png)

## Appearance and widgets

![Habit rows in both themes, missed check-ins and Settings](docs/themes.png)

Screenshots and screen recording are available even with biometric lock enabled. On Android 13 and newer, Daymark hides the recent-apps thumbnail when biometric lock is enabled. Older versions may show an app preview.

Enable biometric lock under Settings → Privacy, then choose Auto-lock. Daymark locks immediately by default. Choose 1, 5 or 15 minutes to allow short trips away, or When device locks to keep the session open while switching apps. The session survives activity recreation in the same process. Timed locks count from the first interruption, including screen-off time. Immediate and When device locks both protect the app on screen-off. All modes require a new unlock if Android terminates the process. The lock screen uses your chosen theme and keeps your routines hidden until Android confirms your identity.

![Daymark lock screen in dark and light modes](docs/lock-screen.png)

Tab changes, habit saves and schedule controls use short transitions that follow the Android animator duration scale. Swipe a sheet down or use its close button to dismiss it. Choose Light (default) or Dark in Settings → Appearance. The choice is saved on the device and applies to the app and widgets.

Long-press the Android home screen, choose Widgets and look for Daymark. The original four 3×2 widgets remain available. Each has a compact companion with a separate picker preview. Sizes are width × height in launcher cells. Older Android versions and custom launchers may round the dimensions to their grids.

| Compact widget | Size | Home screen action |
| --- | --- | --- |
| Today | 1×1 | View today's percentage in a progress ring. Tap to open Today. |
| Streak fire | 1×1 | Shows the longest current streak across active habits and manual streaks. Tap the flame to open Streaks. Private mode hides the number. |
| Streak | 1×2 | Check the longest active streak in days. Tap to open Streaks. |
| Check-in | 2×1 | See the next item and time. Tap the check mark to complete it. |
| Week | 2×2 | See seven daily bars and the weekly completion rate. Tap for Insights. |

The larger widgets use bigger type. Text adapts to the space provided by the launcher.

- **Today** shows completed, open and missed check-ins.
- **Quick Check-in** shows the earliest unfinished timed item today, followed by untimed items. Tap the check mark to record it. To undo, open Today and clear the check mark.
- **Longest Streak** compares current active habit streaks and manual counters. Tap to open Streaks.
- **Last 7 Days** shows adherence, completions and misses through today. Tap to open Insights.

Widgets refresh after edits, check-ins and theme changes. Android schedules periodic updates and may delay them during power saving. The picker uses sample data. If your launcher caches an earlier icon preview, remove the old widget and add it again after opening the updated app.

With biometric lock enabled, choose Settings → Home screen widgets.

- **Summary** (default) displays totals and streak lengths. Habit names and direct check-ins stay hidden.
- **Full** shows names and allows anyone who can access your home screen to mark a habit done without unlocking Daymark. The app and notifications remain protected.
- **Private** displays only shortcuts, with no progress or names.

## Backups

Settings exports plain JSON via the Android file picker or creates a snapshot in private Google Drive app data. Restore replaces habits, counters and marks transactionally. Privacy settings stay device-local. Keep exports in trusted storage. Drive backup is manual and restores the newest snapshot. Older snapshots remain in Drive until cleared.

To enable Drive, create a Google Cloud project, enable Google Drive API, configure the OAuth consent screen and register the `https://www.googleapis.com/auth/drive.appdata` scope. Add your Google account as a test user during testing. Register an Android OAuth client for `dev.daymark` with the stable signing certificate SHA-1 from `keytool -list -v -keystore daymark.jks -alias daymark`. Register a separate client for `dev.daymark.debug` and its signing fingerprint if testing locally. No client secret belongs in the APK. Use a device with Google Play services and approve access at first backup. Publish the OAuth app when ready for other accounts.

## Build and test

Use JDK 17, Android SDK platform 35 and build tools 34.0.0. Set ANDROID_HOME or sdk.dir in local.properties. Run the checked-in Gradle wrapper.

```sh
./gradlew testDebugUnitTest assembleDebug assembleRelease
```

The debug APK is in app/build/outputs/apk/debug. Production builds are unsigned until the release job. Main pushes and PRs run tests, assemble debug and retain the artifact for 14 days. See [Actions](https://github.com/albynbabu97/daymark/actions/workflows/android.yml).

## Configure production signing once

For the first v1.0.0 release only, if you have no existing key, use Bash with JDK 17, OpenSSL and GitHub CLI on your trusted machine. Run `gh auth login` with an account that can manage repository secrets, then `bash scripts/first-release.sh` from the main checkout. It creates a permanent key and password under ~/daymark-signing, sets the four secrets, and reruns the tagged workflow. Keep a secure offline backup of that directory. If setup stops after generating the key, reuse it with the manual steps below. The alias is daymark and both passwords are in the password file.

Use a trusted machine and an encrypted directory outside the checkout. Keep an offline copy of the key, alias and passwords in secure storage. Losing the key prevents in-place updates. Reuse an existing signing key if you already distributed Daymark.

```sh
umask 077
keytool -genkeypair -storetype JKS -keystore daymark.jks -alias daymark \
  -keyalg RSA -keysize 4096 -validity 36500
gh auth login
repo=albynbabu97/daymark
base64 < daymark.jks | tr -d '\n' | gh secret set DAYMARK_KEYSTORE_BASE64 -R "$repo"
gh secret set DAYMARK_KEYSTORE_PASSWORD -R "$repo"
gh secret set DAYMARK_KEY_ALIAS -R "$repo"
gh secret set DAYMARK_KEY_PASSWORD -R "$repo"
```

Enter the store password, alias (daymark) and private key password at the corresponding prompts. Alternatively use Settings → Secrets and variables → Actions → Repository secrets. Never commit the key or base64. Restrict tag creation to trusted maintainers using a repository ruleset for v*. Review workflow changes before tagging.

## Publish

After tests pass, from a clean main checkout at the intended commit, use a fresh numeric version.

```sh
git tag v1.0.0
git push origin v1.0.0
```

The tag minus v becomes versionName. The workflow run number supplies versionCode. Keep this workflow's run history and publish in order. A stable release requires all four secrets. The release job aligns, signs and verifies the APK before publishing. If setup fails, correct the secrets and rerun failed jobs for the same tag. Reruns preserve an existing asset. Use a new tag for any changed binary. Only an explicit -debug suffix designates a debug prerelease. Debug installations use a separate ID and temporary runner keys. Transfer data via JSON between debug and stable.

## Verification plan

An Android 14 Robolectric test creates and completes a habit and opens Streaks. JVM tests cover recurrence boundaries, leap months, multiple slots, missed days and adherence. Before distribution on a new device, test fresh install, check-in and undo, date correction, process restart, reboot scheduling, notification buttons, widget refresh, biometric reentry, backup round-trip and installation of a newer signed APK over the previous one.
