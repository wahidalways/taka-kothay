# Taka Kothay: Risks

Status: draft 1, updated 2026-12-21 (risk 25). Goes with `02-requirements.md`. Reviewed at the end of every build stage.

Likelihood and impact are **H**igh, **M**edium or **L**ow.

## Top 5

| # | Risk | Likelihood | Impact | What we do about it |
| --- | --- | --- | --- | --- |
| 1 | **Bank SMS wording differs between banks and changes without notice**, so amounts are misread or missed. | H | H | Each sender gets its own rule file, with sample SMS that run as tests (R6). An SMS that matches no rule lands in Unread instead of vanishing (R9, Q5). Every entry keeps the original SMS, so a mistake can be spotted (R7). "Help add this" brings in new wording from users (R10). Before the public release, we collect samples from many people. |
| 2 | **Google's developer verification (2027).** Google plans to require apps installed on certified Android phones to come from verified developers, outside the Play Store too. It began on 30 Sept 2026 in Brazil, Indonesia, Singapore and Thailand, and Google says the global rollout begins in January 2027 with the same partner stores, then reaches all installation sources over several months; there is no date for Bangladesh yet (11 section 8). A free account allows only 50 devices (raised from 20 on 19 Nov 2026, 11 section 8); a full account costs **$25 once** and needs a government ID. Without one, users must go through an "advanced flow" (developer options, a restart, a 24-hour wait), which most people won't do. Installs over adb aren't affected, so building and testing are fine. | H | H | Decide before the public release (M4), once the date for Bangladesh is known: pay the one-time $25 and verify, or stay unverified. **Decided: pay the one-time $25 when it reaches Bangladesh.** Watch how F-Droid responds; it opposes the scheme. |
| 3 | **Phone makers' battery managers block background capture.** Xiaomi, Oppo, Realme, Vivo, Samsung, Infinix, Tecno and Walton are all common in Bangladesh, and all are known for stopping background apps. | H | M | Catch-up on every open (R4), already proven in the spike, so SMS arrive late but never go missing. The widget's midnight update also runs a catch-up. A "Keep Taka Kothay running" help screen per phone brand. Spike part 2 tests the OnePlus. |
| 4 | **Scope is large for one owner** (66 requirements). | H | H | Four build stages, each ending in a working app (section 13 of the requirements). If time runs short, cut from the end in this order: weekly summary, year view, savings goals, budgets, event tags, receipt photos. The two questions are never cut. |
| 5 | **Fake money SMS from scammers.** A common bKash scam: "You have received Tk 5,000" sent from an ordinary phone number, followed by a call asking for it back. The app could count it as income, or seem to confirm it. | H | M | Money SMS are only read from official sender names and short codes (bKash, NAGAD, 16216, bank IDs) listed in the rule files. Money-looking SMS from ordinary numbers never become entries. R59: show "This looks like a fake bKash SMS" when one arrives (accepted). |

## Reading SMS

| # | Risk | Likelihood | Impact | What we do about it |
| --- | --- | --- | --- | --- |
| 6 | An amount, fee or balance is read into the wrong field, so totals are wrong. | M | H | Rule tests check every field of every sample. R60, a balance check (accepted). When two SMS from one account both show a balance, the change must equal the amount plus the fee; if it doesn't, the entry is flagged for a look. |
| 7 | Truecaller or another default SMS app doesn't keep SMS in the phone's standard store, or a bank switches to RCS chat messages, which aren't SMS. | L | H | Spike part 2 checks Truecaller. Watch whether Bangladeshi banks move to RCS. |
| 8 | A big one-off credit (a freelance payment, a bonus) is taken for salary. | M | L | The app asks once before using it (R26), and it can be changed by hand. |
| 9 | A future Android version tightens SMS access. | L | H | Read the Android release notes every year. The catch-up design depends only on reading the inbox, which is the most basic access. |

## Getting the money right

| # | Risk | Likelihood | Impact | What we do about it |
| --- | --- | --- | --- | --- |
| 10 | Money is counted twice: own transfers, cash withdrawals, card bill payments, loans. | M | H | Rules R22–R25 and R38, each with a fixed-number test. Any entry can be corrected by hand. |
| 11 | The payday forecast is wrong or stale, and someone overspends trusting it. | M | H | Old balances say how old they are (R30). The wording stays "about". Tapping the answer shows exactly what was added and subtracted. The owner's first cycle must land within Tk 1,000 (brief, success measure 4). |

## Data and security

