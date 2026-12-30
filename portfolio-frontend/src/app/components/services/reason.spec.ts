import { HttpErrorResponse } from '@angular/common/http';
import { reason } from './reason';

describe('reason', () => {
  const response = (status: number, error: unknown) => new HttpErrorResponse({status, error});

  it('passes on what the server says about a refused request', () => {
    expect(reason(response(400, {error: 'Price is required'}), 'Failed.')).toBe('Price is required');
    expect(reason(response(502, {error: 'No price'}), 'Failed.')).toBe('No price');
    expect(reason(response(503, {error: 'Not configured'}), 'Failed.')).toBe('Not configured');
  });

  it('also reads it from a response that was requested as text', () => {
    expect(reason(response(400, '{"error":"Name is required"}'), 'Failed.')).toBe('Name is required');
  });

  it('falls back when the server gives no reason meant for people', () => {
    expect(reason(response(500, {error: 'Internal Server Error'}), 'Failed.')).toBe('Failed.');
    expect(reason(response(0, new ProgressEvent('error')), 'Failed.')).toBe('Failed.');
    expect(reason(response(400, '<html>'), 'Failed.')).toBe('Failed.');
  });
});
