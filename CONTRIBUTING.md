# Contributing

The help this project needs most is SMS from more banks and wallets. Every bank words its SMS differently, so each one is added from real messages.

## Adding a bank or wallet

A new bank or wallet is one file and no code. You don't need any Android tools: GitHub's web editor and GitHub's build are enough.

Don't want to write the file? Send masked SMS through the [new bank sample form](https://github.com/wahidalways/taka-kothay/issues/new?template=new-bank-sample.yml), and it can be made from those.

1. **Collect** 3–5 SMS of each kind the sender sends: payment, send money, received, cash out, add money, bill pay, card purchase, card bill, salary, failed, one-time codes and offers.
2. **Mask** each one with the [table below](#masking).
3. **Make the file.** In `sms/src/main/resources/senders/`, copy `bkash.toml` to `<short-name>.toml`. The short name is the one in the Banks and wallets table of [docs/06-bangla-glossary.md](docs/06-bangla-glossary.md), in lowercase with hyphens for spaces: `dutch-bangla-bank.toml`. Fill in:
   - the sender names exactly as the phone shows them (`addresses`). Only the bank's official names or short codes, never an ordinary mobile number: a mobile number there would let a scammer's fake SMS count as real money;
   - the Bangla name (`name_bn`), or leave it for the owner;
   - the ignore rules (`[[ignore]]`) and the entry rules (`[[entry]]`);
   - a `[[sample]]` with its `expect` line for every SMS.

   Section 3 of [docs/07-architecture.md](docs/07-architecture.md) shows the format and the order the rules are tried in.
4. **Open a pull request.** The template asks you to confirm that every number and name is masked and that the samples are real wording, not made up.
5. **GitHub runs the sample tests.** A failure names the file and the sample. Two more checks run: every entry rule has a sample, and no sample matches two entry rules. A first pull request from a new contributor is built after the owner approves it.
6. **The owner reads the masked samples** before merging. The new sender reaches people in the next app update, which then reads that sender's SMS from the last 6 months.

### Masking

| In the SMS | Mask it like this |
| --- | --- |
| Phone numbers | `01`, the operator digit, `00000`, then any 3 digits: `01700000482`. A sample test fails on any other `01…` number of 11 digits |
| Account and card numbers | Keep the bank's own stars or X's; the last 4 digits become 4 made-up ones, and every other digit becomes 0 |
| People's names | A made-up name of about the same length |
| Transaction IDs | New letters and digits, same length and pattern |
| Amounts, balances, dates, times | Made-up ones, with the same number of digits, commas and decimals. Never leave the real ones: this project is public |
| Shop and biller names | Keep them: rules match on them |
| Everything else | Exactly as it came. Spaces, capitals, full stops and line breaks are what rules match |

## Reporting a bug

Use the [bug form](https://github.com/wahidalways/taka-kothay/issues/new?template=bug.yml). Issues are public: never put real amounts, names, phone numbers or account numbers in the text or in screenshots. Show the problem with made-up data.

- **An SMS the app read wrongly, or didn't read:** use the [new bank sample form](https://github.com/wahidalways/taka-kothay/issues/new?template=new-bank-sample.yml), masked with the table above.
- **A privacy or security problem,** such as data leaving the phone or a way past the app lock: report it privately in the repository's Security tab › [Report a vulnerability](https://github.com/wahidalways/taka-kothay/security/advisories/new). Never in a public issue.

## Building it yourself

You need JDK 17 and the Android SDK, with platforms 36 and 37 and build tools 36.0.0. The Gradle wrapper (`gradlew`) downloads the right Gradle version and every library.

| Command | What it's for |
| --- | --- |
| `gradlew :core:test :sms:test` | The money rules and every sample SMS, in seconds |
| `gradlew ciCheck` | Everything GitHub runs. Run it before every push |
| `gradlew :app:installDebug` | The debug build onto a phone or emulator |

On Linux and macOS, type `./gradlew`. The debug build is called "Taka Kothay (test)". It has its own app ID and its own data, so it installs beside a release build.

## The user guide

The two PDF guides and the README pictures come from `docs/guide`: the words and button outlines are in `pages.py`, the screenshots in `shots/`. When a screen changes, retake its screenshot with made-up data, correct `pages.py`, and run `python docs/guide/build.py`.

## House rules

- **No network code outside the update check.** The app goes online for nothing else. A build check fails on any other code that can open a connection.
- **No closed-source libraries, and no Google Play Services.** F-Droid doesn't allow them, and the whole app must stay open.
- **Bangla words come from [docs/06-bangla-glossary.md](docs/06-bangla-glossary.md),** with its writing rules.
- **Every rule change comes with a sample SMS.**
- **Never commit** raw SMS, data from a real phone, release keys or `local.properties`.
- **Docs change with the code.** A change that changes a decision in `docs/` changes that doc in the same pull request.

The pull request template asks for the rest: what changed, with requirement numbers (R1, R2…) from [docs/02-requirements.md](docs/02-requirements.md), and a Try this list. The owner tries it and merges it.

## Licence

Contributions come in under the project's licence, [GPL-3.0-or-later](LICENSE). There is no contributor licence agreement.
