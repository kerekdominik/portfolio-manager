import { addTexts } from '../../../core/i18n/i18n';

/** Kept out of the start bundle: these texts are loaded with the screen. */
const en = {
  'payments.title': 'Payments of a category',
  'payments.loading': 'Loading the payments',
  'payments.loadFailed': 'The payments could not be loaded.',
  'payments.subcategories': 'Subcategories',
  'payments.wholeCategory': 'Whole category',
  'payments.total': 'Total',
  'payments.onlyMonths': 'Only a single month is compared with the months before.',
  'payments.months': 'Last months',
  'payments.list': 'Payments',
  'payments.empty': 'There are no payments of this category in this period.',
  'payments.oneWithoutRate': '1 payment is not in the total, because no exchange rate is known for its day.',
  'payments.withoutRate': '{count} payments are not in the total, because no exchange rate is known for their days.',
  'payments.noRate': 'No exchange rate, not in the total'
};

type Texts = typeof en;

declare module '../../../core/i18n/i18n' {
  interface LazyTexts extends Texts {}
}

const hu: Record<keyof Texts, string> = {
  'payments.title': 'Egy kategória fizetései',
  'payments.loading': 'Fizetések betöltése',
  'payments.loadFailed': 'A fizetéseket nem sikerült betölteni.',
  'payments.subcategories': 'Alkategóriák',
  'payments.wholeCategory': 'Teljes kategória',
  'payments.total': 'Összesen',
  'payments.onlyMonths': 'Csak egyetlen hónapot hasonlítunk össze az előző hónapokkal.',
  'payments.months': 'Utolsó hónapok',
  'payments.list': 'Fizetések',
  'payments.empty': 'Ebben az időszakban nincs fizetés ebben a kategóriában.',
  'payments.oneWithoutRate': '1 fizetés nincs benne az összegben, mert a napjához nem ismert árfolyam.',
  'payments.withoutRate': '{count} fizetés nincs benne az összegben, mert a napjukhoz nem ismert árfolyam.',
  'payments.noRate': 'Nincs árfolyam, nincs benne az összegben'
};

addTexts({en, hu}, {}, []);
