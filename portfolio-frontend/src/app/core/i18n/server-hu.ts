/*
 * The reasons the backend gives, which it writes in English. A new message there needs a line here,
 * otherwise Hungarian users see it in English.
 */
export const serverMessages: Record<string, string> = {
  'Email already in use': 'Ez az e-mail-cím már foglalt',
  'User not found': 'A felhasználó nem található',
  'Portfolio not found for user': 'A felhasználó portfóliója nem található',
  'Invalid asset ID': 'Érvénytelen eszközazonosító',
  'Invalid stock symbol': 'Érvénytelen ticker',
  'Crypto asset not found': 'A kriptoeszköz nem található',
  'Stock asset not found': 'A részvény nem található',
  'Already on the watchlist': 'Már rajta van a figyelőlistán',
  'Not on the watchlist': 'Nincs rajta a figyelőlistán',
  'Unknown asset': 'Ismeretlen eszköz',
  'Sign-in code is invalid or expired': 'A belépési kód érvénytelen vagy lejárt',
  'Request failed': 'A kérés nem sikerült',
  'Failed to read request': 'A kérés nem olvasható',

  'Code is mandatory': 'A kód megadása kötelező',
  'Name is required': 'A név megadása kötelező',
  'Name is too long': 'A név túl hosszú',
  'Currency is required': 'A pénznem megadása kötelező',
  'Price is required': 'Az ár megadása kötelező',
  'Price cannot be negative': 'Az ár nem lehet negatív',
  'Quantity is required': 'A mennyiség megadása kötelező',
  'Quantity must be more than 0': 'A mennyiség legyen nagyobb nullánál',
  'Purchase date cannot be in the future': 'A vásárlás dátuma nem lehet a jövőben',
  'Username is mandatory': 'A felhasználónév megadása kötelező',
  'Email should be valid': 'Adj meg érvényes e-mail-címet',
  'Email is mandatory': 'Az e-mail-cím megadása kötelező',
  'Password is mandatory': 'A jelszó megadása kötelező',
  'Password should have at least 6 characters': 'A jelszó legalább 6 karakter legyen',
  'First name is mandatory': 'A keresztnév megadása kötelező',
  'Last name is mandatory': 'A vezetéknév megadása kötelező',

  'Alpha Vantage request limit reached': 'Elfogyott a részvényárak lekérdezési kerete',
  'Alpha Vantage API key is not configured (set ALPHAVANTAGE_API_KEY)': 'A részvényárakhoz nincs beállítva API-kulcs',

  'This account signs in with Google and has no password': 'Ez a fiók Google-lal lép be, nincs jelszava',
  'Administrator accounts cannot be changed here': 'Adminisztrátori fiók itt nem módosítható',
  'enabled is required': 'Az állapot megadása kötelező'
};

/** Messages that end in the name of an asset. */
export const serverPatterns: [RegExp, string][] = [
  [/^(?:Error|Interrupted while) fetching current price for crypto (.+)$/, 'Nem sikerült lekérni a kripto árát: $1'],
  [/^No price is available for stock (.+)$/, 'Nem elérhető ár ehhez a részvényhez: $1'],
  [/^No (?:data|monthly prices) found for symbol: (.+)$/, 'Nincs adat ehhez a tickerhez: $1']
];
