import { ComponentFixture, TestBed } from '@angular/core/testing';

import { DailyCryptoPricesComponent } from './daily-crypto-prices.component';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';

describe('DailyPricesComponent', () => {
  let component: DailyCryptoPricesComponent;
  let fixture: ComponentFixture<DailyCryptoPricesComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [DailyCryptoPricesComponent],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([])
      ]
    })
    .compileComponents();

    fixture = TestBed.createComponent(DailyCryptoPricesComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});
