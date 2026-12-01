# TimeLock (Android)

Daily combined time limit for the apps you choose (default: Instagram, 30 min).

* When the time is used up, opening any selected app sends you to the home screen with a "Time's up" page, until midnight.
* On the first unlock after midnight, it asks: **Keep TimeLock ON today?**
  * Weekend (Sat/Sun): "Unlock everything today" is one tap.
  * Weekday: turning it OFF requires typing a sentence (friction on purpose).
  * Until you answer, the selected apps stay locked.
* While ON: uninstalling / force-stopping / clearing data of the selected apps **and TimeLock itself** is blocked,
  TimeLock's Accessibility/Device-admin pages are blocked, and Date & time settings are blocked (no clock tricks).
  On ON days you can add apps or lower the limit, never remove apps or raise it.
* To remove TimeLock: pick OFF in a morning prompt → open TimeLock → "Stop TimeLock completely" → uninstall normally.

## Build the APK
**Option A, Android Studio:** File › Open › this folder → wait for Gradle sync → Build › Build APK(s).
APK: `app/build/outputs/apk/debug/app-debug.apk`

**Option B, from your phone (GitHub):** push this folder to a GitHub repo. The included workflow
(`.github/workflows/build.yml`) builds it automatically: open the repo › Actions › latest run › download `TimeLock-apk`.

## Install & setup (on the phone)
1. Install the APK (allow "install unknown apps").
2. Open TimeLock → step 1 "Open Accessibility settings" → Installed apps → TimeLock → On.
   Android 13+: if it's greyed out, go Settings › Apps › TimeLock › ⋮ › "Allow restricted settings", then retry.
3. Step 2: activate uninstall protection (device admin).
4. Step 3: allow background running. On Xiaomi/Vivo/Oppo/Infinix/Tecno also enable Autostart + Battery "No restrictions".
5. Select apps, set minutes, tap **Save & start TimeLock**.

## Honest limits
* Safe Mode (which disables all third-party apps), ADB, or a factory reset can still get around it. No normal app can stop those.
* Detection of uninstall screens reads on-screen text, so it is tuned for an English phone language.
* Instagram in a web browser is not counted unless you also add the browser.
