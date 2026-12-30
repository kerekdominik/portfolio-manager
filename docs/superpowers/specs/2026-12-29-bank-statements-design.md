# Bank statements and cash flow (#185)

Screens: https://claude.ai/artifact/MoterYdzM33MC9YNZV55A9 (Overview, Payments of a category, Upload and review, Recurring and habits, Overview on a phone). Figures there are invented.

## Problem

The app knows what the portfolio is worth, but not whether money is being saved, where it goes, or what the total net worth is. That information sits in OTP and Revolut statements, in several currencies, and today has to be added up by hand.

## Goals

- One screen answers for any period: how much came in, went out, was saved and was invested.
- Total net worth, and how much it grew in the selected period, in a currency the user picks.
- A month of statements is uploaded and categorised in a few minutes, and less each month, because corrections are remembered.
- The figures can be trusted: every import is checked against the balances in the statement.

## Not in scope

| | Why |
|---|---|
| Live bank connection | Needs a licensed provider; files are enough to prove the value |
| PDF statements, AI reading | PDF layouts break often; bank data would leave the server |
| Budgets and savings goals | Separate feature, better designed once real data is in |
| Banks other than OTP and Revolut | One more parser later |
| Broker statements | #187 |

## Approaches

| | Trade-off |
|---|---|
| **A. One ready-made parser per bank (chosen)** | No setup for the user; a bank changing its format needs a code change |
| B. The user maps the columns | Any bank works, but every user has to understand their file |
| C. AI reads any file | Least code, sends bank data to an outside service |

## User stories

1. As a user, I upload an OTP or Revolut CSV and see what will be saved before anything is saved.
2. As a user, I upload overlapping files without counting anything twice.
3. As a user, I correct a category once, and the same shop is right next time.
4. As a user with several currencies, I pick one main currency and see everything in it.
5. As a user, money I move between my own accounts is not shown as income or spending.
6. As a user, I see on a Sankey where this month's money went.
7. As a user, I see my recurring payments and which of them got more expensive.
8. As a user, I can undo an import, or delete an account with all its transactions.

## Requirements

### P0: the first version

