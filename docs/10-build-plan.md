# Taka Kothay: Build plan

Status: draft 1, 2026-12-21. Goes with 02-requirements.md.

How the app gets built: the tools, the repository, the order of work inside each stage, how the owner sees progress, the cloud builds, and how the docs keep up with the code. It's written for the owner and for contributors. What is tested, at which level and on which devices is in `09-test-plan.md`; signing, versions and publishing are in `11-release.md`. *(my call)* marks a proposal no requirement or owner decision settles. Examples use the project's sample month: today is Sun 20 Dec 2026, payday is Thu 24 Dec, and the cycle is 25 Nov–23 Dec.

## 1. How one step works

Every stage (M1–M4, 02 section 13) is cut into small steps. Each step goes round the same loop:

1. A GitHub issue names the step, its requirements and its "done when" line (section 3).
2. Claude Code, on the owner's PC, writes the code and its tests on a branch for that step.
3. It runs the full check locally (`gradlew ciCheck`, section 5), then installs the debug build on the owner's OnePlus over adb.
4. It opens a pull request with a **Try this** list. GitHub builds and tests it again.
5. The owner tries the build on the phone and reports what's wrong (section 4). Fixes go into the same pull request.
6. When the owner is happy and the GitHub build is green, the pull request is merged (owner decision 3).

While the owner tries one step, Claude Code can start the next step that needs no phone, such as a `:core` rule, so waiting doesn't stop the work *(my call)*.

## 2. Before M1: tools and the repository

### 2.1 Tools on the PC

