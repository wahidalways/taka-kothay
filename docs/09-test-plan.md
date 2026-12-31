# Taka Kothay: Test plan

Status: draft 1, 2026-12-21. Goes with 02-requirements.md.

How we'll know the app does what `02-requirements.md` says: which test checks each requirement, where it runs, which phones and Android versions are covered, the checks that need a person, and what must pass before a stage is called done. It's written for the owner and for contributors. The order of work, the repository and the GitHub pipeline are in `10-build-plan.md`; signing and publishing are in `11-release.md`. *(my call)* marks a proposal no requirement or owner decision settles. Examples use the project's sample month: today is Sun 20 Dec 2026, payday is Thu 24 Dec, and the cycle is 25 Nov – 23 Dec. Every tool named here is free (Q10).

## 1. The levels

A test is a small program that runs a piece of the app with known inputs and fails if the answer isn't the one expected. Most of ours never need a phone.

| Level | What it checks | Runs on | When |
| --- | --- | --- | --- |
| **Rule tests** (`:sms`) | Every sample SMS in every sender file, the parser's order, the fake check, masking | The PC's Java (the JVM), no phone | Every build, on the PC and on GitHub |
| **Money tests** (`:core`) | Every money and date rule, with the requirements' Check numbers and the sample month (section 2) | JVM | Every build |
| **App JVM tests** (`:app`) | The few `:app` classes that use no Android code: the backup file format and the rates request | JVM | Every build |
| **Database tests** | Room: the entry writer, queries, unique keys, migrations, what a backup holds | The emulator. These are *instrumented* tests: they run inside the app on a phone or emulator | Every pull request, in GitHub's emulator job on Android 8.0 *(my call)*; all virtual phones at each stage exit |
| **SMS replay** | The real SMS path: a script sends SMS to the emulator, then an instrumented check reads the database (4.5) | Emulator | Each stage exit, and after any change to the receiver or catch-up |
| **Screen tests** | A few Compose tests: the lock, hidden figures, the language switch, accessibility checks, the screenshot walk | Emulator | Each stage exit |
| **Build checks** | Lint (Android's code checker), the Java 8 rule, the network scan (Q1), permissions, size, schemas, sample files | Gradle, inside `ciCheck` (10 section 5) | Every build |
| **By hand** | What no test can see: real SMS, battery managers, TalkBack by ear, Bangla by eye, PDFs, Google's backup | The OnePlus, the emulators, the borrowed phone | As listed in section 9 |

Time budgets *(my call)*: the JVM levels under a minute together; the instrumented set under 10 minutes on one emulator; GitHub's emulator job, the second job 10 section 5 allows for, under 15 minutes.

**Rules for every test** *(my call)*:

- A test of a requirement's Check carries the number in its name, such as `R22 cash not itemised is 1,800` (10 section 5), so a failure names the requirement. A build check lists any R or Q with a Check that has neither a named test nor a hand check in this plan.
- `:core` never reads the clock or the phone's time zone: every rule takes today and now as inputs. Tests use Sun 20 Dec 2026, 1:30 pm in Dhaka (1797751800000). The JVM tests run with the default zone set to Pacific/Honolulu, so code that forgets Asia/Dhaka fails on every PC, not only on GitHub's UTC machines. `AppContainer` (07 section 5) holds the app's one clock, so instrumented tests can set the date.
- No test spends money. Real SMS come from the owner's ordinary payments.
- **Never run `connectedAndroidTest` on the OnePlus.** The owner's daily app is the debug build (10 section 4), and Gradle uninstalls the app after an instrumented run, which deletes its data. On the phone only read-only checks run, with the test APK installed by `adb install` and started by `adb shell am instrument` (7.2). Anything that uninstalls, clears data or restores runs on an emulator, except R62's Check (owner decision 2).
- Screenshots and logs from the owner's phone never go into a public issue (10 section 4). Public screenshots come from the emulator with the sample month.

## 2. Test data

### The sample month

One fixture (a fixed set of test data, the same on every run) holds the mockups' world, so every figure the mockups draw is checked by a test. It lives in `:core`'s test fixtures (Gradle's `java-test-fixtures`), which `:app`'s tests use too *(my call)*.

It holds the five accounts (bKash, Nagad, DBBL savings ••1234, DBBL card ••5678, Cash), the three cycles in 08, the entries of 25 Nov – 23 Dec with their SMS, the bills, loans, people, budgets and goals, Office transport (switched off, so Home's numbers hold) and the year 2026 cycle by cycle. Entries the mockups don't draw are filled in so the drawn totals come out *(my call)*. SMS texts use each sender's real wording once the masked samples exist (section 5).

It's loaded twice: as plain values for the money tests, and through the entry writer into Room for the database tests. Both must give the same figures, so a wrong query can't hide behind a right sum.

**The cash count.** Sunday's count makes a Tk 1,320 "Cash, not itemised" entry (08). Home and Entries were redrawn with it on 21 Dec (owner decision 1), so the fixture and the mockups agree on every figure below.

| Figure | The fixture, as the mockups draw it |
| --- | --- |
| Money now | Tk 9,600: bKash 3,240 + DBBL savings 4,450 + Nagad 1,150 + Cash 760 |
| Bills before payday | Tk 3,550: Link3 1,050 (Tue 22), Phone EMI 2,500 (Wed 23); the overdue DPS isn't held back |
| Free to spend, days, per day | Tk 6,050; 4 days (Sun–Wed; payday Thu 24 Dec, learned from Thu 24 Sep); Tk 1,512 a day |
| Stale balance (R30) | "Nagad balance from 9 days ago" |
| Spent, In, entries | Tk 39,960, Tk 47,000, 95 entries, Tk 2,145 today |
| Pace | Tk 1,336 a day (Tk 34,730 ÷ 26) |
| Left on payday | About Tk 700 |
| Can I afford it? Tk 500, Tk 3,000 | About Tk 200 left; short by about Tk 2,300 around Wed 23 Dec |
| Bills category, Fees | Tk 5,230, left out of the pace; the cash out's Tk 37 under Fees |
| Own transfer (R24) | DBBL Tk 2,000 at 11:19 am and Add money at 11:20 am, Sat 19 Dec: one transfer, Spent unchanged. DBBL Tk 20,000 out and BRAC Tk 20,000 in a day later: the same. Two debits of Tk 500 and one Tk 500 in: asked |
| Cash wallet (R22) | Tk 140 + 2,000 − 60 = Tk 2,080 expected; Tk 760 counted; Tk 1,320 not itemised |
| Balance check (R60) | 08's bKash rows: Tk 450 missing at Daraz, the rest follow; SMS in another order and two with the same balance are no gaps; one waits for an unread SMS and a day |
| Family and people | Family support Tk 6,000 (Ammu); Rafi owes Tk 500, Sumi Tk 2,000; you owe Tanvir Bhai Tk 3,000, due 5 Jan, not held back |
| Compare, budget, goals | Food Tk 9,820, "Tk 900 more than last month"; Groceries Tk 7,350 of 8,000 sends the 80% notice once and not the 100%; Eid gifts Tk 4,000 a cycle, Emergency fund Tk 3,000 |
| Year and history | 2026: spent ৳৪,৯৬,৮৯০, in ৳৫,৮৭,০০০, family ৳৮০,০০০; Link3: 11 payments, Tk 11,550 |
| Office transport on (R64) | Tk 600 set aside; Tk 5,450 free; Tk 1,362 a day |
| Rickshaw deleted (R66) | Wallet Tk 760 as counted, Tk 1,380 not itemised; 46 days left on Sun 3 Jan, when Restore makes it Tk 1,320 again; left alone, gone for good Thu 18 Feb 2027 |

**For the records a browser gets (13)** there's a smaller sample, `SampleData.kt`: two made-up months whose sums can be checked by hand, with what they become in `sample-records.json` *(my call)*. The full fixture above is still to come.

### The Check cases

A Check with its own numbers is its own small test, apart from the sample month: R22 (Tk 5,000 out, Tk 3,200 logged, a count of Tk 0), R25, R29 (Tk 850 a day, about Tk 1,500 left), R35, R38, R40, R51 (short by about Tk 1,500), R52, R54, R63 and the others in section 3.

### Two years of data

For Q3's speed checks: the sample month repeated 24 times, dated back a month each time, about 2,300 entries (08) *(my call)*. A test helper loads it on an emulator or a debug build; it never ships in the app.

## 3. Requirements to tests

Levels as in section 1. The stage is the requirement's own (02 section 13).

| Req | The test asserts | Level | Stage |
| --- | --- | --- | --- |
| R1 | Refused: Home with the banner; allowed from it: the import starts | Screen (`adb shell pm revoke`); hand for Android's popup | M1 |
| R2 | 6 months in under 20 s on the OnePlus | Hand (the debug build logs start and end); database: 1,000 SMS from a list, as an early warning | M1 |
| R3, R4 | Within 5 s after `am kill`; after a force-stop, on the next open | Replay; hand | M1 |
| R5, R6 | Each sender's real samples pass; a broken one fails the build by name | Rule; build | M1 (bKash, Nagad), M4 (the rest) |
| R7 | Every field of every sample, and stored as read | Rule; database | M1 |
| R8, R9 | An OTP is Ignored; changed wording lands in Unread | Rule; replay | M1 |
| R10 | No digit of a phone, account or transaction number in the preview | Rule; hand | M4 |
| R11 | Import twice: the count stays; live and catch-up make one entry | Database; replay | M1 |
| R12 | "Balance Tk 4,210.50" sets 421050 and the SMS's time; a balance never goes backwards | Rule; database | M2 |
| R59 | "received Tk 5,000" from 01800000000: no entry, the warning | Rule; replay; hand (sound) | M1 |
| R60 | 08's bKash chain; the wait for an unread SMS; a gap filled, left and opened again | Money; database; replay | M2 |
| R13–R16 | Starter categories; tag once and the earlier ones; one-offs kept; named numbers | Money; database | M1 |
| R17, R22, R24, R25 | Fees; the Cash wallet (Tk 1,800 not itemised, Tk 5,000 spent); a transfer shown once; cards Tk 10,000 | Money; database | M1 |
| R18, R19 | Home's lower half and a category page from the sample month | Money; screen walk | M1, M2 |
| R20 | Hidden entries out of every total; SMS entries can't be deleted; "2 hidden entries" | Money; database | M1 |
| R21 | Found by name, number, amount, note and tag, across cycles | Database | M1 |
| R23 | A cash spend in under 10 s | Hand (stopwatch) | M1 |
| R66 | The rickshaw: Tk 60 back in the wallet, or with a count since Tk 760 and Tk 1,380 not itemised; 46 days left, gone Thu 18 Feb 2027; a restored category takes back its entries | Money; database | M1 |
| R26–R28 | Salary found and asked once; the weekend rule; no fixed day; the three kinds of cycle | Money | M1 (calendar), M2 |
| R29, R30, R51 | Tk 850 a day and about Tk 1,500; short by about Tk 1,500; section 2's figures; stale balances | Money | M2 |
| R50 | Payday the 25th, nothing by the 26th: "Salary not arrived yet", and the old cycle stays open | Money; replay #11 | M2 |
| R31–R34, R52 | A bill-pay SMS marks DESCO paid; within 20% and 10 days; overdue; "7 of 12 paid", then gone | Money; rule; hand (reminder) | M2 |
| R44, R53 | The widget's figures; Tk 60 in two taps plus the amount, past the lock | Money; hand | M2 |
| R54 | Tk 5,300, then Tk 6,200: "Tk 900 more than last month" | Money | M2 |
| R61 | No backup for 30 days: the reminder, monthly | Money | M2 |
| R48, R56, R62 | The same totals after a restore; unreadable without the password; the Google copy offered after a reinstall | App JVM; database; hand | M2 |
| R64 | Tk 600 set aside; nothing on 8–11 Mar 2027; one entry a day at about 9 pm | Money; hand | M2 |
| R37–R40 | Loans and part repayments; loans out of Spent; due-date reminders; Family support Tk 5,000 | Money; hand (reminder) | M3 |
| R41 | Photos with no camera permission | Build; hand | M3 |
| R42, R65 | Hide salary's Check and Hide balances; 5 seconds; TalkBack | Money (figure marks); rule (the balance inside SMS text); screen | M3 |
| R45 | Tap Food on the notification: tagged, app not opened | Database; hand | M3 |
| R55 | The trip's total across three entries | Money | M3 |
| R63 | USD 500 is ৳61,200; offline ৳60,950 with the rate's date; rounding; the bank's taka figure; currency stored from M1 | Money; app JVM; database; hand | M1 (stored), M3 |
| R35, R36 | The budget notice at 80%, once; Eid gifts Tk 4,000 a cycle | Money | M4 |
| R57, R58 | The year's lakh totals; "Last week Tk 4,300, most on Food (Tk 1,900)" | Money | M4 |
| R43 | Lock, recents, screenshots, Forgot PIN (section 8) | Screen; hand | M1 |
| R46 | "You'll run short" once when the forecast flips; each type's off switch | Money; hand | M2–M4 |
| R47 | The formatters; `MissingTranslation`; no English left on any screen in Bangla | Money; build; hand | M1 |
| R49 | Excel contents; PDFs in both languages | Database; hand | M4 |
| Q1 | Only the rates client connects; the exact request; 0 B with taka only | Build; app JVM; hand | M1, M3 |
| Q2 | Every flow in airplane mode; rates from the last fetch, or typed | Hand; database | M1–M3 |
| Q3 | 1 s and 2 s to open; 100 ms to switch cycles; under 10 MB | Build (size); database (query plan); hand | M1, M4 (low-end) |
| Q4 | Under 1% a day; only the three daily wakes | Hand | M2 |
| Q5 | Known senders never dropped; the reading report | Rule; hand | M1 |
| Q6 | Every migration; never destructive; schemas unchanged; install over | Database; build; hand | M1 on |
| Q7 | Java 8's library; `NewApi`; every instrumented test on Android 8.0 | Build; database | M1 |
| Q8 | Labels, touch targets, contrast, largest font; TalkBack by ear | Screen; hand | M1 on |
| Q9 | No closed-source library: each new library's licence read before it's added; F-Droid's own scan (11-release) | Hand | M4 |
| Q11 | Light, Dark, System, and Battery saver on Android 8–9 | Screen walk; hand | M1 |

## 4. What each level checks

### 4.1 Rule tests (`:sms`)

- **One test per sample**, named by file, number and first words ("bkash.toml #3 Payment Tk 640.00 to SHWAPNO…"). It checks the result and every expected field; a failure prints what was expected and what was read (R6, R7, risk 6).
- **File checks.** Every file parses, or the error names the line. Every entry rule has at least one sample, and no sample matches two entry rules (07 section 3). Phone numbers follow 10 section 2.3's mask. Three more *(my call)*: every `addresses` value is a name or short code, never an ordinary number, which would switch R59 off for that sender; no pattern holds an unescaped `}`, which Android refuses but the JVM accepts (07 section 3); each sample says whether it's real wording or made up, and the every-rule check counts only real ones.
- **Changed wording.** For each entry rule, one made-up sample with a word changed must land in Unread, not vanish (R9 Check) *(my call)*.
- **Nothing lost (Q5).** For every sample and every changed copy, an SMS from a known sender is an entry, Unread or Ignored, never "not a money SMS".
- **The regex engine.** The JVM tests pass Java's `UNICODE_CHARACTER_CLASS` flag, so `\d`, `\w`, `\b` and `(?i)` behave as on Android (07 section 3). The same samples also run on the emulator with no flag, on Android's own engine, at every stage exit *(my call: 07 asks only for the first release check)*.
- **Bangla digits** in an SMS read as 0–9. Any sender that writes in Bangla (A1) gets Bangla samples.
- **Fakes (R59).** "You have received Tk 5,000…" from 01800000000 is Fake; a friend's "send me Tk 500 on bKash" is nothing (07 section 3, step 5).
- **Masking (R10).** Run over every sample: no digit of a phone, account or transaction number survives, and amounts after Tk, BDT or ৳ stay.
- **Codes** in Ignored SMS are blacked out before they're stored (08).

### 4.2 Money tests (`:core`)

Every Check in section 3, the sample month, and these edges *(my call)*:

- **Dates:** a due day of 31 in a 30-day month and in February; a cycle across New Year; the Friday or Saturday payday learned, set by hand and by the starting rule (R26); an SMS at 11:59 pm and one at 12:01 am Dhaka time; 0 days to payday on payday and while the salary is late (R50); 29 Feb 2028.
- **Rounding:** safe per day rounds down (Tk 1,512.50 is Tk 1,512); "about" goes to the nearest Tk 50 (Tk 706 is about Tk 700), a tie going up *(my call)*; goal shares round up to the whole taka; currencies round half up (USD 19.99 at 122.40 is ৳2,446.78); switching to US dollars at ৳123.00 makes Shwapno USD 5.20, Link3 USD 8.54 and the TV USD 500.00 (08).
- **Empty and odd:** no accounts; cash only; an account that never sent a balance (R30); free to spend below zero; a cash count more than 7 days old (08 decision 3); a hidden entry that paid a bill, which counts as no payment (08).
- **Holidays:** the 2027 file has 29 holidays; Chaitra Sankranti starts unticked; the two Eids say "May move a day"; Mon 8 to Thu 11 Mar make no daily-cost entry (R64 Check).
- **Formatters (R47):** ৳১,৫১২; ৳৪,৯৫,৫৭০; ১,০০,০০০; ৯৪টি লেনদেন; রবি, ২০ ডিসে and রবিবার, ২০ ডিসেম্বর; the day parts at their edges (4 am, noon, 3 pm, 6 pm, 8 pm); গত রাত ১২:১৪; and the English forms the mockups show.
- `:core` and `:sms` compile against Java 8's library (07 section 2), so `LocalDate.ofInstant` fails the build, not a phone (10, M1.1).

### 4.3 App JVM tests

- **The backup file (07 section 7).** A known-answer test: a fixed password, salt, file key and nonce must give fixed bytes. It runs on the JVM and again on the emulator, so Android's crypto and Java's agree. The readable header holds only the marker, format version, date, salt, round count and locked file key. The tamper and nonce tests are in section 8.
- **The rates request (07 section 8).** The exact URL, the `TakaKothay` User-Agent, no cookies, no body. From M3, a real Frankfurter response saved by hand is parsed too, so a changed format shows up (07 section 12).

### 4.4 Database tests

- **The entry writer** with the sample month: section 2's figures; loaded twice, the count stays (R11); two SMS creating one new account at the same moment make one account (08's key); the transfer pair (R24); the balance check, including the wait for an unread SMS (R60); a balance never going backwards (R12); bill matching (R33); hidden and deleted entries out of every total; the 60-day and 30-day clean-ups (R66, R8).
- **Queries.** A cycle's entries are read through the `occurredAt` index, checked in SQLite's query plan, so Q3's 100 ms holds as data grows *(my call)*. Search (R21).
- **Migrations (08).** Each step with the example data, then every step from the first released version; the copy made before upgrading, with its `-wal` and `-shm` files, deleted after the next good open; an older backup restored through the migrations; a newer one refused.
- **On Android 8 too.** Android 8 has an older SQLite than newer phones (07 section 7 already avoids `VACUUM INTO` for this reason), so SQL that works on Android 15 can fail there. That's why GitHub's emulator job uses Android 8.0 *(my call)*.
- **What a backup holds (R48, 08):** no Ignored or fake SMS, no PIN, no `backupKey`, no `backupFolder`; the language is in it.
- **Excel (R49):** Bangla intact, only the days picked, a shop named `=1+1` stays text, and with Hide salary chosen, no salary figure anywhere in the file. SMS text, numbers and transaction IDs are there only when switched on.

### 4.5 SMS replay

A script on the PC *(my call)* sends SMS with `adb -s emulator-5580 emu sms send <sender> "<text>"`, which delivers an SMS from any sender name (03), then starts an instrumented check that reads `sms_message` and `entry`. `adb shell am kill` stands in for a swipe from recents or the phone killing the app; `adb shell am force-stop` is a force-stop.

| # | Before | SMS sent | Expected |
| --- | --- | --- | --- |
| 1 | App open | bKash payment | Entry and its notification |
| 2 | `am kill` | bKash payment | Entry within 5 s: `statusAt` minus `receivedAt` (R3) |
| 3 | `am force-stop` | Nagad payment | Nothing until the app opens, then the entry, with no payment notice (R4; 07 section 4) |
| 4 | — | #1's SMS, seen again by catch-up | Still one entry (R11) |
| 5 | — | bKash one-time code | Ignored, code blacked out (R8) |
| 6 | — | bKash payment with a word changed | Unread; Home says 1 SMS needs a look (R9) |
| 7 | — | "You have received Tk 5,000…" from 01800000000 | No entry; the warning, with sound (R59) |
| 8 | — | "send me Tk 500 on bKash" from a number | Nothing stored |
| 9 | — | A bank SMS over 160 characters | One entry from the joined parts |
| 10 | M2 | The bKash chain, Thu to Sun, Daraz read as Tk 50 | Tk 450 left with no SMS (R60) |
| 11 | M2; emulator date Sun 27 Dec | The DBBL salary SMS | The cycle ends 26 Dec; the next starts 27 Dec (R50) |
| 12 | Android 8; app set to Bangla, then `am kill` | bKash payment | The notification is in Bangla (07 section 5) |
| 13 | Android 17 | A code in Android's WebOTP format, then a payment | Android holds the code, and catch-up doesn't count it as missed (07 sections 4, 11); the payment arrives |

### 4.6 Screen tests

Few, because they're slow *(my call)*:

- **Lock (R43):** PIN, wrong PIN, locked after its time away (on the test clock), and while locked the recents cover: `FLAG_SECURE` on Android 8–12, the recents screenshot off on 13 and newer (07 section 9).
- **Hidden figures (R42, R65; 07 decision 7):** a hidden figure's screen-reader text is "Hidden. Double-tap to show", and its Bangla string; a tap shows the figure for 5 seconds, then it hides again. With Hide balances on, no screen-reader text on Home holds a balance.
- **Language (R47, flow H6):** Bangla at once, in the same app process.
- **Permission banner (R1):** with SMS refused by `adb shell pm revoke`, Home shows the banner.
- **Accessibility (Q8):** Google's open-source Accessibility Test Framework runs on every main screen with the sample month, at normal and the largest font size: missing labels, small touch targets, low contrast.
- **Screenshot walk:** every main screen in English and Bangla, light and dark, saved for the owner's review (risk 20). They aren't compared with stored pictures, which break with every emulator update *(my call)*.

### 4.7 Build checks

10 section 5's `ciCheck` already runs the network scan (Q1), the 10 MB limit (Q3), the search for `fallbackToDestructiveMigration` (08) and fatal `MissingTranslation` (07 section 5). This plan adds *(my call)*:

- **Lint:** `NewApi` fatal too, so `:app` can't call Java or Android code that Android 8.0 lacks (Q7); the plural and format-string checks fatal, because a Bangla string with a wrong placeholder crashes only in Bangla.
- **The Q1 scan** (07 section 8) runs on the shrunk release app. Its allow-list is a file in the repository, and adding to it needs the owner's review.
- **Permissions:** `apkanalyzer manifest permissions` (in the SDK's command-line tools) must print exactly 07 section 9's list: no `INTERNET` before M3's rates client, never `CAMERA` (listed, it blocks the camera app, 07 section 7), no `FOREGROUND_SERVICE`. Exported parts match 07 section 9's list, plus any restart receivers the libraries add, each reviewed once into an allow-list. Plain HTTP is off.
- **Backup rules (07 section 7):** cloud backup and device transfer include only `files/google-copy/latest`; `allowBackup` is no on Android 8.
- **Schemas:** a build that rewrites a committed file in `app/schemas/` fails, because a table changed without a new database version (Q6).
- **Sample files** (4.1) and **requirement coverage** (section 1).

## 5. Sample SMS

Real samples are the only proof that a rule file reads real SMS (risk 1). 10 section 2.3 says how a sender file is added and how each SMS is masked; 10 step 0.2 says how the owner's own SMS are copied from the phone and masked on the PC.

- **Order (02 section 16):** the owner's own first: every bank and wallet on their phone (bKash, Nagad, Upay, gpay, DBBL, BRAC Bank, ONE Bank), before M1's rule files (10 step 0.2). Then 3–5 more banks from people the owner knows, plus Rocket, before M4 (R5).
- **How many** *(my call)*: every kind the sender sends (10 section 2.3's list), 3–5 of each common kind, and at least one each of: a fee, a missing balance, a reversal if there is one (R8), a long SMS, and anything in Bangla (A1).
- **From people the owner knows:** they send the SMS text in a chat of their choice; the owner masks it on the PC before it goes near the repository and deletes the chat copy *(my call)*. From M4, Help add this (R10) masks on their own phone.
- **Stored** as `[[sample]]` entries in the sender's own file, each with its `expect` line (07 section 3). Raw SMS are never committed (10 section 2.4).
- **A person reads every masked sample** before it's merged: the owner, for their own and for a contributor's pull request (risk 16). The sample-file checks (4.1) back that up.
- **How a broken rule fails the build:** a rule change that stops reading a sample fails `ciCheck` on GitHub, and `main` is protected, so the change can't be merged (10 section 2.2). The failure names the file, the sample and the field (R6 Check; shown once on a throwaway branch, 10 M1.2).
- **When a bank changes its wording,** the new SMS lands in Unread (R9). Its masked text becomes a new sample, which fails; the rule is fixed until old and new samples both pass. Old samples stay, because old SMS are read again on a new phone.

## 6. Phones and Android versions

### Virtual phones

Free Google APIs x86_64 images from the SDK manager, like `mt-spike` *(my call on the names)*. One runs at a time on the i7-1255U with 16 GB, always on port 5580 (`emulator-5580`) and shown with `scrcpy.bat` (03). About 1.5 GB of disk each *(estimate)*.

| Virtual phone | Android | RAM | Mainly for |
| --- | --- | --- | --- |
| `mt-26` | 8.0 (API 26) | 2 GB, 2 cores: also the low-end stand-in (risk 18) | The minimum (Q7): Java 8's time library, the older SQLite, Battery saver instead of System, no Google copy, the folder picker, `FLAG_SECURE`, the language when an SMS starts the app |
| `mt-28` | 9 | 3 GB | Battery saver as the third theme; the Google copy question only with a screen lock; app standby (07 section 6) |
| `mt-29` | 10 | 3 GB | The daily backup through MediaStore into `Documents/` (07 section 12) |
| `mt-31` | 12 | 3 GB | The last version where the lock blocks screenshots; Android 12's backup rules |
| `mt-33` | 13 | 3 GB | The notification popup right after the SMS popup (07 decision 1); per-app language in the phone's settings; the recents cover with screenshots working |
| `mt-spike` | 15 | 3 GB | The everyday emulator; restricted settings for downloaded APKs; drawing under the system bars (03) |
| `mt-36` | 16 | 3 GB | The target version (36) |
| `mt-37` | 17 | 3 GB | The 3-hour hold on SMS with codes (07 section 11) |

A virtual phone runs on the laptop's processor, so `mt-26` shows memory trouble, not a cheap phone's speed. That's what the borrowed phone is for.

### What each version adds

| Android | Checked by hand | Stage |
| --- | --- | --- |
| 8.0 | Theme offers Battery saver; setup hides the Google copy question; the folder picker opens once at Documents; while locked, screenshots and scrcpy show black (that's `FLAG_SECURE` working, not a bug); notification, widget and tile in Bangla | M1 on |
| 9 | Battery saver theme; with no screen lock set, setup hides the Google copy question (07 section 7) | M1, M2 |
| 10 | The daily backup lands in `Documents/Taka Kothay` with no prompt; after a reinstall, restore through the file picker | M2 |
| 12 | While locked, screenshots blocked and recents covered | M1 |
| 13 | The notification popup follows the SMS popup on the same screen; refusing it leaves the app working; the app's language changed in Android's settings changes the app | M1 |
| 14 | The OnePlus: section 7 | M1 on |
| 15 | Restricted settings (below); nothing hidden under the status or navigation bars | M1 |
| 16 | The full instrumented set on the target version | Each stage |
| 17 | Replay #13. At M4, every real sample on a test build that targets 37 *(my call)*: any money SMS held back goes into risk 9; the target stays 36 for v1.0 (07 decision 4) | M1, M4 |

**Restricted settings on Android 15** (07 section 12; flow A1 step 3):

1. Copy a release-built APK into the emulator's Downloads (`adb push`) and open it from the Files app. If the image has a browser, also download it from the PC (Python's `http.server`; the emulator reaches the PC at `10.0.2.2`).
2. Setup's Allow SMS access gets "Restricted setting" instead of Android's popup. Setup notices and shows the steps; following them (App info › ⋮ › Allow restricted settings) brings the normal popup.
3. Installed through Obtainium from a GitHub pre-release (11-release), and later through F-Droid's client (M4), the normal popup comes at once.
4. `adb install` skips the restriction (07 section 9), so it can't be used for this check.

### The owner's OnePlus 9RT (Android 14)

Installs go over adb by USB or Wi-Fi (10 section 4). The daily app is the debug build, so the phone gets only read-only checks (section 1). The phone is shared with other projects' tests (10 section 7): always name it with `-s`, and start scrcpy only with `scrcpy.bat`.

### The borrowed low-end phone (Q3; owner decision, 02 section 16)

One day, at the start of M4 *(my call: everything heavy exists by then, and M4 still has time to fix what it finds)*. Best is a brand common in Bangladesh with its own battery manager, such as Xiaomi, Realme or a Samsung A model (risk 3) *(my call)*.

- The debug build with the two-year data set for the speed checks; and, only if the lender agrees, a downloaded release-built APK, as users get it, reading their own SMS.
- Cold open under 2 s, the median of 10 (`adb shell am start -W -S`, or a stopwatch if USB debugging stays off).
- A cycle switch with two years of data (Q3: 100 ms; a visible wait fails); scrolling Entries; Home with the payday line.
- The backup password's wait (600,000 rounds, 07 section 7) and a restore, timed.
- A Bangla PDF cycle report, timed.
- R3 with the lender's next real payment, after a swipe from recents: a fake SMS can't be sent to a real phone.
- Before handing it back: uninstall, and switch USB debugging off if it was turned on.

## 7. Real-world checks

### 7.1 Spike part 2 (10 step 0.1)

03's table plus 07 section 12's three spike checks: installing from Files and allowing SMS (A5), Truecaller (A4), the 6-month read time (R2), capture after a swipe and hours later (A6), live and inbox sent times in the same minute (the fingerprint), the process start inside R3's 5 seconds, and Auto Backup for a hand-installed APK. Results go into 03.

### 7.2 Daily use on the OnePlus

From M1's exit:

- **Nothing missed (Q5; brief success measure 1).** A read-only check, `ReadingReport`, started with `adb shell am instrument` against the installed debug app, compares the inbox's SMS from known senders with `sms_message`. It prints counts by sender and status, and the inbox row numbers of anything missing, never text *(my call)*. Every SMS of the week must be somewhere (10, M1.16).
- **Read right (measure 2).** From the same report: Unread, plus amounts the owner fixed, plus types changed by hand, is at most 5% of the money SMS.
- **Battery managers (risk 3).** R3 after a swipe from recents, a few hours later and overnight: first with OnePlus's default settings, which new users get, then with the help screen's settings. The help screen's OnePlus steps must work as written. Results go into risk 3.
- **After the phone was off.** Airplane mode for an hour, then a burst of SMS: each read once. After a restart, the 9 am and 9 pm alarms and the midnight job are set again (`adb shell dumpsys alarm`, `dumpsys jobscheduler`). After a night switched off, the missed backup and daily cost are each done once (07 section 6).
- **Dual SIM.** An SMS on the second SIM is read and keeps its SIM (`subId`). Two bKash numbers make two accounts (07 decision 2), checked on any phone that has them; see the note on 08 at the end.
- **Battery (Q4).** Under 1% a day in Android's battery screen over a normal week; `dumpsys alarm` and `dumpsys jobscheduler` show only the two alarms and the one job of 07 section 6; the 9 pm daily-cost entry or question comes around 9 pm (R64).
- **Online (Q1).** App info › Mobile data and Wi-Fi shows 0 B for the app until another currency is used.
- **Speed.** Opens in under 1 s (Q3); both questions show within 5 s of the tap, lock included (measure 3).
- **Tagging (measure 5).** In week 3, most new entries arrive already tagged.
- **The forecast (measure 4).** Ten days before payday, note the "about Tk X left"; on payday, compare it with what was left, as the cycle switcher shows. Within Tk 1,000 passes.
- **Each SMS rule on real SMS:** a balance (R12), a transfer pair (R24), a bill matched (R33) and a balance check (R60), each seen at least once.

### 7.3 07 section 12's "Still to check"

| Still to check | Where | Stage |
| --- | --- | --- |
| Bangla joins correctly in `PdfDocument` | PDFs (7.4) | M4 |
| Android 10 accepts the backup in `Documents/` | `mt-29` | M2 |
| Auto Backup returns the Google copy for GitHub and F-Droid installs | Spike part 2 (7.1); again with the real app on the OnePlus (owner decision 2); an F-Droid install at M4 | 0, M2, M4 |
| Live and inbox sent times share a minute | Spike part 2; replay #4 | 0, M1 |
| The process starts well inside 5 s | Spike part 2; replay #2 on `mt-26` | 0, M1 |
| Restricted settings on Android 15 | Section 6 | M1; Obtainium once a pre-release exists; F-Droid at M4 |
| The samples on Android's regex engine | Each stage exit (4.1) | M1 on |
| KSP and ktoml with Kotlin 2.5.0 | 10 steps M1.2 and M1.5 | M1 |
| Frankfurter's exact response and its BDT source | Fetched by hand and saved for the test (4.3) | M3 |

### 7.4 By eye and by ear

- **Bangla (R47, risk 20).** The screenshot walk, then every screen of 05's screen list on the OnePlus in Bangla: no English left except SMS text and names as they came (06); the glossary's words; letters joined; digits even (Noto Sans Bengali, 07 section 5); the widget. The owner reviews every Bangla screen.
- **PDFs (R49).** A cycle report, an entry as a PDF and a picture, and a bill's history, in both languages, exported on the emulator and on the OnePlus and opened on the PC beside `design/pdf/`: joined letters (ক্ষ, ন্ত, স্ব), digits, ৳, dots where the copy hides figures, "Not an official receipt", and A4 printing.
- **Excel:** opened in LibreOffice Calc and Google Sheets, Bangla shows correctly.
- **TalkBack (Q8)** on the OnePlus: every control speaks a label; a hidden figure says "Hidden. Double-tap to show", a double-tap reads the figure, and 5 seconds later it hides again (07 decision 7); the split bar under Money now says nothing (Home mockup notes).
- **Largest font (Q8):** `adb shell settings put system font_scale` at the top of each version's range (1.3 on Android 8, 2.0 on 14 and newer): nothing cut off or overlapping, in both languages.
- **Light and dark (Q11):** System, Light and Dark switch live; Android 8–9 offer Battery saver; the widget follows the app.
- **Colour (Q8):** "short" is always said in words, never only in red.

## 8. Security and privacy checks

| What | How | Level | Stage |
| --- | --- | --- | --- |
| A backup can't be read without its password (R56) | A backup of the sample month is searched, as UTF-8 and UTF-16 text, for every name, SMS phrase, transaction ID and amount in the fixture, and for the zip and SQLite file markers: none found; only the header's date reads. Then R56's Check as written: open the file in Notepad | App JVM; hand | M2 |
| Wrong password | Refused with a plain message; nothing replaced | Database | M2 |
| Tampering | A changed header byte, a changed byte in a piece, two pieces swapped, the last piece dropped, the file cut short: each refused (07 section 7) | App JVM | M2 |
| No nonce used twice | Seven daily files of the same data carry seven different file keys, unwrapped in the test; inside a 2.5 MB file (three 1 MB pieces, photos on), every nonce is its piece number plus the last-piece mark, all different | App JVM | M2 |
| The same crypto on phone and PC | The known-answer test on the JVM and on the emulator (4.3) | App JVM; database | M2 |
| The nightly backup while the phone is locked | `mt-spike` with a screen lock, locked, the midnight job forced (`adb shell cmd jobscheduler run -f <package> <job id>`): a new file appears. With the Keystore key deleted by the test, the app asks for the password once and skips the automatic backup until then | Database; hand | M2 |
| The password's wait | 600,000 rounds timed on `mt-26` and on the borrowed phone; over 5 seconds goes to the owner *(my call)* | Hand | M2, M4 |
| A restore keeps this phone's lock (H4; 08) | Back up, change the PIN, restore: the current PIN still opens it; the file holds no `pinHash`, `backupKey` or `backupFolder` | Database | M2 |
| Forgot PIN (H4) | With fingerprint (`adb emu finger touch 1` on the emulator), it opens and the PIN can be changed. Without: clear the app's data in Android's settings, restore, and the data is back with no lock. Emulator only | Hand | M2 |
| The lock (R43) | Locks after 5 minutes away; opening it is enough for hidden figures until an eye hides them, and the reports ask once (R43); the tile's and widget's pad shows nothing but the pad; with the phone locked, the tile asks to unlock it first (07 section 9) | Screen; hand | M1, M2 |
| Recents and screenshots (R43) | While locked, recents shows a plain cover on every version; screenshots and scrcpy show black on Android 8 and 12 and work on 13, 14 and 15. With no lock set, both are normal | Screen; hand | M1 |
| The lock screen | Notifications show only their kind, never an amount; only the fake-SMS warning makes a sound (07 section 9) | Hand: `mt-26`, the OnePlus | M1 |
| The PIN kept only as a hash | The settings file's bytes hold no PIN digits | Database | M1 |
| Nothing personal kept | A personal SMS leaves no row (replay #8); codes blacked out (4.1) | Replay; rule | M1 |
| What goes online (Q1) | The release-app scan and its allow-list (4.7); the exact rates request (4.3); rates fetched only with another currency in use, at most once a day and only while the app is open (07 section 8); updates looked for at most once a day, and not once that's turned off; with taka only, 0 B in App info after a week; Help add this opens the browser, and the scan finds no WebView | Build; app JVM; hand | M1, M3 |
| Permissions and open doors | 4.7 | Build | M1 on |
| Public text | Masked samples (section 5); Help add this's preview (R10); no real data in issues (10 section 2.4) | Rule; hand | M1, M4 |

## 9. Stage exit checks

A stage is done when all of these pass. The list is copied into one GitHub issue per stage ("M1 exit checks") and ticked there, with emulator screenshots only *(my call)*; 10's milestone closes after it.

**Every stage:**

1. `ciCheck` and GitHub's emulator job pass on `main`.
2. Every section 3 row of this stage and the earlier ones: its test passes, or its hand check is ticked.
3. The instrumented set, the replay and the samples on Android's engine pass on `mt-26`, `mt-33`, `mt-spike` and `mt-37`.
4. The owner has reviewed the screenshot walk in both languages and themes (risk 20); TalkBack and the largest font are done on the new screens.
5. No open S1 bug (section 10); each open S2 has the owner's OK.
6. Risks reviewed (04); 07 section 12 brought up to date (10 section 6).

**M1, the owner uses it daily:**

- Spike part 2 done and A4–A6 answered (10 step 0.1).
- bKash, Nagad and the owner's bank and card files, with real samples of every kind found (10 steps 0.2 and M1.3; the bank and card in M1 are 10's owner decision 2).
- Restricted settings on Android 15, the notification popup on 13, and screenshots by version (section 8).
- A week of daily use on the OnePlus: the reading report shows nothing missing (7.2); R3 after a swipe; R4 after a force-stop; 0 B online; opens in under 1 s; the APK under 10 MB.

**M2, both questions answered:**

- Section 2's figures at both levels, after the cash count is settled (owner decision 1; 10 section 6).
- Backups: R48's Check on the emulator and R62's on the OnePlus (owner decision 2); section 8's backup rows; MediaStore on `mt-29`; the folder picker on `mt-26`; after a restore, the warning about hand-added entries (07 decision 8) and the one-time SIM question (07 decision 2).
- The daily wakes: a OnePlus week of 9 am, 9 pm and midnight; Doze on the emulator (`adb shell dumpsys deviceidle force-idle`); a night with the phone off; the emulator's date moved past midnight, past payday (R50) and 30 days on (R61).
- The widget and the tile on `mt-26`, the OnePlus and `mt-spike`.
- The first full real cycle has started on the OnePlus; its measures are taken when it ends (7.2; owner decision 3).

**M3, real life:**

- Rates (R63): Frankfurter's response saved (7.3); offline, typed and "Rate needed" (07 decision 6); the Q1 allow-list now names the rates client, and `INTERNET` appears for the first time.
- Photos (R41) from the camera app and the picker on `mt-26` and the OnePlus, with no camera permission (07 section 7); a backup with photos.
- Hide salary and Hide balances on every screen, the salary notification and the before-sharing step, with TalkBack.
- The payment notification's buttons (R45) on `mt-26`, `mt-33` and the OnePlus.

**M4, public v1.0:**

- R5: bKash, Nagad, Rocket, Upay and at least 5 banks with real samples (01's v1.0 measure).
- Every virtual phone in section 6, plus the OnePlus.
- The borrowed phone's day (section 6).
- PDFs and Excel by eye in both languages (7.4).
- The Android 17 run with a target-37 test build, recorded in risk 9 (section 6).
- An F-Droid client install gets no restricted-setting notice (07 section 12).
- This build installed over the previous one keeps every figure (Q6). Then 11-release's checklist takes over.

## 10. Bugs

**Recording.** A GitHub issue from 10's `bug.yml` form: what happened, what was expected, the steps, the app version, the Android version and the phone brand, with no real amounts, names or numbers (10 section 2.4). A misread SMS goes in masked, through `new-bank-sample.yml` or, from M4, Help add this. A privacy hole goes through GitHub's private vulnerability reporting (10 section 2.2).

**How bad** *(my call)*:

| Level | Means | Example |
| --- | --- | --- |
| S1 | Breaks an anti-goal (01): money wrong or counted twice, an SMS lost, a fake counted, an old balance shown as fresh, data lost, anything about you sent online | A transfer counted as spending; a migration that empties the database |
| S2 | A feature doesn't work, and there's a way round it | The widget doesn't update until the app opens |
| S3 | Looks or words | A Bangla line wraps badly |

An S1 blocks the stage or release; an S2 needs the owner's OK to stay open; an S3 waits for a step that touches its screen.

**From bug to test.** The fix starts with a test that fails because of the bug, at the lowest level that can show it, and the issue links to it:

| The bug | Becomes |
| --- | --- |
| An SMS misread or missed | A new `[[sample]]` with its `expect` line (section 5) |
| A wrong figure | A money test with the case's numbers, added to the sample month if it fits there |
| A wrong row, query or migration | A database test |
| Only on one Android version | An instrumented test on that version's virtual phone |
| Only on a real phone (a battery manager, a font) | A line in section 7's or section 9's checks |

- The issue closes only when the test is in and passes.
- A test is never deleted or loosened to make a build pass. A test that turns out to be wrong is changed in its own commit, which says why.
- At each stage exit the stage's bugs are read together: three in one place earn more tests there *(my call)*.

## Notes for other documents

All three were applied to 07 and 08 on 21 Dec.

1. **08 `account`.** Two SIMs with bKash become two accounts (07 decision 2), but `account` has no column for the SIM, and its unique key (`senderId`, `kind`, `numberTail`) can't hold two bKash accounts, which both have an empty `numberTail`. The dual-SIM test (7.2) fails until the SIM's `subId` is part of the account and its key.
2. **07 section 3.** The samples run on Android's regex engine at every stage exit, not only at the first release check (4.1).
3. **07 section 5.** `AppContainer` also holds the app's one clock, so tests can set the date (section 1).

## Owner decisions, 21 Dec (were open questions)

1. **The sample month's cash count.** No set of rows gives both Home's Tk 760 wallet and its Tk 1,285 pace (section 2). Redraw Home and Entries with the Tk 1,320 "Cash, not itemised" entry, or drop the count? Dropping it makes the wallet Tk 2,080 and Money now Tk 10,920, so more figures move.
   Decided *(owner, 21 Dec)*: redraw. Free to spend (Tk 6,050) and Tk 1,512 a day stay; the pace becomes Tk 1,336, about Tk 700 is left on payday, and Can I afford it reads about Tk 200 left for Tk 500 and about Tk 2,300 short for Tk 3,000.
2. **R62's Check on your phone.** It needs your Google account and a real uninstall: the daily app makes its locked Google copy, is uninstalled and reinstalled, and should offer to restore. Your daily app is the debug build, so this is your real data.
   Decided *(owner, 21 Dec)*: yes, right after a fresh phone-folder backup; if Google's copy doesn't come back, the folder backup restores everything, which also proves R48 on real data.
3. **Does M2 wait for a full real payday cycle?** The brief's five success measures need a whole payday-to-payday cycle on your phone, up to a month.
   Decided *(owner, 21 Dec)*: no. Call M2 done when its other checks pass, start M3, and take the measures when that first cycle ends; a miss becomes an S1 bug.
