# Taka Kothay: Sync and the web app

Status: approved by the owner, 2026-12-28. Goes with 02-requirements.md and 07-architecture.md.

How a person sees the same records on their Android phone and in a browser, without us keeping any of them. This document is for stage 1 only: **the phone sends, the browser shows**. *(my call)* marks a proposal the owner hasn't confirmed.

## 1. What it's for

A person wants to open Taka Kothay on a computer and see what's on their phone, up to date within seconds. The owner doesn't want to hold anyone's data, pay for a server, or make an account a must.

It's for people who want it, not for everyone. Whoever doesn't turn it on gets the app as it is today.

**Goals**

1. A new entry on the phone shows in an open browser in about 1–3 seconds. When the live line is down, usually in under 10. An SMS that comes while the phone has no network goes when the network is back.
2. Records are kept only on the person's phone, in their own Google Drive (locked), and in browsers they signed in.
3. Neither the owner, Google nor Cloudflare can read them from what they store or pass on (section 8 has the one thing to trust).
4. No bill can come by surprise. It's free for a small circle; opening it to everyone probably needs our own domain, about $10 a year (section 4).
5. The figures in the browser are always the phone's own figures.

**Not in stage 1**: adding or changing anything in the browser (stage 2), iPhone SMS (stage 3), receipt photos, the Plan and People pages, two phones on one Google account. Downloading Excel from the browser (R49) comes after the phone has it.

**It has failed if** anyone's amounts or SMS can be read by someone else, the phone's own records are ever changed or lost because of sync, the app gets slower or eats battery with sync off, or the browser shows a different total than the phone.

## 2. Approaches

Decided with the owner, 28 Dec:

| Way | Trade-off | |
| --- | --- | --- |
| Open a backup file in the browser | Free and private, but the file has to be opened again for anything new | No: not "the same data" |
| Our own database with accounts | Easiest to use, but we'd hold everyone's data, and it can cost money | No: the owner won't hold data |
| The person's own Google Drive, plus a live line that keeps nothing | Free, and we hold nothing. Needs a Google sign-in | **Picked** |

Two more choices inside that one, both *(my call)*:

**Who works out the figures.** The money rules are Kotlin and use Java's calendar. The browser could get a second copy of them in TypeScript, which would drift, or share them through Kotlin Multiplatform, which means changing `:core` and every screen that uses its dates. Instead **the phone works out the figures and sends them ready to show**. The browser adds nothing up.

**Who's in charge.** Two equal copies need rules for when both changed. Instead **the phone is the only writer**. In stage 2 the browser will send a request ("add Tk 60, rickshaw"), the phone makes the entry through the same code as today, and sends the result back. So there are no two versions to settle, and the phone's database needs no new IDs. The cost: with the phone off, a change made in the browser waits, marked "Waiting for your phone".

## 3. The parts

```
 Android phone                                              Browser
 +-----------------+      locked change       +------+      +-----------------+
 | database        | ---------(1)-----------> | live | ---> | opens it, shows |
 | figures         |                          | line |      | entry + figures |
 | sync (new)      |                          +------+      |                 |
 +-----------------+                                        |                 |
          |                                                 |                 |
          +--(2)--> the person's own Google Drive <--(3)----+                 |
                    (hidden app folder, all locked)         +-----------------+
```

1. The live line passes a locked change to browsers that are open now, and forgets it.
2. The same locked change is kept in Drive.
3. A browser that opens later, or missed something, reads Drive.

