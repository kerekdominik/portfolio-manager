import { ComponentFixture, TestBed } from '@angular/core/testing';

import { StockDialogComponent } from './stock-dialog.component';
import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { MatDialogRef, MAT_DIALOG_DATA } from '@angular/material/dialog';

describe('StockDialogComponent', () => {
  let component: StockDialogComponent;
  let fixture: ComponentFixture<StockDialogComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [StockDialogComponent],
      providers: [
        provideNoopAnimations(),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: MatDialogRef, useValue: {} },
        { provide: MAT_DIALOG_DATA, useValue: {} }
      ]
    })
    .compileComponents();

    fixture = TestBed.createComponent(StockDialogComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('says that the price is in dollars, whatever the main currency is', () => {
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Price in USD');
  });

  it('shows why saving was refused', () => {
    spyOn(console, 'error');
    component.data.stockList = [];
    component.stockForm.patchValue({name: 'X', quantity: -1, price: 1});

    component.onSave();
    TestBed.inject(HttpTestingController).expectOne({method: 'POST', url: '/api/stock'})
      .flush({error: 'Quantity must be more than 0'}, {status: 400, statusText: 'Bad Request'});
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).querySelector('[role="alert"]')?.textContent).toContain('Quantity must be more than 0');
  });

  // noon would hide the bug: the date picker gives midnight, in summer two hours ahead of UTC in Budapest
  it('saves the day that was picked, also in summer time', () => {
    const http = TestBed.inject(HttpTestingController);
    component.data.stockList = [];
    component.stockForm.patchValue({name: 'X', quantity: 1, price: 1, purchaseDate: new Date(2025, 6, 18)});

    component.onSave();

    expect(http.expectOne({method: 'POST', url: '/api/stock'}).request.body.purchaseDate).toBe('2025-07-18');
  });

  it('sends only what the server takes', () => {
    component.data.stockList = [{symbol: 'AAPL', name: 'Apple', exchange: 'NASDAQ'}];
    component.stockForm.patchValue({name: 'Apple', quantity: 2, price: 100, purchaseDate: new Date(2025, 6, 18)});

    component.onSave();

    expect(TestBed.inject(HttpTestingController).expectOne({method: 'POST', url: '/api/stock'}).request.body).toEqual(
      {symbol: 'AAPL', name: 'Apple', exchange: 'NASDAQ', quantity: 2, price: 100, purchaseDate: '2025-07-18', groupId: ''});
  });

  it('saves the stock that was picked when two share a name', () => {
    const list = [
      {id: 'AAA', symbol: 'AAA', name: 'Twin', exchange: 'NYSE'},
      {id: 'BBB', symbol: 'BBB', name: 'Twin', exchange: 'NASDAQ'}
    ];
    component.data.stockList = list;
    component.stockForm.patchValue({quantity: 1, price: 1});
    component.stockForm.get('name')!.setValue(list[1]);

    component.onSave();

    const body = TestBed.inject(HttpTestingController).expectOne({method: 'POST', url: '/api/stock'}).request.body;
    expect([body.symbol, body.name, body.exchange]).toEqual(['BBB', 'Twin', 'NASDAQ']);
  });

  it('does not let the stock of a purchase be changed', () => {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      imports: [StockDialogComponent],
      providers: [
        provideNoopAnimations(), provideHttpClient(), provideHttpClientTesting(),
        {provide: MatDialogRef, useValue: {}},
        {provide: MAT_DIALOG_DATA, useValue: {stockList: [], element: {id: 1, symbol: 'AAA', name: 'Twin', exchange: 'NYSE'}}}
      ]
    });

    const edit = TestBed.createComponent(StockDialogComponent);
    edit.detectChanges();

    expect(edit.componentInstance.stockForm.get('name')!.disabled).toBeTrue();
  });
});
