# 16. The Excel file: the plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** From the Backup page you save your records as an `.xlsx` file, of one month, the dates you pick or everything, to look into on a computer or to give to an AI.

**Architecture:** Every amount and text comes from plan 2's records (`sync/Records.kt`), so what's hidden is worked out in one place and tested once. `sync/Workbook.kt` turns them into sheets, and `data/Xlsx.kt` writes sheets as a file. The page is one row and one sheet on the Backup page.

**Tech Stack:** Kotlin, Compose, `java.util.zip`, JUnit 4 with Robolectric. No new library. On the PC only, Python's `openpyxl` (already there) opens the finished file.

**Spec:** R49 in `docs/02-requirements.md` (Excel, and Before sharing), flow H5 in `docs/05-user-flows.md`, the Excel lines of `docs/07` and `docs/09`. Hiding: R42, R65, R70, R75.

**Status:** approved by the owner on 31 Dec 2026. This is plan 2b of the table in `14-sync-plan.md`. It starts once plan 2 is merged.

In this plan `A/` is `app/src/main/java/io/github/wahidalways/takakothay/` and `T/` is `app/src/test/java/io/github/wahidalways/takakothay/`.

## Global Constraints

- "Which days: one month, the dates you pick, or everything."
- "Sheets: Read me, entries, months, categories, loans, bills and accounts."
- "What's left out at first: SMS text, phone numbers, account numbers and transaction IDs, each with its own switch."
- "It has no password, as an AI couldn't read it then, and the page says so before saving." It also says that only the Taka Kothay file can be restored.
- "The switches start as the app's own settings; the choice applies to that copy only."
- "Text goes in as text: one that begins with `=` never becomes a formula."
- No library, nothing sent, `app/network-allowlist.txt` unchanged. The app never talks to an AI: you give it the file yourself.
- The app's database stays at version 22. Every new text is in English and Bangla.
- Tests use made-up names, numbers and amounts only.
- Commits use the repo's noreply address and have no co-author line. Work is on the branch `excel-file`, never on `main`.

## My calls

1. **A hidden amount is an empty cell,** not dots: dots would make the column text, and sums would fail. *Read me* names the kinds left out (salary, balances).
2. **A hidden account is never mentioned,** neither on the page nor in the file. Its entries stay and its balance is missing, as on the phone (R75).
3. **With the eye shut, the file still has amounts.** A file without any is no use. Saving then asks for your PIN or fingerprint first, as opening the eye does. The same goes for switching off *Leave out salary* or *Leave out balances* when the app hides them.
4. **A phone number becomes "Number 1", "Number 2"** when numbers are left out, the same one all through the file, so an AI can still add up what went to one person.
5. **Months is whole months only.** With dates picked, a month that's only partly in them isn't in it, and *Read me* says so. *Categories* does add up exactly the days picked.
6. **Loans, bills and account balances are as they are today,** whichever days you pick. The sheets' headings say so.
7. **No Share button yet,** only Save: Android's save picker already has Drive and Downloads in it.

## Review Focus

1. **A phone or account number that stays behind** in a title, a note, a person's name, an event or an SMS, also in Bangla digits or as `+880 1700-000000`. Pinned in Task 2.
2. **A hidden salary worked out from the file:** Months' earned, expected and left over must all be empty together. Pinned in Task 2.
3. **Excel says the file is damaged:** a control character, half an emoji or a very long text in a cell. Pinned in Task 1.
4. **The first or last day of the dates picked,** at 12:00 am or 11:59 pm Dhaka time, on a phone set to another time zone. Pinned in Task 2.
5. **Saving fails halfway** (Drive offline, no room): no half file may stay behind, and the app says so. Task 3, by hand.

## Files

