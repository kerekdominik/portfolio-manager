import { Component } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import {User, UserService} from '../../core/services/user.service';
import {AuthService} from '../../core/services/auth.service';
import {ThemeMode, ThemeService} from '../../core/services/theme.service';

@Component({
  selector: 'app-profile',
  standalone: true,
  imports: [MatButtonModule],
  templateUrl: './profile.component.html',
  styleUrls: ['./profile.component.css']
})
export class ProfileComponent {
  user: User | null = null;
  readonly appearances: {label: string; mode: ThemeMode}[] = [
    {label: 'Auto', mode: 'auto'},
    {label: 'Light', mode: 'light'},
    {label: 'Dark', mode: 'dark'}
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
