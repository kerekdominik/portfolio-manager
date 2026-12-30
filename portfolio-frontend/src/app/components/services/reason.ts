import { HttpErrorResponse } from '@angular/common/http';
import { fromServer } from '../../core/i18n/i18n';

/** Why the server refused a request, in its own words if it gave any meant for people, otherwise the fallback. */
export function reason(error: HttpErrorResponse, fallback: string): string {
  const explained = (error.status >= 400 && error.status < 500) || error.status === 502 || error.status === 503;
  let body = error.error;
  if (typeof body === 'string') {
    // requests made with responseType 'text' leave the JSON unread
    try {
      body = JSON.parse(body);
    } catch {
      return fallback;
    }
  }
  return explained && typeof body?.error === 'string' ? fromServer(body.error) : fallback;
}
