# Taka Kothay (টাকা কোথায়?)

**Where's the money?** A free, open-source Android app for Bangladesh. It reads the bank and mobile-wallet SMS on your phone, turns each one into an entry, and answers two questions: where did my money go, and will I make it to payday?

[![CI](https://github.com/wahidalways/taka-kothay/actions/workflows/ci.yml/badge.svg)](https://github.com/wahidalways/taka-kothay/actions/workflows/ci.yml)
[![Licence: GPL-3.0-or-later](https://img.shields.io/badge/licence-GPL--3.0--or--later-blue)](LICENSE)

> **Status: Stage 0, getting ready to build.** There is no app to install yet. The screens below are designs from the clickable prototype in [design/mockups](design/mockups/), not the finished app.

![Four designed screens: Home with the amount safe to spend today and the line to payday, the Entries list, the Food category, and one bKash payment](docs/readme/screens-en.png)

## বাংলায়

টাকা কোথায় অ্যাপ দুটো প্রশ্নের উত্তর দেবে: টাকা কোথায় গেল? বেতন পর্যন্ত চলবে তো? প্রতিটি পেমেন্টের পর বিকাশ, নগদ আর আপনার ব্যাংক একটা এসএমএস পাঠায়। টাকা কোথায় অ্যাপ আপনার ফোনেই সেই এসএমএস পড়বে আর প্রতিটি থেকে একটি লেনদেন বানাবে। আপনার এসএমএস আপনার ফোনেই থাকবে। অ্যাপটি এখনো তৈরি হয়নি, তাই এখন ডাউনলোড করার মতো কিছু নেই।

![একই চারটি স্ক্রিন বাংলায়](docs/readme/screens-bn.png)

## Contents

- [What it does](#what-it-does)
- [What it reads, and what goes online](#what-it-reads-and-what-goes-online)
- [Banks and wallets](#banks-and-wallets)
- [Where it stands](#where-it-stands)
- [Getting the app](#getting-the-app)
- [Contributing](#contributing)
- [Licence](#licence)

## What it does

1. **Where did my money go?** Each cycle's spending by category and by who got it.
2. **Will I make it to payday?** What's free to spend, a safe amount per day, and whether there'll be money left on payday.

A cycle runs from payday to payday, or is a calendar month when no payday is set. Anything that sent an SMS needs no typing; you add cash, money lent to friends and bills yourself.

It works in Bangla and English, needs Android 8.0 or newer, and has no iPhone version, because iPhone apps can't read SMS.

## What it reads, and what goes online

- With your permission, it reads the SMS on your phone. It keeps SMS from the banks and wallets it knows. A money-looking SMS from an ordinary phone number is kept for 30 days, so the app can warn you that it may be fake. Every other SMS is read on the phone and never stored. It never sends an SMS.
- It goes online for two things: exchange rates from api.frankfurter.dev, only once you use a currency other than taka, and asking GitHub whether there's a newer version, which you can turn off in About. Each happens at most once a day by itself, only while the app is open. The requests are the same from every phone and carry nothing about you or your money. Like any website, GitHub sees your internet address.
- Apart from what you choose to share yourself, such as a PDF report, the only data about you that leaves the phone is a backup copy in your own Google account. It goes through Android's own backup, and only if you say yes at setup. Android locks it with your phone's screen lock, so Google can't read it. A backup password adds a lock of your own.
- No sign-up, no account, no ads, no analytics, no crash reports.
- Permissions: SMS (to read money SMS), notifications (reminders and the fake SMS warning), internet (exchange rates only).

Every build runs a check that fails if any code other than the exchange-rate client can open a network connection. The code is open, so anyone can check all of this.

## Banks and wallets

First come bKash, Nagad and Dutch-Bangla Bank. The aim for v1.0 is Rocket, Upay and at least 5 banks.

Each bank's or wallet's reading rules live in one plain file with sample SMS, so a new one needs no app code. If yours is missing, see [adding a bank or wallet](CONTRIBUTING.md#adding-a-bank-or-wallet). From v1.0, "Help add this" in the app opens a GitHub issue in your browser for an SMS it couldn't read, with numbers and names hidden, and you see the text before anything is posted. New banks reach phones through app updates.

Taka Kothay is not affiliated with any bank or wallet. Their names appear only so their SMS can be read. The app can't send money or pay, and it never asks for your PIN or OTP.

## Where it stands

| Stage | What it adds |
| --- | --- |
| **0 (now)** | The tools, this repository, and a set of masked sample SMS |
| M1 Core | Reading bKash, Nagad and Dutch-Bangla Bank SMS, entries, categories, the Cash wallet, the app lock, Bangla and English |
| M2 Payday | Payday and the payday answer, bills, installments and DPS, balances, backups |
| M3 Personal | Lending and borrowing, family support, notes and photos, other currencies |
| M4 Planning and release | Budgets, savings goals, more banks and wallets, export, F-Droid. This is the public v1.0 |

Progress on each stage is on the [milestones page](https://github.com/wahidalways/taka-kothay/milestones). The plans behind it are in [docs](docs/), starting with [the brief](docs/01-brief.md).

## Getting the app

Nothing to install yet. When there is, it will be on:

- **GitHub Releases:** the APK, from the first release.
- **Obtainium:** a free app that installs and updates from GitHub Releases, from the first release.
- **F-Droid:** from v1.0.

Test builds from stages M1 to M3 will be GitHub pre-releases, marked "early test build, back up often".

## Contributing

The most useful help is SMS from your bank or wallet, masked. See [CONTRIBUTING.md](CONTRIBUTING.md) for adding a bank, reporting a bug and building the app yourself. Privacy or security problems go through [private reporting](https://github.com/wahidalways/taka-kothay/security/advisories/new), not public issues.

## Licence

[GPL-3.0-or-later](LICENSE). Changed copies must stay open source.
