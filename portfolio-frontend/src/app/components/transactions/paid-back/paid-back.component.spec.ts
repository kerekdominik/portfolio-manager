import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { setLanguage } from '../../../core/i18n/i18n';
import { BillPayment, Transaction } from '../../services/statement.service';
import { PaidBackComponent } from './paid-back.component';

describe('PaidBackComponent', () => {
  let fixture: ComponentFixture<PaidBackComponent>;
  let http: HttpTestingController;
  let element: HTMLElement;
  let changes: number;
  let declines: number;

  const money = {
    id: 30, day: '2026-12-05', startedAt: '2026-12-05T08:00:00', balanceAfter: null, kind: 'TRANSFER', shop: null, partner: 'I*** F***', amount: 450, fee: 0,
    currency: 'HUF', accountName: 'Everyday', inPockets: false, move: null, pocket: null, madeByOther: false, confirmed: false, categoryId: null,
    rememberedBy: 'PARTNER_RECEIVED', decideEachTime: false, investedIn: null, pair: null, missingSide: null, contribution: null, excluded: false,
    paidBackFor: null, paidBack: null
  } as Transaction;
  const cafe: BillPayment = {transactionId: 10, day: '2026-12-02', kind: 'CARD', shop: 'Bean Cafe', partner: null, amount: -900};
  const sent: BillPayment = {transactionId: 11, day: '2026-12-01', kind: 'TRANSFER', shop: null, partner: null, amount: -1000};

  beforeEach(() => {
    TestBed.configureTestingModule({imports: [PaidBackComponent], providers: [provideHttpClient(), provideHttpClientTesting()]});
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(PaidBackComponent);
    element = fixture.nativeElement;
    changes = 0;
    fixture.componentInstance.changed.subscribe(() => changes++);
    declines = 0;
    fixture.componentInstance.declined.subscribe(() => declines++);
  });

  afterEach(() => {
    setLanguage('en');
    localStorage.removeItem('language');
    http.verify();
  });

  function show(transaction: Partial<Transaction> = {}, suggested?: BillPayment[]) {
    fixture.componentRef.setInput('transaction', {...money, ...transaction});
    fixture.componentRef.setInput('suggested', suggested);
    fixture.componentRef.setInput('disabled', false);
    fixture.detectChanges();
  }

  function click(selector: string) {
    element.querySelector<HTMLElement>(selector)!.click();
    fixture.detectChanges();
  }

  const text = (selector: string) => element.querySelector(selector)?.textContent?.replace(/\s+/g, ' ').trim();
  const buttons = () => Array.from(element.querySelectorAll('button'), button => button.textContent!.trim());

  function pick(value: string) {
    const select = element.querySelector('select')!;
    select.value = value;
    select.dispatchEvent(new Event('change'));
    fixture.detectChanges();
  }

  function answer(likely: BillPayment[], others: BillPayment[] = []) {
    http.expectOne('/api/transactions/30/payments').flush({days: 60, likely, others});
    fixture.detectChanges();
  }

  it('offers a payment only for money received by transfer', () => {
    show();
    expect(buttons()).toEqual(['Paid back for…']);
    for (const other of [{amount: -450}, {kind: 'CASH'}, {inPockets: true}, {move: 'FROM_POCKET'}, {contribution: 'BY_USER'},
      {pair: {type: 'OWN_TRANSFER', accountName: 'Second', day: '2026-12-05', transactionId: 1, row: null}}] as Partial<Transaction>[]) {
      show(other, [cafe]);
      expect(buttons()).withContext(JSON.stringify(other)).toEqual([]);
    }
  });

  it('suggests nothing for what is excluded', () => {
    show({}, [cafe]);
    expect(buttons()).toEqual(['Confirm', 'Choose another', 'Not a split bill']);
    // the category can be the one remembered for the person
    show({categoryId: 21}, [cafe]);
    expect(buttons()).toHaveSize(3);
    show({excluded: true}, [cafe]);
    expect(buttons()).toEqual(['Paid back for…']);
  });

  it('lets the user choose another payment', () => {
    show({}, [cafe]);
    click('.choose');
    expect(text('[role=status]')).toBe('Loading the payments');
    answer([cafe], [sent]);

    const select = element.querySelector('select')!;
    expect(select.labels![0].textContent).toContain('Payment it was paid back for');
    expect(Array.from(select.options, option => option.textContent)).toEqual([
      'Choose a payment', 'Bean Cafe · Dec 2, 2026 · Ft\u00a0900.00', 'Transfer · Dec 1, 2026 · Ft\u00a01,000.00'
    ]);
    expect(Array.from(select.querySelectorAll('optgroup'), ({label}) => label)).toEqual(['Likely', 'Others']);
    expect(text('.payment-form .hint')).toContain('60 days before');
    expect(element.querySelector<HTMLButtonElement>('.primary')!.disabled).toBeTrue();
    pick('11');
    click('.primary');
    const request = http.expectOne('/api/transactions/30/paid-back-for');
    expect(request.request.body).toEqual({paymentId: 11});
    expect(element.querySelector<HTMLButtonElement>('.primary')!.disabled).toBeTrue();
    request.flush(null);
    expect(changes).toBe(1);
  });

  it('keeps the form and says why when the payment cannot be linked', () => {
    setLanguage('hu');
    show();
    click('.choose');
    answer([cafe]);
    pick('10');
    click('.primary');
    http.expectOne('/api/transactions/30/paid-back-for').flush({error: 'More would be paid back than the payment cost'}, {status: 400, statusText: 'x'});
    fixture.detectChanges();

    expect(text('.payment-form [role=alert]')).toBe('Többet fizetnének vissza, mint amennyibe a fizetés került');
    expect(element.querySelector<HTMLButtonElement>('.primary')!.disabled).toBeFalse();
    expect(changes).toBe(0);
    click('.cancel');
    expect(element.querySelector('[role=alert]')).toBeNull();
  });

  it('says so when there is nothing to choose from, or it cannot be loaded', () => {
    const logged = spyOn(console, 'error');
    show();
    click('.choose');
    http.expectOne('/api/transactions/30/payments').flush(null, {status: 500, statusText: 'x'});
    fixture.detectChanges();
    expect(text('[role=alert]')).toBe('The payments could not be loaded.');
    expect(logged).toHaveBeenCalled();

    click('.again');
    answer([]);
    expect(text('[role=status]')).toBe('In the 60 days before there is no payment that cost at least this much and of which this much is not paid back yet.');
    expect(element.querySelector('.primary')).toBeNull();
  });

  it('lets the user choose when several payments fit', () => {
    show({}, [cafe, {...cafe, transactionId: 12}]);
    expect(text('.suggestion p')).toBe('Probably paid back for one of 2 payments');
    expect(buttons()).toEqual(['Choose the payment', 'Not a split bill']);
    click('.choose');
    answer([cafe, {...cafe, transactionId: 12}]);
    expect(Array.from(element.querySelectorAll('optgroup'), ({label}) => label)).toEqual(['Likely']);
  });

  it('lets the user say that it is no split bill', () => {
    show({}, [cafe]);
    click('.decline');
    const request = http.expectOne('/api/transactions/30/split-declined');
    expect(request.request.method).toBe('PUT');
    request.flush(null, {status: 500, statusText: 'x'});
    fixture.detectChanges();
    expect(text('[role=alert]')).toContain('could not be saved');
    expect(declines).toBe(0);

    click('.decline');
    http.expectOne('/api/transactions/30/split-declined').flush(null);
    fixture.detectChanges();
    expect(declines).toBe(1);
    expect(element.querySelector('[role=alert]')).toBeNull();
  });

  it('drops the payments when the user does not wait for them', () => {
    show();
    click('.choose');
    const request = http.expectOne('/api/transactions/30/payments');
    click('.cancel');
    expect(request.cancelled).toBeTrue();
    expect(buttons()).toEqual(['Paid back for…']);
  });

  it('says when a link could not be undone', () => {
    show({paidBackFor: cafe});
    click('.unlink');
    http.expectOne('/api/transactions/30/paid-back-for').flush(null, {status: 500, statusText: 'x'});
    fixture.detectChanges();
    expect(text('[role=alert]')).toContain('could not be saved');
    expect(element.querySelector<HTMLButtonElement>('.unlink')!.disabled).toBeFalse();
  });

  it('fits a phone of 360 px', () => {
    const list = document.createElement('div');
    list.style.cssText = 'display: flex; flex-wrap: wrap; gap: 16px; width: 296px';
    element.replaceWith(list);
    list.append(element);
    show({}, [{...cafe, shop: 'Corner Grocery And Everything Else That Is Sold At The Market'}]);
    expect(list.scrollWidth).toBeLessThanOrEqual(296);
    click('.choose');
    answer([{...cafe, shop: 'Corner Grocery And Everything Else That Is Sold At The Market'}]);
    expect(list.scrollWidth).toBeLessThanOrEqual(296);
    list.remove();
  });
});
