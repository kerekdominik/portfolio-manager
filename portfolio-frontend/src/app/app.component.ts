import { Component, inject, isDevMode } from '@angular/core';
import { Title } from '@angular/platform-browser';
import {RouterLink, RouterOutlet} from '@angular/router';
import {MatToolbar} from '@angular/material/toolbar';
import {MatButton} from '@angular/material/button';
import {NgIf} from '@angular/common';
import {MenuComponent} from './shared/components/menu/menu.component';
import {APP_VERSION} from '../version';
import {ThemeService} from './core/services/theme.service';
import {TranslatePipe} from './core/i18n/i18n.pipes';

const DEV_SUFFIX = ' - DEV';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [RouterOutlet, MatToolbar, MatButton, RouterLink, NgIf, MenuComponent, TranslatePipe],
  templateUrl: './app.component.html'
})
export class AppComponent {
  title = 'portfolio-frontend';
  readonly version = APP_VERSION;

  constructor() {
    inject(ThemeService); // applies the remembered appearance on every page
    const tab = inject(Title);
    // tells the DEV tab apart from PROD
    if (isDevMode() && !tab.getTitle().endsWith(DEV_SUFFIX)) {
      tab.setTitle(tab.getTitle() + DEV_SUFFIX);
    }
  }
}
