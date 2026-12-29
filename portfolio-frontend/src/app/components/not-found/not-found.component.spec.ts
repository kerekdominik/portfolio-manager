import {TestBed} from '@angular/core/testing';
import {provideRouter} from '@angular/router';
import {RouterTestingHarness} from '@angular/router/testing';
import {routes} from '../../app-routing.module';
import {NotFoundComponent} from './not-found.component';

describe('NotFoundComponent', () => {
  beforeEach(() => TestBed.configureTestingModule({providers: [provideRouter(routes)]}));

  it('is shown for an unknown address and links back to the start page', async () => {
    const harness = await RouterTestingHarness.create();

    await harness.navigateByUrl('/no/such/page', NotFoundComponent);

    const page = harness.routeNativeElement!;
    expect(page.querySelector('h1')!.textContent).toContain('Page not found');
    expect(page.querySelector('a')!.getAttribute('href')).toBe('/');
  });
});
