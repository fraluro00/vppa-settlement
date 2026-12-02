import { computed, inject, Injectable, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { tap, map } from 'rxjs/operators';
import { Observable } from 'rxjs';
import { API_URL } from '../api/api.config';
import { AuthState, LoginResponse } from './auth.types';

const STORAGE_KEY = 'auth';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly _state = signal<AuthState | null>(null);
  private _expiryHandle: ReturnType<typeof setTimeout> | null = null;

  /** `true` cuando la sesión terminó por caducidad del token (no por cerrar sesión a mano). */
  readonly sessionExpired = signal(false);

  readonly token = computed(() => this._state()?.token ?? null);
  readonly username = computed(() => this._state()?.username ?? null);
  readonly role = computed(() => this._state()?.role ?? null);
  readonly isAdmin = computed(() => this._state()?.role === 'ADMIN');
  readonly isAuthenticated = computed(() => {
    const s = this._state();
    return s !== null && Date.now() < s.expiresAt;
  });

  constructor() {
    this.restoreSession();
  }

  login(username: string, password: string): Observable<void> {
    return this.http.post<LoginResponse>(`${API_URL}/auth/login`, { username, password }).pipe(
      tap((res) => {
        this.sessionExpired.set(false);
        const state: AuthState = {
          token: res.token,
          username: res.username ?? username, // el del servidor: «ADMIN» y «admin» son la misma persona
          role: res.role as 'ADMIN' | 'VIEWER',
          expiresAt: Date.now() + res.expiresIn * 1000,
        };
        this.saveState(state);
      }),
      map(() => undefined),
    );
  }

  /** Cierra la sesión porque el token ha caducado o el servidor ya no lo acepta. */
  expireSession(): void {
    this.sessionExpired.set(true);
    this.logout();
  }

  logout(): void {
    if (this._expiryHandle !== null) {
      clearTimeout(this._expiryHandle);
      this._expiryHandle = null;
    }
    this._state.set(null);
    sessionStorage.removeItem(STORAGE_KEY);
  }

  private saveState(state: AuthState): void {
    this._state.set(state);
    sessionStorage.setItem(STORAGE_KEY, JSON.stringify(state));
    this.scheduleExpiry(state.expiresAt);
  }

  private scheduleExpiry(expiresAt: number): void {
    if (this._expiryHandle !== null) clearTimeout(this._expiryHandle);
    const ms = expiresAt - Date.now();
    if (ms > 0) {
      this._expiryHandle = setTimeout(() => this.expireSession(), ms);
    } else {
      this.expireSession();
    }
  }

  private restoreSession(): void {
    const raw = sessionStorage.getItem(STORAGE_KEY);
    if (!raw) return;
    try {
      const state = JSON.parse(raw) as AuthState;
      if (Date.now() < state.expiresAt) {
        this._state.set(state);
        this.scheduleExpiry(state.expiresAt);
      } else {
        sessionStorage.removeItem(STORAGE_KEY);
      }
    } catch {
      sessionStorage.removeItem(STORAGE_KEY);
    }
  }
}
