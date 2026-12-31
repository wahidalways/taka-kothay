# Taka Kothay: Requirements (version 1)

Status: draft 3, updated 2026-12-21 (R64–R66, export, hiding entries). Goes with `01-brief.md`.

How to read this:

- Each requirement has a **Check** line that says how we'll know it's done.
- *(my call)* marks a proposal the owner hasn't confirmed yet.
- **[M1]**–**[M4]** is the build stage (section 13). M1 is the first build the owner can use daily; M4 ends with the public v1.0.

## 1. Reading SMS

**R1 Permission [M1].** One screen explains why SMS access is needed and that nothing leaves the phone, then asks for it. If it's refused, the app still opens, with manual entries working and a banner to allow SMS access later. *(Owner, 26 Dec: SMS is the recommended way, and typing everything yourself is the other. Whoever picks that sees no banner.)*
Check: refuse → main screen with the banner; allow from the banner → the first import starts.

**R2 First import [M1].** Reads the last 6 months *(my call)* of SMS from known senders and shows a progress bar.
Check: 6 months of inbox imports in under 20 seconds on the OnePlus 9RT.

**R3 Live capture [M1].** A new money SMS becomes an entry within 5 seconds, even when the app is closed or swiped away.
Check: swipe the app away, make a bKash payment, open the app → the entry is there, with the SMS time.

**R4 Catch-up [M1].** Every time the app opens, it re-reads the inbox from the last SMS it saw. If the phone blocked the background listener, entries arrive late but never go missing.
Check: force-stop the app, receive a money SMS, open the app → the entry appears.

**R5 Senders on day one.** Every bank and wallet that sends money SMS to the owner's phone **[M1]** *(owner decision, 21 Dec)*: bKash, Nagad, Upay and gpay; DBBL (16216), BRAC Bank, and ONE Bank (its "ONE Bank." and "OBL CARDS" senders). R24 and R25 need these banks for their Checks. Rocket and every other bank and card we have real samples for **[M4]**. City Bank, EBL, MTB, Al-Arafah Bank, Pubali Bank, Uttara Bank and Pathao Pay came sooner *(owner, 25 Dec)*, with wording from open projects instead of our own samples, so the app marks them as new until real ones arrive. Credit card SMS stay in Unread: their balance is what's left of a limit, not money.

**R6 Sender rule files [M1].** Each sender's reading rules live in one plain file in the repo, together with that sender's sample SMS (with fake numbers). The samples run as tests, so a rule change that breaks one fails the build. New senders reach users through app updates, and the app then reads that sender's SMS from the last 6 months *(owner decision, 21 Dec)*. A bank or wallet the app can read can't be deleted, only turned off and on again *(owner decision, 22 Dec)*. Turned off, its new SMS aren't read or kept and its entries stay; turned on again, the app reads the SMS that came meanwhile, as for a new sender *(my call)*.
Check: add a sample the rules can't read → the GitHub build fails and names the sample.

**R7 What an entry holds [M1].**

- Amount, and whether it's in or out.
- Type: payment, send money, cash out, cash in, received, bill pay, mobile recharge, card purchase, card bill payment, ATM withdrawal, add money or transfer.
- Who: a shop name or a number.
- Fee, and the balance after.
- Date and time.
- Account: bKash, Nagad, a bank, a card, etc.
- Transaction ID.
- The original SMS text.

**R8 What's ignored [M1].** OTPs, promos, failed transactions and balance-only notices create no entry. Reversals are to be confirmed from the samples. Ignored SMS go to an **Ignored** list in Settings, so a wrong ignore can be spotted.
Check: a bKash OTP creates no entry and appears under Ignored.

**R9 Unread SMS [M1].** An SMS from a known sender that mentions an amount but matches no rule goes to the **Unread SMS** list, with a count on the main screen. Only this month's are asked about, as with everything in Needs a look: older SMS quietly teach the app your salary, bills and shops, and what's unclear in an earlier month shows when you open that month in Entries *(owner, 26 Dec)*. From there you can turn it into an entry by hand or dismiss it.
Check: a bKash SMS with changed wording lands in Unread instead of disappearing.

**R10 Help add this SMS [M4].** From Unread, "Help add this" opens a ready-made GitHub issue in the browser. Phone numbers, account numbers and names are masked first, and you see the text before anything is sent. The app itself sends nothing; the browser opens the issue (Q1).
Check: the preview shows no digits from any phone or account number.

**R11 No duplicates [M1].** The same transaction is never logged twice. It's matched by transaction ID, or by sender, amount and time when there's no ID. Re-importing is always safe.
Check: run the first import twice → the number of entries stays the same.

**R12 Balances [M2].** Each account shows the latest balance from its SMS, with that SMS's date. Where later SMS give no balance, what they moved is counted in, and the account's page says so *(owner, 22 Dec: ONE Bank's app transfers say no balance)*.
Check: after a bKash payment SMS saying "Balance Tk 4,210.50", the bKash account shows Tk 4,210.50 and today's date.

**R59 Fake SMS warning [M1].** Money SMS are read only from the official sender names and short codes in the rule files. When an ordinary phone number sends a money-looking SMS ("You have received Tk 5,000…"), no entry is created, and a notification warns: "Careful: this looks like a fake bKash SMS. Real bKash SMS come from 'bKash', not a phone number."
Check: a "received Tk 5,000" SMS from 01800000000 → no entry, and the warning appears.

**R60 Balance check [M2].** When two SMS from the same account both show a balance, the change between them must equal the amount plus any fee. If it doesn't, the entry is flagged "Check this amount" and listed with the Unread SMS until it's confirmed or fixed.
Check: a bKash SMS whose amount was misread as Tk 50 instead of Tk 500 → flagged, because the balance moved by Tk 500.
Built as *(my calls, 22 Dec)*: what doesn't add up is shown as money that "left" or "came in with no SMS", because the usual cause is an SMS that never came. You add what it was, or leave it. Fixing a misread amount in one tap comes later.

## 2. Where did my money go

**R13 Categories [M1].** Starter set *(my call)*: Food, Groceries, Transport, Bills, Mobile recharge, Shopping, Health, Education, Family support, Fees, Other and Saved or invested (R68); and since 26 Dec *(owner)* Tea and snacks, Fuel and car, Rent, Home things, House help, Clothes, Personal care, Sports and gym, Gadgets, Subscriptions, Fun, Trips, Children, Gifts and Giving, and since 28 Dec *(owner)* Breakfast, Lunch and Dinner. Twelve of those are a closer look at an earlier one (tea and the three meals at Food, fuel at Transport, rent, help and subscriptions at Bills, and home things, clothes, care and gadgets at Shopping): while the plan has only the earlier one, they come out of its part, so nothing is kept twice. An update adds them without changing any entry, and skips one you had made by that name yourself. The picker shows your eight most used first, and all of them by group a tap away. Categories can be added and renamed. One you added can be deleted: it goes to Recently deleted (R66) and its entries move to Other until it's restored. One that came with the app can't be deleted, only turned off and on again *(owner decision, 22 Dec)*. Turned off, it can't be picked, a rule that uses it waits and the receiver's new entries arrive untagged; entries that have it keep it *(my call)*. Fees and Other stay on, because charges and a deleted category's entries go there by themselves *(my call)*.

**R14 Tag once [M1].** Tagging an entry's receiver creates a rule for that receiver. The rule covers all future entries, and the past ones too if you choose: the app asks "Also tag the N earlier ones?". *(Owner, 26 Dec: in "Tag your biggest", a tap opens the receiver's own page: all that went there this month and last, one category for them all, or one by one, and each entry a tap away. It's called **Who you paid the most**, and a single payment opens its own page. On To look at, SMS that don't say what they were for wait in one list, each a tap away.)*
Shops the app knows get their rule by themselves *(owner, 25 Dec)*: about 600 names by hand, Bangladesh first, and 8,500 worldwide. What you tagged never changes, and a rule you change or delete stays that way.
Check: tag Shwapno → Groceries once → the next Shwapno payment arrives as Groceries.

**R15 One-off change [M1].** A single entry can get a different category without changing the rule.

**R16 Names for numbers [M1].** A number can be given a name, such as "01711… → Ammu". The app doesn't read your contacts *(my call: this keeps the permission list short)*.

**R17 Fees [M1].** Fees, such as a cash-out charge or a transfer fee, count as spending under **Fees**, shown apart from the payment itself.

**R18 Main screen [M1, finished in M2].** The top half answers "will I make it to payday" (section 4). The bottom half answers "where did my money go":

- a cycle switcher
- Spent and Earned totals (R68)
- spending by category, as a chart
- the top 5 receivers
- the Family support line (R40)
- the entries list, newest first
- the Unread count, when it's above zero

