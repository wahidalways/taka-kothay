# Taka Kothay: Data model

Status: draft 1, 2026-12-21. Goes with `02-requirements.md`.

What the app stores, table by table, and the rules that keep the money right. `07-architecture.md` says what the app is made of; this file says what it keeps. *(my call)* marks a proposal the owner hasn't confirmed yet, as in the requirements. The examples use the project's example data: today is Sun 20 Dec 2026, the cycle is 25 Nov – 23 Dec, and payday is Thu 24 Dec.

## Where things are kept

- **Room**, Android's standard database library, keeps every list: accounts, SMS, entries, bills and the rest. It stores them in SQLite, the small database built into every Android phone. A table is like a spreadsheet tab: a row is one item, a column is one field. Room lives in `:app`.
- **`sync.db`** *(31 Dec)*, a Room file of its own with one table, `sync_sent`: the kind, the ID and a hash of each record last sent to the browser, never the record (13 section 5). It isn't in a backup. Nothing makes the file until syncing is built.
- **DataStore**, Android's store for small settings, keeps single values such as Hide salary and the lock (listed after the tables). The language isn't one of them: Android's per-app language setting keeps it (07 section 5).
- **Files inside the app** hold receipt photos (R41). The government holiday list (R64) is a data file that comes with the app; it is never copied into the database.
- **Nothing is added up in advance.** Spent, In, the Cash wallet, the payday answer, budget progress and what people owe are added up from the rows each time they're shown, by the rules in `:core`. `:core` never touches Room: `:app` reads the rows and hands `:core` plain values, so every rule below runs as a JVM test (a test that runs on a PC's Java, with no phone) using the requirements' Check numbers.

## Words used here

- **Key:** the column that names a row, usually `id`, a number the database hands out.
- **Link:** a column holding another row's `id`, such as an entry's `accountId` (a "foreign key"). The database doesn't enforce links *(my call)*: a transfer's two entries point at each other, and a soft delete never removes the row a link points at.
- **Index:** a sorted copy of one or more columns that lets the database jump straight to the rows it needs, like the index of a book. Each index below says which screen or job it's for.
- **Soft delete:** the row stays, with a `deletedAt` time set. Every total and list leaves it out until Restore clears the time (R66).
- **Empty:** a column with no value.

## How values are stored

| Value | Stored as | Example |
| --- | --- | --- |
| Money | A whole number of the currency's smallest unit (poisha for taka, cents for dollars) in a column ending in `Minor`, with its ISO 4217 code (the world's three-letter currency codes) in the same row | Tk 640 is `amountMinor` 64000 and `currency` BDT |
| A moment | Epoch milliseconds (milliseconds since 1 Jan 1970, world time) in a column ending in `At`, shown in the phone's time zone, Asia/Dhaka | Sun 20 Dec 2026, 1:30 pm is 1797751800000 |
| A calendar day | The date as text, in a column ending in `On` (or named `day`) | 2026-12-20 |
| An exchange rate | Exact decimal text, worked with Java's BigDecimal (exact decimal arithmetic) | 122.40 |
| A kind or a state | A word | `type` payment |
| Yes or no | 1 or 0 | `isOwn` 1 |

- Every amount stores its currency from M1, so other currencies (M3) need no change to old rows (R63).
- Numbers are stored as plain numbers. Bangla digits and lakh grouping (1,00,000) are only how `:core` shows them (R47).
- Android 8.0 (minSdk 26, Q7) has Java's date and time classes built in, so no extra library is needed for them; only Java 8's set of them, though (07 section 2).

## Decisions

Rows marked *(my call)* are proposals; the rest follow the shared contract with `07-architecture.md`.

| Decision | Chosen | Considered and why not |
| --- | --- | --- |
| Money | Whole poisha in a Long (a 64-bit whole number), with its currency code | Numbers with a fraction (floating point): 0.1 + 0.2 isn't exactly 0.3 in them, so totals drift by a poisha now and then. Whole taka: SMS carry poisha (Tk 4,210.50 in R12). |
| Totals | Added up from entries every time *(my call)* | Stored running totals: one missed update leaves a wrong figure on screen, the brief's "counted twice" anti-goal. Indexes keep the adding up fast (Q3). |
| Cycles | Stored as rows with a start and an end *(my call)* | Worked out from the payday setting each time: a late salary (R50) or a changed payday would move every past cycle. |
| An entry's category | Copied onto the entry when it's made, with a one-off flag *(my call)* | Looked up through the receiver's rule each time: a rule change would rewrite history, but R14 asks first. |
| A deleted category | Its entries keep their category and count as Other while it waits in Recently deleted *(my call)* | Moving them to Other: Restore would need a record of which ones moved. |
| Cash wallet | The sum of its entries; a cash count adds one entry for the difference, and cash from before that count that you add, change, hide or delete later goes into the difference *(my calls)* | "Last count plus everything since": the same figure, but Spent wouldn't have what went missing (R22). |
| Loans | Every movement of a loan is an entry linked to it *(my call)* | A separate loan ledger: two places to add up, and SMS entries become loans anyway (flow E4). |
| SMS identity | A fingerprint of the sender, the text and the minute it was sent *(my call)* | Android's own message number: it changes on a new phone, so a restore would treat every SMS as new. |
| SMS kept | Known senders only, plus fake-looking ones (R59) *(my call)* | Every SMS: personal messages would sit in the app for no reason. |
| Dates and kinds | Dates as text, kinds as words *(my call)* | Numbers: unreadable in tests and backups, and reordering a list in the code would change what old rows mean. |

## The tables at a glance

| Table | One row is | Stage |
| --- | --- | --- |
| `account` | A wallet (bKash, Nagad…), a bank account, a card, or the Cash wallet | M1 |
| `sms_message` | A money SMS kept: behind an entry, Unread, Ignored or fake | M1 |
| `entry` | One money movement | M1 |
| `receiver`, `receiver_rule` | Who got the money, and its tag rule | M1 |
| `category` | A category | M1 |
| `cycle` | One cycle's dates | M1 (calendar months), M2 (paydays) |
| `cash_count` | One "Count your cash" | M1 |
| `bill`, `bill_payment` | A bill, installment or DPS, and the answer for each due date | M2 |
| `daily_cost`, `daily_part`, `daily_cost_day`, `day_off`, `holiday_choice` | A daily cost, its parts and its days, and the days off | M2 |
| `person` | Someone you know: a named number (R16), family (R40) or someone with a loan | M1 (names, R16); `isFamily` used from M3 |
| `loan` | Money lent or borrowed | M1 (what is owed), M3 (due dates) |
| `loan_note` | A loan's money that went through no account or Cash of yours | M2 |
| `event_tag`, `entry_tag` | An event tag, and which entries carry it | M3 |
| `exchange_rate` | A fetched rate | M3 |
| `goal`, `goal_put`, `goal_month` | A savings goal, each amount put in or taken out, and your answer for a month | M4 |

The stages are the build stages in section 13 of the requirements. A table arrives with its stage; adding one later is an ordinary database change, a migration (see "Changing the database safely").

## Accounts and SMS

### `account`

| Column | What it holds | Example |
| --- | --- | --- |
| `id` | Key | |
| `kind` | wallet, bank, card or cash | wallet |
| `senderId` | The sender rule file that reads its SMS (R6); empty text for the Cash wallet | bkash |
| `numberTail` | The last digits its SMS show; empty text when they show none | empty (DBBL savings: 1234) |
| `subId` | The SIM its SMS arrive on (as in `sms_message.subId`), set only when two SIMs get SMS from the same sender over the same time, so each becomes its own account (07 decision 2); empty text otherwise. A replaced SIM's SMS stop before the new one's start, so it stays one account, and so does an account whose SMS show a number, whichever SIM they reach *(my call)*. After a restore on a new phone, the app asks once which account each SIM is | empty |
| `name` | Your name for the account; empty for one you haven't renamed, which shows its sender file's name in the app's language, as starter categories do (R47, glossary) | empty (bKash shows বিকাশ in Bangla) |
| `currency` | | BDT |
| `isOwn` | 1 for yours. 0 leaves it out of every total, like a parent's bank SMS (R24, flow A1 step 5) | 1 |
| `latestBalanceMinor`, `latestBalanceAt` | The newest balance its SMS gave, and that SMS's time (R12, R30). Empty for a card, whose purchases are spending (R25), and for the Cash wallet, whose balance is added up | 324000, Sun 20 Dec, 1:30 pm (Nagad: 115000, Fri 11 Dec) |
| `noSalaryQuestion` | 1 after "No, it's other income", so the salary question isn't asked again for this account (flow C1) | 0 |
| `forSpending` | Not used since R29 went from balances to what you earn *(owner, 23 Dec)*; kept for old backups | 1 |

- R12's Check: a bKash SMS saying "Balance Tk 4,210.50" sets `latestBalanceMinor` 421050 and `latestBalanceAt` to that SMS's time.
- A balance only moves forward: an SMS read late, by the catch-up, never replaces a newer balance.
- A balance-only SMS makes no entry (R8) but still updates the balance *(my call: R12 asks for the latest balance from its SMS)*.
- When an account's SMS carry no balance, its balance is the last one given plus the entries since, and the payday answer uses that (A3). A debit card's SMS counts like the account's own. A few SMS sent within 10 minutes may come in any order, so the newest is the one no other goes on from. If the sum goes below zero, an SMS is missing, and the last balance given stays *(my call, 22 Dec)*.
- The Cash wallet is one row, made at setup.
- An account first seen in an SMS counts as yours until setup's accounts step says otherwise. An SMS that names an account number makes a bank account and one that doesn't a wallet, and the number tail is the last 4 digits it shows *(my call, M1.5)*. Kind card is a card that stands on its own (see `card`).
- A debit card isn't an account: its SMS name only the card, and its money leaves the bank's account. `card` says which one.
- **Key:** `senderId`, `kind`, `numberTail` and `subId` together are unique. That's how an SMS finds its account, and it stops two copies of one account when two SMS arrive at once. "None" (for `numberTail` and `subId`) is stored as empty text, not as no value, because the database lets any number of rows have no value in a unique column.