| File | Holds |
| --- | --- |
| Create `A/data/Xlsx.kt` | `Cell`, `Sheet`, and `writeXlsx`. Knows nothing of money |
| Create `A/sync/Workbook.kt` | `ExcelChoice`, which days, what's left out, and the seven sheets |
| Create `A/ui/ExcelSheet.kt` | The sheet with the choices, and the saving |
| Modify `A/ui/BackupPage.kt` | One card with one row that opens it |
| Modify `res/values/strings.xml`, `res/values-bn/strings.xml` | The words |
| Create `T/data/XlsxTest.kt`, `T/sync/WorkbookTest.kt` | The tests |

---

## Where this stands, 31 December 2026

Tasks 1 to 3 are built and merged early, so the work can go on from another PC. Still to do, on a new branch:

- **Task 3, Steps 3 and 4:** tried on the virtual phone: a month, two dates, everything, a cancelled picker, turned sideways, and Bangla in light at the largest text. The files opened with `openpyxl`, but no Bangla one from the phone yet. Not seen yet: the PIN, asked on Save with the eye shut or when something the app hides is set to go along.
- **Task 4:** the docs, the review of the whole branch by fresh eyes, then the owner's OnePlus.

What was decided on the way *(my calls)*:

- The switches say what goes in ("Salary" on), not "Leave out salary".
- The PIN is asked once, on Save.
- Categories has no Entries column: fees come from many entries, so a count would mislead.
- Numbers and IDs that no rule read are hidden by how SMS write them. An odd wording can still slip through, and a word with digits after "ref" is hidden too.
- Days in Read me always have their year.

For the next plan, sending to Drive (owner, 31 December): if the person turns it on, every change goes to Drive by itself while the phone is online.

### Task 1: A file Excel opens

**Files:** Create `A/data/Xlsx.kt`, `T/data/XlsxTest.kt`.

**Interfaces — produces:**

```kotlin
sealed interface Cell {
    data class Text(val text: String) : Cell
    data class Amount(val minor: Long) : Cell          // a number with two decimals: 1234567 is 12345.67
    data class Count(val n: Long) : Cell
    data class Day(val day: LocalDate) : Cell          // a real date, shown as 2026-12-31
    data class Time(val time: LocalTime) : Cell        // shown as 13:30
}
/** The first row of [rows] is the heading, unless [plain]. A null cell is empty. */
data class Sheet(val name: String, val rows: List<List<Cell?>>, val plain: Boolean = false)
/** Writes and leaves [to] open. */
fun writeXlsx(sheets: List<Sheet>, to: OutputStream)
```

The parts: `[Content_Types].xml`, `_rels/.rels`, `xl/workbook.xml`, `xl/_rels/workbook.xml.rels`, `xl/styles.xml` and one `xl/worksheets/sheetN.xml` each. A heading row is bold and stays in view while you scroll. Texts are `t="inlineStr"` with `xml:space="preserve"`; a plain sheet's first column is 100 wide and wraps. Amounts are written with `BigDecimal.movePointLeft(2)`, never through a floating number. Day 1 is 1899-12-31, so a day is `ChronoUnit.DAYS.between(LocalDate.of(1899, 12, 30), day)`.

- [x] **Step 1: Write `XlsxTest`.** A helper unzips the bytes and parses each part with Android's `DocumentBuilderFactory`, so a broken part fails every test.

