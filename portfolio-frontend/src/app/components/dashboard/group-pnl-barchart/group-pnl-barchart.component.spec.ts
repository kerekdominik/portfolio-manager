import { ComponentFixture, TestBed } from '@angular/core/testing';

import { GroupPnlBarChartComponent } from './group-pnl-barchart.component';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';

describe('GroupPnlBarChartComponent', () => {
  let component: GroupPnlBarChartComponent;
  let fixture: ComponentFixture<GroupPnlBarChartComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [GroupPnlBarChartComponent],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([])
      ]
    })
    .compileComponents();

    fixture = TestBed.createComponent(GroupPnlBarChartComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});
