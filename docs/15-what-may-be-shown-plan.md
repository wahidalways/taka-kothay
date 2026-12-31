# 15. What may be shown: the plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The phone can build every record the browser will get, with nothing in them that the phone hides, and can tell which ones changed. Nothing is sent, and no screen looks different.

**Architecture:** The rules for hiding move out of four screens into plain functions in `ui/Shown.kt`. The screens and a new record builder, `sync/Records.kt`, call the same ones. A small database file of its own, `sync.db`, keeps a hash of each record that was sent, and comparing with it gives what changed.

**Tech Stack:** Kotlin, Room, DataStore, `org.json` (part of Android), JUnit 4 with Robolectric. No new library.

**Spec:** `docs/13-sync-and-web.md`, sections 5, 8 and 12. The rules on hiding are R42, R65, R70, R72 and R75 in `docs/02-requirements.md`.

**Status:** written 31 Dec 2026, waits for the owner's yes. This is plan 2 of the table at the end of `14-sync-plan.md`.

In this plan `A/` is `app/src/main/java/io/github/wahidalways/takakothay/` and `T/` is `app/src/test/java/io/github/wahidalways/takakothay/`.

## Global Constraints

- Nothing is sent. `app/network-allowlist.txt` doesn't change, and nothing in the running app calls the builder yet.
- Every screen, notice and widget looks and works as before.
- "Records are JSON, each with a kind and an ID. Money is whole poisha as text, never a decimal number."
- "Never sent: ignored and fake SMS, one-time codes, deleted entries, entries you hid from the totals, the lock, the PIN, the backup password, receipt photos."
- "The browser has no PIN, so it follows the strictest reading of the phone's own rules."
- A hidden amount is the text `dots` in place of the number. What's on Hide has no key at all.
- "Building SQL by joining text is forbidden, and the check fails on it."
- The app's own database stays at version 22. `sync.db` never goes into a backup.
- Tests use made-up names, numbers and amounts only.
- Commits use the repo's noreply address and have no co-author line. Work is on `sync-records`, never on `main`.

## Review Focus

1. **A hidden salary worked out from what's left:** income, expected and left over must go together, or what's spent gives it away. Pinned in Task 3.
2. **No PIN and "Show anyway" not chosen:** the phone treats balances as hidden even with the switch on Show, and so must the records. Pinned in Task 1.
3. **A bank with one hidden account and one open one:** every SMS from that bank loses its balance, as on the phone. Pinned in Task 3.
4. **The same data built twice, or a day later:** no record may change except `now` and the open month, or every sync would send everything. Pinned in Task 4.
5. **A very long or broken SMS:** cutting it must not hang or crash. Pinned in Task 3.

## Files

| File | Holds |
| --- | --- |
| Create `A/ui/Shown.kt` | What's hidden, as one plain value, and the figures and texts that go by it |
| Create `A/sync/Records.kt` | `Record`, and the builder of all five kinds |
| Create `A/sync/SyncDb.kt` | `sync_sent` in `sync.db`, and what changed |
| Modify `A/ui/HomeScreen.kt`, `Widget.kt`, `MyMoney.kt`, `Parts.kt`, `Reports.kt`, `EntriesScreen.kt` | They call `Shown.kt` in place of their own copy |
| Modify `A/data/Settings.kt`, `AppDb.kt`, `Backups.kt` | The `shown` flow, one query, the refusal |
| Modify `build.gradle.kts` | `sqlCheck` |
| Create `T/SampleData.kt`, `T/ui/ShownTest.kt`, `T/sync/RecordsTest.kt`, `T/sync/HiddenTest.kt`, `T/sync/SyncDbTest.kt` | The sample and the tests |

---

### Task 1: The rules, out of the screens

**Files:** Create `A/ui/Shown.kt`, `T/ui/ShownTest.kt`. Modify `A/data/Settings.kt`, `A/ui/HomeScreen.kt` (the rule at `val pocket = …`), `A/ui/Widget.kt` (`widgetSays`), `A/ui/MyMoney.kt` (the first lines of `MyMoneyScreen`), `A/ui/Parts.kt` (`SmsText`), `A/ui/Reports.kt` (`places` in `Went`), `A/ui/EntriesScreen.kt` (`money` in `EntryRow`).