07 picks AGP 9.5.3, Kotlin 2.5.0, KSP 2.3.16, target 36, compile 37.2, min 26. AGP 9.5 needs Gradle 9.6.0 or newer, SDK Build Tools 36.0.0 and JDK 17, and supports up to API 37 (Android's release notes, checked 21 Dec). Against what's in `D:\android-build`:

| Part | Installed | Needed | What to do |
| --- | --- | --- | --- |
| JDK | 17 | 17 | Nothing |
| Gradle | 8.10.2 | 9.6.0 or newer | Make the Gradle wrapper (a small script in the repo that fetches the right Gradle version) once with the installed Gradle (`gradle wrapper --gradle-version 9.6.0`), in the empty repo before any plugin is added, because Gradle 8.10.2 can't load AGP 9. From then on only `gradlew` is used; it downloads Gradle 9.6 into `D:\android-build\gradle-home`. 8.10.2 stays for the spike. |
| SDK command-line tools (`sdkmanager`) | As installed for the spike | Latest | Update first, so it lists the API 37 packages |
| SDK platforms | 35 | 36 (target) and 37.2 (compile) | Installed at step 0.3. Compose 1.13 refuses to build against 37.0; `platforms;android-37.2` is the package |
| Build tools | 34.0.0 | 36.0.0 | Install |
| platform-tools (adb) | Current | Current | Update only when no other session is using adb, since a new adb restarts the shared adb server |
| Emulator images and virtual phones | android-35 image, AVD `mt-spike` | The virtual phones 09 lists | Install with `sdkmanager` and `avdmanager`; a few GB each, well within the 136 GB free |
| Kotlin, KSP, libraries | None | 07 section 11 | Nothing: Gradle downloads them |

The spike keeps AGP 8.7 and Gradle 8.10.2; nothing in it moves to the new versions.

**Setup script (risk 21)** *(my call)*: `tools/setup-windows.ps1` installs all of the above into `D:\android-build` and sets `JAVA_HOME`, `ANDROID_HOME`, `ANDROID_AVD_HOME` and `GRADLE_USER_HOME`. If the work PC is reimaged, one run puts everything back. It's written in step 0.3 and tried once on a fresh folder.

**Gradle on this PC** *(my call)*: 16 GB has to hold the emulator (3 GB), Gradle and Kotlin's compiler, so `gradle.properties` gives Gradle 4 GB (`org.gradle.jvmargs=-Xmx4g`) and turns on the build cache, the configuration cache and parallel builds. scrcpy is always started with `scrcpy.bat`, never `scrcpy.exe` (03).

### 2.2 The repository

- **Name:** `taka-kothay`, public on the owner's GitHub account *(my call)*. Public is the zero-cost choice: GitHub Actions minutes are free for public repositories (Q10).
- **App ID:** the permanent Android name of the app (owner decision 1). It's set in step 0.3 and 11 builds on it.
- **Licence:** GPL-3.0 (01, Q9), as `GPL-3.0-or-later` in the `LICENSE` file and the README *(my call)*. No contributor licence agreement *(my call)*: contributions come in under the same licence. The fonts' OFL-1.1 texts go in `licenses/` and show in About › Libraries.

```text
taka-kothay/
  app/                     Android: screens, Room, SMS receiver, jobs, widget, tile, backup, export, rates client
    schemas/               Room's schema file for each database version (08)
    src/main/res/values/strings.xml, values-bn/strings.xml
    debug.keystore         debug signing only, never used for releases (section 4)
  core/                    plain Kotlin: money rules, cycles, payday answer, formatters
    src/main/resources/holidays/   one file per year from the gazette (R64, risk 25)
  sms/                     plain Kotlin: parser, fake check, masking
    src/main/resources/senders/    shared.toml, bkash.toml, nagad.toml, one file per bank or card
    src/test/kotlin/SampleTest.kt  every [[sample]] becomes a test (R6)
  docs/                    01–11
  design/                  wireframes, mockups (the clickable prototype), pdf samples, prototype-gaps.md
  licenses/                font licences
  tools/                   setup-windows.ps1, fonts.py (makes the bundled fonts)
  .github/
    workflows/ci.yml, release.yml
    ISSUE_TEMPLATE/bug.yml, new-bank-sample.yml, config.yml
    pull_request_template.md
    dependabot.yml
  gradle/libs.versions.toml, gradle/wrapper/
  README.md  CONTRIBUTING.md  LICENSE  .gitignore
```

The spike stays out of the repo; 03 keeps its results *(my call)*. `.gitignore` keeps out build folders, `local.properties`, every release key, and any raw SMS export.

**README** *(my call on the contents)*: the two questions; a short Bangla paragraph first; what the app reads and the one thing that goes online (Q1); where to get it (from 11); "not affiliated with any bank or wallet" (risk 19); the current stage; links to CONTRIBUTING and the licence.

**CONTRIBUTING:** adding a sender (section 2.3) first, because that's the contribution the project needs most (01); then reporting a bug, building it yourself (JDK 17 and the Android SDK), and the house rules: no network code outside the rates client (Q1), no closed-source libraries or Google Play Services (Q9), Bangla words from `06-bangla-glossary.md`, and every rule change with a sample.

**GitHub settings, all free:** `main` protected (the CI check must pass, no force-push); private vulnerability reporting on, so a privacy bug isn't reported in public; Actions set to need the owner's approval before a first-time contributor's pull request is built. The owner clicks "Approve and run" on those.

### 2.3 Adding a sender (for contributors)

A new bank or wallet is one file and no code (R6). No Android tools are needed: GitHub's web editor and its build are enough.

1. Collect 3–5 SMS of each kind the sender sends: payment, send money, received, cash out, add money, bill pay, card purchase, card bill, salary, failed, one-time codes and offers.
2. Mask each one with the table below.
3. Copy `bkash.toml` to `<short-name>.toml`, using the short name from the glossary's Banks and wallets table, in lowercase with hyphens for spaces (`dutch-bangla-bank.toml`). Fill in the sender names exactly as the phone shows them, the Bangla name (or leave it for the owner), the ignore rules, the entry rules, and a `[[sample]]` with its `expect` line for every SMS.
4. Open a pull request. The template asks you to confirm that every number and name is masked and that the samples are real wording, not made up.
5. GitHub runs the sample tests. A failure names the file and the sample (R6). Two more checks run: every entry rule has a sample, and no sample matches two entry rules (07 section 3).
6. The owner reads the masked samples in the pull request before merging (risk 16). The sender reaches users in the next app update, which reads that sender's last 6 months (R6).

| In the SMS | Mask it like this |
| --- | --- |
| Phone numbers | `01`, the operator digit, `00000`, then any 3 digits: 01700000482. A sample test fails on any other `01…` number of 11 digits *(my call)* |
| Account and card numbers | Keep the bank's own stars or X's; the last 4 digits become 4 made-up ones, and every other digit becomes 0 |
| People's names | A made-up name of about the same length |
| Transaction IDs | New letters and digits, same length and pattern |
| Amounts, balances, dates, times | Made-up ones, with the same number of digits, commas and decimals. The real ones never stay, because the repository is public |
| Shop and biller names | Keep: rules match on them |
| Everything else | Exactly as it came. Spaces, capitals, full stops and line breaks are what rules match |

### 2.4 Branches, commits and issues

- **`main` always builds and passes.** One short branch per step, named after it, such as `m1-06-sms-capture` *(my call)*.
- **One pull request per step**, holding the code, its tests and the doc changes it causes (section 6). Its description says what changed with R-numbers, the Try this list, and any *(my call)* decisions made. It's squash-merged (its commits become one), so `main` reads one commit per step *(my call)*.
- **Commit messages:** the step and a plain summary, such as `M1.6 SMS capture: import, live, catch-up (R2–R4)`.
- **Never committed:** release keys, `local.properties`, raw SMS, or any data from the owner's phone.
- **Tags and version numbers** are made only by the release process (11).
- **Tracking** *(my call)*: GitHub milestones M1–M4, one issue per step with its "done when" line. The milestone page shows how far a stage has got, so the plan here doesn't need a status column.
- **Issue templates** (GitHub issue forms):
  - `bug.yml`: what happened, what you expected, steps, app version (About), Android version and phone brand. A warning at the top: issues are public, so no real amounts, names or numbers in text or screenshots.
  - `new-bank-sample.yml`: bank or wallet, the sender name the phone shows, the kind of message, the masked SMS, the masking checklist, and optionally what the entry should be. Its field IDs never change, because Help add this (R10) fills them in through the issue link.
  - `config.yml` turns off blank issues.
- **Dependabot**, GitHub's free update bot *(my call)*: once a month, one grouped pull request for Gradle libraries and one for GitHub Actions. Each is checked like any step.

## 3. Order of work

The riskiest parts come first: capture and catch-up are proven on the real phone before any code (step 0.1), then the parser and the money rules are built as plain Kotlin with the requirements' Check numbers as tests, then SMS capture is wired into the app. Screens come after. Each later stage does the same: its money rules in `:core` first, screens last. The steps a stage could lose sit at its end (risk 4).

Sizes *(my call)*: **S** is one module or one screen state, usually one install. **M** is one rule set or one screen group. **L** is a subsystem or several screen groups, delivered in 2–3 installs, each with its own Try this list.

Mockups are named by page and state, as in `design/mockups/screens.js`: `03-entries: look` means the Needs a look state of `03-entries.html`.

### Stage 0: ready to build

| Step | Size | What | Done when |
| --- | --- | --- | --- |
| 0.1 | S | Spike part 2 on the OnePlus (03): install from Files, Truecaller, the real 6-month inbox time, capture after a swipe-away and hours later; plus 07 section 12's three spike checks (live and inbox sent times in the same minute, process start inside R3's 5 seconds, Auto Backup for a hand-installed APK) | 03 part 2 is filled in and A4, A5 and A6 are answered. If A4 or A5 fails, stop and re-plan with the owner before M1 |
| 0.2 | M | The sample SMS set (01, row 3): the spike copies the money SMS from the OnePlus to the PC, a script masks them by section 2.3's table, and the raw copy is deleted (owner decision 4) | For bKash, Nagad, and the owner's bank and card: masked samples of every kind found, read and approved by the owner |
| 0.3 | M | Tools (2.1), the repository (2.2–2.4), the three empty modules, the version catalog, both workflows, the debug keystore, the virtual phones from 09, a placeholder icon | `ciCheck` passes on the PC and on GitHub; an empty app called Taka Kothay (টাকা কোথায়?) opens on the OnePlus and the emulator; the network scan, size check, migration check and missing-translation check already run (section 5) |

