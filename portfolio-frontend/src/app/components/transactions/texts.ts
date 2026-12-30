import { addTexts } from '../../core/i18n/i18n';

/** Kept out of the start bundle: these texts are loaded with the screens that import this file. */
const en = {
  'transactions.title': 'Transactions',
  'transactions.upload': 'Upload a statement',
  'transactions.account': 'Account',
  'transactions.allAccounts': 'All accounts',
  'transactions.joint': 'joint',
  'transactions.loading': 'Loading your transactions',
  'transactions.loadFailed': 'Your transactions could not be loaded.',
  'transactions.empty': 'You have no transactions yet. Upload a bank statement to add them.',
  'transactions.emptyAccount': 'This account has no transactions yet.',
  'transactions.more': 'Show more',
  'transactions.moreFailed': 'More transactions could not be loaded. Please try again.',
  'transactions.transfer': 'Transfer',
  'transactions.exchange': 'Currency exchange',
  'transactions.card': 'Card payment',
  'transactions.fee': 'Fee {amount}',

  'upload.title': 'Upload a statement',
  'upload.back': 'Back to transactions',
  'upload.hint': 'Choose the CSV file exported from Revolut, up to 1 MB. You see every row before anything is saved.',
  'upload.privacy': 'The file is not stored. Only card payments keep their text, names of people are never saved.',
  'upload.file': 'Statement file',
  'upload.loading': 'Loading your accounts',
  'upload.loadFailed': 'Your accounts could not be loaded.',
  'upload.readFailed': 'The statement could not be read. Please try again.',
  'upload.tooLarge': 'The file is larger than 1 MB. Export a shorter period from Revolut.',
  'upload.saveFailed': 'The statement could not be saved. Please try again.',
  'upload.current': 'Current',
  'upload.savings': 'Savings',
  'upload.account': 'Save to',
  'upload.choose': 'Choose an account',
  'upload.newAccount': 'New account',
  'upload.name': 'Account name',
  'upload.joint': 'Joint account, shared with someone else',
  'upload.sameAccount': 'Choose a different account for each part of the statement.',
  'upload.counts': '{new} new · {saved} already saved · {skipped} skipped',
  'upload.skippedHint': 'Skipped rows are pending or reverted, so they are not saved.',
  'upload.date': 'Date',
  'upload.text': 'Text',
  'upload.amount': 'Amount',
  'upload.status': 'Status',
  'upload.isNew': 'New',
  'upload.isSaved': 'Already saved',
  'upload.isSkipped': 'Skipped',
  'upload.showAll': 'Show all {count} rows',
  'upload.nothingNew': 'There is nothing new to save in this statement.',
  'upload.working': 'Working on the statement',
  'upload.save': 'Save',
  'upload.savedOne': '1 transaction was saved.',
  'upload.savedMany': '{count} transactions were saved.',
  'upload.see': 'See the transactions'
};

export type TransactionKey = keyof typeof en;

const hu: Record<TransactionKey, string> = {
  'transactions.title': 'Tranzakciók',
  'transactions.upload': 'Kivonat feltöltése',
  'transactions.account': 'Számla',
  'transactions.allAccounts': 'Minden számla',
  'transactions.joint': 'közös',
  'transactions.loading': 'Tranzakciók betöltése',
  'transactions.loadFailed': 'A tranzakciókat nem sikerült betölteni.',
  'transactions.empty': 'Még nincs tranzakciód. Tölts fel egy bankszámlakivonatot a hozzáadásukhoz.',
  'transactions.emptyAccount': 'Ezen a számlán még nincs tranzakció.',
  'transactions.more': 'Továbbiak',
  'transactions.moreFailed': 'A további tranzakciókat nem sikerült betölteni. Próbáld újra.',
  'transactions.transfer': 'Átutalás',
  'transactions.exchange': 'Pénzváltás',
  'transactions.card': 'Kártyás fizetés',
  'transactions.fee': 'Díj: {amount}',

  'upload.title': 'Kivonat feltöltése',
  'upload.back': 'Vissza a tranzakciókhoz',
  'upload.hint': 'Válaszd ki a Revolutból exportált CSV-fájlt (legfeljebb 1 MB). Mentés előtt minden sort látsz.',
  'upload.privacy': 'A fájlt nem tároljuk. Csak a kártyás fizetések szövege marad meg, nevet soha nem mentünk.',
  'upload.file': 'Kivonat fájl',
  'upload.loading': 'Számlák betöltése',
  'upload.loadFailed': 'A számláidat nem sikerült betölteni.',
  'upload.readFailed': 'A kivonatot nem sikerült beolvasni. Próbáld újra.',
  'upload.tooLarge': 'A fájl nagyobb 1 MB-nál. Exportálj rövidebb időszakot a Revolutból.',
  'upload.saveFailed': 'A kivonatot nem sikerült menteni. Próbáld újra.',
  'upload.current': 'Folyószámla',
  'upload.savings': 'Megtakarítás',
  'upload.account': 'Mentés ide',
  'upload.choose': 'Válassz számlát',
  'upload.newAccount': 'Új számla',
  'upload.name': 'Számla neve',
  'upload.joint': 'Közös számla valaki mással',
  'upload.sameAccount': 'A kivonat minden részéhez másik számlát válassz.',
  'upload.counts': '{new} új · {saved} már mentve · {skipped} kihagyva',
  'upload.skippedHint': 'A kihagyott sorok függőben vannak vagy visszavonták őket, ezért nem mentjük őket.',
  'upload.date': 'Dátum',
  'upload.text': 'Szöveg',
  'upload.amount': 'Összeg',
  'upload.status': 'Állapot',
  'upload.isNew': 'Új',
  'upload.isSaved': 'Már mentve',
  'upload.isSkipped': 'Kihagyva',
  'upload.showAll': 'Mind a(z) {count} sor',
  'upload.nothingNew': 'Ebben a kivonatban nincs új menthető sor.',
  'upload.working': 'Kivonat feldolgozása',
  'upload.save': 'Mentés',
  'upload.savedOne': '1 tranzakció elmentve.',
  'upload.savedMany': '{count} tranzakció elmentve.',
  'upload.see': 'Tranzakciók megtekintése'
};

/** The reasons the backend gives, see server-hu.ts. */
const serverMessages: Record<string, string> = {
  'This is not a Revolut statement. Upload the CSV file exported from Revolut':
    'Ez nem Revolut-kivonat. A Revolutból exportált CSV-fájlt töltsd fel',
  'The statement has no transactions': 'A kivonatban nincs tranzakció',
  'Choose an account for each part of the statement': 'A kivonat minden részéhez válassz számlát',
  'Choose a different account for each part of the statement': 'A kivonat minden részéhez másik számlát válassz',
  'The account has another currency': 'A számla más pénznemű',
  'Bank account not found': 'A számla nem található',
  'Statements cannot be uploaded: STATEMENT_HASH_KEY is not set on the server':
    'Nem lehet kivonatot feltölteni: a szerveren nincs beállítva a STATEMENT_HASH_KEY'
};

addTexts({en, hu}, serverMessages, [
  [/^Row (\d+) of the statement cannot be read$/, 'A kivonat $1. sora nem olvasható'],
  [/^These transactions are already saved to another account: (.+)$/, 'Ezek a tranzakciók már egy másik számlán vannak: $1']
]);
