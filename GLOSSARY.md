# Portfolio Manager

Tracks what a person owns in investments and at the bank, and how that changes over time.

## People and accounts

**User**:
A person who signs in to the app.
_Avoid_: Account, profile

**Account**:
A bank account or an investment account, when either is meant.

**Bank account**:
An account at OTP or Revolut, in exactly one currency.

**Pocket**:
Money set aside inside a bank account, with a name. Revolut calls all pockets of an account together Savings and gives one balance for them.
_Avoid_: Vault, savings account

**Shared pocket**:
A pocket that others put money into and take it out of as well. The rest of its bank account stays the user's own.

**Confirmed balance**:
The balance the user gives for the last day of an OTP statement, because OTP writes none. The other balances of the account are worked out from it.

**Balance difference**:
How far a confirmed balance is from the expected one. It is neither income nor spending.
_Avoid_: Correction

**Joint account**:
A bank account the user shares with someone else. It has its own view and is not part of any personal figure.
_Avoid_: Shared account

**Contribution**:
Money paid into a joint account, by the user or by others. What goes back to the user makes theirs less. It is neither income nor spending of the joint account.

**Investment account**:
A place where holdings are kept: an IBKR account, a TBSZ at IBKR, or Manual for everything entered by hand.
_Avoid_: Broker account, depot

## What a user owns

**Holding**:
How much of one security or cryptocurrency an investment account has.
_Avoid_: Position, asset

**Portfolio**:
All holdings of a user, without any cash.
_Avoid_: Investments (as a figure)

**Cash**:
The balances of all bank accounts except joint ones.

**Broker cash**:
Uninvested money in an investment account, Manual included.
_Avoid_: Cash (without "broker")

**Money on the way**:
Money that has left a bank account for an IBKR account whose data ends before the transfer, or for an investment account the user has not named yet.

**Not in the bank statement yet**:
Money that an investment account already shows as received or spent, while the bank data ends before the payment. The opposite of money on the way.

**Money in transit**:
Broker cash and money on the way together, less what is not in the bank statement yet.

**Tracked net worth**:
Cash, broker cash, money on the way and portfolio together, less what is not in the bank statement yet. Loans, property, physical cash and accounts not in the app are not part of it.
_Avoid_: Total net worth, wealth

**Saved day**:
A holding as it was on one day: how much of it there was and its price. Net worth of the past is worked out from these.
_Avoid_: Snapshot (in the app)

## How it changes

**Sale**:
A holding in Manual, or part of it, sold on a day at a price. The saved days before it stay as they are.

**Entered by mistake**:
A quantity in Manual that was wrong from the start, too high or too low. Putting it right changes the saved days too, but never their prices.

**Newly tracked**:
Value that appears because something already owned was added to the app, the user's own money that came from an account that is not in it, or something that was paid for without going through a bank account in it. It is not a gain.

**Moved out of tracking**:
The user's own money sent to an account that is not in the app. It is neither spending nor a loss.

**Category**:
What a bank transaction was for. It is income, spending, investing or a transfer; spending is also fixed or flexible. It counts everything in its subcategories too.

**Subcategory**:
A part of a category that the user adds, such as Fuel in Car. It has the type of its category, but is fixed or flexible by itself, and has no subcategories.
_Avoid_: Child category, group, tag

**Whole category**:
A category with everything in its subcategories. The category itself is what is in none of them.

**Partner**:
The person or company on the other side of a transfer. Money sent to a partner and money received from them are categorised separately.
_Avoid_: Counterparty, recipient

**Short name**:
A partner's name reduced to the first letter of each part, such as O*** Zs***. Companies keep their full name.
_Avoid_: Masked name, initials

**Default category**:
A category every user has and nobody can change. Its name depends on the language.

**Remembered category**:
The category that all transactions of the same shop, partner or kind get, past and future, after the user chose it for one of them. Contributions never get one.
_Avoid_: Rule (in the app)

**Suggested category**:
A category the app proposes for a shop. It counts only once the user confirms it.

**Decide each time**:
What the user says of a shop or partner whose transactions belong to different categories. The app then neither remembers nor suggests one.

**Excluded**:
What the user says of a single transaction that should be in no figure of the cash flow, for example because it would distort the averages. It keeps its category. The balances and the tracked net worth still have it, because the money really came or went.
_Avoid_: Ignored, hidden, deleted

**Own transfer**:
Money moved between accounts of the same user, joint accounts excluded. It is neither income nor spending.

**Pair**:
The two transactions of money moved between two bank accounts of the user, one on each side. The user can undo it.

**Split bill**:
A payment that the user made for others too, with the money they paid back for it. It is excluded, or included again, as a whole.
_Avoid_: Shared payment

**Paid back**:
What the user says of money received that was for a split bill. It counts as the payment does, so it makes the spending of its category less and is no income.
_Avoid_: Refund (that comes from the shop), reimbursed, settled

**Own part**:
What a payment cost the user after what was paid back for it.
_Avoid_: Share, net amount

**Invested**:
Money moved from bank accounts to investment accounts, less what was taken back. Part of what was saved.

**Gain**:
The change in value of a holding against what was paid for it, exchange rate changes included.
_Avoid_: Profit, return
