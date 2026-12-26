# Taka Kothay: Release

Status: draft 1, 2026-12-21. Goes with 02-requirements.md.

How a version goes from a tag on GitHub to people's phones: version numbers, the signing key, the release build, GitHub Releases, Obtainium, F-Droid, Google's developer verification, the store text, the privacy page, the release checklist, and what to do when something goes wrong. It's written for the owner and for contributors. `10-build-plan.md` owns the repo, the local build and the checks on every push; `09-test-plan.md` owns the tests, the test phones and each stage's exit checks. This file starts where they stop: a version tag. *(my call)* marks a proposal that no requirement or owner decision settles. Outside facts link to their source, checked on 21 Dec 2026.

The GitHub account is `wahidalways`, the repo `wahidalways/taka-kothay`, and the app's permanent ID `io.github.wahidalways.takakothay` (owner decision 1, 21 Dec).

## 1. From a tag to phones

```
 maintainer pushes tag v1.2.0
              |
              v
 release workflow on GitHub Actions (section 4)
   checks -> release build -> signed with the release key -> checksum
              |
              v
 draft GitHub Release --(owner installs it on the OnePlus, then publishes)--> public, can't be changed
              |
   +----------+-------------------+-------------------------------+
   v                              v                               v
 browser download              Obtainium                       F-Droid
 (updates by hand)             (checks our Releases,           (checks tags daily, builds from
                                installs updates)               source, ships our signed APK
                                                                when its build matches)
```

| Way in | Cost | Updates | SMS permission on Android 15+ | When |
| --- | --- | --- | --- | --- |
| GitHub Releases, APK opened from the browser | Free | By hand: the app never checks for updates itself (Q1) | "Restricted setting" until App info › ⋮ › Allow restricted settings; setup shows the steps (07 §9) | From the first release |
| Obtainium, a free open-source app that installs from GitHub Releases | Free | Automatic | Not restricted, expected; tested in M1 (07 §12) | From the first release |
| F-Droid | Free | Automatic, some days after GitHub | Not restricted, expected (07 §12) | v1.0 (M4); needs 6 months of public development (section 7) |
| Google Play | $25 once | Automatic | Not restricted | Maybe later (section 16) |

When F-Droid ships our own signed APK (section 7), all three free ways carry the same signature, so people can move between them without uninstalling (risk 15). The README's Download section lists them in this order: F-Droid once listed, then Obtainium, then the plain APK.

## 2. Version numbers and changelog

- **versionName** is `MAJOR.MINOR.PATCH`, such as `1.2.0`. The git tag is the same with a `v` in front: `v1.2.0`.
- **versionCode** is the whole number Android compares: an update must have a higher one. It's MAJOR × 10000 + MINOR × 100 + PATCH *(my call)*: 1.2.0 is 10200, 1.2.3 is 10203, 0.1.0 is 100. MINOR and PATCH stay under 100. There's one APK for every phone (07 §10), so no per-processor numbers.
- Both are typed as plain values in `app/build.gradle.kts`, never worked out by code, because F-Droid's update check reads them from that file at each tag ([F-Droid quick start](https://f-droid.org/docs/Submitting_to_F-Droid_Quick_Start_Guide/)).

| Change | Number that goes up *(my call)* | Example |
| --- | --- | --- |
| Fixes, a sender's changed wording, next year's holiday list | PATCH | 1.2.0 → 1.2.1 |
| New features, new banks | MINOR | 1.2.1 → 1.3.0 |
| Something older versions can't read, such as a new backup format | MAJOR | 1.9.0 → 2.0.0 |