| # | Risk | Likelihood | Impact | What we do about it |
| --- | --- | --- | --- | --- |
| 12 | A phone is lost or reset, and with no cloud, the history is gone. | M | H | Password-locked backups (R48, R56). Android's own cloud backup never carries the app's data as it is (Q1); only the password-locked file goes, and only with the person's yes (R62). R61, a monthly "Back up now?" reminder (accepted), and R62, an automatic daily backup with an optional locked copy in their Google account (accepted). |
| 13 | A forgotten PIN or backup password makes the data unrecoverable. | M | M | Fingerprint as the everyday unlock. A recovery code for the PIN (R43). Plain warnings when the PIN and the backup password are set (R43, R56). This is the price of having no server. |
| 14 | **The signing key is lost**, so no update can ever install over the app again. | L | H | The release setup (11 section 3) keeps a working copy in a GitHub secret, which can be used but never read back, so it isn't a backup, plus three real backups: an encrypted file on two USB sticks in two homes and in the owner's own cloud drive, each opened and checked once a year. |
| 15 | F-Droid signs with its own key, so switching between the F-Droid and GitHub versions means uninstalling, which loses data. | M | M | Aim for reproducible builds, so F-Droid ships our signature. Until then, the download page says to pick one source and to back up before switching. |
| 16 | People paste real SMS into public GitHub issues, exposing numbers and names. | M | M | "Help add this" masks the SMS first (R10). The issue template warns about it, and maintainers edit out anything left. |

## Project and tools

| # | Risk | Likelihood | Impact | What we do about it |
| --- | --- | --- | --- | --- |
| 17 | F-Droid inclusion is slow or refused. | M | M | GitHub Releases work from day one. Point users to Obtainium, a free app that installs and updates apps from GitHub. |
| 18 | It's slow on cheap phones, and there's no low-end test phone. | M | M | Create a free low-end virtual phone (2 GB RAM, Android 8) now. Borrow a real one before v1.0. |
| 19 | Using bank and wallet brand names and logos. | L | M | Names only, as plain facts. No logos. A "not affiliated with any bank or wallet" line in the README and the About screen. |
| 20 | Bangla wording is uneven or unclear. | M | M | A glossary of money words, fixed before the M1 screens. The owner reviews every Bangla screen. |
| 21 | The build tools live on a work PC: it could be reimaged, and other adb sessions share it. | M | L | A setup script in the repo reinstalls everything in `D:\android-build`. GitHub Actions builds releases without the PC. `scrcpy.bat` avoids adb clashes. |
| 22 | Knowledge is spread across chat sessions, and the owner can't maintain the code alone. | M | M | Every decision lives in `docs/`, the code stays small and tested, and contributors are welcome. |
| 23 | The exchange-rate service changes, stops or isn't free/open, and F-Droid would then mark the app as using a non-free network service. | M | M | Use an open, keyless rates source; keep the last rate with its date; a rate can always be typed (R63). Only the rates module may go online (Q1 check). |
| 24 | A money app that goes online worries people, even for rates. | M | M | Settings and setup say exactly what goes online (rates, nothing about you) and when (only once another currency is used). |
| 25 | The built-in government holiday list is wrong or late: an Eid day moves with the moon, or an update with next year's list isn't installed. Daily costs then add on a holiday or skip a working day. | M | L | Each November the gazette's list for next year goes into a release; the two Eids say "May move a day" (R64); any day can be unticked or added by hand, and Ask me each day catches a wrong day. |

## Owner decisions from this list (made 2026-12-20)

1. **Developer verification (risk 2):** pay $25 once when Google's rule reaches Bangladesh, so anyone can install normally.
2. **Fake SMS warning:** added as R59 (stage M1).
3. **Balance check:** added as R60 (M2).
4. **Monthly backup reminder:** added as R61 (M2).
5. **Automatic backup (owner's addition):** added as R62 (M2). A daily password-locked backup to a phone folder, plus a locked copy in the person's Google account if they say yes at setup. This lowers risk 12.

Sources for risk 2, checked 2026-12-20; the dates have moved before, so re-check them at M4:

- [Android Developers Blog: verification rolling out](https://android-developers.googleblog.com/2026/03/android-developer-verification-rolling-out-to-all-developers.html)
- [Limited distribution accounts](https://developer.android.com/developer-verification/guides/limited-distribution?hl=en)
- [Verification FAQ](https://developer.android.com/developer-verification/guides/faq)
- [F-Droid open letter](https://f-droid.org/en/2026/02/24/open-letter-opposing-developer-verification.html)
