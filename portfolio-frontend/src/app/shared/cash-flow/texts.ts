import { addTexts } from '../../core/i18n/i18n';

/** Kept out of the start bundle: these texts are loaded with the screens that show figures of the cash flow. */
const en = {
  'cashFlow.incomplete': '{months}: not complete, data of {account} is missing.',
  'cashFlow.oldRate': 'The last known exchange rate is from {day}. Later amounts are converted at it.',
  'cashFlow.nothingToCompare': 'None of the three months before has all statements, so there is nothing to compare with.',
  'cashFlow.hide': 'Hide amounts',
  'cashFlow.show': 'Show amounts',
  'cashFlow.hiddenAmount': 'Hidden',
  'cashFlow.allAccounts': 'All accounts',
  'cashFlow.allJointAccounts': 'All joint accounts',
  'cashFlow.quarterOf': 'Q{quarter} {year}',
  'cashFlow.comparedWith': 'Compared with the average of {months}.',
  'cashFlow.comparedWithOne': 'Compared with {months}.',
  'cashFlow.usually': 'usually',
  'cashFlow.notComplete': 'not complete',
  'cashFlow.leftOut': '{count} transactions left out',
  'cashFlow.oneLeftOut': '1 transaction left out'
};

type Texts = typeof en;

declare module '../../core/i18n/i18n' {
  interface LazyTexts extends Texts {}
}

const hu: Record<keyof Texts, string> = {
  'cashFlow.incomplete': '{months}: nem teljes, hiányoznak adatok ehhez a számlához: {account}.',
  'cashFlow.oldRate': 'Az utolsó ismert árfolyam napja: {day}. A későbbi összegek is ezen vannak átváltva.',
  'cashFlow.nothingToCompare': 'Az előző három hónap egyikéhez sincs meg minden kivonat, ezért nincs mivel összehasonlítani.',
  'cashFlow.hide': 'Összegek elrejtése',
  'cashFlow.show': 'Összegek megjelenítése',
  'cashFlow.hiddenAmount': 'Elrejtve',
  'cashFlow.allAccounts': 'Minden számla',
  'cashFlow.allJointAccounts': 'Minden közös számla',
  'cashFlow.quarterOf': '{year}. {quarter}. negyedév',
  'cashFlow.comparedWith': 'E hónapok átlagához képest: {months}.',
  'cashFlow.comparedWithOne': 'Ehhez a hónaphoz képest: {months}.',
  'cashFlow.usually': 'általában',
  'cashFlow.notComplete': 'nem teljes',
  'cashFlow.leftOut': '{count} tranzakció kimaradt',
  'cashFlow.oneLeftOut': '1 tranzakció kimaradt'
};

addTexts({en, hu}, {}, []);
