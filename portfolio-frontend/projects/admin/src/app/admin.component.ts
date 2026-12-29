import { NgFor, NgIf } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatInputModule } from '@angular/material/input';
import { forkJoin, Observable } from 'rxjs';
import { AuthService } from '../../../../src/app/core/services/auth.service';
import { APP_VERSION } from '../../../../src/version';
import { fromServer, t } from '../../../../src/app/core/i18n/i18n';
import { TranslatePipe } from '../../../../src/app/core/i18n/i18n.pipes';
import { LanguageSwitchComponent } from '../../../../src/app/shared/components/language-switch/language-switch.component';
import { AdminApiService, AdminUser, SystemStatus } from './admin-api.service';

/** The whole admin app: a sign-in form, and behind it the status and the accounts. */
@Component({
  selector: 'admin-root',
  standalone: true,
  imports: [NgIf, NgFor, TranslatePipe, LanguageSwitchComponent, FormsModule, MatButtonModule, MatInputModule],
  templateUrl: './admin.component.html',
  styleUrls: ['../../../../src/app/shared/auth-page.css', './admin.component.css']
})
export class AdminComponent implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly api = inject(AdminApiService);
  readonly version = APP_VERSION;

  email = '';
  password = '';
  signedIn = false;
  error = '';
  /** A generated password, shown until it is dismissed. */
  issued: { email: string; password: string } | null = null;
  status: SystemStatus | null = null;
  users: AdminUser[] = [];

  ngOnInit() {
    if (this.auth.isAuthenticated()) {
      this.load();
    }
  }

  signIn() {
    this.error = '';
    this.auth.login(this.email, this.password).subscribe({
      next: () => {
        this.password = '';
        this.load();
      },
      error: (error: HttpErrorResponse) =>
        this.error = t(error.status === 401 ? 'login.invalid' : 'login.failed')
    });
  }

  signOut() {
    this.auth.removeToken();
    this.signedIn = false;
    this.issued = null;
    this.users = [];
    this.status = null;
  }

  toggle(user: AdminUser) {
    if (user.enabled && !confirm(t('admin.confirmDisable', {email: user.email}))) {
      return;
    }
    this.run(this.api.setEnabled(user.id, !user.enabled));
  }

  resetPassword(user: AdminUser) {
    if (!confirm(t('admin.confirmPassword', {email: user.email}))) {
      return;
    }
    this.run(this.api.resetPassword(user.id), ({password}) => this.issued = {email: user.email, password});
  }

  remove(user: AdminUser) {
    if (confirm(t('admin.confirmDelete', {email: user.email}))) {
      this.run(this.api.delete(user.id));
    }
  }

  private run<T>(action: Observable<T>, done?: (result: T) => void) {
    this.error = '';
    action.subscribe({
      next: result => {
        done?.(result);
        this.load();
      },
      error: (error: HttpErrorResponse) => this.fail(error)
    });
  }

  private load() {
    forkJoin({status: this.api.status(), users: this.api.users()}).subscribe({
      next: ({status, users}) => {
        this.status = status;
        this.users = users;
        this.signedIn = true;
      },
      error: (error: HttpErrorResponse) => this.fail(error)
    });
  }

  private fail(error: HttpErrorResponse) {
    if (error.status === 401 || error.status === 403) {
      this.signOut();
      this.error = t(error.status === 403 ? 'admin.notAdmin' : 'admin.signInAgain');
    } else {
      this.error = typeof error.error?.error === 'string' ? fromServer(error.error.error) : t('admin.requestFailed');
    }
  }
}
