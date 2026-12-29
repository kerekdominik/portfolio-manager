import { ComponentFixture, TestBed } from '@angular/core/testing';

import { Oauth2RedirectComponent } from './oauth2-redirect.component';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { ActivatedRoute, provideRouter, Router } from '@angular/router';
import { of } from 'rxjs';
import { AuthService } from '../../core/services/auth.service';

describe('Oauth2RedirectComponent', () => {
  let component: Oauth2RedirectComponent;
  let fixture: ComponentFixture<Oauth2RedirectComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Oauth2RedirectComponent],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([])
      ]
    })
    .compileComponents();

    fixture = TestBed.createComponent(Oauth2RedirectComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('keeps the token out of the browser history', () => {
    const navigate = spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    const setToken = spyOn(TestBed.inject(AuthService), 'setToken');
    TestBed.inject(ActivatedRoute).queryParams = of({token: 'secret'});

    component.ngOnInit();

    expect(setToken).toHaveBeenCalledWith('secret');
    expect(navigate).toHaveBeenCalledWith(['/dashboard'], {replaceUrl: true});
  });

  it('goes to the login page without a token', () => {
    const navigate = spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    TestBed.inject(ActivatedRoute).queryParams = of({});

    component.ngOnInit();

    expect(navigate).toHaveBeenCalledWith(['/'], {replaceUrl: true});
  });
});
