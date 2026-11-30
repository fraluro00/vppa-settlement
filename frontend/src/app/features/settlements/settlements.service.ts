import { inject, Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { API_URL } from '../../core/api/api.config';
import { RunResult, SettlementPage } from './settlements.types';

@Injectable({ providedIn: 'root' })
export class SettlementsService {
  private readonly http = inject(HttpClient);

  list(contractId: string, page: number, size: number): Observable<SettlementPage> {
    const params = new HttpParams()
      .set('contractId', contractId)
      .set('page', page)
      .set('size', size);
    return this.http.get<SettlementPage>(`${API_URL}/settlements`, { params });
  }

  run(period: string): Observable<RunResult> {
    const params = new HttpParams().set('period', period);
    return this.http.post<RunResult>(`${API_URL}/settlements/run`, null, { params });
  }
}
