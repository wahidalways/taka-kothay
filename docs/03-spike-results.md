# Taka Kothay: Spike results

Status: part 1 (virtual phone) done 2026-12-20, part 2 (OnePlus) from 21 Dec, part 3 (sync) done 2026-12-31.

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

## Part 2: OnePlus 9RT (Android 14), 21 Dec

The phone as used every day: Google Messages is the default SMS app, and Truecaller 26.49.9 also holds SMS access. The spike was installed over the cable (owner's choice, 21 Dec), so the hand install from Files moves to M1.6's Android 15 emulator check, where the restricted-setting warning actually exists.

| Check | Answers | Result |
| --- | --- | --- |
| Allow SMS for an app not from Play | A5 | ✅ Android's normal permission popup; no warning on Android 14. adb can't grant SMS on this OnePlus (`pm grant` is refused), so the owner taps Allow |
| Reads the inbox with Truecaller on the phone | A4 | ✅ Truecaller doesn't get in the way of reading |
| Time to read the real 6-month inbox | R2 (under 20 s) | ✅ 1,196 SMS, 780 with an amount, in 53–57 ms. That's a plain scan; the real import also parses and writes to Room, with a wide margin left |
| Auto Backup for an app installed outside Play | 07 section 12 | ✅ backed up to the owner's Google account (`bmgr backupnow`: Success); after uninstall and reinstall the files came back ("RESTORED from backup"). The SMS permission isn't restored: the app asks again |
| Swiping the app away from recents | A6 | ✅ the process ends, but the package isn't marked stopped, so Android can still wake it for an SMS |
| New SMS after the swipe-away, and a few hours later | A6 in real conditions; A4 for live SMS | Waiting for a real money SMS |
| Live and inbox sent times in the same minute; process start inside R3's 5 seconds | 07 section 12 | Waiting for a real money SMS |

**Senders on this phone** (6 months, SMS with an amount; names as the phone shows them, no SMS text copied):

| Sender | SMS | With an amount | What it is |
| --- | --- | --- | --- |
| 16216 | 212 | 136 | Dutch-Bangla Bank's short code |
| BRAC BANK | 173 | 82 | BRAC Bank |
| bKash | 52 | 47 | bKash |
| ONE Bank. | 38 | 20 | ONE Bank |
| gpay. | 14 | 4 | Not known yet |
| upay | 5 | 5 | Upay |
| OBL CARDS | 3 | 3 | ONE Bank cards |
| A phone number | 39 | 10 | People; R59's fake check looks at these |
| RobiSpecial, Super_Offer, sms, Shera Offer, ComboPack, ROBIMINUTES, MonthlyPack, Robi_bKash, WeeklyPack and 8 more | about 500 | about 460 | Mobile operator offers and packs, going by their names |

### What this changes in the plan

1. **Operator offers are the biggest group of SMS with an amount** (about 460 of 780). `shared.toml` must ignore them by sender, or Needs a look fills up on day one.
2. **The owner's bank in M1 needs a check:** R5 says Dutch-Bangla Bank, but BRAC Bank and ONE Bank also send money SMS here. Settled with the owner at step 0.2, when the senders for the sample set are picked.
3. **No Nagad money SMS in 6 months** on this phone, so Nagad's samples have to come from someone else before M1.3.
4. The spike couldn't read the default SMS app's name (it came back empty on Android 14). Nothing in the plan depends on it.

## Part 3: sync, 28–31 Dec

A second throwaway app and a test page, for the design in 13. The plan and the full figures are in 14. Tried on a virtual phone and on the OnePlus 9RT (MT2111, Android 14, ColorOS 14). The messages held a number and a time, never an SMS.

| Trial | Yes? | What was seen |
| --- | --- | --- |
| T1: a Google project on a free Cloudflare address | ✅ | Google let us publish it, once there was a privacy page. The project's own Gmail and a second one could sign in. Google's page names the app `takakothay.workers.dev` |
| T2: the phone signs in through the browser | ✅ | Comes back to the app by itself on both phones, and the permission renews with the app closed. Forged, reused and old links are refused (virtual phone) |
| T3: phone and browser see one folder | ✅ | The same file on both sides. Another Gmail sees 0 files |
| T4: an SMS with the app closed | ✅ | Virtual phone: 20 of 20 made-up SMS at once. OnePlus, about 3 days of real SMS: all 18 it logged were sent, 16 at once and 2 later by the job, after 1 and 16 minutes |
| T5: SMS to browser | ✅ | See below. None lost |

| From the app getting the SMS to the row in Chrome | SMS | Middle | Slowest |
| --- | --- | --- | --- |
| Virtual phone, live line | 20 | 0.35 s | 0.79 s |
| Virtual phone, asking Drive every 3 s | 20 | 6.2 s | 8.7 s |
| OnePlus on mobile data, live line | 4 | 0.27 s | 0.37 s |
| OnePlus on mobile data, asking Drive every 3 s | 4 | 7.2 s | 10.3 s |

**Not tried, or less than planned:** 4 SMS timed to the browser on the OnePlus instead of 10; there, the button for when Android doesn't open the app itself, and airplane mode (both worked on the virtual phone, the second with its network off). The owner checked the inbox and said it was right, without a count for each day. Why the 2 late SMS had no way out isn't known: no network, or ColorOS.

### What this changes in the plan

1. **The design stays.** The live line is worth having: about 0.3 seconds against 6 to 7.
2. **The app says that sync can be late**, as an SMS may wait for the network.
3. **A privacy page has to be online first**, before Google allows publishing.
4. **Until the brand is verified, Google shows our address, not our name.** Guides for the first circle have to say so.
