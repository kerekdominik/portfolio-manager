import { ComponentFixture, TestBed } from '@angular/core/testing';

import { PortfolioValueBarchartComponent } from './portfolio-value-barchart.component';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';

describe('PortfolioValueBarchartComponent', () => {
  let component: PortfolioValueBarchartComponent;
  let fixture: ComponentFixture<PortfolioValueBarchartComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [PortfolioValueBarchartComponent],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([])
      ]
    })
    .compileComponents();

    fixture = TestBed.createComponent(PortfolioValueBarchartComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});
