# Taka Kothay: Brief

Status: draft 3, updated 2026-12-21. App name: **Taka Kothay** (টাকা কোথায়?, "Where's the money?").

## The two questions it answers

1. **Where did my money go?** This cycle, by category and by who got it.
2. **Will I make it to payday?** What's free to spend, a safe amount per day, and whether there'll be money left on payday.

## Problem

In Bangladesh, money goes out through bKash, Nagad, Rocket, bank cards and cash. Every non-cash payment already sends an SMS, but those messages sit scattered in the inbox between OTPs and promos. Nothing adds them up, so people can't say where the money went. Nothing looks ahead either, so the month's last week comes as a surprise.

## What it is

A free, open-source Android app. It reads money SMS on the phone, turns each one into an entry, and answers both questions with no typing for anything that sent an SMS. Cash, loans to friends and bills are added by hand or matched from SMS. Nothing ever leaves the phone.

## Who it's for

People in Bangladesh who pay through bKash, Nagad or a bank, starting with:

- **Salaried people** (like the owner): paid on a fixed day, mostly asking "will I make it?"
- **Students, freelancers and small business owners:** income on no fixed day. They set their own "next money" date.
- **People who support family:** money sent home each month is shown on its own line, apart from their own spending.

The owner's phone (OnePlus 9RT, Android 14) is the first test phone.

## Why open source

- **Trust:** an app that reads your SMS has to show its code. Anyone can check that it never sends anything anywhere.
- **Coverage:** every bank words its SMS differently. Each sender's rules live in one plain file with sample messages, so anyone can add their own bank through GitHub without touching app code.

## Success looks like

**For the owner, after the first full cycle of daily use:**

1. Every money SMS from a known sender is visible somewhere: as an entry, in Unread SMS or in Ignored. None vanish.
2. At least 95% of them are read correctly, with no fixing by hand.
3. Both questions are answered on the first screen, in under 5 seconds from tapping the icon.
4. The payday forecast made 10 days before payday lands within Tk 1,000 of what's actually left.
5. After two weeks, most new entries arrive already tagged.

**For the project, at the public release (v1.0):**

- Listed on F-Droid and on GitHub Releases.
- Reads bKash, Nagad, Rocket, Upay and at least 5 banks.
- Someone other than the owner has added a sender through GitHub.

## Goals

- Capture all bKash, Nagad, Rocket, Upay, bank and card money movements from SMS, without typing.
- Answer both questions on one screen, over a payday-to-payday cycle.
- Count every taka once: transfers between your own accounts, cash withdrawals, card bill payments and loans are never counted as spending twice.
- Cover real life: bills and subscriptions, installments and DPS, irregular income and late salary, budgets, savings goals, lending and borrowing, family support, event tags (trips, Eid, weddings), notes and receipt photos.
- Help decide before spending: "Can I afford it?" and comparisons with last month.
- Keep people safe: warn about fake money SMS, catch misread amounts, and back up automatically.
- Feel instant, even on cheap phones.
- Work fully in Bangla and in English.
- Handle other currencies: a default currency you choose, and spending in any other currency converted at the day's rate, showing both amounts (added 20 Dec).

## Non-goals (not in version 1)

