import { inject, Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { API_URL } from '../../core/api/api.config';
import { HourlyPrice, IngestResult } from './prices.types';

@Injectable({ providedIn: 'root' })
export class PricesService {
  private readonly http = inject(HttpClient);

  getPrices(from: string, to: string): Observable<HourlyPrice[]> {
    const params = new HttpParams().set('from', from).set('to', to);
    return this.http.get<HourlyPrice[]>(`${API_URL}/prices`, { params });
  }

  ingest(date: string): Observable<IngestResult> {
    const params = new HttpParams().set('date', date);
    return this.http.post<IngestResult>(`${API_URL}/prices/ingest`, null, { params });
  }
}
