# Daymark — Codex implementation brief

Repository: https://github.com/albynbabu97/daymark

## Goal
Build Daymark as an Android-only, native Kotlin / Jetpack Compose offline-first app for personal recurring reminders, habit completion, adherence analytics, and manual streaks. Follow the full previously supplied Daymark specification, including the recurrence engine, Room storage, notification actions, optional private Google Drive appDataFolder backups, and streak rules.

## Visual reference
The user supplied a screenshot of an elegant dark productivity dashboard: nearly black canvas, spacious compact typography, floating top greeting, 7-day calendar row, an asymmetric grid of rounded translucent cards, amber/orange task card, violet next-reminder card, emerald progress card, a deep-black consistency card with vivid orange contribution heatmap, and an unobtrusive floating dock. This is the primary UI direction. Do not use the screenshot as an image asset or reproduce its branded elements; create an original native design based on these properties.

### Design details
- Default to true-black/charcoal theme with delicately blurred-looking coloured gradients within cards (implement with native Compose brushes/draw scopes; maintain readability).
- Respect system font scaling, touch targets, contrast, TalkBack, reduce-motion settings, Android gesture insets.
- Today screen: friendly neutral greeting, tappable week strip, asymmetric task / next reminder / today completion cards, consistency metric and 16-week heatmap.
- Maintain cohesive dashboard styling throughout Habits, Streaks, Calendar, Insights, Settings.
- Alternative light theme and Material You dynamic palette may be enabled but should not dilute the bespoke default theme.
- Use an original icon and visual identity for Daymark.

## Release automation contract
Existing workflow at .github/workflows/android.yml has already been committed. Preserve and adapt it rather than replacing it blindly.
- Android build workflow: pull requests and pushes to main run unit tests and assembleDebug; upload debug APK as a GitHub Actions artifact.
- Tag v* triggers test/build and GitHub Release publishing of the APK.
- GitHub Release assets should remain installable on Android. Current pipeline produces a **debug-signed** APK (fine for early personal testing). For stable releases implement reproducible, securely signed release APKs using repository secrets: DAYMARK_KEYSTORE_BASE64, DAYMARK_KEYSTORE_PASSWORD, DAYMARK_KEY_ALIAS, DAYMARK_KEY_PASSWORD; never commit signing material. Keep a debug fallback only when explicitly designated prerelease.
- Preserve the release signing key and applicationId across upgrades, or Android won't be able to update the installed app.
- Use versionName from Git tags and monotonically increasing versionCode.
- Avoid duplicate releases and handle reruns appropriately. Build first, publish only on success; never release a failing build.
- Configure workflow permissions minimally; prefer pinned action SHAs for supply-chain security.
- Ensure app module name is app and Gradle wrapper is committed to match CI, or update workflow based on real structure.
- Add README instructions for pushing tags and installing/upgrading from GitHub Releases.
- Don't create tags/releases until the project builds and tests pass.

## Implementation priority
1. Android project + Gradle wrapper + themed design system + usable Today dashboard
2. Database + recurrence scheduling + reminder actions + tests
3. Streak tracking + analytics + calendar
4. Optional local/Google Drive backup + privacy lock + home widgets
5. Signed production releases

Provide a functioning installable APK, not mock-only screens, and update implementation plan as features land.