iPhone (iPhone apps can't read SMS at all), sign-in, sync or any server, the Play Store (planned for later), sending money or paying from the app, stocks and investments, splitting one payment across categories, and AI chat.

## Anti-goals (a failure even if it works)

- Any data about the person leaves the phone without their yes. The app goes online for exchange rates and to look for updates only (owner decisions, 20 and 25 Dec), and those requests carry nothing about the person. The one data exception: a password-locked backup copy in their own Google account, which they choose at setup and Google can't read.
- It counts a scammer's fake "you have received" SMS as real money.
- The same money is counted twice.
- A money SMS is dropped without a trace.
- The payday answer looks confident when its numbers are stale. Old balances must say how old they are.
- It's slow to open, or it noticeably drains the battery.
- Adding a new bank needs app code rather than a rule file.

## Constraints

- **Zero cost to build and maintain.** Only free tools and services: the JDK, the Android SDK and Gradle on the owner's PC; GitHub for the public repo, cloud builds, releases and pages; and F-Droid. There's no server. Two possible one-time costs of $25 each: Google's developer verification, if it reaches Bangladesh in 2027 (the owner has decided to pay it then, so anyone can install the app normally), and the Google Play fee, only if the app goes on Play later. One fee covers both: a Play Console account also verifies apps installed outside Play (11 section 8).
- Android only. The OnePlus 9RT (Android 14) is the first test phone, and OnePlus phones are known for stopping background apps.
- One APK signing key for the app's whole life. If the key is lost, updates can't install over the app.

## Decisions made

| Decision | Chosen | Considered and why not |
| --- | --- | --- |
| First audience | Bangladesh | Worldwide: weaker everywhere, nothing that sets it apart. India: already has open-source apps like this. |
| Built with | Kotlin + Jetpack Compose (native Android) | Expo / React Native, Muse's stack: bigger APK, slower to open, SMS still needs Kotlin, harder for F-Droid. |
| Name | **Taka Kothay** (টাকা কোথায়?, "Where's the money?") | Hisab (crowded with existing apps), Khoroch, Mash Shesh, Beton. |
| How it's built | Command-line build tools on the owner's PC (no Android Studio), installed to the phone over USB or Wi-Fi. Google's free emulator for tests without a phone, and scrcpy to show the phone's screen on the PC. GitHub Actions builds the public releases. Installed in `D:\android-build`. | Cloud-only builds: 5–10 minutes per change. |
| Sign-in and data | No sign-in, phone only. Password-locked backups: automatic, daily, to a phone folder; plus, if the person says yes at setup, a locked copy through Android's own backup to their Google account. | Backing up through Google Drive's own libraries: closed-source code, which F-Droid doesn't allow. Accounts and sync: need a paid server that's a target for attacks. |
| Developer verification (2027) | Pay $25 once when it reaches Bangladesh | Stay unverified: users would need Android's "advanced flow" (developer options, a restart, a 24-hour wait), which most won't do. |
| Navigation | 4 tabs: Home, Entries, Plan, People; Settings behind a gear | 3 tabs: loans and family buried under bills and budgets. |
| Where people get it | GitHub Releases + F-Droid, both free. Google Play later if needed: it allows SMS access for money apps after a review, and its one-time $25 fee is the plan's only possible cost. | Play Store from day one: review, a privacy policy and the fee, all while the app is still changing. |
| Licence | GPL-3.0: changed copies must stay open source | MIT: allows closed paid copies. |
| Payday | Learned from salary SMS and confirmed once; can be set by hand | Typed by hand only: many people never open Settings. |
| Cycle | Payday to payday; a calendar month when no payday is set | Calendar month always: the chart and the forecast would cover different stretches. |
| Cash | A Cash wallet: withdrawals move money in, logged cash spends move it out | Spent at withdrawal: logged cash would count twice. |

## Similar apps

There are open-source SMS expense trackers on F-Droid: PennyWise AI (AGPL-3.0), Cashiro and MyFinanceMate (also Jetpack Compose). Going by their store pages, all three target Indian bank SMS, and none mentions bKash or Nagad. On the Play Store, some apps aim at Bangladesh: Pocket Clear says it logs bKash, Nagad and cash together, and Koshly and Batwa read SMS. None of their listings we saw says it is open source. We haven't looked at any of them in depth. That's worth doing before the design step, to borrow what works and see what they miss.

## Next

The planning documents, in order:

| # | Document | Status |
| --- | --- | --- |
| 1 | Brief (this file) | Draft 3 |
| 2 | Requirements: `02-requirements.md` | Draft 3, R1–R66 |
| 3 | Sample SMS set: 3–5 real messages per sender, numbers masked | Waiting on the owner |
| 4 | Spike: `03-spike-results.md` | Part 1 (virtual phone) passed; part 2 waits for the OnePlus |
| 5 | Risks: `04-risks.md` | Draft 1, owner decisions made |
| 6 | User flows: `05-user-flows.md` | Draft 1 |
| 7 | Wireframes `design/wireframes/`, then mockups `design/mockups/`: a clickable prototype in Bangla and English, light and dark, with PDF samples in `design/pdf/` | Done 21 Dec |
| 8 | Architecture: `07-architecture.md`; data model: `08-data-model.md` | Done 21 Dec: reviewed (coverage, Android, money), owner accepted every recommendation |
| 9 | Test plan `09-test-plan.md`, build plan `10-build-plan.md`, release setup `11-release.md` | Draft 1, 21 Dec |
