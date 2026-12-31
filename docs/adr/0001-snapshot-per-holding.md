# Save a snapshot of every holding, not one total per user

The app keeps only the latest price of an asset, so past values cannot be worked out afterwards. Every night we save the quantity, price and currency of each holding, and work out totals from those rows.

One total per user would be less data, but it could not explain why net worth moved, be split by account, be shown in another currency without mixing rates, or be put right after a wrong quantity is corrected. History that was not saved in this form cannot be recovered later, so it is saved this way from the first version.

A correction changes the quantity in the saved days, from the purchase date on. The saved prices never change.

A sale lowers the quantity in the saved days from its own date on, also when it is entered later. A holding that is sold completely, or deleted as a mistake, keeps its saved days with a quantity of 0.
