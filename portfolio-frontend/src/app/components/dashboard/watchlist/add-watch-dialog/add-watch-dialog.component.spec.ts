import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { MatDialogRef } from '@angular/material/dialog';
import { provideNoopAnimations } from '@angular/platform-browser/animations';

import { AddWatchDialogComponent, matches } from './add-watch-dialog.component';

describe('AddWatchDialogComponent', () => {
  let fixture: ComponentFixture<AddWatchDialogComponent>;
  let component: AddWatchDialogComponent;
  let http: HttpTestingController;
  let ref: jasmine.SpyObj<MatDialogRef<AddWatchDialogComponent>>;

  const coins = [
    {id: 'bitcoin-cash', name: 'Bitcoin Cash', symbol: 'bch'},
    {id: 'wrapped-bitcoin', name: 'Wrapped Bitcoin', symbol: 'wbtc'},
    {id: 'bitcoin', name: 'Bitcoin', symbol: 'btc'}
  ];

  beforeEach(async () => {
    ref = jasmine.createSpyObj('MatDialogRef', ['close']);
    await TestBed.configureTestingModule({
      imports: [AddWatchDialogComponent],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideNoopAnimations(),
        {provide: MatDialogRef, useValue: ref}]
    }).compileComponents();
    fixture = TestBed.createComponent(AddWatchDialogComponent);
    component = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    http.expectOne('/api/crypto/list').flush(coins);
  });

  it('puts an exact name or symbol before longer matches', () => {
    const assets = coins.map(coin => ({externalId: coin.id, name: coin.name, symbol: coin.symbol}));

    expect(matches(assets, 'bitcoin').map(a => a.externalId)).toEqual(['bitcoin', 'bitcoin-cash', 'wrapped-bitcoin']);
    expect(matches(assets, 'BTC')[0].externalId).toBe('bitcoin');
    expect(matches(assets, '  ')).toEqual([]);
  });

  it('puts the coin of that name before one that only borrows it as its symbol', () => {
    const assets = [
      {externalId: 'junk', name: 'F7931A', symbol: 'bitcoin'},
      {externalId: 'bitcoin', name: 'Bitcoin', symbol: 'btc'}
    ];

    expect(matches(assets, 'bitcoin')[0].externalId).toBe('bitcoin');
  });

  it('adds the chosen coin and closes', () => {
    component.choose({externalId: 'bitcoin', name: 'Bitcoin', symbol: 'btc'});
    component.save();

    const request = http.expectOne({method: 'POST', url: '/api/watchlist'});
    expect(request.request.body).toEqual({type: 'CRYPTOCURRENCY', externalId: 'bitcoin'});
    request.flush({});
    expect(ref.close).toHaveBeenCalledWith(true);
  });

  it('offers stocks by symbol after switching', () => {
    component.select('STOCK');
    http.expectOne('/api/stock/list').flush([{symbol: 'AAPL', name: 'Apple', exchange: 'NASDAQ'}]);

    component.choose(matches(component.options, 'apple')[0]);
    component.save();

    expect(http.expectOne('/api/watchlist').request.body).toEqual({type: 'STOCK', externalId: 'AAPL'});
  });

  it('explains a duplicate and stays open', () => {
    spyOn(console, 'error');
    component.choose({externalId: 'bitcoin', name: 'Bitcoin', symbol: 'btc'});
    component.save();

    http.expectOne('/api/watchlist').flush('', {status: 409, statusText: 'Conflict'});
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('already on your watchlist');
    expect(ref.close).not.toHaveBeenCalled();
  });
});