**Interfaces — produces:**

```kotlin
enum class See { SHOW, DOTS, GONE }

/** What may be shown to someone who hasn't proved it's you. [away] is every hidden account. */
data class Shown(val hides: Set<Secret> = emptySet(), val gone: Set<Secret> = emptySet(), val away: Set<Long> = emptySet()) {
    fun of(secret: Secret?): See   // GONE when in both sets; DOTS when hides.hide(secret); else SHOW. null is DOTS only with ALL
}

/** [unwarned]: no PIN, and "Show anyway" not chosen (R65). It adds BALANCE to hides. */
fun shownOf(hides: Set<Secret>, gone: Set<Secret>, away: Set<Long>, unwarned: Boolean): Shown

/** Left to spend, or null when "Spent so far" takes its place: no plan, or it would tell a hidden salary (R42). */
data class Pocket(val answer: PaydayAnswer, val has: Long, val spent: Long)
fun EntriesData.pocket(today: LocalDate, hides: Set<Secret>): Pocket?

/** My money without the accounts in [away] (R69, R75). [lasts] is null when an account is away. */
data class MoneyNow(val held: List<Held>, val cash: Long, val total: Long, val lasts: Long?)
fun EntriesData.moneyNow(away: Set<Long>, today: LocalDate): MoneyNow

/** The amount a list shows: minus for spent, your share when it's split. */
val EntryLine.shownMinor: Long

/** An SMS without what's [gone], and with dots for what's in [hides]. */
fun smsShown(body: String, salaryMinor: Long?, hides: Set<Secret>, gone: Set<Secret>): String

/** The three places you went to most, twice or more (R72). */
fun EntriesData.topPlaces(month: YearMonth, name: (EntryLine) -> String?): List<Rank>

// Settings.kt
val shown: Flow<Shown>   // from hides, gone, hiddenAccounts, lock, shownAnyway
```

- [ ] **Step 1: Write `ShownTest`.** Use a `line(...)` helper like the one in `HomeFiguresTest`.