Serves R5, R12, R22, R24, R25, R26, R30.

### `card`

One row for each card whose SMS name the card and not the account (R25) *(added 22 Dec, M2.1)*.

| Column | What it holds | Example |
| --- | --- | --- |
| `id` | Key | |
| `senderId` | The sender rule file, as in `account` | brac-bank |
| `tail` | The card's last 4 digits | 7777 |
| `accountId` | The account it pays from, or its own account of kind card | |
| `settled` | 1 once a balance or you said so. Until then it's a guess | 1 |

- The balance before a card's SMS (its balance plus the amount and fee) belongs to one of the bank's accounts. When exactly one account holds that much, the card is that account's, and it's settled. Otherwise it goes to the bank's only account, or with more than one to an account of its own, and Needs a look asks.
- When its account changes, all its entries move along (`entry.cardId`), and an account of its own that's left empty goes.
- "It's a credit card" keeps it on its own account. Purchases still count when you swipe.
- **Key:** `senderId` and `tail` together are unique.

Serves R12, R25, R60.

### `sms_message`

| Column | What it holds | Example |
| --- | --- | --- |
| `id` | Key | |
| `fingerprint` | A hash (a fixed-length code worked out from the content, the same every time) of the sender, the text and the minute it was sent: the SMS's identity (R11) *(my call)* | 64 letters and digits |
| `sender` | The sender as the phone shows it | bKash (a fake: 01800000000) |
| `senderId` | The rule file that knows the sender; empty for a fake | bkash |
| `sentAt`, `receivedAt` | When it was sent, and when the phone got it | Sun 20 Dec 2026, 1:30 pm |
| `subId` | The SIM it arrived on, as Android's subscription number (`sub_id` in the inbox, the same number the live SMS carries); empty when the phone doesn't say. It isn't the slot (1 or 2): turning it into one needs Android 10, or the phone-state permission the app doesn't ask for. The number belongs to this phone, so after a restore on a new phone it no longer matches (07 section 4, owner decision 2 there) | 3 |
| `body` | The original text, never changed (R7), except that a one-time code in an ignored SMS is blacked out before it's stored (Settings mockup; 07 section 7) | Payment Tk 640.00 to SHWAPNO-Mirpur 10 successful. Fee Tk 0.00. Balance Tk 3,240.00. TrxID BLK8M2Q7RX at 20/12/2026 13:30 |
| `status` | entry, unread (R9), ignored (R8) or fake (R59) | entry |
| `reason` | Why it's ignored: code, offer, failed, balance only, dismissed or duplicate | empty (a bKash OTP: code) |
| `statusAt` | When it got its status | Sun 20 Dec 2026, 1:30 pm |
| `readByVersion` | The app version whose rules read it | 1.0 |

- **What's kept:** SMS from known senders, and money-looking SMS from ordinary numbers (R59). Personal SMS are never stored.
- **For how long:** entry and unread rows stay for good (R7, Q5). Ignored rows go 30 days after `statusAt`, removed by the daily job (decided in the Settings mockup). Of an SMS you dismissed only the text goes: its fingerprint stays, or turning its bank off and on would ask about it again, and its day still explains the balance gap *(my call)*. At the first import, SMS that would be ignored and are older than 30 days aren't kept at all *(my call)*. Fake rows also stay 30 days, so the warning has something to open *(my call)*.
- **Moving between lists:** Make an entry turns unread into entry; Dismiss turns it into ignored (dismissed); "This is a money SMS" turns an ignored one back into unread (flows F1, F3).
- **Help add this (R10)** needs only `sender`, `body` and `readByVersion`. `:sms` masks the copy on the spot; the masked text is never stored.
- **Hide balances and Hide salary** (R65, R42) turn the figures inside `body` to dots on screen. `:sms` finds them by reading the text again, so nothing extra is stored.
- **After an update with new rules,** unread rows read by an older version are tried again *(my call)*.
- **Needs a look** isn't a table. It lists unread SMS, cards whose account isn't known (R25), money that moved with no SMS since setup (R60) and daily-cost days still waiting for an answer; Home's count adds overdue bills ("2 SMS and 1 bill need a look", Home and Plan mockups).
- **Indexes:** `fingerprint`, unique: an SMS is read once, whether the live listener (R3), the catch-up (R4) or a second import (R11) sees it. `status` with `statusAt`: the Unread and Ignored lists, the Needs a look count and the 30-day clean-up.

Serves R7–R11, R59, Q5.

## Entries

### `entry`

One money movement: the row every total adds up. Example: the Shwapno payment, unless another entry is named.

| Column | What it holds | Example |
| --- | --- | --- |
| `id` | Key | |
| `accountId` | The account the money moved in or out of; the Cash wallet for cash | bKash |
| `counterAccountId` | For a move between your own accounts, the other one; the Cash wallet for a cash out or ATM withdrawal (R22) | empty (Cash out, Fri 18 Dec: Cash wallet) |
| `direction` | out or in (R7) | out |
| `type` | R7's list: payment, send money, cash out, cash in, received, bill pay, mobile recharge, card purchase, card bill payment, ATM withdrawal, add money, transfer. For entries you add: cash spend, cash got. For a cash count: cash not itemised, cash from elsewhere | payment |
| `countAs` | How totals count it: spent, in, transfer, loan or none (see "What counts as Spent and In") | spent |
| `amountMinor`, `currency` | The amount in the default currency: what totals count (R63) | 64000, BDT (TV: 6120000, BDT) |
| `paidMinor`, `paidCurrency` | What was actually paid, when it was another currency (R63) | empty (TV: 50000, USD) |
| `rate`, `rateOn`, `rateSource` | The rate used, the day it's for, and where it came from: fetched, typed, or bank (a bank SMS said what it charged) | empty (TV: 122.40, 2026-12-20, fetched) |
| `feeMinor` | The fee as the SMS gave it, in the account's currency; a change of default currency leaves it as it is. It counts under Fees (R17), at the entry's rate when the account's currency isn't the default *(my call)* | 0 (Cash out: 3700) |
| `balanceAfterMinor` | The balance the SMS gave, in the account's currency (R7, R60) | 324000 |
| `occurredAt` | When the money moved: the SMS's time (R3), or the date picked for an entry you add (R23) | Sun 20 Dec 2026, 1:30 pm |
| `receiverId` | Who got the money, or who sent it: a shop or a number (R7) | Shwapno |
| `name` | What an entry you add is called, or a bank's own words for money it names nobody for ("SALARY FOR NOV 2026"); any other SMS entry shows its receiver | empty (Rickshaw, TV) |
| `categoryId` | The category, copied from the receiver's rule when the entry is made, or picked (R13–R15) | Groceries |
| `categoryOneOff` | 1 when the category was set for this entry only (R15), so "Also tag the earlier ones" leaves it alone *(my call)* | 0 |
| `note` | Your note (R41) | empty (Rickshaw: Mirpur 10 to office) |
| `photoFile` | The receipt photo's file name in the app's own folder (R41) | empty |
| `trxId` | The transaction ID (R7, R11) | BLK8M2Q7RX |
| `smsId` | The SMS it came from (R7); empty for entries you add | the Shwapno SMS |
| `source` | How it was made: sms, hand (Add, and the tile or the widget, R53), daily cost (R64) or count | sms |
| `isSalary` | 1 for the salary, or with no fixed day, for money you confirmed as arrived; Hide salary turns these to dots (R42) | 0 (DBBL credit, Wed 25 Nov: 1) |
| `salaryFor` | The month you said this salary is for. Empty text when you said it's no salary, so the app doesn't mark it again; null when neither (R28) | null |
| `amountCheck` | R60: confirmed when you chose "Leave it" for the gap before this entry; otherwise empty. Gaps are worked out, not stored | empty |
| `cardId` | The card its SMS named (`card`) | empty |
| `apart` | 1 when you said it isn't between your own accounts, so it isn't joined or asked about again (R24) | 0 |
| `known` | 1 once you said you earned what came in, or it's your salary, so it counts (R68) | 0 |
| `pairEntryId` | The other side of a transfer between your own accounts (R24) | empty (Add money, Sat 19 Dec: the DBBL debit) |
| `loanId` | The loan this money gave, took or paid back (R37) | empty (Send money, Sat 19 Dec: Rafi's loan) |
| `paysFor` | For a payback, which money of the loan it's back for: that entry's id, or a `loan_note`'s below 0. 0 is none of them, and empty is not said, so the oldest first (R37). Since version 20 | empty |
| `backMinor` | For an investment return, how much of it was your own money; the rest is profit (R68). 0 is all profit, and empty is no return. Since version 21 | empty |
| `noRepaymentQuestion` | 1 after "No, it's other money" on "Is Sumi paying back?", so the question isn't asked again for this entry (flow E4 step 3, People mockup) *(my call)* | 0 |
| `fromSaved` | 1 when what you put by paid it: in no plan, and not out of the wallet (R22), since version 15 | 0 |
| `hiddenAt` | When you hid it; out of every total until Show again (R20) | empty |
| `deletedAt` | When you deleted it; only for entries without an SMS (R66) | empty (Rickshaw: Sun 20 Dec) |

- An entry with an SMS behind it can be hidden, never deleted or edited, so it always matches its SMS (R20). An entry made by hand from an Unread SMS keeps that SMS, so it can be hidden but not deleted. What you typed (amount, kind, name, category) stays editable, because no rule read it and a typo would otherwise be stuck *(my call)*.
- Event tags are in `entry_tag`. Bill payments, what went into a goal, daily-cost days and cash counts point at entries from their own tables.

**Keys and indexes:**

- `occurredAt`: every cycle view (Spent, In, categories, the top 5 receivers, the list), the year (R57), the pace (R29), the weekly summary (R58) and export by dates (R49). A cycle switch reads only that cycle's rows, about 100, however large the table grows (Q3: two years is about 2,300 entries at the example's 94 a cycle, 94 × 24).
- `accountId` with `occurredAt`: an account's entries, the previous SMS for the balance check (R60), the Cash wallet (R22), and the other side of a transfer within 30 minutes (R24).
- `accountId`, `trxId` and `direction`, unique: no transaction twice (R11), while a reversal that repeats the payment's ID still gets its entry (R8: reversals are still to be confirmed from the samples) *(my call)*. Entries with no ID never clash, because a missing value is never equal to another.
- `smsId`, unique: one entry per SMS.
- `receiverId` with `occurredAt`: a receiver's entries (R19), "Also tag the 12 earlier ones?" (R14), repeating payments (R32) and bill matching (R33).
- `categoryId` with `occurredAt`: a category's page (R19), budgets (R35) and the comparison with last cycle (R54).
- `loanId`, `counterAccountId`, `pairEntryId`, `cardId` and `deletedAt`: following links, and the Recently deleted list and its clean-up.
- Search (R21) reads every entry with a plain text match on name, number, amount, note and tag. At a few thousand rows that's quick without a separate search index *(my call)*.