```kotlin
@Test fun `it has the parts a spreadsheet needs, and each is sound XML`()
@Test fun `an amount is a number to the last poisha`()   // 12345.67, -0.05, 90071992547409.93 (past what a floating number holds)
@Test fun `a day and a time are numbers with a style`()  // 2026-12-31 is 46387; 13:30 is 0.5625
@Test fun `text stays text`()                            // "=1+1", "+880", "<b>&\"'", "কোথায়", "  two spaces ", "_x0041_": read back the same, no <f> anywhere
@Test fun `what XML can't hold is taken out`()           // "a\u0000b\u0008c\uD83Dd\uFFFE" reads "abcd"; a whole emoji stays
@Test fun `a text past Excel's limit is cut`()           // 40,000 letters become 32,767, and an emoji on the edge isn't halved
@Test fun `a sheet's name fits`()                        // "a/b:c*[d]?" and 40 letters: no forbidden sign, at most 31, and two alike get their own
```

`_x0041_` is written `_x005F_x0041_`, or Excel reads it as "A".

- [x] **Step 2: Run it.** `./gradlew :app:testDebugUnitTest --tests "*XlsxTest"`. Expected: it doesn't compile.
- [x] **Step 3: Write `Xlsx.kt`.**
- [x] **Step 4: Run it again.** Expected: PASS.
- [x] **Step 5: Commit** "A spreadsheet file, with no library".

### Task 2: What's in it

**Files:** Create `A/sync/Workbook.kt`, `T/sync/WorkbookTest.kt`. Modify both `strings.xml`.

**Interfaces — consumes:** `Cell`, `Sheet`; `EntriesData.records(details, senders, words, shown, accent, today)`, `Shown`, `EntryTexts`, `List<EntryLine>.totals(categories)`; `Sample` in tests. **Produces:**

```kotlin
/** [month] or [from] and [to]; with all three null it's everything. */
data class ExcelChoice(
    val month: YearMonth? = null, val from: LocalDate? = null, val to: LocalDate? = null,
    val salary: Boolean, val balances: Boolean,          // true: left out
    val sms: Boolean = false, val numbers: Boolean = false, val trxIds: Boolean = false,   // true: they go along
)
fun EntriesData.workbook(choice: ExcelChoice, details: List<EntryDetail>, senders: Map<String, Sender>, words: Context, away: Set<Long>, today: LocalDate): List<Sheet>
suspend fun AppContainer.workbook(choice: ExcelChoice, words: Context, today: LocalDate): List<Sheet>
fun excelName(choice: ExcelChoice, today: LocalDate): String
// TakaKothay-2026-12.xlsx, TakaKothay-2026-12-05-to-2026-12-18.xlsx, TakaKothay-all-2026-12-31.xlsx
```

It builds the records with `Shown(hides = left, gone = left, away)`, where `left` holds `SALARY` and `BALANCE` as chosen, and never `ALL`. Every amount is read from a record. Only words come from the `EntryLine` with the same ID.

| Sheet | Columns |
| --- | --- |
| Read me | One column of text, below |
| Entries, oldest first | Date, Time, Month, What, Details, Counts as (`texts.answer`, or "Not sorted yet"), Category, Account, In, Out, Fee, Currency, Events, Note; then Transaction ID and SMS when switched on |
| Months | Month, From, To, Spent, Earned, Saved (in the open month with a deposit still due), Sent and not sorted yet (`sent`), Left over, Entries |
| Categories | Category, Spent: of the days picked |
| Loans | Who, You lent or borrowed, Amount, Back, Still owed, Last moved |
| Bills | Name, Amount, About (when it changes), Every how many months, First due |
| Accounts | Account, Balance, As of |

In and Out hold the amount without a sign, by the record's `way`. An empty sheet is left out of the file.

**Numbers left out** (one function, `masked(text)`, that every text cell goes through, headings aside): a Bangladeshi mobile number, with or without `+88`, spaces or dashes, in either digits, becomes "Number n"; any other run of 8 or more digits, and an account's own ending (`••1234`, and those digits in its SMS), becomes `••••`, but two accounts of one bank stay apart as "Demo Bank" and "Demo Bank 2". **Transaction IDs left out:** the known ID is replaced by `••••` in the SMS and the note too.

**Read me, in the app's language** (`%1$s` is the days, `%2$s` when it was made):

> **Taka Kothay: your money records** / টাকা কোথায়: আপনার টাকার হিসাব
> Days: %1$s. Made on %2$s. / দিন: %1$s। বানানো হয়েছে %2$s।
> This file has no password. Whoever has it can read it. It can't be restored into the app: keep a Taka Kothay backup for that. / এই ফাইলে পাসওয়ার্ড নেই। যার কাছে থাকবে, সে পড়তে পারবে। এটা দিয়ে অ্যাপে হিসাব ফেরত আনা যায় না, তার জন্য টাকা কোথায়-এর ব্যাকআপ রাখুন।
> **How the money is counted** / **টাকা যেভাবে গোনা হয়**
> Spent is what you paid, with fees, minus refunds, and only your own share of what you split. / খরচ মানে আপনি যা দিয়েছেন, চার্জসহ, ফেরত বাদে, আর ভাগ করা খরচে শুধু আপনার ভাগ।
> Money between your own accounts, savings and loans is in Entries but isn't spending. / নিজের এক অ্যাকাউন্ট থেকে আরেকটায় নেওয়া টাকা, জমা আর ধার "লেনদেন" পাতায় আছে, কিন্তু খরচ নয়।
> "Not sorted yet" is in no total. / "এখনো বাছাই হয়নি" কোনো যোগফলে নেই।
> Months has whole months only. Loans, Bills and Accounts are as they were when this file was made. / মাস পাতায় শুধু পুরো মাস আছে। ধার, বিল আর অ্যাকাউন্ট এই ফাইল বানানোর সময়ের।
> Left out, by your choice: … (one line that names what is: salary, balances, SMS, phone and account numbers, transaction IDs) / আপনার ইচ্ছায় বাদ: …
> **Questions to give to an AI** / **এআইকে যা জিজ্ঞেস করতে পারেন**
> 1. Where did most of my money go, and what changed from month to month? / আমার বেশির ভাগ টাকা কোথায় গেছে, আর মাসে মাসে কী বদলেছে?
> 2. Which small expenses come again and again, and what do they add up to in a year? / কোন ছোট খরচ বারবার হয়, আর বছরে তা কত দাঁড়ায়?
> 3. How much went to fees, and how could I pay less? / চার্জে কত গেছে, আর কীভাবে কমানো যায়?
> 4. What can I spend next month if I want to save Tk 5,000? Show the sums. / মাসে ৫,০০০ টাকা জমাতে চাইলে সামনের মাসে কত খরচ করতে পারি? হিসাবটা দেখাও।
> 5. Is anything odd here, like the same payment twice? / অস্বাভাবিক কিছু আছে, যেমন একই পেমেন্ট দুবার?

- [x] **Step 1: Write `WorkbookTest`** on `Sample`, with a helper `text(sheets)` that joins every cell.

```kotlin
@Test fun `December's entries add up to what Home says`()       // Out − In of what counts as spending, plus every Fee == 12,522.00 == Months' Spent == the sum of Categories
@Test fun `only the days picked, from the first minute to the last`()  // entries at 00:00 and 23:59 on both edges in, a minute outside out; with TimeZone.setDefault(America/New_York) the same
@Test fun `a part of a month isn't in Months, and Categories has just those days`()
@Test fun `everything has both months, and nothing hidden or deleted`()  // not "Demo Secret", "Demo Gone", 424242, 999.99
@Test fun `without salary no figure tells it`()                 // HiddenTest's salary amounts, in every form, nowhere; Earned and Left over empty; Spent is there
@Test fun `without balances none is left`()                     // Accounts has names only; with sms = true too
@Test fun `a hidden account has no balance, and Read me doesn't say so`()
@Test fun `SMS, numbers and transaction IDs are there only when switched on`() // each switch by itself, and with sms on the other two still hold in its text
@Test fun `a phone number is Number 1 wherever it comes`()      // "01700000000", "+880 1700-000000", "০১৭০০০০০০০০" in a title, a note, a person's name, an event and an SMS: one name, no digits left
@Test fun `a shop named =1+1 is text`()
@Test fun `it's in Bangla when the app is`()                    // sheet names, headings and Read me; the numbers in cells stay numbers
@Test fun `the file is named for its days`()
```

- [x] **Step 2: Run it.** `./gradlew :app:testDebugUnitTest --tests "*WorkbookTest"`. Expected: it doesn't compile.
- [x] **Step 3: Write `Workbook.kt` and the strings.** Check the Bangla against `docs/06-bangla-glossary.md`, and add new words there.
- [x] **Step 4: Run it again**, with `HiddenTest` and `RecordsTest`. Expected: PASS.
- [x] **Step 5: Commit** "What goes into the Excel file".

### Task 3: Saving it from the Backup page

**Files:** Create `A/ui/ExcelSheet.kt`. Modify `A/ui/BackupPage.kt`, both `strings.xml`.

**Interfaces — consumes:** `AppContainer.workbook`, `writeXlsx`, `excelName`; the page's own parts: `Sheet`, `SheetTitle`, `Chip`, `SwitchRow`, `CyclesSheet`, `DateRangePicker` with `UpToToday`, `MainButton`, `LocalReveal`, `nav.undoable`. **Produces:** `@Composable internal fun ExcelSheet(...)`.

A card under Restore, "To look into it yourself", with one row: **Excel file**, "For a computer, or to ask an AI". It opens:

```
Save as Excel
Which days    [ December ▾ ]  [ Pick dates ]  [ Everything ]
Leave out salary                              ( as the app's )
Leave out balances                            ( as the app's )
SMS text                                      ( off )
Phone and account numbers                     ( off )
Transaction IDs                               ( off )
No password: whoever has this file can read it. An AI
you give it to sees all that's in it. To restore the
app, use a Taka Kothay backup.
                 [ Save ]
```

This month is picked at first. **Save** opens Android's save picker (`CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")`) with `excelName`, writes on `Dispatchers.IO`, and says "Excel file saved" or "The file wasn't saved. Try another place". On any failure the half file is deleted, as `backUp` does. The log gets the error's class name only.

- [x] **Step 1: Build the sheet and the row.** Saving goes through `LocalReveal` when the eye is shut, or a kind the app hides is switched to go along.
- [x] **Step 2: Run** `./gradlew :app:lintDebug :app:assembleDebug`. Expected: BUILD SUCCESSFUL, no missing Bangla.
- [ ] **Step 3: Try it on the virtual phone** `tk-demo`, in English and Bangla, light and dark, at the largest text: each choice of days; a picker that's cancelled; the PIN asked with the eye shut and with salary hidden; turned sideways, the choices stay. Expected: nothing cut off, and a file for each save.
- [ ] **Step 4: Open those files on the PC** with `openpyxl`: every sheet reads, amounts are numbers, days are dates, and the sums are Home's. Take the choices off one by one and look for a number that should be gone.
- [x] **Step 5: Commit** "Your records as an Excel file".

### Task 4: Docs, the check, and the phone

- [ ] **Step 1: Docs.** R49: Excel is built, with calls 1–7 in it. H5: it starts at Settings → Backup. 09: the Excel lines name the tests. 10's M4.3: Excel is done, the PDF isn't. 14's table: 2b is done.
- [ ] **Step 2: Run everything.** `./gradlew ciCheck`. Expected: BUILD SUCCESSFUL, and the APK under 10 MB.
- [ ] **Step 3: One fresh review of the whole branch,** then its fixes, each with a test that failed first.
- [ ] **Step 4: Open a pull request,** "Your records as an Excel file (R49)".
- [ ] **Step 5: On the owner's OnePlus, with their yes:** install it over the old one. The owner saves a month to Drive, opens it in Google Sheets, and gives it to an AI if they like. Expected: it opens with no warning, and Bangla is whole.

## Left for later

- The same file from the browser: with the web app (13), out of the same records.
- The PDF report, and Entries' Download icon (R49, M4.3).
- Saving one by itself every month, and an AI inside the app: advised against for now.
