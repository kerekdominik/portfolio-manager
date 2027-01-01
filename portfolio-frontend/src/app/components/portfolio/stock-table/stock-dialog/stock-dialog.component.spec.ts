import { ComponentFixture, TestBed } from '@angular/core/testing';

import { StockDialogComponent } from './stock-dialog.component';
import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { MatDialog, MatDialogRef, MAT_DIALOG_DATA } from '@angular/material/dialog';
import { Subject } from 'rxjs';
import { SoldOrMistakeData } from '../../sold-or-mistake/sold-or-mistake-data';
import { SoldOrMistakeComponent } from '../../sold-or-mistake/sold-or-mistake.component';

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
      {symbol: 'AAPL', name: 'Apple', exchange: 'NASDAQ', quantity: 2, price: 100, purchaseDate: '2025-07-18', groupId: '', paidFromOutside: false});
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

  describe('of an existing purchase', () => {
    let edit: ComponentFixture<StockDialogComponent>;
    let http: HttpTestingController;
    let close: jasmine.Spy;
    let answer: Subject<boolean | undefined>;
    let open: jasmine.Spy;

    beforeEach(() => {
      close = jasmine.createSpy('close');
      TestBed.resetTestingModule();
      TestBed.configureTestingModule({
        imports: [StockDialogComponent],
        providers: [
          provideNoopAnimations(), provideHttpClient(), provideHttpClientTesting(),
          {provide: MatDialogRef, useValue: {close}},
          {provide: MAT_DIALOG_DATA, useValue: {stockList: [], element: {id: 5, symbol: 'AAA', name: 'Twin', exchange: 'NYSE', quantity: 10, price: 100, currentPrice: 110, purchaseDate: '2026-01-02', paidFromOutside: true}}}
        ]
      });
      answer = new Subject();
      open = spyOn(TestBed.inject(MatDialog), 'open')
        .and.returnValue({afterClosed: () => answer} as unknown as MatDialogRef<unknown>);
      http = TestBed.inject(HttpTestingController);
      edit = TestBed.createComponent(StockDialogComponent);
      edit.detectChanges();
      http.expectOne('/api/groups').flush([]);
    });

    function saveQuantity(quantity: number) {
      edit.componentInstance.stockForm.patchValue({quantity});
      edit.componentInstance.onSave();
    }

    const sent = () => http.expectOne({method: 'PUT', url: '/api/stock/5'});

    /** The dialog is loaded only when it is needed. */
    async function asked(): Promise<SoldOrMistakeData> {
      await import('../../sold-or-mistake/sold-or-mistake.component');
      await new Promise(resolve => setTimeout(resolve));
      expect(open).toHaveBeenCalledOnceWith(SoldOrMistakeComponent, jasmine.anything());
      return open.calls.mostRecent().args[1].data;
    }

    it('keeps and changes whether it was paid from outside the app', () => {
      const box = (edit.nativeElement as HTMLElement).querySelector<HTMLInputElement>('.outside input')!;
      expect(box.checked).toBeTrue();
      saveQuantity(10);
      const kept = sent();
      expect(kept.request.body.paidFromOutside).toBeTrue();
      kept.flush({});

      box.click();
      saveQuantity(10);
      expect(sent().request.body.paidFromOutside).toBeFalse();
    });

    it('saves other changes without asking', () => {
      saveQuantity(10);

      const request = sent();
      expect(request.request.body.quantity).toBe(10);
      expect(request.request.body.change).toBeUndefined();
      request.flush({});
      expect(close).toHaveBeenCalledOnceWith(true);
      expect(open).not.toHaveBeenCalled();
    });

    it('corrects the past when the quantity is raised', () => {
      expect((edit.nativeElement as HTMLElement).textContent).toContain('corrects the past too');

      saveQuantity(12);

      expect(sent().request.body.change).toEqual({reason: 'MISTAKE', previousQuantity: 10});
    });

    it('asks why when the quantity is lowered, and saves everything with the answer', async () => {
      edit.componentInstance.stockForm.patchValue({purchaseDate: new Date(2026, 0, 3)});
      saveQuantity(7);

      const data = await asked();
      expect(data.removed).toBe(3);
      expect(data.lot.purchaseDate).withContext('the edited one').toBe('2026-01-03');
      http.expectNone('/api/stock/5');

      const change = {reason: 'SOLD' as const, previousQuantity: 10, date: '2026-01-05', price: 120};
      data.save(change).subscribe();
      const body = sent().request.body;
      expect([body.quantity, body.purchaseDate, body.change]).toEqual([7, '2026-01-03', change]);

      answer.next(true);
      expect(close).toHaveBeenCalledOnceWith(true);
    });

    it('stays open when the question is cancelled', async () => {
      saveQuantity(7);
      await asked();

      answer.next(undefined);
      answer.complete();

      expect(close).not.toHaveBeenCalled();
      saveQuantity(10);
      sent();
    });

    it('asks and saves only once when Update is pressed twice', async () => {
      const update = (edit.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('button[type="submit"]')!;
      saveQuantity(7);
      edit.componentInstance.onSave();
      edit.detectChanges();
      expect(update.disabled).toBeTrue();
      await asked();
      answer.complete();

      saveQuantity(12);
      edit.componentInstance.onSave();
      sent().flush({error: 'Holding not found'}, {status: 404, statusText: 'Not Found'});
      edit.detectChanges();
      expect(update.disabled).withContext('after a refusal').toBeFalse();
    });

    it('leaves it to the server to refuse a quantity of nothing', () => {
      spyOn(console, 'error');
      saveQuantity(0);

      sent().flush({error: 'Quantity must be more than 0'}, {status: 400, statusText: 'Bad Request'});
      edit.detectChanges();

      expect((edit.nativeElement as HTMLElement).querySelector('[role="alert"]')!.textContent).toContain('more than 0');
    });
  });
});