### M1 Core: the owner uses it daily

| Step | Size | What | Mockup | Done when |
| --- | --- | --- | --- | --- |
| M1.1 | S | `:core` money and dates: `Long` minor units with a currency (07 section 2, R63), Asia/Dhaka days, Bangla digits, ৳, lakh grouping, Bangla month and day names, day parts (R47); Java 8 date calls only | — | JVM tests: Tk 640.00 is 64000 BDT; 100000 shows as 1,00,000 and ১,০০,০০০; using `LocalDate.ofInstant` fails the build |
| M1.2 | M | `:sms` parser and the rule-file format (07 section 3): ktoml, the decision order, `shared.toml`, Bangla digits to 0–9, the sample tests with the Unicode flag, the two extra checks, the phone-number mask check | — | A sample the rules can't read fails the GitHub build and names it (R6 Check, shown once on a throwaway branch). ktoml works with Kotlin 2.5.0, or the fallback in 07 section 12 is taken and written into 07 |
| M1.3 | M | Rule files from the sample set (R5, owner decision 2): bKash, Nagad, Upay and gpay; DBBL, BRAC Bank and ONE Bank, each with its English and Bangla name | — | Every real sample passes with every R7 field; R8's Check (an OTP is Ignored), R9's (changed wording lands in Unread) and R59's (01800000000 sends "received Tk 5,000": Fake) pass |
| M1.4 | M | `:core` money rules: what counts as Spent and In (08), fees (R17), own transfers and the 30-minute pairing (R24), cards (R25), the Cash wallet and counts (R22), deleted items out of every total (R66), calendar-month cycles (R28), categories and Other (R13), receiver rules and one-off changes (R14, R15) | — | JVM tests pass the Checks of R22 (Tk 1,800 not itemised, Tk 5,000 spent), R24 (Tk 2,000 shows once), R25 (Tk 10,000) and R66 (wallet back up by Tk 60; gone for good Thu 18 Feb 2027) |
| M1.5 | M | Room with every M1 table in 08; the entry writer's M1 parts (07 section 4): fingerprint, duplicate check, transfer pairing, receiver rules, names for numbers (R16) | — | Tests: reading the same 6 months twice keeps the count (R11 Check); after Shwapno is tagged once, the next Shwapno SMS arrives as Groceries (R14 Check); KSP 2.3.16 works with Kotlin 2.5.0 (07 section 12) |
| M1.6 | L | SMS in the app: the permission screen (R1) with the notification popup after it (07 decision 1), first import with a progress bar (R2), the live receiver (R3), catch-up and its position (R4), the 6-month read for a new sender (R6), the fake-SMS warning (R59). Entries show in a plain list that becomes the Entries tab in M1.9 | `02-first-open: sms, android, reading`, plain for now | On the OnePlus: 6 months import in under 20 s (R2 Check); a real payment appears within 5 s with the app swiped away (R3); after a force-stop, an SMS appears on the next open (R4); a second import adds nothing (R11). On the emulator: R59's Check, and installing through the browser shows Android 15's restricted-setting steps (07 section 12) |
| M1.7 | M | The app frame: colours and parts from `instrument.css` (Light, Dark, System; Battery saver on Android 8–9), the fonts cut to the characters used, one `Money` composable that every amount goes through from now on, 4 tabs and the gear (Navigation 3), English and Bangla strings, per-app language (R47) | `kit.html`, `instrument.css` | Tabs and gear switch; the language switches without a restart; the theme switches live; no English left on these screens in Bangla |
| M1.8 | M | First open for M1 (flow A1 steps 1–6; A2's banner); two SIMs with the same brand become two accounts (07 decision 2) *(moved here from M1.6, my call)* | `02-first-open: welcome, sms, android, reading, found, none, accounts, cash` | A fresh install walks from Welcome to Home; refusing SMS gives Home with the banner, and allowing from it starts the import (R1 Check); unticked accounts stay out of every total |
| M1.9 | L | Entries: cycles newest first, search (R21), filters, select several and Hide, the hidden-entries line and list (R20), Needs a look with Make an entry and Dismiss (R9), the Undo bars | `03-entries: all, search, filter, select, hidden, hid, del, look, lookb, lookdone, make, shwapno` | Find entries by receiver, number, amount or note across months; hide two at once and see "2 hidden entries"; turn an Unread SMS into an entry |
| M1.10 | M | Entry detail (R20): every R7 field and the SMS; category with "Just this one?" and "Also tag the N earlier ones?" (R14, R15); mark as a transfer (R24); name this number (R16); Hide and Show again; Delete for added entries, into Recently deleted (R66) | `04-entry-detail: shop, cat, which, hidden, hiddenentry, number, name, cash, transfer, cashout` | An SMS entry has no Delete and says why; a deleted cash entry shows "Moved to Recently deleted" with Undo |
| M1.11 | M | Add cash (R23) and the Cash wallet: the app's own pad, Spent and Got, more than you have (flow B3), Count your cash (R22); Edit on the page of an entry you added or made from an SMS. More than you have is a sheet, not the dialog drawn, because the pad must be on it; the list's Cash, not itemised row opens its own page, which has Count your cash *(my calls)* | `05-add-cash: spent, got, over, count, cat` | R23's Check (a cash spend from Home in under 10 seconds); R22's Check on the phone, with a count of Tk 0 |
| M1.12 | L | Home, where it went (R18's M1 part) and the category page (R19): cycle switcher, Spent and In, the category donut and ledger, top 5 receivers, latest entries, the Unread count, the first-time "Tag your 5 biggest receivers" card (A1 step 10). The band shows the cycle, Spent and In until M2, and the cycle and the gear stay while you scroll. What isn't tagged yet is a part of the donut with its own page. A category's page lists all its entries, so it needs no link to Entries. The first-time card names the 5 who got the most in every cycle together and counts down as you tag; a number you sent money to opens its entry, which also asks if it was your own account *(my calls)* | `home-b-instrument: track` (lower half); `06-home-more: cycles, category` | Home's totals equal the Entries list for the same month; the app opens in under 1 second on the OnePlus (Q3) |
| M1.13 | L | Settings for M1: Language first, Theme, Accounts, Banks and wallets, Categories (one that came with the app is turned off and on, not deleted, 08 decision 6) and the New category tile in the category sheet, Banks and wallets with the same switch, Receivers and rules, Recently deleted (R66), Ignored SMS (R8), Background reading with the OnePlus help screen (risk 3), About with Libraries and "not affiliated" (risk 19). Adding an account by hand isn't in yet *(my call)* | `09-settings: main, language, accounts, account, banks, cats, catedit, catnew, catdel, rules, rule, ruledel, deleted, deleteditem, deletenow, restored, purged, ignored, igroup, bg, about, source, libs` | R66's Check on the phone (delete, Restore); an OTP shows under Ignored (R8); a deleted category's entries count as Other and go back on Restore |
| M1.14 | M | App lock (R43): PIN, fingerprint, the 1-minute lock, the recent-apps cover for each Android version, Forgot PIN (H4), the setup step (A1 step 8) | `02-first-open: lock, locked, forgot`; `09-settings: lock` | Locks after 1 minute away; recent apps shows a plain cover; screenshots work on the OnePlus (Android 14) and are blocked on an Android 12 emulator |
| M1.15 | S | The midnight job (07 section 6): catch-up, removing items deleted 60 days ago and Ignored and fake SMS older than 30 days. Closing a calendar month moved to M2.3 *(my call)*: until paydays come, Home works out months from the date, so nothing reads the `cycle` table yet | — | With the emulator's date moved forward, each missed day runs once, and running it twice changes nothing |
| M1.16 | M | M1 exit: the owner's Bangla pass on every M1 screen (risk 20), TalkBack and the largest font (Q8), speed and size (Q3), 09's M1 exit checks; database version 1 is fixed | — | 09's M1 checks pass; after a week of daily use *(my call)*, every bKash and Nagad SMS of that week is an entry, in Unread or in Ignored (01, success measure 1) |

### M2 Payday: both questions answered

Backup comes second, because from M1's end the owner's data is real (risk 12).

| Step | Size | What | Mockup | Done when |
| --- | --- | --- | --- | --- |
| M2.1 | M | Built before M1.14 *(owner, 22 Dec)*: whose card it is (R25) and the balance check (R60). Balances (R12) came with M1.13. Stale balances (R30) come with the payday answer. Left for later: "Make it Tk 500" for a misread amount *(my call)* | `03-entries: look, looka` | A card goes to the account its balance fits, or the app asks; R60's Daraz Check (read as Tk 50, balance fell Tk 500: Tk 450 left with no SMS); adding it closes the gap |
| M2.2 | L | In three parts *(my call)*: first the locked file, Back up now and Restore, moved before the M1 exit *(owner, 23 Dec)*; then the nightly copy with its reminder and setup's step *(built 23 Dec)*, and last the Google copy *(built 23 Dec)*. Backup and restore (07 section 7): the locked file (R48, R56), Back up now, Restore with its warning (07 decision 8), the daily phone-folder backup keeping 7 and the Google copy (R62), the reminder (R61), setup's backup and restore steps | `09-settings: backup, backupnow, restore, password`; `02-first-open: backup, restore` | R48's Check on the OnePlus (back up, uninstall, reinstall, restore: same totals); R56's (nothing readable in a text editor); a cut or altered file is refused; Android 10 writes to Documents (07 section 12); R62's Check, or 07 decision 5's fallback |
| M2.3 | M | The three ways to count a month (R28) and finding the salary (R26) were built in M1 *(owner, 23 Dec)*; the Friday/Saturday rule, learned from the days your last 6 salaries came, and late salary were built 23 Dec; the rest stays: payday by hand, no fixed day, arrival to arrival (R27), late salary (R50) | — | R26's and R50's Checks as JVM tests on the owner's masked salary SMS; changing payday doesn't move past cycles (08) |
| M2.4 | M | Built 23 Dec. Bills, installments and DPS (R31, R52), matched by SMS (R33), repeating payments spotted (R32), due and overdue (R34). Their tables arrive by a migration, as every later stage's do (08) | — | R33's Check (DESCO by bKash), R52's (7 of 12, gone after 12); the migration test keeps the sample month's totals |
| M2.5 | M | Built 23 Dec, without parts. Daily costs in `:core` and Room: days, parts, the shared days off, the 2027 holiday list (R64) | — | R64's Check (Tk 600 set aside; nothing added Mon 8 to Thu 11 Mar 2027) |
| M2.6 | M | Built 23 Dec *(owner)* by balances, then the same day by what you earn, with a plan for the month and My money (R29, R69), with bills since M2.4, but for loans and R54. The payday answer (R29) in `:core`: free to spend, safe per day, pace and forecast, Can I afford it? (R51), compare with last cycle (R54) | — | The Checks of R29 (Tk 850 a day, about Tk 1,500 left), R51 (short by about Tk 1,500) and R54 (Tk 900 more) |
| M2.7 | M | Payday in setup and Settings: the salary step, Home's one-time question (C1) and Your month were built in M1; the no-salary step stays | `02-first-open: salary, payday`; `09-settings: payday` | The owner's salary is found from real SMS, and Yes sets the cycle; switching to calendar months works |
| M2.8 | L | Built 23 Dec *(owner)*, but for the stops of bills and the changes from last cycle; Can I afford it? is a sheet with the pad, and Spent is a card under the band *(my calls)*. Home's top half (R18 finished): the band with the payday line and its stops, On track or Short, free to spend, days to payday, safe per day, How it's worked out, the stale and "Salary not arrived yet" notes (R30, R50), Can I afford it?, changes from last cycle | `home-b-instrument: track, short`; `06-home-more: yes, short, cycles` | Both answers show within 5 seconds of tapping the icon (01, measure 3); How it's worked out adds up to free to spend |
| M2.9 | L | Built 23 Dec, the reminders after the rest. Plan › Bills: the list, one bill, add a bill, installment or DPS, mark paid, skip, the suggestion; the 9 am wake with reminders (R34) | `07-plan: bills, paid, paidlist, skipped, notbill, billpage, bill, add, dps, dishline` | A real bill paid by bKash marks itself paid; a reminder comes 2 days before (emulator date moved) |
| M2.10 | M | Built 23 Dec. Daily-cost screens, the 9 pm wake, the question notification (R64) | `07-plan: daily, dailynew, dailyedit, dailyoff, govhol, dailystop`; `04-entry-detail: dailyday, dailyamt, dailynot`; `10-widget-notifications: dailyask, dailyyes, dailychange, dailynot` | Added by itself, the entry appears at about 9 pm; Yes, Change and Not today work; an unanswered day waits in Needs a look |
| M2.11 | M | The widget in three sizes (R44); the quick settings tile and the widget's + Cash (R53) | `10-widget-notifications: widgets, wstates`; `05-add-cash: tile, quick` | R53's Check (Tk 60 in two taps plus the amount); the widget changes after a new entry and after midnight |
| M2.12 | S | Built 23 Dec. M2's notifications (R46): bill due, "you'll run short", Settings › Notifications with an off switch for each | `10-widget-notifications: paid, quiet, lock`; `09-settings: notify` | Each switch stops its kind; no amount on the lock screen (07 section 9) |
| M2.13 | M | M2 exit: 09's M2 checks; the owner's first full cycle with the payday answer begins | — | 09's checks pass. At that cycle's end, success measures 1–5 (01) are written down, including the forecast made 10 days before payday landing within Tk 1,000 |

M3 starts while that cycle runs.

### M3 Personal: covers real life

| Step | Size | What | Mockup | Done when |
| --- | --- | --- | --- | --- |
| M3.1 | M | What's owed (R37), out of Spent and In (R38), and R67 were built in M1 *(owner, 23 Dec)*; the rest of this row stays. Loans and family in `:core` and Room: lending and borrowing with part repayments (R37), out of Spent and In (R38), cash loans move the Cash wallet (08 decision 2), repayments offered from a known number (flow E4), family support (R40) | — | R38's Check (Spent unchanged; "owes you Tk 2,000"); R40's (Tk 5,000 on the family line, inside Spent with its label) |
| M3.2 | L | The People tab beyond its first list, "It was a loan" on an entry, loan reminders (R39), the Family support line on Home (R18), a bill for family | `08-people` (every state); `04-entry-detail: loan`; `07-plan: billfamily` | A real send-money marked as a loan; a part repayment; a due-date notification (emulator) |
| M3.3 | M | Built early, after the salary months *(owner, 23 Dec)*, except the charts and the notification, which come with their own steps: Hide salary (R42) and Hide balances (R65): figure marks from `:core`, dots in the `Money` composable, tap for 5 seconds, TalkBack's "Hidden. Double-tap to show" (07 decision 7), setup's tick, the salary notification without the amount | `home-b-instrument: salhidden, balhidden`; `03-entries: salhidden`; `04-entry-detail: salhidden`; `06-home-more: salhidden`; `09-settings: balhidden` | R42's and R65's Checks on the OnePlus |
| M3.4 | M | The payment notification with 3 category buttons (R45) | `10-widget-notifications: pay, tagged` | R45's Check with a real new shop |
| M3.5 | L | Other currencies (R63): the rates client, the only class that goes online (07 section 8), "Rate needed" (07 decision 6), the currency picker, typed and edited rates, the main currency | `05-add-cash: currency, usd, usdoff, rate`; `04-entry-detail: usd, rate`; `09-settings: currency` | R63's Check online and offline; the network scan allows only the rates client; the request test passes (Q1) |
| M3.6 | M | Notes and receipt photos (R41) | `04-entry-detail: note, photo` | A photo from the camera app and one from the picker stay on the entry; a backup carries them only when chosen |
| M3.7 | M | Event tags (R55) | `04-entry-detail: eventtag`; `05-add-cash: eventtag`; `06-home-more: tag, tagedit` | R55's Check (#CoxsBazarTrip shows the total of all three) |
| M3.8 | S | M3 exit | — | 09's M3 checks pass |

### M4 Planning and release: public v1.0

| Step | Size | What | Mockup | Done when |
| --- | --- | --- | --- | --- |
| M4.1 | S each | More senders (R5): Rocket and 3–5 banks from people the owner knows (02 section 16, decision 1), one pull request each. Collecting samples starts during M1 | — | Each sender's samples pass; at least 5 banks read (01, project success) |
| M4.2 | S | Help add this SMS (R10): masking in `:sms`, the filled-in new-bank-sample issue | `03-entries: help, browser` | R10's Check, run over every sample: no phone or account digits left |
| M4.3 | L | Export and share (R49): CSV, the PDF cycle report, one entry as PDF or picture, a bill's history, the before-sharing step, Download with Open, Entries' Download icon | `11-cycle-report` (every state); `09-settings: export, leaveout, share`; `04-entry-detail: share, download, saved`; `07-plan: billshare, billdl, billsaved` | The PDFs match the samples in `design/pdf/` in English and Bangla, with Bangla joined correctly (07 section 12); the CSV opens in a spreadsheet with Bangla intact |
| M4.4 | M | Budgets (R35), with the 80% and 100% notifications (R46) | `07-plan: budgets, budget, budgetnew`; Home's budgets card | R35's Check (Tk 4,800 of Tk 6,000 brings the 80% notice) |
| M4.5 | M | Savings goals (R36): set aside before payday, goal money in your own accounts (08 decision 13) | `07-plan: goals, goalnew, goal, goaledit, saved` | A set-aside goal lowers free to spend; money moved to the goal isn't held back twice |
| M4.6 | S | Year view (R57) | `06-home-more: year` | The year's Spent and In equal the sum of its cycles |
| M4.7 | S | Weekly summary (R58) | `10-widget-notifications: quiet` | Friday's line matches last week's entries; its switch stops it |
| M4.8 | M | Release readiness: the borrowed low-end phone (Q3; 02 section 16, decision 2), money SMS on an Android 17 emulator (07 decision 4), the sample tests on Android's own regex engine (07 section 12), the real app icon, an update installed over an app with pages open (R8 renames the pages it saved), then 11's release checklist and F-Droid submission | — | 09's release checks pass; 11 takes over |

**If time runs short** (risk 4), cut from the end in 04's order: weekly summary (M4.7), year view (M4.6), savings goals (M4.5), budgets (M4.4), event tags (M3.7), receipt photos (M3.6). Each sits just before its stage's exit step, so a cut leaves no half-built feature behind. The two questions are never cut.

## 4. Seeing progress

**On the phone.** After each step, Claude Code installs the debug build on the OnePlus over adb, by USB or Wi-Fi. The debug app is called "Taka Kothay (test)" and has its own app ID (the release ID plus `.debug`) and its own data, so it never collides with a release install later *(my call)*. When the owner switches to a release build (11), a backup (R48) moves the data across.

- The debug key is committed (`app/debug.keystore`) *(my call)*. Every build, from this PC or from GitHub, then installs over the last one, and a reimaged PC doesn't force an uninstall that would lose the owner's data. Anyone can sign with it, so it signs only the test app; releases use 11's key.
- The debug build logs each SMS's result and the rule that matched, never the text, so Claude Code can read `adb logcat` when something goes wrong *(my call)*. Release builds log nothing about SMS.
- Each pull request's debug APK is also on its GitHub build page, for installing without the PC.

**What to try.** The pull request's Try this list holds the step's "done when" line plus a few things to poke, each with what should happen. Things the real phone can't do (a fake SMS, another Android version, a date moved forward) run on the emulator, shown on the PC with `scrcpy.bat`. With the sample month loaded there, a screen can be set beside its mockup state.

**Reporting what's wrong.** In the Claude Code session, one line each:

```text
Step M1.9, Entries › Filters. I did: … I saw: … I expected: …
```

A screenshot helps. Anything showing the owner's real money, names or numbers stays in the session; GitHub issues are public. Issues are for problems shown with made-up data, using the bug template. Claude Code copies data off the owner's phone (such as the debug app's database) only when the owner says yes that time, keeps it on the PC, and deletes it after *(my call)*.

**The test build's data.** Until M1 ends, a database change may clear the test build's data; SMS entries come back with the next import, but hand-added entries and tags don't (owner decision 5). From M1's exit on, database version 1 is fixed, and every change ships a migration and its test (08, Q6).

**At each stage's end**, the owner gets a short stage note in the stage's last pull request: what's done, 09's exit check results, the risks reviewed (04 asks for this at every stage's end), and what changed in the docs. The owner decides whether the next stage starts.

## 5. Local build and CI

### Gradle

- **One version catalog** (Gradle's single list of versions), `gradle/libs.versions.toml`, holds every plugin and library version from 07 section 11, test libraries included. Repositories are Google's and Maven Central only *(my call)*: everything F-Droid's build server can fetch.
- **`settings.gradle.kts`** includes `:app`, `:core` and `:sms`.
- **`:core`**: Kotlin's JVM plugin, no dependencies (07 section 2), compiled against Java 8's library (`-Xjdk-release=1.8`).
- **`:sms`**: Kotlin's JVM plugin and the serialization plugin, ktoml and kotlinx.serialization, uses `:core`, the same Java 8 rule. Its tests pass Java's Unicode regex flag (07 section 3).
- **`:app`**: AGP 9.5.3 with built-in Kotlin (no `kotlin-android`), the Compose compiler plugin, KSP and Room's plugin writing schemas into `app/schemas/`; min 26, target 36, compile 37.2; uses `:core` and `:sms`. Release builds shrink with R8, Android's code shrinker, in full mode and drop unused resources. Lint (Android's code checker) treats `MissingTranslation` as fatal (07 section 5). `generateLocaleConfig` is on. Two rules come from F-Droid (11 sections 2 and 7): `versionCode` and `versionName` are written as plain numbers in the build file, never worked out by code, so F-Droid's update check can read them; and Google's dependency-info block is switched off (`dependenciesInfo`, both for the APK and the bundle), because F-Droid's scanner rejects an APK that carries it.
- **`ciCheck`** *(my call)*: one task that runs everything GitHub runs, so the PC and GitHub never disagree. It runs the JVM and Android unit tests, lint, the debug and release builds, and the checks 07 and 08 ask for: the network scan of the release app (Q1), the 10 MB size limit (Q3), and the search for `fallbackToDestructiveMigration` (08). 09 lists what each covers and adds its own.

| Command (on the PC) | What it's for |
| --- | --- |
| `gradlew :core:test :sms:test` | Money rules and every sample, in seconds |
| `gradlew ciCheck` | Everything, before every push |
| `gradlew :app:installDebug` | The debug build onto the phone; with the emulator also running, `ANDROID_SERIAL` picks the phone |

How long a build takes on this PC, measured at step 0.3 (21 Dec, the empty app): `ciCheck` took 7.5 minutes the first time, mostly downloads; about 2.5 minutes after a change to the build; 13 seconds with nothing changed. The release APK was 0.77 MB.

### GitHub Actions

Public repositories pay nothing for Actions on GitHub's standard runners (Q10).

**`ci.yml`**: on every push, on every pull request (forks too), and by hand.

1. Ubuntu runner. Check out; Java 17 (Temurin); Gradle's official setup action, which caches Gradle's downloads and build cache; the wrapper is checked against Gradle's published checksums. The cache is written from `main` only, so branches reuse it without filling the repository's cache space.
2. Install API 37 and build tools 36 if the runner image lacks them (and build tools 34.0.0 in `release.yml`, for signing).
3. `./gradlew ciCheck`.
4. Keep the debug APK and, on a failure, the test reports, for 14 days *(my call)*. The test names carry their R-number, such as `R22 cash not itemised is 1,800`, so the owner can read the run's list of passed Checks *(my call)*.
5. A newer push to the same branch cancels the run before it. The workflow can only read the repository.

If 09 puts tests on an emulator in CI, they run as a second job, so the first answer still comes fast.

**`release.yml`**: on a version tag. It runs the same `ciCheck`, then builds the release and signs it with `apksigner` from build tools 34.0.0, using the key from GitHub's secrets (F-Droid's signature copy fails on APKs signed by 35 or newer; compiling stays on 36, 11 section 4), then hands over to 11's process (the GitHub Release, F-Droid). What happens after the build is 11's.

**Pinning** *(my call)*: only GitHub's and Gradle's own actions, plus any emulator action 09 needs, each pinned to a commit, because this app reads SMS. Dependabot proposes the updates (section 2.4).

**Time budget** *(my call)*: under 10 minutes for `ci.yml`'s first job once the cache is warm; the first run is slower, because it downloads everything. If a run passes 10 minutes, look at caching first. Tests are never dropped to save time.

## 6. Keeping docs and mockups in step

| What | Owned by | Once code exists |
| --- | --- | --- |
| Why, who for, success measures | `01-brief.md` | Same |
| Requirements, their stage and Check | `02-requirements.md` | Same; the tests cite its numbers |
| Spike results | `03-spike-results.md` | Same |
| Risks | `04-risks.md` | Reviewed at each stage's end |
| Flows | `05-user-flows.md` | Same |
| Bangla words | `06-bangla-glossary.md` | Words still come from 06; `values-bn/strings.xml` holds the app's text |
| Parts, background work, libraries | `07-architecture.md` | The version catalog holds the versions; 07 section 11 is brought in line at each stage's end, with the reason for any change |
| Tables and migrations | `08-data-model.md` | `app/schemas/` holds the exact schema; 08 changes in the same pull request as a migration |
| Tests, devices, exit checks | `09-test-plan.md` | Same |
| Repository, order of work, CI | This file | GitHub milestones hold each step's status |
| Signing, versions, publishing | `11-release.md` | Same |
| The look | `design/mockups/` with `kit.html` and `instrument.css` | Each screen step follows its mockup states |
| What the prototype gets wrong | `design/prototype-gaps.md` | Differences between app and mockup are listed here |

- **Docs change with the code.** A step that changes a decision changes its doc in the same pull request. A new requirement takes the next free number (R67 on) in its own section of 02, as R50–R66 did.
- **Where a decision goes.** In the owning doc's decisions table or its "Owner decisions" section, with the date. Until the owner agrees, it carries *(my call)*. The pull request lists the decisions it made, so the owner sees them before merging.
- **When code and doc disagree,** the wrong one is fixed in the same pull request; both are never left standing.
- **Mockups** aren't redrawn for every small difference. A screen that has to differ (an Android limit, such as the widget's fonts, 07 section 5) gets a line in `prototype-gaps.md` *(my call)*. A decision that changes what a screen does changes the mockup too, before or with that screen's step.
- **Bangla text.** Each screen step copies that screen's strings from the mockup's `bn/` files into `values-bn` (07 section 5); after that, `values-bn` is the app's text and the mockup files aren't kept in step *(my call)*.
- **Sample figures.** Tests, mockups and docs use the same sample month. The Tk 1,320 cash count that Home and Entries don't show yet (`prototype-gaps.md`) is settled before M2.6, so the payday answer's tests and the mockups agree.
- **After each stage,** 01's planning table, 04's review and 07 section 12's "Still to check" are brought up to date.

## 7. Schedule risks

| Risk (04) | How the order of work lowers it |
| --- | --- |
| 1 SMS wording | Real samples before any rule (0.2); samples run as tests from M1.2; Unread works from M1.6; collecting for M4's senders starts in M1; Help add this (M4.2) brings in more |
| 3 Battery managers | Spike part 2 first (0.1); catch-up is built in M1.6, before any screen; the background-reading status and help come in M1.13 |
| 4 Scope | Every stage ends in an app the owner uses; the cut list sits at the ends of M3 and M4; L steps ship in pieces |
| 6, 10, 11 Wrong sums, counted twice, wrong forecast | Every money rule is a JVM test with the Check numbers before its screen (M1.4, M2.1–M2.6); the forecast is measured over the owner's first cycle (M2.13) |
| 12 and Q6 Lost data | Database version 1 fixed at M1's exit; backup is M2's second step; migration tests from the first change |
| 18 Slow on cheap phones | The low-end virtual phone from 0.3; speed checked at every stage's exit; the borrowed phone before v1.0 (M4.8) |
| 20 Uneven Bangla | Strings from the glossary at each screen step; the owner reviews Bangla at each step and at M1's exit, not only at the end |
| 21 Work PC reimaged | The setup script (0.3); GitHub builds everything without the PC; the committed debug key |
| 22 Knowledge spread over chat sessions | Each step's issue and pull request hold its state, so a new session starts from them |
| 2, 14, 15, 17 Verification, signing key, F-Droid | Builds and adb installs aren't affected by verification (04); the rest is 11's |
| New: the newest tool versions not yet tried together | Proven in 0.3, M1.2 (ktoml) and M1.5 (KSP); 07 names the fallbacks (Kotlin 2.4.21, tomlj) |
| New: the sample set waits on the owner | The spike copies and masks it (0.2) instead of typing by hand; M1.1–M1.2 don't need it |
| New: the OnePlus is shared with other projects' tests | The phone is needed at 0.1, M1.6, each "real SMS" check and each stage exit; the emulator covers the rest |

## Owner decisions, 21 Dec (were open questions)

1. **App ID.** Android knows an app by its ID forever: it can't change after the first public build without becoming a different app. A domain costs money, so the free choice is one tied to your GitHub account.
   Decided *(owner, 21 Dec)*: `io.github.wahidalways.takakothay`, set in step 0.3.
2. **Your own bank and card in M1?** R5 puts banks in M4, but R24 (bank → bKash transfers) and R25 (cards) are M1, and they can't be checked on real SMS without your bank's file; 02 section 16 already says "yours first".
   Decided *(owner, 21 Dec)*: yes, and every other bank and wallet on your phone too: DBBL, BRAC Bank, ONE Bank, bKash, Nagad, Upay and gpay. R5 and M1.3 changed.
3. **Who merges each step?**
   Decided *(owner, 21 Dec)*: Claude Code merges each step's pull request once its check passes, then goes on with the next step (changed the same day from "you, with GitHub's Merge button"). A failing check is never merged.
4. **Copying your money SMS to the PC for the sample set (0.2)?** The spike would copy only SMS from bank and wallet senders; they're masked on the PC, you read every masked file, and the raw copy is deleted.
   Decided *(owner, 21 Dec)*: yes; it's quicker and more complete than typing samples by hand.
5. **Losing test data before M1 ends?** Until M1's exit, a database change may clear hand-added entries and tags in the test build; SMS entries come back with the next import.
   Decided *(owner, 21 Dec)*: accept it, so M1 moves fast; from M1's exit on, nothing is ever cleared.
