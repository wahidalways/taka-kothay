# Prototype: what doesn't work yet

**Done 21 Dec (round 3, taps respond):** every page scans 0 dead (`?scan=1`) and 0 missing in Bangla; 136 screens. Shared taps live in mockup.js (switches, radios, chips, segments, dropdowns, the date dialog, the number pad). The list below is the 20 Dec starting point, kept for the record.

## Still open after 21 Dec
- **One drawn page stands for each kind of row:** bKash's page for every account, Foodpanda's sheet for every rule, Groceries for every category, Failed payments for every ignored group, Rafi's rename for every named number. Rafi's ledger entry opens his loan entry (he has no page). The Eid gifts goal opens nothing: only Emergency fund's page is drawn.
- **Made-up example values to check:** Rina Apa 01819•••226 and Kamal 01911•••574 (named numbers); Tanvir Bhai's loan as cash, borrowed Sat 5 Dec; DESCO Tk 1,980 "About" on the 1st; a DPS until Sat 16 Mar 2030; Qurbani Tk 14,000 by 16 May 2027; two transaction IDs and the DBBL transfer and salary SMS.
- **Stand-ins for Android's own screens:** the share sheet (Export), the file picker (Back up now), the browser (Source code, GitHub help) and the camera (Receipt photo) aren't drawn.
- **Docs don't say:** what restoring does to entries made since the backup; how someone picks their bank's SMS when none was read; whether a cash loan changes the Cash wallet; how a budget is removed. "Add an account by hand" has no requirement (kept from the wireframe).
- **Settings review (21 Dec):** the Currency row is now "Main currency", as on its page and in Add cash; the Cash wallet line said "Added by hand", which R22 contradicts, and now says "Cash outs and ATM withdrawals add to it".
- **Open questions from the 21 Dec decisions (docs don't say):** whether a report with entries left out says so on the page; what Hide salary does to a CSV (dots, or the rows left out); whether a screen reader may read a hidden balance aloud (Home's Money now bar label still lists the balances in the mockup); which other things get Delete and so Recently deleted (bills, people, budgets, goals); whether Shab-e-Barat, Shab-e-Qadr, Ashura and Miladunnabi also say "May move a day" (the news report marks only the two Eids; the gazette text wasn't read).
- **Accounts added by hand are out of v1** (owner decision, 21 Dec): Settings › Accounts still draws "Add an account by hand" (state accnew); leave it as a later feature or take the row out when the mockups are next touched.
- **Add a DPS has no "Already paid" field** (21 Dec, 08), so "22nd of 60" can't be worked out for a DPS added mid-way. (The cash count gap is closed: Home, Entries, 06, the widget and the cycle report were redrawn with it on 21 Dec.)
- **Made-up values, 21 Dec round:** the three Recently deleted items (Tea and snacks, Category: Snacks, Lunch); the eleven Link3 transaction IDs in the bill history; Leave, Sun 3 to Tue 5 Jan as the own day off. The 2027 holiday dates come from Prothom Alo's report of the gazette, 5 Nov 2026.
- **Bangla pass (21 Dec):** currency names keep their country (ব্রিটিশ পাউন্ড, আমিরাতের দিরহাম), one wording for Recent, Added by hand and Amount (পরিমাণ); the rest checked consistent with the glossary.

20 Dec 2026. The prototype links every screen that has been drawn. The controls below look tappable but go nowhere: most lead to screens that were never drawn, and the forms are drawn filled in, not live. An automated scan found 196 of them across the 10 pages. The scan may miss a few, like the People list's Cash loan button.

## Missing screens, most asked for first

**Plan**
- The add sheet's Bill and DPS options: a form for each (only Installment is drawn)
- The installment form's fields: name, amount (Fixed / About), due day, reminder, payments, already paid, paid from
- Mark paid, Skip, Add as a bill, Not a bill on the bills list
- Budgets: add a budget, edit one
- Goals: + Goal (a new goal), Edit, Add money saved, the set-aside switch

**People**
- Cash loan: a form for a cash loan both ways, money you lent and money you borrowed ("I took a loan")
- Someone you owe (Tanvir Bhai): their page, like Sumi's
- Record a repayment, Settled, the due date and reminder rows
- Mark someone as family, the named numbers list, Make it a bill / Not now on Family

Fixed today: the People list now scrolls far enough that its last row clears the Cash loan button.

## Next session
Decided 20 Dec: taps respond. Every button opens its own drawn screen and form controls react, but what you type isn't added to the lists (not fully live).

1. Draw the missing screens from the requirements and flows (no new rules), in light, dark and Bangla
2. Wire every control. Forms respond to taps: segments switch, switches toggle, chips select, amounts use the number pad
3. Review each page. Include the Settings review that was cut at 18:00 on 20 Dec, then the app-wide Bangla consistency pass

## Every control that goes nowhere, by page
The screen in brackets is the first one it shows on.


**First open** (32)

- [sms] Reads money SMS only bKash, Nagad, banks and cards. OTPs and
- [sms] Never sends an SMS It can't text anyone or cost you anything
- [sms] Online only for exchange rates Only once you use another cur
- [found] bKash 318
- [found] Dutch-Bangla Bank 132
- [found] Nagad 82
- [accounts] bKash 318 SMS Tk 3,240 today
- [accounts] cb on
- [accounts] DBBL savings ••1234 96 SMS Tk 4,450 19 Dec
- [accounts] Nagad 82 SMS Tk 1,150 11 Dec
- [accounts] DBBL card ••5678 36 SMS, purchases
- [cash] Tk 760 Cash you spend comes out of this. What you don't log
- [cash] Tk 760
- [salary] Thu 24 Sep Tk 45,000
- [salary] Sun 25 Oct Tk 45,000
- [salary] Wed 25 Nov Tk 45,000
- [salary] cb
- [backup] Backup password ••••••••
- [backup] ••••••••
- [backup] Type it again
- [backup] Yes
- [backup] No
- [none] Help add my bank
- [payday] On a fixed day each month Like a salary The 25th On a Friday
- [payday] rb on
- [payday] The 25th
- [payday] No fixed day Pick when money next comes, and how much if you
- [payday] rb
- [payday] Skip for now Use calendar months
- [restore] Backup password •••••• SMS that came after 19 Dec are read a
- [restore] ••••••
- [locked] Forgot PIN?

**Home** (16)

- [track] On track
- [track] How it's worked out
- [track] Bars
- [track] Calendar
- [track] All categories
- [track] sw
- [track] All
- [track] ShwapnoGroceries, 14 payments Tk 5,180
- [track] FoodpandaFood, 21 payments Tk 3,960
- [track] PathaoTransport, 18 rides Tk 2,140
- [track] DESCOBills, prepaid meter Tk 1,980
- [track] Groceriesof Tk 8,000 Tk 650 left
- [track] Transportof Tk 4,500 Tk 560 left
- [track] Shoppingof Tk 5,000 Tk 2,150 left
- [track] (icon or switch)
- [short] Short

**Entries** (23)

- [all] Add money from DBBL 11:20 am, DBBL to bKash, your own money
- [all] Cash out 5:40 pm, bKash to Cash wallet, fee Tk 37 Tk 2,000 T
- [all] Salary 10:02 am, DBBL savings +Tk 45,000
- [all] (icon or switch)
- [filter] Reset
- [select] Shwapno 1:30 pm, bKash, Groceries −Tk 640
- [select] cb on
- [select] Pathao 9:10 am, bKash, Transport −Tk 185
- [select] cb
- [select] 01711•••482 8:42 pm, bKash, not tagged −Tk 500
- [select] Rickshaw 6:15 pm, Cash, Transport −Tk 60
- [select] Foodpanda 2:05 pm, bKash, Food −Tk 420
- [select] Add money from DBBL 11:20 am, DBBL to bKash Tk 2,000 Transfe
- [select] Star Kabab 9:30 pm, DBBL card, Food −Tk 1,150
- [select] Grameenphone 10:05 am, bKash, Mobile recharge −Tk 199
- [look] Make it Tk 500
- [look] Tk 50 is right
- [look] Make an entry
- [look] Dismiss
- [help] Anything to add? (optional) Like "this is my monthly DPS"
- [help] Like "this is my monthly DPS"
- [help] Open GitHub in my browser
- [salhidden] Salary 10:02 am, DBBL savings +Tk ••••

**Entry detail** (19)

- [shop] Event tag Add
- [shop] Note Add
- [shop] Receipt photo Add
- [shop] Shwapno this cycle 14 payments, Tk 5,180 See all
- [shop] (icon or switch)
- [which] rb on
- [which] rb
- [hidden] Category Groceries
- [number] Name this number Add
- [number] Hide this entry
- [loan] Who to? Rafi
- [loan] Rafi
- [loan] Due back (optional) Thu 31 Dec
- [loan] Thu 31 Dec
- [loan] cb on
- [cash] Category Transport
- [cash] Note Mirpur 10 to office
- [usd] Rate Tk 122.40, the rate on 20 Dec Edit
- [usd] Category Shopping

**Add cash** (23)

- [spent] 25 Nov – 23 Dec
- [spent] ib
- [spent] Spent
- [spent] Rickshaw
- [spent] (icon or switch)
- [got] Got
- [got] Tuition, Class 8
- [over] Fish market
- [over] Save Tk 900
- [over] Cash on you now, after paying this Tk 300
- [over] Tk 300
- [count] How much is on you now? Tk 760
- [count] Tk 760
- [currency] Search currencies
- [currency] Indian rupee
- [currency] rb
- [currency] Saudi riyal
- [currency] UAE dirham
- [currency] Malaysian ringgit
- [currency] British pound
- [currency] Euro
- [usd] TV
- [usdoff] Type a rate

**Home, more** (5)

- [yes] (icon or switch)
- [cycles] 25 Nov – 23 Dec
- [cycles] Settings
- [cycles] On track
- [category] sw

**Plan** (29)

- [bills] Mark paid
- [bills] Skip
- [bills] Add as a bill
- [bills] Not a bill
- [bills] (icon or switch)
- [add] Bill
- [add] Installment
- [add] DPS
- [add] Name Phone EMI
- [add] Phone EMI
- [add] Amount Tk 2,500
- [add] Tk 2,500
- [add] Fixed
- [add] About
- [add] Due day 23rd
- [add] 23rd
- [add] Reminder 2 days before
- [add] 2 days before
- [add] Payments 12
- [add] 12
- [add] Already paid 7
- [add] Paid from (optional) DBBL card ••5678
- [add] DBBL card ••5678
- [goal] Edit
- [goal] Set aside before each payday Home would hold back Tk 3,000 u
- [goal] Added by hand Thu 26 Nov Tk 3,000
- [goal] Transfer to DBBL savings Wed 28 Oct, marked for this goal Tk
- [goal] Started with Thu 1 Oct Tk 18,000
- [goal] Add money saved

**People** (20)

- [list] Mark someone as family Money sent to them shows on its own l
- [list] 5 numbers have names Like 01711•••482, Rafi
- [list] (icon or switch)
- [person] You lent Mon 2 Nov, bKash send money Tk 3,000
- [person] Paid back Fri 20 Nov, bKash received −Tk 1,000
- [person] Record a repayment
- [person] Settled
- [person] Due date Sun 15 Nov
- [person] Reminder on the due date
- [person] tg on
- [back] Search
- [back] 01552•••907 6:40 pm, bKash +Tk 1,000
- [family] Make it a bill
- [family] Not now
- [family] Fri 11 Dec Nagad Tk 6,000
- [family] Thu 12 Nov Nagad Tk 6,000
- [family] Sat 10 Oct Nagad Tk 6,000
- [family] Wed 9 Sep Nagad Tk 6,000
- [family] Family
- [empty] Add a cash loan

**Settings** (25)

- [main] (icon or switch)
- [main] Light
- [main] Dark
- [main] System
- [rules] Search
- [payday] Payday to payday Salary Tk 45,000 from DBBL, found from SMS
- [payday] rb on
- [payday] On the 25th
- [payday] Friday or Saturday: the Thursday before, learned from the September salary SMS (user decision 21 Dec: copy what the office did; with no such month, the Sunday after)
- [payday] No fixed day You set when money next comes
- [payday] rb
- [payday] Calendar months 1st to the last day, with no payday answer
- [notify] tg on
- [backup] Back up now
- [backup] Restore
- [ignored] This is a money SMS
- [currency] Search currencies
- [currency] Taka (৳) BDT
- [currency] US dollar USD
- [currency] Euro EUR
- [currency] British pound GBP
- [currency] Indian rupee INR
- [currency] Saudi riyal SAR
- [currency] UAE dirham AED
- [currency] Malaysian ringgit MYR

**Widget and notifications** (4)

- [pay] Food
- [pay] Groceries
- [pay] Shopping
- [warn] Mark paid
