import { DOCUMENT } from '@angular/common';
import { inject, Injectable } from '@angular/core';

export type ThemeMode = 'auto' | 'light' | 'dark';

const STORAGE_KEY = 'theme';

/** The chosen appearance. "auto" follows the device, which theme.scss does on its own without the attribute. */
@Injectable({
  providedIn: 'root'
})
export class ThemeService {
  private readonly root = inject(DOCUMENT).documentElement;
  private current: ThemeMode;

  constructor() {
    const stored = localStorage.getItem(STORAGE_KEY);
    this.current = stored === 'light' || stored === 'dark' ? stored : 'auto';
    this.apply();
  }

  get mode(): ThemeMode {
    return this.current;
  }

  set(mode: ThemeMode): void {
    this.current = mode;
    localStorage.setItem(STORAGE_KEY, mode);
    this.apply();
  }

  private apply(): void {
    if (this.current === 'auto') {
      this.root.removeAttribute('data-theme');
    } else {
      this.root.setAttribute('data-theme', this.current);
    }
  }
}
