<div align="center">
  <img src="assets/readme/logo.png" alt="Zhiyu app icon" width="100" />
  <h1>Zhiyu</h1>
</div>

<div align="center">

[简体中文](README.md) | English

An Android app for monitoring AI usage and account balances across multiple platforms. Track your quotas in the app, home screen widgets, and persistent notifications.

[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com) [![Kotlin](https://img.shields.io/badge/Kotlin-2.1.0-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org) [![Compose](https://img.shields.io/badge/UI-Jetpack_Compose-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose) [![License: MIT](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE) [![GitHub Release](https://img.shields.io/github/v/release/Vectorking-50kg/Zhiyu?label=Release&logo=github)](https://github.com/Vectorking-50kg/Zhiyu/releases/latest)

</div>

<div align="center">
  <img src="assets/readme/screenshots/blank.png"
       width="160" alt="Getting started with no accounts">
  <img src="assets/readme/screenshots/home.png"
       width="160" alt="Usage overview">
  <img src="assets/readme/screenshots/detail.png"
       width="160" alt="Account usage details">
  <img src="assets/readme/screenshots/account.png"
       width="160" alt="Account management">
  <img src="assets/readme/screenshots/account-setting.png"
       width="160" alt="Account settings">
</div>

## Disclaimer

Zhiyu is an independent third-party project and is not affiliated with or endorsed by any of the supported platforms.

## Download

Get the latest APK from [GitHub Releases](https://github.com/Vectorking-50kg/Zhiyu/releases).

- **Requirements:** Android 8.0 (API 26) or later.

Use **设置 → 检查更新** (Settings → Check for updates) to view the latest stable GitHub release and its notes, then download and install the APK. Downloads continue in the background. On the first update, allow Zhiyu to install apps when Android prompts; installation continues after authorization. The downloaded file, version, and signing certificate are checked before installation.

## Features

- **Multiple platforms and accounts:** View subscription quotas and account balances in one place, filter by account type, and compare usage against elapsed time with two overlapping progress bars.
- **Individual account controls:** Add, search, and rename accounts. Configure overview visibility, background monitoring, alerts, and persistent notifications separately for each account. Cached data is retained when monitoring is paused.
- **Notifications and home screen widgets:** Check usage without opening the app. Receive alerts when usage reaches 80% or 95%, a quota reset is detected, or a web login session expires.
- **Background refresh and error handling:** Choose a 15-, 30-, or 60-minute refresh interval. Network errors, rate limits, and expired sessions are handled separately, while the last valid data and its timestamp remain available after a failed refresh.
- **Two interface styles:** Switch between Material and Miuix, with light, dark, system, and pure-black modes, plus system dynamic colors and custom colors.
- **Local credentials and backups:** Store login credentials and API keys with encryption, and export or import account connections and settings as JSON files.

## Supported Platforms

| Platform | Connection method | Available information |
| --- | --- | --- |
| **ChatGPT** | Web login; optional device-code authorization | Codex-related five-hour and weekly limits, additional windows, Code Review, reset credits, renewal information, and extra credits |
| **Claude** | Web login; optional OAuth authorization | Five-hour and weekly limits, model-specific windows, Claude Design, and extra usage percentages |
| **Cursor** | Web login | Current billing-period usage, Auto usage, API usage, and plan information |
| **Antigravity (Google AI)** | In-app Google authorization; optional browser fallback | Five-hour and weekly quotas for the Gemini and "Claude and GPT" model groups, per-model quotas, reset times, and subscription name |
| **Devin** | In-app browser sign-in (Google or email) | Daily and weekly quotas, reset times, and extra-usage balance |
| **GitHub Copilot** | GitHub device-code authorization | AI credit or premium request allowances and reset times, chat and completion quotas, and additional spending and budget when available |
| **OpenCode Zen** | Web login | Account balance |
| **OpenCode Go** | API key from the OpenCode console | Five-hour, weekly, and monthly subscription usage and reset times |
| **MiniMax** | API key for the corresponding Token Plan | Five-hour and weekly limits, unlimited-quota indicators, and quota boosts |
| **AIHubMix** | API key (token) | Account balance, cumulative spending, and total request count |
| **DeepSeek** | API key | Available balance, promotional balance, and topped-up balance |

The information displayed depends on account permissions, subscription type, and the fields returned by each platform. This table describes the data the app can currently parse; not every account provides every metric.

Some integrations depend on internal interfaces or console pages available after web login. Changes made by a platform may require an app update.

## Getting Started

1. Open the app and tap **添加第一个账户** (Add your first account). You can also add more accounts from **账户** (Accounts).
2. Choose a platform and follow the connection instructions. See below for the Antigravity, Devin, and GitHub Copilot sign-in steps on Android.
3. Once the login or API key is validated, return to **概览** (Overview) to view quotas and balances. Tap **查看详情** (View details) to inspect individual usage windows and reset times.
4. In **账户** (Accounts), enable monitoring, alerts, and persistent notifications as needed. Use **设置** (Settings) to adjust appearance, refresh intervals, and global notification preferences.
5. To display usage on your home screen, add the Zhiyu widget through your launcher's widget picker.

OpenCode Go and Zen share an OpenCode group on the Accounts page. Go uses an API key belonging to an account with an active subscription and queries the official `GET https://opencode.ai/zen/go/v1/usage` endpoint. Zen displays the account balance separately. See the [official OpenCode Go documentation](https://opencode.ai/docs/go/) for subscription and API key setup, and the [official endpoint source](https://github.com/anomalyco/opencode/blob/dev/packages/console/app/src/routes/zen/go/v1/usage.ts) for response fields.

### Connect Antigravity (Google AI)

Choose Antigravity and sign in with the Google account used for Antigravity inside Zhiyu. The app intercepts the authorization callback and encrypts credentials only after account and quota validation, without a browser round trip. If Google blocks embedded sign-in, manually choose **改用浏览器** (Use browser); that fallback stays on the same phone and its callback expires after five minutes. Subsequent refreshes renew the access token automatically. No desktop token copying is required.

Paid accounts display explicit five-hour/weekly buckets for the Gemini and "Claude and GPT" model groups when available. The missing-Gemini fix adapts [QuotaBar's versioned summary request](https://github.com/tverma101/QuotaBar/blob/c54b4d8d59cf3d126913af97d955a56338051394/windows/docs/DECISIONS.md) to read the four shared windows directly, without a desktop CLI. An incomplete Gemini summary is not replaced with per-model availability. Free accounts or accounts without the summary endpoint retain the per-model fallback without guessing window durations. Plan names come from Google's response. These are Antigravity quotas, not all Gemini App, AI Studio, or Google One benefits. See [integration notes](ANTIGRAVITY.md) and [source research (Chinese)](ANTIGRAVITY_RESEARCH.md).

### Connect Devin and GitHub Copilot

- **Devin.** Open the Devin sign-in page in Zhiyu and use Google or email. If a reminder appears after sign-in, open any existing conversation in the organization you want to monitor. If there are no conversations yet, start one and send a message. Zhiyu will automatically try to read your quota. [Devin usage documentation](https://docs.devin.ai/admin/billing/usage) · [CodexBar integration](https://github.com/steipete/CodexBar/blob/main/docs/devin.md)
- **GitHub Copilot.** Copy the device code in Zhiyu, open GitHub in the browser on the same phone, and enter the code to authorize Zhiyu. Return to the app to confirm the connection and fetch your Copilot quota. For organization seats that report only credits used, Zhiyu displays that usage. [GitHub device flow](https://docs.github.com/en/apps/oauth-apps/building-oauth-apps/authorizing-oauth-apps#device-flow) · [GitHub AI credit documentation](https://docs.github.com/en/copilot/how-tos/manage-and-track-spending/monitor-ai-usage) · [Copilot quota reference](https://github.com/steipete/CodexBar/blob/main/docs/copilot.md)

Once connected, you can enable background monitoring. Reconnect from Account Settings if the session expires. The manual token option remains available. Quota queries use internal endpoints whose responses depend on the subscription and its permissions.

## Background Refresh and Persistent Notifications

Choose an approximate 15-, 30-, or 60-minute interval. Android WorkManager schedules background work, so sleep, network conditions, and battery management can delay execution. Returning to the app or keeping it visible catches up overdue data. Transient failures get a limited number of short retries, then return to the chosen interval instead of backing off for hours. [Android periodic work](https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work#schedule_periodic_work)

**Settings → Refresh Strategy** contains the interval and a shortcut to system background settings, without execution logs. An old long-backoff task is replaced once after this update; normal launches preserve the periodic clock.

Xiaomi/HyperOS battery policies can restrict background networking even when system Battery Saver is off. Set Zhiyu's app battery management to **No restrictions** and allow **Background autostart** in system settings; menu names vary by device. The refresh settings provide an app-info shortcut. [Xiaomi battery guidance](https://www.mi.com/global/support/faq/details/KA-538010/) · [Background autostart](https://www.mi.com/uk/support/faq/details/KA-507608/)

Choose aggregated or individual notifications in **Settings → Notifications**. Aggregated mode retains the colored progress bars and allows up to four distinct providers; adding a fifth prompts you to unpin a provider or change modes. Individual mode shows a separate notification per account with no selection limit. Existing selections above four providers are preserved in individual mode; reduce the selection before switching back. Notifications keep actual data-update timestamps without repeated cache warnings. Overview cards mark older readings with a small icon beside the timestamp; details and reconnection actions remain available. [Notification groups](https://developer.android.com/develop/ui/views/notifications/group) · [Custom notification limits](https://developer.android.com/develop/ui/views/notifications/custom-notification)

## Home Screen Widgets

Preview and add widgets from **设置 → 桌面小组件** (Settings → Home screen widgets), or use your launcher's widget picker.

| Layout | Suggested size | Purpose |
| --- | --- | --- |
| Subscription overview | 4×4 | Scrollable multi-account quotas and balances; show all accounts, follow notification pins, or choose accounts |
| Subscription details | 4×2 | One account's usage windows, reset times, or balance details |
| Subscription card | 2×2 | One account's primary metric, cache status, and reset time |
| Compact monitoring strip | 4×1 | A row of 2–3 accounts, with a shortcut to additional accounts |

Each widget has its own account selection. Tap a metric to open that account's details, or long-press the widget on your home screen to reconfigure. The overview, detail, and card layouts include a background refresh button. Widgets share the application's account-scoped cache and update after background refreshes. Failed requests and paused accounts retain their last successful data with a status label. Colors follow the system light/dark setting; exact cell dimensions depend on your launcher.

Design and configuration references: [Breezy Weather widgets](https://github.com/breezy-weather/breezy-weather/tree/main/app/src/main/kotlin/org/breezyweather/remoteviews), [Glance Widget Demo](https://github.com/Seo-4d696b75/glance-widget-demo), and the [AndroidX Glance documentation](https://developer.android.com/develop/ui/compose/glance).

## Data and Privacy

- **Network requests:** Login, authorization, and usage queries send the necessary information to the relevant platforms and their authentication services. Zhiyu does not upload your credentials or usage data to a separate Zhiyu-operated server.
- **Local storage:** The credential store uses AndroidX Security Crypto for encryption. Preferences, usage caches, and WebView website data are managed by their respective local storage mechanisms.
- **Backups:** Exported backups are **unencrypted JSON files containing login credentials and API keys**. Keep them secure, import only from trusted sources, and do not include them in issues, screenshots, or public repositories.
- **Issue reports:** Include the Android version, app version, platform name, and steps to reproduce the problem. Remove cookies, tokens, API keys, complete authorization URLs, and any identifying account information.

## Building Locally

Android Studio with JDK 17 and Android SDK Platform 35 is recommended. The repository includes the Gradle Wrapper, so a separate Gradle installation is not required.

The default build uses Zhiyu's GitHub OAuth App. To use a different registration for a fork, enable device flow on your OAuth App and set the public Client ID with the Gradle property `zhiyu.githubCopilotClientId`. [Creating a GitHub OAuth App](https://docs.github.com/en/apps/oauth-apps/building-oauth-apps/creating-an-oauth-app)

Antigravity OAuth registration values are injected at build time and are not stored in the repository. Configure `zhiyu.antigravityClientId` and `zhiyu.antigravityClientSecret` in the ignored `local.properties` file or as Gradle properties, or use the environment variables `ANTIGRAVITY_OAUTH_CLIENT_ID` / `ANTIGRAVITY_OAUTH_CLIENT_SECRET`. See the [integration notes](ANTIGRAVITY.md) for the registration source. Without this configuration, other providers still work and the Antigravity sign-in screen explains what is missing.

```bash
git clone https://github.com/Vectorking-50kg/Zhiyu.git
cd Zhiyu

# Build the debug APK
./gradlew :app:assembleDebug

# Build the release APK (configure release signing before distribution)
./gradlew :app:assembleRelease

# Install on a connected device with USB debugging enabled
./gradlew :app:installDebug
```

Debug and Release use different application IDs, so both can be installed side by side with separate accounts and settings. For the current version:

| Build type | App name | Application ID | Version name |
| --- | --- | --- | --- |
| Release | 知余 | `funapp.ctrlcv.zhiyu` | `0.1.8` |
| Debug | 知余 Debug | `funapp.ctrlcv.zhiyu.debug` | `0.1.8-debug` |

Maintain the base version in `defaultConfig` in `app/build.gradle.kts`. Debug automatically appends `-debug`; Release has no suffix. The in-app About page displays the corresponding version name.

Run the development checks with:

```bash
./gradlew testDebugUnitTest :app:lintDebug
```

With an emulator or test device connected, verify notification state persistence under release minification:

```bash
./gradlew -I gradle/release-check.init.gradle :app:connectedReleaseCheckAndroidTest
```

This verification build uses a separate `.releasecheck` application ID and debug signing. Notification state and codec implementations remain subject to minification.

## Automatic Releases

Increase `versionName` and `versionCode` in `app/build.gradle.kts` and push to `main`. The **Android Release** workflow publishes the outstanding versions since the last stable release in order. It builds each version from the commit that introduced it, runs tests and checks the APK by upgrading a previous release on an emulator. Each `vX.Y.Z` release includes `Zhiyu-X.Y.Z.apk` and notes generated from commit titles.

In **Settings → Secrets and variables → Actions**, add these repository secrets using the same keystore that signed the published APKs. [GitHub Actions secrets documentation](https://docs.github.com/en/actions/how-tos/write-workflows/choose-what-workflows-do/use-secrets#storing-base64-binary-blobs-as-secrets)

| Secret | Value |
| --- | --- |
| `ANTIGRAVITY_OAUTH_CLIENT_ID` | Antigravity installed-app OAuth client ID |
| `ANTIGRAVITY_OAUTH_CLIENT_SECRET` | Matching OAuth client secret, injected during the build |
| `ANDROID_RELEASE_KEYSTORE_BASE64` | The `.jks` or `.keystore` file encoded as Base64 |
| `ANDROID_RELEASE_STORE_PASSWORD` | Keystore password |
| `ANDROID_RELEASE_KEY_ALIAS` | Signing key alias |
| `ANDROID_RELEASE_KEY_PASSWORD` | Signing key password |

On macOS, replace the path and run this command to copy the Base64 value to your clipboard.

```bash
base64 -i '/path/to/zhiyu-release.jks' | pbcopy
```

To backfill, go to **Actions → Android Release → Run workflow**, select `main`, and set `from_version` and `to_version`. Use `0.1.2` through `0.1.5` to publish those four releases, or enter the same version in both fields to publish one. The workflow skips versions that are already published. Use **Re-run jobs** to retry a failed release.

## Project Structure

```text
app/                  App entry point, navigation, overview, accounts, settings, and appearance
core/
  domain/             Domain models and repository interfaces
  network/            Platform APIs, parsing, OAuth, and network error handling
  storage/            Credentials, account settings, appearance preferences, and backups
  data/               Repositories, caching, background refresh, and notifications
  ui/                 Themes, icons, and shared Compose components
feature/
  auth/               WebView login and authorization screens
  widget/             Home screen widgets
```

## Feedback and Contributions

Bug reports and feature requests are welcome through [Issues](https://github.com/Vectorking-50kg/Zhiyu/issues).

## License and Acknowledgments

This project is licensed under the **[MIT License](LICENSE)**, which permits use, modification, commercial use, and redistribution, provided that the copyright and permission notices are retained.

Third-party code and assets remain subject to their original licenses. See the [licensing notes (in Chinese)](LICENSING.md) and [bundled license texts](app/src/main/assets/licenses).

Thanks to [Miuix](https://github.com/miuix-kotlin-multiplatform/miuix), [MaterialKolor](https://github.com/jordond/MaterialKolor), [Lobe Icons](https://github.com/lobehub/lobe-icons), [Material Symbols](https://github.com/google/material-design-icons), and [CodexMeter](https://github.com/KyoMio/CodexMeter).
