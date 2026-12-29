import { ComponentFixture, TestBed } from '@angular/core/testing';

import { RegisterComponent } from './register.component';
import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';

describe('RegisterComponent', () => {
  let component: RegisterComponent;
  let fixture: ComponentFixture<RegisterComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [RegisterComponent],
      providers: [
        provideNoopAnimations(),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([])
      ]
    })
    .compileComponents();

    fixture = TestBed.createComponent(RegisterComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('shows why registering was refused', () => {
    spyOn(console, 'error');

    component.onSubmit();
    TestBed.inject(HttpTestingController).expectOne('/api/auth/register')
      .flush({error: 'Email already in use'}, {status: 409, statusText: 'Conflict'});
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).querySelector('[role="alert"]')?.textContent).toContain('Email already in use');
  });

  it('does not register when going back to the login page', () => {
    (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('.back')!.click();

    TestBed.inject(HttpTestingController).expectNone('/api/auth/register');
  });

  it('should not write the password to the console', () => {
    const logs = [spyOn(console, 'log'), spyOn(console, 'error')];
    component.password = 'S3cret-pass';

    component.onSubmit();
    TestBed.inject(HttpTestingController).expectOne(req => req.method === 'POST').flush({});

    const written = JSON.stringify(logs.flatMap(log => log.calls.allArgs()));
    expect(written).not.toContain('S3cret-pass');
  });
});
