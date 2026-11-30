import { inject, Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { API_URL } from '../../core/api/api.config';
import { Page } from '../../core/api/page';
import { AlertNotification, AlertPayload, PriceAlert } from './alerts.types';

@Injectable({ providedIn: 'root' })
export class AlertsService {
  private readonly http = inject(HttpClient);

  list(page: number, size: number): Observable<Page<PriceAlert>> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<Page<PriceAlert>>(`${API_URL}/alerts`, { params });
  }

  create(payload: AlertPayload): Observable<PriceAlert> {
    return this.http.post<PriceAlert>(`${API_URL}/alerts`, payload);
  }

  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${API_URL}/alerts/${id}`);
  }

  notifications(page: number, size: number): Observable<Page<AlertNotification>> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<Page<AlertNotification>>(`${API_URL}/alerts/notifications`, { params });
  }
}
