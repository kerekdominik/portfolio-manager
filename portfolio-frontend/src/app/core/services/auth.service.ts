import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { environment } from '../../../environments/environment';
import {Observable, tap} from 'rxjs';
import {Router} from '@angular/router';

@Injectable({
  providedIn: 'root'
})
export class AuthService {
  private readonly baseUrl = environment.apiBaseUrl;
  private tokenKey = 'authToken';

  constructor(private readonly http: HttpClient, private readonly router: Router) {}

  login(email: string, password: string) {
    const loginData = { email, password };
    return this.http.post<{ token: string }>(`${this.baseUrl}/auth/login`, loginData)
      .pipe(
        tap(response => {
          this.setToken(response.token);
        })
      );
  }

  register(username: string, password: string, email: string, firstName: string, lastName: string): Observable<{ token: string }> {
    const registrationData = { username, password, email, firstName, lastName };
    return this.http.post<{ token: string }>(`${this.baseUrl}/auth/register`, registrationData);
  }

  googleLogin() {
    window.location.href = `${this.baseUrl}/auth/oauth2/authorize`;
  }

  /** Finishes a Google sign-in: swaps the one-time code from the redirect for the token. */
  exchangeOAuth2Code(code: string) {
    return this.http.post<{ token: string }>(`${this.baseUrl}/auth/oauth2/token`, {code})
      .pipe(
        tap(response => this.setToken(response.token))
      );
  }

  logout() {
    this.removeToken();
    void this.router.navigate(['']);
  }

  /** Whether there is a token that has not expired; one that has is forgotten. */
  isAuthenticated(): boolean {
    const token = this.getToken();
    if (!token) {
      return false;
    }
    if (this.expiresAt(token) > Date.now()) {
      return true;
    }
    this.removeToken();
    return false;
  }

  /** The expiry in milliseconds, or 0 if the token cannot be read. The server still checks the signature. */
  private expiresAt(token: string): number {
    try {
      const payload = token.split('.')[1].replaceAll('-', '+').replaceAll('_', '/');
      return (JSON.parse(atob(payload)).exp ?? 0) * 1000;
    } catch {
      return 0;
    }
  }

  setToken(token: string): void {
    localStorage.setItem(this.tokenKey, token);
  }

  getToken(): string | null {
    return localStorage.getItem(this.tokenKey);
  }

  removeToken(): void {
    localStorage.removeItem(this.tokenKey);
  }
}
