# Agent Handoff — ReelWrapped

## Current State
- Metadata-only Android app with Instagram Connection screen, context-aware Floating Live Counter, Room + Flow Live Dashboard, Wrapped + PNG export, and Debug Diagnostics is implemented, unit-tested (`5/5` passed), and built (`android/app/build/outputs/apk/debug/app-debug.apk`, 60.79 MB).

## Physical Device Testing Instructions (Android Studio or ADB)
1. Open `E:\Reelwrapp\android` in Android Studio (with Gradle JDK set to JDK 21) and click **Run `app`** onto your physical Android device (or run `adb install -r android\app\build\outputs\apk\debug\app-debug.apk`).
2. On the **Connect** tab:
   - Verify **Instagram Installed** shows `Installed`.
   - Tap **Enable Accessibility** -> enable **ReelWrapped Reels Tracker** -> return to ReelWrapped (verify **Accessibility Permission** updates to `Enabled`).
   - Optionally tap **Overlay Perm** and **Notifications** if using the floating pill (`● N Reels`).
   - Tap **Start Tracking**, then tap **Open Instagram**.
3. Scroll through several Instagram Reels:
   - Verify the floating pill (`● N Reels`) appears over Reels, increments on Reel transitions, and disappears when leaving Reels/Instagram.
   - Open **Dashboard** to see today's count, session count, duration, top creator, top audio, and categories.
   - Open **Debug** (debug builds only) to inspect live transition counts, rejected duplicates, and UI node dumps for calibrating `ReelsSignatureConfig`.
