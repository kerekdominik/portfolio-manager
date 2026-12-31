import { addTexts } from '../../../core/i18n/i18n';

/** Kept out of the start bundle: these texts are loaded with the dialog that imports this file. */
export const en = {
  'sale.title': 'Sold or entered by mistake?',
  'sale.question': 'What happened to {quantity} {symbol}?',
  'sale.sold': 'I sold it',
  'sale.soldHint': 'It counts until the day of the sale.',
  'sale.mistake': 'It was entered by mistake',
  'sale.mistakeHint': 'The past is corrected too. Sales you have already recorded stay.',
  'sale.date': 'Date of the sale',
  'sale.dateInvalid': 'Enter a day from the purchase until today',
  'sale.price': 'Price of one in USD',
  'sale.priceInvalid': 'Enter a price of 0 or more',
  'sale.saving': 'Saving…'
};

type Texts = typeof en;

declare module '../../../core/i18n/i18n' {
  interface LazyTexts extends Texts {}
}

export const hu: Record<keyof Texts, string> = {
  'sale.title': 'Eladtad vagy tévedés volt?',
  'sale.question': 'Mi történt ezzel: {quantity} {symbol}?',
  'sale.sold': 'Eladtam',
  'sale.soldHint': 'Az eladás napjáig számít.',
  'sale.mistake': 'Tévedésből szerepelt',
  'sale.mistakeHint': 'A múltat is javítja. A már rögzített eladásaid megmaradnak.',
  'sale.date': 'Eladás dátuma',
  'sale.dateInvalid': 'A vásárlás napja és a mai nap közötti dátumot adj meg',
  'sale.price': 'Egységár (USD)',
  'sale.priceInvalid': 'Legalább 0 legyen az ár',
  'sale.saving': 'Mentés…'
};

addTexts({en, hu}, {
  'Say whether the holding was sold or entered by mistake': 'Add meg, hogy eladtad vagy tévedésből szerepelt',
  'Previous quantity is required': 'A korábbi mennyiség megadása kötelező',
  'Previous quantity is not valid': 'A korábbi mennyiség érvénytelen',
  'Sale date is required': 'Az eladás dátumának megadása kötelező',
  'Sale date cannot be in the future': 'Az eladás dátuma nem lehet a jövőben',
  'The sale cannot be before the purchase': 'Az eladás nem lehet a vásárlás előtt',
  'A sale has to lower the quantity': 'Eladás után kevesebbnek kell maradnia'
}, []);
