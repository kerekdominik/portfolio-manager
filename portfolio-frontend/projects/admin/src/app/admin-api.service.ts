import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { environment } from '../../../../src/environments/environment';

export interface AdminUser {
  id: number;
  email: string;
  username: string | null;
  firstName: string | null;
  lastName: string | null;
  role: 'USER' | 'ADMIN';
  signIn: 'PASSWORD' | 'GOOGLE';
  enabled: boolean;
  purchases: number;
}

export interface SystemStatus {
  users: number;
  disabledUsers: number;
  purchases: number;
  watchlistItems: number;
  lastPriceDate: string | null;
}

@Injectable({providedIn: 'root'})
export class AdminApiService {
  private readonly http = inject(HttpClient);
  private readonly url = `${environment.apiBaseUrl}/admin`;

  users() {
    return this.http.get<AdminUser[]>(`${this.url}/users`);
  }

  status() {
    return this.http.get<SystemStatus>(`${this.url}/status`);
  }

  setEnabled(id: number, enabled: boolean) {
    return this.http.put<void>(`${this.url}/users/${id}/enabled`, {enabled});
  }

  resetPassword(id: number) {
    return this.http.post<{ password: string }>(`${this.url}/users/${id}/password`, {});
  }

  delete(id: number) {
    return this.http.delete<void>(`${this.url}/users/${id}`);
  }
}
