import { addTexts } from '../../core/i18n/i18n';

/** Kept out of the start bundle: these texts are loaded with the screens that show categories. */
const en = {
  'categories.SALARY': 'Salary',
  'categories.OTHER_INCOME': 'Other income',
  'categories.HOUSING': 'Housing and utilities',
  'categories.GROCERIES': 'Groceries',
  'categories.EATING_OUT': 'Eating out',
  'categories.TRANSPORT': 'Transport',
  'categories.SHOPPING': 'Shopping',
  'categories.SUBSCRIPTIONS': 'Subscriptions',
  'categories.HEALTH': 'Health',
  'categories.OTHER': 'Other',
  'categories.JOINT_ACCOUNT': 'Joint account',
  'categories.INVESTING': 'Investing',
  'categories.OWN_TRANSFER': 'Own transfer'
};

type Texts = typeof en;

declare module '../../core/i18n/i18n' {
  interface LazyTexts extends Texts {}
}

const hu: Record<keyof Texts, string> = {
  'categories.SALARY': 'Fizetés',
  'categories.OTHER_INCOME': 'Egyéb bevétel',
  'categories.HOUSING': 'Lakhatás és rezsi',
  'categories.GROCERIES': 'Élelmiszer',
  'categories.EATING_OUT': 'Étterem és kávézó',
  'categories.TRANSPORT': 'Közlekedés',
  'categories.SHOPPING': 'Vásárlás',
  'categories.SUBSCRIPTIONS': 'Előfizetések',
  'categories.HEALTH': 'Egészség',
  'categories.OTHER': 'Egyéb',
  'categories.JOINT_ACCOUNT': 'Közös számla',
  'categories.INVESTING': 'Befektetés',
  'categories.OWN_TRANSFER': 'Saját átvezetés'
};

addTexts({en, hu}, {}, []);
