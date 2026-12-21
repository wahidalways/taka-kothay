# Taka Kothay: Spike results

Status: part 1 of 2 (virtual phone) done 2026-12-20. Part 2 runs on the OnePlus once it's free.

The spike is a throwaway test app in `spike/`. It answers one question: can an app we install ourselves read money SMS and catch new ones in the background? None of its code goes into the real app.

## Setup (free, no Android Studio)

Everything is in `D:\android-build`:

| Part | What it is |
| --- | --- |
| `jdk17` | Java 17 (Temurin), which Gradle needs |
| `gradle` | Gradle 8.10.2, the build tool |
| `sdk` | Android SDK: platform 35, build tools 34, adb, emulator, Android 15 system image |
| `avd` | The virtual phone `mt-spike` (Pixel 6, Android 15) |
| `scrcpy` + `scrcpy.bat` | Shows a phone's screen on the PC. **Always start it with `scrcpy.bat`**: it uses the SDK's adb, so it doesn't knock out other adb sessions. |

- The first build took about 1 minute, mostly downloads; the debug APK is 0.8 MB.
- The PC runs the emulator at full speed with no admin change (Windows Hypervisor Platform was already usable).
- **The virtual phone was slow at first because graphics acceleration was off** (`hw.gpu.enabled = no` by default), so the CPU drew every frame. Now: the laptop's Iris Xe graphics (`-gpu host`), 4 cores, 3 GB RAM, and a 720×1600 screen. Boot dropped from 48 s to 12 s, and the inbox read from 104–171 ms to 41 ms.
- **Window:** with the device frame off and `emulator-user.ini` set to scale 0.45 at x 560, y 10, the window is 338×758 and fits the laptop's 1536×816 work area. The side toolbar has power, volume, rotate and screenshot buttons.
- **3-button navigation** (◁ ○ □) is on, so it can be clicked with a mouse instead of swiped: `adb shell cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.threebutton`.
- **Stop it gently.** `adb emu kill` cuts the power, and files written in the last minute or so can be lost (the spike's received-SMS log came back empty). Run `adb shell sync` first, or close the window normally.
- **How it runs now:** the emulator window can't hide its side toolbar, so the virtual phone runs without a window (`-no-window -gpu host -port 5580`) and shows in a scrcpy window: `scrcpy.bat -s emulator-5580 --window-title "Taka Kothay test phone" --window-height 880 --window-y 70`. The 3-button navigation inside the phone does the clicking.

## Part 1: virtual phone (Android 15)

| Check | Result |
| --- | --- |
| Permission dialog appears and can be allowed | ✅ |
| Reads the inbox | ✅ 5 SMS in 171 ms, then 8 in 104 ms (a tiny inbox; the real timing comes from part 2) |
| Sender shows as the brand name ("bKash", "NAGAD") or short code ("16216") | ✅ so sender rule files can match on the sender |
| Money SMS told apart from OTPs and personal SMS | ✅ 6 of 8 had an amount; the OTP and the personal SMS were skipped |
| New SMS while the app is open | ✅ caught instantly |
| New SMS while the app is closed in the background | ✅ the SMS woke the app and was caught with no delay |
| New SMS while the app is force-stopped | ❌ not caught, as Android intends. On the next open, the inbox re-read found it, which **confirms R4 (catch-up) is needed and works** |

### What this changes in the plan

1. **The permission screen must say we never send SMS.** Android's own dialog reads "Allow … to send and view SMS messages?", even though the app only reads. R1's explanation screen has to cover that.
2. **Draw under the system bars properly.** With Android 15 as the target, content draws under the status bar and title bar unless the app makes room for them. (The spike's first lines were hidden behind the title bar.) Jetpack Compose handles this.
3. **Testing without a phone works.** `adb emu sms send bKash "…"` delivers a fake SMS from any sender name. The test plan can use this to run every sample SMS through the real app with no money spent.

## Part 2: OnePlus 9RT (Android 14), still to run

| Check | Answers |
| --- | --- |
| Install the APK by hand (from Files, as GitHub users will), then allow SMS | A5 |
| Reads the inbox with Truecaller on the phone | A4 |
| Time to read the real 6-month inbox | R2 target (under 20 s) |
| New SMS after swiping the app away from recents | A6: does OnePlus's battery manager block it? |
| New SMS a few hours after the app was last opened | A6, in real conditions |
| Real bKash, Nagad and bank senders, and how their SMS are worded | Sample SMS set (step 3) |