*(Changed 24 Dec, user decision: Home was too busy, and the app should help, not blame.)* Home is now one figure with what that is a day and what today took under it, and a second line only when the month looks tight. What only you can answer (a late bill, a daily cost, a salary, money sent and not sorted, SMS to sort, a likely bill, the plan, tags) comes **one at a time** under "When you have a minute", with "N more" for the rest. Then three rows, **Can I afford it?**, **My money** and **Where it went**, and the 3 latest entries. The sums and the month's line are in "See how it's worked out", where each sum with entries behind it opens them; Spent, the chart and the top receivers are on Where it went's own page. **The wording** says what is and what may come, with the real amount and date, never what you did wrong: "Have you paid Internet?", "This month looks a bit tight". A tight month is amber, not red.

**R19 Category drill-down [M1].** Tapping a category shows its total, its receivers ranked by amount, and its entries. *(Changed 25 Dec, user decision: `went-note`.)* Where it went and a category's page have the note's green top with the month to switch, the sum, and how it differs from last month (R54). Where it went lists every category with a bar as long as its share of the biggest, in place of the donut, and under them what isn't counted as spent, each with its list. A category's page adds a bar for each day of the month, and who got the most is now there, as Where it was spent.

**R20 Entry detail [M1].** Shows every field from R7 plus the original SMS. From here you can change the category, mark the entry as a transfer or a loan, hide it, or share or download it (R49). An entry you added can also be deleted, into Recently deleted (R66). *(User decisions, 25 Dec: Share is at the top right, and the rest, with the original SMS, "Whose number is this?" and "Leave out of totals", is in the menu beside it. Leaving out offers Undo.)* The receipt is the same here, in Needs a look and when you send it: what happened, who with, the amount, the day and time, and the account. A fee, a split or a note adds a line; the balance is only in the SMS. An entry from an SMS has only Hide, never Delete, and the page says why: the record keeps matching the SMS, and a deleted SMS can't come back as a new entry when SMS are read again *(user decision, 21 Dec)*. Hidden entries drop out of the totals and can be shown again. *(User decisions, 21 Dec:)* Several entries can be hidden at once by holding rows to select them, then Hide; there is no swipe to hide, so nothing hides by accident while scrolling. Each cycle's Entries list ends with a quiet line, such as "2 hidden entries", that opens them; Filter › Hidden finds them too. A hidden entry's page has Show again.

*(Changed 25 Dec, user decision: `design/mockups/entry-note`.)* The page has the note's green top, with the torn receipt over it. Under the receipt are the category, Split (R73) and Note. Sent or received money that isn't sorted yet asks what it was, with four answers and the rest under More. Payments to the same place this month follow, then everything else, Hide or Delete too, is in the menu at the top right. *(Owner, 26 Dec: `entry-details-note`.)* Who it was for (yourself, or someone who pays you back), its event, the receipt's photo and the SMS are rows on the page, not in the menu. The SMS shows one line and opens with a tap. In Needs a look it's open from the start, with Note, Event and Photo under the question. An SMS from a hidden account shows nothing until you say who you are.

*(Changed 26 Dec, owner: `look-why-note`, `look-why-photo-note`, `look-got-note`, `note-photo-row`.)* What helps you is always in the same place, before you answer and after. The SMS is behind a button at the top, and opens over the receipt, so nothing under it moves. Note, Event and Photo are three cells at the foot of the page, as high empty as full. A tick and one line show what's in each, and the photo shows itself. The Undo bar stands over them and the arrows, so it never moves them. Money that came is asked about with **What is this money?**, money sent with **Why did you send this?**

**R73 Splitting a payment [M1].** *(User decision, 25 Dec: `entry-note`.)* You paid for others too: choose how many, evenly or with your own amounts, names optional. Only your share counts as spent, and each other share is a loan to that person (R37). The account's balance still falls by the whole payment. Hiding or deleting the payment takes its shares out as well, and a split can be changed or removed.
Check: Tk 420 split evenly with Rafi and Sadia → Tk 140 spent, and each owes Tk 140; remove the split → Tk 420 spent and nothing owed.

**R21 Search [M1].** Finds entries by receiver name, number, amount, note or event tag, across all cycles.

**R74 The Entries tab [M1].** *(User decision, 25 Dec: `design/mockups/entries-note`.)* The note's green top has the month to switch, what it spent and a bar for each day. All, Spent, Earned and Loans are one tap each, and the figure on top is then of that kind; Account and Category open the filter sheet. A row has its category's picture, the account and the amount. The calendar button shows the month as days, deeper the more a day took, with the tapped day's entries under it. Bars show only for Spent, so a hidden salary isn't told by one (R42). What needs a look is one line above the list, which opens a page that asks **one thing at a time**: an answer brings the next one, and the arrows or a swipe go back and on without answering *(user decision, 25 Dec)*. Each payment to a person that isn't sorted yet this month is asked about on its own.
Check: two unsorted payments → "1 / 2"; answer the first → the second, with Undo for the first; answer that → back on the list, with no line above it.

**R54 Compare with last cycle [M2].** Each category shows the change from the previous cycle in plain numbers: "Food Tk 6,200, Tk 900 more than last month". *(Built 25 Dec, `went-note`.)* While a month is open it stands beside the last one only up to the same day in ("Tk 66 less than by this day last month"), and a past month beside all of the one before. With nothing spent in that month there is nothing to compare, so nothing shows *(my call)*.
Check: Food Tk 5,300 last cycle and Tk 6,200 this one → "Tk 900 more than last month".

**R55 Event tags [M3].** Any entry can carry event tags, such as #EidShopping, #CoxsBazarTrip or #Wedding, across categories. Each tag shows its total, split by category, and its entries. *(Owner, 26 Dec: `entry-details-note`.)* The app calls it an event. An entry can be in more than one. A loan or your own transfer in it doesn't add to its total, and a hidden entry isn't in it. Deleting an event keeps its entries, and Undo brings it back. Search lists your events.
Check: tag a bus ticket, a hotel and meals #CoxsBazarTrip → the tag shows the total of all three.

**R57 Year view [M4; a first one built early in R72].** The whole year by month and by category, with each month's Spent, In and Family support, so seasonal spikes like Eid, Ramadan and weddings stand out.

## 3. Cash, own transfers and cards