```kotlin
@Test fun `dots, hide and show`() {
    val s = Shown(hides = setOf(Secret.SALARY, Secret.BALANCE), gone = setOf(Secret.BALANCE))
    assertEquals(See.DOTS, s.of(Secret.SALARY)); assertEquals(See.GONE, s.of(Secret.BALANCE)); assertEquals(See.SHOW, s.of(null))
    assertEquals(See.DOTS, Shown(hides = setOf(Secret.ALL)).of(null))
    // Left over from before the switch went back to Show
    assertEquals(See.SHOW, Shown(gone = setOf(Secret.SALARY)).of(Secret.SALARY))
}
@Test fun `R65 with no PIN and no Show anyway, balances are hidden`() =
    assertEquals(See.DOTS, shownOf(emptySet(), emptySet(), emptySet(), unwarned = true).of(Secret.BALANCE))
@Test fun `R42 what's left goes when it would tell a hidden salary`() {
    // Tk 45,678 came in, Tk 12,522 spent. A plan to save Tk 10,000 tells it, a limit of Tk 15,000 doesn't
    assertNull(data(save = 10_000).pocket(today, setOf(Secret.SALARY)))
    assertNotNull(data(save = 10_000).pocket(today, emptySet()))
    assertEquals(2_478_00L, data(limit = 15_000).pocket(today, setOf(Secret.SALARY))!!.answer.free.minor)
}
@Test fun `R75 a hidden account isn't in the total, and then nothing says how long it lasts`() {
    // Accounts 1 to 3 hold 3,241.55, 4,452.35 and 1,153.10, and the wallet 760
    assertEquals(9_607_00L, data().moneyNow(emptySet(), today).total)
    val m = data().moneyNow(setOf(2L), today)
    assertEquals(5_154_65L, m.total); assertNull(m.lasts); assertEquals(listOf(1L, 3L), m.held.map { it.account.id }.sorted())
}
@Test fun `an SMS loses what's hidden`() {
    val sms = "Cash In Tk 45,678.00 from 01700000000 successful. Balance Tk 50,130.35. TrxID ABC1"
    val dots = smsShown(sms, 45_678_00, setOf(Secret.SALARY, Secret.BALANCE), emptySet())
    assertFalse("45,678" in dots); assertFalse("50,130.35" in dots); assertTrue("TrxID ABC1" in dots)
    val cut = smsShown(sms, null, emptySet(), setOf(Secret.BALANCE))
    assertTrue("45,678.00" in cut); assertFalse("50,130" in cut); assertFalse("••••" in cut)
}
```

- [ ] **Step 2: Run it.** `./gradlew :app:testDebugUnitTest --tests "*ShownTest"`. Expected: it doesn't compile, `Shown` isn't there.
- [ ] **Step 3: Write `Shown.kt`** by moving the code out of the screens, not by writing it again. `smsShown` keeps the order of `SmsText`: what's gone is cut first, then dots. `Settings.shown` calls `shownOf` with `unwarned = lock.pin == null && !shownAnyway`.
- [ ] **Step 4: Let the six screens call it** and delete their own copy. `SmsText` calls `smsShown` twice: with no `hides` for the text a tap shows, and with them for the dots. `MyMoneyScreen` still decides itself what a tap shows. `widgetSays` and `HomeScreen` both use `pocket(…)`.
- [ ] **Step 5: Run all the app's tests.** `./gradlew :app:testDebugUnitTest`. Expected: PASS, and no existing test was changed.
- [ ] **Step 6: Look at it on the virtual phone**, before and after, in English: Home, Entries, an entry's SMS, My money and a report, each with Show, Dots, Hide, a hidden account and Home's eye. Expected: the same pictures.
- [ ] **Step 7: Commit** "The rules for hiding, out of the screens".

### Task 2: The records, with nothing hidden

**Files:** Create `A/sync/Records.kt`, `T/SampleData.kt`, `T/sync/RecordsTest.kt`, `app/src/test/resources/sample-records.json`. Modify `A/data/AppDb.kt`.

**Interfaces — consumes:** everything Task 1 produces. **Produces:**

```kotlin
data class Record(val kind: String, val id: String, val json: String)

/** What the list's query leaves out, for both sides of a pair, under the id of the row the list shows. */
data class EntryDetail(val shownId: Long, val accountId: Long, val trxId: String?, val balanceAfterMinor: Long?, val senderId: String?, val body: String?, val sentAt: Long?)
// MoneyDao: neither hidden nor deleted entries, and only an SMS whose status is 'entry'
suspend fun entryDetails(): List<EntryDetail>

fun EntriesData.records(details: List<EntryDetail>, texts: EntryTexts, shown: Shown, lang: Lang, accent: Accent, today: LocalDate): List<Record>
suspend fun AppContainer.records(words: Context, today: LocalDate): List<Record>   // reads it all; `words` as Widget.kt gets it

