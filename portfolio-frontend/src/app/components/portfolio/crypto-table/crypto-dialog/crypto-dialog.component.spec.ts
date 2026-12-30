import { ComponentFixture, TestBed } from '@angular/core/testing';

import { CryptoDialogComponent } from './crypto-dialog.component';
import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { MatDialogRef, MAT_DIALOG_DATA } from '@angular/material/dialog';

describe('CryptoDialogComponent', () => {
  let component: CryptoDialogComponent;
  let fixture: ComponentFixture<CryptoDialogComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [CryptoDialogComponent],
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

    fixture = TestBed.createComponent(CryptoDialogComponent);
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
    component.data.cryptoList = [];
    component.cryptoForm.patchValue({name: 'X', quantity: -1, price: 1});

    component.onSave();
    TestBed.inject(HttpTestingController).expectOne({method: 'POST', url: '/api/crypto'})
      .flush({error: 'Quantity must be more than 0'}, {status: 400, statusText: 'Bad Request'});
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).querySelector('[role="alert"]')?.textContent).toContain('Quantity must be more than 0');
  });

  // noon would hide the bug: the date picker gives midnight, in summer two hours ahead of UTC in Budapest
  it('saves the day that was picked, also in summer time', () => {
    const http = TestBed.inject(HttpTestingController);
    component.data.cryptoList = [];
    component.cryptoForm.patchValue({name: 'X', quantity: 1, price: 1, purchaseDate: new Date(2025, 6, 18)});

    component.onSave();

    expect(http.expectOne({method: 'POST', url: '/api/crypto'}).request.body.purchaseDate).toBe('2025-07-18');
  });

  it('sends the coin id and only what the server takes', () => {
    component.data.cryptoList = [{id: 'bitcoin', name: 'Bitcoin', symbol: 'btc'}];
    component.cryptoForm.patchValue({name: 'Bitcoin', quantity: 2, price: 100, purchaseDate: new Date(2025, 6, 18)});

    component.onSave();

    expect(TestBed.inject(HttpTestingController).expectOne({method: 'POST', url: '/api/crypto'}).request.body).toEqual(
      {id: 'bitcoin', quantity: 2, price: 100, purchaseDate: '2025-07-18', groupId: ''});
  });

  it('saves the coin that was picked when two share a name', () => {
    const list = [{id: 'first', name: 'Twin', symbol: 'aaa'}, {id: 'second', name: 'Twin', symbol: 'bbb'}];
    component.data.cryptoList = list;
    component.cryptoForm.patchValue({quantity: 1, price: 1});
    component.cryptoForm.get('name')!.setValue(list[1]);

    component.onSave();

    expect(TestBed.inject(HttpTestingController).expectOne({method: 'POST', url: '/api/crypto'}).request.body.id).toBe('second');
  });

  it('does not let the coin of a purchase be changed', async () => {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      imports: [CryptoDialogComponent],
      providers: [
        provideNoopAnimations(), provideHttpClient(), provideHttpClientTesting(),
        {provide: MatDialogRef, useValue: {}},
        {provide: MAT_DIALOG_DATA, useValue: {cryptoList: [], element: {id: 1, coinId: 'bitcoin', name: 'Bitcoin', symbol: 'btc'}}}
      ]
    });

    const edit = TestBed.createComponent(CryptoDialogComponent);
    edit.detectChanges();

    expect(edit.componentInstance.cryptoForm.get('name')!.disabled).toBeTrue();
  });
});
