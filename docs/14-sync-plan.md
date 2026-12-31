# Taka Kothay: Sync plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Find out, with throwaway code, whether the design in 13 works on free addresses and on the owner's phone, before any of it is built.

**Architecture:** One Cloudflare Worker serves a test page, finishes Google's sign-in and runs the live line. A small Android test app signs in through the browser, writes to Drive's hidden folder, and sends when an SMS comes. Both use the same Google client.

**Tech stack:** Cloudflare Workers (static assets, one Durable Object with WebSocket hibernation), Wrangler; the existing spike's setup (AGP 8.7.3, Kotlin 2.0.21, Gradle 8.10.2 in `D:\android-build`); Drive REST v3; no other library.

**Spec:** `docs/13-sync-and-web.md`, approved 28 Dec 2026. Trials T1–T5 are its section 11.

Status: draft 1, 2026-12-28. This plan covers step 1 of 13's section 13. The later steps have their own plans (last section), because T1–T3 can change how signing in works or what it costs.

## Global constraints

- The trials stay free: no payment card on Cloudflare or Google. If only a paid way is left, stop and ask the owner.
- Only the scope `https://www.googleapis.com/auth/drive.appdata`.
- No Google Play Services in anything on Android.
- The Google secret is typed by the owner into Wrangler. It's never in a file, the chat, a log or the repo.
- Trial messages hold a number and a time only. No SMS text, sender, amount or name leaves the phone.
- All trial code is in `spike/sync/`, which `.gitignore` keeps out. Only the results in `docs/03-spike-results.md` are committed.
- Git: the repo's own noreply address, no co-author line, never a push to `main`.
- The OnePlus: look at its screen and call state before touching it. The trial app has its own ID, so the real app and its data aren't touched.

## Review focus

What could make a trial say yes when the answer is no:

1. The "stranger" account belongs to the project's owner or a tester, so Google shows no warning. → Task 2 uses an account with no role in the project.
2. The app link works only because the phone already knew the address. → Task 3 checks it on a clean install, and the button on its own.
3. The renewal works only while the app is open or the first hour lasts. → Task 3 renews with the app closed, more than an hour after signing in.
4. An SMS is sent quickly only because the phone is on a charger or the app is still in memory. → Task 4 unplugs and swipes the app away.
5. The times are wrong because the phone's and PC's clocks differ. → Task 5 measures both against the Worker's clock.

---

### Task 1: The helper and the test page

**Files (all new, in `spike/sync/worker/`):**
- `wrangler.jsonc`, `package.json`
- `src/index.ts`: routes and the token step
- `src/room.ts`: the live line
- `public/index.html`, `back.html`, `phone.html`, `page.js`, `.well-known/assetlinks.json`: the test pages
- `check.mjs`: the checks

**Interfaces — produces:**

| Route | Takes | Gives |
| --- | --- | --- |
| `GET /` | | The test page |
| `GET /back` | Google's `code`, `state` | The test page, which finishes a browser sign-in |
| `GET /phone` | Google's `code`, `state` | A page with the button **Open the app**, for when Android doesn't open it itself |
| `GET /.well-known/assetlinks.json` | | The trial app's ID and debug fingerprint |
| `POST /token` | JSON `{code, verifier, to}` with `to` `"back"` or `"phone"`, or `{refresh}` | Google's answer as it came, status included |
| `POST /room/<name>` | Up to 65,536 bytes | 204; every listener gets the same bytes |
| `GET /room/<name>` with `Upgrade: websocket` | | The live line |
| `GET /now` | | The Worker's time in milliseconds, as text |

`<name>` is 32 lower-case hex digits. `GOOGLE_ID` is a plain variable, `GOOGLE_SECRET` a secret.

- [x] **Step 1: Write `check.mjs`**, run as `node check.mjs <address>`, using Node's own `fetch`, `WebSocket` and `assert`:

```js
const room = '0123456789abcdef0123456789abcdef'
// two listeners both get what is sent, byte for byte
assert.deepEqual(await heardByTwo(room, bytes(1000)), [bytes(1000), bytes(1000)])
assert.equal((await post(`/room/${room}`, bytes(65537))).status, 413)
assert.equal((await post('/room/short', bytes(1))).status, 404)
assert.equal((await post('/token', '{}')).status, 400)
assert.equal((await post('/token', JSON.stringify({ code: 'x', verifier: 'y', to: 'https://evil.example' }))).status, 400)
// another site's page may not use it
assert.equal((await post('/token', JSON.stringify({ refresh: 'x' }), { Origin: 'https://evil.example' })).status, 403)
// a listener that comes later hears nothing old
assert.equal(await heardAfterwards(room, 1000), 0)
assert.ok(Math.abs(Number(await text('/now')) - Date.now()) < 60_000)
```

