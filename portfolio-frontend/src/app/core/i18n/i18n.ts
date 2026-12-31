import { registerLocaleData } from '@angular/common';
import localeHu from '@angular/common/locales/hu';
import { signal } from '@angular/core';
import { en, Key as CoreKey } from './en';
import { hu } from './hu';
import { serverMessages, serverPatterns } from './server-hu';
import type { CashFlowKey } from '../../components/cash-flow/texts';
import type { SaleKey } from '../../components/portfolio/sold-or-mistake/texts';
import type { TransactionKey } from '../../components/transactions/texts';

/** The texts of a screen that is loaded later exist only once that screen has called {@link addTexts}. */
export type Key = CoreKey | TransactionKey | CashFlowKey | SaleKey;
export type Language = 'en' | 'hu';

export const LANGUAGES: { code: Language; name: string }[] = [
  {code: 'en', name: 'English'},
  {code: 'hu', name: 'Magyar'}
];

const STORAGE_KEY = 'language';
const DICTIONARIES: Record<Language, Record<string, string>> = {en: {...en}, hu: {...hu}};

registerLocaleData(localeHu);

/** What was chosen before; without that, the first of the browser's languages that the app speaks. */
export function preferredLanguage(stored: string | null, browser: readonly string[]): Language {
  if (stored === 'en' || stored === 'hu') {
    return stored;
  }
  const spoken = browser.find(tag => /^(en|hu)\b/i.test(tag));
  return spoken?.toLowerCase().startsWith('hu') ? 'hu' : 'en';
}

const current = signal<Language>(preferredLanguage(localStorage.getItem(STORAGE_KEY), navigator.languages));
document.documentElement.lang = current();

export const language = current.asReadonly();

export function setLanguage(chosen: Language): void {
  current.set(chosen);
  localStorage.setItem(STORAGE_KEY, chosen);
  document.documentElement.lang = chosen;
}

/** Adds the texts of a screen that is loaded only when opened, and the Hungarian of the reasons the backend gives there. */
export function addTexts(texts: Record<Language, Record<string, string>>, messages: Record<string, string>,
                         patterns: [RegExp, string][]): void {
  Object.assign(DICTIONARIES.en, texts.en);
  Object.assign(DICTIONARIES.hu, texts.hu);
  Object.assign(serverMessages, messages);
  serverPatterns.push(...patterns);
}

/** The locale for numbers and dates. */
export function locale(): string {
  return current() === 'hu' ? 'hu' : 'en-US';
}

/** The text in the chosen language, with each {name} filled from the parameters. */
export function t(key: Key, params: Record<string, string | number> = {}): string {
  return DICTIONARIES[current()][key].replace(/\{(\w+)\}/g, (hole, name: string) => String(params[name] ?? hole));
}

/** A reason given by the backend, translated if it is a known one. */
export function fromServer(message: string): string {
  if (current() === 'en') {
    return message;
  }
  const known = translated(message);
  if (known !== undefined) {
    return known;
  }
  // several rejected fields arrive as one message, joined with full stops
  const parts = message.split('. ').map(translated);
  return parts.every(part => part !== undefined) ? parts.join('. ') : message;
}

function translated(message: string): string | undefined {
  const pattern = serverPatterns.find(([expression]) => expression.test(message));
  return serverMessages[message] ?? (pattern && message.replace(pattern[0], pattern[1]));
}
