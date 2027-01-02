import { setLanguage } from '../../core/i18n/i18n';
import { Category } from '../../components/services/category.service';
import { fullName, wholeOf } from './category-name';

describe('The name of a category', () => {
  const category = (id: number, name: string | null, parentId: number | null = null): Category =>
    ({id, name, standard: name ? null : 'TRANSPORT', type: 'SPENDING', fixed: false, transactions: 0, parentId});
  const transport = category(24, null);
  const car = category(40, 'Car');
  const tickets = category(41, 'Tickets', 24);
  const fuel = category(42, 'Fuel', 40);
  const all = [transport, tickets, car, fuel];

  afterEach(() => {
    setLanguage('en');
    localStorage.removeItem('language');
  });

  it('has the category of a subcategory in front, in the language that is shown', () => {
    setLanguage('en');
    expect(all.map(one => fullName(one, all))).toEqual(['Transport', 'Transport › Tickets', 'Car', 'Car › Fuel']);
    setLanguage('hu');
    expect(fullName(tickets, all)).toBe('Közlekedés › Tickets');
  });

  it('is of the whole category or of one of its subcategories', () => {
    expect(wholeOf(fuel, all)).toBe(car);
    expect(wholeOf(car, all)).toBe(car);
  });
});
