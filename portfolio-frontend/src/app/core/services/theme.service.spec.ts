import { TestBed } from '@angular/core/testing';
import { ThemeService } from './theme.service';

describe('ThemeService', () => {
  const chosen = () => document.documentElement.getAttribute('data-theme');

  beforeEach(() => {
    localStorage.removeItem('theme');
    document.documentElement.removeAttribute('data-theme');
    TestBed.resetTestingModule();
  });

  afterAll(() => {
    localStorage.removeItem('theme');
    document.documentElement.removeAttribute('data-theme');
  });

  it('follows the device until something is chosen', () => {
    expect(TestBed.inject(ThemeService).mode).toBe('auto');
    expect(chosen()).toBeNull();
  });

  it('applies and remembers a choice', () => {
    TestBed.inject(ThemeService).set('dark');

    expect(chosen()).toBe('dark');
    expect(localStorage.getItem('theme')).toBe('dark');
  });

  it('applies the remembered choice at start', () => {
    localStorage.setItem('theme', 'light');

    expect(TestBed.inject(ThemeService).mode).toBe('light');
    expect(chosen()).toBe('light');
  });

  it('goes back to the device setting', () => {
    const themes = TestBed.inject(ThemeService);
    themes.set('dark');

    themes.set('auto');

    expect(chosen()).toBeNull();
  });

  it('ignores a stored value it does not know', () => {
    localStorage.setItem('theme', 'purple');

    expect(TestBed.inject(ThemeService).mode).toBe('auto');
  });
});