**Currencies** (shared with #187, built first)

- [ ] The main currency is chosen on Profile. The default is HUF, for existing users too, so the current screens change from dollars to forints with this release.
- [ ] Every amount is stored in its own currency and converted only for display.
- [ ] Rates are the ECB daily reference rates. A transaction uses the rate of its day, a balance that of the last day of the period. On days without a rate, the last earlier one.
- [ ] If the ECB cannot be reached, the stored rates are used and the screen says how old they are.
- [ ] Holdings, overview and watchlist follow the main currency too. Their prices are USD today.

**Import**

- [ ] The bank is recognised from the header. An unknown file is refused with a reason and nothing is saved.
- [ ] The preview shows each row as new, already saved, skipped, or needing a category.
- [ ] Only completed Revolut rows are saved. Pending and reverted ones are counted as skipped.
- [ ] Balance check: where the file has a running balance, each row must lead to the next. If not, the preview says where it breaks and saving needs a confirmation.
- [ ] Uploading the same file again saves nothing. Two real purchases with identical data in one file are both kept.
- [ ] An import can be undone, which removes exactly the rows it added.
- [ ] The file itself is never stored or logged.
- [ ] No personal data is saved, see Privacy. The preview shows the full text of a row, so that the user can recognise it.

**Categories**

- [ ] Defaults, shown in both languages: salary, other income, housing and utilities, groceries, eating out, transport, shopping, subscriptions, health, other, investing, own transfer. Users can add their own.
- [ ] Each category is income, spending, investing or transfer; spending is also fixed or flexible.
- [ ] Correcting a row offers to apply it to all rows of the same shop or the same partner, past and future.
- [ ] Currency exchanges are own transfers. So is a pair of equal and opposite amounts on two own accounts within three days; the preview shows the pair and lets the user undo it.

**Cash flow screen**

- [ ] Under the title: until which day each account has data. A month in which an account ends early is marked as not complete everywhere it appears.
- [ ] Saved and total net worth (with the gain) are large. Money in, money out, invested and runway follow in one line.
- [ ] Sankey, then What changed: the categories sorted by their difference from the average of the three months before. Money in and out for six months. Net worth per month, split into cash and portfolio.
- [ ] Every category opens its payments, where the category can be corrected.
- [ ] A button hides all amounts, for use where others can see the screen. The choice is remembered on the device.
- [ ] The accent colour is only for things that can be pressed. Spending has its own colour. Warnings are an icon and words.
- [ ] Period: month, quarter, year or custom. Filter by account.
- [ ] Usable from 360 px. On a phone the Sankey is left out, because its labels do not fit; What changed takes its place.
- [ ] Loading, empty and error states, texts in English and Hungarian.

### P1: soon after

- [ ] Recurring payments: at least three payments to the same shop 26 to 35 days apart, or two about a year apart, within 20% of each other. Shows the next date, the yearly cost and price rises.
- [ ] Worth a look: a category more than 25% above its average, the same amount at the same shop twice within a day, a price rise. Shown right under the figures, each with a link to what it is about.
- [ ] Top places, and average spending by weekday.
- [ ] Search across all transactions.

### P2: keep possible

- More banks, budgets, savings goals, export.

## Definitions

| Figure | Meaning |
|---|---|
| Money in | Income categories |
| Money out | Spending categories, refunds deducted |
| Saved | Money in − money out |
| Savings rate | Saved ÷ money in; not shown without income |
| Invested | Investing categories, money taken back deducted. Part of what was saved, not of spending |
| Cash runway | Balance of all accounts ÷ average money out of the last six full months, or fewer if there are fewer |
| Total net worth | Balance of all accounts + portfolio value |
| Net worth gained | Net worth at the end − at the start of the period |

**Sankey:** income categories → money in → the eight largest spending categories, the rest as Other, Invested, Kept as cash. When more went out than came in, "From savings" is added on the left so both sides stay equal.

**Net worth in the past:** the app stores only the latest price of an asset, so past portfolio values cannot be worked out. A nightly job saves the portfolio value from the day this ships. For an earlier start the screen shows the change in cash only, and says so.

Example, with the job running since 10 January 2027:

| Selected period | Cash | Portfolio | Shown |
|---|---|---|---|
| 2026 | 1,000k → 1,420k | unknown | +420k Ft, "cash only, portfolio tracked since 10 January 2027" |
| February 2027 | 1,450k → 1,500k | 3,180k → 3,300k | +170k Ft |

## Data

Flyway migrations, amounts as `numeric`, not floating point.

| Table | Holds |
|---|---|
| `exchange_rate` | day, currency, rate to the euro |
| `users.main_currency` | default HUF |
| `bank_account` | user, bank, currency, a name given by the user, keyed hash of the account number |
| `statement_import` | account, time, period, number of rows |
| `bank_transaction` | account, import, date, amount, fee, kind (card, transfer, exchange, other), shop, keyed hash of the partner, balance after, category, fingerprint |
| `category`, `category_rule` | per user; a rule is for a shop name or for a partner hash |
| `portfolio_snapshot` | user, day, value, currency |

- **Fingerprint:** a keyed hash of the row's own data plus its number among identical rows in the file, unique per account. Revolut exports have no transaction id.
- **Deleting a user** in the admin app must delete all of this too; today it knows only the existing tables.

## API

All limited to the signed-in user.

| | |
|---|---|
| `POST /api/statements/preview` | reads the file, saves nothing |
| `POST /api/statements` | the same file again plus the choices from the preview; nothing is kept in between |
| `DELETE /api/statements/{id}` | undo |
| `GET /api/transactions`, `PUT /api/transactions/{id}/category` | list, correct |
| `GET /api/cashflow?from=&to=&account=` | all figures of the screen, converted on the server |
| `GET`, `POST`, `PUT`, `DELETE /api/categories` | |
| `PUT /api/user/me/currency` | |

Uploads stay under 1 MB, the current default of both nginx and Spring. A larger file gets an explanation instead of a bare error.

## Privacy

- Administrators see no transactions, balances or categories; the admin API does not change.
- **Stored:** dates, amounts, currencies, balances, categories, and the shop name of card payments.
- **Not stored:** names of people, account numbers, card numbers, and the message of a transfer. A transfer is shown as "Transfer" with its category. A keyed hash of the partner lets a corrected category and the recurring payments work without keeping the name. Its key is an environment variable, so it is not in the database or its backups.
- If a row cannot be told apart as a card payment, it is treated as a transfer and its text is dropped.
- Nothing from a statement is ever logged.
- Tests use invented statements. The repository is public, so a real one must never be committed.
- The database backups stay unencrypted. Decided on 2026-12-29, given that no personal data is taken from the statements.

## How we know it works

- The balance worked out from imported rows matches the one in the bank's app, for both banks and every currency.
- Uploading the same three months twice changes no figure.
- By the third month at least 90% of the rows get their category without help.
- The Cash flow screen is what gets opened instead of a manual sum. If it is not used after two months, stop before P1.

## Open questions

| Question | Who | Blocks |
|---|---|---|
| Sample of each export. The Revolut columns are known only from third-party tools (`Type, Product, Started Date, Completed Date, Description, Amount, Fee, Currency, State, Balance`); for OTP there is no reliable description | owner | the parsers |
| Is the Revolut fee included in the amount? | sample | the parsers |
| Does OTP also offer XML? It would be more stable than its CSV | owner | no |
| Do the exports tell card payments and transfers apart? Dropping personal data depends on it | sample | the parsers |

## Delivery

One PR each, each leaving the app working:

1. Exchange rates, main currency, existing screens converted, nightly portfolio snapshot. **Needs no sample files, can start now**, and the net worth history starts with it.
2. Accounts, Revolut and OTP parsers, preview, save, undo.
3. Categories, rules, own transfers.
4. Cash flow screen and the payments of a category.
5. Net worth.
6. P1.

New screens are loaded only when opened: the start bundle is 1.04 MB, right at the limit where the build fails. Charts are plain HTML and SVG as in #122, including the Sankey, so there is no chart library.