Serves R3, R7, R11, R14, R15, R17, R20–R25, R37–R42, R53, R55, R60, R63, R64, R66.

### `event_tag` and `entry_tag`

| Column | What it holds | Example |
| --- | --- | --- |
| `event_tag.id`, `event_tag.name` | A tag (R55); the name is unique | CoxsBazarTrip |
| `entry_tag.entryId`, `entry_tag.tagId` | One entry carrying one tag; the pair is the key | the bus ticket, CoxsBazarTrip |

**Index:** `entry_tag.tagId`: a tag's page, with its total split by category (R55, flow G2).

- Built in version 19 (26 Dec). An entry deleted for good leaves its events at the midnight clean up.

Serves R21, R55, R57.

## Who and what

### `receiver`

| Column | What it holds | Example |
| --- | --- | --- |
| `id` | Key | |
| `kind` | shop or number | shop |
| `key` | What the SMS calls it, cleaned up by `:sms`; unique | SHWAPNO (a number is kept in full) |
| `name` | How the app shows a shop | Shwapno |
| `personId` | For a number with a name, the person (R16). A name is a person even without a loan (People mockup) | empty (01711•••482: Rafi) |
| `income` | 1 once you called money from here income: the next one counts by itself, unless that person owes you then | 0 |
| `own` | 1 when it's always your own account, so money to and from it is a transfer by itself; 0 when that was only once (R24). Since version 14, which also puts back money you sent that an older version had called income | empty: not asked yet |
| `noBillSuggestion` | 1 after Not a bill (flow D1) or Not now on Family's bill offer (flow E5) *(my call: both stop the offer)* | 0 |

For now `:sms` cleans a key only by putting it in capitals with single spaces, and a number in its 11-digit form, so a shop's branches stay apart (SHWAPNO-MIRPUR 10) until the samples show which part is the branch *(my call, M1.5)*.

**Indexes:** `key`, unique: an SMS finds its receiver. `personId`: a person's numbers, for their page and "Repayment from Rafi?" (flow E4).

Serves R7, R14, R16, R19, R32, R40.

### `receiver_rule`

| Column | What it holds | Example |
| --- | --- | --- |
| `id` | Key | |
| `receiverId` | Unique: one rule per receiver | Shwapno |
| `categoryId` | The category new entries from this receiver get (R14) | Groceries |
| `deletedAt` | Soft delete (R66) | empty |

- Tagging an untagged receiver makes its rule, and so does a category button on the payment notification (R45, flow B1). "Also tag the N earlier ones?" sets the category on earlier entries, except one-offs (R14, R15).
- While a rule is in Recently deleted, new entries from the receiver arrive untagged; entries already tagged keep their category (Settings mockup). A restored rule tags entries from then on *(my call)*.
- Tagging a receiver whose rule is in Recently deleted brings that row back with the new category, and it leaves Recently deleted *(my call)*.

Serves R14, R15, R45, R66.

### `category`

| Column | What it holds | Example |
| --- | --- | --- |
| `id` | Key | |
| `builtInKey` | For the 12 starter categories (R13): food, groceries, transport, bills, recharge, shopping, health, education, family, fees, other, saved. The money rules find Fees, Family support, Other and Saved or invested by it, whatever they're called | groceries |
| `name` | Your name for it; empty for a starter category you haven't renamed, which shows in the app's language (Groceries, বাজার) | empty (one you added: Gifts) |
| `colour` | A chart colour by name, not a colour code, so light and dark each use their own shade: food, groceries, transport, bills, shopping, family or other. Mobile recharge, Health, Education and Fees take Other's grey, as in the mockups, and so do categories you add *(my call)* | groceries |
| `limitMinor`, `limitTells` | The most for a month, empty without a limit, and whether to tell you at 80% and 100%, since version 16 (R35) | 800000, 1 |
| `deletedAt` | Soft delete (R66), only for one you added | empty |
| `offAt` | When you turned off one that came with the app (R13) | empty |

- While a category is in Recently deleted, its entries keep their `categoryId` and count and show as Other; Restore brings them back with nothing to undo (R13, R66).
- One that came with the app has no Delete, only `offAt` *(owner, 22 Dec)*. While it's set, the category isn't offered, its rules don't tag, and its entries keep it. Fees and Other can't be turned off *(my call)*.
- The Family support line (R40) is the spending in the family category.
- What's in Saved or invested counts as `spent` like any category, so tagging, rules and the list work the same, but no total calls it Spent (R68) *(my call)*.

Serves R13, R15, R17, R19, R35, R40, R66.

## People and loans

### `person`

| Column | What it holds | Example |
| --- | --- | --- |
| `id` | Key | |
| `name` | | Rafi |
| `isFamily` | 1 for family (R40). Marking someone family sets their numbers' rules to Family support, so what you send them lands on the Family support line *(my call)* | 0 (Ammu: 1) |

### `loan`

| Column | What it holds | Example |
| --- | --- | --- |
| `id` | Key | |
| `personId` | Empty for a loan without a name *(owner, 25 Dec)* | Rafi |
| `side` | lent, borrowed, or held: theirs, to send on (R77) | lent |
| `dueOn` | *(M3)* The optional due date (R37) | 2026-12-31 |
| `remind` | *(M3)* The due-date reminder (R39); on unless switched off | 1 |

- A loan's money is its entries (`entry.loanId`, counted as loan): what was given or taken, and every repayment, whole or partial (R37). What's owed is given minus paid back. Settled writes the rest as paid back in a `loan_note`, not an entry, so it's in no total and no account; **Add to cash** turns that note into a Cash entry *(owner, 25 Dec)*. Sumi's loan in the People mockup: Tk 3,000 sent Mon 2 Nov, Tk 1,000 back Fri 20 Nov, so she owes Tk 2,000.
- Built early, in M1 *(owner, 23 Dec)*: one running loan each way for a person, in the order the money moved. More back than was given, as for a loan from before the app, leaves nothing owed and never turns the loan round *(my call)*. Held money does turn: once you sent more than they gave, they owe you the rest (R77).
- A loan without a name stands by itself. Naming it moves its money into the loan that person already has on that side, if there is one *(my call)*.
- An entry counted as loan with no `loanId` is money back for a loan never written down: out of every total, and on nobody's page.
- **Index:** `loan.personId`: a person's page and the People totals.

### `loan_note`

Since version 11.

| Column | What it holds | Example |
| --- | --- | --- |
| `id` | Key | |
| `loanId` | The loan | Rafi's |
| `direction` | in or out, as for an entry | in |
| `amountMinor` | | 300000 |
| `occurredAt` | When | 25 Dec |
| `entryId` | The payment this is someone's share of (R73), since version 12, or money that came and was partly theirs (R77) | empty |
| `paysFor` | As an entry's `paysFor`, since version 20 | empty |

- **A share:** the payment's spent amount is its `amountMinor` less its shares. The shares of a hidden or deleted payment, or one no longer counted as spent, count for nothing.
- **It's mine now** and **My spending** (R77) take what's left off the newest money first: it counts as earned or spent, and the part that's still theirs stays as a share.
- **Indexes:** `loanId`; `entryId`.

Serves R16, R37–R40, R73, R77.

## Bills

### `bill`

