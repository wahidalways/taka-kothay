<div align="center">

[![Taka Kothay, a free expense tracker for Bangladesh. The app's Home, Plan and Entries pages in green, blue and pink.](docs/readme/hero-en.webp)](docs/guide/taka-kothay-guide-en.pdf)

# Taka Kothay (টাকা কোথায়?)

**A free expense tracker for Bangladesh that reads your bKash, Nagad and bank SMS.**

See where your money went and how much you can still spend this month. Everything stays on your phone.

[![CI](https://github.com/wahidalways/taka-kothay/actions/workflows/ci.yml/badge.svg)](https://github.com/wahidalways/taka-kothay/actions/workflows/ci.yml)
[![Licence: GPL-3.0-or-later](https://img.shields.io/badge/licence-GPL--3.0--or--later-17594d)](LICENSE)
![Android 8.0 or newer](https://img.shields.io/badge/Android-8.0%2B-1f5288)
![Works in Bangla and English](https://img.shields.io/badge/language-Bangla%20%7C%20English-6a4678)
![No ads](https://img.shields.io/badge/ads-none-97395a)

<a href="docs/guide/taka-kothay-guide-en.pdf"><img src="docs/readme/button-en.webp" width="250" alt="Read the guide in English (PDF)"></a>
<a href="docs/guide/taka-kothay-guide-bn.pdf"><img src="docs/readme/button-bn.webp" width="250" alt="বাংলা গাইড পড়ুন (PDF)"></a>

**English** · [বাংলা](README.bn.md)

</div>

> [!NOTE]
> **Version 0.9.0 is a trial version.** It works, but it's new, so please keep a backup. If something looks wrong, [tell us](https://github.com/wahidalways/taka-kothay/issues/new/choose).

**On this page:** [Download](#download) · [How it works](#how-it-works) · [Features](#features) · [Colours](#six-colours-and-a-dark-side) · [Guide](#the-guide) · [Banks](#banks-and-wallets-it-reads) · [Safety](#is-it-safe) · [Questions](#questions-people-ask) · [For developers](#for-developers)

## Download

**[Get the newest version](https://github.com/wahidalways/taka-kothay/releases)**, for Android 8.0 or newer.

1. Open that page on your phone and tap **taka-kothay-0.9.0.apk**. It works on every phone.
2. Open the file. If Android asks, let your browser install apps.
3. On Android 15 or newer, the phone may block SMS for apps from outside the Play Store. Open the app's **App info**, tap the three dots, and choose **Allow restricted settings**.

<details>
<summary>What are the other files?</summary>

They are the same app without a little code that only other processors need. They are about 2% smaller, so there is no harm in picking the first one.

| File ends in | For |
| --- | --- |
| `arm64-v8a` | Most phones from the last few years |
| `armeabi-v7a` | Older or cheaper phones |
| `x86_64`, `x86` | Emulators on a computer |

Every file is signed with the same key. Its SHA-256 fingerprint, for apps like AppVerifier:

```
io.github.wahidalways.takakothay
DD:71:DF:AE:AF:B9:BE:72:C3:D8:E2:AF:14:20:93:9C:91:B5:39:37:03:EC:76:D7:31:5A:5F:30:8C:A0:43:30
```

</details>

## How it works

Most expense apps ask you to type every payment, and after a week you stop. In Bangladesh an SMS already comes for most of them, so Taka Kothay reads that.

1. **You pay** by bKash, Nagad or card, and an SMS comes to your phone.
2. **The app reads it** and writes down the amount, the shop and a category.
3. **You open the app** and see how your month is going.

You add cash spending yourself, in a few taps. If you'd rather not let the app read SMS, you can type everything by hand.

## Features

### Every payment in one list

![The list of entries by day, the same month as a calendar, and one payment as a receipt](docs/readme/month-en.webp)

- Bank, bKash, Nagad and cash spending sit together, day by day, as a list or a calendar.
- The app knows thousands of shops and puts each one in a category. Change one, and it can remember that for next time.
- Every entry opens like a receipt. Add a note or a photo, split it with friends, or share it as a picture.
- Group entries under an event, such as a trip, Eid or a wedding, and see what it all cost.
- If an SMS about money comes from an ordinary phone number, the app warns you that it may be fake.

### A plan for the month

![The answer to "Can I afford it?" for Tk 45,000, the December plan with goals, and the bills and limits under it](docs/readme/plan-en.webp)

- **Left to spend** is the big number on Home. It already leaves out your bills and savings, and shows how much you have for each day.
- **Can I afford it?** Type a price before you buy. The app says yes, or from which month, and how much to save until then.
- Set a limit for food or rides, and it tells you when 80% is gone.
- Save for a goal, such as a phone or a trip, and see how much to keep each month.
- Rent, bills, installments and DPS stay in one list, with reminders.
- Regular costs, such as an office day's bus and lunch, can add themselves.

### Loans with friends and family

![What people owe you and what you owe, one friend's loan, and adding a new loan](docs/readme/loans-en.webp)

- See who owes you and whom you owe.
- Take money back in parts, or mark it all settled with one tap.
- Split a restaurant bill, and each friend's share becomes a loan.
- Keep someone else's money apart when it only passes through your account.

### My money and reports

![All accounts together, spending by month and week, and an estimate of how December might end](docs/readme/reports-en.webp)

- **My money** adds up your bank, bKash and cash. The total is on this page and nowhere else.
- Reports show each week, month and year, and which costs went up.
- An estimate shows how this month might end if you go on as you are.

### Six colours, and a dark side

Five of the colours come from taka notes, and the sixth is black. Pick one, and the whole app changes with it, down to the waves and the tiny print of the app's name that run under each page's top.

![Home in green, blue, purple, pink, brown and black, with the eight app icons under them](docs/readme/colours-en.webp)

- **Six colours:** Tk 500 green, Tk 100 blue, Tk 1,000 purple, Tk 10 pink, Tk 50 brown, and black.
- **Light, dark or pure black,** or the same as your phone.
- **Eight app icons** to choose from.
- **A home screen widget** in two sizes. It shows what's left, and you can add cash from it.

![Home in dark and in pure black, and the home screen widget in green and pink](docs/readme/dark-en.webp)

<sub>All these pictures are from the real app. The names and amounts in them are made up.</sub>

## The guide

Never used an app like this? The guide goes page by page and shows what each button does, with a number on every place you tap.

[![Pages from the guide, with numbers on the buttons](docs/readme/guide-en.webp)](docs/guide/taka-kothay-guide-en.pdf)

**[Open the guide in English](docs/guide/taka-kothay-guide-en.pdf)** · **[বাংলা গাইড খুলুন](docs/guide/taka-kothay-guide-bn.pdf)**

## Banks and wallets it reads

| | Ready | New, still being checked |
| --- | --- | --- |
| **Wallets** | bKash, Nagad, Upay, gpay | Pathao Pay |
| **Banks** | BRAC Bank, Dutch-Bangla Bank, ONE Bank | City Bank, EBL, MTB, Pubali Bank, Uttara Bank, Al-Arafah Bank |

It can't read bKash **Send Money** and **Cash Out** SMS yet. You can add those by hand for now.

Is your bank missing? [Send one SMS with the numbers hidden](https://github.com/wahidalways/taka-kothay/issues/new?template=new-bank-sample.yml). Real samples are how new banks get added.

## Is it safe?

- **Your records stay on your phone.** There is no account and no server.
- **It can't move your money.** It can't pay, send money or send an SMS.
- **It never asks for** your bKash PIN, your bank password or an OTP.
- **No ads and no tracking.**
- **You can lock it** with a PIN or fingerprint, and hide your salary, your total or one account.
- **Backups are yours.** One file with everything, with a password if you want, and a copy on the phone every night.

| Permission | Why the app asks |
| --- | --- |
| SMS | To read SMS about money. You can say no. |
| Notifications | For reminders and fake SMS warnings |
| Internet | To ask GitHub once a day if there is a newer version. You can turn this off. |
| Start after a restart | So reminders still come after your phone restarts |

The [privacy page](PRIVACY.md) has the details, and the code here is open for anyone to check.

Taka Kothay is not part of bKash, Nagad or any bank. Their names are here only to say whose SMS it can read.

## Questions people ask

**Is it free?**<br>
Yes, all of it. There are no ads and nothing to buy.

**Does it work without internet?**<br>
Yes. Reading SMS and all the sums happen on your phone.

**Can it bring in my old bKash and bank SMS?**<br>
Yes. The first time, it goes back 6 months, if those SMS are still on your phone.

**I get no SMS from my bank. Can I still use it?**<br>
Yes. Choose "I'll type it myself" when you first open the app.

**What happens if I lose my phone?**<br>
You need a backup saved outside the phone, for example in Google Drive. The [guide](docs/guide/taka-kothay-guide-en.pdf) shows how to make one.

**Is there an iPhone version?**<br>
No. iPhone apps aren't allowed to read SMS.

## For developers

| | |
| --- | --- |
| **Language and UI** | Kotlin, Jetpack Compose, Material 3 |
| **Storage** | Room and DataStore, all on the phone |
| **Android** | 8.0 (API 26) and newer |
| [`core`](core/) | The money rules, in plain Kotlin |
| [`sms`](sms/) | Reading the SMS of each bank and wallet |
| [`app`](app/) | Screens, database, widget and reminders |
| [`docs`](docs/) | The decisions behind the app, and the guide |

### Build it yourself

You need JDK 17 and the Android SDK.

```sh
git clone https://github.com/wahidalways/taka-kothay.git
cd taka-kothay
./gradlew :app:installDebug
```

On Windows, type `gradlew` without the `./`. The test build has its own data, so it sits beside a released one. [CONTRIBUTING.md](CONTRIBUTING.md) has the SDK versions and the tests.

### Help out

The most useful thing you can send is a masked SMS from your bank. [Bug reports](https://github.com/wahidalways/taka-kothay/issues/new/choose) help too. Issues are public, so please use made-up names and amounts. For a security problem, use [private reporting](https://github.com/wahidalways/taka-kothay/security/advisories/new).

## Made by

Designed and developed by **wahidalways**. [GitHub](https://github.com/wahidalways) · [X](https://x.com/mrbrainaxes)

## Licence

[GPL-3.0-or-later](LICENSE). You can use, change and share it. If you share a changed copy, its code has to stay open too.
