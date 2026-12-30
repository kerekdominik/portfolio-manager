import { Component } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import {User, UserService} from '../../core/services/user.service';
import {AuthService} from '../../core/services/auth.service';
import {ThemeMode, ThemeService} from '../../core/services/theme.service';
import {Key} from '../../core/i18n/i18n';
import {TranslatePipe} from '../../core/i18n/i18n.pipes';
import {CurrencySwitchComponent} from './currency-switch/currency-switch.component';
import {LanguageSwitchComponent} from '../../shared/components/language-switch/language-switch.component';

@Component({
  selector: 'app-profile',
  standalone: true,
  imports: [MatButtonModule, TranslatePipe, LanguageSwitchComponent, CurrencySwitchComponent],
  templateUrl: './profile.component.html',
  styleUrls: ['./profile.component.css']
})
export class ProfileComponent {
  user: User | null = null;
  readonly appearances: {label: Key; mode: ThemeMode}[] = [
    {label: 'profile.auto', mode: 'auto'},
    {label: 'profile.light', mode: 'light'},
    {label: 'profile.dark', mode: 'dark'}
  ];

  constructor(private userService: UserService, private authService: AuthService, readonly themes: ThemeService) { }

  logout(): void {
    this.authService.logout();
  }

  ngOnInit(): void {
    this.userService.getCurrentUser().subscribe({
      next: (data) => {
        this.user = data;
      },
      error: (error) => {
        console.error('Error loading user data', error);
      }
    });
  }
}
