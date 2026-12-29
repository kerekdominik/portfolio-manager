import { ComponentFixture, TestBed } from '@angular/core/testing';

import { ProfileComponent } from './profile.component';
import { ThemeService } from '../../core/services/theme.service';
import { AuthService } from '../../core/services/auth.service';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';

describe('ProfileComponent', () => {
  let component: ProfileComponent;
  let fixture: ComponentFixture<ProfileComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ProfileComponent],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([])
      ]
    })
    .compileComponents();

    fixture = TestBed.createComponent(ProfileComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('switches the appearance and marks the chosen one', () => {
    const set = spyOn(TestBed.inject(ThemeService), 'set').and.callThrough();
    const buttons = () => Array.from((fixture.nativeElement as HTMLElement)
      .querySelectorAll<HTMLButtonElement>('.appearance button'));

    buttons()[2].click();
    fixture.detectChanges();

    expect(buttons().map(b => b.textContent!.trim())).toEqual(['Auto', 'Light', 'Dark']);
    expect(set).toHaveBeenCalledWith('dark');
    expect(buttons().map(b => b.getAttribute('aria-pressed'))).toEqual(['false', 'false', 'true']);
    TestBed.inject(ThemeService).set('auto');
  });

  it('logs out from the profile page', () => {
    const auth = TestBed.inject(AuthService);
    const logout = spyOn(auth, 'logout');

    (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('button.logout')!.click();

    expect(logout).toHaveBeenCalled();
  });
});