// SampleData.kt (test)
val SAMPLE_DAY: LocalDate = LocalDate.of(2026, 12, 20)
suspend fun AppContainer.fillSample()
```

**What each record holds.** A key with nothing to say is left out. Names are in the phone's language, by `EntryTexts`.

| Kind, ID | Keys |
| --- | --- |
| `entry`, entry ID | `at` (epoch ms), `day`, `title`, `small` (`brief` without the fee), `amount` (`shownMinor`), `currency`, `fee`, `type`, `way` (in or out), `counts`, `category` (ID), `account` (ID), `note`, `events` (IDs), `asks` (true when it isn't sorted), `sides`: for each `{trxId, balance, from, sentAt, sms}` |
| `month`, `2026-12` | `from`, `to`, `spent`, `count`, `categories` `[{id, spent}]`, `notItemised`, `days` (spent, one for each day), `report`: `{income, expected, sent, saved, left, top: [{name, spent, count}]}` |
| `now`, `now` | `day`, `spent`, `spentToday`, `looks`, `pocket`: `{left, aDay, days, has, spent, over, shortOn}`, `money`: `{total, lasts, cash, accounts: [{name, balance, at}]}` |
| `names`, `names` | `categories` `[{id, name, key, colour}]`, `accounts` `[{id, name}]`, `events` `[{id, name}]` |
| `look`, `look` | `lang`, `accent`, `salary` and `balance` when they're on dots, `all` when everything is |

*(My calls.)*
- No record has a clock time of its own making in it. The time goes on the change that carries it (plan 3), or every hash would differ each time.
- `names.accounts` has only accounts with an entry that's sent, by the name that entry shows. An account you hid is then in no way marked.
- `look` doesn't say that something is on Hide or that an account is hidden, because the phone doesn't say it either (R65, R75). 13 section 5 is corrected.
- The sample is a small one whose sums can be checked by hand, not 09's 95 entries. 09 section 2 says that its full fixture is still to come.

**The sample.** Written into the app's own database through Room, in calendar months, with a limit of Tk 15,000 as the plan and no parts:

| Day | What |
| --- | --- |
| 1 Nov | Salary Tk 44,321 into DBBL from "Demo Ltd"; Shwapno Tk 3,000, groceries |
| 1 Dec | Salary Tk 45,678 into DBBL from "Demo Ltd" |
| 2 Dec | Send money Tk 6,000 to Ammu, family, sorted |
| 3, 12 Dec | Shwapno Tk 2,350 and Tk 1,400, groceries |
| 5, 9 Dec | KFC Tk 850 and Tk 650, food, bKash |
| 8 Dec | Link3 Tk 1,050, bills |
| 10 Dec | DPS Tk 5,000, category `saved` |
| 11 Dec | Nagad payment Tk 125, food |
| 15 Dec | Tk 2,345 received from a number, not sorted |
| 18 Dec | Cash out Tk 2,000, fee Tk 37 |
| 19 Dec | Rickshaw Tk 60, cash, by hand, transport |
| 20 Dec | Cash count Tk 1,940, as expected |
| Never sent | An entry of Tk 777.77 hidden from the totals, a deleted one of Tk 888.88, an ignored SMS with the code 424242, a fake SMS with Tk 999.99 |

Last balances: bKash Tk 3,241.55, DBBL ••1234 Tk 84,452.35, Nagad Tk 1,153.10. Every entry of a bank or wallet has an SMS with its TrxID and balance.

- [ ] **Step 1: Write `SampleData.kt`** and `RecordsTest`, on `(RuntimeEnvironment.getApplication() as App).container`, which the test fills and closes. `one(kind, id)` finds a record and reads its JSON.

```kotlin
@Test fun `the figures are the ones the screens show`() {
    val m = one("month", "2026-12")
    assertEquals("1252200", m.getString("spent"))          // 6,000 + 2,350 + 1,400 + 850 + 650 + 1,050 + 125 + 37 + 60
    assertEquals("162500", category(m, "food")); assertEquals("375000", category(m, "groceries")); assertEquals("3700", category(m, "fees"))
    assertEquals(31, m.getJSONArray("days").length()); assertEquals("600000", m.getJSONArray("days").getString(1))
    val r = m.getJSONObject("report")
    assertEquals(listOf("4567800", "500000", "3315600"), listOf("income", "saved", "left").map(r::getString))
    assertEquals(listOf("Shwapno", "KFC"), names(r.getJSONArray("top")))
    val p = one("now", "now").getJSONObject("pocket")
    assertEquals(listOf("247800", "20000", "1500000", "1252200"), listOf("left", "aDay", "has", "spent").map(p::getString))
    assertEquals(12, p.getInt("days"))
    assertEquals("9078700", one("now", "now").getJSONObject("money").getString("total"))
}
@Test fun `Home's widget says the same`() = assertTrue("2,478" in data.widgetSays(words("en"), SAMPLE_DAY, emptySet()).spoken)
@Test fun `what's never sent isn't there`() = listOf("77777", "777.77", "88888", "888.88", "424242", "99999", "999.99").forEach { assertFalse(it, has(all(), it)) }
@Test fun `both sides of a pair are under one entry`()     // the test adds a DBBL debit and a bKash add money: one record, two sides
@Test fun `the file for the web is as it was`()            // all records as one JSON array equal sample-records.json
```

- [ ] **Step 2: Run it.** `./gradlew :app:testDebugUnitTest --tests "*RecordsTest"`. Expected: it doesn't compile.
- [ ] **Step 3: Write `entryDetails()` and `Records.kt`.** Use the functions that exist (`totals`, `perDay`, `wentTo`, `looks`, `topPlaces`, `pocket`, `moneyNow`); add no sum of its own. Keys always go in the order of the table, and lists in a fixed order, so the same data gives the same text. `report` uses `monthMoney(month, today)`.
- [ ] **Step 4: Run it again.** Expected: PASS. If a figure differs, find out which side is wrong from the requirement. Don't copy the result into the test. Then write `sample-records.json` from the output and read it through once by eye.
- [ ] **Step 5: Correct the docs** named in "My calls": 13 section 5 and 09 section 2.
- [ ] **Step 6: Commit** "The records the browser will get".

### Task 3: Nothing hidden is in the bytes

**Files:** Modify `A/sync/Records.kt`. Create `T/sync/HiddenTest.kt`.

**Interfaces — consumes:** `Shown`, `records(…)`, `fillSample()`. **Produces:** `records(…)` that follows `shown`.

| Hidden | Dots | Hide |
| --- | --- | --- |
| Salary | `dots` for: the amount and fee of an entry whose `texts.secret(e)` is SALARY; `income`, `expected` and `left` in `report`. No `pocket` when `pocket(…)` is null. The amount in its SMS is dots | The entry stays without `amount` and `fee`. No `report`. No `pocket` when it's null. The amount is cut from its SMS |
| Balances | `money` is only `{total: dots}`, with no accounts and no `lasts`. `balance` is `dots`. The SMS has dots | No `money`, no `balance`. The balance is cut from the SMS |
| An account | — | Its `balance` isn't there, and it isn't in `money.accounts` or the total. No `lasts`. Every SMS from its sender loses the balance |
| Everything (the eye) | Every amount in every record is `dots`. No `days`, `over`, `shortOn`. SMS go through `withoutAmounts` | — |

**What stays as on the phone:** with salary hidden and balances on Show, the balances before and after payday still tell the salary to whoever subtracts them. R42 leaves balances visible, so the records do too. The sync page of plan 3 says so beside the switch.

With balances hidden, the SMS also goes through `withoutAmount(balanceAfterMinor)` *(my call)*: the entry knows its balance, so a wording the cutting doesn't know can't let it through.

- [ ] **Step 1: Write `HiddenTest`.** `bytes(shown)` is all records joined. `ways(minor)` gives each form an amount could take: `4567800`, `45678`, `45,678`, `45,678.00`, `৪৫,৬৭৮` and `৪৫৬৭৮`. `has(text, form)` looks for it as a whole number, with no digit on either side, or a time or a TrxID could hold it by chance. Every test here and the "never sent" one in `RecordsTest` look with `has`.

```kotlin
@Test fun `a hidden salary is nowhere, nor what would give it away`() = listOf(salaryDots, salaryGone).forEach { shown ->
    // The salary, what's left over, the same with the savings off, and money that may be a salary
    listOf(45_678_00L, 33_156_00L, 40_678_00L, 28_156_00L, 2_345_00L, 44_321_00L).flatMap(::ways).forEach { assertFalse(it, has(bytes(shown), it)) }
}
@Test fun `on Hide the report is gone, on Dots it has marks`() {
    assertFalse(month(salaryGone).has("report"))
    assertEquals("dots", month(salaryDots).getJSONObject("report").getString("left"))
    assertEquals("1252200", month(salaryGone).getString("spent"))
}
@Test fun `a plan that tells the salary takes Left to spend away`()   // the sample with "save Tk 10,000": no pocket on Dots or Hide, one on Show
@Test fun `hidden balances are nowhere`()            // every balance in the sample and 90,787, on Dots, on Hide and unwarned. The accounts' names aren't in `now`
@Test fun `a hidden account keeps its entries and loses its balance`() {
    // DBBL ••1234 away, and a second open DBBL ••5678 with Tk 6,543.21
    val b = bytes(Shown(away = setOf(dbbl)))
    assertTrue("4567800" in b); assertFalse("84,452.35" in b); assertFalse("8445235" in b)
    assertEquals("1287786", now(Shown(away = setOf(dbbl))).getJSONObject("money").getString("total"))   // 3,241.55 + 1,153.10 + 6,543.21 + 1,940
    assertTrue(smsFrom("dbbl", Shown(away = setOf(dbbl))).none { "6,543.21" in it })
    assertFalse("away" in b || "hidden" in b)
}
@Test fun `with the eye shut no amount is left`()    // every amount in the sample, in every form
@Test fun `nasty texts stay plain text`()
@Test(timeout = 60_000) fun `10,000 odd SMS never crash it or hang`()
```

The nasty texts are `'); DROP TABLE entry;--`, `<img src=x onerror=alert(1)>`, `javascript:alert(1)`, `\u202Eabc\u202C`, 10,000 letters, and half of an emoji (`"\uD83D"`). Each goes in as an SMS, a shop, a note, a category and an event. The test asserts that the JSON reads back as the same text (`?` for the half emoji), that all tables have the same number of rows after building as before, and that `spent` is still `1252200`.

