# Taka Kothay: User flows

Status: draft 1, updated 2026-12-21. Goes with `02-requirements.md` (R-numbers) and `04-risks.md`.

Each flow says what starts it, the steps, what can branch off, and where it ends. *(my call)* marks something the requirements didn't settle, proposed here for the owner to confirm. The look of each screen comes in the next step, the wireframes.

## App map (confirmed 2026-12-20)

Four tabs along the bottom, plus Settings behind a gear icon at the top of Home.

| Tab | What's there |
| --- | --- |
| **Home** | Left to spend on top, or Spent so far with no plan (R71). Then Where it went, the latest entries, and **+ Add**. |
| **Entries** | Every entry, newest first, or the month as a calendar, with search and filters (R21, R74). What needs a look, unread SMS too, opens from here one at a time. |
| **Plan** | Bills and installments, daily costs, limits, savings goals. |
| **People** | Lending and borrowing, family. |
| Settings (gear) | Language (first), accounts, categories, receivers and rules, payday and cycle, currency, lock, Hide salary, Hide balances, backup and restore, Recently deleted, notifications, Ignored SMS, export, How do I...? (R78), About. |

An eye on Home, beside the gear, hides all money on every page (R70). **Hide salary** and **Hide balances** are switches in Settings (R42, R65); Hide salary is also offered on the salary question in A1.

## A. Getting started

### A1. First open

Starts when: the app is opened for the first time.

*(Redrawn 25 Dec, owner; `design/mockups/first-open-note`.)* A coin rolls along a line at the top, one stop for each of the five steps: which way, accounts, salary, cash and lock. The bar stays still while the page under it slides in, so nothing blinks in between.

1. **Welcome.** The icon's ৳, big, with its coin dropping in once, the name (Taka Kothay? in English), the motto "Know where every taka went." (প্রতিটা টাকার খবর রাখুন।, also in About; owner, 25 Dec) and what the app does. বাংলা / English, with the phone's language picked by default (R47). "Restore from a backup" leads to H3.
2. **How do you want to start?** *(Owner, 26 Dec; `design/mockups/own-way-note`.)* **Automatic, from your SMS** comes first, marked Recommended, with what happens in plain words and a small example. Under it, quieter, **I'll type it myself**, which goes to A1b. A tap only picks one, SMS at first, and **Next** goes on, as on the other pages *(owner, 26 Dec; `start-credit-note`)*. Settings can switch later.
2b. **Automatic, from your SMS.** A made-up SMS turning into an entry, and three lines: it reads only money SMS, never sends one, and they stay on this phone. It also warns that Android's own popup will say "send and view SMS" (spike finding). **Allow SMS**, or **Not now**, back to the choice.
3. **Android's permission popup.** Allow goes to step 4; Don't allow goes to A2. On Android 15 and newer, a downloaded APK gets "Restricted setting" instead of the SMS popup; the screen then shows the App info › ⋮ › Allow restricted settings steps (07 section 9). Notifications aren't asked for here any more, but from Home (step 9).
4. **Reading.** The number of money SMS found so far, counting up, with a bar for each of the last 6 months (R2).
5. **Your accounts.** "Which accounts are yours?", all ticked. Untick any that isn't yours, for example a parent's bank SMS that comes to your phone. Unticked accounts are left out of every total *(my call)*. No balance or total shows here: whose they are doesn't need it, and there's no PIN yet *(owner, 25 Dec)*. If none are found it says "No money SMS yet", and goes on.
6. **Is this your salary?** What was found, with its amounts as dots; a tap shows one for 5 seconds *(owner, 25 Dec)*. "Hide my salary in the app" is off (R42), and "Your month" has the ways of R28. With no salary found, the ways are the question.
7. **Cash on you now** (optional). The starting amount for the Cash wallet (R22). It can be skipped.
8. **Choose a PIN.** Typed twice, or Not now (R43). Its recovery code comes on a slip that a tap copies, then the fingerprint is offered, and one touch on the sensor turns it on *(owner, 26 Dec; the switch in Settings too)*. Closing the app before the cash step is done starts setup from the first page the next time; just switching to another app and back keeps your place *(owner, 23 Dec; the second part is my call)*.
9. **Home**, with **Make it yours** until all is done, or its X: tag the 5 biggest receivers of this month and the last one (R14; owner, 26 Dec), plan your month, keep a backup (R56, R62). A line shows how many are done, and those sit small at the end. Once, Android's own box asks about notifications, and then the tour shows four things on Home (R78). With nothing on Home yet it says "Start with one entry" instead.

