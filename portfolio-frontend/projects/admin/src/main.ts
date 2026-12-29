import { isDevMode } from '@angular/core';
import { bootstrapApplication } from '@angular/platform-browser';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { provideAnimationsAsync } from '@angular/platform-browser/animations/async';
import { provideRouter } from '@angular/router';
import { authInterceptorFn } from '../../../src/app/core/interceptors/auth.interceptor';
import { AdminComponent } from './app/admin.component';

bootstrapApplication(AdminComponent, {
  providers: [
    provideRouter([]), // the shared AuthService navigates on logout
    provideAnimationsAsync(),
    provideHttpClient(withInterceptors([authInterceptorFn]))
  ]
}).then(() => {
  if (isDevMode()) {
    document.title += ' - DEV';
  }
}).catch((err) => console.error(err));
