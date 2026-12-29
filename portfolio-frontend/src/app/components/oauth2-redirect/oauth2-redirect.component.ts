import { Component, OnInit } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';

@Component({
  selector: 'app-oauth2-redirect',
  standalone: true,
  template: `<p>Redirection is in progress</p>`
})
export class Oauth2RedirectComponent implements OnInit {

  constructor(private readonly route: ActivatedRoute, private readonly router: Router, private readonly authService: AuthService) {}

  ngOnInit() {
    this.route.queryParams.subscribe(params => {
      const token = params['token'];
      if (token) {
        this.authService.setToken(token);
        // replace this entry, so the token does not stay in the browser history
        void this.router.navigate(['/dashboard'], {replaceUrl: true});
      } else {
        void this.router.navigate(['/'], {replaceUrl: true});
      }
    });
  }
}
