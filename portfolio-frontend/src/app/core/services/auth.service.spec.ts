import { TestBed } from '@angular/core/testing';

import { AuthService } from './auth.service';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';

describe('AuthService', () => {
  let service: AuthService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([])
      ]
    });
    service = TestBed.inject(AuthService);
  });

  it('should be created', () => {
    expect(service).toBeTruthy();
  });

  describe('isAuthenticated', () => {
    const now = Math.floor(Date.now() / 1000);
    // JWTs use base64url without padding; the name forces characters that differ from plain base64
    const token = (claims: object) => ['{}', JSON.stringify(claims)]
      .map(part => btoa(part).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')).concat('sig').join('.');

    afterEach(() => service.removeToken());

    it('accepts a token that is still valid', () => {
      service.setToken(token({sub: 'a?>~@example.com', exp: now + 60}));

      expect(service.isAuthenticated()).toBeTrue();
    });

    it('treats an expired token as signed out and forgets it', () => {
      service.setToken(token({exp: now - 1}));

      expect(service.isAuthenticated()).toBeFalse();
      expect(service.getToken()).toBeNull();
    });

    it('treats an unreadable token as signed out', () => {
      service.setToken('garbage');

      expect(service.isAuthenticated()).toBeFalse();
    });

    it('is signed out without a token', () => {
      expect(service.isAuthenticated()).toBeFalse();
    });
  });
});
