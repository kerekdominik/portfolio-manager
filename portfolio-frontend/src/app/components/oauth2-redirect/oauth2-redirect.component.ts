import { Component, OnInit } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { MatSnackBar } from '@angular/material/snack-bar';
import { AuthService } from '../../core/services/auth.service';

@Component({
  selector: 'app-oauth2-redirect',
  standalone: true,
  template: `<p>Redirection is in progress</p>`
})
export class Oauth2RedirectComponent implements OnInit {

  constructor(private readonly route: ActivatedRoute, private readonly router: Router, private readonly authService: AuthService,
              private readonly snackBar: MatSnackBar) {}

  ngOnInit() {
    this.route.queryParams.subscribe(params => {
      const code = params['code'];
      if (!code) {
        this.leaveFor('/');
        return;
      }
      this.authService.exchangeOAuth2Code(code).subscribe({
        next: () => this.leaveFor('/dashboard'),
        error: () => {
          this.snackBar.open('Google sign-in failed, please try again.', 'Close', {duration: 6000});
          this.leaveFor('/');
        }
      });
    });
  }

  /** Replaces this history entry, so the used code does not stay in the browser history. */
  private leaveFor(path: string) {
    void this.router.navigate([path], {replaceUrl: true});
  }
}
