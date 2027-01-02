# Bank statements and cash flow (#185)

Terms are defined in [GLOSSARY.md](../../../GLOSSARY.md).

Screens, drawn on a private canvas: Overview, Payments of a category, Upload and review for Revolut and for OTP, Recurring and habits, Joint account, Net worth special cases, Overview on a phone.

## Problem

The app knows what the portfolio is worth, but not whether money is being saved, where it goes, or what everything together is worth. That information sits in OTP and Revolut statements, in several currencies, and today has to be added up by hand.

## Goals

- One screen answers for any period: how much came in, went out, was saved and was invested.
- Tracked net worth, and how much it grew in the selected period, in a currency the user picks.
- A month of statements is uploaded and categorised in a few minutes, and less each month, because corrections are remembered.
- The figures can be trusted: every import is checked against the balances in the statement, or against the one the user confirms where the file has none.

## Not in scope

| | Why |
|---|---|
| Live bank connection | Needs a licensed provider; files are enough to prove the value |
| PDF statements, AI reading | PDF layouts break often; bank data would leave the server |
| Budgets and savings goals | Separate feature, better designed once real data is in |
| Banks other than OTP and Revolut | One more parser later |
| Broker statements | #187 |
| Sharing the joint view with a second user | Needs permissions between users; it belongs to the user who uploads it |
| Loans, property, physical cash, accounts typed in by hand | The screen says they are not included |

## Approaches

| | Trade-off |
|---|---|
| **A. One ready-made parser per bank (chosen)** | No setup for the user; a bank changing its format needs a code change |
| B. The user maps the columns | Any bank works, but every user has to understand their file |
| C. AI reads any file | Least code, sends bank data to an outside service |

## User stories

1. As a user, I upload an OTP Excel file or a Revolut CSV and see what will be saved before anything is saved.
2. As a user, I upload overlapping files without counting anything twice.
3. As a user, I correct a category once, and the same shop is right next time.
4. As a user with several currencies, I pick one main currency and see everything in it.
5. As a user, money I move between my own accounts is not shown as income or spending.
6. As a user, I see on a Sankey where this month's money went.
7. As a user, I see my recurring payments and which of them got more expensive.
8. As a user, I can undo an import, or delete an account with all its transactions.
9. As a user with a joint account, I see its spending in a view of its own, and who paid in how much.

## Requirements

### P0: the first version