| Part | Where | What it is |
| --- | --- | --- |
| Phone side | `:app`, new package `sync/` | Works out what changed, locks it, sends it. No new library: `HttpURLConnection` and `javax.crypto`, as in `Updates` and `BackupFile` |
| Web app | New folder `web/` | TypeScript, React and Vite *(my call: the owner's other sites use them)* |
| Helper | New folder `web/worker/` | One Cloudflare Worker on the free plan: serves the web app, runs the live line, and finishes the Google sign-in (section 4) |

**The web app is served by Cloudflare, not GitHub Pages.** On GitHub Pages it would share the address `wahidalways.github.io` with the portfolio, and a browser lets every page at one address read the others' stored data. Its own address keeps them apart, and allows the strict headers in section 8. The pages are served as plain files, which are [free and don't count](https://developers.cloudflare.com/workers/static-assets/billing-and-limitations/) towards the helper's daily limit; only the sign-in and the live line do, so the page still opens when the limit is reached.

`web/` isn't part of the Android build, so the APK and F-Droid's build don't change because of it.

## 4. Signing in with Google

- Only one permission is asked: `drive.appdata`, a hidden folder that belongs to this app. The app can't see any other file. Google counts it as [not sensitive](https://developers.google.com/workspace/drive/api/guides/api-specific-auth), so there's no security audit.
- **Our own domain.** Google's pages don't agree with each other. One says [verification isn't mandatory](https://support.google.com/cloud/answer/13463073) for such an app; its [rules](https://developers.google.com/identity/protocols/oauth2/policies) say a public app's name must be verified and its home page must be on a domain we own, and a free `workers.dev` address may not count. Fewer than 100 people the owner knows personally are "personal use" and need neither. The trial settled part of it: on the free address Google let us publish, and a second Gmail could sign in, but its page names the app `takakothay.workers.dev`, not Taka Kothay. So *(my call)*:
  1. **First circle, free:** the owner and people the owner knows, under 100, on the free address.
  2. **Everyone:** after the owner agrees to buy a domain, about $10 a year for a `.com`, price to check on the day. The free `eu.org` names can take a month or more and may never come, so the plan doesn't rest on them. The address is one setting in the app and one in the helper, so moving is a release and a new sign-in, and no records are lost.
- There are two Google projects, as Google's rules ask: one for testing, with the test app's ID, and one for the real app. Google deletes a client nobody used for 6 months, after an email, so the project's Gmail has to be one the owner reads.
- The Google project must be set to **In production**, and Google allows that only with a privacy policy link, so the web app has a privacy page from its first day. In Testing, a sign-in [ends after 7 days](https://support.google.com/cloud/answer/15549945).
- **The phone signs in through its browser.** Google's own Android library is closed source, against F-Droid's rules, and Google no longer supports the two older ways for Android apps (an address of the app's own, and one inside the phone).
  1. The app opens Google's page in the browser, with a one-time check value (PKCE).
  2. Google returns to `https://<our address>/phone` (the browser's own sign-in uses `/back`, so the app never catches it). Android gives that link to the app (App Links). If it doesn't, the page shows a button, **Open Taka Kothay**.
  3. The app sends the one-time code to the helper. The helper adds the project's secret, asks Google, and passes the answer back.
- The browser signs in the same way and with the **same client ID**, so both see the same hidden folder.
- A Google permission lasts about an hour and is renewed through the helper, so nobody signs in every hour. The renewal key stays on the phone, locked by Android Keystore, and in browsers that were told to remember.
- **What the helper sees:** Google permission keys pass through it for a moment. It doesn't store or log them. Even with one, all there is to read is locked files.

If the helper is down, the permission runs out within an hour and sync waits. Nothing is lost; it goes on when the helper is back.

## 5. What's sent

The phone builds records from `entriesNow()`, the same data Home and Entries use, and the same functions that draw them.

| Record | One for each | Holds |
| --- | --- | --- |
| `entry` | Entry that isn't deleted or hidden from the totals | Day, time, amount, currency, fee, kind, which way, how it counts, shown name, category, account, note, events, TrxID, balance after, and its SMS text |
| `month` | Month with entries | Home's and the report's figures for it: came in, expected, spent, sent, saved, left; spent by category, by day, and top receivers |
| `now` | Phone | Left to spend, a day, days left, the "will it last" answer, accounts and balances, how many need a look, the day they were worked out. No record holds a time of its making, or its hash would change each time |
| `names` | Phone | Categories with colours, events, and the accounts that have an entry here |
| `look` | Phone | Language, accent colour, and whether salary, balances or everything is on dots. It doesn't say that something is on Hide or that an account is hidden, as the phone doesn't either (R65, R75) |

- Records are JSON, each with a kind and an ID. Money is whole poisha as text, never a decimal number.
- Amounts for the same thing appear once: the browser shows `month` and `now` as they come and never adds up `entry` records, apart from the count and total of a search, which it labels as such.
- **Never sent:** ignored and fake SMS, one-time codes, deleted entries, entries you hid from the totals, the lock, the PIN, the backup password, receipt photos. (The locked backup file holds what a backup always holds, and only the app opens it.)
- **What the phone hides isn't sent.** The browser has no PIN, so it follows the strictest reading of the phone's own rules *(my call)*:
  - Salary or balances on **Dots**: the browser gets a mark in place of the amount and shows dots, with nothing behind them. On **Hide**: it gets nothing, and the parts of Home and the reports that go on the phone go here too, "Spent so far" in place of "Left to spend" included (R42, R65). SMS text goes through the same cutting the phone uses.
  - A hidden account (R75): its entries go as the phone shows them, with the bank's name and the amount. Its balance and "balance after" don't, and it isn't in the accounts or their total.
  - To see any of it in the browser, choose Show on the phone. Balances are hidden from the start on new installs, so the sync page says this.
  - These rules now sit in the screens (`Veil`, `HomeScreen`, `MyMoney`, `Reports`). They move into plain functions that both the screens and the record builder call. About 30 files ask what's hidden today, and 6 or 7 of them draw what the browser will show. That's the largest change to code that exists, and it comes with tests before anything is sent.
- `now` depends on the day, so the midnight job sends it again. The browser always shows when it was worked out: "From your phone, 10:42 pm".

**Finding what changed.** Next to the database the phone keeps a small table, `sync_sent`: each record's kind, ID and a hash of what was last sent. To sync, it builds all records, compares hashes, and sends only the ones that differ, plus the IDs that are gone. No screen or writer has to remember to report a change, and anything missed once is caught the next time.

`sync_sent` and the waiting change (section 6) are in a database file of their own, so they never go into a backup and a restore needs no special care: the next comparison finds the differences.

## 6. How it travels

**Files in the hidden folder**

| File | Holds |
| --- | --- |
| `key` | The format version, this sync's ID, and the data key, locked with the sync code if there is one (section 7) |
| `backup-<id>` | The app's own backup file, for a lost phone (below) |
| `base-<id>-<g>` | Every record, as of one moment. `g` goes up by one each time |
| `change-<id>-<g>-<n>` | What changed since, numbered 1, 2, 3… |

`<id>` is the sync's ID, so an old phone's files never mix with a new one's. Before it writes a base, deletes anything or turns sync off, a phone checks that `key` still has its own ID. If not, it stops, says why, and touches only files with its own ID.

**Sending**

1. An entry is saved, from an SMS, by hand or by a job. The phone waits half a second for more, so 20 SMS make one change.
2. It builds the change, packs it (gzip), locks it, gives it the next number, and **keeps the locked bytes on the phone** until Drive has them. A retry sends the same bytes under the same number; a double in Drive does no harm.
3. It sends to the live line and to Drive at the same time.
4. When Drive has it, the hashes are updated.

- After 50 changes, or at midnight if there are any, it writes a new base, `g` one higher. Only once Drive has it are the older files deleted. A phone that dies in between leaves a complete older set.
- **When something is deleted or hidden**, or an account is hidden, a new base is written at once, so the earlier version doesn't stay in Drive. Open browsers drop it then; a remembered one that's closed drops it the next time it's online.
- **From an SMS with the app closed:** the SMS receiver saves the entry first, as today. It then plans a WorkManager job that needs a network, and tries at once within the seconds Android still gives it. If that works, the job finds nothing to do. Sync never delays or fails the saving of an entry. On the OnePlus 16 of 18 SMS went at once and 2 went later through the job, one of them after 16 minutes, so the Settings page says that it can be late.
- Nothing stays running (Q4).

**A lost phone.** The records in a base are made for showing: they have no loans, bills, plan or goals, so the app can't be rebuilt from them. So each night something changed, the phone also puts its normal backup file in the hidden folder, without photos, locked with the sync code, or with the data key when there's none. It's the same file as R56's, made and restored by the code that's there. On a new phone, signing in offers **Bring back your records** first. *(owner, 28 Dec)*

**How much it is.** Worked out with made-up entries and the SMS samples, not real data: 5,000 entries with their SMS are about 2 MB, 0.3 MB packed; one entry's change is about 300 bytes. So a new base is cheap, even on mobile data, and several deletions within a minute make one.

**Receiving, in the browser**

1. Open: read the file list, the newest base and its changes, in order. A remembered browser shows what it had right away and reads only what's new.
2. While the page is in front, it's on the live line. A change with the next number is shown at once. If a number is missing, it reads Drive.
3. It also asks Drive for the file list every 30 seconds while the live line is up, and every 3 seconds while it's down. A hidden tab asks nothing, and looks once when it comes back.

A file list costs [100 of the 1,000,000 units a minute](https://developers.google.com/workspace/drive/api/guides/limits) that all users share. So about 5,000 pages can be in front at once with the live line up, and about 500 with it down. When Google says "too many", the page waits longer each time and says it's waiting.

**The live line**

- One room for each sync. The room's name is made from the data key, so only someone who can open the records can find it.
- The phone sends with a plain request; browsers listen over a WebSocket. It passes on at most 64 KB; for a larger change it says only "look in Drive".
- It keeps no messages and writes no log of them. The Cloudflare free plan allows [100,000 requests a day](https://developers.cloudflare.com/durable-objects/platform/pricing/), gives errors past that instead of a bill, and starts again at 6 am in Dhaka. No payment card is added to the account.

## 7. The lock

- **A data key**, 256 random bits, made on the phone, locks every file and message with AES-256-GCM, each with a fresh random nonce. The file's name and the format version are checked with it, so files can't be swapped or renamed.
- **The sync code is a choice, and off at first** *(owner, 31 Dec; on 28 Dec every sync had one)*. The files are locked with the data key either way:
  - **Without a code**, the `key` file holds the data key as it is. Signing in with Google is enough to open the records in a browser or bring them back on a new phone. So whoever gets into the Google account can read them, and so could whoever took over the helper, as Google's permission passes through it. The page says the first of these before the choice, and the privacy page says both.
  - **With a code**, the data key in `key` is locked with it, and all of section 8 holds as written.
  - Turning a code on makes a new data key and deletes the old files, as "A new code" does below. Turning it off asks for the PIN if there is one.
- **The code** is made by the app: 20 letters and digits without look-alikes, in five groups, such as `K7MQ-…`. That's 100 random bits. A password of the person's choice could be as weak as 8 digits, and whoever got the `key` file could try them all in hours; a code this long can't be guessed. It goes through the same steps as a backup password (PBKDF2, 600,000 rounds) and locks the data key. *(owner, 28 Dec)*
- **Forgotten code:** the phone shows it again, after the PIN. The app asks people to keep it somewhere else too, because with both the phone and the code gone, the Drive copy can't be opened by anyone.
- **A new code** makes a new data key, sync ID, base and backup, and deletes the old files. It also ends Google's permission everywhere, so the phone and every browser sign in again. From then on a lost computer gets nothing new and can't touch the Drive copy. What it had already kept can't be called back, and the page says so.
- On the phone the data key is locked by Android Keystore, in a way that works while the phone is locked, as with the nightly backup.
- **Remember this browser** is off at first *(my call)*. Off: everything is gone when the tab closes. On: it stays for 30 days *(my call)*, then asks for the code again. The data key is kept in a form the page can use but not read out, and stored records stay locked with it. Someone who can use that computer's browser can see the records, and the tick says so.

## 8. Security

**The rule under all of it:** whatever comes from outside is data, never an instruction. SMS text, shop names, notes, links, files from Drive and messages on the live line are all "outside". Anyone can send a person an SMS, so its text has to be taken as an attacker's.

| Attack | How it would come | What stops it |
| --- | --- | --- |
| **SQL injection** | A shop name or note such as `'); DROP TABLE entry;--` | The app's database takes values apart from the command (Room's bound values), in what exists and in the new sync tables. Building SQL by joining text is forbidden, and the check fails on it. The helper and the web app have no SQL database at all |
| **The same trick on Drive** | Text slipped into a Drive search | The app never searches by text. It lists its folder and compares names in its own code |
| **Script injection (XSS)**, the most dangerous one here, as the page holds the opened records | An SMS with `<script>` or `<img onerror=…>` in it | React writes text as text; the ways round that (`dangerouslySetInnerHTML`, `innerHTML`, `eval`) are forbidden and checked. If one slips through, the page's headers refuse any script that isn't our own file, and connections to anywhere but us and Google |
| **Links in an SMS** | `javascript:…`, or a scam address | Text from an SMS never becomes a link |
| **Our page inside another site** | Tricked clicks | Headers forbid showing it in a frame |
| **Stealing the sign-in** | Catching Google's answer, or sending a made-up one | PKCE and a random `state` that works once and for 10 minutes; only our two fixed return addresses |
| **Another app calling ours** | A made-up `/phone` link | Without the right `state` it's refused and nothing changes. Everything in a link is checked for length and letters first |
| **False messages on the live line** | Someone finds a room's name | A message that doesn't open with the data key is dropped before it's unpacked or read. Listeners can't send. A room takes 10 listeners and 64 KB a message |
| **Changed, swapped or old files in Drive** | Someone gets into the Google account | They can delete, but not read or forge. A browser never goes back to an older base than it has seen, and every page shows when the phone sent it |
| **A huge file that fills the memory** | A small packed file that unpacks to gigabytes | Only files that open with the key are unpacked, and never past 50 MB |
| **A made-up backup file** | Someone hands over a `.tkb` with commands hidden in its database | Drive's backup needs the data key. Restoring any backup also refuses one with triggers or views in it, which ours never have. That's a small new check, and it helps today's restore too |
| **Guessing the code** | Trying every one, with any number of computers | 100 random bits (section 7) |
| **Reaching someone else's records** | Changing an ID or address in a request | There's no shared store to reach into: each person's files are in their own Drive, behind their own Google sign-in and their own key |
| **Using the helper to reach other places** | An address of the attacker's choice in a request (SSRF) | The helper calls one fixed Google address and takes none from a request |
| **A leaked secret** | A key left in the code or a log | Secrets are only in Cloudflare and in GitHub's own store; GitHub's secret scan blocks a push that holds one; the Google secret alone opens nobody's records |
| **Flooding** | A bot that uses up the day's 100,000 requests | A limit for each internet address. A large enough flood can still stop sync until 6 am. Records stay safe on the phone, the page still opens, and what waited goes out after |
| **A poisoned library** | An npm package that turns bad | As few as possible, exact versions, install scripts off, GitHub's warnings on, and none loaded from another site |
| **A fake copy of our page** | A look-alike address that asks for the code | The phone always shows the right address beside the code, and says never to type it anywhere else |

**Attackers with AI.** AI lets one person do what took a team: read all of our code for holes in minutes, try thousands of odd inputs, and write a perfect scam message in Bangla. It doesn't break the lock itself: AES-256 and a 100-bit code don't get easier to guess. So:

- **The code is open, and we count on attackers having read it.** Nothing may be safe only because it's hidden. The secrets are each person's own code and keys, never how the app works.
- **We look first, with the same tools.** Every pull request that touches `sync/` or `web/` gets an AI security review and GitHub's code scan (CodeQL, free for public repositories). Before a release, a separate AI session gets the code and one task: break in. A person reads what it finds.
- **Machines try odd inputs on ours too.** A fuzz test sends thousands of random and broken SMS, files, links and messages through the readers. None may crash, hang or change a record.
- **Little to attack.** Three helper routes, one Google permission, no accounts of ours, no store of everyone's data. Breaking into the helper doesn't open anyone's records.
- **Quick repairs.** The app already tells people about a new version once a day. The page updates itself. The stop switch below covers the time between.
- **Scams aimed at people.** The app and the page never ask for a bKash PIN, a bank password or an SMS code, and say so on the sign-in page. The sync code is typed only at the one address the phone shows.
- **No AI inside the app or the helper**, so nobody can talk one into giving records away. The AI that helps write the code reads SMS samples, issues and outside pull requests as data, not as orders, and nothing from outside is merged or released without the owner.

**Headers on every page:** `default-src 'none'`; scripts, styles, fonts and pictures from ourselves only; connections to ourselves, `www.googleapis.com` and nothing more; no frames, no forms sent elsewhere, `require-trusted-types-for 'script'` where the browser knows it; HTTPS only; no address passed on to other sites. No ads, no analytics.

**The helper** checks each request's kind, size and shape before doing anything, answers only our own page and the app, and keeps and logs nothing.

**In stage 2**, a change made in the browser is one of a few fixed requests ("add entry", "change category") with checked values, locked with the data key. The phone checks every value again and makes the change through the same code as a tap in the app. No SQL, table name or command ever comes from the browser.

**If something goes wrong,** the owner can stop everything in a minute by switching the helper off in Cloudflare: no sign-in, no page, no sending, and every phone goes on as before with its records. The Google secret can be changed the same day. The steps go into 11.

**Without a sync code** (section 7) the Google account is the only lock on the Drive files. The rows above on changed files, the backup file and guessing the code then hold only as far as that account is safe.

**What's left.** No list makes an app unbreakable. Three things stay a matter of trust, and the privacy page says so: whoever takes over the owner's GitHub or Cloudflare account could change the page and read what's typed into it, so two-step sign-in there is a must before release; a phone or computer with a virus on it isn't safe with any app; and people have to keep the sync code to themselves.

**Before release:** a security review by someone who didn't write the code, a free scan of the live page (OWASP ZAP), and every line of the table tried as an attack, by hand and by AI. An open "critical" or "high" finding stops the release.

## 9. What people see

**On the phone**, Settings › **See it on a computer** *(name is my call; Bangla to review)*. Turning it on asks for the PIN if there is one.

1. What it does, in three lines: a copy goes to your own Google Drive; we keep nothing; your phone stays in charge.
2. Sign in with Google.
3. **Add a code?**, off at first, with what it means either way. With one, the code to keep somewhere safe.
4. The address to open, with a progress line for the first send.

Afterwards the page shows: the Google account, "Last sent 10:42 pm" or why not, Send now, Add a code or Show my code and New code, and Turn off. **Turn off** deletes the files in Drive, the backup there too, ends Google's permission, and forgets the keys. If the phone is offline then, it says the Drive copy is still there and tries again later.

If the account already has a sync from another phone, the app says so and offers two things: **Bring back your records** (restores the backup, after the usual warning if this phone already has some), or **Start again with this phone**, which warns that the copy in Drive will be deleted. Both need the old code, if there was one, or a clear yes. The other phone finds a new sync ID, stops, and says why.

Sync problems show on this page only; a quiet line on Home appears after 3 days without a send *(my call)*.

**In the browser**: a sign-in page, then three pages in the app's own look, in English and Bangla, light and dark, from a 360-pixel phone to a wide screen:

| Page | Shows |
| --- | --- |
| Home | Left to spend and the answer, this month's figures, categories, accounts, the newest entries |
| Entries | The list by day, month switch, search, and filters for category and account. An entry opens beside the list, like the receipt on the phone, with its SMS |
| Report | A month's report: in and out, categories, each day, top receivers |

- What the phone hides isn't here (section 5). Dots explain it in one line when clicked.
- **Sign out** clears everything this browser kept.
- With no phone set up yet, the page explains how to start on Android and links to the download.

## 10. What changes in our promises

These ship in the same release as sync, in English and Bangla: README, PRIVACY, the store text, About › Your privacy, and 01, 02 (Q1 and section 14), 04, 07 and 08.

- Now: "There is no account and no server."
- Then: "You need no account. If you turn on sync, a locked copy goes to your own Google Drive. A small helper passes it to your browser and can't read or keep it."
- The privacy policy is also on the web app's own address, which Google asks for. It adds: what's asked of Google and why, that Cloudflare and Google see your internet address and when something is sent, that keys pass through the helper, how to delete it all, and that Google user data is used only for sync.
- The network check (Q1) gets one more allowed class, `sync.Online`, which does nothing with sync off.
- If the app goes to Google Play later, its rules let a budgeting app read SMS, but only money SMS may leave the phone. That's already so here (section 5).
- F-Droid may mark the app NonFreeNet, as Drive isn't open source. Sync is optional and the helper's code is in this repo; F-Droid decides.

## 11. Try these first

Five things the documents don't settle. They're tried with throwaway code before anything is built, and the results go in `03-spike-results.md`.

| | Try | Goes on if | Otherwise |
| --- | --- | --- | --- |
| T1 | Publish a Google project with our free Cloudflare address | A Google account with no role in the project can sign in | Try a `pages.dev` address, then ask the owner about the domain now, not later |
| T2 | Sign in from the app through the browser, on the OnePlus | It comes back to the app, and renews after an hour with the app closed | Google's sign-in for devices with a code to type, if its rules allow it; else ask the owner |
| T3 | Same client on phone and browser | The browser sees the phone's file | Stop; the design rests on it |
| T4 | 20 SMS with the app swiped away: screen on, screen off for an hour, battery saver | Most are in Drive within 10 seconds, all by the next app open | Say in the app that it can be late |
| T5 | SMS to browser, timed end to end 20 times, with the live line and without | Half within 3 seconds with it, 10 without | Bring the figures to the owner |

T1–T3 come first: a no there changes the design or the cost.

**Tried 28–31 Dec: yes to all five**, with fewer SMS on the OnePlus than planned. The figures and what wasn't tried are in `03-spike-results.md`, part 3.

**The owner does:** makes the Google Cloud project and the free Cloudflare account (no card in either), turns on two-step sign-in, and gives the secret to Cloudflare directly. It never goes into the repo or the chat.

## 12. Tests

- **Same figures:** the sample month (09) goes through the phone's record builder; the test compares every figure with what Home, Entries and the report show, and `web/` draws its pages from that same file.
- **Same lock:** a shared file of examples that Kotlin locks and the browser code opens, and changed bytes, a wrong code and swapped files that must fail.
- **Never sent:** codes, fake and ignored SMS, deleted and hidden entries, and with Dots, Hide or a hidden account, no hidden amount anywhere in the bytes before they're locked, the SMS text included.
- **A lost phone:** a backup from Drive restored on a clean phone gives the same totals.
- **Sending:** no network, a phone that dies after each step, the same change twice, a missing number, a new base while a browser reads, 50 changes, a restore, a second phone that takes over while the first is offline.
- **Off means off:** with sync off, nothing connects, and saving an SMS takes no longer than today.
- **The helper:** too large, wrong address, a full day's limit.
- **Attacks:** a list of nasty texts (`'); DROP TABLE entry;--`, `<img src=x onerror=…>`, `javascript:`, right-to-left marks, 10,000 letters, broken Unicode) goes in as an SMS, a shop, a note, a category and an event, on the phone and through to the browser. Each must show as plain text, with every table and total as before.
- **Fuzz:** 10,000 random and broken inputs for each reader, from a fixed seed so a failure can be repeated.
- **The build fails** on SQL joined from outside text, on the forbidden page functions, on a missing header, and on a known hole in a library.
- GitHub's check runs the `web/` tests next to `ciCheck`.

## 13. Order of work

1. T1–T5. Done, 31 Dec.
2. Phone: the hiding rules moved out of the screens, then records and comparison, with tests; nothing is sent yet.
3. Phone: lock, Drive, sign-in, the backup copy, the Settings page.
4. Web: sign-in, unlock, Entries, then Home and Report.
5. The live line.
6. Promises (section 10), then a pre-release for the owner to use for a week, then the first circle, then everyone (section 4).

**Later.** Stage 2: adding and changing entries in the browser, as requests to the phone *(confirmed by the owner, 31 Dec)*. Stage 3: iPhone, where there's no Android phone to be in charge. There the browser needs the money rules and the SMS reader itself, so the choice in section 2 comes back then, with its own design.

## 14. Left to the builder

File and class names, the JSON field names, table layout inside the sync database, how records are drawn, wait times between retries, and the exact wording in English. Bangla wording is reviewed by the owner.

## 15. Owner decisions, 28 Dec

1. **The app makes the sync code**; people don't choose a password.
2. **A backup goes to Drive too**, for a lost phone.

**31 Dec:** the sync code became a choice, off at first (section 7); entries can be added and changed in the browser (stage 2); and Excel can be downloaded there too (R49).
