import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { MenuComponent } from './menu.component';
import { setLanguage } from '../../../core/i18n/i18n';
import { AuthService } from '../../../core/services/auth.service';

describe('MenuComponent', () => {
  let fixture: ComponentFixture<MenuComponent>;
  let auth: jasmine.SpyObj<AuthService>;

  async function render(authenticated: boolean): Promise<HTMLElement> {
    auth = jasmine.createSpyObj<AuthService>('AuthService', ['isAuthenticated', 'logout']);
    auth.isAuthenticated.and.returnValue(authenticated);
    await TestBed.configureTestingModule({
      imports: [MenuComponent],
      providers: [{ provide: AuthService, useValue: auth }, provideRouter([])]
    }).compileComponents();
    fixture = TestBed.createComponent(MenuComponent);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  const links = (root: HTMLElement, selector: string) =>
    Array.from(root.querySelectorAll<HTMLAnchorElement>(`${selector} a`))
      .map(a => `${a.textContent!.trim()} ${a.getAttribute('href')}`);

  const pages = ['Overview /dashboard', 'Holdings /portfolio', 'Transactions /transactions', 'Cash flow /cash-flow', 'Profile /profile'];

  it('offers every page in the top bar and in the bottom tabs', async () => {
    const root = await render(true);

    expect(links(root, '.top-nav')).toEqual(pages);
    expect(links(root, '.bottom-nav')).toEqual(pages);
  });

  it('changes its language at once, without being created again', async () => {
    const root = await render(true);

    setLanguage('hu');
    fixture.detectChanges();
    const hungarian = links(root, '.top-nav');
    setLanguage('en');
    localStorage.removeItem('language');

    expect(hungarian).toEqual(['Áttekintés /dashboard', 'Portfólió /portfolio', 'Tranzakciók /transactions', 'Pénzforgalom /cash-flow', 'Profil /profile']);
  });

  it('logs out from the top bar', async () => {
    const root = await render(true);

    root.querySelector<HTMLButtonElement>('.top-nav button')!.click();

    expect(auth.logout).toHaveBeenCalled();
  });

  it('shows no navigation to a signed-out visitor', async () => {
    const root = await render(false);

    expect(root.querySelector('nav')).toBeNull();
  });
});
