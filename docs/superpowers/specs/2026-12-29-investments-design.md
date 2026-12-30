# Investments with IBKR import (#187)

Builds on the currency work in [bank statements](2026-12-29-bank-statements-design.md) (#185). No screens drawn yet. Terms are defined in [GLOSSARY.md](../../../GLOSSARY.md).

## Problem

Investments held at Interactive Brokers, in TBSZ and normal accounts, are missing from the app, and it could not hold them: it accepts only securities from a US list, assumes every price is in USD, and knows only purchases. The portfolio it shows is therefore incomplete, and so would be the net worth in #185.

## Goals

- Every IBKR holding is in the app without typing it in, with quantities equal to IBKR's own.
- Stocks, ETFs and bonds from US and EU exchanges, each in its own currency, summed in the main currency.
- For each TBSZ: when its three and five years end, which tax rate applies until then, and later what closing it today would cost.
- Edits made by hand survive the next import.

## Not in scope

| | Why |
|---|---|
| Tax return figures | High risk of being wrong; IBKR and an accountant provide them |
| Trading from the app | The app only reads |
| Options, futures, margin | Not asked for; they need their own value rules |
| Other brokers | One more parser later |
| Projections | #188 |

## Approaches

| | Trade-off |
|---|---|
| **A. Upload a Flex Query file (chosen first)** | Set up once in IBKR; complete, documented, has ISINs and trade ids |
| B. Fetch it through the Flex Web Service | No uploads, but a token has to be stored, and renewed at least yearly. Same file, so it can follow A (P2) |
| C. Upload the Activity Statement CSV | No setup in IBKR, but made for reading, not for programs |

## User stories

1. As an investor, I upload one IBKR file and see all trades, holdings and cash before saving.
2. As an investor, I see all accounts together and each one separately.
3. As an investor with a TBSZ, I see how long until its tax gets lower, and which rate closing it now would mean.
4. As an investor, I can correct an imported trade, and I am asked before a later file changes it.
5. As an investor, I still see a sensible value for an ETF or bond that has no live price.
6. As an investor, I keep entering stocks and crypto held elsewhere by hand, as today.

## Requirements

### P0: the first version

**Section**

- [ ] Holdings becomes Investments, with an overview, the accounts, and the current lists.
- [ ] Everything entered so far appears unchanged under an account called Manual.
- [ ] Each account shows value, cash, gain in money and percent, and dividends received.
- [ ] A security held in several accounts is one row that opens to the accounts.

**Import**

- [ ] Reads the XML of an Activity Flex Query with the sections Trades, Open Positions, Cash Transactions and Financial Instrument Information. A missing section is named in the message.
- [ ] A guide in the app shows which boxes to tick in IBKR.
- [ ] A file with several accounts creates one account each. For each new one the user says whether it is a TBSZ and chooses its year. If the file shows when the account was opened or first paid into, that year is filled in as a suggestion.
- [ ] An account can also be created by hand, choosing the kind and, for a TBSZ, the year.
- [ ] Uploading the same or an overlapping file adds nothing twice; trades are matched by IBKR's trade id.
- [ ] Quantity check: the trades of each security must add up to the open position. A difference is shown, with the offer to add an opening position at IBKR's cost price.
- [ ] The file is not kept. External entities are switched off when reading the XML.

**Inconsistencies**

- [ ] Anything that does not add up is marked and the user is asked; nothing is corrected silently. This covers a quantity that differs from the open position, a sale without enough bought before it, a changed trade, cash that differs from the balance in the file, a security whose currency or type changed, and a payment into a TBSZ after its first year.
- [ ] "Decide later" is possible. The mark stays on the row and on the account until it is settled.

**Editing**

- [ ] Imported trades and cash movements can be edited and deleted, and are marked as such.
- [ ] A later file leaves an edited row alone. If IBKR itself changed the row since, both versions are shown and the user picks one.
- [ ] A deleted row does not come back with the next file.
- [ ] "Back to the statement" undoes an edit.

**Value**

- [ ] Gain is measured against the average cost, as today, with fees included and exchange rate changes counted, as in #185. Sales show the realised gain.
- [ ] The price is the newer of the one in the latest statement and the live one, always with its date.
- [ ] Bonds are quoted in percent of the nominal value and are valued that way. Accrued interest is left out, and the screen says so.
- [ ] Tracked net worth in #185 counts holdings and broker cash. A bank transfer to IBKR is invested money, not spending.
- [ ] Holdings that appear with the first import are newly tracked, not a gain.

**TBSZ**

- [ ] Shows the year of the contract, the days until 31 December of the third and of the fifth year after it, and the tax rate if closed today.
- [ ] Warns that taking out money or securities, even part of them, ends the lock-in.
- [ ] Shows the date the rates were checked.

### P1: soon after

- [ ] TBSZ tax if closed today, once NAV or IBKR has confirmed how the yield is worked out: rate × (value − money paid in), never below zero, labelled as an estimate.
- [ ] Live prices for EU securities, once a source is chosen.
- [ ] Split of the portfolio by type, currency and account.
- [ ] Dividends per year.
- [ ] Net worth of the past: if the Flex Query can include the daily account value, it fills the time before the snapshots of #185 began.

### P2: keep possible

- Automatic fetch with a token stored encrypted, moving manual holdings into the new tables, projections (#188).

## TBSZ rates

Checked on 2026-12-29:

| Closed | Contract until 2024 | Contract made or renewed from 2025 |
|---|---|---|
| before the end of year 3 | 15% | 28% (15% income tax + 13% social contribution) |
| from the end of year 3, before the end of year 5 | 10% | 18% (10% + 8%) |
| at the end of year 5 | 0% | 0% |

- The year of the payment is the collecting year, and the lock-in starts on 1 January after it. A 2026 contract reaches three years on 31 December 2029 and five on 31 December 2031.
- Sources: [income tax act, § 67/B](https://net.jogtar.hu/jogszabaly?docid=99500117.tv), [social contribution act, § 36/I](https://net.jogtar.hu/jogszabaly?docid=a1800052.tv) (only contracts made or renewed after 31 December 2024 pay it), [NAV booklet 49 on the social contribution, 16 January 2026](https://nav.gov.hu/pfile/file?path=%2Fugyfeliranytu%2Fnezzen-utana%2Finf_fuz%2F2026%2F49.-A-szocialis-hozzajarulasi-ado-2026.-01.-16).
- A contract from 2024 or earlier that was renewed counts as a new one, so the user can say when.
- The rates are kept in one place with their start date, because they have changed before.

## Data

| Table | Holds |
|---|---|
| `investment_account` | user, name, kind (IBKR, IBKR TBSZ), keyed hash and last four characters of the IBKR account id, TBSZ year |
| `security` | ISIN, currency, symbol, name, exchange, type (stock, ETF, bond) |
| `trade` | account, security, buy or sell, date, quantity, price, fee, currency, IBKR trade id, values from the statement, edited, deleted, open question |
| `cash_movement` | account, date, kind (deposit, withdrawal, dividend, interest, tax, fee), amount, currency, IBKR id |
| `security_price` | security, day, price, source |

- A security is identified by ISIN and currency: the same ETF trades on several exchanges in different currencies.
- The existing tables stay for manual entries and are read together with the new ones. Moving them would risk real data for no visible gain now.
- Deleting a user in the admin app must delete these too.
- As in #185, no personal data is saved: the holder's name and address in the file are not read.

## Why the current price source is not enough

- The stock list accepts only securities from Alpha Vantage's listing file, which as far as known covers US exchanges only.
- The free plan allows 25 requests a day, for all users together.
- Candidates for EU prices, none tried yet: EODHD (has Xetra ETFs; the paid plan is listed at about €20 a month, free limits unclear), API Ninjas (takes an ISIN, lists Xetra), Twelve Data. Until one is chosen, the statement price is used, so the first version does not depend on it.

## How we know it works

- Quantities and cash equal IBKR's for every account, on the day of the file.
- Total value is within 1% of IBKR's on that day. The difference comes from exchange rates.
- Uploading the same file twice changes nothing, and an edited trade is still edited.
- The TBSZ dates match the contracts.

## Open questions

| Question | Who | Blocks |
|---|---|---|
| A Flex Query file with changed amounts and account ids, holding at least one ETF, one bond and one sale if there are any | owner | the parser |
| How is the yield worked out when money was paid in as EUR or USD: at the rate of that day, or of the closing day? | NAV or IBKR | the tax amount (P1), not the first version |
| How far back does one Flex Query reach? Older years may need one file each | first real query | no |
| Which price source for EU securities? Try one ISIN on each free key | during P1 | no |

## Delivery

Comes after #185, which goes first. Technically it needs only PR 1 of #185 (exchange rates and main currency). One PR each:

1. Investments section and accounts, with everything existing under Manual.
2. Securities, trades and cash: tables, values and gains, entered by hand first.
3. Flex Query import with preview and checks.
4. Editing against later files.
5. TBSZ view.
6. P1.

Before PR 1 the screens are drawn and approved, as for #122 and #185.