- [x] **Step 2: Write the Worker** until `npx wrangler dev`, then `node check.mjs http://localhost:8787` prints `ok`.
  - `Room` extends `DurableObject`, registered under `new_sqlite_classes`. It takes sockets with `ctx.acceptWebSocket`, sends with `ctx.getWebSockets()`, and writes nothing to storage.
  - `/token` posts to `https://oauth2.googleapis.com/token` with the ID, the secret and the fixed redirect for `to`. A request with no `Origin` is the phone's and is allowed.
  - `"observability": { "enabled": false }`, and no `console.log` anywhere.
  - `assets.run_worker_first` lists only `/token`, `/room/*` and `/now`. All else is plain files (`back.html`, `phone.html`, `.well-known/assetlinks.json`), so the page is free and still opens when the daily limit is reached. The check also asks for `/back?code=x` and the links file, and expects 200.

- [x] **Step 3: The headers** of 13's section 8 go in `public/_headers`. Added to `check.mjs` for `/`, `/back` and `/phone`:

```js
const csp = res.headers.get('content-security-policy')
for (const part of ["default-src 'none'", "script-src 'self'", "frame-ancestors 'none'", "require-trusted-types-for 'script'"]) assert.ok(csp.includes(part))
assert.ok(!/unsafe-(inline|eval)/.test(csp))
// a listener can't send to the others, and the eleventh is refused
assert.equal(await heardFromListener(room), 0)
assert.equal(await openListeners(room, 11), 10)
```

- [x] **Step 4: The test page.** It writes with `textContent` only. A **Sign in** button (code flow, PKCE S256, random `state` checked on return, `access_type=offline`, `prompt=consent`), then **List files**, **Listen**, and a log. The permission stays in memory only.

### Task 2: T1, Google and the free address

- [x] **Step 1: Owner, Cloudflare (about 5 minutes).** Make a free account without a card, turn on two-step sign-in, and pick the `workers.dev` name `takakothay` (or tell what was free). The trial's address becomes `test.takakothay.workers.dev`; `app.` is kept for the real one.
- [x] **Step 2: Owner:** run `npx wrangler login` in `spike/sync/worker` and allow it in the browser.
- [x] **Step 3: Put it online:** `npx wrangler deploy`, then `node check.mjs https://test.takakothay.workers.dev`. Expected: `ok`.
- [x] **Step 4: Owner, Google (about 15 minutes, with the steps open beside it).** With the project's own Gmail, not a work address, because users see it:
  1. In console.cloud.google.com, new project **Taka Kothay test**. No billing. Google asks for separate projects, so the real one is made in plan 3.
  2. Turn on the **Google Drive API**.
  3. Google Auth Platform: External; app name Taka Kothay; home page the address above; scope `drive.appdata` only.
  4. New client, type **Web application**; origin the address; redirects the address with `/back` and with `/phone`.
  5. Send me the client ID, which isn't secret. Run `npx wrangler secret put GOOGLE_SECRET` and paste the secret there.
  6. **Publish app**, so it says In production.
- [x] **Step 5: Sign in on the test page** with a Google account that has no role in the project. Take a picture of each screen.

**Yes when:** publishing is allowed, that account can sign in, and List files answers with an empty list. Note word for word any warning, and what Google says about the address and the name: it tells whether the domain is needed before the first circle or only before everyone (13, section 4).
**If Google refuses the address:** try the same with a free `pages.dev` address. If that's refused too, stop: bring the owner the exact message and that day's price of a domain.

**So far (28 Dec):** `test.takakothay.workers.dev` is online and passes `check.mjs`. **Publish app** stayed off until Branding had a privacy policy link, so the page has a `/privacy`. After publishing, a sign-in gave 3,599 seconds and a renewal key, and List files gave an empty list. That was the project's own Gmail. A second Gmail then gave the same.

**T1: yes.** Free addresses are enough to publish and to sign in. Google's page names the app `takakothay.workers.dev`, not Taka Kothay, because the brand isn't verified. The owner mentioned no warning; there are no pictures.

### Task 3: T2 and T3, the phone signs in and both see one folder

**Files:** `spike/sync/app/`, a copy of the build files of `spike/`, with the app ID `io.github.wahidalways.takakothay.syncspike`; `MainActivity.kt`, `Google.kt`, `SmsReceiver.kt`, `SendWork.kt`.

**Interfaces — produces, in `Google.kt`:**

```kotlin
/** Opens Google's page in the browser. */
fun startSignIn(activity: Activity)
/** From the link's or the button's address. False when the state isn't the one that was sent. */
suspend fun finishSignIn(context: Context, back: Uri): Boolean
/** A permission that still works, renewed when it has under 5 minutes left. Null when signed out. */
suspend fun access(context: Context): String?
suspend fun list(context: Context): List<String>
/** Into the hidden folder, under [name]. */
suspend fun put(context: Context, name: String, bytes: ByteArray)
suspend fun say(room: String, bytes: ByteArray)
```