The odd SMS come from `Random(13)`: letters, Bangla and English digits, commas, dots, `Tk`, `৳`, `Balance`, line breaks and broken characters, 0 to 2,000 long. Each goes through `smsShown` on Dots and on Hide, and into a record that must read back as JSON. Half of them have `Balance Tk 7,654.32` or `Tk 7,654.32` as the salary placed in the middle, with a space on each side; it must be gone after.

- [ ] **Step 2: Run it.** `./gradlew :app:testDebugUnitTest --tests "*HiddenTest"`. Expected: FAIL, the first with `4567800`.
- [ ] **Step 3: Write it.** One function decides for every amount: `fun money(minor: Long, secret: Secret?): String?`, which gives the number, `dots`, or null for no key. No amount goes into a record any other way.
- [ ] **Step 4: Run it, and `RecordsTest`.** Expected: PASS, and `sample-records.json` is unchanged.
- [ ] **Step 5: Commit** "Nothing the phone hides is in a record".

### Task 4: What changed

**Files:** Create `A/sync/SyncDb.kt`, `T/sync/SyncDbTest.kt`, and Room's `app/schemas/…SyncDb/1.json`.

**Interfaces — consumes:** `Record`. **Produces:**

```kotlin
@Entity(tableName = "sync_sent", primaryKeys = ["kind", "id"])
data class SentRow(val kind: String, val id: String, val hash: String)   // SHA-256 of the JSON's UTF-8 bytes, in hex

data class Changes(val new: List<Record>, val gone: List<SentRow>) { val none: Boolean }

abstract class SyncDb : RoomDatabase() {   // version 1
    suspend fun changes(all: List<Record>): Changes
    /** Only once these are really sent. In one transaction. */
    suspend fun sent(changes: Changes)
    companion object { fun open(context: Context, name: String? = "sync.db"): SyncDb }   // null is in memory
}
```

