# Taka Kothay: Architecture

Status: draft 1, 2026-12-21. Goes with 02-requirements.md.

How the app is built: its parts, how an SMS becomes an entry, what runs in the background, where your data lives, and the one thing that goes online. It's written for the owner and for contributors. Tables and fields are in `08-data-model.md`. *(my call)* marks a proposal the owner hasn't confirmed. Examples use the project's sample month: today is Sun 20 Dec 2026, payday is Thu 24 Dec, and the cycle is 25 Nov–23 Dec.

## 1. The app in one picture

```
              SMS from bKash, Nagad, banks and cards
                              |
                             (1)
                              v
 +------------------------------- :app (Android) -------------------------------+
 |                                                                              |
 |   SMS receiver, catch-up ---(2)---> :sms  rule files, parser, fake check     |
 |            |                                                                 |
 |           (3)                                                                |
 |            v                                                                 |
 |   Room database <---------(4)---------> :core  every money rule              |
 |            |                                                                 |
 |           (5)                                                                |
 |            v                                                                 |
 |   ViewModels ---(6)---> screens, widget, quick settings tile, notifications  |
 |                                                                              |
 |   Daily jobs (7)    Backup (8) ---> Documents/Taka Kothay, Google copy       |
 |                                                                              |
 |   Rates client (9) ---> api.frankfurter.dev      (the only network use)      |
 +------------------------------------------------------------------------------+
```

1. Android hands each new SMS to the app; if the phone blocks that, catch-up finds the SMS in the inbox later (R3, R4).
2. The app asks `:sms` what the SMS is: an entry, ignored, unread, a fake, or not a money SMS (R6–R9, R59).
3. One piece of code, the entry writer, saves every entry, from SMS, quick add or a screen, so the same checks always run: the duplicate check for SMS entries, transfer pairing and whose card it is (R11, R24, R25).
4. `:core` does every sum: cycle totals, the payday answer, the Cash wallet, budgets. The database only stores and finds rows.
5. The database tells open screens when rows change, and they redraw.
6. Each screen's ViewModel (the Android class that holds a screen's data while it's open) turns rows and settings into what's shown, including dots for hidden figures (R42, R65).
7. Three daily wakes send reminders, add daily costs and do the midnight work (Q4).
8. The backup writes one file, locked if you set a password, plus a copy for Google if you said yes (R48, R56, R62).
9. Only the rates client may open a network connection, and a build test enforces that (Q1).

## 2. Modules

