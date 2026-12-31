import { details } from './details';

describe('details', () => {
  const transaction = {day: '2026-12-03', startedAt: '2026-12-03T00:00:00', fee: 0, balanceAfter: null};

  it('leaves out what is not known', () => {
    expect(details(transaction, 'EUR')).toBe('');
  });

  it('says when it was made if it was completed later', () => {
    expect(details({...transaction, startedAt: '2026-12-01T00:00:00'}, 'EUR')).toBe('Made Dec 1, 2026');
    expect(details({...transaction, startedAt: '2026-12-01T08:14:05', kind: 'CARD', fee: 1, balanceAfter: 0}, 'EUR'))
      .toBe('Card payment · Made Dec 1, 2026, 8:14 AM · Fee €1.00 · Balance after €0.00');
  });
});
