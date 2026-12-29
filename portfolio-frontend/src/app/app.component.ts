import { Component, inject, isDevMode } from '@angular/core';
import { Title } from '@angular/platform-browser';
import {RouterLink, RouterOutlet} from '@angular/router';
import {MatToolbar} from '@angular/material/toolbar';
import {MatButton} from '@angular/material/button';
import {NgIf} from '@angular/common';
import {MenuComponent} from './shared/components/menu/menu.component';

const DEV_SUFFIX = ' - DEV';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [RouterOutlet, MatToolbar, MatButton, RouterLink, NgIf, MenuComponent],
  templateUrl: './app.component.html'
})
export class AppComponent {
  title = 'portfolio-frontend';

  constructor() {
    const tab = inject(Title);
    // tells the DEV tab apart from PROD
    if (isDevMode() && !tab.getTitle().endsWith(DEV_SUFFIX)) {
      tab.setTitle(tab.getTitle() + DEV_SUFFIX);
    }
  }
}
