import { Injectable, Provider } from '@angular/core';
import { DateAdapter, MAT_DATE_FORMATS, MAT_NATIVE_DATE_FORMATS, NativeDateAdapter } from '@angular/material/core';
import { MatDatepickerIntl } from '@angular/material/datepicker';
import { language, locale, t } from './i18n';

/** The date picker of the forms in the chosen language; a form is opened anew, so it reads the language once. */
@Injectable()
export class LanguageDateAdapter extends NativeDateAdapter {
  constructor() {
    super();
    this.setLocale(locale());
  }

  override getFirstDayOfWeek(): number {
    return language() === 'hu' ? 1 : 0;
  }

  /** Also reads dates typed year first, such as 2026. 12. 29., which the browser does not reliably understand. */
  override parse(value: unknown): Date | null {
    const typed = typeof value === 'string' && /^\s*(\d{4})\s*[./-]\s*(\d{1,2})\s*[./-]\s*(\d{1,2})\.?\s*$/.exec(value);
    if (!typed) {
      return super.parse(value);
    }
    const [year, month, date] = typed.slice(1).map(Number);
    const parsed = new Date(year, month - 1, date);
    return parsed.getMonth() === month - 1 ? parsed : this.invalid();
  }
}

@Injectable()
export class LanguageDatepickerIntl extends MatDatepickerIntl {
  override calendarLabel = t('calendar.label');
  override openCalendarLabel = t('calendar.open');
  override closeCalendarLabel = t('calendar.close');
  override prevMonthLabel = t('calendar.previousMonth');
  override nextMonthLabel = t('calendar.nextMonth');
  override prevYearLabel = t('calendar.previousYear');
  override nextYearLabel = t('calendar.nextYear');
  override prevMultiYearLabel = t('calendar.previousYears');
  override nextMultiYearLabel = t('calendar.nextYears');
  override switchToMonthViewLabel = t('calendar.chooseDate');
  override switchToMultiYearViewLabel = t('calendar.chooseMonth');
}

export const CALENDAR_PROVIDERS: Provider[] = [
  {provide: DateAdapter, useClass: LanguageDateAdapter},
  {provide: MAT_DATE_FORMATS, useValue: MAT_NATIVE_DATE_FORMATS},
  {provide: MatDatepickerIntl, useClass: LanguageDatepickerIntl}
];
