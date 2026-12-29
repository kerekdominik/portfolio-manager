import { Component, OnInit } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { MatSnackBar } from '@angular/material/snack-bar';
import { AuthService } from '../../core/services/auth.service';
import { Key, t } from '../../core/i18n/i18n';
import { TranslatePipe } from '../../core/i18n/i18n.pipes';

@Component({
  selector: 'app-oauth2-redirect',
  standalone: true,
  imports: [TranslatePipe],
  template: `<p>{{ 'oauth.redirecting' | t }}</p>`
})
export class Oauth2RedirectComponent implements OnInit {

  constructor(private readonly route: ActivatedRoute, private readonly router: Router, private readonly authService: AuthService,
              private readonly snackBar: MatSnackBar) {}

  ngOnInit() {
    this.route.queryParams.subscribe(params => {
      if (params['error'] === 'password-account') {
        this.explain('oauth.passwordAccount');
        return;
      }
      if (params['error'] === 'account-disabled') {
        this.explain('oauth.disabled');
        return;
      }
      const code = params['code'];
      if (!code) {
        this.leaveFor('/');
        return;
      }
      this.authService.exchangeOAuth2Code(code).subscribe({
        next: () => this.leaveFor('/dashboard'),
        error: () => this.explain('oauth.failed')
      });
    });
  }

  /** Says why the sign-in did not happen and goes back to the login page. */
  private explain(message: Key) {
    this.snackBar.open(t(message), t('common.close'), {duration: 6000});
    this.leaveFor('/');
  }

  /** Replaces this history entry, so the used code does not stay in the browser history. */
  private leaveFor(path: string) {
    void this.router.navigate([path], {replaceUrl: true});
  }
}
