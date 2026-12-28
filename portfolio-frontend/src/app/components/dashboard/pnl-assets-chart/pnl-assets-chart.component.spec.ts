import { ComponentFixture, TestBed } from '@angular/core/testing';

import { PnlAssetsChartComponent } from './pnl-assets-chart.component';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';

describe('PnlAssetsChartComponent', () => {
  let component: PnlAssetsChartComponent;
  let fixture: ComponentFixture<PnlAssetsChartComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [PnlAssetsChartComponent],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([])
      ]
    })
    .compileComponents();

    fixture = TestBed.createComponent(PnlAssetsChartComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});