**R22 Cash wallet [M1].** A bKash cash out or an ATM withdrawal moves money into a **Cash** wallet. It isn't spending yet. Cash spends you add by hand come out of that wallet, and whatever you haven't logged shows as **Cash, not itemised**. *(Owner, 26 Dec: it starts when you count your cash, or at the end of the SMS setup. Cash written before that is only spending. At the end of setup you can also say the cash you keep as savings; it has its own line on My money and isn't in what you can still spend.)*

**What you have now, typing it yourself [M1].** *(Owner, 26 Dec: `design/mockups/money-now-note`.)* Setup asks once, and may be skipped, for two amounts: what's there **to spend**, in hand, bank or bKash, which is the wallet, and what you **saved**, without a DPS or FDR, as those can't be taken out. My money shows both. A spend takes from the first; money you put in Saved goes from the first to the second, so the total stays, but not a DPS, an FDR or a deposit that's a bill, which leaves both. A buy bigger than this month still has, which your savings could pay in full, asks **Which money pays for it?** Paid from savings, it's spent, but in no plan and no pace. When your SMS are turned on later, what they say was spent on the days you typed yourself is hidden, so nothing counts twice, and both amounts end, as your accounts have that money.
Check: withdraw Tk 5,000 and log Tk 3,200 of cash spends → then count Tk 0 in the wallet → the cycle shows Tk 3,200 in their categories and Tk 1,800 as "Cash, not itemised" *(count step: owner decision, 21 Dec; 08 decision 3)*. Total spent is Tk 5,000, not Tk 8,200.
Three days after a withdrawal, with no count since and at least half of it still in the wallet, To look at asks once how much is still on you, for two weeks at most *(owner, 25 Dec)*. What went to the plan's parts, like family, is left out of that half.
**Cash for the plan's parts** *(owner, 25 Dec: `design/mockups/cash-out-note`)*. A withdrawal's page offers what the plan still keeps, such as "I gave Tk 10,000", in one tap with Undo; it never needs an answer. When a count finds cash missing, it asks how much of it went to those parts. Cash or a loan written after a count, when it's for such a part or more than the wallet has, asks if it was gone before the count; then it comes off what was missing. Bills are left out, as they're paid from their own page.
Check: Tk 10,000 of the plan is family's and Tk 10,000 is your own spending. Withdraw Tk 15,000, give family Tk 10,000 and spend Tk 3,000, write nothing, count Tk 2,000 → say family got Tk 10,000, then or later → your own spending left is Tk 7,000 and Spent Tk 13,000.

**R23 Manual entries [M1].** Add a cash spend or cash income. Fields: amount, category, an optional note, and the date (defaults to now). It takes three taps plus typing the amount. *(26 Dec: once saved, a bar says how much a day is left, with Undo. Cash that came in asks what it was: income, my salary, a loan paid back or someone else's money.)*
Check: a cash spend is saved from the main screen in under 10 seconds.

**R64 Daily costs [M2].** *(Added 21 Dec at the user's request; the choices marked "user" are theirs.)* A cash cost that repeats on chosen days of the week, such as office or university transport, Tk 150 on Sunday to Thursday, so it doesn't have to be typed each day. Cash only, because bKash and bank payments already arrive by SMS and would be counted twice *(my call)*.

- **Fields:** name, amount, category, the days of the week, and optional parts that add up to the amount, each with its own category *(owner, 26 Dec: `design/mockups/daily-parts-note`)*: rickshaw 40 + bus 70 + lunch 120. Each day makes one entry in the Cash wallet, or with parts one each, with the daily cost's name as its note. The question has a tick for each part, off already for one that an SMS of the day told: the same kind of category and within a quarter of its amount, or the exact amount when the payment has no category. Added by itself, such a part is left out. So is one you wrote down yourself that day: as much in the same kind of category, or by its name and within half *(owner, 26 Dec)*. One payment stands for one cost only.
- **Add by itself or Ask me each day,** picked by the person for each daily cost and changeable any time *(user)*. Added by itself, the day's entry appears in the evening, at 9 pm or the time you pick, one for all of them *(owner, 28 Dec)*, marked as a daily cost. Asked, a quiet notification says "Office transport today?" with Yes, Change and No. A tap or Change opens the day's questions, where each part can be left out, changed (Uber for the bus, Tk 60 for a Tk 50 meal) or added to, for that day only *(owner, 28 Dec)*; Home asks the same way; a day left unanswered waits on Home for a week, then isn't asked any more *(my call)*.
- **More than one a day** *(owner, 26 Dec: `next-all-note`)*: each has its own notification, and once one of a day asks, all of that day's do. A part marked **Sometimes** adds a button that leaves it out, such as "Without snacks". You can put your daily costs in your own order.
- **Changing a day:** any day's entry can take another amount (a CNG day) or be removed with Not today *(user)*; a removed day goes to Recently deleted with Undo, like any delete (R66) *(my call)*.
- **Government holidays** *(user decision, 21 Dec)*: Bangladesh's government holiday list comes inside the app, taken from the Cabinet Division's gazette (2027: 29 holidays, published 5 Nov 2026), and each app update brings the next year's. Nothing is fetched, so Q1 stands. The person unticks any holiday their office or university stays open on *(all ticked at first, except Chaitra Sankranti, which is for the three hill districts only: my call)*. Eid-ul-Fitr and Eid-ul-Azha depend on the moon and say "May move a day"; a moved day is fixed by hand.
- **Next year's list missing:** from 1 December, if the app has no list for the coming year, Plan › Daily says quietly "Holidays for 2028 come with an app update" (with the right year), and nothing else *(owner decision, 21 Dec)*.
- **Own days off:** the person adds days off as one date or a range, such as leave or a term break *(user)*.
- **Editing:** amount, parts, days, the way it's added and the days off can be changed later, and a daily cost can be stopped; entries already made stay *(user)*.
- **The payday answer** sets aside the daily costs for the days left before payday, like bills, and leaves them out of the spending pace (R29) *(user)*.

Check: Office transport, Tk 150, Sun to Thu, added by itself. On Sun 20 Dec with payday on Thu 24 Dec, four days are left (Sun to Wed), so Tk 600 is set aside until each day's entry is made. With the 2027 list ticked, nothing is added from Mon 8 to Thu 11 Mar (Eid-ul-Fitr; Fri 12 is off anyway).

**R53 Quick add [M2].** A button in the phone's swipe-down quick settings, plus an Add button on the widget, opens a small sheet over whatever is on screen: the amount, the three categories you use most, and More. It passes the app lock, because it can only add, never show: it says nothing of your money, not even that a spend is more than you have, as trying amounts would tell *(owner, 26 Dec)*. Undo stands for a moment after Save.
Check: from the home screen, a Tk 60 rickshaw fare is saved in two taps plus the amount.

**R24 Own transfers [M1].** You mark which accounts are yours. Money moving between them, such as a bank → bKash "Add Money" or bKash → bank, is a **Transfer** and is left out of Spent and In. A bank debit and an add-money of the same amount within 30 minutes *(my call)* are paired into one transfer. A card or bank debit that itself says Add Money, such as a purchase at "bKash AddMoney", is a transfer even when the wallet's own SMS never came, and it's the first to pair; a debit that has a category never pairs *(owner, 26 Dec)*. A transfer from one of your banks to another can take days: the same amount received within 3 days joins by itself when only one match is possible, and the app asks when more than one is, or when it was send money *(owner, 23 Dec)*. Any entry can be marked or unmarked as a transfer by hand, and one you unmark is never joined by itself again. Marking one joins the entry that fits and says which; when several do, or slightly less arrived than left, you pick, and what went missing on the way counts as a fee. After "my own account" for a number, the app asks once if it's always yours: then money to and from it is a transfer by itself, and still joins its other half; the entry's menu changes it *(user decision, 25 Dec)*. Home shows the month's own transfers under Spent and Came in *(owner, 23 Dec)*.
Check: a Tk 2,000 bank → bKash top-up shows once, as a transfer, and Spent doesn't change.

**R25 Credit cards [M1].** A card purchase is spending at the moment of the swipe. Paying the card bill later, from a bank or bKash, is a transfer, not spending. A debit card isn't one of these: its purchases come out of its bank's account. The balances say which account that is, and when they can't, the app asks once, with "It's a credit card" as an answer *(owner decision, 22 Dec)*.
Check: Tk 10,000 of card purchases plus a Tk 10,000 card bill payment → Spent is Tk 10,000.

## 4. Will I make it to payday

**R26 Payday from salary SMS [M2; finding and marking the salary built in M1].** The app looks for a bank credit that mentions "salary", or a similar amount arriving within 3 days of the same date for 2 months running *(my call)*. When it finds one, it asks once: "Is this your salary, paid around the 25th?" Payday and salary can also be set or changed by hand. If payday falls on a Friday or Saturday, the app does what your office did the last time that happened, as your salary SMS show (the Thursday before, or the Sunday after); with no such month yet, it expects the Sunday after. It can be changed by hand *(user decisions, 21 Dec)*. Any money that came in, cash too, can be marked **This is my salary** on its page, and later ones that look the same are marked by themselves *(owner, 23 Dec)*: into the same account from the same sender, 24 to 38 days on, within a fifth of the amount *(my call)*. With no salary SMS, when you write everything yourself, you can say your salary and its day in setup or on the month's page; until it's written as come, the month counts on it, less what already came *(owner, 26 Dec: `next-all-note`)*.
Check: two months of salary SMS around the 25th → the question appears, and Yes sets the cycle.

**R27 Irregular income [M2].** For anyone without a fixed salary: you set "next money expected on" (a date) and an optional amount. The payday answer counts down to that date instead.

**R28 Cycle [M1; no fixed day in M2].** Three ways to count a month, asked at setup and changeable in Settings › Your month *(owner decision, 23 Dec)*:

- **Your salary is for the next month** (the first choice): the 1st to the last day, and a salary counts as earned for the month it's for. From the 16th on that's the next month, and from the 1st to the 15th this one; it can be changed on the entry. Only a salary moves. In the list it stays on the day it came.
- **Payday to payday**: a month starts the day the salary comes and stays open until the next one (R50).
- **Plain calendar month**: a salary counts on the day it comes.

With no fixed day (R27), a cycle runs from one arrival of money to the next *(owner decision, 21 Dec)*. Changing the way also changes past months.
Check: a salary of Tk 45,000 on 25 Nov → December's Earned has it and November's doesn't; payday to payday, a month starts on 25 Nov.

**R29 What's left to spend [M2].** *(Changed by the owner, 23 Dec, from an answer that went by account balances: savings aren't money to spend.)* At the top of the main screen, for this month (R28):

- **Left to spend** = what you earned this month (R68) − what you plan to save − bills still due by the month's end − what you spent − money sent to people and not sorted (R67). Old balances and savings never count; they're under **My money** (R69).
- **Your own name for it** *(owner, 26 Dec)*: what you use yourself is called **My spending** (নিজের খরচ). A plan begun partway into a month has only its share for the days left, to about Tk 50, and its parts begin the next month. Payday to payday, those are the days left until the next payday.
- **Splitting what came in** *(owner, 25 Dec)*: savings, a part for family and for any category you add, and your own spending. A part is kept until it's used, so sending it changes nothing; more than planned comes out of your own spending. Savings is what the others leave, so every taka has a place, and more income is saved until you say otherwise *(my call)*. Bills come out of your own spending, or out of the part you say (R31).
- **Whether the money is there** *(owner, 25 Dec)*: the plan goes by your salary, never by old balances, which only guard it. When your accounts and cash together hold less than nine tenths of what the plan still counts on (what's left, bills due, daily costs and what the parts keep), Home says that not all of it is there, or that the salary isn't here yet, and opens My money. It says no sum, as that would tell the total (R69), and nothing while all money is hidden or an account's balance isn't known. Typing it all yourself, it goes by what you have to spend (R22).
- **Nothing counts twice by mistake** *(owner, 25 Dec)*: cash you wrote down and a payment an SMS told, of the same amount within a day, are asked about once in To look at. Marking a second salary within 10 days or for the same month, within a fifth of the first, asks first, and the app never marks such a one by itself *(the numbers are my calls)*.
- **An older plan** is one amount for every month: either how much to save, or how much to spend, bills included, with the rest saved. A limit above your salary gives your salary. **With no salary** in the month, here or expected, the limit stands whole: the first Tk 500 a student earns doesn't make it Tk 500 *(25 Dec)*.
- **Before the salary comes**, the last one is expected again and marked so, until it's 45 days old *(the age is my call)*.
- **A deposit** (DPS, FDR, savings) fills the amount to save and isn't taken off twice. Saving more than planned takes off what you saved.
- **Loans are no part of a month** *(owner, 25 Dec; before, lending took from it)*: money lent, borrowed, paid back or paid for someone else changes neither Earned, Spent nor what's left. What's owed stands under **My money** (R69).
- **Nothing is kept twice** *(owner, 25 Dec)*: a daily cost still to come is taken out of its category's part, and a deposit already made is taken off the deposits still due.
- **A smaller salary** than last month's is said once in To look at, which asks whether to change the plan. The plan never changes by itself *(owner, 25 Dec)*.
- **A day** = left to spend ÷ days left. **At your pace**: "about Tk X left at the end of the month, plus Tk Y to save", or "about Tk X over, from around the Nth". The pace is your average daily spending this month without bills, transfers, loans and family, and a day counts for at most three usual days, so one big buy isn't taken for a habit *(owner, 25 Dec; three is my call)*. While the month is under a week old, it's the last 30 days' *(my call)*.
- With nothing earned, a spending limit works on its own. With neither, Home shows what you spent.
- A bill of this month whose day has passed unpaid is still taken off, until it's paid or skipped *(my call)*. An older month's isn't: it was most likely paid and never marked, so only the Plan asks about it *(owner, 26 Dec)*. The Plan's list shows this month's late bill too, marked as not paid yet, so its sum and its list agree *(owner, 26 Dec)*. With two jobs, each salary is expected until its own comes; a second one from the same place only when it came twice running. Daily costs (R64) and savings goals (R36) come with their own steps.

Check: earned Tk 40,000, Tk 8,000 to save, Tk 10,000 of bills due, Tk 12,000 spent, 10 days left → "Tk 10,000 left, Tk 1,000 a day".

**R69 My money [M2].** *(Owner, 23 Dec.)* A page from Home, with no amount on the row that opens it: all your accounts and cash together, each with when its balance is from, in amber once that's over 7 days (R30), and who owes whom. What each month left is in your reports (R72) *(owner, 25 Dec)*. Under the total, about how long it lasts at what your last three full months took *(my call: the month your entries begin in is only a part of one, so it doesn't count)*. It's left out until there are two full months *(owner, 26 Dec)*. Cash worked out below nothing shows as Tk 0 and says to count it. That line hides with the total, as it would tell it.

**R30 Stale balances [M2].** A balance from an SMS more than 7 days old *(my call)*, or an account that never sent one, says so under My money.

**R50 Late salary [M2].** If payday passes and no salary SMS has arrived, the cycle stays open and the answer says "Salary not arrived yet", instead of starting a new cycle at zero. The new cycle starts when the salary SMS arrives, or when you start it by hand.
Check: payday is the 25th and no salary SMS has arrived by the 26th → the main screen says "Salary not arrived yet" and the old cycle continues.

**R51 Can I afford it? [M2].** Type a price and get one answer *(owner, 25 Dec: `design/mockups/afford-simple-note`)*: **yes** with what a day would still have, **yes, but tight** with when it would be easier, **the plan has room, but money is short now** when Home says it isn't all there (R29), or **not now** with the month it would be. Nothing is saved. The band shows what the price takes. With more than one way to pay, **Which money?** lists them, the best first, each with what it leaves: your own spending, this month's savings that no goal has, both together, or what you put by before, when the app knows it. One that can't pay stays, with what's missing. Paying from the month's savings opens the month's plan with that amount moved to your own spending, for this month only, and nothing changes until you keep it *(owner, 26 Dec: `design/mockups/afford-plan-note`)*. The month's savings aren't offered while the salary is hidden, unless opening the page asked for it: trying prices would tell it (R42) *(my call)*. When the month can't pay it but what you **saved** holds the whole price (R22), it says yes, from your savings, with what they'd be then; with balances hidden, without that figure. When they can't either, it says how much is still short *(owner, 26 Dec)*. When it isn't an easy yes, **When?** opens the one page under it: up to three ways to put by a month in equal shares, each with the month it gets you there and whether the plan's savings have room for it. **Make it a goal** opens the goal's own form (R36) with the price and the month filled in, for a name, another month, or what you have for it already, and then the month's plan with the goal in it; keeping that saves both *(owner, 26 Dec: `design/mockups/afford-goal-note`)*. The sum has a bar a month against the price. The first way is what the plan saves for no goal, up to three years of it, else what your last 3 full months left, marked as what you usually have left, and the others are sooner; with neither, it's half a year, 9 months and 3. The page says under the question where the first amount comes from: what your plan has free to save, or what you usually have left, or that the ways are only examples, and over how many months the price is shared. You can type **your own amount** a month too, and it says when that gets you there. An amount past what the plan saves is only marked as more than it; where it comes from is yours to say on the month's plan *(owner, 26 Dec)*. None takes more than all you have a month, and when that leaves none it says not even in 3 years. A share begins this month when it can still pay one and more than a week is left, else next month. The sum folds out on a tap. What you have for it already is typed by you on the goal's form, never read from your balances, as those stay on My money (R65).
Check: same numbers as R29, test Tk 3,000 → "You'd run short by about Tk 1,500".

## 5. Bills and subscriptions [M2]

**R31 Add a bill.** Fields: name, amount (fixed, or "about" for ones that vary, like electricity), due day, repeat (monthly, every N months or yearly), the account it's paid from (optional), and a reminder N days before (default 2). With a split plan, also **which part of the plan** pays it, or your own spending, so its money isn't kept twice *(owner, 25 Dec)*. Until you say, that's the part its last payment went to, or the one with its name; when neither is known, To look at asks. A payment counts in its bill's part, whatever its category. *(Built 23 Dec without the account, which nothing uses yet, and the reminder, which comes next: my calls.)*

**R32 Spot repeating payments.** When the same receiver is paid in 2 cycles running *(my call)*, the app suggests: "Looks like a monthly bill: Link3, Tk 1,050. Add it as a bill?" Paid once each month, about the same amount (a bill payment may change more); a shop you go to more often, or a recharge, isn't suggested *(my call)*.

**R33 Marked paid by SMS.** A payment to the bill's receiver near the due date, with an amount within 20% *(my call)*, marks the bill as paid. For a bill whose amount changes each time, any amount does *(my call)*. Bills can also be marked paid by hand: by a payment the app has, with cash, which it then adds, or another way *(my call)*. When its SMS comes after you said cash, the app asks if they're the same *(owner, 26 Dec)*.
Check: a DESCO bill-pay SMS through bKash marks the DESCO bill paid.

**R34 Due and overdue.** A reminder arrives N days before the due date, about 9 am. *(Built as 2 days for every bill, my call; since 25 Dec each bill has a switch to turn its reminder off.)* Overdue bills show on the main screen until they're paid or skipped.

**R52 Installments and DPS.** A bill can have an end: a number of payments, such as a phone EMI or a loan installment, or a monthly DPS deposit until a date. It shows progress ("Phone EMI, 7 of 12 paid") and stops by itself after the last payment. The payday answer counts the ones due before payday. *(Built as one form for all: a bill that "Ends after some payments", so a DPS gives its number of payments, not its last date: my call.)*
Check: an EMI of 12 payments with 7 paid → "7 of 12 paid"; after payment 12 it disappears from upcoming bills.

## 6. Budgets and savings goals [M4]

**R35 Limits.** The most for a category in a month, shown on the Plan and on the category's page as a bar with what's left. What's a closer look at it counts too, so tea is in Food. A notice comes at 80% and one more at 100%, each once a month, and names the category but no amount *(my call)*. A limit only watches: it never changes the plan or what's left of it, and what your savings paid isn't in it. *(Owner, 26 Dec.)*
Check: Food budget Tk 6,000, spend Tk 4,800 → the 80% notification arrives.

**R36 Savings goals.** What it's for, how much it takes and the month you need it by. The app says how much to keep a month to get there, or you say how much, and the app says the month; picking a month goes back to equal shares *(owner, 26 Dec)*. A goal only marks a part of what you've put by, so no taka counts twice: you put money in from your free savings or take it out by hand, and when you write a saving the app asks which goal it's for. *(Owner, 26 Dec.)* A goal with nothing kept this month says so, with **Change** to keep less a month from now on *(owner, 26 Dec: `next-all-note`)*. 
A goal begins this month, the next one, or has already begun: then you say only how much there is, and whether this month's is in it. On the month's plan each goal is a part of the savings, with a tick for this month and an amount of its own that you can change for one month. Once a month, when a salary of it is in or from the first day (a second job isn't waited for, nor any salary in the last 3 days), one card asks which goals you kept for: kept, another amount, not this month, or decide later, which is asked again in the last 3 days. The app never marks it kept by itself. A month left out makes the others dearer, and the goal's page offers that sum or a later month. What a goal holds isn't offered by "Can I afford it?", and **I bought it** writes the price as paid by your savings and ends the goal. *(Owner, 26 Dec; design/mockups/goal-plan-note.)*
Check: Tk 1,56,000 by December 2027, made in December 2026 → Tk 12,000 a month from this month, Tk 13,000 from January.

## 7. People: lending, borrowing and family [M3]

**R37 Lend and borrow.** Record money given to or taken from a person, with amount, date and an optional due date. A send-money or received SMS can be marked as a loan or a repayment. Partial repayments are allowed. Each person shows a running balance ("Rafi owes you Tk 2,000"). *(Owner, 25 Dec, design/mockups/loan-note:)* the name is optional; one tap settles a loan, and a second puts the money in Cash; a part payback asks only the amount, and where the money is now: in hand, already spent, or in a bank or wallet. For the last one you pick which payment it was, from those of the last 60 days or since the loan, and it joins the loan instead of being written twice *(design/mockups/person-note)*. **Date** shows only one day's payments, however old, from a calendar with a dot on each day that has one; a day without any offers the nearest that do *(owner, 26 Dec: `date-pick-note`)*; and money that came back for a loan you never wrote down is still **They paid me back**, not income. When you lent more than once, a payback can say which money it's for, or none of them; not said, it goes to the oldest first *(owner, 26 Dec: `next-all-note`)*.

**R38 Loans aren't spending.** Loans and repayments are left out of Spent and In. A payment you made for someone else is one too: its page has the switch **For someone else**, which asks who *(owner, 25 Dec)*. It's the whole payment or none of it *(my call)*. The payday answer subtracts what you must repay before payday.
Check: send Tk 2,000 to a friend and mark it as a loan → Spent doesn't change; the friend shows "owes you Tk 2,000".

**R67 Money to and from people waits [M1].** *(Owner, 23 Dec.)* No SMS says why money went to a person or came in, so it's in neither Spent nor Earned until you say. Home shows both sums on their own lines. An entry's page asks once: spending, family, saved or invested, a loan, a loan paid back or your own account; and for money that came in, "I earned it", your salary, a loan paid back, an investment return, a loan, your own account or something else. Spending, family, saved and earned are remembered for that sender or receiver; a loan is asked about each time, and so is the next money while something is owed.
Check: Tk 10,000 sent to Rafi as a loan, then Tk 9,000 back → "Rafi owes you Tk 1,000", and Spent and In don't change.

**R68 Earned is what you earned [M1].** *(Owner, 23 Dec.)* Earned is your salary and the money you said you earned, such as teaching or freelance work. Everything else that comes in waits as **Other money in**, past months too, until you say what it was. A **refund** asks what it was for and comes off that category's spending in the month it arrives *(owner, 25 Dec)*. Money from home and gifts are income too *(25 Dec)*. **An investment return** *(owner, 27 Dec; it was "Something else" before)* asks how much of it is profit: all, none, or an amount you type. The profit is earned. The rest was yours before, so it isn't: Where it went shows it as **Back from investment**, and Saved or invested stays as it was. It's asked about each time, as the same sender can send profit once and your own money the next. The app keeps no track of investments. A credit with no sender's name can't be remembered, so it's asked about each time. Money you put into savings, a DPS, an FDR or an investment is **Saved or invested**: a line of its own, out of Spent, remembered for that receiver. It's a category that came with the app, so any entry can have it *(my call)*. Cash you add as "Got" counts as earned *(my call)*, unless it's someone paying you back: whoever owes you is offered first, with **Paying you back** on.
Check: a salary of Tk 15,000 and Tk 50,000 of unexplained money → Earned Tk 15,000, Other money in Tk 50,000; Tk 3,000 to a DPS → Saved or invested Tk 3,000, and Spent doesn't change; Tk 60,000 back with Tk 10,000 of profit → Earned goes up Tk 10,000, and Back from investment says Tk 50,000.

**R39 Loan reminders.** A notification arrives on the due date, for money you owe and for money owed to you.

**R40 Family support.** People can be marked as family. Money sent to them shows on its own **Family support** line, apart from your own spending, and still counts in total money out. A regular monthly amount can be set up as a bill, so the payday answer counts it.
Check: Tk 5,000 sent to a family member → the Family support line shows Tk 5,000; Spent includes it, with that part labelled.

## 8. Notes, photos and privacy

**R41 Notes and receipt photos [M3].** Any entry can have a note, and a photo taken with the camera or picked from the gallery through Android's own picker, so the app needs no camera permission. Photos are stored inside the app, and backups can include them if you choose. *(Owner, 26 Dec: it stays optional, at the foot of the entry's page, one photo an entry. The app keeps a small copy, without where or when it was taken.)*

**R42 Hide salary [M3, built early in M1: owner, 23 Dec].** *(Changed on 20 Dec from "Hide amounts", which hid every amount.)* A switch in Settings, off at first, and offered once as a tick on the Salary step of setup. When it's on, the salary and every total it's part of show as dots, and so does any money that came until you say what it is, as it could be a salary the app didn't recognise *(user decision, 25 Dec)*: salary entries, "Earned" totals and the year's total in, and charts leave out their came-in bars. Spending, balances and safe to spend stay visible (balances have their own switch, R65). Tap a hidden figure, or the chart, to see it for 5 seconds, like bKash's Tap for Balance *(user decision, 21 Dec; it was press and hold)*. *(Changed 26 Dec, owner: it asked far too often.)* Opening the app with its PIN is enough for the tap, for turning the switch off, a salary's entry, Plan my month and Can I afford it? (R43). When the salary could be worked out from what's left to spend, Home shows what you spent in its place, and the 9 am notice names no amount; a spending limit below what you earn keeps what's left in view, counted from the limit. Home leaves out a hidden salary's rows instead of showing dots, Your month leaves out Your salaries *(owner, 27 Dec)*, and its question asks for a spending limit, not savings. The salary-arrived notification leaves out the amount. Without a fixed salary (R27), irregular income hides the same way: the expected amount, the money you confirm as arrived, and every total it's part of; the switch and the tick then say "Hide income" *(my call on the wording)*. Plan my month hides the salary too, and what's left of it; its eye shows them after the PIN or fingerprint *(owner, 26 Dec: `next-all-note`)*. **Nothing else may tell it** *(owner, 26 Dec)*: a search by amount doesn't find it, a question about money that came shows dots, and a plan that starts from it or Can I afford it? asks for the finger or PIN each time.
Check: Hide salary on → the DBBL salary entry shows Tk ••••, the year's total in shows dots, Came in and spent has no came-in bars, a tap on the chart shows them for 5 seconds, and Shwapno's Tk 640 still shows.

**R65 Hide balances [M3, built early in M1 with R42].** *(Added 21 Dec, user decisions.)* A second switch in Settings, next to Hide salary. On at first *(owner, 25 Dec; it was off)*, for whoever sets the app up from then on; whoever already used the app keeps what they had. When it's on, every balance shows as dots: Money now, each account's balance, the Cash wallet, an entry's "balance after", and the balance inside an SMS's text ("Balance Tk ••••"). Spending, safe to spend and the payday answer stay visible. Tap a hidden figure to see it for 5 seconds, as with Hide salary. *(My calls, 23 Dec: one tap shows that figure only, not every hidden one; "Came in" hides whether or not a salary is in it; a salary's own amount is hidden inside its SMS too; a form you open to change an entry shows its amount.)* *(Changed 24 Dec, user decision:)* it reads **Hide total and balances**, an eye beside the total on My money is the same switch, and turning Hide salary on in Settings suggests this one too, since balances around payday tell the salary. The accounts go too: My money and Settings › Accounts show one row, **All accounts**, with no bank, number or amount, and My money leaves out what each month left. A tap shows them until you leave the page (R43 says when it asks), but not My money's total, which stays dots until you tap it or the eye *(owner, 27 Dec)*. Hiding anything with no PIN set offers to set one. With no PIN, My money and Settings › Accounts start hidden, and showing hidden money first warns that anyone holding the phone can see it: **Set a PIN**, or **Show anyway**. Show anyway is remembered for the whole app until a PIN is set or removed *(user decision, 25 Dec; it warned each time)*: hidden money stays dots, and a tap shows it at once. On My money one tap shows what every month left.

**Show, Dots or Hide** *(owner, 27 Dec: "hide means hide")*. Salary (R42) and Total and balances (R65) each have the three in Lock and hiding. Dots is all of the above. **Hide** leaves nothing, no dots and no tap, until you choose Show or Dots there again, behind the PIN:
- **Salary:** its entry stays in the list, with no amount. Totals it's part of go, and so do the reports, as every one of them is about what you earned.
- **Total and balances:** My money has no total, places or eye, and an SMS loses its balance and nothing else. Settings › Accounts lists none of them. Neither page says that something is hidden.
- A hidden account (R75) loses its balance the same way, and there's no dots choice.
- What would open with a hidden amount says where to go. A question that needs it says "some money".
- All money at once (R70) is only dots, and only by Home's eye: a second switch for it here made these two look broken *(owner, 27 Dec)*.

**R71 What Home shows [M1].** *(Changed 25 Dec, user decision: the banknote look, `home-note-colours`, in six colours to choose from. Each has a second colour of its own that suits it; the amber of a warning stays the same in all. Home has the one big figure: Entries, Plan and People have a small one and a lower top, `colours-tops-note`.)* A flat green top with fine wave lines, like a note's. With a plan its figure is **Left to spend**, with how much that is a day beside it, and a woven band for how much is gone, with a mark for today. Without a plan, or when it would tell a hidden salary, the figure is **Spent so far**. Under it are two buttons, Can I afford it? and My money. Then **Where it went**, one bar with the three biggest, each a tap from its own page, and the 3 latest entries. **+ Add** floats at the bottom right. What waits for you is a dot on its tab, never a card on Home. The pattern is our own, never copied from a real note. **Colour**, under Theme in Settings, changes the whole app: green like the Tk 500 note (the one it starts with), blue, purple, pink, brown or black, each in light and dark. Your total is never on Home, not even as dots or a choice: it's only on My money. Without a plan there's no "you may go over" notice *(my call)*.
Check: Tk 45,000 comes in, Tk 25,000 to save, Tk 10,000 for family, Tk 3,600 spent → "My spending left Tk 6,400", the same before and after the family's money is sent.

**R70 Hide all money [M1].** *(Added 24 Dec, user decision.)* An eye button on Home, beside the gear. A tap turns every amount to dots on every page, in SMS text and in the app's notices (a fake-SMS warning still quotes its SMS); it stays so until you tap the eye again, which asks for the PIN or fingerprint when the lock is on, unless you opened the app since (R43). A tap on one figure shows it for 5 seconds, as with the others *(owner, 27 Dec; there was no tap)*. What you type always shows, and a form that opens with an amount asks as the eye does. Percentages, counts and charts stay.

**R75 Hide an account [M1].** *(Owner, 25 Dec: `design/mockups/settings-light-note`.)* Any bank or wallet, one or several, but not Cash. A list with all of them in Lock and hiding, and nowhere else *(owner, 27 Dec; the account's page had a switch too)*.
- **What others see:** On My money nothing: it isn't listed, and the total adds up only the accounts you see there *(owner, 25 Dec)*. Accounts and banks doesn't list it or say one is hidden, even while they show *(owner, 27 Dec)*. Only what it holds is hidden *(owner, 27 Dec; its name, its amounts and its SMS were too)*: its entries show like any other, with the bank's name and the amount, and its SMS without the balance.
- **It still counts** in what you spent, your plan and your reports.
- **To see it:** a tap on Hide accounts in Lock and hiding, and nowhere else, then the app's PIN or fingerprint *(owner, 27 Dec; a tap on an entry's dots did it too)*. Its SMS take no tap for the balance. With no app PIN, the phone's own fingerprint, PIN or pattern; a phone with no lock warns first (R65). All of them show then, until you close Hide accounts or leave the app.
- A restore keeps hidden what's hidden on this phone.
Check: eye on → Home, Entries, an entry with its SMS, Plan, People, My money and Settings show no amount; add cash → the amount you type shows; eye again → the PIN, then every amount is back.

**R76 Choose the app's icon [M1].** *(Owner, 25 Dec: `design/mockups/icon-colours-note`.)* Eight colours in Colour and theme: the app's six, white and gold. Green at first. It doesn't follow the app's colour, and isn't in a backup: the phone itself remembers it. It asks first, because Android closes the app when its icon changes. A sent receipt has the icon in a white circle, in the app's colour.

**R77 Someone else's money [M1].** *(Owner, 26 Dec: `design/mockups/others-money-note`.)* Someone gives you money to send on. It was never yours, so it's neither earned nor spent, and only its fee is your spending.
- Money that came → **Not my money** → whose it is, which can stay empty. When you send some, the first answer is **From Rafi's money**, with what's left of it.
- **You sent less:** the rest is still theirs. Their page has **I gave it back**, and **It's mine now**, which counts it as earned.
- **You sent more:** they owe you the rest. Their page has **I got it back**, and **My spending**, which asks for a category.
- My money's total has it, as it's in your accounts, and says how much is theirs. "About 2 months at what you spend" and "Can I buy it?" leave it out. The second says so when money is short, but never by how much, as that would tell the total.

**R78 Learning the app [M1].** *(Owner, 26 Dec: `design/mockups/tutorial-home-note` and `tutorial-how-note`.)* Two things, both short, with words that are the app's own.
- **The first Home, once:** after Android's box about notifications, light falls on four real things, one after the other: what's left to spend, Can I afford it?, Add, and the dot on Entries. Skip, Back or the last button ends it for good. Closed halfway, it starts again next time. Whoever used the app before it came isn't shown it. One that's off the page, as with very large letters, is left out.
- **Settings › How do I...?** has eight jobs, each in 3 steps with a small moving screen, and **Try it yourself**, which opens the real page. Tapping a step stops the moving. Two jobs are about payments the app read, so whoever types everything themselves doesn't see them. Its last row shows the Home tour again.

**R72 Your reports, only for you [M2].** *(Owner, 25 Dec: `design/mockups/reports-note`.)* Every report in one place: what each month left (earned less spent and sent, with savings inside it), how this month would end at your pace, each past month, and the year by month and by category.
- **The estimate** starts from what you earned, takes off what's gone, what the plan's parts still keep, the bills and daily costs still due, and your pace for the days left. Under it: if you spend no more, and if you use all your your own spending. With only a limit known, it says what you'd spend.
- **A past month** *(owner, 25 Dec: `design/mockups/report-better-note`)* shows, from the top: what you kept, beside the month before; all that came in as one bar, each share beside its plan; up to 3 things that stood out; what each day took; your own spending by category; what's easy to miss (cash a count found missing, charges); and where you paid most more than once. A part with nothing to say isn't shown. A month's plan is kept from now on; before the first one kept, a month stands beside the plan you have now, and says so. The month your entries begin in isn't compared with, unless they begin in its first 3 days. A weekday is only named when it took at least double what another day does and no one buy made it so *(my call)*.
- **The next month:** the report of the month that just ended asks whether to keep the plan or change it: what you usually spend (up to 3 full months, to the nearest Tk 500), the plan you have, or your own. Each says what you'd keep and what that is a day.
- **On Home, once:** in the next month's first week a sheet says the month is over, with no amount, and opens its report behind the PIN. Later, or seeing the report, ends it. It doesn't come when the notice is off or the reports are out of sight.
- **Private:** a row with a lock at the end of My money, never on Home. It asks for the PIN or fingerprint once inside the open app, and again after the app locks *(owner, 26 Dec; it asked each time)*. Inside, nothing is dots. A switch turns the asking off, but it still asks while anything is hidden (R42, R65, R70) *(my call)*. With no PIN, the warning of R65 comes first.
- **Out of sight:** a switch takes the row away. Then holding the small print on Home opens them, behind the PIN. That's hard to find or remember, so it's off at first, can be tried where it's switched on, and Settings › Reports always opens them.
- **The notice** when a month's report is ready comes at 9 am in the next month's first week, once, with no amount, and never while the reports are out of sight.

**R43 App lock [M1].** A PIN, with fingerprint as an option. The app locks after 5 minutes away *(my call, 26 Dec; it was 1 minute. Adjustable, down to "Right away": owner, 25 Dec)*, and its content is hidden in the recent-apps screen. On Android 13 and newer that leaves screenshots working; on Android 12 and older the only way also blocks screenshots of the app, and the app uses it *(user decision, 21 Dec)*. Share and Download still make pictures and PDFs. There's no server, so the app can't send you a new PIN. *(Added 24 Dec, user decisions:)* each new PIN comes with a recovery code, shown once with a Copy button and kept only as a hash, which lets you choose a new PIN; without it or a fingerprint you'd clear the app's data and restore a backup. *(Changed 26 Dec, owner: a PIN for every little thing is no way to use an app.)* Once you've opened the app, a tap shows what's hidden with no second PIN, as bKash does. Hiding with an eye, or "Hide again", ends that: you may be handing the phone over, so the next tap asks. Your reports and the accounts you hide ask once more, and that holds until the app locks. Only the Lock page, a new backup password and turning SMS on ask every time. The PIN pad's digits stand in a new random order each time it opens and after a wrong PIN, so nobody can learn the PIN from where your finger goes *(owner, 26 Dec)*.

## 9. Widget and notifications

**R44 Widget [M2].** What Home says, in two sizes *(owner, 26 Dec)*: what you can still spend, what that is a day, the days left, and the band of how much is used, on a note as Home's top; under it, a strip of paper that opens quick add (R53) *(redrawn 26 Dec: the owner found the first one bad on a real phone)*. It turns amber when the month looks short. With no plan it shows what you spent this month and today. It never shows the total or your salary; with your salary hidden, a figure that would give it away becomes what you spent, and with all money hidden there are only dots, with no band and no amber. It takes the app's colour, theme and language. It opens the app when tapped, and updates on each new entry and at midnight.

**R45 Payment notification [M3].** After each captured payment, a notification shows the amount and receiver, with buttons for the 3 most likely categories. Tapping one tags the entry without opening the app.
Check: pay a new shop → tap "Food" in the notification → the entry is tagged Food.

**R46 Other notifications [M2–M4].** Bill due, budget at 80% or 100%, loan due, and "This month looks a bit tight" at 9 am, once a month, when your pace says so *(my call)*. Each type has its own off switch: Settings › Notifications opens Android's page for the app, which has one for each *(my call, 23 Dec: no second set in the app)*. *(Owner, 26 Dec: also an evening reminder at 9 pm on a day with nothing written. It's on from the start when you write everything yourself, and off when SMS are read.)*

**R58 Weekly spending [M4].** Each week, Friday to Thursday, has a page in Reports beside the months: its total, its 7 days, its categories, each beside the week before. Every Friday at 9 am a notice says it's ready, without any amount. It's on from the start, and Settings turns it off. The page shows spending only, so Hide salary doesn't change it, and it asks for the PIN when the other reports do. *(Owner, 26 Dec.)*

## 10. Language

**R47 Bangla and English [M1].** The whole app in both languages, including dates and numbers. It follows the phone's language, with a switch in Settings. In Bangla, numbers use Bangla digits *(my call)*. Amounts use ৳ and Bangladeshi grouping, as in 1,00,000 *(my call)*.
Check: switch to Bangla → no English text is left on any screen.

## 11. Your data

**R48 Backup and restore [M2].** One file holds everything (entries, tags, rules, names, people, bills, goals and settings), with photos if you choose. You save it anywhere through Android's file picker, and it restores after a reinstall or on a new phone.
Check: back up, uninstall, reinstall, restore → every cycle shows the same totals.

**R56 Backup password [M2].** The first backup asks whether you want a password *(owner, 26 Dec: it's your choice; until then every file had one)*. With one, the file can't be read or restored without it. Like the PIN, a forgotten password can't be recovered, and the backup screen says so. Without one, whoever gets the file can see everything in it, and the app says that before you choose. You can set, change or drop it at any time; older files keep the password they were made with. The file opens only in Taka Kothay; to read your data on a computer, use the Excel file (R49).
Check: open the backup file in a text editor → no amounts, names or SMS text are readable.

**R61 Backup reminder [M2].** If there has been no backup, manual or automatic, for 30 days, a monthly reminder: "Back up now? Last backup: 2 months ago." Settings always shows the date of the last backup.

**R62 Automatic backup [M2].** Two parts, both set up once in Settings; Home offers it after first setup (A1):

1. **Phone folder:** once a day, a backup, locked if you set a password (R56), is saved to a folder on the phone (`Documents/Taka Kothay` by default *(my call)*, where it survives uninstalling the app). The last 7 are kept. Photos are included only if chosen.
2. **Google account copy:** asked once, with the backup: "Also keep a copy in your Google account?" If Yes, Android's own backup carries the latest file, locked if you set a password (R56); without one, only Android's lock from the phone's screen lock is on it *(owner, 26 Dec)*. It goes (without photos, to stay under Android's 25 MB limit) to the person's Google Drive, about once a day over Wi-Fi. It's used only on phones that encrypt backups with the screen lock. When Taka Kothay is installed on a new phone with the same Google account, the copy comes back and asks for the backup password, if it has one. It can be switched off at any time in Settings.

Check: turn on both, uninstall, reinstall on the same Google account → the app offers to restore, and after the password every cycle shows the same totals.

**R49 Export [M4].** Two kinds, both through Android's share/save sheet, so the file can be saved to Downloads or sent: your records as an Excel file (below), or *(user decision, 21 Dec)* a PDF cycle report for one payday-to-payday cycle or a date range, readable and printable like a bank statement: the totals, spending by category, bills, loans and family support, then every entry. Hidden figures print as dots, as chosen in the step before sharing (below).

- **Excel** *(owner, 31 Dec; it was a CSV file)*: an `.xlsx` file for a spreadsheet, or to give to an AI of your choice to look into. It stands beside the Taka Kothay file on the backup page (R48), and says that only that one can be restored.
  - **Which days:** one month, the dates you pick, or everything.
  - **Sheets:** Read me, entries, months, categories, loans, bills and accounts. *Read me* says what each column means, how the money is counted (a transfer between your own accounts isn't spending), and has a few questions ready to give to an AI, in the app's language.
  - **What's left out at first:** SMS text, phone numbers, account numbers and transaction IDs, each with its own switch. Hidden salary, balances and accounts stay out too, by the step before sharing (below).
  - It has no password, as an AI couldn't read it then, and the page says so before saving. You choose where it goes: the phone, or a folder in your own Drive.
  - Later the web app offers the same file (13).

- **One entry** *(user decision, 25 Dec: `design/mockups/receipt-share-note`, A)* **[built in M1]**: **Share** on an entry's page, or in Needs a look, opens its receipt with the transaction ID, on the colour you chose and with the app's name small under it, 1600 pixels wide from every phone. It goes as a picture (picked) or a one-page PDF: **Send** opens Android's share sheet, **Save** keeps it in Pictures or Downloads. The phone number is under the name. The original SMS and the photo you took are each added only when you switch them on *(owner, 26 Dec: `next-all-note`)*; the SMS is on a paper of its own with the balance as dots. The balance is never sent, and amounts you hide go as dots, so the step below isn't needed.
- **A bill's payment history** *(user decision, 21 Dec)*: a bill's page has **Share or print**: every payment of that bill over a period you pick (this year is picked), as a PDF, for a landlord, the office or tax.
- **Share and Download** *(user decision, 21 Dec)*: a bill's page carries both as icons at the top right. Share hands the copy to Android's share sheet (WhatsApp, Messenger, print); Download saves the PDF or picture to the phone's Downloads, and a bar offers Open. Entries' top bar has a Download icon that exports the cycle on screen (PDF report or Excel) with that cycle picked; Settings › Export stays for other dates.
- **Before sharing** *(user decision, 21 Dec)*: one short step chooses what the copy hides: **Hide salary**, **Hide balances** (as dots inside the SMS text too, R65) and, for a report, **Leave out entries** you pick. The switches start as the app's own settings; the choice applies to that copy only. A bill's payment history skips this step, because it holds no salary or balance.
- An entry's receipt carries no line about not being official *(user decision, 25 Dec)*. The PDF cycle report and a bill's payment history say they were made from your SMS and entries *(my call)*.

**R66 Recently deleted [M1].** *(Added 21 Dec, user decision: nothing deleted is gone at once, and it can be recovered for 60 days.)* Whatever is deleted goes to **Recently deleted** in Settings and is removed for good after 60 days. Until then it's out of every total and list, as if deleted, and shows the days it has left. **Restore** puts it back as it was, totals and the Cash wallet included; **Delete now** removes it for good after a question. Deleting shows "Moved to Recently deleted" with **Undo**.

- What goes there: entries you added (SMS entries are only hidden, R20), categories and receiver rules *(my call: everything that can be deleted, in one place)*. A restored category takes back the entries that moved to Other *(my call)*.

Check: delete the Tk 60 rickshaw entry on Sun 20 Dec. The Cash wallet goes back up by Tk 60, and Recently deleted shows it with 60 days left. Restored on Sun 3 Jan, it's back in the 25 Nov–23 Dec cycle and the wallet is Tk 60 lower again; left alone, it's removed for good on Thu 18 Feb 2027. This is with no cash count since the rickshaw. After a count the wallet stays what you counted, and that count's Cash, not itemised takes the Tk 60 and gives it back (R22) *(my call, M1.11)*.

## 11b. Currencies

**R63 Currencies [M3; every amount stores its currency from M1].** *(Added 20 Dec, owner decision.)* A default currency, chosen in Settings, starts as taka (৳). Totals, the payday answer, budgets and the widget all show the default currency.
- Until rates come *(M3)*, spending in another currency isn't in Spent. Where it went lists it by itself, in its own currency, and its page says so *(25 Dec)*. To look at asks once how many taka it took, and then it counts like any other; its page still says what was really paid *(owner, 26 Dec)*.
- Spending can be in another currency. The amount field has a currency picker, recent ones first. An SMS in another currency (a card used abroad or online) is read in that currency.
- The app converts to the default currency at the day's rate, fetched online (rates are the one thing Q1 allows online), and shows both amounts: the converted one as the main figure, and what was actually paid, with the rate, under it. Example: a TV for USD 500 shows "৳61,200", then "Paid USD 500 at ৳122.40".
- The rate is kept with the entry, so the entry and past totals don't move when rates change later. The rate can be edited on the entry *(my call)*.
- When a bank SMS states the taka it actually charged, that amount is used, because it's what was really paid, fees included *(my call)*.
- With no connection, the last rate fetched is used and its date is shown, or a rate can be typed *(my call)*.
- Changing the default currency later converts everything once, at that day's rate between the old and the new currency *(my call)*.
Check: USD 500 at ৳122.40 is saved as ৳61,200 of this cycle's spending and shows "Paid USD 500 at ৳122.40"; with the phone offline, it still saves, using the last rate and showing its date.

## 12. Quality

**Q1 Privacy.** *(Changed 20 and 25 Dec, owner decisions: the app may go online for exchange rates and to look for updates, nothing else.)* No account, no analytics, no ads, no crash reports sent anywhere. The app goes online for two things: fetching exchange rates (R63), only once another currency is in use, and asking GitHub for the newest version, at most once a day by itself, with a switch to turn it off *(on Your privacy, beside when the app goes online; owner, 26 Dec)*. It never downloads or installs an update: that's the person's browser. The requests carry nothing about the person or their money. It asks for SMS and notification permissions, plus internet for those two. The only data that ever leaves the phone is the backup copy in the person's own Google account, and only if they said yes to it (R62). Android locks it with the phone's screen lock, and a backup password adds their own (R56).
Check: a build test fails if any code other than the rates module opens a network connection, and the rates request holds no data from the phone.

**Q2 Offline.** Everything works with no network. Another currency then uses the last rate fetched, or a typed one (R63).

**Q3 Fast.**
Check:

- The app opens in under 1 second on the OnePlus 9RT, and under 2 seconds on a low-end phone (2–3 GB RAM).
- Switching cycles takes under 100 ms with 2 years of data.
- The APK is under 10 MB.

**Q4 Battery.** Nothing stays running. The app only wakes for an incoming SMS, a reminder, the 9 pm daily-cost entry or question (R64), or one job a day around midnight, which updates the widget, runs a catch-up and makes the automatic backup.
Check: under 1% battery a day in Android's battery screen over a normal week.

**Q5 Nothing lost silently.** Every SMS from a known sender ends up as an entry, in Unread or in Ignored.

**Q6 Updates keep data.** Every build uses the same signing key, and database changes never wipe data.

**Q7 Phones.** Android 8.0 and newer *(owner decision, 21 Dec)*.

**Q8 Accessibility.** Every control has a TalkBack label, every screen works at the largest font size, and colour is never the only signal.

**Q9 Open source.** GPL-3.0 and a public GitHub repo. GitHub builds every release. No closed-source libraries, which is an F-Droid rule.

**Q10 Zero cost.** Building, testing, releasing and maintaining cost nothing: free tools on the owner's PC, GitHub (repo, Actions builds, Releases, Pages) and F-Droid. Google Play is optional later, with a one-time $25 fee. Google's developer verification, if it reaches Bangladesh in 2027, will be paid once ($25) so that anyone can install the app normally (owner decision, 2026-12-20; see risk 2). Nothing in the app may depend on a paid service.

**Q11 Look.** Light and dark mode follow the phone, or stay as you choose. Dark is a dark grey; Pure black and Full screen are switches of their own, both off at first *(user decision, 25 Dec)*. Full screen keeps words and buttons clear of the camera. There the app does the swipe back from a side itself, the keyboard first, then the sheet, then the page, as Android would show its bars for 2 seconds each time *(owner, 25 Dec)*. Everything else about the look is decided in the design step.

## 13. Build stages *(my call)*

| Stage | What's in it | Outcome |
| --- | --- | --- |
| **M1 Core** | Reading SMS (bKash, Nagad), fake SMS warning, entries, categories, tag once, cash wallet, own transfers, cards, recently deleted, main screen (where it went), search, app lock, Bangla + English, every amount stored with its currency (R63) | The owner uses it daily |
| **M2 Payday** | Payday and irregular income, late salary, cycle, balances, balance check, the payday answer, Can I afford it?, bills, installments and DPS, daily costs, compare with last cycle, widget, quick add cash, backup with password, automatic backup, backup reminder | Both questions answered |
| **M3 Personal** | Lend and borrow, family support, notes and photos, event tags, Hide salary, Hide balances, payment notification, other currencies and the default currency (R63) | Covers real life |
| **M4 Planning + release** | Budgets, savings goals, year view, weekly summary, more senders, Help add this SMS, export, F-Droid submission | Public v1.0 |

New requirements were added with the next free number (R50–R66) and placed in the section they belong to, so earlier numbers don't change.

## 14. Not in version 1

iPhone, sign-in, sync or a server, the Play Store (possible later), sending money or paying from the app, stocks and investments, splitting a payment across categories, AI chat, contacts access, new senders without an app update, and accounts added by hand for banks that send no SMS (drawn in the Settings mockup; `account` can hold them later) *(owner decision, 21 Dec)*.

## 15. Assumptions to confirm

| # | Assumption | Confirmed by |
| --- | --- | --- |
| A1 | Money SMS arrive in English. Some banks may send Bangla. | Sample SMS set |
| A2 | bKash and Nagad SMS carry a transaction ID. | Sample SMS set |
| A3 | Most money SMS include the balance after. If a sender doesn't, the payday answer uses its last known balance plus entries since. | Sample SMS set |
| A4 | Money SMS sit in the phone's standard SMS store, even with Truecaller on the phone. | Spike |
| A5 | Android 14 on the OnePlus lets an APK installed by hand use SMS permission. | Spike |
| A6 | The background listener survives the app being swiped away. If not, R4 covers it. | Spike |
| A7 | F-Droid accepts SMS-reading money apps. Similar apps are listed there today. | F-Droid submission |

## 16. Owner decisions, 21 Dec (were open questions)

1. **Banks and cards for day one:** which ones send you SMS, and whose friends' or family's SMS can we borrow (masked)?
   Decided *(owner, 21 Dec)*: yours first, then 3–5 more banks from people you know.
2. **Low-end test phone:** do you have one? You don't have a 2–3 GB phone, so Q3's low-end check can't be run yet.
   Decided *(owner, 21 Dec)*: borrow one for a day before the public release.
