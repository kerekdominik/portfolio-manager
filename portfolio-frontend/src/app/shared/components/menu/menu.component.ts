import { Component } from '@angular/core';
import {RouterLink, RouterLinkActive} from '@angular/router';
import {BrandComponent} from '../brand/brand.component';
import {AuthService} from '../../../core/services/auth.service';
import {TranslatePipe} from '../../../core/i18n/i18n.pipes';

@Component({
  selector: 'app-menu',
  standalone: true,
  imports: [BrandComponent, RouterLink, RouterLinkActive, TranslatePipe],
  templateUrl: './menu.component.html',
  styleUrl: './menu.component.css'
})
export class MenuComponent {
  readonly pages = [
    {label: 'nav.overview', path: '/dashboard'},
    {label: 'nav.holdings', path: '/portfolio'},
    {label: 'nav.transactions', path: '/transactions'},
    {label: 'nav.cashFlow', path: '/cash-flow'},
    {label: 'nav.profile', path: '/profile'}
  ] as const;

  constructor(private authService: AuthService) {}

  isAuthenticated() {
    return this.authService.isAuthenticated();
  }

  logout() {
    this.authService.logout();
  }
}
