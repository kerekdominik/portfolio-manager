import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { authInterceptorFn } from './auth.interceptor';
import { AuthService } from '../services/auth.service';

describe('authInterceptorFn', () => {
  let http: HttpClient;
  let backend: HttpTestingController;
  let auth: jasmine.SpyObj<AuthService>;

  beforeEach(() => {
    auth = jasmine.createSpyObj<AuthService>('AuthService', ['getToken', 'logout']);
    auth.getToken.and.returnValue('my-token');
    TestBed.configureTestingModule({
      providers: [provideHttpClient(withInterceptors([authInterceptorFn])), provideHttpClientTesting(),
        {provide: AuthService, useValue: auth}]
    });
    http = TestBed.inject(HttpClient);
    backend = TestBed.inject(HttpTestingController);
  });

  function fail(url: string, status: number): jasmine.Spy {
    const error = jasmine.createSpy('error');
    http.get(url).subscribe({error});
    backend.expectOne(url).flush('', {status, statusText: 'x'});
    return error;
  }

  it('sends the token', () => {
    http.get('/api/stock').subscribe();

    expect(backend.expectOne('/api/stock').request.headers.get('Authorization')).toBe('Bearer my-token');
  });

  it('logs out when the session is refused, and still reports the error', () => {
    const error = fail('/api/stock', 401);

    expect(auth.logout).toHaveBeenCalled();
    expect(error).toHaveBeenCalled();
  });

  it('stays signed in on any other error', () => {
    fail('/api/stock', 500);

    expect(auth.logout).not.toHaveBeenCalled();
  });

  it('leaves a wrong password to the login page', () => {
    fail('/api/auth/login', 401);

    expect(auth.logout).not.toHaveBeenCalled();
  });
});