- [x] **Step 1:** Write the app. The activity has an `https` filter with `autoVerify` for `/phone`, and one for `takakothay-spike://phone`, which the button on the page uses. The renewal key is kept as in `Backups.setPassword`, with a Keystore key that works while the phone is locked. The screen has Sign in, List, Put a file, and a log.
- [x] **Step 2:** Clean install on a fresh virtual phone, `tk-sync` (`mt-spike` has a PIN), then `adb shell pm get-app-links io.github.wahidalways.takakothay.syncspike`. Expected: `verified`.
- [ ] **Step 3:** Sign in on the OnePlus. It returns to the app by itself. Then turn the link off (App info › Open by default) and sign in again with the button.
- [x] **Step 4:** Send a made-up `takakothay-spike://phone?code=x&state=y` over adb. Expected: refused, nothing changes. Again with a used `state`, one older than 10 minutes, a 10,000-letter `code`, and `'); DROP TABLE entry;--` as `state`.
- [x] **Step 5 (T3):** Put `from-phone` on the phone, List in the browser with the same account: it's there. List with another account: it isn't.
- [x] **Step 6:** Swipe the app away. A job set for 70 minutes later renews and puts `after-an-hour`. Carry on with Task 4 meanwhile.

**Yes when:** both ways back work, both sides see the same file, and `after-an-hour` arrives.
**If signing in fails:** try Google's sign-in for devices, with a code to type, and read its rules again. If the rules don't allow it on a phone, stop and ask the owner. **If the browser can't see the file:** stop, as the design rests on it.

**So far (28 Dec), on the virtual phone:** the link is `verified`, signing in comes back to the app by itself, the button works, and every forged link is refused without spoiling a sign-in under way. `from-phone` is in Drive. **T3: yes.** The browser, signed in with the same Gmail, listed the same `from-phone`, 13 bytes, to the millisecond. `after-an-hour` came at 13:46 with the app closed: the job started it, renewed the permission and put the file, 72 minutes after signing in. On the OnePlus (MT2111, Android 14) the link is `verified` and signing in came back by itself. On 31 Dec the browser, signed in with another Gmail, listed 0 files while the phone's account had over 60. Not tried: the button on the OnePlus with the link turned off.

### Task 4: T4, an SMS with the app closed

- [x] **Step 1:** The receiver notes the time, plans the WorkManager job (network needed, tries again by itself), then within `goAsync()` sends `{"n":…,"at":…}` to the room and puts `sms-<n>` in Drive, giving up after 8 seconds. Whichever gets there first writes the row; the job skips what's done. The log has: arrived, in the room, in Drive, by which way.
- [x] **Step 2: On the virtual phone first**, 20 made-up SMS with `adb emu sms send`, app swiped away before each group: 8 with the screen on, 6 after `adb shell dumpsys deviceidle force-idle` and unplugged (`dumpsys battery unplug`), 6 with battery saver. Put both settings back afterwards (`deviceidle unforce`, `battery reset`).
- [ ] **Step 3: On the OnePlus**, the owner sends SMS from another phone, 20 again in the same groups, with the screen off for an hour before the second group. If sending 20 costs too much, 9 will do, and the results say so.
- [ ] **Step 4:** Airplane mode, one SMS seen in the log by sending a made-up one, then network back: it arrives without opening the app.

**Yes when:** most are in Drive within 10 seconds, and all by the next time the app is opened.
**If not:** write down which group is late. The design stays; the app says it can be late.

**So far (28 Dec), on the virtual phone, app closed before each SMS:** 20 of 20 reached the room and Drive through the receiver, none needed the job.

| | Room, middle | Drive, middle | Drive, slowest |
| --- | --- | --- | --- |
| Screen on, 8 | 0.5 s | 3.0 s | 6.3 s |
| Doze, unplugged, 6 | 0.4 s | 2.8 s | 3.1 s |
| Battery saver (Doze still on), 6 | 0.4 s | 3.0 s | 3.3 s |

With no network, one SMS waited, and the job sent it about 5 to 7 seconds after the network came back, without opening the app. Closed with `am kill`, not by swiping.

**On the OnePlus, from 28 Dec 14:36:** sending SMS costs the owner money, so the ones that come anyway are counted for a day instead of 9 or 20 sent ones. The owner counts the inbox, to compare. SMS permission had to be given by hand; adb isn't allowed to. First one, a real SMS at 16:43 with the app closed, screen on and the cable in: live line 0.3 s, Drive 2.5 s, by the receiver. The permission had run out and was renewed by itself. ColorOS ended the app 6 s after the sending was done.

Up to 31 Dec 09:28, the log has 18 SMS (28 Dec 1, 29 Dec 3, 30 Dec 12, 31 Dec 2), and all 18 went to the live line and to Drive. The owner looked at the inbox and said it was right; the count for each day wasn't given.

