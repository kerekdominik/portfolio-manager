import { Component } from '@angular/core';
import {CommonModule} from '@angular/common';
import {FormsModule} from '@angular/forms';
import {MatInputModule} from '@angular/material/input';
import {MatButtonModule} from '@angular/material/button';
import {Router} from '@angular/router';
import {BrandComponent} from '../../shared/components/brand/brand.component';
import {AuthService} from '../../core/services/auth.service';
import {t} from '../../core/i18n/i18n';
import {TranslatePipe} from '../../core/i18n/i18n.pipes';
import {LanguageSwitchComponent} from '../../shared/components/language-switch/language-switch.component';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    MatInputModule,
    MatButtonModule,
    BrandComponent,
    TranslatePipe,
    LanguageSwitchComponent
  ],
  templateUrl: './login.component.html',
  styleUrl: '../../shared/auth-page.css'
})
export class LoginComponent {
  email: string = '';
  password: string = '';
  errorMessage: string = '';

  constructor(
    private readonly router: Router,
    private readonly authService: AuthService
  ) {}

  onSubmit() {
    this.authService.login(this.email, this.password)
      .subscribe({
        next: () => {
          this.router.navigate(['/dashboard']);
        },
        error: (error) => {
          if (error.status === 401) {
            console.error('Unauthorized', error);
            this.errorMessage = t('login.invalid');
          } else {
            console.error('Login failed', error);
            this.errorMessage = t('login.failed');
          }
        }
      });
  }

  navigateToRegister() {
    this.router.navigate(['/register']);
  }

  onGoogleLogin() {
    this.authService.googleLogin();
  }
}
