# InstaFellow

An Android app built with Kotlin and Jetpack Compose (`com.insta.fellow`) that checks who you follow on Instagram that doesn't follow you back and lets you work through the list safely inside an embedded Chrome-style browser.

## Features

- Select one or multiple **Followers** and **Following** export files (`.json`, `.html`, or `.htm`) using Android's zero-permission Storage Access Framework picker.
- Supports both Instagram JSON username schemas (`value` and `title`) and HTML profile links, automatically ignoring reserved Instagram paths and deduplicating usernames.
- Displays non-followers with one-tap profile links, clipboard copy, manual removal, persistent local caching, and plain text export (`unfollows.txt`).
- **Unfollow Non-Followers** flow with an embedded mobile Chrome-style Instagram browser:
  - Persistent cookie login directly on Instagram's HTTPS pages with a **Log Out** button that wipes cookies, storage, cache, and history.
  - Human-paced loop (`Profile → Following → Search → Open profile → Unfollow → Verify → Back`) with character-by-character typing jitter, randomized 8–20s cooldowns, and a 25-unfollow session cap.
  - Handles single-step action sheets and two-step private-profile confirmation popups, verifying the profile flips back to *Follow* before removing accounts from your list.
  - Automatically skips and logs not-found, deleted, deactivated, or already-unfollowed accounts in the **Activity Log**.
  - Live **Pause / Resume**, **Skip**, and **Stop** controls, plus immediate auto-pause on verification or rate-limit prompts.

## Project Structure

- `app/src/main/java/com/insta/fellow/logic/FollowsLogic.kt` — JSON/HTML parsing, merging, and comparison logic.
- `app/src/main/java/com/insta/fellow/data/DiffCacheRepository.kt` — Local `SharedPreferences` cache for results and activity log.
- `app/src/main/java/com/insta/fellow/unfollow/` — Cookie auth helper, HTTPS host allowlist, DOM probe scripts, and human-paced unfollow state machine.
- `app/src/main/java/com/insta/fellow/ui/` — Compose screens, Chrome-style WebView screen, control sheet, activity log modal, and dark Material 3 theme.
- `app/src/test/java/com/insta/fellow/` — JVM unit tests for parsing, URL/cookie checks, JS escaping, and confirmation script behavior.

## Build & Release

```bash
./gradlew assembleDebug
./gradlew :app:testDebugUnitTest
```

Signed release builds are configured via GitHub Actions (`.github/workflows/build-release.yml`) using repository secrets:
`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD`.

## Notes

- Your exported files are parsed completely on-device and never uploaded.
- Automated unfollowing runs only while the in-app browser screen stays open and depends on Instagram's current mobile web layout.
- Not affiliated with Instagram or Meta.

## License

This project is licensed under the GNU General Public License v3.0 — see the [LICENSE](LICENSE) file for details.
