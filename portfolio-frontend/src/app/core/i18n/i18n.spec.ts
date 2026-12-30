import { TestBed } from '@angular/core/testing';
import { en } from './en';
import { hu } from './hu';
import { LanguageDateAdapter } from './calendar';
import { day, money, num, showCurrency } from './i18n.pipes';
import { fromServer, preferredLanguage, setLanguage, t } from './i18n';

// Angular separates thousands and currency signs with a no-break space in Hungarian
const plain = (text: string) => text.replace(/\s/g, ' ');

describe('i18n', () => {
  beforeEach(() => {
    setLanguage('en');
    showCurrency('USD');
  });

  afterAll(() => {
    setLanguage('en');
    showCurrency('USD');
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

  it('writes amounts in the main currency the way the language does', () => {
    showCurrency('HUF');
    expect(plain(money(1234.5))).toBe('Ft 1,234.50');
    showCurrency('CHF');
    expect(plain(money(1234.5))).toBe('CHF 1,234.50');
    showCurrency('EUR');
    expect(money(1234.5)).toBe('€1,234.50');

    setLanguage('hu');

    expect(plain(money(1234.5))).toBe('1 234,50 €');
    showCurrency('HUF');
    expect(plain(money(1234.5, '1.0-0'))).toBe('1 235 Ft');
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
});
