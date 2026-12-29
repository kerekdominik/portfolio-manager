import {HttpErrorResponse, HttpInterceptorFn, HttpRequest} from '@angular/common/http';
import { AuthService } from '../services/auth.service';
import {inject} from '@angular/core';
import {catchError, throwError} from 'rxjs';

export const authInterceptorFn: HttpInterceptorFn = (request: HttpRequest<unknown>, next) => {
  const authService = inject(AuthService);
  const token = authService.getToken();

  if (token) {
    request = request.clone({
      setHeaders: {
        Authorization: `Bearer ${token}`
      }
    });
  }

  return next(request).pipe(
    catchError((error: HttpErrorResponse) => {
      // the session is over; a 401 from /auth/ is a wrong password, which the login page explains
      if (error.status === 401 && !request.url.includes('/auth/')) {
        authService.logout();
      }
      return throwError(() => error);
    })
  );
};