The code is split into three Gradle modules (parts that build separately). Two are plain Kotlin for the JVM (Java's virtual machine, which runs on any PC) with no Android code, so their tests run in seconds on the PC and on GitHub, without a phone.

| Module | Kind | What it holds | Tested with |
| --- | --- | --- | --- |
| `:sms` | Kotlin/JVM | The sender rule files, the parser, the fake-SMS check (R59), masking for Help add this (R10) | Every sample SMS in the rule files (R6) |
| `:core` | Kotlin/JVM | The money model and every money rule: cycle, salary detection and the Friday/Saturday payday rule learned from your salary SMS (R26), repeating payments (R32), payday answer, pace and forecast, Cash wallet, transfer pairing, balance check, bill matching, daily-cost days, holidays, Bangla digits and lakh grouping | The Check numbers in `02-requirements.md` |
| `:app` | Android | Compose screens, ViewModels, the Room database, DataStore settings, SMS receiver, daily jobs, widget, quick settings tile, notifications, backup and restore, export, rates client | Android tests (test plan, doc 09) |

`:app` uses both; `:sms` uses `:core` for the money and date types; `:core` uses only Kotlin's standard library *(my call)*. Neither JVM module can see Android code, so no money rule can depend on a phone.

Rules all three share:

- **Money** is a whole number of minor units (poisha for taka) in a `Long`, plus an ISO 4217 currency code: Tk 640.00 is `64000` `BDT`. Never floating point, which can't hold 0.10 exactly. Exchange rates are exact decimals too: USD 500 at ৳122.40 is `6120000` `BDT`, shown as ৳61,200 (R63).
- **Time**: a moment is an `Instant` (milliseconds since 1970), shown in Asia/Dhaka. A calendar day (cycle edges, due dates, daily-cost days, holidays) is a `LocalDate`. Android 8.0 and newer (Q7) include `java.time`, so no extra library. But Android 8–13 have only Java 8's version of it: newer calls such as `LocalDate.ofInstant` and `LocalDate.datesUntil` arrived in Android 14, and on older phones they crash. The PC tests run on Java 17, where they work. So `:core` and `:sms` are compiled against Java 8's library (Kotlin's `-Xjdk-release=1.8` option), and a newer Java call fails the build instead of a phone *(my call)*.
- **Soft delete (R66)**: entries you added, categories and receiver rules carry a `deletedAt`. While it's set, the item is out of every total and list. Restore clears it; the midnight job removes it for good after 60 days. SMS entries are never deleted, only hidden (R20).
- **Settings** that aren't lists (theme, Hide salary, Hide balances, default currency, lock, backup choices, notification switches, the catch-up position) live in DataStore, Android's small settings store, not in the database. One change to the shared plan: the **language** is kept by Android's per-app language feature instead (section 5), so it's never stored in two places that could disagree.
- The **government holiday list** is a data file in `:core`, replaced each November (risk 25) *(my call on the place)*.

## 3. Sender rule files (R5, R6, R8, R9, R59)

Each sender (bKash, Nagad, each bank and card) has one plain-text file with its official sender names, its reading rules and its sample SMS, with fake numbers. Every bank and wallet on the owner's phone comes first, at M1: bKash, Nagad, Upay, gpay, DBBL, BRAC Bank and ONE Bank; Rocket and every other bank and card with real samples follow at M4 (R5). A new bank is a new file, not new code (R6).

**Format: TOML**, a plain settings-file format. Patterns are regular expressions, the standard way to describe the shape of a text. TOML's single-quoted strings are taken exactly as typed, so patterns need no doubled backslashes. TOML allows comments and has none of YAML's indentation traps. This example is illustrative; real rules are written from real samples:

```toml
# sms/src/main/resources/senders/bkash.toml
[sender]
name = "bKash"
name_bn = "বিকাশ"          # the name in Bangla (R47, 06-bangla-glossary.md)
addresses = ["bKash"]      # official sender names, case ignored (R59)
currency = "BDT"
fake_hints = ['You have received Tk', 'Cash In Tk', 'TrxID']  # from a phone number = fake (R59)

[[ignore]]                 # ignore rules run before entry rules (R8)
why = "failed"
match = '(?i)\bfailed\b'

[[entry]]
type = "payment"
direction = "out"
match = '''Payment Tk (?<amount>[\d,]+\.\d\d) to (?<who>.+?) successful\. Fee Tk (?<fee>[\d,]+\.\d\d)\. Balance Tk (?<balance>[\d,]+\.\d\d)\. TrxID (?<trxid>\w+)'''

[[sample]]
text = "Payment Tk 640.00 to SHWAPNO-Mirpur 10 successful. Fee Tk 0.00. Balance Tk 3,240.00. TrxID BLK8M2Q7RX at 20/12/2026 13:30"
expect = { result = "entry", type = "payment", amount = "640.00", who = "SHWAPNO-Mirpur 10", fee = "0.00", balance = "3,240.00", trxid = "BLK8M2Q7RX" }

[[sample]]
text = "Payment of Tk 1,200.00 to DARAZ failed. Reason: insufficient balance."
expect = { result = "ignored", why = "failed" }
```

**Folder layout** *(my call)*:

```
sms/src/main/resources/senders/
  shared.toml     traps every sender shares: one-time codes, offers, reminders (a name starting with _ is left out of the APK)
  bkash.toml
  nagad.toml
  dutch-bangla-bank.toml   one file per bank or card issuer, named by 06's short name
sms/src/test/kotlin/SampleTest.kt    turns every [[sample]] into a test
```

The build lists the files in `senders/index.txt` for the app, because an app can't list a folder inside itself; a new sender is still only a new file *(my call)*.

```text
What a file holds        Written as
[sender]                 name, name_bn, addresses, currency, fake_hints
[[ignore]]               why, match; may capture balance (R12)
[[entry]]                type, direction (in or out), match
  type                   R7's types: payment, send_money, cash_out, cash_in, received, bill_pay,
                         mobile_recharge, card_purchase, card_bill_payment, atm_withdrawal, add_money, transfer
  fields a match captures  amount (required), who, what, fee, balance, trxid, account,
                           card (a debit card, when the SMS names no account)
                         who is a person, shop or number that a category can follow; what is the sender's own words
                         when it names nobody but says more than the type does ("SALARY FOR NOV 2026")
[[sample]]               text, expect, and two optional keys:
  from                   a phone number, to show a fake (R59); otherwise the sender's first address
  made_up = true         wording that isn't from a real SMS (09 section 4.1)
  expect.result          entry, ignored, unread, fake or not_money
```

**How the parser decides**, in this order:

1. The sender is in a file's `addresses` → steps 2–4. Otherwise → step 5.
2. A shared or sender ignore rule matches → **Ignored**, with the reason (R8). Ignore rules go first, so a one-time code that mentions an amount never becomes an entry. A balance-only notice is Ignored too, but its rule still returns the balance, and the entry writer saves it to the account (R12; 08 `account`).
3. An entry rule matches → **Entry**, with the R7 fields.
4. Nothing matched: the text has an amount (Tk, BDT or ৳ before a number) → **Unread** (R9); no amount → **Ignored**. Every SMS from a known sender lands somewhere (Q5).
5. A phone number sent text containing a brand's `fake_hints` → **Fake**: no entry, and a warning (R59). A friend's "send me Tk 500 on bKash" has no hint, so there's no false alarm.
6. Anything else isn't a money SMS. It's read in memory and never stored.

Bangla digits in an SMS are turned into 0–9 before matching *(my call)*. The text and the rules are also put in Unicode NFC form first, because phones send য়, ড় and ঢ় as one code point or as two, and NFC makes both the two-point form *(my call)*. `shared.toml` starts with the traps that PennyWise AI's tests guard against: codes, offers and reminders that mention an amount, and card SMS that mention a credit limit. PennyWise AI is an open-source (AGPL) money-SMS app on F-Droid with one Kotlin class per bank; we learn from it but don't copy its code.

**Trial senders** *(25 Dec)*: `trial = true` under `[sender]` says the wording comes from other open projects, not from an SMS we've seen. The samples run as tests all the same, and Settings asks you to check its first entries. Take the line out once real samples are in.

**Shops the app knows (R14).** `:core`'s `Shops` reads two lists in `resources/shops`: `known.txt`, by hand, and `world.txt`, made by `tools/shops.py` from [name-suggestion-index](https://github.com/osmlab/name-suggestion-index). A name by hand fits when the SMS starts with it, the longest first; a worldwide one only when it's the whole name, so a local shop isn't taken for a foreign one. After those, a word such as "pharmacy" decides. `knowShops()` runs after each SMS and each catch-up.

**Samples are tests (R6).** A JVM test turns every `[[sample]]` into its own test case and checks the result and every expected field (risk 6). A failure names the file and the sample, and the GitHub build fails. Two more checks run *(my call)*: every entry rule has at least one sample, and no sample matches two entry rules.

**Reading the files.** `ktoml` (MIT) reads TOML into Kotlin classes through kotlinx.serialization, the same way in tests and on the phone. The files ship inside the app and are read once per process. New and changed rules reach phones only through app updates (R6); the app never downloads rules (Q1).

Phones run patterns with Android's regex engine (ICU), tests with the JVM's. They differ on the shorthand classes: on Android, `\d`, `\w`, `\s` and `\b` take in Bangla digits and letters and `(?i)` covers every script, while the JVM's cover only plain Latin letters and 0–9. So the parser takes its regex flags from the caller: the JVM tests pass Java's `UNICODE_CHARACTER_CLASS`, which makes the JVM work like Android, and the app passes none, since Android always works that way and doesn't accept the flag *(my call)*. Android also needs a literal `}` escaped. Named groups work from Android 8.0, the minimum (Q7). Every stage's exit check runs the sample tests on the emulator too, because the two engines can differ in corners (09 section 4.1) *(my call)*.

**Masking for Help add this (R10)** *(my call)*: digit runs are replaced unless they follow Tk, BDT or ৳, and words not in that sender's samples are replaced as possible names. You see the result before the browser opens.

Sources: [TOML 1.0](https://toml.io/en/v1.0.0), [ktoml](https://github.com/orchestr7/ktoml), [PennyWise AI source](https://github.com/sarim2000/pennywiseai-tracker), [PennyWise AI on F-Droid](https://f-droid.org/en/packages/com.pennywiseai.tracker/).

## 4. How an SMS becomes an entry

### Live (R3: within 5 seconds, even when the app was swiped away)

1. Android sends the "SMS received" broadcast to a receiver listed in the app's manifest. Since Android 8, most broadcasts can't start an app this way; SMS is one of the exceptions. The receiver requires `BROADCAST_SMS`, so only the phone's SMS system can call it.
2. The receiver calls `goAsync()`, which lets it keep working for up to 10 seconds, and moves the work off the main thread.
3. It joins the message parts (`Telephony.Sms.Intents.getMessagesFromIntent`) and takes the sender, text, sent time and SIM.
4. `:sms` decides what it is (section 3).
5. The entry writer saves it in one database transaction:
   - the SMS fingerprint (a hash of the sender, the text and the minute it was sent, as in 08); if it's already there, stop;
   - the duplicate check: transaction ID, or sender, amount and time when there's no ID (R11);
   - the account's balance from the SMS (R12);
   - transfer pairing: an Add Money into one of your wallets and a debit of the same amount from another of your own accounts within 30 minutes become one Transfer (R24). After each SMS and each catch-up, a bank transfer out and the same amount received by another own account within 3 days join when only one match is possible, and the rest are asked about *(owner, 23 Dec)*. A Tk 500 payment from bKash and an unrelated Tk 500 received into Nagad stay Spent and In;
   - whose card it is, when the SMS names only a card: the account whose balance it goes on from (R25; 08 `card`). The balance check (R60) isn't part of saving: it's worked out from the entries each time they change, so an SMS read late needs nothing checked again *(my call, 22 Dec)*;
   - bill matching: a payment to the bill's receiver near the due date, within 20% (R33);
   - the salary: a credit recognised as the salary (08, owner decision 12) is marked as salary; with payday cycles it ends the open cycle the day before and starts the next (R26, R28, R50). When that month's payday fell on a Friday or Saturday, the day the salary came sets the learned weekend rule, unless it was set by hand (R26; 08 `paydayWeekendBy`). With no payday yet, `:core` looks for R26's pattern and Home asks once;
   - receiver rules and names for numbers (R14, R16);
   - a possible repayment: money in from the number of someone with an open loan is offered as one (flow E4 step 3).
6. It posts a notification: the payment with 3 category buttons (R45), or the fake-SMS warning (R59).
7. It refreshes the widget (R44), checks budgets (R35) and whether the forecast has flipped from on track to short (R46, flow B1 step 4), and finishes.

Every step is local. The slowest is starting the app's process when it isn't running, so app start-up does no heavy work *(my call)*; spike part 2 times the whole path on the OnePlus 9RT. If anything fails, or the phone kills the app, nothing is lost: catch-up finds the SMS later. A tap on a category button in the notification goes to a private receiver that tags the entry and updates the notification in place, without opening the app (R45).

The balance check on the project's data: bKash balances chain from SMS to SMS, Tk 5,221.00 after Daraz on Thu, Tk 4,065.00 after the Tk 500 send on Sat, Tk 3,240.00 after Shwapno today. The Daraz payment was read as Tk 50, but the balance fell by Tk 500, from Tk 5,721.00 to Tk 5,221.00, so Tk 450 shows as left with no SMS, listed with Unread (R60), as in the Entries mockup and 08.

### First import (R2: 6 months in under 20 seconds on the OnePlus 9RT)

- Reads the inbox from 6 months back, oldest first, asking only for the columns it needs.
- Uses the same parser and entry writer, a few hundred SMS per transaction, with a progress bar *(my call)*.
- Posts no notifications: no payment notices and no fake warnings for old SMS *(my call)*.
- Ends by setting the catch-up position. Running it twice adds nothing (R11).

### Catch-up (R4)

- Runs each time the app opens and in the midnight job (Q4).
- Reads the inbox from the catch-up position minus one day *(my call)*, so an SMS missed just before the position is still seen. Fingerprints make reading twice safe.
- Only catch-up moves the position, and only after its batch is saved *(my call)*.
- Late entries get no payment notice; a late fake still gets its warning *(my call)*.
- It counts SMS the live receiver missed, leaving out Ignored ones, which Android 17 may hold back on purpose. Settings shows that as the "Reading SMS in the background" status, with the help screen for the phone's brand (risk 3) *(my call)*. The status says Late for a week after a money SMS that only the catch-up found, more than a minute after it came *(my call)*.

Each entry keeps the SIM it arrived on, through its SMS (08 `sms_message.subId`). Two SIMs with the same brand become two accounts (section 14, owner decision 2; 08 `account.subId`).

Sources: [Implicit broadcast exceptions](https://developer.android.com/develop/background-work/background-tasks/broadcasts/broadcast-exceptions), [BroadcastReceiver.goAsync()](https://developer.android.com/reference/android/content/BroadcastReceiver#goAsync()).

## 5. Screens and state

- **Compose**, Android's toolkit for building screens in Kotlin, draws every screen (01-brief). One activity, `MainActivity`, hosts them all. It extends `AppCompatActivity`, which the per-app language feature needs on Android 12 and older. A second, small activity, also an `AppCompatActivity`, is the quick-add pad (R53).
- **One ViewModel per screen.** It combines database queries that update themselves (Room's Flows: streams that send fresh rows whenever a table changes), the settings, and `:core` functions into one state object that the screen draws. Screens never do sums.
- **No dependency-injection library.** One `AppContainer`, made when the app starts, holds the database, settings, rates client and the app's one clock, so tests can set the date, and hands them out *(my call)*.
- **Navigation 3**, Jetpack's newest navigation library, keeps the back stack as a plain list the app owns. The four tabs (Home, Entries, Plan, People) each keep their own stack *(my call)*; Settings, behind the gear, opens on top. The frame also keeps what the Entries tab shows (its filter, or Needs a look), so Home can open it on that *(my call, M1.12)*. Each screen on the stack gets its own ViewModel, cleared when it leaves. A notification tap builds the stack it needs, such as Entries → the entry. A sheet belongs to the page it opens over, with its form kept outside the sheet, so it's still there after turning the phone, a restart, or Count your cash opened on top; Count your cash is a page *(my call, M1.11)*.
- **Hidden figures (R42, R65)** are decided at the last step. `:core` marks every figure as salary, balance or plain. One `Money` composable draws every amount: dots when that kind is hidden, and the figure for 5 seconds after a tap and, with the lock on, the PIN or fingerprint. With all money hidden (R70), the app's own `Text` takes every amount out of what it draws, so no page can miss one. Charts get the same marks and drop their came-in bars (R42). Exports use the copy's own choices (R49), and the salary notification leaves out the amount (R42).
- **Light and dark (Q11)**: Light, Dark or System in Settings. Android 8 and 9 have no system dark mode, so their third choice is Battery saver.
- **Bangla (R47)** uses Android's standard localization, not translation on the fly:
  - Every word on screen is a string resource (a text file of named strings): English in `values/strings.xml`, Bangla in `values-bn/strings.xml`. Counts (১টি লেনদেন, ৫টি লেনদেন) use Android's plural resources.
  - The words come from the glossary (`06-bangla-glossary.md`). The prototype's Bangla files (`design/mockups/bn/`, about 1,400 strings, given a native review pass on 21 Dec, user decision) are the first draft of `values-bn`, and the owner reviews every Bangla screen (risk 20).
  - Android's lint check for a missing translation (`MissingTranslation`) is made fatal in the build file, so the release build fails on it, as the prototype's "0 missing" check does today. By default it's only an error, and the release build's own quick lint pass stops only for fatal ones.
  - AndroidX per-app language (`AppCompatDelegate.setApplicationLocales`) switches it at once: the open screen redraws, the app doesn't restart (H6). On Android 13 and newer, Android remembers the choice and shows it in the phone's own app settings; that list needs `generateLocaleConfig = true` and a `resources.properties` naming English as the default. On Android 8–12, AppCompat remembers it only with its `autoStoreLocales` switch on in the manifest, and applies it only inside `AppCompatActivity` screens: notifications, the widget and the tile get their words through `ContextCompat.getString` (androidx.core), which reads that stored choice *(to test on an Android 8 emulator with the app started by an SMS)*.
  - Money, digits, ৳, lakh grouping, Bangla month and day names and day-part words (সকাল, দুপুর, রাত) come from `:core` formatters, tested on the JVM, so they don't depend on each phone's built-in formats *(my call)*.
  - Bank and wallet names have an English and a Bangla form, kept with their sender files and listed in the glossary *(user decision, 21 Dec)*.
- **Fonts and charts**: Anek Latin and Anek Bangla (OFL), with Noto Sans Bengali for digits, because Anek Bangla's digits aren't all the same width. Compose uses one bundled font for a whole text, so `tools/fonts.py` merges them into one file for each style *(my call)*. Charts (payday line, donut, bars, calendar) are drawn with Compose's Canvas.
- **Widget (R44)**: listed in two sizes, each of which can be stretched into the other. It is one picture, drawn by `ui/Widget.kt` with the app's own font, waves and band, in a plain `RemoteViews`, with an empty view over the button to take its taps. So it needs no library, and Bangla looks as it does in the app. While the theme follows the phone, Android 12 and newer get a light and a dark picture and swap them by themselves; Android 10 and 11 change at the next redraw. It is drawn again when you leave the app, after a quick add, a live SMS and the 9 pm costs, and at midnight.
- **Accessibility (Q8)**: every control has a TalkBack label through Compose semantics; screens are checked at the largest font size.
- **Speed**: a cycle's entries come from one date-range query on an indexed column, and `:core` adds them up. A cycle is hundreds of rows even with 2 years of data, which keeps the 100 ms cycle switch (Q3) within reach.

Sources: [Navigation 3: save and manage state](https://developer.android.com/guide/navigation/navigation-3/save-state), [Per-app language preferences](https://developer.android.com/guide/topics/resources/app-languages).

## 6. Background work and battery (Q4)

Nothing stays running. Three daily wakes do the timed work: inexact alarms at about 9 am and 9 pm, and a WorkManager job (Jetpack's library for background jobs that survive restarts) just after midnight *(my call)*. Each plans its next run when it ends.

| Wake | Started by | When | What it does |
| --- | --- | --- | --- |
| SMS | Android's SMS broadcast | Each SMS | Section 4 |
| Morning pass | Inexact alarm *(my call)* | About 9 am *(my call)* | Bill reminders N days before (R34), loans due (R39), the Friday summary (R58), "Back up now?" after 30 days (R61), the "you'll run short" check (R46) |
| Daily costs | Inexact alarm *(my call)* | About 9 pm, or the time you picked (R64) | Adds the day's daily costs or asks, as each is set, skipping holidays and days off (R64) |
| Midnight job | WorkManager | Just after midnight | Widget refresh (R44), catch-up (R4), phone-folder backup and Google copy file (R62), closing a calendar-month cycle at the month's end (R28, 08 `cycle`), removing items deleted 60 days ago (R66) and Ignored and fake SMS older than 30 days (08) |

Not wakes: the tile, the widget's button and notification buttons run only when tapped. Budget alerts also run when an entry is saved (flow B1). The "You may overspend" check (R46) runs only in the morning pass *(my call)*, so one purchase never sets it off. Rates are fetched only while the app is open (section 8).

- Each job knows which day it's for and catches up missed days, so a phone that was off doesn't skip a daily cost or a backup. Running a job twice changes nothing.
- Times are approximate. Android can run a job late, more so when the phone has sat idle (Doze, Android's deep-sleep mode). The midnight widget refresh may wait until the phone wakes; opening the app refreshes it too.
- If a phone maker's battery manager blocks the jobs (risk 3), the next app open runs catch-up and any missed work.

Why the 9 am and 9 pm wakes are alarms *(my call)*: they show you something at a time of day, and Android's advice for that is an inexact alarm allowed to fire while the phone sleeps (`setAndAllowWhileIdle`). It fires even in Doze and needs no permission. Its receiver does the work itself, within the 10 seconds `goAsync()` allows, as the SMS receiver does. WorkManager jobs wait for Doze's short wake-ups and, from Android 9, for the app's standby group (how recently you used it), so a 9 pm question could come hours late. Alarms are cleared when the phone restarts, so the app sets them again then and after an update, with the restart permission WorkManager also uses, and at each open and midnight job. Exact alarms aren't used: they need a special permission that new installs don't get on Android 14 and newer, and Google Play allows the auto-granted one only for alarm and calendar apps.

Sources: [Schedule alarms](https://developer.android.com/develop/background-work/services/alarms/schedule).

## 7. Your data on the phone

| What | Where | In the backup file |
| --- | --- | --- |
| Entries, accounts, categories, rules, names, bills, loans, people, goals, daily costs | Room database (Android's standard database library, on SQLite) in the app's private storage | Yes |
| Fetched exchange rates (R63) | Room database | No: fetched again, and every entry keeps the rate it used *(my call)* |
| Settings | DataStore file | Yes, apart from the lock (PIN and fingerprint), so a forgotten PIN can't come back with a restore and flow H4's way out works (R43), and what belongs to this phone: the backup folder and the stored backup key *(my call)* |
| Language (R47) | Android's per-app language setting (section 5) | Yes: written into the file and set again on restore (R48) |
| Receipt photos (R41) | The app's private `files/photos/` | Only if chosen; never in the Google copy (R62) |
| Ignored and fake SMS (R8, R59) | Database, with codes blacked out | No; removed after 30 days |

**Database changes** ship with a migration (code that moves old data into the new layout) and a test that opens the old version. The app never wipes data to upgrade (Q6).

**Photos (R41)**: the camera through the phone's camera app, writing into a file the app owns through a FileProvider link with read and write permission granted explicitly, which Android 18 will require; the gallery through Android's photo picker. Neither needs a permission, as long as the app doesn't list the camera permission at all (listed but not granted, it blocks the camera app). Photos are shrunk before saving to keep backups small *(my call)*.

**The backup file (R48, R56)** *(my call on the format)*:

- Inside: a zip with a copy of the database (minus what 08 leaves out on purpose) and the settings as JSON, plus a format version, and photos if chosen. An older backup's database goes through the same migrations as an app update (Q6, 08). SQLite keeps recent writes in a side file (the WAL, write-ahead log) next to the database file, so the copy is made only after those writes are moved into the main file (a checkpoint), with SMS writes held for that moment; a plain file copy could miss the newest entries. `VACUUM INTO`, which writes a clean copy in one step, needs Android 11's SQLite, so it isn't used *(my call)*.
- Lock: when the password is set, it and a random salt go through PBKDF2-HMAC-SHA256 with 600,000 rounds, OWASP's current figure, to make a 256-bit password key (seconds of work on a slow phone, so setting the password and restoring show a short wait; to time on the low-end virtual phone, risk 18); the salt stays until the password changes, so the nightly backup can use the kept key. Each file gets a new random file key, locked with the password key and stored in the header. The file key encrypts the zip with AES-256-GCM in 1 MB pieces, and each piece's nonce carries its number and a last-piece mark, so pieces can't be dropped, swapped or cut off. Because every file has its own key, no nonce is ever used twice with one key.
- A short header stays readable: a marker, the format version, the backup date, and the salt, the round count and the locked file key. The encryption covers it too, so it can't be altered. Only the date is readable, which is what "Found a backup from 19 Dec" shows (H3); no amounts, names or SMS text (R56).
- The midnight backup runs without you, so the app keeps the derived key, wrapped by a key in Android Keystore (the phone's protected key store, whose keys can't be copied off the phone). That key must work while the phone is locked, so it's made without a fingerprint or unlocked-phone requirement; with one, the midnight backup would fail. If the key ever stops working, the app asks for the password once and skips the automatic backup until then *(my call)*. The password itself is never stored. A new phone asks for it.
- Changing the password writes a new backup at once; older files still need the old password *(my call)*. With the nightly copy off, the app asks you to make one. A password has at least 8 letters or numbers, and changing it doesn't ask for the old one, as with the PIN, or a forgotten one would end all backups *(my call)*.
- The file opens only in Taka Kothay. To read your data on a computer, use the Excel file (R49).
- Without a password *(owner, 26 Dec)* the file has the same shape, locked with a word every copy of the app knows and one round instead of 600,000, which is how the app sees that it needn't ask. That keeps a damaged file easy to catch, but hides nothing. The copy for Google can be made this way too, as Android locks it with the phone's screen lock *(owner, 26 Dec)*.

**Phone folder (R62)**: once a day to `Documents/Taka Kothay`, keeping the last 7.

- It's on from the start and begins with the first password, whether that was set in setup or by Back up now. The midnight job makes the copy; if it didn't run, the next open of the app does. A day that already has a backup gets no second one, except when the password changes or the switch is turned on *(my call)*.
- The copies are called `TakaKothay-nightly-2026-12-20.tkb`, and only files with that name are ever cleared out, so a backup you saved into the same folder yourself stays *(my call)*.
- An old copy goes only after the new one is whole. A copy that fails is removed and doesn't count as a backup.
- The page says that these copies are lost with the phone, and to save one in Drive now and then *(my call)*.

- Android 10 and newer: written through MediaStore, Android's index of shared files. No permission, no prompt. After a reinstall, Android no longer shows the app the earlier install's files, so restore uses the file picker, and older copies stay until you delete them.
- Android 8–9 *(my call)*: the system folder picker, once, opened at the phone's storage; Documents may not exist there, and Android 8 would start on an empty page *(seen 23 Dec)*. No storage permission is needed.
- "Back up now" saves anywhere through Android's file picker (H2).

**Google copy (R62)**, through Android's own Auto Backup:

- The app copies the latest backup file to `files/google-copy/latest`. The backup rules include only that file; the database, settings and photos never go to Google (risk 12).
- Only when Android encrypts the backup with the screen lock. On Android 12+ the rules turn cloud backup off without that encryption; on Android 9–11 the file is marked as needing it. Android 8 can't do it, so backup is switched off there: `allowBackup` reads a yes/no resource that is no on Android 8 and yes from Android 9. An empty rules file wouldn't do, because with no include rules Android backs up everything. The setup question is hidden on phones that can't (Android 8, or no screen lock). The app can see the screen lock but not whether the phone's own Google backup is on, so the question says the copy needs it.
- Moving to a new phone by cable or Wi-Fi follows the same rule: only the locked file *(my call)*. The rules file needs its own device-transfer part for this; without one, Android moves everything.
- Android uploads about once a day on Wi-Fi while the phone is idle, up to 25 MB, and keeps only the latest. Switching the copy off deletes the file. It's the night's latest copy, so it stops when the nightly backup is switched off *(my call)*.
- Android's docs say it restores whenever the app is installed: from the Play Store, during phone setup, or with `adb install`. Installing a downloaded APK or from F-Droid isn't named, so spike part 2 tests it. GitHub and F-Droid builds are signed differently, so a copy probably can't cross between them (risk 15).

**Restore (H3)**: pick the file, or accept "Found a backup", and type the password. Every piece is checked; then the database (closed first, with its old side files removed) and the backed-up settings are replaced in one step; the lock, the backup folder and the backup key stay as they are on this phone, but a phone without a backup password goes on with the one just typed, or its nightly copies would stop unseen *(my call)*; and catch-up brings back SMS entries newer than the backup from the inbox. Hand-added entries newer than the backup are removed, after a warning that says so (section 14, owner decision 8).

**Recently deleted (R66)**: the midnight job removes items 60 days after deletion. The Tk 60 rickshaw deleted on Sun 20 Dec goes for good on Thu 18 Feb 2027; restored before then, it's back in its cycle and the Cash wallet is Tk 60 lower again, or the cash count made since it is (08).

**Export (R49)**:

- Excel: an `.xlsx` is a zip of small XML files, written with what Android has, so no library *(my call)*. Text goes in as text: one that begins with `=` never becomes a formula.
- PDF (cycle report, one entry, a bill's payments): Android's `PdfDocument`, A4, drawn with the bundled fonts. A picture of one entry is 1080×1350 pixels.
- Share gives Android's share sheet a temporary link (FileProvider) with read permission granted explicitly, which Android 18 will require.
- Download: MediaStore's Downloads on Android 10 and newer; the save dialog on Android 8–9 *(my call)*. Then a bar offers Open.
- The before-sharing choices (Hide salary, Hide balances, Leave out entries) drive the same figure marks as the screens.

Sources: [Auto Backup](https://developer.android.com/identity/data/autobackup), [Documents and other files](https://developer.android.com/training/data-storage/shared/documents-files), [OWASP Password Storage Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html), [Android 17 changes for all apps](https://developer.android.com/about/versions/17/behavior-changes-all).

## 8. Going online (Q1)

- **One class may connect**: the rates client in `:app`. It uses Android's built-in `HttpURLConnection`; there's no network library.
- **Source: Frankfurter** (`https://api.frankfurter.dev/v2/rates`) *(my call)*: free, no key, no quotas, and its server code is open (MIT) for anyone to run. Its rates come from central banks and other official sources, BDT included.
- **The request** is the same from every phone *(my call)*: the latest rates with no currency named (the app works out the pair itself), a fixed User-Agent `TakaKothay` instead of Android's default (which names the phone model and Android version), and no cookies. Like any website, Frankfurter sees the phone's internet address.
- **When**: only once another currency is in use (Q1), at most once a day *(my call)*, and only while the app is open, never as a background wake (Q4). Frankfurter updates through the day and encourages caching.
- **Kept**: the day's rates with their date. Each entry stores the rate it used, so old totals never move (R63). Offline, the last rate and its date are used, or a typed rate (Q2). An SMS in another currency that arrives in the background uses the last rate fetched; the bank's own taka figure wins when the SMS has one (R63).
- **Help add this (R10)** opens the browser. The browser goes online, not the app.

**The Q1 test** *(my call on the method)*:

1. After the release build, a Gradle task lists every class in the shrunk app (`dexdump` from the Android build tools). It fails, naming the class, if anything other than the rates client uses Java's URL connections or sockets, `javax.net.ssl`, `android.net.http` or `WebView`. Library classes that only mention those types are reviewed once and named in an allow-list.
2. A unit test checks the rates request exactly: the URL, the headers, no body.

F-Droid gives the NonFreeNet label to apps that depend entirely on a closed network service. Frankfurter's server is open and the app works without it (typed rates), so we don't expect the label; F-Droid decides (risks 17, 23).

Sources: [Frankfurter docs](https://www.frankfurter.dev/docs/), [Frankfurter BDT](https://frankfurter.dev/currencies/bdt/), [Frankfurter licence](https://frankfurter.dev/license/), [F-Droid anti-features](https://f-droid.org/docs/Anti-Features/).

## 9. Security and privacy

| Permission | Why | How it's granted |
| --- | --- | --- |
| `RECEIVE_SMS` | Live capture (R3) | Android's popup in setup (A1 step 3), worded "send and view SMS"; the app never sends. On Android 15 and newer, an APK installed by tapping the downloaded file (the GitHub way) gets a "Restricted setting" notice instead, until you open App info › ⋮ › Allow restricted settings. Setup spots the refusal and shows those steps (A1 step 3). F-Droid and Obtainium install through Android's installer sessions, which aren't restricted (section 12) |
| `READ_SMS` | First import and catch-up (R2, R4) | The same popup |
| `POST_NOTIFICATIONS` | Every notification (R45, R46, R58, R59, R61, R64) | A popup on Android 13 and newer, asked from Home (section 14) |
| `INTERNET` | Exchange rates only (Q1) | At install, no popup |
| `USE_BIOMETRIC`, `USE_FINGERPRINT` | Fingerprint unlock (R43); added by AndroidX Biometric | At install |
| `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, `ACCESS_NETWORK_STATE` | Added by WorkManager, so jobs survive a restart; the app also sets its two alarms again after one | At install |
| `FOREGROUND_SERVICE` | Added by WorkManager; nothing here runs in the foreground, so it's removed from the manifest *(my call)* | Not requested |

Not requested: contacts (R16), camera (R41), storage (section 7), phone state, location.

- **Entry points**: only the launcher, the SMS receiver (guarded by `BROADCAST_SMS`), the widget and the tile (guarded by `BIND_QUICK_SETTINGS_TILE`) are open to other apps. Notification buttons reach a private receiver through immutable PendingIntents.
- **Lock (R43)**: the PIN is stored only as a salted PBKDF2 hash. Fingerprint goes through AndroidX Biometric. The app locks after 5 minutes away, timed from when its last screen leaves. Whether it's open is only in memory, so a new start is locked. While locked, the page behind isn't drawn at all; what you were typing is kept. Only a sensor Android rates strong counts *(my call)*. Opening the Lock page, showing a hidden figure and setting a backup password ask for the PIN or fingerprint again, as the phone may be in someone else's hands *(user decision, 24 Dec)*; `LocalProve` does the asking. The recovery code is 12 characters, about 59 bits, stored as the same kind of hash, and shares the PIN's tries and waits.
- **Recent apps (R43, user decision)**: on Android 13+, `setRecentsScreenshotEnabled(false)` hides the content and screenshots still work. On Android 8–12, `FLAG_SECURE` hides it and also blocks screenshots and screen mirroring of the app. Both apply while the lock is on *(my call)*.
- **Quick add (R53)**: the tile and the widget's button open the quick-add activity, which shows nothing you have and never says a spend is too much. If the phone itself is locked, the tile asks to unlock the phone first *(my call)*. On Android 14 and newer, a tile must start activities through a PendingIntent.
- **Lock screen**: notifications show only their kind, never an amount. The fake-SMS warning is the only one that makes a sound.
- **The lock is a door, not a safe.** The app doesn't encrypt its database; it sits in private storage that other apps can't read. SQLCipher was considered: it adds native libraries to every APK, against Q3's 10 MB.
- No accounts, analytics, ads or crash reports (Q1). Plain-HTTP traffic is turned off.
- **Updates**: `updates.Updates` asks GitHub's API for the newest release, when the app opens and at most once a day, unless it's turned off in About. It sends its own plain User-Agent, as Android's names the phone's model. It takes only a version number out of the answer, and Update opens one fixed address in the browser *(user decision, 25 Dec)*.

Sources: [FLAG_SECURE](https://developer.android.com/reference/android/view/WindowManager.LayoutParams#FLAG_SECURE), [Android 14 behaviour changes](https://developer.android.com/about/versions/14/behavior-changes-14), [AndroidX Biometric](https://developer.android.com/jetpack/androidx/releases/biometric).

## 10. Speed and size (Q3)

Targets: opens in under 1 second on the OnePlus 9RT and under 2 seconds on a 2–3 GB phone; a cycle switch under 100 ms with 2 years of data; an APK under 10 MB.

- R8, Android's code shrinker, removes unused code (full mode); unused resources go too.
- Compose and AndroidX ship baseline profiles (lists of code to compile ahead of time). `profileinstaller` applies them on GitHub and F-Droid installs, which don't get Play's cloud profiles. A profile of our own needs a fourth module, so it's added only if Q3 fails *(my call)*.
- Catch-up and other reading start after the first screen is drawn; nothing reads files on the main thread.
- No native libraries of our own. DataStore (1.1 and newer) brings one small one for each processor type, and the APK carries them all, so one APK still fits every phone. Fonts are cut down to the characters we use. The few icons are copied in as vector files instead of the large icon library.
- The GitHub build fails if the APK passes 10 MB *(my call)*.

## 11. Toolchain and libraries

| Tool | Version | Notes |
| --- | --- | --- |
| Android Gradle Plugin | 9.5.3 | Needs Gradle 9.6+, JDK 17 and build tools 36. Kotlin is built in: no separate `kotlin-android` plugin, and no kapt |
| Gradle | Wrapper, 9.6 or newer | The wrapper downloads it |
| JDK | 17 | Already in `D:\android-build\jdk17` |
| Kotlin | 2.5.0 (fallback 2.4.21) | The JVM modules use Kotlin's own JVM plugin |
| KSP | 2.3.16 | Generates Room's code at build time |
| Android SDK | min 26, target 36, compile 37.2 | Compose 1.13 needs compile 37.1 or newer, so the platform is `android-37.2` (found at step 0.3). Needs SDK platforms 36 and 37.2 and build tools 36 |

**Target 36, not 37.** Google Play has required target 36 for new apps and updates since 31 Aug 2026. Android 17 (API 37) holds back SMS that contain a one-time code for 3 hours from apps that target it, both the broadcast and inbox reads. Codes written in two special formats (WebOTP and SMS Retriever) are held back from every app on Android 17, whatever it targets. They're codes, so they'd be Ignored anyway, but catch-up mustn't count them as SMS the live receiver missed (section 4). We don't know yet whether any money SMS would be caught, so we stay on 36 until that's tested (section 14; risk 9).

| Library | Version | Licence | Why |
| --- | --- | --- | --- |
| Kotlin standard library, kotlinx.coroutines | 2.5.0, 1.11.0 | Apache-2.0 | Language; background work and Flows |
| kotlinx.serialization | 1.13.0 | Apache-2.0 | Backup JSON; reads the rule files with ktoml |
| ktoml-core | 0.7.1 | MIT | TOML rule files |
| name-suggestion-index | 9.0.20261121 | BSD-3-Clause | Shop names in `world.txt`, data only |
| Compose BOM (UI 1.13.1, Material 3 1.5.0) | 2026.12.00 | Apache-2.0 | Screens |
| activity-compose | 1.13.1 | Apache-2.0 | Hosts the screens |
| appcompat | 1.8.0 | Apache-2.0 | Per-app language on Android 8–12 |
| lifecycle (ViewModel, Compose, process, Navigation 3 add-on) | 2.11.1 | Apache-2.0 | ViewModels, the lock timer |
| navigation3 | 1.2.2 | Apache-2.0 | Moving between screens |
| room | 2.8.5 | Apache-2.0 | Database |
| datastore-preferences | 1.3.0 | Apache-2.0 | Settings |
| work-runtime | 2.12.0 | Apache-2.0 | Daily jobs |
| biometric | 1.4.0 | Apache-2.0 | Fingerprint |
| core-ktx | 1.20.0 | Apache-2.0 | Notifications and Android-version helpers |
| profileinstaller | 1.4.1 | Apache-2.0 | Startup speed outside Play |
| Anek Latin, Anek Bangla, Noto Sans Bengali | Latest | OFL-1.1 | Fonts |
| JUnit (tests only, not shipped) | Set in the build step | EPL-2.0 | Sample and rule tests |
| Robolectric, JUnit 4 (tests only, not shipped) | 4.18, 4.13.2 | MIT, EPL-1.0 | Room's tests on the PC, run as Android 8.0. Robolectric runs Android 8.0 on JDK 17; Android 16 and newer would need JDK 21 *(my call, M1.5)* |

Apache-2.0 and MIT code can be used in a GPL-3.0 app (Q9). The fonts ship as separate files under their own licence.

**Not used, on purpose**: Hilt, Dagger or Koin (one small container is enough); Retrofit, OkHttp or Ktor (one GET); chart libraries (Canvas); Google Play Services, Firebase, ML Kit or Crashlytics (closed source, against F-Droid's rules and Q1); Google's downloadable fonts (need Play Services and the network); `security-crypto` (the Keystore is used directly); Paging and image loaders (lists are per cycle, photos are few); SQLCipher (section 9); Room 3 (section 13).

Sources: [AGP releases](https://developer.android.com/build/releases/gradle-plugin), [Built-in Kotlin](https://developer.android.com/build/migrate-to-built-in-kotlin), [Kotlin releases](https://kotlinlang.org/docs/releases.html), [KSP releases](https://github.com/google/ksp/releases), [AndroidX versions](https://developer.android.com/jetpack/androidx/versions), [Compose BOM mapping](https://developer.android.com/develop/ui/compose/bom/bom-mapping), [Room 3](https://developer.android.com/jetpack/androidx/releases/room3), [Play target API rules](https://support.google.com/googleplay/android-developer/answer/11926878), [Android 17 changes for apps that target it](https://developer.android.com/about/versions/17/behavior-changes-17), [F-Droid inclusion policy](https://f-droid.org/docs/Inclusion_Policy/), [FSF licence list](https://www.gnu.org/licenses/license-list.html).

## 12. Still to check

| What | Where it gets checked |
| --- | --- |
| Bangla text joins correctly in `PdfDocument` output (expected, since it uses the screens' text engine) | First PDF build (M4) |
| Android 10 accepts a backup written to `Documents/` through MediaStore; if not, Android 10 joins the folder-picker path | Android 10 emulator (M2) |
| Auto Backup brings the Google copy back for GitHub and F-Droid installs | Spike part 2 |
| A live SMS's sent time falls in the same minute as the inbox's, so fingerprints match (if not, the R11 check still catches the duplicate) | Spike part 2 |
| Starting the app's process for an SMS fits well inside R3's 5 seconds | Spike part 2 |
| On Android 15 and newer, an APK opened from the browser's downloads gets "Restricted setting" for SMS, and F-Droid and Obtainium installs don't. adb installs skip the restriction, so they can't show it | Android 15 emulator, installing through its own browser and Files app (M1) |
| The sample tests also pass on Android's regex engine | First release check |
| KSP 2.3.16 and ktoml 0.7.1 (built with Kotlin 2.2) work with Kotlin 2.5.0; if not, Kotlin 2.4.21, or tomlj. ktoml works: it read every rule file in M1.2, and KSP built Room's code in M1.5 (21 Dec) | First build |
| Frankfurter's exact response, and which of its sources give BDT | Building the rates client (M3) |

## 13. Decisions

| Decision | Chosen | Considered and why not |
| --- | --- | --- |
| Code layout | Three modules: `:sms`, `:core`, `:app` | One module: money rules could slip into Android code and need a phone to test. A module per feature: build overhead for a one-owner app |
| Rule format | TOML, samples in the same file *(my call)* | JSON: every backslash doubled (`"Tk\\s*([\\d,]+)"`). YAML: indentation and "no means false" traps. A Kotlin class per bank, as PennyWise does: a new bank would need code |
| TOML reader | ktoml (MIT) | tomlj (Apache-2.0, but needs the ANTLR runtime). Our own reader: more code to test |
| Database | Room 2.8.5 *(my call)* | Room 3.0: newer, but WorkManager 2.12 uses Room 2, so the app would carry both. SQLDelight: a second code generator for no gain |
| Language setting | Android's per-app language | DataStore: two stores that could disagree, and a file read before the first screen |
| Wiring | One hand-written `AppContainer` | Hilt: code generation and slower builds. Koin: a library for about 50 lines of code |
| Navigation | Navigation 3 | Navigation 2: mature, but the library owns the back stack; Navigation 3 is stable and lets the app own it as a plain list |
| SMS capture | Manifest receiver plus catch-up | Becoming the default SMS app: a whole messaging app to build. Reading notifications: a broader permission over every app's notifications. Polling the inbox: extra wakes (Q4) |
| Daily jobs | Inexact alarms that may fire in Doze for 9 am and 9 pm; WorkManager for midnight *(my call)* | WorkManager for all three: its jobs wait for Doze's short wake-ups and the app's standby group, so a 9 pm question could come hours late. Exact alarms: a special permission, not granted to new installs on Android 14+. A foreground service: always running (Q4) |
| Money | `Long` minor units plus currency code | `Double`: can't hold 0.10 exactly. `BigDecimal` everywhere: slower and wordier; used only for rate maths |
| Backup lock | PBKDF2-SHA256 (600,000 rounds) and AES-256-GCM from Android's built-in crypto *(my call)* | Argon2id: OWASP's first choice, but needs an extra library. Tink: well tested, but a large library. A password-protected zip: the classic zip lock is weak |
| Phone-folder backup | MediaStore on Android 10+, folder picker on 8–9 *(my call)* | Storage permission on 8–9: not in Q1's permission list. Folder picker everywhere: an extra system screen in every setup |
| Google copy | Android Auto Backup carrying only the backup file | Google Drive API: sign-in, Play Services and more network code, against Q1 and F-Droid's rules |
| Rates source | Frankfurter v2 *(my call)* | fawazahmed0 exchange-api: open (CC0) but doesn't say where its rates come from. open.er-api.com: closed, needs attribution, NonFreeNet. Bangladesh Bank: web pages only, no API |
| HTTP | `HttpURLConnection` | OkHttp, Retrofit, Ktor: one GET doesn't need them, and they'd add code for the Q1 scan to allow |
| Q1 check | Scan of the release app's compiled code *(my call)* | Konsist source rules: can't see library code. Review by hand: easy to forget |
| Charts | Compose Canvas | Chart libraries: size, and less control of the look |
| PDF | Android's `PdfDocument` | PDF libraries: megabytes; iText is AGPL or paid |
| Fonts | Bundled in the app | Google's downloadable fonts: need Play Services and the network |
| Target SDK | 36 | 37: Android 17's 3-hour hold on SMS with codes is untested |
| Startup | Library profiles and `profileinstaller` | Our own Baseline Profile now: a fourth module; added only if Q3 fails |
| Database encryption | None; app-private storage | SQLCipher: native libraries in every APK, against Q3 |

## 14. Owner decisions, 21 Dec (were open questions)

The owner accepted every recommendation below on 21 Dec 2026.

1. **When should the app ask to send notifications (Android 13+)?** Setup has no step for it yet.
   Decided *(owner, 21 Dec)*: right after the SMS popup, on the same screen, because the fake-SMS warning (R59) depends on it. Changed *(owner, 25 Dec)*: from Home, the first row of "Make it yours", as a popup between two setup pages is easy to lose.
2. **Two SIMs with the same brand** (two bKash numbers): one account or two? Both send as "bKash".
   Decided *(owner, 21 Dec)*: two accounts split by SIM and named by you, so each balance and the balance check (R60) stay right. Android's SIM numbers change on a new phone or a new SIM, so after a restore the app asks once which account each SIM is *(my call)*.
3. **Backup folder on Android 8–9**: the system folder picker once, or a storage permission?
   Decided *(owner, 21 Dec)*: the folder picker, which keeps Q1's permission list true.
4. **Stay on target 36 for v1.0?**
   Decided *(owner, 21 Dec)*: yes; test money SMS on an Android 17 emulator before moving to 37, which Google Play will likely require from late 2027.
5. **If Android doesn't restore the Google copy for GitHub or F-Droid installs**, is the phone-folder backup enough?
   Decided *(owner, 21 Dec)*: yes; keep R62, and have Settings say the phone-folder backup is the one that always works.
6. **An SMS in another currency arrives before any rate was ever fetched.** What then?
   Decided *(owner, 21 Dec)*: save it in its own currency marked "Rate needed", list it with Unread, and count it once a rate is fetched or typed.
7. **What does TalkBack read for a hidden figure?** (`design/prototype-gaps.md`)
   Decided *(owner, 21 Dec)*: "Hidden. Double-tap to show", then the figure for 5 seconds, like a tap.
8. **Restore and hand-added entries newer than the backup** (`design/prototype-gaps.md`): keep or remove them?
   Decided *(owner, 21 Dec)*: warn first ("Cash entries added after 19 Dec will be removed"), then replace; SMS entries come back through catch-up.
9. **Morning reminders at about 9 am?**
   Decided *(owner, 21 Dec)*: yes, one morning wake for bills, loans, the Friday summary and the backup reminder.
