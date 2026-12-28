import { ComponentFixture, TestBed } from '@angular/core/testing';

import { PortfolioCompositionComponent } from './portfolio-composition.component';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';

describe('PortfolioCompositionComponent', () => {
  let component: PortfolioCompositionComponent;
  let fixture: ComponentFixture<PortfolioCompositionComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [PortfolioCompositionComponent],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([])
      ]
    })
    .compileComponents();

    fixture = TestBed.createComponent(PortfolioCompositionComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});