Ends at: Home, with both answers showing.

### A1b. Typing it yourself *(owner, 26 Dec)*

No SMS is read, and nobody asks about your salary.

1. **My spending each month?** Typed on the pad, with what that is a day. Partway into a month, it also says what's for the days left: Tk 8,000 on 26 Dec is Tk 1,550. **Skip** leaves the plan out.
2. **Setting money aside?** Family support, and any category you add. They begin next month when this one has already started. **Use this plan**, or **Skip**.
3. **What do you have now?** To spend, and saved (R22). A guess is fine. **Skip** leaves it for My money to ask.
4. **Choose a PIN**, as in A1, then **Home**, where Android's own box asks about notifications, once, and then the tour (R78). The **Evening reminder** is in Settings, off at first: at 9 pm, only on a day with nothing written. **Make it yours** has the plan, your bills and a backup.
5. "Automatic, from SMS instead", on the empty Home and in Settings, goes on with A1 from the SMS page, after your PIN when you have one. No new PIN is asked for. The plan is then for the whole month, as its SMS tell all of it.

### A2. SMS access refused

1. In setup you go on by typing it yourself (A1b). Later, when Android stopped allowing it, Home has a banner: "Taka Kothay can't see your SMS. Entries you add by hand still work." (R1)
2. Tapping the banner shows the explanation again, then Android's popup.
3. If Android won't show the popup again (it was refused twice), the app opens its page in Android Settings with one line on what to switch on.

### A3. Unlocking

1. The app opens to the lock screen: the ৳, the name, the motto and the pad. With the fingerprint on, Android's box for it comes by itself over the pad, once each time; Use PIN closes it, and the fingerprint's own key brings it back *(owner, 26 Dec)*. Once open, the page stays until the app under it is all there, then fades in 0.2 seconds, as Android's own lock does *(owner, 26 Dec)*.
2. "Forgot PIN?" leads to H4.
3. Locking happens after 5 minutes away, or as you choose (R43). The recent-apps screen shows a plain cover, not the content.

## B. Every day

### B1. A payment SMS arrives

Starts when: a money SMS arrives from a known sender, even with the app closed (R3).

1. The entry is created within 5 seconds.
2. If the receiver is already tagged: a quiet notification, "Tk 250 to Shwapno · Groceries" (R45).
3. If the receiver is new: a notification with the 3 most likely categories as buttons, plus **More**. Tapping a category tags the receiver, so future payments to it are tagged too (R14, R45; confirmed: the notification sets the rule for the shop, not just this one entry).
4. The widget updates (R44). If the payday forecast flips from "on track" to "short", a separate notification says so (R46).

Branches:

- It's the salary and Hide salary is on → "Salary arrived from DBBL", without the amount (R42).
- Cash out or ATM withdrawal → E1. Own transfer → E2. Ordinary-number scam SMS → F2.
- The SMS can't be read → F1.

### B2. Opening the app

1. Unlock (A3).
2. Catch-up quietly reads any SMS the background listener missed (R4). If it finds any, a short message says "3 new entries".
3. Home shows, at the top, **Left to spend** with how much that is a day, or **Spent so far** with no plan (R29, R71). Below that: Can I afford it? and My money, Where it went with the three biggest, and the latest entries. Where it went opens every category with its bar and the change from last month (R54), and what isn't counted as spent.
4. If there are Unread SMS, Home shows "3 SMS to sort when you have time" (F1).

### B3. Adding cash spending

Three ways in:

- **+ Add** on Home or Entries.
- The **quick settings tile**: swipe down from the top of the phone and tap "Write a spend" (R53).
- The **Add** button on the widget.

Steps:

1. An amount pad opens. From the tile or the widget, it opens over whatever is on screen, without unlocking, because it can only add (R53).
2. The seven categories you use most, each with its picture, and **More**. Optional: note, date (defaults to today), event tag. For money that came in, who gave it instead, with the last three names a tap away.
3. **Save.** The Cash wallet goes down by that amount.