**Currencies** (shared with #187, built first)

- [ ] The main currency is chosen on Profile. The default is HUF, for existing users too, so the current screens change from dollars to forints with this release.
- [ ] Every amount is stored in its own currency and converted only for display.
- [ ] Rates are the ECB daily reference rates. A transaction uses the rate of its day, a balance that of the last day of the period. On days without a rate, the last earlier one.
- [ ] If the ECB cannot be reached, the stored rates are used and the screen says how old they are.
- [ ] Holdings, overview and watchlist follow the main currency too. Their prices are USD today, and so are all purchase prices entered so far.
- [ ] Gain includes exchange rate changes: the cost is converted at the rate of the purchase day, the value at today's. An opened holding also shows the gain in its own currency.

**Import**

- [ ] The bank is recognised from the header. An unknown file is refused with a reason and nothing is saved.
- [ ] A Revolut file names neither its account nor its owner, and a joint one looks like a personal one. The user picks the account at upload; if the balances do not continue those already saved for it, the preview warns that it may be the wrong one.
- [ ] Current and Savings in one Revolut file are one account. Savings are its pockets. Each of the two has its own balance, which is checked on its own.
- [ ] A pocket gets its name from the rows that put money in. Money taken out does not say from which pocket, so it is shown as not named and the user can name it. Only the balance of all pockets together is exact.
- [ ] A move to or from a pocket is shown once and is neither income nor spending.
- [ ] The user can mark a pocket as shared. Money added by someone else is marked, without their name, and the user can correct it.
- [ ] OTP gives the period and the filter above the table. If the filter holds more than the dates, the preview warns that rows may be missing.
- [ ] An Excel file is read with a limit on its unpacked size, and formulas and links in it are ignored.
- [ ] The preview shows each row as new, already saved, skipped, or needing a category.
- [ ] Only completed Revolut rows are saved. Pending and reverted ones are counted as skipped.
- [ ] Balance check: where the file has a running balance, each row must lead to the next. If not, the preview says where it breaks and saving needs a confirmation.
- [ ] OTP has no balances. The user types in the current one at the first import, and the others are worked out from the rows. Later imports show the expected balance to confirm or correct; a correction is kept as a visible difference, not as income or spending.
- [ ] Uploading the same file again saves nothing. Two real purchases with identical data in one file are both kept.
- [ ] An import can be undone, which removes exactly the rows it added.
- [ ] The file itself is never stored or logged.
- [ ] No personal data is saved, see Privacy. The preview shows the full text of a row, so that the user can recognise it.

**Categories**

- [ ] Defaults, shown in both languages: salary, other income, housing and utilities, groceries, eating out, transport, shopping, subscriptions, health, other, investing, own transfer. Users can add their own.
- [ ] Each category is income, spending, investing or transfer; spending is also fixed or flexible.
- [ ] A category, a default one too, can have subcategories the user adds, such as Car > Fuel. One level only. A subcategory has the type of its category, and is fixed or flexible by itself. A transaction has either a category or one of its subcategories, and everything can be remembered for both. A category can be moved into another one of the same type and back out, with its transactions and what is remembered. It can be deleted only without subcategories.
- [ ] Correcting a row offers to apply it to all rows of the same shop or the same partner, past and future. For a partner, money sent and money received are remembered separately.
- [ ] Sort out categories: a page with one line per shop, partner or kind without a category, so that they are not categorised one by one. A choice is saved at once, always remembered, and can be undone.
- [ ] A shop or partner can be marked as decide each time. The Categories page lists everything that is remembered, to change or forget it.
- [ ] The app suggests a category for well-known shops. Saving an upload confirms the suggestions the user left in the preview.
- [ ] Currency exchanges are own transfers. So are two opposite rows on own accounts: at Revolut with the same start time, also when the currencies and so the amounts differ; between banks with equal amounts within three days. The preview shows the pair and lets the user undo it.
- [ ] OTP shows a Revolut top-up as a card payment to Revolut. It is an own transfer, also when no matching row is found, unless it pairs with a row on a joint account.
- [ ] An own transfer to an account that is not in the app is not spending. It is listed as moved out of tracking.
- [ ] Incoming money can be given a spending category, and then reduces it.
- [ ] Money paid back for a split bill is linked to its payment. It has the category of the payment, also when that changes, needs none of its own, and is no income and no contribution. More cannot be paid back than the payment cost.
  - The app suggests it for money from a person that is a half, a third or a quarter of a card payment made at most seven days before on the same account. What is further apart fits about as often by chance. Rounding up or down to whole forints, or to cents, still fits. Nothing is linked until the user confirms it. If several payments fit, the user chooses one. Saying that it is no split bill ends the suggestion, and so does a category the user chooses, unless it is the one remembered for the person.
  - By hand, any money received by transfer can be linked to an earlier card payment or transfer, in the same currency, on any personal account or on the same joint account. The payments of the last 60 days before the money came are offered, the likely ones first and marked as such.
  - Nothing is remembered for the person. A link can be undone, and it ends with its payment. What the money was before counts again: its category, whether it was excluded, and its pair if it was an own transfer.
  - A payment without a category is counted and can be sorted out also in a later month in which money was paid back for it.
  - The net worth and its gain do not depend on links. The runway does, because less was spent.
  - The payment shows what was paid back and the own part, the money its payment. Money paid back in a later month reduces the category in that month.
- [ ] For an investing transfer the user says which investment account it went to.

**Cash flow screen**

- [ ] Under the title: until which day each account has data. A month in which an account ends early is marked as not complete everywhere it appears. So is one that a hole of more than 14 days between two statements takes more than 3 days of.
- [ ] Saved and tracked net worth (with the gain) are large. The screen says what tracked net worth leaves out. Money in, money out, invested and runway follow in one line.
- [ ] Sankey, then What changed: the categories sorted by their difference from the average of the three months before. Money in and out for six months. Net worth per month, split into cash and portfolio.
- [ ] Every category opens its payments, where the category can be corrected.
- [ ] A category counts everything in its subcategories once, and opens to show each of them and what is in the category itself. What changed has whole categories only, and so does the Sankey until a button shows the subcategories. The payments of a category include those of its subcategories and can be narrowed to one.
- [ ] A button hides all amounts, for use where others can see the screen. The choice is remembered on the device.
- [ ] The accent colour is only for things that can be pressed. Spending has its own colour. Warnings are an icon and words.
- [ ] Period: month, quarter, year or custom, starting with the month of the newest data. Filter by account.
- [ ] Transactions without a category or an exchange rate are in no figure, and the screen says how many there are.
- [ ] The user can exclude any single transaction and include it again, in the list of transactions and in the payments of a category. It is then in no figure, fee and runway included, but stays in the lists, marked as excluded, and needs no category. An investment still needs the place it went to, because the net worth has it. It keeps its category, nothing is remembered for its shop or partner, and uploading the statement again changes nothing. Of a pair only the side that was excluded is, but a split bill is excluded as a whole.
- [ ] The screen says how many transactions of the period are excluded and leads to exactly those: with one link, or with one for each account if there is a joint account, because the other view has its own. Balances, net worth and its gain do not change, because the money really came or went, and the screen says so.
- [ ] Usable from 360 px. On a phone the Sankey is left out, because its labels do not fit; What changed takes its place.
- [ ] Loading, empty and error states, texts in English and Hungarian.

**Joint account**

- [ ] An account can be marked as joint. It then has its own Cash flow view and is left out of all personal figures, net worth and runway included.
- [ ] In the personal view, money moved to it is spending in the category Joint account; money moved back reduces that category.
- [ ] The joint view has the Cash flow screen without invested, runway and net worth, and adds how much the user and others paid in.
- [ ] A payment in counts as the user's own when it pairs with a row on one of their accounts, or when it is a top-up they mark as theirs. All others are shown together as other contributions, without a name.
- [ ] A pair goes before the mark, and the mark before the category. Without either, a payment in with an income or spending category is that income or refund, and no contribution. Only a category chosen for that payment itself counts: nothing remembered or suggested is applied to money paid into a joint account.
- [ ] The user can say that someone else paid it in, which takes back the mark and the category of that payment.
- [ ] Money sent back to the user, also by topping up Revolut by card, makes their contribution less. What is invested from a joint account is spending there.
- [ ] The balance shown is that of the newest data, whatever the period is.

**Net worth**

- [ ] Every night the quantity and price of each holding are saved, see [ADR 0001](../../adr/0001-snapshot-per-holding.md).
- [ ] Newly tracked value and money moved out of tracking are shown on their own and are not part of the gain.
- [ ] A purchase counts from the day it was bought at what it cost, until it is saved for the first time, whenever it is entered. This needs bank data or saved days from that day on, or at most three days later. If it was bought before the first saved day, what it was worth more when it was added is newly tracked. Anything bought before anything was tracked is newly tracked at its value on its own first saved day.
- [ ] What was on an account when its data starts, and money from an own account that is not in the app, are newly tracked too.
- [ ] A transfer between accounts in the app of which only one side is in the period, or in a statement, is shown on its own and is neither gain nor loss.
- [ ] What was sold of a holding before it was saved counts like the holding: a purchase at its cost until the sale, anything else as newly tracked at the price it was sold for.
- [ ] Cash before the first day of bank data is not known.
- [ ] Net worth is of all personal accounts together, so it is not shown when one account is chosen.
- [ ] Correcting a wrong quantity corrects all saved days of the holding too. Their prices stay.
- [ ] Money sent to an IBKR account whose data ends before the transfer is shown as on the way and still counted.
- [ ] Money that has arrived in an investment account, or paid for a manual purchase, but is not in the bank data yet is taken off cash and shown as not in the bank statement yet. The user can say that it came from a bank that is not in the app.

**Manual holdings**

- [ ] Deleting or reducing a holding asks whether it was sold or a mistake. A sale needs a date and a price; a mistake is corrected in the past too.
- [ ] Manual has a cash balance: transfers to it and sales add, purchases and transfers back subtract.
- [ ] A purchase the balance does not cover is treated as paid from a bank account until the bank data covers its date. If no transfer is found by then, the missing part is newly tracked.
- [ ] A transfer that the bank books up to three days after a purchase pays for it. Until then the purchase is not in the bank statement yet.
- [ ] The bank data covers a purchase once it goes three days further on every account that money was invested from, or on all if it never was. An account that is no longer used can hold this up; saying that the purchase was paid from outside ends it.
- [ ] The cash of Manual is in dollars, like all prices there, and never less than zero. Transfers are converted at the rate of their day. Money on the way stays at what was sent.
- [ ] More money back from an investment account than it had is newly tracked.
- [ ] Money sent to an investment account the user has not named is on the way.

### P1: soon after

- [ ] Recurring payments: at least three payments to the same shop 26 to 35 days apart, or two about a year apart, within 20% of each other. Shows the next date, the yearly cost and price rises.
- [ ] Worth a look: a category more than 25% above its average, the same amount at the same shop twice within a day, a price rise. Shown right under the figures, each with a link to what it is about.
- [ ] Top places, and average spending by weekday.
- [ ] Search across all transactions: by shop, partner, pocket or category, whatever the capital letters and accents. Filters by account, days, category with its subcategories or a single one, direction, amount, missing category and exclusion, and an order by day or amount, can be added to it.
  - The filters and the order are in the address of the page. The text is not, because it can be a name; it is also sent in the body of the request and never logged.
  - Amounts are filtered without their sign in the currency of the account, as the list shows them. They are ordered without their sign in the main currency, those without an exchange rate last.
  - Money in and out is by the sign of the amount. Unlike on the Cash flow screen it includes own transfers and moves to and from pockets, and the page says so.

### P2: keep possible

- More banks, budgets, savings goals, export.

## Definitions

| Figure | Meaning |
|---|---|
| Excluded | In none of the figures below except tracked net worth and what it gained |
| Money in | Income categories |
| Money out | Spending categories, refunds deducted, and the fees of all categorised transactions, own transfers included |
| Saved | Money in − money out |
| Savings rate | Saved ÷ money in; not shown without income |
| Invested | Investing categories, money taken back deducted. Part of what was saved, not of spending |
| Cash runway | Cash, so personal bank accounts only, ÷ average money out of the last six full months, or fewer if there are fewer |
| Tracked net worth | Cash + broker cash + money on the way + portfolio, less what is not in the bank statement yet |
| Net worth gained | Tracked net worth at the end − at the start of the period − newly tracked + moved out of tracking + what left one own account and is not on the other one yet |

**Sankey:** income categories → money in → the eight largest spending categories, the rest as Other, Invested, Kept as cash. When money out and invested together are more than money in, "From savings" is added on the left so both sides stay equal. Fees and the default category Other are part of the rest. A category with more refunds than spending, and money taken back from investments, are on the left. A button adds a column with the subcategories of each category and what is in the category itself, at most six parts with the smallest subcategories together; a category with a negative part is not split. A band is never thinner than 2 pixels, which the thicker ones make up for.

**What changed:** spending per category in one calendar month, against the average of the three months before. Months without all statements are not compared, because they would look cheap; the screen names those that are. The largest difference comes first, whether more or less was spent.

**Net worth in the past:** the app stores only the latest price of an asset, so past portfolio values cannot be worked out. A nightly job saves every holding from the day this ships. For an earlier start the screen shows the change in cash plus what was invested, and says that market gains are missing.

Example, with the job running since 10 January 2027:

| Selected period | Cash | Invested | Portfolio | Shown |
|---|---|---|---|---|
| 2026 | 1,000k → 1,420k | 300k | unknown | +720k Ft, "without market gains, portfolio tracked since 10 January 2027" |
| February 2027 | 1,450k → 1,500k | 80k | 3,180k → 3,300k | +170k Ft |

## Data

Flyway migrations, amounts as `numeric`, not floating point.

| Table | Holds |
|---|---|
| `exchange_rate` | day, currency, rate to the euro |
| `users.main_currency` | default HUF |
| `bank_account` | user, bank, currency, a name given by the user, personal or joint, keyed hash of the account number (OTP only) |
| `confirmed_balance` | import, day, whether the day was over at the export, balance given by the user. The difference to the expected one is worked out, so that it goes away once missing rows are uploaded |
| `statement_import` | account, time, period, number of rows |
| `bank_transaction` | account, import, date, amount, fee, kind (card, transfer, exchange, cash, fee, interest), start time, shop, keyed hash of the partner, balance after (Revolut), category, for an investment whether it went to IBKR or to Manual, whether the user said that they paid it into the joint account, whether they excluded it, the payment it was paid back for, whether they said that it is no split bill, OTP's own id or a fingerprint |
| `category`, `category_rule` | the default categories are shared by all users, their own are per user; a subcategory has the category it is in and always belongs to a user, also in a default one; a rule is per user, for a shop name, for a partner hash, or for the kind of a transaction that names neither (bank fees, interest, cash) |
| `transfer_pair` | the outgoing and the incoming transaction, whether the user has undone it |
| `holding_snapshot` | user, day, holding, quantity, price, currency, date of the price |
| `manual_sale` | user, holding, asset, date, quantity, price, currency, purchase price and date. Kept when the holding is gone |

- **Finding duplicates:** OTP gives every row a unique id. Revolut has none, so there it is a fingerprint: a keyed hash of the row's own data plus its number among identical rows in the file, unique per account.
- **Deleting a user** in the admin app must delete all of this too; today it knows only the existing tables.

## API

All limited to the signed-in user.

| | |
|---|---|
| `POST /api/statements/preview` | reads the file, saves nothing |
| `POST /api/statements` | the same file again plus the choices from the preview; nothing is kept in between |
| `DELETE /api/statements/{id}` | undo |
| `GET /api/transactions`, `PUT /api/transactions/{id}/category` | list with filters, correct |
| `POST /api/transactions/search` | the same list with a text to search for |
| `DELETE /api/transactions/{id}/pair` | undo an own transfer |
| `PUT /api/transactions/{id}/contribution` | who paid it into the joint account |
| `GET /api/transactions/{id}/payments` | what money received can have been paid back for |
| `PUT`, `DELETE /api/transactions/{id}/paid-back-for` | link it to one of them, undo the link |
| `PUT /api/transactions/{id}/split-declined` | suggest no payment for it any more |
| `PUT /api/transactions/{id}/excluded` | keep it out of the figures, or include it again |
| `GET /api/cashflow?from=&to=&account=&joint=` | all figures of the screen, converted on the server |
| `GET /api/cashflow/categories/{id}?from=&to=&account=&joint=&page=` | the payments of a category, with its total, average and last six months |
| `GET`, `POST`, `PUT`, `DELETE /api/categories` | |
| `PUT /api/user/me/currency` | |

Uploads stay under 1 MB, the current default of both nginx and Spring. A larger file gets an explanation instead of a bare error.

## Privacy

- Administrators see no transactions, balances or categories; the admin API does not change.
- **Stored:** dates, amounts, currencies, balances, categories, the shop name of card payments, the names of pockets, the full name of a partner that is clearly a company, and the short name of any other partner, see [ADR 0002](../../adr/0002-short-names-of-partners.md).
- **Not stored:** full names of people, account numbers, card numbers, and the message of a transfer. A transfer is shown with the name of its partner as far as it is stored, and its category. A keyed hash of the partner lets a corrected category and the recurring payments work without keeping the name. Its key is an environment variable, so it is not in the database or its backups.
- If a row cannot be told apart as a card payment, it is treated as a transfer and its text is dropped.
- Whether someone else added money to a pocket is stored, but not who.
- Nothing from a statement is ever logged.
- Tests use invented statements. The repository is public, so a real one must never be committed.
- The database backups stay unencrypted. Decided on 2026-12-29, given that no personal data is taken from the statements.

## How we know it works

- The balance worked out from imported rows matches the one in the bank's app, for both banks and every currency.
- Uploading the same three months twice changes no figure.
- By the third month at least 90% of the rows get their category without help.
- The Cash flow screen is what gets opened instead of a manual sum. If it is not used after two months, stop before P1.

## The files

Checked on 2026-12-30 with real exports, which stay outside the repository.

| | OTP | Revolut |
|---|---|---|
| Format | Excel, one sheet, table below a block with account, period and filter | CSV, UTF-8, one file per currency |
| Columns | `Számlaszám, Ellenoldali számlaszám, Ellenoldali név, Forgalom típusa, Közlemény, Tranzakció kategória, Banki azonosító, Tranzakció időpontja, Könyvelés dátuma, Összeg, Devizanem` | `Type, Product, Started Date, Completed Date, Description, Amount, Fee, Currency, State, Balance` |
| Order | newest first | oldest first |
| Row id | `Banki azonosító` | none |
| Balance | none | after each completed row, per product |
| Fee | a row of its own | not included in the amount: balance = previous + amount − fee |
| Card payments | type `VÁSÁRLÁS KÁRTYÁVAL`, shop in `Ellenoldali név`, card number in `Közlemény` | type `Card Payment`, shop in `Description` |
| Transfers | names, account numbers and free text | name in `Description` |
| Pockets | none | product `Savings`: `To pocket HUF <name> from HUF`, `Pocket Withdrawal`, `Transfer from <person>` for money others add, `Transfer from <person> & <person>` from a joint account, currency exchanges, card payments. The first two have an opposite `Current` row with the same start time |

OTP is supported in HUF only. A file in another currency is refused with a reason.

## Delivery

One PR each, each leaving the app working:

1. Exchange rates, main currency, existing screens converted, nightly snapshot of each holding. **Needs no sample files, can start now**, and the net worth history starts with it.
2. Sales and corrections of manual holdings. Needs no sample files either.
3. Accounts, Revolut and OTP parsers, preview, save, undo.
4. Categories, rules, own transfers.
5. Cash flow screen and the payments of a category, then the same for a joint account.
6. Net worth, with Manual cash.
7. P1.

#187 follows after this.

New screens are loaded only when opened: the start bundle is 1.04 MB, right at the limit where the build fails. Charts are plain HTML and SVG as in #122, including the Sankey, so there is no chart library.
