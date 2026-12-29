import { Component } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { MatInputModule } from '@angular/material/input';
import { MatButtonModule } from '@angular/material/button';
import {Router, RouterLink} from '@angular/router';
import {BrandComponent} from '../../shared/components/brand/brand.component';
import {reason} from '../services/reason';
import {AuthService} from '../../core/services/auth.service';
import {t} from '../../core/i18n/i18n';
import {TranslatePipe} from '../../core/i18n/i18n.pipes';
import {LanguageSwitchComponent} from '../../shared/components/language-switch/language-switch.component';

@Component({
  selector: 'app-register',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    MatInputModule,
    MatButtonModule,
    RouterLink,
    BrandComponent,
    TranslatePipe,
    LanguageSwitchComponent
  ],
  templateUrl: './register.component.html',
  styleUrl: '../../shared/auth-page.css'
})
export class RegisterComponent {
  username: string = '';
  password: string = '';
  confirmPassword: string = '';
  email: string = '';
  firstName: string = '';
  lastName: string = '';
  errorMessage: string = '';

  constructor(
    private readonly router: Router,
    private readonly authService: AuthService
  ) {}

  onSubmit() {
    this.authService.register(this.username, this.password, this.email, this.firstName, this.lastName)
      .subscribe({
        next: () => {
          // Handle successful registration, navigation to login page
          void this.router.navigate(['']);
        },
        error: (error) => {
          console.error('Registration failed', error);
          this.errorMessage = reason(error, t('register.failed'));
        }
      });
  }

  passwordsMatch(): boolean {
    return this.password === this.confirmPassword;
  }
}
