import { inject, Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { API_URL } from '../../core/api/api.config';
import { Contract, ContractPage, ContractPayload } from './contracts.types';

@Injectable({ providedIn: 'root' })
export class ContractsService {
  private readonly http = inject(HttpClient);

  list(page: number, size: number): Observable<ContractPage> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<ContractPage>(`${API_URL}/contracts`, { params });
  }

  create(payload: ContractPayload): Observable<Contract> {
    return this.http.post<Contract>(`${API_URL}/contracts`, payload);
  }

  update(id: string, payload: ContractPayload): Observable<Contract> {
    return this.http.put<Contract>(`${API_URL}/contracts/${id}`, payload);
  }
}