| Column | What it holds | Example |
| --- | --- | --- |
| `id` | Key | |
| `name` | | Link3 internet |
| `amountMinor`, `currency` | | 105000, BDT |
| `isAbout` | 1 for an "about" amount that varies, like electricity (R31) | 0 (DESCO: 1) |
| `firstDueOn` | The first due date it goes by; it fixes the day and which months an "every N months" bill falls in. The 31st is a shorter month's last day *(my call)*. Changing the next due date moves it | 2026-01-22 |
| `everyMonths` | 1 for monthly; 2, 3 or 6; 12 for yearly (R31) | 1 |
| `total`, `paidBefore` | An installment or DPS: how many in all, and how many were paid before it was added (R52). Empty and 0 for a bill that goes on. There is no separate kind *(my call)* | empty (Phone EMI: 12, 7) |
| `saving` | 1 for a DPS or another deposit: what pays it is Saved or invested, not Spent, and it fills the amount to save (R29). Its switch starts on when the name says so *(my call)* | 0 |
| `remind` | 1 to be reminded 2 days before (R34), since version 13 | 1 |
| `kindId` | The category its payments get, since version 15; empty for Bills | Rent |
| `categoryId` | The part of the plan it comes out of; 0 for your own spending, empty until you say (R31) | empty |
| `receiverId` | Who it's paid to, for matching SMS (R33). Filled from a suggestion (flow D1), by the first payment matched, or by the one you pick | Link3 |
| `deletedAt` | When it went to Recently deleted (R66) | empty |

### `bill_payment`

| Column | What it holds | Example |
| --- | --- | --- |
| `billId`, `dueOn` | The bill and the due date this answers; the pair is the key | Link3, 2026-11-22 |
| `status` | paid, skipped, or open: you said it isn't paid after all, so no payment is matched to it by itself (R33, R34) | paid |
| `entryId` | The entry that paid it; empty when marked paid another way | the bKash payment, Sun 22 Nov |
| `amountMinor` | What was paid, in the bill's currency: the entry's amount, or the bill's when marked by hand | 105000 |
| `answeredAt` | When it was paid, skipped or marked | Sun 22 Nov 2026 |

- Nothing is stored for a due date not yet answered. Late is worked out (a due date before today with no answer) and shows until it's paid or skipped (R34). A paid row whose entry is hidden or deleted counts as no row here, in the payday answer and in matching, and a new matching payment takes the row over *(my call: R20 and R66 say hidden and deleted entries leave every total)*.
- "7 of 12 paid" is `paidBefore` plus the paid rows. After the 12th there are no more due dates, so the bill leaves upcoming bills (R52 Check). A skipped payment comes after the others.
- **Matching (R33):** an entry to the bill's receiver, within 20% of its amount or any for an "about" one, pays the last due date up to 10 days after the payment, if that one isn't answered. So each payment is for one due date, and one you never answered doesn't shift the rest *(my call: R33 says "near the due date")*. A bill with no receiver yet is matched by its name, in whole words *(my call)*. It runs after each SMS and each time the app opens, and when a bill is saved.
- **A bill's payment history (R49)** is its paid rows in the period, each with its entry's transaction ID. Link3 in 2026: 11 rows, 22 Jan to 22 Nov, Tk 11,550 (11 × Tk 1,050).
- **Keys and indexes:** `billId` with `dueOn`, the key: one answer per due date, and the history in date order. `bill_payment.entryId`: the pace leaves bill payments out, as it does the Bills category (R29). `bill.receiverId`: matching a new entry to its bill (R33).

Serves R29, R31–R34, R40 (a monthly family amount as a bill), R49, R52.

## Daily costs

### `daily_cost`

| Column | What it holds | Example |
| --- | --- | --- |
| `id` | Key | |
| `name` | | Office transport |
| `amountMinor`, `currency` | One day's amount; always cash (R64) | 15000, BDT |
| `categoryId` | | Transport |
| `weekdays` | The days it runs | SUNDAY,MONDAY,TUESDAY,WEDNESDAY,THURSDAY |
| `asks` | Ask me each day (1), or added by itself (0) | 0 |
| `startsOn`, `stoppedAt` | The first evening it goes by, moved on when its days or the way it's added change, and when you stopped it | 2026-12-20, empty |
| `place` | Where it stands in your own order, since version 20 | 0 |

Edits apply from then on; entries already made keep their amounts, and so do they after Stop (R64).

### `daily_part`

Since version 15. A daily cost without any is its own one amount.

| Column | What it holds | Example |
| --- | --- | --- |
| `id`, `costId` | Key, and its daily cost. They're listed as typed | 1, Office day |
| `name`, `amountMinor` | One part, in its daily cost's currency. The parts add up to the amount | Rickshaw, 4000 |
| `categoryId` | Where its entry goes | Transport |
| `sometimes` | 1 when it isn't on each of its days, so its tick starts off, since version 20 | 0 |

### `daily_cost_day`

| Column | What it holds | Example |
| --- | --- | --- |
| `costId`, `day` | The key: one row per answered day. No row: not come yet, or still asked | Office transport, 2026-12-20 |
| `entryId` | The cash entry made for that day, at the usual amount or a changed one; empty for not today | Office transport, −Tk 150, Sun 20 Dec, 9:00 pm |
| `more` | The other parts' entries, when it has parts, since version 15 | 412,413 |

### `day_off` and `holiday_choice`

| Column | What it holds | Example |
| --- | --- | --- |
| `day_off.id` | Key | |
| `day_off.fromOn`, `day_off.toOn` | One day (both the same) or a range (R64) | 2027-01-03, 2027-01-05 |
| `holiday_choice.holidayKey` | Key: a holiday in the app's list | bd-2027-bangla-new-year |
| `holiday_choice.counted` | 0 when you untick a holiday; 1 when you tick one that starts unticked, like Chaitra Sankranti | 0 |

- **The government holiday list** isn't in the database. It's a list in `:core` (Daily.kt) from the Cabinet Division's gazette, so the R64 Check runs as a JVM test *(my call on where)*. Each holiday has a key, its names in English and Bangla, its first and last day, whether it "May move a day", and whether it starts ticked. Only your changes are stored, so a new year's file needs no database change.
- Days off apply to every daily cost *(my call; owner decision 7)*.
- **Index:** `daily_cost_day.entryId`, for following the link back from an entry. The entries in `more` are looked up from the row.

Serves R29, R64, R66.

## Limits and goals

A limit is two columns of `category`, `limitMinor` and `limitTells`, since version 16 (R35, R46). What it used is added up from the month's entries. The parts already told this month, so that each notice comes once, are in the settings.

### `goal`, `goal_put` and `goal_month`

Since version 16.

| Column | What it holds | Example |
| --- | --- | --- |
| `goal.id` | Key | |
| `goal.name` | What it's for | Eid gifts |
| `goal.targetMinor` | How much it takes, in the default currency | 1500000 |
| `goal.byMonth` | The month you need it by | 2027-03 |
| `goal.fromMonth` | The first month to save in; empty is at once | 2027-01 |
| `goal.inPlan` | A part of the month's savings, and asked about | 1 |
| `goal.eachMinor` | What a month took when you last settled on it | 300000 |
| `goal.ownMinor` | What you said you'd keep a month; 0 is equal shares | 543000 |
| `goal.createdAt` | | Sat 26 Dec, 1:30 pm |
| `goal_put.goalId` | | Eid gifts |
| `goal_put.amountMinor` | What you put in; below 0 when you took it out | 300000 |
| `goal_put.at` | | Mon 28 Dec, 1:30 pm |
| `goal_put.month` | The month it was kept for; empty for money from before | 2026-12 |
| `goal_month.way` | keep, unsure, skip or done, with `amountMinor` for that month only | skip |
| `goal_month.freedMinor` | What of it went to My spending that month | 300000 |
| `goal_put.entryId` | The saving it was written with. Its amount and time are the entry's own then, and it counts only while the entry does | empty |

A goal is a part of what you've put by, never money of its own, so nothing is taken off anything. What to keep a month is what's left over the months from this one to `byMonth`, rounded up to Tk 100, by the plan's own months; once this month's share is in or answered, from the next one *(my call)*. It's worked out, never stored.

What you keep for a goal without writing a saving counts in the month's savings only as far as it's more than the savings written, so the same money is never there twice. When you type everything yourself, the app writes that saving for you.

Serves R29, R36.

## Cycles and cash

### `cycle`

| Column | What it holds | Example |
| --- | --- | --- |
| `id` | Key | |
| `startOn` | Unique | 2026-11-25 |
| `endOn` | The last day; empty while it's the open cycle | empty |
| `startedBy` | salary (the salary SMS), hand ("Start new cycle") or calendar (a new month) | salary |

The project's last three cycles:

| `startOn` | `endOn` | `startedBy` |
| --- | --- | --- |
| 2026-09-24 | 2026-10-24 | salary |
| 2026-10-25 | 2026-11-24 | salary |
| 2026-11-25 | empty | salary |

- An entry belongs to the cycle whose dates hold its `occurredAt` day. Entries don't record their cycle, so a cycle's end can move without touching them (R50).
- Only one cycle is open. Payday to payday: the salary SMS closes it on the day before the salary's day and opens the next (R28). Calendar months: the daily job closes it at the end of the month. Days to payday come from the payday settings, not from this table.
- When payday is first confirmed, past cycles are rebuilt from the salary entries found; months before the first salary stay calendar months *(my call)*. Changing the way cycles run in Settings changes only the open cycle; past cycles stay as they were *(my call)*.

**Not used yet** *(my call, 23 Dec)*: the months are worked out from the salary entries each time (`Months` in `:core`), so marking a salary or changing the way also puts past months right, as the owner asked. The table stays for months started by hand (R50).

Serves R18, R28, R35, R50, R54, R57.

### `cash_count`

