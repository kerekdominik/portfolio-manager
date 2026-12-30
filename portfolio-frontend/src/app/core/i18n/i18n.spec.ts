import { TestBed } from '@angular/core/testing';
import { en } from './en';
import { hu } from './hu';
import { LanguageDateAdapter } from './calendar';
import { amount, day, money, num, showCurrency } from './i18n.pipes';
import { addTexts, fromServer, Key, preferredLanguage, setLanguage, t } from './i18n';

// Angular separates thousands and currency signs with a no-break space in Hungarian
const plain = (text: string) => text.replace(/\s/g, ' ');

describe('i18n', () => {
  beforeEach(() => {
    setLanguage('en');
    showCurrency('USD', 1);
  });

  afterAll(() => {
    setLanguage('en');
    showCurrency('USD', 1);
    localStorage.removeItem('language');
  });

  it('keeps the chosen language, else takes the first one of the browser that the app speaks', () => {
    expect(preferredLanguage('en', ['hu-HU'])).toBe('en');
    expect(preferredLanguage(null, ['hu-HU', 'en'])).toBe('hu');
    expect(preferredLanguage(null, ['de-DE', 'hu'])).toBe('hu');
    expect(preferredLanguage(null, ['en-GB', 'hu'])).toBe('en');
    expect(preferredLanguage('xx', ['de'])).toBe('en');
  });

  it('switches the texts, remembers the choice and marks the page with it', () => {
    expect(t('common.cancel')).toBe('Cancel');

    setLanguage('hu');

    expect(t('common.cancel')).toBe('Mégse');
    expect(localStorage.getItem('language')).toBe('hu');
    expect(document.documentElement.lang).toBe('hu');
  });

  it('fills in the parameters', () => {
    expect(t('groups.confirmDelete', {name: 'Tech'})).toBe('Delete the group Tech?');
  });

  it('has the same parameters in both languages', () => {
    const holes = (text: string) => (text.match(/\{\w+\}/g) ?? []).sort().join();

    for (const key of Object.keys(en) as (keyof typeof en)[]) {
      expect(holes(hu[key])).withContext(key).toBe(holes(en[key]));
    }
  });

  it('writes numbers and dates the way the language does', () => {
    expect(money(1234.5)).toBe('$1,234.50');
    expect(day('2026-12-29')).toBe('Dec 29, 2026');

    setLanguage('hu');

    expect(plain(money(1234.5))).toBe('1 234,50 $');
    expect(plain(num(12345.5))).toBe('12 345,5');
    expect(plain(day('2026-12-29'))).toBe('2026. dec. 29.');
  });

  it('converts dollars and writes them the way the language does', () => {
    showCurrency('HUF', 300);
    expect(plain(money(10.5))).toBe('Ft 3,150.00');
    showCurrency('CHF', 0.9);
    expect(plain(money(10))).toBe('CHF 9.00');
    showCurrency('EUR', 0.94);
    expect(money(10)).toBe('€9.40');

    setLanguage('hu');

    expect(plain(money(10))).toBe('9,40 €');
    showCurrency('HUF', 300);
    expect(plain(money(10.5, '1.0-0'))).toBe('3 150 Ft');
  });

  it('translates the reasons of the backend', () => {
    expect(fromServer('Email already in use')).toBe('Email already in use');

    setLanguage('hu');

    expect(fromServer('Email already in use')).toBe('Ez az e-mail-cím már foglalt');
    expect(fromServer('No price is available for stock AAPL')).toBe('Nem elérhető ár ehhez a részvényhez: AAPL');
    expect(fromServer('Price is required. Quantity is required'))
      .toBe('Az ár megadása kötelező. A mennyiség megadása kötelező');
    expect(fromServer('Something new')).toBe('Something new');
  });

  it('reads and shows dates in the date picker of the language', () => {
    setLanguage('hu');
    const adapter = TestBed.runInInjectionContext(() => new LanguageDateAdapter());

    expect(adapter.parse('2026. 12. 29.')).toEqual(new Date(2026, 11, 29));
    expect(adapter.isValid(adapter.parse('2026. 13. 29.')!)).toBeFalse();
    expect(plain(adapter.format(new Date(2026, 11, 29), {year: 'numeric', month: 'numeric', day: 'numeric'})))
      .toBe('2026. 12. 29.');
    expect(adapter.getFirstDayOfWeek()).toBe(1);
  });

  it('shows an amount in its own currency, whatever the main currency is', () => {
    showCurrency('EUR', 0.9);
    expect(plain(amount(-1234.5, 'HUF'))).toBe('-Ft 1,234.50');
    expect(plain(amount(5, 'GBP'))).toBe('£5.00');
    setLanguage('hu');
    expect(plain(amount(-1234.5, 'HUF'))).toBe('-1 234,50 Ft');
  });

  it('takes the texts of a screen that is loaded later', () => {
    addTexts({en: {later: 'Later {n}'}, hu: {later: 'Később {n}'}}, {'Too late': 'Túl késő'}, [[/^Row (\d+) is late$/, 'A(z) $1. sor késik']]);

    expect(t('later' as Key, {n: 1})).toBe('Later 1');
    setLanguage('hu');
    expect(t('later' as Key, {n: 1})).toBe('Később 1');
    expect(fromServer('Too late')).toBe('Túl késő');
    expect(fromServer('Row 3 is late')).toBe('A(z) 3. sor késik');
  });
});
