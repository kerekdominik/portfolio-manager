import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { Subject } from 'rxjs';

import { Key, setLanguage, t } from '../../../core/i18n/i18n';
import { toIsoDate } from '../../services/dates';
import { SoldOrMistakeComponent } from './sold-or-mistake.component';
import { en, hu } from './texts';

describe('SoldOrMistakeComponent', () => {
  let fixture: ComponentFixture<SoldOrMistakeComponent>;
  let page: HTMLElement;
  let ref: jasmine.SpyObj<MatDialogRef<SoldOrMistakeComponent>>;
  let save: jasmine.Spy;
  let answer: Subject<unknown>;

  beforeEach(() => {
    ref = jasmine.createSpyObj('MatDialogRef', ['close']);
    answer = new Subject();
    save = jasmine.createSpy('save').and.returnValue(answer);
    TestBed.configureTestingModule({
      imports: [SoldOrMistakeComponent],
      providers: [
        provideNoopAnimations(),
        {provide: MatDialogRef, useValue: ref},
        {provide: MAT_DIALOG_DATA, useValue: {
          lot: {symbol: 'aapl', quantity: 10, purchaseDate: '2026-01-02'}, removed: 3, save}}
      ]
    });
    fixture = TestBed.createComponent(SoldOrMistakeComponent);
    page = fixture.nativeElement;
    fixture.detectChanges();
  });

  afterEach(() => setLanguage('en'));

  const submit = () => page.querySelector<HTMLButtonElement>('button[type="submit"]')!;

  function choose(reason: 'SOLD' | 'MISTAKE') {
    page.querySelector<HTMLInputElement>(`input[value="${reason}"]`)!.click();
    fixture.detectChanges();
  }

  function enter(date: Date | null, price: number | null) {
    fixture.componentInstance.form.patchValue({date, price});
    fixture.detectChanges();
  }

  function press(button: HTMLButtonElement) {
    button.click();
    fixture.detectChanges();
  }

  it('asks what happened to the part that goes and waits for an answer', () => {
    expect(page.textContent).toContain('3 AAPL');
    expect(page.querySelector('input[type="number"]')).toBeNull();
    expect(submit().disabled).toBeTrue();
  });

  it('saves a sale with its date and price', () => {
    choose('SOLD');
    expect(toIsoDate(fixture.componentInstance.form.value.date!)).toBe(toIsoDate(new Date()));
    expect(submit().disabled).withContext('without a price').toBeTrue();

    enter(new Date(2026, 0, 5), 120.5);
    press(submit());

    expect(save).toHaveBeenCalledOnceWith({reason: 'SOLD', previousQuantity: 10, date: '2026-01-05', price: 120.5});
    answer.next({});
    expect(ref.close).toHaveBeenCalledOnceWith(true);
  });

  it('needs no date and price for a mistake', () => {
    choose('SOLD');
    choose('MISTAKE');

    expect(page.querySelector('input[type="number"]')).toBeNull();
    press(submit());

    expect(save).toHaveBeenCalledOnceWith({reason: 'MISTAKE', previousQuantity: 10});
  });

  it('takes only a day between the purchase and today, and no negative price', () => {
    choose('SOLD');

    enter(new Date(2026, 0, 1), 1);
    expect(submit().disabled).withContext('before the purchase').toBeTrue();
    enter(new Date(2999, 0, 1), 1);
    expect(submit().disabled).withContext('in the future').toBeTrue();
    enter(null, 1);
    expect(submit().disabled).withContext('no date').toBeTrue();
    enter(new Date(2026, 0, 2), -1);
    expect(submit().disabled).withContext('negative price').toBeTrue();
    enter(new Date(2026, 0, 2), 0);
    expect(submit().disabled).withContext('given away').toBeFalse();
  });

  it('cannot be sent twice or closed while it is being saved', () => {
    choose('MISTAKE');
    press(submit());

    expect(submit().disabled).toBeTrue();
    expect(submit().textContent).toContain('Saving');
    expect(ref.disableClose).toBeTrue();
  });

  it('shows in the chosen language why it was refused, and can be tried again', () => {
    spyOn(console, 'error');
    setLanguage('hu');
    choose('SOLD');
    enter(new Date(2026, 0, 5), 1);
    press(submit());

    answer.error(new HttpErrorResponse({status: 409, error: {error: 'The sale cannot be before the purchase'}}));
    fixture.detectChanges();

    expect(page.querySelector('[role="alert"]')!.textContent).toContain('Az eladás nem lehet a vásárlás előtt');
    expect(ref.close).not.toHaveBeenCalled();
    expect(ref.disableClose).toBeFalse();
    expect(submit().disabled).toBeFalse();
  });

  it('has every text in both languages with the same parameters', () => {
    const holes = (text: string) => (text.match(/\{\w+\}/g) ?? []).sort().join();
    for (const key of Object.keys(en) as (keyof typeof en)[]) {
      expect(holes(hu[key])).withContext(key).toBe(holes(en[key]));
      expect(t(key as Key)).toBe(en[key]);
    }
  });
});
