import { ComponentFixture, TestBed } from '@angular/core/testing';

import { PnlDisplayComponent } from './pnl-display.component';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';

describe('PnlDisplayComponent', () => {
  let component: PnlDisplayComponent;
  let fixture: ComponentFixture<PnlDisplayComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [PnlDisplayComponent],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([])
      ]
    })
    .compileComponents();

    fixture = TestBed.createComponent(PnlDisplayComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});
