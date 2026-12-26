<div align="center">

<img src="docs/readme/icon.png" width="104" alt="Taka Kothay app icon: a taka sign on a green note">

# Taka Kothay (টাকা কোথায়?)

**A free expense tracker for Bangladesh that reads your bKash, Nagad and bank SMS.**

See where your money went and how much you can still spend this month. Everything stays on your phone.

[![CI](https://github.com/wahidalways/taka-kothay/actions/workflows/ci.yml/badge.svg)](https://github.com/wahidalways/taka-kothay/actions/workflows/ci.yml)
[![Licence: GPL-3.0-or-later](https://img.shields.io/badge/licence-GPL--3.0--or--later-185a4b)](LICENSE)
![Android 8.0 or newer](https://img.shields.io/badge/Android-8.0%2B-185a4b)

**English** · [বাংলা](README.bn.md)

[User guide (PDF)](docs/guide/taka-kothay-guide-en.pdf) · [Privacy](PRIVACY.md) · [Report a problem](https://github.com/wahidalways/taka-kothay/issues/new/choose)

</div>

![Home with the money left to spend, the list of entries, the month's plan, and loans with friends](docs/readme/readme-1-en.webp)

> **Not released yet.** The app works, and version 1.0 is being prepared. It will be on the [Releases page](https://github.com/wahidalways/taka-kothay/releases). Until then you can [build it yourself](#build-it-yourself).

## How it works

1. You pay by bKash or by card, and an SMS comes to your phone.
2. Taka Kothay reads that SMS and adds the amount, the shop and a category.
3. You open the app and see how your month is going.

You add cash spending yourself, in a few taps. If you'd rather not let the app read SMS, you can type everything by hand.

## What you can do

- **See what's left.** Home shows how much you can still spend this month, and how much that is a day.
- **Ask before you buy.** Type a price in "Can I afford it?" and the app says yes, no, or which month.
- **Plan the month.** Set savings, spending limits and goals. Keep rent, bills, installments and DPS in one list, with reminders.
- **Remember loans.** Note who owes you and whom you owe, and mark it when it's paid back. You can split a shared bill too.
- **Look back.** Reports show each week and month, and which costs went up.
- **Keep it private.** Lock the app with a PIN or fingerprint. Hide your salary, your total, or one account.
- **Keep a backup.** Save everything in one file, with a password if you want.

It works in Bangla and English, in light and dark, and has a home screen widget.

![The answer to "Can I afford it?", all accounts together, monthly reports, and Home in dark](docs/readme/readme-2-en.webp)

<sub>The names and amounts in these pictures are made up.</sub>

## Banks and wallets it reads

| Ready | New, still being checked |
| --- | --- |
| bKash, Nagad, Upay, BRAC Bank, Dutch-Bangla Bank, ONE Bank, gpay | City Bank, EBL, MTB, Pubali Bank, Uttara Bank, Al-Arafah Bank, Pathao Pay |

It can't read bKash **Send Money** and **Cash Out** SMS yet. You can add those by hand for now.

Is your bank missing? [Send one SMS with the numbers hidden](https://github.com/wahidalways/taka-kothay/issues/new?template=new-bank-sample.yml). Real samples are how new banks get added.

## Is it safe?

- Your records stay on your phone. There is no account and no server.
- The app has no ads and no tracking.
- It can't pay or send money, and it never sends an SMS.
- It never asks for your bKash PIN, your bank password or an OTP.
- It goes online for one thing: once a day it asks GitHub if there is a newer version. You can turn that off.

The [privacy page](PRIVACY.md) has the details, and the code here is open for anyone to check.

Taka Kothay is not part of bKash, Nagad or any bank. Their names are here only to say whose SMS it can read.

## Questions people ask

**Is it free?** Yes, all of it.

**Does it work without internet?** Yes.

**Is there an iPhone version?** No. iPhone apps aren't allowed to read SMS.

**I get no SMS from my bank. Can I still use it?** Yes. Choose "I'll type it myself" when you first open the app.

**What happens if I lose my phone?** You need a backup saved outside the phone. The [guide](docs/guide/taka-kothay-guide-en.pdf) shows how to make one.

## Build it yourself

You need JDK 17 and the Android SDK.

```sh
git clone https://github.com/wahidalways/taka-kothay.git
cd taka-kothay
./gradlew :app:installDebug
```

On Windows, type `gradlew` without the `./`. The test build has its own data, so it sits beside a released one. [CONTRIBUTING.md](CONTRIBUTING.md) has the SDK versions and the tests.

The app is written in Kotlin with Jetpack Compose and Room. Money rules are in `core`, SMS reading is in `sms`, and the screens are in `app`. [docs](docs/) explains the decisions behind it.

## Help out

The most useful thing you can send is a masked SMS from your bank. Bug reports help too. Issues are public, so please use made-up names and amounts. For a security problem, use [private reporting](https://github.com/wahidalways/taka-kothay/security/advisories/new).

## Licence

[GPL-3.0-or-later](LICENSE). You can use, change and share it. If you share a changed copy, its code has to stay open too.
