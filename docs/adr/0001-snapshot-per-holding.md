# Save a snapshot of every holding, not one total per user

The app keeps only the latest price of an asset, so past values cannot be worked out afterwards. Every night we save the quantity, price and currency of each holding, and work out totals from those rows.

One total per user would be less data, but it could not explain why net worth moved, be split by account, be shown in another currency without mixing rates, or be put right after a wrong quantity is corrected. History that was not saved in this form cannot be recovered later, so it is saved this way from the first version.

A correction changes the quantity in all saved days of the holding. Days before the purchase date are among them only if that date was edited, so they were just as wrong. The saved prices never change.

A sale lowers the quantity in the saved days from its own date on, also when it is entered later. The days before it keep what was sold later, also when the rest of the holding is corrected or deleted as a mistake. Saved days are never deleted with the holding: where nothing was held, their quantity is 0.