| Column | What it holds | Example |
| --- | --- | --- |
| `id` | Key | |
| `countedAt` | | Sun 20 Dec 2026 |
| `countedMinor` | What you said is on you | 76000 |
| `expectedMinor` | What the wallet said should be there | 208000 |
| `currency` | | BDT |
| `entryId` | The entry for the difference: cash not itemised when there's less, cash from elsewhere when there's more; empty when they match | Cash, not itemised, Tk 1,320 |

Setup's "Cash on you now" (flow A1 step 6) and "More than you have" (Add cash mockup) are counts too. The wallet's first row is always 0 counted and 0 expected: it marks when the wallet started, also when setup's cash is skipped *(my call)*. A count's entry can't be hidden or deleted *(my call)*. It changes when cash dated at or before that count is added, edited, hidden, shown again, deleted or restored, when a cash out's SMS is read after it, or when an account turns out not to be yours: that goes into the count's difference, so the wallet keeps what you counted *(my call, M1.11)*. A second count within 10 minutes corrects the first instead of adding one: Tk 76 typed for Tk 760 and counted again leaves Tk 1,320 not itemised, not Tk 2,004 *(my call, M1.11)*. More than you have never corrects a count.

Serves R22.

## Currencies

### `exchange_rate`

| Column | What it holds | Example |
| --- | --- | --- |
| `fromCurrency`, `toCurrency`, `rateOn` | The key | USD, BDT, 2026-12-20 |
| `rate` | Units of `toCurrency` for one of `fromCurrency` | 122.40 |
| `fetchedAt` | | Sun 20 Dec 2026, 9:10 am |

Only fetched rates are kept here; a typed rate lives on its entry. With no connection, the newest row is used and its date is shown (R63, Q2). Rates are fetched only once another currency is in use (Q1).

Serves R63, Q1, Q2.

## Settings in DataStore

Single values, not lists, so they live in DataStore (shared contract). Amounts here carry their currency too.

| Key | Holds | Example | For |
| --- | --- | --- | --- |
| `theme` | system, light or dark | system | Q11 |
| `accent` | green, blue, purple, pink, brown or black | green | R71 |
| `pureBlack`, `fullScreen` | on or off | off, off | Q11 |
| `hideSalary`, `hideBalances` | on or off | off; unset | R42, R65 |
| `reportsPin`, `reportsTell`, `reportsAway` | whether reports ask for the PIN each time, tell you when one is ready, and are out of sight | on, on, off | R72 |
| `reportToldFor` | the newest month whose report you were told about; not in a backup | 2026-11 | R72 |
| `balancesStartHidden` | on once setup is done; while `hideBalances` is unset, balances are hidden | unset for whoever used the app before 25 Dec | R65 |
| `hideAll` | on or off; not in a backup | off | R70 |
| `hideFully` | Which of `SALARY` and `BALANCE`, while hidden, aren't there at all, not even as dots | empty | R42, R65 |
| `hiddenAccounts` | The accounts you hide, by id | empty | R75 |
| `shownAnyway` | on or off; not in a backup | off | R65 |
| `defaultCurrency` | ISO code | BDT | R63 |
| `monthPlan` | "spend" and the most to use each month in paisa, then each part kept for a category as id=paisa; the rest is your own spending; "since=" and the day it began, when that was partway into a month. An older one says "save" and how much; empty until you say | spend 2000000 2=1000000 | R29 |
| `ownWay` | You type everything yourself: no SMS is read, even if Android allows it | true | R1 |
| `ownSince` | When you began that, until your SMS are read | 1798270000000 | R22 |
| `savedMoney` | What you put by, in paisa, and when you said so. What went in and out since is worked out | 4000000 1798270000000 | R22 |
| `saidPay` | The salary you said, in paisa, and its day, when you write everything yourself; dropped once SMS are read | 3000000 5 | R26 |
| `eveningAsks` | "Anything to add today?" at 9 pm. Unset, it's on only when you write everything yourself | unset | R46 |
| `tellAsked` | Home asked about notifications once; not in a backup | true | R46 |
| `tourWaits` | The Home tour is still to come; not in a backup | false | R78 |
| `plans` | The plan from each month on, as "month plan"; "none" is that you took it away | 2026-11 spend 2000000 | R29, R72 |
| `noted` | The one-time notes in To look at that you answered: a smaller salary, a cash withdrawal, two spends that aren't one; which month's report you saw; and that a month's plan is settled | empty | R22, R29, R72 |
| `monthWay` | salary_next, payday or calendar; no fixed day comes with R27 | salary_next | R28 |
| `paydayDay`, `paydayWeekend`, `paydayWeekendBy` | The day of the month; the rule for a Friday or Saturday (the Thursday before or the Sunday after); and where that rule came from: learned (what the office did the last time payday fell on a Friday or Saturday, from the salary SMS), hand, or the starting rule (the Sunday after, until such a month is seen). A rule set by hand isn't replaced by learning *(user decisions, 21 Dec; my call on the last part)* | 25, Thursday before, learned (the salary came Thu 24 Sep, when the 25th was a Friday) | R26 |
| `salaryMinor`, `salaryCurrency`, `salaryAccountId` | The salary and where it lands | 4500000, BDT, DBBL savings | R26, R42 |
| `nextMoneyOn`, `nextMoneyMinor`, `nextMoneyCurrency` | No fixed day: when money is next expected, and how much if known | empty | R27 |
| `pinHash` | The PIN scrambled one way (a salted, slow hash), never the PIN itself | | R43 |
| `recoveryHash` | The recovery code scrambled the same way; goes off with the PIN, and never into a backup | | R43 |
| `fingerprintUnlock`, `lockAfterSeconds` | The fingerprint is off until you say yes to it, and goes off with the PIN | on, 60 | R43 |
| `wrongPins`, `pinWaitUntil` | Wrong PINs since the last right one, and when the next can be tried: from the 5th on, each costs 30 seconds *(my call)* | 5, Sun 20 Dec, 1:30 pm | R43 |
| `backupDaily`, `backupFolder`, `backupGoogleCopy`, `backupPhotos` | The automatic backup's choices; the folder is the one Android gave access to | on, Documents/Taka Kothay, off, off | R62 |
| `backupKey`, `backupOpen` | What the nightly backup needs to lock a file without asking you, never the password; or that you chose to go without one. `07-architecture.md` says how it's protected | | R56, R62 |
| `lastBackupAt`, `lastBackupReminderAt` | | Sun 20 Dec, 12:14 am | R61 |
| `notifyPayment`, `notifyBillDue`, `notifyBudget`, `notifyLoanDue`, `notifyRunningShort`, `notifyWeeklySummary`, `notifyFakeSms`, `notifyBackupReminder` | One switch per type; the weekly summary starts off (Settings mockup) | 7 of 8 on | R46, R58, R59, R61 |
| `smsCaughtUpTo` | When the newest SMS read by the first import or the catch-up arrived. The live listener never moves it (07 section 4), so SMS it missed before then are still read; the catch-up starts a day before it | Sun 20 Dec, 1:30 pm | R4 |
| `firstImportDone`, `setupDone` | | on, on | R2, flow A1 |
| `cameLate` | When the newest money SMS came that only the catch-up found (07 section 4) | empty | Risk 3 |
| `banksOff` | The banks and wallets you turned off, by rule file | empty | R6 |
| `lastForecast` | on track or short, so "You'll run short" comes only when it flips | on track | R46 |
| `morningPassOn` | The last day the morning pass ran for, so a day missed while the phone was off is caught up and a second run sends nothing twice (07 section 6) *(my call)* | 2026-12-20 | R34, R39, R58 |

## Rules that keep the money right

### No duplicates (R11)

Three checks, one after the other:

