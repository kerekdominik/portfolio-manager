# Save partners of transfers under a short name

At first no name from a transfer was saved, only a keyed hash. The user could then not tell whose transfers they were categorising. We now save the first letter of each part of the name and three stars, such as O*** Zs***, and the full name only when it ends in a company form such as Kft., Zrt. or Ltd.

The full name of everyone would be easier to recognise, but the database backups are not encrypted, and those people never agreed to be in this app. A short name together with dates and amounts is still personal data; we accept that, because without it most transfers stay without a category.

- The number of stars is always three, so it does not tell how long the name is.
- When it is not clear that a partner is a company, the name is shortened. That includes sole traders (e.v.), whose business name is their own.
- The hash stays what transactions are matched by, because two people can have the same short name.
- A name that was not saved cannot be recovered later. Older transactions get theirs when any statement with the same partner is uploaded again, because the hash is the same.
