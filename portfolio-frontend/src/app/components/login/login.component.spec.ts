import { AuthService } from '../../core/services/auth.service';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { LoginComponent } from './login.component';
import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter, Router } from '@angular/router';

describe('LoginComponent', () => {
  let component: LoginComponent;
  let fixture: ComponentFixture<LoginComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [LoginComponent],
      providers: [
        provideNoopAnimations(),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([])
      ]
    })
    .compileComponents();

    fixture = TestBed.createComponent(LoginComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('does not try to sign in when going to registration', () => {
    spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);

    (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('button.register')!.click();

    TestBed.inject(HttpTestingController).expectNone('/api/auth/login');
  });

  it('shows why signing in failed', () => {
    spyOn(console, 'error');

    component.onSubmit();
    TestBed.inject(HttpTestingController).expectOne('/api/auth/login').flush('', {status: 401, statusText: 'Unauthorized'});
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).querySelector('[role="alert"]')!.textContent).toContain('Invalid email or password');
  });

  it('starts the Google sign-in from a button that loads no outside image', () => {
    const google = spyOn(TestBed.inject(AuthService), 'googleLogin');
    fixture.detectChanges();
    const button = (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('button.google')!;

    button.click();

    expect(button.textContent!.trim()).toBe('Continue with Google');
    expect(button.querySelector('img')).toBeNull();
    expect(google).toHaveBeenCalled();
  });
});