- [ ] **Step 1: Write `SyncDbTest`.**

```kotlin
@Test fun `at first all is new, and then nothing`()              // changes(all).new == all; sent(it); changes(all).none
@Test fun `until it's sent it stays new`()                       // changes twice without sent: the same answer
@Test fun `one changed note sends one entry`()                   // new.map { it.kind to it.id } == listOf("entry" to id)
@Test fun `a changed amount sends the entry, its month and now`()
@Test fun `a deleted or hidden entry is gone`()                  // gone has its id
@Test fun `the next day only now and the open month may differ`() // built for SAMPLE_DAY and the day after: kinds and ids within {now/now, month/2026-12}
@Test fun `built twice from a fresh read, nothing changed`()
@Test fun `turning salary to dots sends every record that had it`() // both salary entries, the unsorted one, both months, look; no other entry
@Test fun `a backup has no trace of it`()                        // the zip has only taka-kothay.db and settings.json, and that database has no sync_sent
```

- [ ] **Step 2: Run it.** `./gradlew :app:testDebugUnitTest --tests "*SyncDbTest"`. Expected: it doesn't compile.
- [ ] **Step 3: Write `SyncDb.kt`.**
- [ ] **Step 4: Run it again.** Expected: PASS.
- [ ] **Step 5: Commit** "The phone knows which records changed".

### Task 5: No joined SQL, and no backup with commands in it

**Files:** Modify `build.gradle.kts`, `A/data/Backups.kt`, `T/data/BackupTest.kt`, `docs/08-data-model.md` (a line on `sync.db`), `docs/10` where `ciCheck` is described.

- [ ] **Step 1: Write the backup test** in `BackupTest`, with a backup made by the app, its database changed, and packed again with the test's own `lock`.

```kotlin
@Test fun `a backup with a trigger or a view is refused, and nothing changes`() = listOf(
    "CREATE TRIGGER t AFTER INSERT ON entry BEGIN DELETE FROM entry; END", "CREATE VIEW v AS SELECT * FROM entry",
).forEach { sql ->
    val e = assertThrows(BackupProblem::class.java) { runBlocking { backups.open(changed(sql), PASSWORD) } }
    assertEquals(BackupProblem.Why.DAMAGED, e.why); assertEquals(before, rows())
}
```

- [ ] **Step 2: Run it.** `./gradlew :app:testDebugUnitTest --tests "*BackupTest"`. Expected: FAIL, nothing is thrown.
- [ ] **Step 3: Refuse it in `Backups.open`**, right after `versionOf`, before `AppDb.open` can run anything in the file: open it read-only and count `sqlite_master` rows with `type IN ('trigger', 'view')`. More than 0, or a file that can't be read, is `DAMAGED`.
- [ ] **Step 4: Run it again.** Expected: PASS, with the older restore tests too.
- [ ] **Step 5: Add `sqlCheck`** beside `migrationCheck` and to `ciCheck`, over `app/src/main`, `core/src/main` and `sms/src/main`. It fails, naming the file and line, on:
  1. a text that starts with `SELECT`, `INSERT`, `UPDATE`, `DELETE`, `REPLACE`, `CREATE`, `DROP`, `ALTER`, `WITH` or `PRAGMA` and has a `$` in it or a `+` after it;
  2. `execSQL`, `rawQuery`, `compileStatement` or `SimpleSQLiteQuery` whose first value isn't a text written there.
- [ ] **Step 6: Run it.** `./gradlew sqlCheck`. Expected: FAIL on `Backups.kt`, the `DELETE FROM sms_message` in `copyDb`. That one joins two constants of ours, so it's safe today. Bind them: `execSQL("… NOT IN (?, ?)", arrayOf(EntryWriter.DUPLICATE, EntryWriter.DISMISSED))`.
- [ ] **Step 7: Run it again**, then plant `db.execSQL("DELETE FROM entry WHERE name = '$name'")` and `db.execSQL(text)` in a file, one after the other. Expected: PASS, then FAIL for each. Take them out.
- [ ] **Step 8: Run everything.** `./gradlew ciCheck`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 9: Commit** "No joined SQL, and no backup with commands in it", and open a pull request, "Sync: what may be shown".

## Left for later

- Calling the builder when something changes, locking and sending: plan 3.
- How long it takes with 5,000 entries on the OnePlus: measured in plan 3, where it first runs on a phone. It runs off the screen's thread either way.
- A limit on how big a backup may unpack to: plan 3, with the 50 MB rule for files from Drive.
- Loans, bills, the plan's parts and goals have no record of their own (13 section 6).
