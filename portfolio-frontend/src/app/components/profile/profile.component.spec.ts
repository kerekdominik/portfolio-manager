import { ComponentFixture, TestBed } from '@angular/core/testing';

import { ProfileComponent } from './profile.component';
import { ThemeService } from '../../core/services/theme.service';
import { AuthService } from '../../core/services/auth.service';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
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

  describe('main currency', () => {
    let http: HttpTestingController;
    const page = () => fixture.nativeElement as HTMLElement;
    const buttons = () => Array.from(page().querySelectorAll<HTMLButtonElement>('.currency button.choice'));
    const chosen = () => buttons().filter(b => b.getAttribute('aria-pressed') === 'true').map(b => b.textContent!.trim());
    const url = '/api/user/me/currency';
    const forints = {currency: 'HUF', usdRate: 300, rateDay: '2026-12-29', purchaseRates: {}};

    beforeEach(() => http = TestBed.inject(HttpTestingController));

    it('shows that it is loading, then marks the current one', () => {
      expect(page().querySelector('.currency')!.textContent).toContain('Loading');

      http.expectOne(url).flush(forints);
      fixture.detectChanges();

      expect(buttons().map(b => b.textContent!.trim())).toEqual(['HUF', 'EUR', 'USD', 'GBP', 'CHF']);
      expect(chosen()).toEqual(['HUF']);
    });

    it('saves another choice', () => {
      http.expectOne(url).flush(forints);
      fixture.detectChanges();

      buttons()[1].click();
      const request = http.expectOne({method: 'PUT', url});
      expect(request.request.body).toEqual({currency: 'EUR'});
      request.flush({currency: 'EUR', usdRate: 0.94, rateDay: '2026-12-29', purchaseRates: {}});
      fixture.detectChanges();

      expect(chosen()).toEqual(['EUR']);
    });

    it('keeps the old choice and says so when saving fails', () => {
      spyOn(console, 'error');
      http.expectOne(url).flush(forints);
      fixture.detectChanges();

      buttons()[1].click();
      http.expectOne({method: 'PUT', url}).flush('', {status: 500, statusText: 'Server Error'});
      fixture.detectChanges();

      expect(chosen()).toEqual(['HUF']);
      expect(page().querySelector('.currency [role="alert"]')!.textContent).toContain('could not be saved');
    });

    it('offers a retry when loading fails', () => {
      spyOn(console, 'error');
      http.expectOne(url).flush('', {status: 500, statusText: 'Server Error'});
      fixture.detectChanges();

      page().querySelector<HTMLButtonElement>('.currency .retry')!.click();
      http.expectOne(url).flush(forints);
      fixture.detectChanges();

      expect(chosen()).toEqual(['HUF']);
    });
  });

  it('logs out from the profile page', () => {
    const auth = TestBed.inject(AuthService);
    const logout = spyOn(auth, 'logout');

    (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('button.logout')!.click();

    expect(logout).toHaveBeenCalled();
  });
});
