import { Component } from '@angular/core';
import {RouterLink, RouterLinkActive} from '@angular/router';
import {BrandComponent} from '../brand/brand.component';
import {AuthService} from '../../../core/services/auth.service';

@Component({
  selector: 'app-menu',
  standalone: true,
  imports: [BrandComponent, RouterLink, RouterLinkActive],
  templateUrl: './menu.component.html',
  styleUrl: './menu.component.css'
})
export class MenuComponent {
  readonly pages = [
    {label: 'Overview', path: '/dashboard'},
    {label: 'Holdings', path: '/portfolio'},
    {label: 'Profile', path: '/profile'}
  ];

  constructor(private authService: AuthService) {}

  isAuthenticated() {
    return this.authService.isAuthenticated();
  }

  logout() {
    this.authService.logout();
  }
}