Branch, more than your cash: when a new spend, dated after the last count, would take the wallet from zero or more to below zero, the app asks what's on you now. **Update and save** sets the wallet to it (Tk 760, a spend of Tk 900, Tk 300 now: the Tk 440 gap is noted as cash from elsewhere). **Save anyway** leaves it below zero, and it isn't asked again until the wallet is back at zero or more *(my call)*.

Save returns you to where + Add was tapped.

**Count**, beside what the Cash wallet has, opens Count your cash (R22): what came and went since the last count, what should be on you, and what is. The difference becomes Cash, not itemised, or cash from elsewhere when there's more.

### B4. Tagging a receiver

1. Tap an untagged entry, then pick a category.
2. If there are earlier entries from the same receiver: "Also tag the 12 earlier ones from Shwapno?" Yes or No (R14). After a No, giving another untagged one the same category asks again *(my call)*.
3. For a phone number, the page has the row "Name this number" ("01711… → Ammu", R16). Nothing pops up to ask for it *(my call, 22 Dec)*.

### B5. Fixing an entry

Entry detail shows every field plus the original SMS (R20). From there:

- **Amount, name and date:** Edit, for an entry you added (the add sheet) or made from an SMS (its form).
- **Change category:** asks "Just this one, or all from Shwapno?" (R15, R14).
- **Mark as a transfer** (E2), **a loan** (E4) or **family** (E5).
- **Split** (R73): with how many, evenly or your own amounts, names optional. The others' shares show on their pages, and tapping one opens the payment.
- **Add a note or photo** (R41), or **add an event tag** (G2).
- **Hide this entry:** it leaves the totals and can be shown again. Several at once: hold a row in Entries to select, tick the others, then Hide, or Category, which changes only those and no rule *(my call)*. No swipe to hide (21 Dec). Hiding one side of a paired transfer hides the other side too, so the totals stay right *(my call)*.
- **Hide and Delete** are last in the menu at the top right, and ask first (25 Dec).
- **Delete** (entries you added; SMS entries are only hidden, and a count's entry is neither, with **Count your cash** on its page, *my call*): the entry moves to Recently deleted, and the bar says so with **Undo** (R66, 21 Dec).
- **Finding hidden entries:** each cycle's list ends with "2 hidden entries"; tap it for the hidden list, open one, Show again. In that list you can also tick several and show them again together *(my call)*. Filter › Hidden also lists them (21 Dec).

### B6. Daily costs (R64)

For cash that goes out the same way on set days, like office or university transport. Added 21 Dec.

1. Plan → **Daily** → **+ Daily cost**.
2. Fields: name ("Office transport"), amount on the pad (Tk 150), category (Transport) and the days (Sun to Thu picked; Fri and Sat not). **Parts** are optional: rickshaw 40 + bus 35 + bus 35 + rickshaw 40, and their sum fills the amount.
3. **Each day:** pick **Add by itself** or **Ask me each day**.
4. **Days off:** the government holidays come ticked, from the year's list inside the app, all but Chaitra Sankranti (hill districts only). Untick any your office or university stays open on; the two Eids say "May move a day", and a moved day is fixed by hand. Add your own days off as a date or a range, like leave (optional).
5. Save. The payday answer now sets aside the days left before payday (R29): from Sun 20 Dec to payday on Thu 24 Dec, that's 4 × Tk 150 = Tk 600.
6. Each office day in the evening: added by itself, a cash entry "Office transport, Tk 150" appears, marked as a daily cost. Asked, a notification comes: "Office transport, Tk 150 today?" → **Yes** (added), **Change** (the pad opens with 150) or **Not today** (nothing added).

Branches:
- A day you didn't go, or went by CNG: open that day's entry → **Not today** (moved to Recently deleted, with Undo; R66) or **Change amount**.
- A day left unanswered waits in **Needs a look** with the same three answers.
- Plan → Daily → the daily cost → **Edit**: change anything, including Add by itself or Ask me each day; or **Stop** it. Entries already made stay.

## C. Payday

### C1. Payday found from SMS

1. After two months of salary-like credits (or one SMS that says "salary"), Home shows a card: "Is this your salary? Tk 45,000 on 25 Nov and 24 Dec." (R26)
2. Yes marks them and opens Settings › Your month, where the salary already counts for the next month and the other two ways can be picked (R28). The payday answer joins in M2.
3. "No, it's other income" keeps it as plain income and stops asking about this sender.

### C2. No fixed income

1. In first open (A1, step 6) or in Settings: **No fixed day**, then the date money is next expected, plus an amount if known (R27). A tick under it offers "Hide my income in the app", unticked (R42).
2. Home counts down to that date.
3. When the date passes with no money: "Did your money arrive?" Yes, or set a new date.

### C3. Salary is late

1. Payday passes with no salary SMS.
2. Home says "Salary not arrived yet (expected the 25th)" and the old cycle continues (R50). Free to spend still shows; safe per day is replaced by the late notice *(my call)*.
3. The new cycle starts by itself when the salary SMS arrives, or by hand with "Start new cycle" (for example when the salary came in cash).

### C4. Plan my month

1. Home → the figure → the plan, or **Plan my month** when there's no plan, or Plan → the month's plan. While the salary is hidden, it asks for the PIN or fingerprint first (R42).
2. What came in shows on top, split into **Savings**, **Family support** and **My spending** (R29). Without a plan it's a first guess.
3. **−** and **+** move an amount by Tk 500, or tap it to type one, and the others move so every taka has a place *(owner, 25 Dec: `design/mockups/plan-note`)*. **Add a part** takes any category; Saved or invested opens Savings instead.
4. **Use this plan.** It carries on each month until you change it. The Plan tab then shows what's left of My spending, a bar for each part, and the bills by their day. **Remove the plan** goes back to Spent so far.

### C5. Can I afford it?

1. Home → **Can I afford it?** → type a price (R51). When it isn't an easy yes: **When?** → pick what to put by a month → **Make it a goal** → its form, filled in → the month's plan; the sum.
2. One answer: yes with what a day still has, yes but tight, or not now with the month it would be.
3. Close. Nothing is saved.

### C6. Your reports

1. Home → **My money** → **Reports**, with a lock → PIN or fingerprint, once until the app locks → every report (R72): a month's bar or row opens it, and this month's is an estimate.
2. Out of sight: Settings → **Reports** → Hide Reports. Then on Home, hold the small print under the green → PIN or fingerprint. Settings → Reports → **Open reports** always works.
3. A month ends: Home says so once, with no amount → **Open with PIN** → its report → at the end **Plan** the new month, or **Keep the same plan**.

## D. Bills and plans

### D1. A repeating payment is spotted

1. The same receiver gets paid in 2 cycles running (R32).
2. A card: "Looks like a monthly bill: Link3, Tk 1,050. Add it?"
3. **Add** opens D2 already filled in. **Not a bill** stops asking about that receiver.

### D2. Adding a bill, installment or DPS

1. Plan → Bills → **+**.
2. Choose a type: **Bill** (repeats), **Installment** (a number of payments, like a phone EMI) or **DPS** (monthly until a date) (R31, R52).
3. Fields: name, amount (fixed or "about"), due day, the account it's paid from (optional), and the reminder (default 2 days before). Installments also ask for the number of payments and how many are already paid.
4. Save. From then on, the payday answer counts it whenever it falls due before payday.

### D3. A bill comes due

1. A reminder 2 days before: "DESCO, about Tk 1,200, due on the 5th." (R34) The bill's page has a switch to turn it off.
2. A matching payment SMS marks it paid by itself (R33). An installment moves on to "8 of 12 paid" (R52).
3. If the due date passes unpaid, an overdue card on Home offers **Mark paid** or **Skip this time**.

### D4. Setting a limit

1. Plan → Limits → **Add a limit** → a category → the most for a month (R35). What it took last month stands beside the pad.
2. A bar on the Plan and on the category's page shows what's left. Notices come at 80% and 100%.

### D5. Saving for a goal

1. Plan → Goals → **Add a goal**: what for, how much, by which month and from which. The app says how much to keep a month (R36). "Can I afford it?" makes one too: pick how much a month, and this form opens with the price and the month in it. Then the month's plan opens with it as a part of the savings. Keep the plan, and the goal is there.
2. The goal's page has **Put money in** and **Take out**, and when you did each.
3. Once a month the Plan asks which goals you kept for. A goal you're not sure of is held, and asked about again at the month's end; left out then, its money can go to My spending.
4. Bought: **I bought it** asks the price, or which entry paid, and the goal ends.
5. Writing a saving asks "Which goal is it for?", with "None of them" too. Delete that entry and it leaves the goal as well.

## E. Money that isn't spending

### E1. Cash withdrawal

1. A bKash cash out or ATM SMS → entry type **Cash out** → the Cash wallet goes up (R22).
2. Spent doesn't change; the fee goes under Fees (R17).
3. Its page offers what the plan still keeps, like family's: one tap writes it down as cash given (R22). Counting your cash asks the same about what's missing.

### E2. Moving money between your own accounts

1. A bank debit and a bKash "Add Money" of the same amount within 30 minutes are paired and shown once, as a **Transfer** (R24). So is a transfer from one bank that another of your banks received within 3 days, when only one match is possible. When more than one is, Needs a look asks "Did this Tk 500 in BRAC come from your own account?", with each debit it can be and "No, someone sent it" *(owner, 23 Dec)*.
2. If only one side is seen (for example, a bank that sends no SMS), the entry can be marked by hand with the switch "Between my own accounts" on its page. If both accounts sent an SMS, marking one joins the other when the amounts match (within 30 minutes for an Add Money, 3 days between banks) and the money out has no category yet, says "Joined with BRAC Bank, Sat 5 Dec" and offers Undo. When several fit, or up to Tk 10 or 2% less arrived *(my call)*, it asks which one, with "None of these" *(owner, 23 Dec)*.

### E3. Paying a credit card bill

1. A payment to your own card is a Transfer. The spending was already counted at each purchase (R25).

### E4. Lending and borrowing

1. A send-money entry → "What was this?" → **I lent it**. It's saved at once, and "Who did you lend it to?" can stay empty (R37). A number with a name fills it in. The due date comes with M3.
2. People shows "Rafi owes you Tk 2,000". Spent doesn't change (R38).
3. When money comes back to an account: its page → **They paid me back**. "Which loan is it for?" can stay on "Not written down before", or a loan you pick goes down by it. Partial amounts are fine.
4. Borrowing works the same way from a received entry, with **I borrowed it**, and back with **I paid back a loan**. The payday answer subtracts what's due before payday.
5. A reminder comes on the due date (R39).
6. A payment you made for someone: its page → **For someone else** → who. It leaves Spent, and they owe you. Cash they give back: Add → Got → their name, with **Paying you back** on.
7. My money lists who owes you, whom you owe, and whose money you hold.
8. People → **Settled** beside a loan closes it with one tap. The bar offers **Add to cash** and Undo.
9. A loan's page → **Got some back** → the amount, and whether it goes to Cash. **Lent more** adds to the same loan.
10. A loan that no SMS shows: People → **Add a loan** → the amount, and a name if you like.
11. Money to send on for someone (R77): its page → **Not my money** → whose. Then the payment → **From Rafi's money**. Their page shows what's left, or what they owe you.

### E5. Family support

1. People → a person → **Family**, or from an entry: "Ammu is family" (R40).
2. Money sent to them shows on the Family support line on Home: still counted in money out, but apart from your own spending.
3. If it's the same amount every month: "Make it a monthly bill?" so the payday answer counts it.

## F. When SMS go wrong

### F1. An SMS couldn't be read

1. Home → "3 SMS need a look" → Entries → Unread (R9). An earlier month's wait in that month's list.
2. Each one shows the original SMS, with three choices:
   - **Make an entry:** a form filled with the first amount found, the account and the date. Saving it takes the SMS off the list.
   - **Dismiss:** it leaves the list, and the bar says so with **Undo** *(my call)*.
   - **Help add this:** shows the masked text, then opens a ready-made GitHub issue in the browser (R10).

### F1a. Money moved with no SMS (R60)

1. Two SMS from one account don't follow from each other. A day later, in case an SMS is still on its way, Home counts it and Entries → Needs a look shows it: "Tk 800 left BRAC Bank ••0002 with no SMS", and between which two SMS.
2. **Add what it was:** a form with the amount, the account and the date filled in. Adding only a part leaves the rest.
3. **Leave it:** it goes, with **Undo**, and counts nowhere.
4. Gaps from before setup are only in Settings → Accounts → the account → **Moved with no SMS** *(my call)*.

### F1b. Whose card is it? (R25)

1. A bank has two of your accounts, and neither one's balance fits the card's SMS → Needs a look asks "Which account is card ••7777 for?"
2. Pick an account, or **It's a credit card**. Its earlier entries go along. An account's page in Settings lists its cards, and a tap there changes it.

### F2. A fake money SMS arrives (R59)

1. An ordinary phone number sends "You have received Tk 5,000…".
2. A notification: "Careful: this looks like a fake bKash SMS. Real bKash SMS come from 'bKash', not a phone number."
3. No entry is created.

### F3. Checking what was ignored

1. Settings → Ignored SMS shows OTPs, promos and failed transactions (R8), in groups, from the last 30 days.
2. **This is a money SMS** moves it to Unread, where F1 takes over. Fake SMS have a group too, without that button *(my call)*.

## G. Looking back

### G1. Into a category

1. Where it went → a category → its total, the change from last month (R54), a bar for each day, where it was spent, and its entries (R19).

### G2. An event: a trip, Eid or a wedding

1. Entries → long-press to select several entries → **Event** → "Cox's Bazar trip", or a new one (R55) *(my call: selecting many entries at once, since tagging a trip one entry at a time is tedious)*.
2. The arrow beside an event, or Search, opens its page: its total, the split by category and its entries. Its menu changes the name or deletes it, with Undo.

### G3. The year

1. Home → the cycle switcher → **Year** → months against categories, with each month's Spent, In and Family support (R57).

### G4. Finding an entry

1. Entries → search box: receiver, number, amount, note or tag (R21). It looks in every cycle. An amount has to match exactly: 500 finds Tk 500 and Tk 500.50, not Tk 1,500 *(my call)*.

### G5. A week's spending

1. Friday 9 am, if you turned it on: "Last week's spending. Tap to see it" (R58), without an amount.
2. Tapping it opens that week in Reports, where every week with spending can be opened too.

## H. Your data and privacy

### H1. Hide salary

1. Settings → Hide salary on, or tick it on the salary question in A1 → the salary and every total it's part of show as dots, and charts leave out their came-in bars (R42). Everything else stays visible.
2. Tap a hidden figure, or the chart, to see it for 5 seconds, like bKash's Tap for Balance (changed 21 Dec from press and hold).
3. Turn the switch off in Settings to show it for good.

With no fixed income (C2), the same switch reads **Hide income** and hides the expected amount, the money you confirm as arrived, and every total it's part of.

### H1a. Hide all money (R70)

1. Home → the eye → every amount on every page shows as dots.
2. The eye again → PIN or fingerprint, when the lock is on and you hid them since opening the app → they're back.

### H1b. Hide balances (R65)

1. Settings → **Hide total and balances** on, or the eye beside the total on My money → Money now, each account's balance, the Cash wallet, an entry's balance after, and the balance inside SMS text show as dots. Spending, safe to spend and the payday answer stay visible.
2. Tap one to see it for 5 seconds.

### H2. Backing up

Automatic (R62, offered in A1 step 9 or set up here):

1. Settings → Backup shows "Every day to Documents/Taka Kothay, last: today 00:14", plus a switch for a copy in your Google account, which works without a password too (26 Dec).
2. Nothing else to do: the daily backup runs with the midnight update (Q4), and the last 7 are kept.

By hand:

1. Settings → Backup → **Back up now**. "Receipt photos too" is a switch above it, there once you have any.
2. The first time: "Set a password?" Back up without one, or set one, typed twice, with the warning that it can't be recovered (R56). It can be changed or dropped later.
3. Android's file picker: Drive, Downloads or anywhere.
4. "Last backup: today" shows in Settings. With no backup for 30 days, a monthly reminder asks (R61).

### H3. Restoring on a new phone

1. If the Google account copy was on (R62): after Taka Kothay is installed on the new phone, first open says "Found a backup from 19 Dec. Restore it?" → enter the backup password.
2. Otherwise: first open → Welcome → **Restore from a backup** → pick the file (from `Documents/Taka Kothay`, Drive or wherever it was saved) → enter the password, if it has one (R48, R56).
3. Everything comes back. Then the SMS permission step, and a catch-up import of SMS received since the backup. Duplicates can't happen (R11).

### H4. Forgot the PIN

1. Lock screen → **Forgot PIN?** asks for the recovery code that came with the PIN. The right one → choose a new PIN, which comes with a new code (R43).
2. No code: if fingerprint was set up, it still opens the app, and a new code or PIN can be made in Settings → Lock.
3. Neither: clear the app's data in Android Settings, then restore a backup (H3).

### H5. Export

**Before any copy is made** (21 Dec), one step: **Hide salary**, **Hide balances** (also inside the SMS text) and, for a report, **Leave out entries** (pick them from the list). They start as the app's settings and apply to this copy only.

1. Entries → **Download** (top right; this cycle is picked), or Settings → Export → choose **PDF report** or **Excel**.
2. PDF report: pick the cycle (this one is picked) or a date range → Export → the step above → Android's share/save sheet (save to Downloads, or send). The report: totals, spending by category, bills, loans and family, then every entry; what you chose to hide prints as dots (R49).
3. Excel: a month, dates or everything, and what to leave out → the step above (without Leave out entries) → the same sheet (R49).

From one entry or one bill (21 Dec):

- **An entry:** Entry detail, or Needs a look → **Share** (top right) → its receipt, with **Add the original SMS** (off) and **Picture** or **PDF** → **Send**: Android's share sheet; **Save**: Pictures or Downloads (R49).
- **A bill:** Plan → Bills → the bill → **Share** or **Download** (top right) → pick the period (this year is picked) → a PDF of every payment (it holds no salary or balance, so the step above is skipped) → the same sheet.

### H6. Language

1. Settings → Language → the phone's language, which comes first, বাংলা or English (R47). It changes at once, with no restart.

### H7. Spending in another currency (R63)

1. On the amount (Add cash, or fixing an entry), tap the currency next to it and pick one, recent ones first: say USD, then 500 for a TV.
2. Under the amount: "= ৳61,200 at ৳122.40, today's rate". With no connection: the last rate and its date, or type a rate.
3. Save. The entry shows ৳61,200 as its amount and "Paid USD 500 at ৳122.40" under it. Totals and the payday answer count ৳61,200.
4. A card SMS in another currency arrives the same way; if the bank SMS states the taka it charged, that amount is used.
5. Settings → Currency sets the default currency (taka at first).

### H8. Recently deleted (R66)

1. Delete an entry you added, a category you added or a receiver rule → the bar says "Moved to Recently deleted" with **Undo**.
2. Settings → **Recently deleted**: everything deleted in the last 60 days, each with its days left.
3. Tap one → **Restore** (back as it was, totals included; a category takes back the entries that moved to Other) or **Delete now** (asks first, then gone for good).
4. Left alone, each is removed for good 60 days after it was deleted.

### H9. Turning off what came with the app (R6, R13)

1. Settings → Categories → one that came with the app → switch **In use** off. It moves to **Turned off** at the end of the page, and the same switch brings it back.
2. Settings → Accounts → **Banks and wallets** → switch a bank or wallet off, and the app stops reading its SMS. Switched on again, it reads the SMS that came meanwhile.

## Screen list (for the wireframes)

**Setup:** Welcome · SMS explanation · Reading · Your accounts · Is this your salary? · Cash on you now · Choose a PIN · Recovery code · Restore found · Lock screen

**Home:** Home · Plan my month · Can I afford it? sheet · Category page · Tag page · Year view

**Entries:** Entries list (search, filters, multi-select) · Entry detail (Share and a menu at the top right) · Send the receipt sheet (picture or PDF, with or without the SMS) · Category picker sheet · Add cash sheet (also opened from the tile and the widget) · More than your cash · Count your cash · Unread SMS · Help add this preview

**Plan:** Bills and installments list · One bill (payment history, Share, Download) · Bill edit · Daily costs list · Daily cost edit · Days off (government holidays, own days off) · Limit sheet · Goal page · Goal edit

**People:** People list · Person page (loans, family)

**Settings:** Settings · Accounts · Categories · Receivers and rules · Payday and cycle · Currency · Notifications · Language · Lock · Backup and restore · Export · Recently deleted · Ignored SMS · How do I...? · One job, in 3 steps · About (licence, "not affiliated", source link)

**Outside the app:** Widget · Quick settings tile · Notifications: payment, daily cost question, bill due, limit, loan due, running short, a week's spending, fake SMS warning, backup reminder
