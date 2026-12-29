import { routes } from './app-routing.module';

describe('AppRoutingModule', () => {
  it('redirects unknown paths to the login page', () => {
    const wildcard = routes.find(route => route.path === '**');

    expect(wildcard).toBeDefined();
    expect(wildcard?.redirectTo).toBe('');
  });
});