- **Before v1.0** *(my call)*: one release per stage, 0.1.0 at M1, 0.2.0 at M2, 0.3.0 at M3 and 1.0.0 at M4 (02 §13), plus 0.x.y fixes, marked Pre-release on GitHub (owner decision 6). The owner's OnePlus runs these signed builds from M1, so the owner's data carries on into 1.0 (Q6). A build from the owner's PC is signed with a different key (Android's debug key) and can't install over them; `10-build-plan.md` gives it its own app ID so both fit on one phone.
- **A tag and a versionCode are used once.** If a draft release fails its checks, the fix goes out under the next PATCH number *(my call)*, because F-Droid and Obtainium may already have seen the tag.
- **Changelog:** `CHANGELOG.md` in English for contributors, newest first. For users, one file per version in English and Bangla: `fastlane/metadata/android/<language>/changelogs/<versionCode>.txt`, at most 500 characters ([F-Droid](https://f-droid.org/docs/All_About_Descriptions_Graphics_and_Screenshots/)). F-Droid shows these files, and the GitHub Release copies them. Plain words: what's new, what's fixed, which banks.

Example, 1.3.0 (`10300.txt`):

> New: City Bank and BRAC Bank SMS are read. After this update, the app reads their SMS from the last 6 months once. Fixed: Nagad's new Send Money wording becomes an entry again.
>
> নতুন: সিটি ব্যাংক আর ব্র্যাক ব্যাংকের এসএমএস এখন পড়তে পারে। আপডেটের পর অ্যাপ এদের গত ৬ মাসের এসএমএস একবার পড়ে নেবে। ঠিক করা হয়েছে: নগদের সেন্ড মানি এসএমএসের নতুন লেখা থেকে আবার লেনদেন হবে।

## 3. The signing key

Every APK is signed. Android installs an update only when it's signed with the same key as the installed app, so one key serves the app's whole life (01 Constraints, Q6). If it's lost, no update can ever install over the app again (risk 14).

**Making it** *(my call on the details)*, once, on the owner's PC, before the first tag (M1, in 10's order of work):

- `keytool` from the JDK in `D:\android-build\jdk17` makes a PKCS12 keystore with one RSA 4096-bit key, valid for 50 years. Android's guide asks for at least 25 ([App signing](https://developer.android.com/studio/publish/app-signing)).
- The certificate's name is `CN=Taka Kothay`, not the owner's name, because anyone can read it from the APK.
- One long random password, made and kept in KeePassXC, a free open-source password manager. PKCS12 uses one password for the store and the key.
- Its SHA-256 fingerprint goes in the README, `SECURITY.md`, every release text and F-Droid's metadata. It never changes, so it's how people check an APK (section 5).

**Where it's kept:**

| Copy | Where | Used for |
| --- | --- | --- |
| Working copy | Secrets of the repo's `release` environment on GitHub: the keystore as base64 text (a few KB; a secret holds up to 48 KB) and its password | Signing in the release workflow, nothing else |
| Backup 1 | An encrypted KeePassXC file holding the keystore and its password, on a USB stick at the owner's home | Restoring |
| Backup 2 | The same file on a second stick kept somewhere else, such as a family member's home | Restoring after a fire or theft |
| Backup 3 | The same encrypted file in the owner's own cloud drive | Restoring when both sticks fail |

- A GitHub secret can be used by a workflow but never read back, so it isn't a backup. It's the working copy, and the three above are the backups *(my call)*.
- The KeePassXC file has its own master password, which the owner knows and also keeps on paper, apart from the sticks.
- Once the backups are made and tested, the keystore leaves the PC's working folders. Nothing signs a release on the PC, which other sessions share (risk 21).
- Once a year *(my call)*: open each backup, check the fingerprint, put it back.
- The owner's GitHub account uses two-factor sign-in. Workflows started from forks' pull requests never receive secrets ([GitHub secrets](https://docs.github.com/en/actions/how-tos/write-workflows/choose-what-workflows-do/use-secrets)).

**Changing the key (rotation).** Android 9 and newer can move an app to a new key in an update (APK Signature Scheme v3): the old key signs a record that hands trust to the new one. Three limits:

- It needs the old key, so it can't help when the key is lost.
- `apksigner` applies the new key on Android 13 and newer by default, and Android advises against rotating on Android 12 and older. Android 8 ignores v3 and keeps checking the old key, so the old key keeps signing for as long as the app supports Android 8 (Q7) ([apksigner](https://developer.android.com/tools/apksigner), [v3](https://source.android.com/docs/security/features/apksigning/v3)).
- F-Droid's `AllowedAPKSigningKeys` takes a single signer ([F-Droid metadata](https://f-droid.org/docs/Build_Metadata_Reference/)), so ask F-Droid first. Google's verification console takes several keys per app ([FAQ](https://developer.android.com/developer-verification/guides/faq)).

So rotation is only for a leak, never planned. **If the key leaks**, someone could sign a fake update that a phone accepts from a downloaded file: rotate, publish a security advisory (section 14), and tell people to install only from our Releases, Obtainium or F-Droid.

**If every copy is lost**, the app starts again under a new app ID: people back up (R48), uninstall, install the new app and restore with their backup password. The backup opens in any install of Taka Kothay (07 §7). The Google copy (R62) doesn't follow to a new app ID.

## 4. The release workflow

`.github/workflows/release.yml` runs when a `v*` tag is pushed. It's separate from the push workflow in `10-build-plan.md` and reuses its checks. Steps *(my call)*:

| # | Step | Stops the release when |
| --- | --- | --- |
| 1 | Read versionName and versionCode from `app/build.gradle.kts` | The tag isn't `v` + versionName, the code breaks the scheme, or it isn't higher than the last release's |
| 2 | The push checks from `10-build-plan.md` on the tagged commit: sample SMS (R6), money rules, migrations (08), lint with missing Bangla fatal (07 §5) | Any fails |
| 3 | Release build, unsigned, from the clean tagged commit, JDK 17 | The build fails |
| 4 | On that APK: only the rates client may go online (Q1, 07 §8), under 10 MB (Q3), no Google dependency-info block (section 7) | Any fails |
| 5 | Sign with `apksigner` from build tools 34, then `apksigner verify --print-certs` | The fingerprint isn't the one written in the repo |
| 6 | SHA-256 of the APK into `SHA256SUMS` | |
| 7 | A draft GitHub Release with the APK, `SHA256SUMS` and the text below | |

- **Why build tools 34 for signing:** F-Droid's docs say APKs signed by `apksigner` 35 and newer can't be checked by its signature-copying tool, which reproducible builds need ([F-Droid](https://f-droid.org/docs/Reproducible_Builds/)). Compiling still uses build tools 36 (07 §11). Recheck at M4.
- **The `release` environment** gives its secrets only to runs for tags matching `v*`, and only after the owner presses Approve, so a stolen token that pushes a tag still gets no signed APK ([GitHub environments](https://docs.github.com/en/actions/reference/workflows-and-actions/deployments-and-environments)). A repository rule lets only maintainers create `v*` tags *(my call)*.
- **Immutable releases** are switched on in the repo settings *(my call)*. Once published, a release's files and tag can't be changed or deleted, and GitHub adds a signed record of the tag, commit and files ([GitHub](https://docs.github.com/en/code-security/supply-chain-security/understanding-your-software-supply-chain/immutable-releases)). That's why the workflow makes a draft: the owner checks it first.

**What a release holds:**

| File | What |
| --- | --- |
| `taka-kothay-1.2.0.apk` | The signed app, one APK for every phone |
| `SHA256SUMS` | The APK's SHA-256 and name on one line, the format `sha256sum -c` reads |

Release text, in this order *(my call)*:

```
What's new
<English changelog>

নতুন কী
<Bangla changelog>

How to install: see Download in the README. Already installed? Install this over it; your data stays.
Signing certificate SHA-256: <fingerprint>
```

## 5. Checking a download

| Who | How |
| --- | --- |
| Everyone | Android checks every update itself: one signed with another key won't install over the app. |
| On the phone, first install | AppVerifier (free, open source) shows an APK's signing fingerprint and compares it with the one copied from our README ([AppVerifier](https://github.com/soupslurpr/AppVerifier)) |
| On a Windows PC | `Get-FileHash .\taka-kothay-1.2.0.apk` in PowerShell, compared with `SHA256SUMS` |
| On Linux or macOS | `sha256sum -c SHA256SUMS`, or `shasum -a 256 -c SHA256SUMS` on a Mac |
| Developers | `apksigner verify --print-certs taka-kothay-1.2.0.apk`; GitHub's release record, as [GitHub](https://docs.github.com/en/code-security/supply-chain-security/understanding-your-software-supply-chain/immutable-releases) describes |

The fingerprint matters more than the checksum. It's the same for every release, and only our key produces it; the checksum only shows that one file arrived whole. The README prints it the way AppVerifier reads it: the app ID on one line, the fingerprint on the next.

## 6. Obtainium

Obtainium (GPL-3.0) installs and updates apps straight from their GitHub Releases ([Obtainium](https://github.com/ImranR98/Obtainium)). It needs nothing beyond what sections 2 and 4 already do:

- one APK per release, so it never asks which file;
- tag = `v` + versionName, so the version it sees on GitHub matches the installed app;
- 0.x pre-releases reach only people who turn on pre-releases in Obtainium.

The README has an "Add to Obtainium" link, `https://apps.obtainium.imranr.dev/redirect.html?r=obtainium://add/https://github.com/wahidalways/taka-kothay`, with Obtainium's own badge ([redirect](https://github.com/ImranR98/apps.obtainium.imranr.dev)).

## 7. F-Droid

### What F-Droid asks

| Rule ([inclusion policy](https://f-droid.org/docs/Inclusion_Policy/)) | Taka Kothay |
| --- | --- |
| A free and open-source licence | GPL-3.0 (Q9); fonts under OFL (07 §11) |
| F-Droid builds it from source with free tools | Gradle, JDK 17, Android SDK; no prebuilt files in the repo |
| No closed-source libraries: Google Play Services, Firebase, Crashlytics, ads, analytics | None (07 §11, "Not used, on purpose") |
| No downloading code without consent | Rule files ship inside the app and are never downloaded (07 §3) |
| Anti-features declared | None expected (below) |
| Developed in public for at least 6 months, unless it has proven users or the author already keeps apps on F-Droid | The clock starts when the repo goes public (owner decision 2) |
| It works and does what its description says | The listing names only what that version has (section 9) |

**Google's dependency-info block.** By default, Android's build adds a block of dependency data, encrypted for Google Play, to the APK's signature area. F-Droid can't check it and its scanner rejects it, so the build file switches it off (`dependenciesInfo`, both switches false; `10-build-plan.md` writes it), and step 4 of the release workflow checks it's gone ([F-Droid forum](https://forum.f-droid.org/t/build-fails-with-found-extra-signing-block/29220)).

**Anti-features** are F-Droid's warning labels ([list](https://f-droid.org/docs/Anti-Features/)):

- **NonFreeNet** is for apps that "promote or depend entirely on a proprietary network service". Frankfurter's server is open source (MIT), anyone can run it, it says it logs no IP addresses or request URLs ([Frankfurter](https://www.frankfurter.dev/docs/)), and the app works without it with a typed rate (R63). Not expected.
- **TetheredNet** is for apps that depend entirely on one hard-to-replace service. Not expected, for the same reason.
- **Tracking**: no analytics, no reports (Q1). Ads, non-free dependencies and non-free assets don't apply; the app shows bank names but no logos (risk 19).

F-Droid's reviewers decide. If they add a label, the listing says why.

### F-Droid ships our own APK (reproducible builds)

Without this, F-Droid signs apps with its own key, and a GitHub install and an F-Droid install can't update each other (risk 15). With it, F-Droid builds our tag from source, copies our signature onto its build, and publishes our APK only if the two match byte for byte; if they don't match, it skips that version and never falls back to its own key ([F-Droid](https://f-droid.org/docs/Reproducible_Builds/)). We aim for this from the first F-Droid release *(my call)*: one signature everywhere, and one key to register with Google (section 8). The cost: a version that doesn't match never reaches F-Droid users, until a later one does.

What keeps the two builds equal, from F-Droid's tips:

- the same JDK, 17, on both;
- built from a clean tree at the tagged commit, so the commit ID that Android's build stores in the APK is the same (step 3 does this);
- no timestamps in the build;
- signed with `apksigner` from build tools 34 (section 4);
- `baseline.prof`, the startup profile from profileinstaller (07 §10), sometimes comes out different on different machines. F-Droid's fallback is to switch the profile step off, which costs startup speed, so measure Q3 before choosing *(my call)*.

If it can't be made to match, F-Droid signs with its own key, the README says to pick one source and back up before switching (risk 15), and F-Droid's key is registered with Google too (section 8).

### The metadata

The listing lives in our repo (section 9). F-Droid's build recipe lives in its `fdroiddata` repo on GitLab as `metadata/io.github.wahidalways.takakothay.yml`. A sketch for M4, field names from [F-Droid's reference](https://f-droid.org/docs/Build_Metadata_Reference/):

```yaml
Categories:
  - Money
License: GPL-3.0-or-later    # the exact form follows the LICENSE file (10-build-plan.md)
SourceCode: https://github.com/wahidalways/taka-kothay
IssueTracker: https://github.com/wahidalways/taka-kothay/issues
Changelog: https://github.com/wahidalways/taka-kothay/blob/main/CHANGELOG.md
AutoName: Taka Kothay

RepoType: git
Repo: https://github.com/wahidalways/taka-kothay.git
Binaries: https://github.com/wahidalways/taka-kothay/releases/download/v%v/taka-kothay-%v.apk

Builds:
  - versionName: 1.0.0
    versionCode: 10000
    commit: <full commit hash of v1.0.0>
    subdir: app
    gradle:
      - yes

AllowedAPKSigningKeys: <our SHA-256 fingerprint, lower case, no colons>

AutoUpdateMode: Version
UpdateCheckMode: Tags ^v[0-9]+\.[0-9]+\.[0-9]+$
CurrentVersion: 1.0.0
CurrentVersionCode: 10000
```

`UpdateCheckMode: Tags` with that pattern makes F-Droid look only at plain version tags; `AutoUpdateMode: Version` lets its bot add each new version by itself.

### Submitting, and how long it takes

1. At M4, with v1.0.0 published on GitHub: fork `fdroiddata` on GitLab (free), add the file, let the fork's pipeline run F-Droid's checks and a test build, and open a merge request marked as a new app ([quick start](https://f-droid.org/docs/Submitting_to_F-Droid_Quick_Start_Guide/)).
2. Volunteers review it. There's no set time; expect days to weeks, longer if they ask for changes. Answer quickly.
3. After the merge, the app shows in F-Droid in about 24–48 hours, if the build works.
4. After that, F-Droid's update checker runs every day, finds a new tag, adds the build, builds it, compares it with our APK and publishes in batches that need a person to sign off. F-Droid users get a release some days after GitHub *(my estimate)*. That's why the holiday list goes out by 1 December (section 12).

**If F-Droid is slow or the 6 months aren't up** (risk 17): GitHub Releases and Obtainium work from day one. IzzyOnDroid, a free F-Droid-style repo that serves the developer's own APK from GitHub Releases with the same signature, could carry the app meanwhile *(my call, only if the wait is long)* ([IzzyOnDroid](https://apt.izzysoft.de/fdroid/index/info)).

## 8. Google's developer verification

### Where it stands on 21 Dec 2026

- **Live since 30 Sept 2026** in Brazil, Indonesia, Singapore and Thailand: certified phones there install apps from seven stores (Google Play, Galaxy Store, HONOR, OPPO, Xiaomi GetApps, vivo and Transsion's Palm Store) only if a verified developer registered them. Browser downloads and other stores, F-Droid included, aren't checked there yet ([guide](https://developer.android.com/developer-verification/guides), [FAQ](https://developer.android.com/developer-verification/guides/faq), [Android Authority](https://www.androidauthority.com/android-sideloading-developer-verification-first-wave-rollout-3717921/)).
- **Next:** on 19 Nov 2026 Google said the global rollout "will begin in January 2027" with the same seven stores, and will "gradually expand to all countries to cover all installation sources" over several months ([Google, 19 Nov 2026](https://developer.android.com/blog/posts/android-developer-verification-2027)). There's no date for Bangladesh.
- **Which phones:** certified Android phones running Android 8 or newer; the checks arrive through Google Play services (FAQ).
- **adb installs** never need it (FAQ), so the owner's testing is unaffected.
- **Two account types:** *limited distribution*, free, no ID, up to 50 devices that each accept an invitation (raised from 20 on 19 Nov 2026). *Full distribution*, $25 once and a government ID, for any number of installs from anywhere. A limited account can be upgraded to full later. A Google Play Console account does the same job, for apps outside Play too ([help](https://support.google.com/android-developer-console/answer/16561738), [limited](https://developer.android.com/developer-verification/guides/limited-distribution), FAQ).
- **Registering an app** ties its app ID to our key's SHA-256 fingerprint. When a store re-signs the app with its own key, as F-Droid does without reproducible builds, that key's fingerprint is added as well. An app with 50 or more known installs needs one extra step: a small file from Google (`adi-registration.properties` in the app's assets) goes out in a new release, and that APK is uploaded ([open-source apps](https://developer.android.com/developer-verification/guides/open-source-app-registration)).
- **Unregistered apps** need the "advanced flow": turn on developer options, confirm no one is coaching you, restart, wait one day, confirm with fingerprint or PIN; it then stays on for 7 days or for good. With it off, updates to unregistered apps fail (FAQ). Most people won't do this, which is why the owner chose to pay (01).

### What it means for Taka Kothay

| Way in | Once Bangladesh is covered |
| --- | --- |
| GitHub download, Obtainium | Installs and updates normally only if the app is registered; otherwise the advanced flow |
| F-Droid | The same. Our own APK is covered by our key; if F-Droid signs, its fingerprint must be added |
| adb (the owner's tests) | No change |

### Plan

- **Owner decision (20 Dec):** pay the $25 once, when it reaches Bangladesh, so anyone can install normally (risk 2).
- Registering before many installs is simpler (under 50, adding the fingerprint is enough), and Google's "several months" may bring Bangladesh with little warning. The owner decided to register only once Google requires it in Bangladesh (decision 4), through Google Play Console (decision 3).
- **Not known yet:** Bangladesh's date; whether browser downloads and F-Droid are covered at the same time as the seven stores; how F-Droid answers (it opposes the scheme, [open letter](https://f-droid.org/en/2026/02/24/open-letter-opposing-developer-verification.html), and hasn't said whether it will register its key); which ways to pay work from Bangladesh (Google says it's "working to support multiple forms of payment"). Recheck at every release and at M4.

## 9. Store listing

F-Droid reads the listing from our repo; Google Play could use the same files later ([F-Droid](https://f-droid.org/docs/All_About_Descriptions_Graphics_and_Screenshots/)):

```
fastlane/metadata/android/
  en-US/
    title.txt                  Taka Kothay
    short_description.txt      at most 80 characters
    full_description.txt       at most 4000 characters
    changelogs/10000.txt       one per versionCode, at most 500 characters
    images/icon.png            512 × 512
    images/featureGraphic.png  1024 × 500
    images/phoneScreenshots/1.png … 6.png
  bn-BD/
    the same files, in Bangla
```

- `bn-BD` is Google Play's code for Bangla, so one folder serves both. F-Droid takes language-region folder names; its lint check at submission confirms it *(to check)*.
- Plain text with • bullets *(my call)*: F-Droid turns line breaks into breaks, and Play doesn't read F-Droid's HTML tags.
- The text names only what that version does. If risk 4's cutting order removes a feature, its line goes too.
- The Bangla follows `06-bangla-glossary.md` (টাকা কোথায় অ্যাপ before a verb, screen names in quotes, ।), and the owner reviews it (risk 20). The "not connected" line repeats the About screen's own words (09-settings mockup).

**Title:** Taka Kothay · টাকা কোথায় (no ?, which is kept for Welcome).

**Short description** (79 and 74 characters):

> Where your money went and if it lasts to payday, from bKash, Nagad and bank SMS
>
> বিকাশ, নগদ আর ব্যাংকের এসএমএস থেকে: টাকা কোথায় গেল, বেতন পর্যন্ত চলবে তো?

**Full description, English** (about 2,500 characters):

```
Taka Kothay answers two questions: Where did my money go? Will it last to payday?

bKash, Nagad, Rocket, Upay and your bank already send an SMS for every payment. Taka Kothay reads those SMS on your phone and turns each one into an entry, so anything that sent an SMS needs no typing. Cash, money lent to friends and bills you add yourself.

What it does
• Spending by category and by who got it, for each payday-to-payday month
• Free to spend, a safe amount per day, and what's left on payday
• "Can I afford it?": see payday before you buy
• Bills, installments and DPS, with reminders
• Daily costs such as office transport, with Bangladesh's government holidays built in
• A Cash wallet, so cash out and ATM withdrawals aren't counted twice
• Money lent and borrowed, and money sent to family on its own line
• Budgets and savings goals
• Fake SMS warning: a "You have received Tk 5,000" from an ordinary phone number is never counted
• Hide salary and Hide balances, and a lock with PIN or fingerprint
• Automatic daily backups, locked with your password
• Bangla and English, light and dark
• Other currencies, converted at the day's rate

Your SMS stay on your phone
• No sign-up. No account, no ads, no analytics, no crash reports.
• It keeps only SMS from the banks and wallets it knows, and fake-looking money SMS for its warning. Every other SMS is read on the phone and never stored.
• It goes online for two things: exchange rates, only after you start using another currency (api.frankfurter.dev), and once a day to see if there's a newer version (GitHub), which you can turn off. Those requests carry nothing about you or your money.
• You can lock backups with a password. If you say yes, a copy goes to your Google account through Android's own backup. Android locks it with your phone's screen lock, so Google can't read it.
• The code is open (GPL-3.0), so anyone can check all of this.

Permissions
• SMS: to read money SMS. Android's popup says "send and view SMS messages"; Taka Kothay only reads and never sends an SMS.
• Notifications: reminders and the fake SMS warning.
• Internet: exchange rates only.

Not a bank app
Not made by or connected to bKash, Nagad, Rocket, Upay or any bank. Their names appear only so their SMS can be read. Taka Kothay can't send money or pay, and it never asks for your bKash PIN, bank PIN or OTP.

Your bank isn't read yet?
Settings › Banks and wallets lists what it reads now. From an SMS it couldn't read, "Help add this" opens a GitHub issue in your browser with numbers and names hidden, and you see the text before anything is posted. New banks arrive in app updates.
```

**Full description, Bangla** (about 2,600 characters):

```
টাকা কোথায় অ্যাপ দুটো প্রশ্নের উত্তর দেয়: টাকা কোথায় গেল? বেতন পর্যন্ত চলবে তো?

প্রতিটি পেমেন্টের পর বিকাশ, নগদ, রকেট, উপায় আর আপনার ব্যাংক একটা এসএমএস পাঠায়। টাকা কোথায় অ্যাপ আপনার ফোনেই সেই এসএমএস পড়ে, প্রতিটি থেকে একটি লেনদেন বানায়। তাই যে খরচের এসএমএস আসে, সেটা লিখতে হয় না। ক্যাশ খরচ, বন্ধুকে দেওয়া ধার আর বিল আপনি নিজে যোগ করেন।

যা করে
• প্রতি মাসের খরচ, ক্যাটাগরি ধরে আর কাকে দিয়েছেন ধরে; মাস মানে এক বেতনের দিন থেকে পরের বেতনের দিন
• আজ খরচ করতে পারেন কত, দিনে কত, আর বেতনের দিন কত থাকবে
• "কিনলে চলবে?": কেনার আগেই দেখুন বেতন পর্যন্ত চলবে কি না
• বিল, কিস্তি আর ডিপিএস, সময়মতো মনে করিয়ে দেয়
• রোজকার খরচ, যেমন অফিসের যাতায়াত; সরকারি ছুটির তালিকা অ্যাপেই আছে
• হাতের ক্যাশ, তাই ক্যাশ আউট আর এটিএম থেকে তোলা টাকা দুবার খরচ ধরা হয় না
• ধার দেওয়া আর ধার নেওয়া, আর পরিবারে পাঠানো টাকা আলাদা লাইনে
• বাজেট আর জমানোর লক্ষ্য
• ভুয়া এসএমএস সতর্কতা: সাধারণ ফোন নম্বর থেকে আসা "You have received Tk 5,000" কখনো হিসাবে ধরা হয় না
• "বেতন লুকান" আর "ব্যালেন্স লুকান", আর পিন বা ফিঙ্গারপ্রিন্ট দিয়ে লক
• প্রতিদিন নিজে থেকে ব্যাকআপ, আপনার পাসওয়ার্ড দিয়ে লক করা
• বাংলা আর ইংরেজি, লাইট আর ডার্ক
• অন্য মুদ্রায় খরচ, আজকের রেটে টাকায় হিসাব

আপনার এসএমএস আপনার ফোনেই থাকে
• সাইন আপ লাগে না। কোনো অ্যাকাউন্ট, বিজ্ঞাপন, অ্যানালিটিক্স বা ক্র্যাশ রিপোর্ট নেই।
• অ্যাপ শুধু চেনা ব্যাংক আর ওয়ালেটের এসএমএস রাখে, আর সতর্ক করার জন্য ভুয়া মনে হওয়া লেনদেনের এসএমএস। বাকি কোনো এসএমএস জমা রাখে না।
• অ্যাপ অনলাইনে যায় শুধু একটা কাজে: মুদ্রার রেট আনতে, তা-ও আপনি অন্য মুদ্রা ব্যবহার শুরু করলে। সেই অনুরোধে আপনার বা আপনার টাকার কোনো তথ্য থাকে না (api.frankfurter.dev)।
• ব্যাকআপ আপনার পাসওয়ার্ড দিয়ে লক করা থাকে। সেটআপে হ্যাঁ বললে লক করা একটা কপি অ্যান্ড্রয়েডের নিজের ব্যাকআপে আপনার গুগল অ্যাকাউন্টে যায়। গুগল সেটা পড়তে পারে না।
• কোড ওপেন সোর্স (GPL-3.0), তাই যে কেউ এসব মিলিয়ে দেখতে পারেন।

অনুমতি
• এসএমএস: লেনদেনের এসএমএস পড়তে। অ্যান্ড্রয়েডের পপআপে লেখা থাকে "এসএমএস পাঠাতে ও দেখতে"; টাকা কোথায় অ্যাপ শুধু পড়ে, কখনো এসএমএস পাঠায় না।
• নোটিফিকেশন: মনে করিয়ে দেওয়া আর ভুয়া এসএমএস সতর্কতা।
• ইন্টারনেট: শুধু মুদ্রার রেট।

এটা ব্যাংকের অ্যাপ নয়
বিকাশ, নগদ, রকেট, উপায় বা কোনো ব্যাংক এটি বানায়নি, তাদের সঙ্গে কোনো যোগও নেই। তাদের নাম আছে শুধু তাদের এসএমএস পড়ার জন্য। এই অ্যাপ দিয়ে টাকা পাঠানো বা পেমেন্ট করা যায় না, আর এটা কখনো আপনার বিকাশ পিন, ব্যাংকের পিন বা ওটিপি চায় না।

আপনার ব্যাংকের এসএমএস এখনো পড়তে পারে না?
"সেটিংস" › "ব্যাংক আর মোবাইল ব্যাংকিং"-এ আছে অ্যাপ এখন কোনগুলো পড়তে পারে। যে এসএমএস পড়া যায়নি, সেখান থেকে "চেনাতে সাহায্য করুন" আপনার ব্রাউজারে একটা গিটহাব ইস্যু খোলে; নম্বর আর নাম লুকানো থাকে, আর পোস্ট করার আগে আপনি পুরো লেখাটা দেখে নেন। নতুন ব্যাংক আসে অ্যাপের আপডেটে।
```

**Screenshots** *(my call)*: six per language, from the real app at v1.0 on the emulator, using the project's sample month (Sun 20 Dec, payday Thu 24 Dec), never a real person's SMS. Light, with one dark:

1. Home with the payday line
2. Entries
3. An SMS entry's page, showing its SMS
4. Plan › Bills
5. People
6. Settings' "What this app doesn't do"

Size 1080 × 2160, no more than twice as tall as wide, so Play can use the same files later. Until v1.0, the README can show shots of `design/mockups` (their `?shot=1` mode), each captioned "Design mockup".

**Icon and banner:** a 512 × 512 icon and a 1024 × 500 feature graphic. The icon is the taka sign curled round a coin (owner, 25 Dec); the 512 one and the banner still have to be made.

## 10. Privacy policy page

One page in English and one in Bangla, served free by GitHub Pages from a `site/` folder in the repo *(my call)*: `https://wahidalways.github.io/taka-kothay/privacy/` and `…/privacy/bn/`. The About screen, the README and any store listing link to it; Google Play requires one ([GitHub Pages](https://docs.github.com/en/pages/getting-started-with-github-pages/about-github-pages)). It must stay true to Q1, 07 §8 and 07 §9; a change to either side changes both. The page's date shows at the top, and its history is the repo's history.

Draft (English; the Bangla page follows the glossary):

> **Taka Kothay privacy policy.** Updated [date].
>
> Taka Kothay is a free, open-source app (GPL-3.0). It has no company, no server and no account.
>
> **What it reads.** With your permission, it reads SMS on your phone. It keeps SMS from the official sender names of the banks and wallets it knows: money SMS become your entries, and the rest, such as one-time codes with the code blacked out, stay in an Ignored list for 30 days. A money-looking SMS from an ordinary phone number is kept for 30 days so it can warn you it may be fake. Every other SMS is read on the phone and never stored. It never sends an SMS.
>
> **Where your data is.** On your phone, in the app's private storage, which other apps can't read. Receipt photos stay inside the app.
>
> **What leaves your phone.**
>
> 1. Exchange rates. Only after you start using another currency, at most once a day while the app is open, it asks api.frankfurter.dev for the day's rates. The request is the same from every phone and holds nothing about you or your money. Like any website, Frankfurter sees your internet address; it says it doesn't log addresses or requests.
> 2. The Google copy, only if you said yes. Android's own backup carries one backup file to your Google account. Android locks it with your phone's screen lock, so Google can't read it. A backup password adds a lock of your own. You can turn it off in Settings.
> 3. What you choose to share. Share and Download hand a PDF, a picture or a CSV file to the app you pick. "Help add this" opens GitHub in your browser with an SMS whose numbers and names are hidden; you see it first, and GitHub's privacy policy covers what you post there.
>
> **What it never does.** No ads, no analytics, no crash reports, no tracking. It doesn't ask for contacts, camera, location or phone state.
>
> **Permissions.** SMS (read money SMS), notifications (reminders, fake SMS warnings), internet (exchange rates only).
>
> **Backups on your phone.** Daily backups go to Documents/Taka Kothay, locked with your password. They stay after you uninstall the app, until you delete them.
>
> **Removing your data.** Uninstall the app, delete the Documents/Taka Kothay folder, and turn off the Google copy.
>
> **Downloads.** GitHub, F-Droid and Obtainium see your download like any website; their own policies apply.
>
> **Questions.** [project email, owner decision 5]. The code is at github.com/wahidalways/taka-kothay.

## 11. Release checklist

The owner, or a maintainer the owner trusts, runs this for every release. Stage exit checks (M1–M4) come from `09-test-plan.md`.

**Before the tag**

1. Everything for the release is merged, and the push checks are green (`10-build-plan.md`).
2. versionName and versionCode are raised in `app/build.gradle.kts` (section 2).
3. `CHANGELOG.md` has the version, and `changelogs/<versionCode>.txt` exists in `en-US` and `bn-BD`; the owner has read the Bangla.
4. A sender added or changed (R6): its samples pass, the release text names the bank in English and Bangla (glossary), and a new sender's text says the app reads its last 6 months once. The Banks and wallets list is rechecked against Bangladesh Bank's lists (06 says so before every release).
5. In November: next year's holiday list is in (section 12).
6. The listing still matches what the app does; screenshots are retaken if those screens changed.
7. A database change has its migration and test (08, Q6).

**Tag and build**

8. Tag the commit `vX.Y.Z` and push the tag.
9. The release workflow runs (section 4). Approve the `release` environment when asked.

**Check the draft, then publish**

10. Download the APK from the draft. Check `SHA256SUMS` and the fingerprint (section 5).
11. Run the release checks from `09-test-plan.md` on that signed APK, including installing it over the previous release on the OnePlus with data in it (Q6). Only the signed APK can do that test.
12. If a check fails: delete the draft, fix, and start again at step 2 with the next PATCH number (section 2).
13. Publish. The release becomes Latest (or stays Pre-release before 1.0) and can't be changed.

**After**

14. F-Droid needs nothing: its bot picks up the tag. If no F-Droid build appears within a week, look for a failed build or a bot merge request in `fdroiddata` *(my call)*.
15. Announce. Every release: the GitHub Release itself. v1.0 and big releases: a "What's new" line in the README, and a post wherever the owner chooses *(my call)*.
16. Watch new issues for a week. A bad release goes to section 13.

## 12. Releases that come round regularly

**The holiday list, every November (R64, risk 25).** The Cabinet Division publishes next year's government holidays as a gazette, usually in October or November (2027's: 5 Nov 2026).

1. From mid-October, watch for the gazette.
2. Add next year's list to the holiday data in `:core` (07 §2). Tests check the number of holidays (2027: 29) and their dates. The two Eids carry "May move a day"; Chaitra Sankranti starts unticked (R64).
3. Release it as a PATCH by 1 December *(my call)*, so F-Droid's delay and people's own update habits still leave a month.
4. The release text says so in both languages.
5. A late gazette: release as soon as it's out; "Ask me each day" catches a wrong day meanwhile (risk 25).
6. An Eid that moves with the moon needs no release: people fix that day by hand (R64).

People who installed the plain APK never get told about updates (Q1), so a phone that isn't updated reaches 1 January without next year's list. Whether the app should say so is owner decision 7.

**Sender files (R6).** New and changed rules reach phones only through updates (07 §3). A merged sender fix goes out within a week as a PATCH *(my call)*; several fixes can share one release. A new bank is a MINOR.

## 13. When a release is bad

Android won't move an app back to an older version without uninstalling it, and uninstalling deletes its data. So a bad release is never rolled back on phones; it's fixed forward with a higher version:

1. **Stop the spread.** Edit the bad release's text ("Don't install this; 1.2.2 fixes it") and mark it Pre-release, so it's no longer Latest and Obtainium and the README point at the last good release. Files of an immutable release can't be removed, but its text and flags can change.
2. **Tell people.** A pinned GitHub issue says what's wrong and what to do. If data is at risk: don't uninstall; the phone-folder backups are in Documents/Taka Kothay (R62).
3. **F-Droid.** If F-Droid hasn't published the bad version yet, ask in `fdroiddata` to disable that build (a `disable` line in its build entry). If it has, the fix reaches F-Droid users through the normal route.
4. **Fix release.** Either the fix, or the last good code under the new number, through the full checklist (section 11), plus installing the fix over the bad version with data in it (`09-test-plan.md`).
5. **Database.** If the bad version changed the database, the fix must open both the bad version's database and the one before it. Database version numbers are never reused (08, Q6).

## 14. Security issues (`SECURITY.md`)

`SECURITY.md` in the repo says *(my call on the details)*:

- **How to report:** GitHub's private vulnerability reporting (the repo's Security tab › Report a vulnerability), switched on in the repo settings ([GitHub](https://docs.github.com/en/code-security/security-advisories/working-with-repository-security-advisories/configuring-private-vulnerability-reporting-for-a-repository)), or the project email (owner decision 5). Never a public issue.
- **What counts:** anything that sends data off the phone besides the rates request (Q1); reading a backup without its password (R56); getting past the app lock (R43); a fake SMS counted as real money (R59); an SMS that crashes the app or makes other SMS go missing (Q5); a widget, tile or notification that shows a hidden figure (R42, R65); an APK whose fingerprint isn't ours.
- **Versions looked after:** the latest release only.
- **What happens:** a reply within 7 days; the fix in a PATCH release as soon as it's ready; then a GitHub security advisory that credits the reporter, if they want.
- **The signing fingerprint,** so anyone can check an APK.

## 15. A new bank or new wording

**What the person does.** From Unread, "Help add this" (R10, M4) shows the SMS with numbers and names hidden, then opens a prefilled GitHub issue in the browser; posting needs a free GitHub account (03-entries mockup). Before M4, or without the app, the same issue form is filled by hand.

**The issue form** `.github/ISSUE_TEMPLATE/new-bank-sample.yml` (10 §2.4). Its field IDs never change *(my call)*:

| Field | ID | Filled by the app |
| --- | --- | --- |
| Bank or wallet | `bank` | Yes, the sender file's English name |
| Sender, as the SMS app shows it (such as `DBBL` or `16216`) | `sender` | Yes |
| Kind of message, optional | `kind` | No: an Unread SMS has no kind, and GitHub can't fill a dropdown from a link |
| The SMS, numbers and names hidden | `sms` | Yes, from R10's masking (07 §3) |
| What the entry should be (payment, salary, DPS…), optional | `entry` | Yes, the person's note |
| App version | `version` | Yes, `readByVersion` (08) |
| "I checked: no account number, phone number or name is left" (must be ticked) | `masking` | No |

The app opens `https://github.com/wahidalways/taka-kothay/issues/new?template=new-bank-sample.yml` with the fields' IDs as extra parameters. GitHub fills form fields from the link; a link that's too long fails, so it carries one SMS only ([GitHub](https://docs.github.com/en/issues/tracking-your-work-with-issues/using-issues/creating-an-issue#creating-an-issue-from-a-url-query)). The label is set in the form itself, because a label in the link needs rights the person doesn't have.

**What a maintainer does:**

1. Read it first. Anything left that could identify someone is edited out, and the old version deleted from the issue's edit history (risk 16).
2. Add the SMS as a `[[sample]]` with fake numbers to the sender's file, and change the rules until it reads (R6, 07 §3). The push checks fail until every sample reads right.
3. **Check every sender's `addresses`:** only official sender names or short codes taken from real samples, never an ordinary mobile number. A mobile number there would make scammers' fake SMS count as real money (R59) *(my call)*.
4. A new sender also gets its English and Bangla names from the glossary (07 §5).
5. It ships in the next release (section 12) and the release text names it.

## 16. Google Play later

Kept short, since Play is outside v1 (02 §14).

- **SMS permission.** Google Play lets an app that isn't the phone's SMS app use READ_SMS and RECEIVE_SMS only under listed exceptions. One is "SMS-based money management", for apps that "track and manage budget". It's declared in Play Console's Permissions Declaration Form and reviewed by Google, and the permission may serve only the app's core purpose, which the listing must make plain; our text already leads with it ([Play policy](https://support.google.com/googleplay/android-developer/answer/10208820)).
- **Also needed:** the privacy page (section 10), the Data safety form and Play's other app-content forms; the target SDK Play requires each year (07 §11: 36 now, likely 37 from late 2027); an App Bundle (`.aab`) build next to the APK (10).
- **Same signature:** when Play App Signing is set up for the new app, before its first open-testing or production release, choose to provide our own key instead of a Google-made one ([Play App Signing](https://support.google.com/googleplay/android-developer/answer/9842756)). Play installs then match GitHub and F-Droid, and people can switch without losing data.
- **First publish:** a new personal Play account must run a closed test with at least 12 testers for 14 days in a row before it can apply for production ([Play](https://support.google.com/googleplay/android-developer/answer/14151465)).
- **The fee:** a Play Console account also covers developer verification for apps outside Play (section 8), so one $25 can do both (owner decision 3). This answers the brief's "check whether one fee covers both".
- **The app itself:** no change planned. Play installs aren't restricted, so setup's restricted-settings help simply never shows.

## 17. Decisions

| Decision | Chosen *(my calls unless a requirement is named)* | Considered and why not |
| --- | --- | --- |
| Who signs | The release workflow, from a GitHub environment secret, after the owner approves | Signing on the owner's PC: a shared PC (risk 21) and a step by hand. Google's signing: only exists on Play |
| F-Droid's copy | Our own signed APK, through reproducible builds | F-Droid's key: two signatures, switching loses data (risk 15), two keys to register with Google |
| versionCode | MAJOR × 10000 + MINOR × 100 + PATCH, typed in the build file | 1, 2, 3…: works, but says nothing. Counted from git: F-Droid can't read it |
| What starts a release | A pushed tag, then a draft the owner publishes | A release on every merge: too many for F-Droid's queue. Uploading by hand: easy to get wrong (Q9: GitHub builds every release) |
| A bad release | Fix forward with a higher version | Deleting it: phones can't go back, and published files are locked |
| Listing text | Plain text with bullets | F-Droid's HTML: Play doesn't show it the same way |
| Privacy page | GitHub Pages | A file in the repo: Play needs a web page. Paid hosting: zero-cost rule (Q10) |
| Bank reports | A GitHub issue form, filled from the app (R10) | Email only: no public record, samples get lost. A web form service: costs or tracking |

## Owner decisions, 21 Dec (were open questions)

1. **The app ID**, the permanent name Android, F-Droid and Google use for the app (`10-build-plan.md` writes it into the build). It can never change without making a new app.
   Decided *(owner, 21 Dec)*: `io.github.wahidalways.takakothay`, which is free and provably ours through GitHub.
2. **Make the GitHub repo public from the first commit?** F-Droid wants 6 months of public development before it lists an app.
   Decided *(owner, 21 Dec)*: yes; it also shows from day one that the app sends nothing anywhere.
3. **Which Google account takes the one $25: Android Developer Console (verification only) or Google Play Console (verification, plus Play later)?**
   Decided *(owner, 21 Dec)*: Google Play Console, so the same $25 also opens the door to Play.
4. **When to verify and register?** The owner decided to pay when verification reaches Bangladesh, but Google gives no date, the rollout is gradual, and registering is simpler before an app has 50 installs.
   Decided *(owner, 21 Dec)*: only once Google requires it in Bangladesh, not before (the recommendation was v1.0 or Bangladesh's date, whichever came first). So the rollout news is checked at every release, and the ID and the $25 are ready in advance, so registering takes a day, not a rush.
5. **A project email address** for people without a GitHub account (bank samples, security reports, the privacy page's contact, Play's public contact).
   Decided *(owner, 21 Dec)*: yes, a new free address used only for the project, so the owner's own address stays private.
6. **Publish the M1–M3 builds (0.1–0.3) as public GitHub pre-releases?**
   Decided *(owner, 21 Dec)*: yes, marked Pre-release and "early test build, back up often"; it gives early testers, and F-Droid counts proven users.
7. **Should the app say when next year's holidays are missing?** A phone that isn't updated reaches 1 January without next year's list (R64); the app can't fetch it (Q1).
   Decided *(owner, 21 Dec)*: yes, a quiet line on Plan › Daily from 1 December, "Holidays for 2028 come with an app update", and nothing else.