1. **The same SMS.** Its fingerprint is looked up first. If it's there, the SMS was handled before and nothing happens. That covers the live listener and the catch-up both seeing one SMS, and R11's Check: run the first import twice, and the 94 entries of 25 Nov – 23 Dec stay 94. The catch-up starts a day before `smsCaughtUpTo`, since reading an SMS twice is harmless *(my call)*.
2. **The same transaction from another SMS.** A new entry needs a new account, transaction ID and direction, so the database refuses a second bKash payment with BLK8M2Q7RX. With no transaction ID, a new SMS entry that matches an existing SMS entry on account, amount, direction and type within 10 minutes *(my call: R11 names the time but no window; the type keeps DBBL's Tk 10 charge apart from a transfer of Tk 10)* is the same one, unless both have a balance after and the balances differ *(my call)*. Had DBBL sent Tk 2,000 twice a few minutes apart on Sat 19 Dec, the SMS would say Tk 4,450.00 and then Tk 2,450.00, so both would stay. Entries you add are never matched as duplicates: R11 matches by sender, and two Tk 60 rickshaw fares ten minutes apart are two fares.

3. **A bill paid in a bank's app.** DBBL sends two SMS for it a second apart: the debit, with the account and balance, and the bill, with the biller. A bill SMS and an unpaired debit from the same sender within 2 minutes become one entry, whichever came first: the bill's type, biller, amount and SMS, with the debit's account and balance. The debit may be up to Tk 100 more, and that part is the charge (R17). DBBL took Tk 9,000.00 for a Tk 8,950.00 bill: Tk 8,950 to the university and Tk 50 under Fees. A debit joins one bill only, so a second payment of the same amount stays. A bill whose debit never comes goes on the bank's own account when there is one *(my calls, issue #24)*.

A duplicate's SMS is kept under Ignored with the reason duplicate *(my call)*, so a wrong match can be spotted and brought back with "This is a money SMS" (Q5).

### What counts as Spent and In

Each entry has a `countAs`. The parser sets it from the type, and you can change it from the entry (R20, R24, flows E2 to E5).

| Movement | Counts as | Example |
| --- | --- | --- |
| Payment, bill pay, mobile recharge, card purchase (R25) | Spent, in its category | Shwapno Tk 640, Groceries |
| Send money, or a bank transfer that finds no pair | Nothing yet, but its fee: it waits until you say it was spending, family, saved, a loan or your own account *(owner, 23 Dec)*. Home shows it as "Sent to people, not sorted" | 01711•••482 Tk 500, then "A loan I gave" |
| Money to family (R40) | Spent, in Family support, shown on its own line | Ammu Tk 6,000 by Nagad, Fri 11 Dec |
| Any fee (R17) | Spent, under Fees, whatever the entry itself counts as | the cash out's Tk 37 |
| Your salary (R26) | In, shown as Earned | Salary Tk 45,000, Wed 25 Nov |
| Any other money received, named or not | Nothing yet: it waits as "Other money in" until you say you earned it, or it was a loan or something else *(owner, 23 Dec)*. Earned is remembered for a named sender | 01552•••907 Tk 1,000 |
| Cash got (R23) | In: you said so by adding it *(my call)* | |
| Money saved or invested (R68) | Nothing but its fee, on its own line | DPS Tk 3,000 |
| A refund (R68) | Spent, with money coming in: it comes off its category *(owner, 25 Dec)* | Tk 500 back for food: Food is Tk 500 less |
| An investment return (R68) | In, for its profit alone; None when all of it was yours *(owner, 27 Dec)* | Tk 60,000 with Tk 10,000 of profit: Earned Tk 10,000 |
| Received, and "Something else" | None | |
| Cash out, ATM withdrawal (R22) | Transfer into the Cash wallet | Tk 2,000, Fri 18 Dec: the wallet goes up Tk 2,000 |
| Cash in to bKash | Transfer out of the Cash wallet *(my call: it's your own cash going in)*. Marked as not yours, it waits as Other money in and the wallet keeps its cash | |
| Cash spend you add (R23) | Spent, out of the Cash wallet | Rickshaw Tk 60 |
| Cash, not itemised (a count found less) | Spent, on its own line (R22) | Tk 1,320 |
| Cash from elsewhere (a count found more, or setup's cash) | None: the wallet goes up, In doesn't | |
| Between your own accounts (R24), card bill payment (R25) | Transfer | DBBL to bKash Tk 2,000 |
| Add money that finds no pair (a bank that sends no SMS, flow E2) | Transfer, since Add Money comes from a bank or card in your name *(my call)*. The debit's own side too, when its SMS says Add Money *(owner, 26 Dec)* | |
| Loan given or taken, a payment for someone else, and repayments (R37, R38) | Loan | Rafi Tk 500 |
| An account that isn't yours | Nothing | a parent's bank SMS |

For one cycle, over entries on your own accounts that aren't hidden or deleted:

- **Spent** = the amounts of spent entries, less refunds, without what's in Saved or invested, + every fee.
- **In**, on screen **Earned** = the amounts of in entries that you or the salary rule confirmed.
- **Family support** = the spent entries in Family support: inside Spent, on their own line (R40).

Hidden and deleted entries count for nothing anywhere: not in totals, the Cash wallet or the pace, and not as a bill payment, a loan movement or a goal saving *(my call for the last three: R20 and R66 speak of totals)*. An account's balance is the one exception: it comes from the SMS text, which is still true, and so do the SMS entries it adds up when an account's SMS carry no balance (A3): a hidden one still moved the money.

**Pairing your own transfers (R24).** Two kinds pair by themselves. An Add Money and a debit of the same amount from another of your own accounts, within 30 minutes. And a bank transfer out and the same amount received by another own account up to 3 days later, when neither fits anything else *(owner, 23 Dec: transfers between the owner's banks took up to 3 days, and counted as both spent and in)*. When you pick one that got slightly less, both entries keep their SMS's amounts; the pair shows what arrived, and the difference counts as its fee. More than one match, send money, or money to or from a mobile number is asked about; a payment or a debit with a category never joins. Marking one by hand also joins the money another of your banks received or sent, if the amount matches in the same time and it has no category or mark of its own (never from an Add Money's own page), and a pair you take apart stays apart until you mark it again *(my calls, M1.10)*. An edited amount or date can find its other half, an edited name can't; half of a pair can't be edited until Between my own accounts is switched off *(my calls, M1.11)*. On Sat 19 Dec, DBBL savings sent Tk 2,000 at 11:19 am and bKash got Add Money Tk 2,000 at 11:20 am. Both accounts are yours, the amounts match and they're a minute apart, inside 30 minutes, so both entries count as transfer and point at each other through `pairEntryId`. Entries shows them once, and Spent doesn't change (R24 Check). When two debits fit, the closest in time pairs, and each pairs once; the Cash wallet never pairs, since Add Money comes from a bank or card; Entries shows a pair as its debit, "DBBL to bKash Tk 2,000" *(my calls, M1.4)*.

**The Checks:**

- R17: the cash out on Fri 18 Dec puts Tk 2,000 in the wallet and Tk 37 under Fees. Spent goes up by Tk 37 only.
- R25: Tk 10,000 of card purchases (spent) and a Tk 10,000 card bill payment (transfer) make Spent Tk 10,000.
- R38: Tk 2,000 sent and marked as a loan counts as loan, so Spent doesn't change, and the friend owes you Tk 2,000.
- R40: Tk 5,000 sent to a family member shows Tk 5,000 on the Family support line, and Spent includes it, labelled.

### The Cash wallet and "Cash, not itemised" (R22)

The wallet's balance = its own entries (in minus out) + the entries whose `counterAccountId` is the Cash wallet (a cash out adds, a cash in takes away), while they count as a transfer. Only cash outs after the wallet started, from accounts that are yours, go into it. Otherwise six months of old cash outs from the import would become one big "Cash, not itemised" at setup *(my call)*. A count stores what you counted, and one entry for the difference.

From the Add cash mockup: the last count was Tk 140. The cash out on Fri 18 Dec adds Tk 2,000 and the rickshaw on Sat 19 Dec takes Tk 60, so Tk 2,080 should be on you. You count Tk 760 on Sun 20 Dec. `cash_count` keeps 76000 counted and 208000 expected, and an entry "Cash, not itemised" of Tk 1,320 (2,080 − 760) counts as spent in this cycle. The wallet is now Tk 760, as Home shows. Home and Entries include it (redrawn 21 Dec, owner decision): Entries shows 95 entries, Tk 39,960 out and Tk 2,145 today, Home's Spent is Tk 39,960 with a Cash, not itemised line (R22), and the pace is Tk 1,336 a day (Tk 34,730 ÷ 26), leaving about Tk 700 on payday.

Saturday's forgotten Tk 60, added after Sunday's count, makes Tk 1,260 not itemised instead of Tk 1,320. The wallet stays Tk 760 and this example's cash spending stays Tk 1,380 (60 + 60 + 1,260). Left alone, the wallet would say Tk 700 and the Tk 60 would count as spent twice for good. What you say went to a part of the plan while counting is such an entry too, dated just before the count *(owner, 25 Dec)*. Deleting or hiding one works the same way round: without Saturday's rickshaw, Tk 1,380 isn't itemised and Tk 760 is still on you. Cash dated before the wallet started counts in Spent or In but never moves the wallet *(my call, M1.11)*.

R22's Check, with a step it doesn't have, a count: a Tk 5,000 withdrawal puts Tk 5,000 in the wallet and nothing in Spent. Tk 3,200 of cash spends leave Tk 1,800 in the wallet and Tk 3,200 in their categories. You count Tk 0, so Tk 1,800 becomes Cash, not itemised. Spent is Tk 5,000 (3,200 + 1,800), not Tk 8,200, because the withdrawal itself never counted. Until you count, the Tk 1,800 stays in the wallet. As written, R22's Check shows Tk 1,800 as Cash, not itemised without a count; this model meets it only after one, so the Check needs the owner's yes (owner decision 3).

### The balance check (R60)

For each SMS entry with a balance, the app takes the one before it on the same account. The balance must move by this entry's amount plus its fee, together with any entries in between that carry no balance (such as one made by hand from an Unread SMS): down for out, up for in. The check works in the account's currency: what was paid (`paidMinor` when the entry has one, otherwise `amountMinor`) plus `feeMinor`. What's left over is a gap: money that left or came in with no SMS.

These aren't gaps *(my calls, 22 Dec)*:

- SMS sent together in another order. Of those within 10 minutes, the next is the one that goes on from the balance so far.
- A few differences that add up to nothing within a day, such as two SMS that both give the balance after both.
- One with an Unread or dismissed SMS from the same sender in between: its amount isn't known. The DBBL debit on Sat 19 Dec (Tk 2,000, balance Tk 4,450) follows the unread DPS SMS of Wed 16 Dec (Tk 2,000, balance Tk 6,450); without the wait it would show Tk 2,000 as missing.
- One less than a day old, as the SMS may still come.
- Anything on a credit card, whose figure is what you can still spend, or on an account that isn't yours.

A gap never counts as spent by itself *(my call)*. "Add what it was" makes an entry inside it, with no SMS, which can be edited and deleted; deleting it opens the gap again. "Leave it" sets `amountCheck` to confirmed on the entry after the gap.

Gaps are worked out from the entries each time and never stored, so an SMS read late, by the catch-up, closes its gap by itself. One you left stays left.

bKash, Thu 17 to Sun 20 Dec. The balances 5,221.00, 2,985.00, 4,985.00, 4,065.00 and 3,240.00 are the mockups'; 5,022.00, 4,565.00 and 3,880.00 follow from them, as those SMS aren't drawn.

| SMS | Amount read | Fee | Balance after | Balance moved | Result |
| --- | --- | --- | --- | --- | --- |
| Daraz, Thu 4:12 pm | 50.00 | 0.00 | 5,221.00 | 500.00 down, from 5,721.00 | Gap: 450.00 left with no SMS |
| Grameenphone, Fri 10:05 am | 199.00 | 0.00 | 5,022.00 | 199.00 down | Passes |
| Cash out, Fri 5:40 pm | 2,000.00 | 37.00 | 2,985.00 | 2,037.00 down | Passes |
| Add money, Sat 11:20 am | 2,000.00 in | 0.00 | 4,985.00 | 2,000.00 up | Passes |
| Foodpanda, Sat 2:05 pm | 420.00 | 0.00 | 4,565.00 | 420.00 down | Passes |
| Send money, Sat 8:42 pm | 500.00 | 0.00 | 4,065.00 | 500.00 down | Passes |
| Pathao, Sun 9:10 am | 185.00 | 0.00 | 3,880.00 | 185.00 down | Passes |
| Shwapno, Sun 1:30 pm | 640.00 | 0.00 | 3,240.00 | 640.00 down | Passes |

Making a misread amount right in one tap ("Make it Tk 500") comes later *(my call)*. Until then, adding the missing Tk 450 gives the same totals.

### The payday answer's inputs (R29)

*(23 Dec: the owner changed R29 to go by what you earned this month, not by balances. `monthMoney` and `monthAnswer` in the app's `HomeFigures.kt`, with `MonthMoney` in `:core`, are what's built. The table and the late-salary notes below are the first version, kept for the sample month's figures until the mockups follow.)*

Every input is read from the tables when the answer is worked out, so each brings its age with it: Nagad's balance is from Fri 11 Dec, more than 7 days old, so Home says so (R30).

| Term | Where it comes from | R29's Check | Home, Sun 20 Dec |
| --- | --- | --- | --- |
| Balances of your own accounts (R12) | The newest balance of your own wallets and banks with `forSpending` on, not cards, plus entries since (A3) | Tk 12,000 (one figure in the Check) | Tk 8,840: bKash 3,240 + DBBL savings 4,450 + Nagad 1,150 |
| + Cash wallet (R22) | Its entries | | Tk 760 |
| − Bills due before payday (R31, R52) | Due dates from today to the day before payday not paid or skipped, and any late one *(my call; the Plan mockup left late ones out)* | Tk 3,500 | Tk 3,550: Link3 1,050 (Tue 22) + Phone EMI 2,500 (Wed 23) |
| − Loans you must repay before payday (R38) | Borrowed loans due before payday and not settled: taken minus paid back | 0 | 0: Tanvir Bhai's Tk 3,000 is due 5 Jan, after payday |
| − Savings set aside (R36) | Goals with `setAside` on: what this cycle still needs | 0 | 0: neither goal sets aside |
| − Daily costs not added yet (R64) | See "Daily costs" below | 0 | 0 (Office transport would hold back Tk 600) |
| = Free to spend | | Tk 8,500 | Tk 6,050 |
| Days to payday | Today up to the day before payday, from the payday settings; 0 from payday until the salary comes (see "Late salary") | 10 | 4, Sun to Wed |
| Safe per day | Free to spend ÷ days, rounded down to the whole taka *(my call, as Home shows Tk 1,512)* | Tk 850 | Tk 1,512 (6,050 ÷ 4 = 1,512.50) |
| Pace | This cycle's spending so far ÷ its days so far, today included, leaving out the Bills category and any other entry that paid a bill (`bill_payment`), transfers, loans and daily costs *(my call: R29 says "bills"; Home leaves out all of Bills, Tk 5,230, though DESCO's Tk 1,980 and the dish line's Tk 170 aren't bills in Plan)* | Tk 700 | Tk 1,336: Tk 34,730 ÷ 26 days (Tk 39,960 spent less Tk 5,230 of Bills) |
| Left on payday | Free to spend − pace × days, said as "about" to the nearest Tk 50 *(my call: it gives Home's about Tk 700, Can I afford it's about Tk 200 and Tk 2,300, and the Tk 1,150 short)* | Tk 1,500: "On track, about Tk 1,500 left" | Tk 706, shown as about Tk 700 |
| Short around (R29, R51) | Shown only when left on payday is below zero: the first day on which money now, less the pace for each day and each bill, repayment, saving and daily cost on its own day, drops below zero *(my call)* | — (on track) | — (on track) |

- Money owed to you isn't counted until it arrives (R30).
- With Office transport, Home would show Tk 5,450 free and Tk 1,362 a day (5,450 ÷ 4 = 1,362.50).
- Can I afford it? (R51) runs the same numbers with the amount taken off, and saves nothing. Tk 3,000 in R29's Check leaves 1,500 − 3,000 = −1,500: "You'd run short by about Tk 1,500".
- Can I afford it? Tk 3,000 on Sun 20 Dec: Tk 9,600 − 3,000 = 6,600, less Tk 1,336 a day, Link3 on Tue and the EMI on Wed, falls below zero on Wed 23 Dec, short by about Tk 2,300 (Tk 2,294), as the Home, more mockup draws. Tk 500 leaves about Tk 200 (Tk 206).

### Late salary (R50)

Payday is the 25th. 25 Dec is a Friday, and in September, when the 25th was a Friday, the salary came on Thu 24 Sep, so it's expected Thu 24 Dec (R26). The open cycle is the row starting 2026-11-25 with no end.

- **Fri 25 Dec, no salary SMS:** nothing changes in `cycle`. The row stays open, Home says "Salary not arrived yet", and the entries of 24 and 25 Dec belong to it, because they fall after its start and it has no end. R50's Check (payday the 25th, nothing by the 26th) is the same case.
- **The payday answer until the salary comes:** from payday on, days to payday is 0, so there's no safe per day or forecast. On Thu 24 Dec Home says payday is today *(my call)*; from Fri 25 Dec it says "Salary not arrived yet" instead (flow C3, the widget's late state), and the "You'll run short" check (R46) waits for the salary. Free to spend still shows, holding back only what's due today *(my call)*. The next payday in the settings (Mon 25 Jan) isn't used until the salary starts the new cycle.
- **Sun 27 Dec, the salary SMS arrives:** its entry gets `isSalary` 1 (how it's recognised: owner decision 12). The open row gets `endOn` 2026-12-26, and a new row starts 2026-12-27, started by salary. The next payday is Mon 25 Jan 2027.
- **Paid in cash instead:** "Start new cycle" does the same with today's date, started by hand (flow C3).

### Daily costs (R64)

Office transport: Tk 150, Sun to Thu, Add by itself.

- **Set aside:** for each day from today to the day before payday, a running daily cost holds back its amount when the day is one of its weekdays, isn't a day off (your own, or a ticked holiday) and has no entry yet: no `daily_cost_day` row, or a row that says asked, since an asked day hasn't been added (R29). An earlier day of this cycle still waiting (asked, or with no row because the 9 pm job ran late) is held back too until it's answered *(my call)*. On Sun 20 Dec, with payday Thu 24 Dec: Sun, Mon, Tue and Wed, 4 × Tk 150 = Tk 600 (R64 Check).
- **9 pm Sunday:** the entry is made (source daily cost) and the day's row says added. Sunday is no longer held back (Tk 450 for Mon to Wed), and the wallet is Tk 150 lower, so free to spend doesn't move.
- **Ask me each day:** Yes or another amount makes the entry; Not today saves a row with none. A day with no answer waits on Home for a week *(my call)*.
- **An added day you didn't go:** delete its entry. The row stays, so it isn't added again; Restore brings it back (R66).
- **Holidays:** 2027's list has the Eid-ul-Fitr holidays from Mon 8 to Fri 12 Mar, ticked. Mon 8, Tue 9, Wed 10 and Thu 11 Mar get no entry and hold nothing back; Fri 12 isn't an office day anyway (R64 Check). Sun 7 Mar is Shab-e-Qadr, also on the list, so that day is off too.
- **The pace** leaves out entries whose source is daily cost (R29).

### Currencies (R63)

An entry in another currency: `amountMinor` = `paidMinor` × `rate`, moved to the default currency's smallest unit and rounded half up (half of the smallest unit or more goes up) *(my call)*. `:core` keeps its own small table of decimal places for the currencies the app offers (BDT 2, USD 2, JPY 0), taken from ISO 4217 *(my call)*. Java's own list isn't used: on phones it comes from Android's ICU data, which differs from ISO 4217 for a few currencies, so tests on the PC and the phone could disagree.

| Case | Stored | Shown |
| --- | --- | --- |
| A TV for USD 500 at today's rate (R63 Check) | Paid 50000 USD; rate 122.40 on 2026-12-20, fetched; amount 50000 × 122.40 = 6120000 BDT | ৳61,200, "Paid USD 500 at ৳122.40" |
| The same with no connection | The newest rate kept: 121.90 on 2026-12-18; amount 6095000 | ৳60,950, with the rate's date |
| USD 19.99 at 122.40 | 1999 × 122.40 = 244677.6, rounded to 244678 | ৳2,446.78 |
| A bank SMS states the taka it charged (an example: USD 25.00, BDT 3,077.50) | Amount 307750, as the bank says; rate 123.10 (3,077.50 ÷ 25), source bank | ৳3,077.50, "Paid USD 25 at ৳123.10" |

The rate stays on the entry, so later rates never move the entry or past totals.

**Changing the default currency** converts everything once, at that day's rate (R63). Every amount in the default currency is multiplied by it and rounded the same way: entries, bill payments, bills, budgets, goals and their savings, daily costs and their parts, cash counts, the salary in Settings, and the amount expected with no fixed day (`nextMoneyMinor`).

- An amount is always worked out from the rate as stored, so the two agree. When the app turns a rate around, or works a pair out from two fetched rates (07 section 8 fetches them with no currency named), it keeps 10 significant digits (10 digits counted from the first one that isn't zero) *(my call)*.
- Entries keep what was actually paid *(my call)*. One with no paid amount keeps its old amount as the paid amount; one already paid in the new currency takes that amount back.
- Account balances stay in their account's currency, since bKash keeps reporting taka, and are converted at the latest rate when added into totals *(my call)*.

Example: switching to US dollars on a day when a dollar is ৳123.00, taka to dollars is 0.008130081301. Shwapno's ৳640 becomes USD 5.20 (520.33 cents, rounded), paid ৳640. Link3's ৳1,050 a month becomes USD 8.54. The TV becomes USD 500.00, its paid amount, not the USD 497.56 a conversion would give.

### Recently deleted (R66)

R66's Check, with the rickshaw (Tk 60 cash, Sat 19 Dec, 6:15 pm):

| Day | What changes | Cash wallet |
| --- | --- | --- |
| Sun 20 Dec, Delete | `deletedAt` is set. The entry leaves every list and total; Recently deleted shows 60 days left | Tk 60 back in it |
| Sun 3 Jan, Restore | `deletedAt` is cleared. Its `occurredAt` never changed, so it's back in 25 Nov – 23 Dec | Tk 60 lower again |
| Thu 18 Feb 2027, if left alone | The daily job removes the row for good: Sun 20 Dec + 60 days | the Tk 60 stays |

- That's with no cash count since the rickshaw. After Sunday's count of Tk 760 the wallet stays Tk 760 all the while, and that count's Cash, not itemised goes from Tk 1,320 to Tk 1,380, and back on Restore, so Spent is right each time *(my call, M1.11)*.
- Days left = 60 − the days since it was deleted, counted in Dhaka dates: on Sun 3 Jan, 60 − 14 = 46. The Settings mockup agrees: Tea and snacks, deleted Thu 10 Dec, has 50 days left on Sun 20 Dec.
- What can be deleted: entries without an SMS, categories and receiver rules (R66). SMS entries can only be hidden (R20).
- Removing an entry for good takes with it what only describes it: its tags, and the bill payment or goal saving it was. A daily-cost day keeps its answer and loses the link.
- Removing a category for good moves its entries, rules, daily costs and their parts to Other, bills it gave a kind go back to Bills, and removes its budget *(my call)*.
- Delete now does the same at once, after its question.

## Changing the database safely (Q6)

- **Schemas in the repo.** Room writes each version's schema (its tables, columns and indexes) to a JSON file (plain text a person can read) in the repo (`app/schemas/`), so every change shows up in review.
- **A migration for every change.** Each change raises the database version by one and ships a migration: the steps that turn version N into N + 1 without losing a row. Additions (a new table, or a new column with a default) can use Room's automatic migrations. Anything else (renaming, splitting, moving data) is written by hand in SQL, the database's own language.
- **Migration tests.** For each step, a test builds the old version filled with the example data (the Shwapno payment, the rickshaw, the TV, Rafi's loan, Link3 and its payments), runs the migration, and checks that every row is there and the 25 Nov – 23 Dec totals haven't moved. One more test runs every step from the first released version to the newest. They run in the GitHub build, and a failure stops the release.
- **Never the destructive fallback,** Room's option to wipe the database when a migration is missing. The build fails if `fallbackToDestructiveMigration` appears anywhere, checked like Q1's network rule.
- **A copy before upgrading.** On the first open after an update that changes the version, the app copies the database file aside first, together with its `-wal` and `-shm` side files, where SQLite keeps writes not yet moved into the main file *(my call)*. If a migration still fails on a phone, the app says so and stops, instead of starting empty. The same page shows when there's no room for the copy. The copy waits for the fixed update and is deleted after the next good open.
- **Backups carry their version.** An older backup is restored through the same migrations. A backup from a newer version than the app asks you to update the app first *(my call)*.
- Android won't install an older version over a newer one, so the database never has to go backwards.

## What goes into a backup (R48)

One file, locked with a password if you set one (R56): the database and the settings, plus photos if you choose. It opens only in Taka Kothay; to read your data on a computer, use the Excel file (R49). `07-architecture.md` says how the file is locked.

| In | Left out on purpose |
| --- | --- |
| Every table above, with the SMS behind every entry and the Unread SMS | Ignored and fake SMS: codes and scam texts have no place in a file that travels (Settings mockup; fake ones *(my call)*). But a money SMS that makes no entry, because it was another's double or you dismissed it, goes along: left out, it was read again after a restore and counted *(found 23 Dec)* |
| The settings, except those on the right | The exchange-rate cache: rates are fetched again, and every entry keeps its own *(my call)* |
| `smsCaughtUpTo`, so a restored phone reads only the SMS since the backup (flow H3) | The lock (PIN and fingerprint): a forgotten PIN mustn't come back with the data, or flow H4's way out (clear the app and restore) fails *(my call)* |
| Receipt photos, if chosen; never in the Google copy, which stays under Android's 25 MB limit (R62) | `backupFolder` and `backupKey`: they belong to this phone *(my call)* |
| The database version (Q6) | `sync.db`: after a restore the next comparison finds the differences |

- **Size:** two years at the example's pace (about 2,300 entries with their SMS) comes to roughly 1 to 2 MB *(estimate)*, far below the 25 MB limit.
- **After a restore,** the catch-up reads from a day before the backup's `smsCaughtUpTo`, and R11 keeps anything already there from counting twice (flow H3).

## Owner decisions, 21 Dec (were open questions)

The owner accepted every recommendation below on 21 Dec 2026; the tables above already follow them.

1. **Restoring over data you already have** (a prototype gap): replace it, or merge?
   Decided *(owner, 21 Dec)*: replace, after a warning that says how many entries you added by hand since the backup would go; SMS entries come back when SMS are read again (R11).
2. **Cash loans and the Cash wallet** (a prototype gap): does lending Tk 1,000 in cash take it out of the wallet?
   Decided *(owner, 21 Dec)*: yes, and borrowing cash puts it in. The tables above assume so.
3. **Cash nobody counts:** R22's Check expects Tk 1,800 as "Cash, not itemised" with no count, but here cash you didn't log stays in the wallet and in free to spend until a count (Add cash mockup).
   Decided *(owner, 21 Dec)*: keep counting as the only way, add "then count Tk 0" to R22's Check, and treat a count more than 7 days old like a stale balance (R30), as Home's "counted today" already hints.
4. **A bill paid in cash and marked paid by hand:** should it add a cash entry?
   Decided *(owner, 21 Dec)*: yes when the bill is paid from the Cash wallet, so the wallet and Spent stay right; otherwise just mark it, since the SMS brings the entry.
5. **What else can be deleted** (a prototype gap: bills, budgets, goals and people; also event tags and days off)?
   Decided *(owner, 21 Dec)*: all of them, into Recently deleted like the rest. Each table gets a `deletedAt` in one migration.
6. **Fees and Family support:** can they be deleted like any category (R13)?
   Decided *(owner, 21 Dec)*: no, like Other; renaming stays allowed, because Spent's fees and the Family support line rely on them.
   Changed *(owner, 22 Dec)*: no category that came with the app can be deleted; it can be turned off and on again. The same goes for the banks and wallets the app can read.
7. **Days off:** shared by every daily cost, or set for each one?
   Decided *(owner, 21 Dec)*: shared, as Plan draws one Days off page. The tables above assume so.
8. **A moved Eid day** "is fixed by hand" (R64), but how?
   Decided *(owner, 21 Dec)*: untick the gazette's Eid and add the real days as your own days off, so no new screen is needed.
9. **No fixed day:** does a cycle run from one arrival of money to the next, or by calendar month (R28)?
   Decided *(owner, 21 Dec)*: arrival to arrival, so the chart and the forecast cover the same stretch, the brief's reason for payday cycles. `cycle` can store either.
10. **A new sender in an update:** should the app read that sender's past SMS?
    Decided *(owner, 21 Dec)*: yes, the last 6 months, for the new senders only.
11. **Accounts added by hand** (in the Settings mockup, with no requirement):
    Decided *(owner, 21 Dec)*: leave them out of v1. `account` can hold one later (no sender, a typed balance) with no change.
12. **Which credit counts as the salary once payday is set?** R26 says how the pattern is found, not how each month's salary is told apart from a bonus or a refund, and that credit ends the cycle (R50).
    Decided *(owner, 21 Dec)*: a credit to the salary account whose SMS says salary, or whose amount is within 20% of the salary, arriving from 3 days before the expected payday on; anything else is plain In, and a wrong guess is fixed on the entry.
13. **Goal money in an account Home counts:** a transfer marked for a goal (R36) lands in one of your accounts, such as DBBL savings, so once a set-aside goal is saved, Home stops holding it back and free to spend rises by the same amount.
    Decided *(owner, 21 Dec)*: free to spend leaves out what goals have saved by transfer into your own accounts, shown as its own line under How it's worked out.