| | How many | Live line, middle / slowest | Drive, middle / slowest |
| --- | --- | --- | --- |
| At once, by the receiver | 16 | 0.5 s / 1.8 s | 2.8 s / 3.9 s |
| Later, by the job: no address found for the helper | 2 | 59 s and 15.9 min | 62 s and 16 min |

The screen was off for 6 of them, Doze on for 3, battery saver on for 2. The 16 minutes were in Doze at 06:29; the other two in Doze went at once. Whether the phone had no network then or ColorOS held it back isn't known. The phone restarted on 30 Dec at about 22:06, and the next SMS still went by itself.

### Task 5: T5, SMS to browser

- [x] **Step 1:** Phone and page each work out how far their clock is from `/now`: 5 tries, the quickest one counts, half its round trip taken off. The page logs, for each number, the time between the SMS arriving and the row showing.
- [x] **Step 2:** 20 SMS on the virtual phone with the live line on, 20 with it off and the page asking Drive every 3 seconds. Then 10 of the total again on the OnePlus over mobile data.
- [x] **Step 3:** Note the middle value, the slowest, and how many never came.

So far (28 Dec, virtual phone, app closed before each SMS): **yes both ways**. Both ways were timed on the same 20 SMS instead of 20 each, as neither changes the other.

| 20 SMS, to the row in Chrome | Middle | Slowest | Lost |
| --- | --- | --- | --- |
| Live line | 0.35 s | 0.79 s | 0 |
| No live line, asking Drive every 3 s | 6.2 s | 8.7 s | 0 |

Timed from when the app gets the SMS. Waking the closed app comes before that: 0.2 to 0.3 s in the three looked at. The phone's clock was 459 ms behind before and 460 ms after. About 3 s of the Drive time is the phone putting the file there.

**On the OnePlus (31 Dec, mobile data, battery saver on, real SMS): yes both ways**, but with 4 SMS instead of 10, as they were codes the owner asked for one by one. A fifth came before the page was ready; the phone sent that one too.

| 4 SMS, to the row in Chrome | Middle | Slowest | Lost |
| --- | --- | --- | --- |
| Live line | 0.27 s | 0.37 s | 0 |
| No live line, asking Drive every 3 s | 7.2 s | 10.3 s | 0 |

The app was closed before 2 of the 4 and still running for the others. Chrome's tab was hidden the whole time, which can add up to about a second to each wait between asking Drive. The live line worked all the same.

**Yes when:** half are within 3 seconds with the live line and within 10 without, and none is lost.
**If not:** the owner gets the figures and decides.

### Task 6: Write it down and clear up

- [x] **Step 1:** Add "Part 3: sync" to `docs/03-spike-results.md`: a table of T1–T5 with yes or no, the figures, the phone and Android version, and what changes in the design.
- [x] **Step 2:** Correct `docs/13-sync-and-web.md` where a trial said otherwise.
- [ ] **Step 3:** Delete the trial's files from Drive, end the trial's permission in both Google accounts, uninstall the trial app. The test project, the Cloudflare account and the test address stay, for the debug app.
- [x] **Step 4:** Commit 03, 13 and 14 on `sync-design` and open a pull request, "Sync: design and trials".

---

## The plans after this one

Each of them has 13's section 8 as a constraint: its attacks on that part are tests in that plan, not left for the end. CodeQL, secret scanning and the npm rules are turned on with the first code in `web/`.

Each gives something that works and is tested by itself. Each is written when the one before it is done.

| | Plan | Gives | Waits for |
| --- | --- | --- | --- |
| 2 | What may be shown (`15-what-may-be-shown-plan.md`) | The hiding rules move out of the screens into plain functions, then the phone builds the records of 13's section 5 and finds what changed. Nothing is sent. Also the SQL check in the build, and the refusal of a backup with triggers or views. Tests: the sample month's figures match the screens; nothing hidden is in the bytes; the nasty texts of 13's section 12 | Nothing: it can start while the trials wait |
| 2b | Excel (R49) *(owner, 31 Dec)* | An Excel file of a month, of the dates picked or of everything, saved from the backup page, with the same hiding rules | Plan 2 |
| 3 | The phone sends | The real Google project, lock, the sync code as a choice, sign-in, Drive files, backup copy, the Settings page | Trials T1–T4, plan 2 |
| 4 | The browser shows | Sign-in, unlock, Entries, Home, Report, English and Bangla | Plan 3's files |
| 5 | The live line | The real helper, and both ends of it | Plans 3 and 4, trial T5 |
| 6 | Release | Security review, page scan and the attack list of 13's section 8, README, privacy, store text and docs in both languages, then a pre-release the owner uses for a week, then under 100 people the owner knows. Everyone else after the owner's word on a domain | All |
