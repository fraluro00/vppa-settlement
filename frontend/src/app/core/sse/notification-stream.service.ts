import { inject, Injectable, InjectionToken, signal } from '@angular/core';
import { Observable, Subject } from 'rxjs';
import { API_URL } from '../api/api.config';
import { AuthService } from '../auth/auth.service';
import { StreamEvent, StreamEventType } from './notification-events';
import { SseMessage, SseParser } from './sse-parser';

/** `fetch` inyectable para poder simular el stream en los tests. */
export const SSE_FETCH = new InjectionToken<typeof fetch>('SSE_FETCH', {
  providedIn: 'root',
  factory: () => (input, init) => globalThis.fetch(input, init),
});

export type StreamStatus = 'closed' | 'connecting' | 'open' | 'reconnecting';

type Outcome = 'ended' | 'failed' | 'unauthorized' | 'aborted';

const STREAM_URL = `${API_URL}/notifications/stream`;
const EVENT_TYPES: readonly StreamEventType[] = ['alert.triggered', 'settlement'];

const BASE_DELAY_MS = 1_000;
const MAX_DELAY_MS = 30_000;
/** Cuando el servidor cierra el stream por su timeout (5 min) se vuelve a abrir casi al instante. */
const RECONNECT_AFTER_END_MS = 250;
/** Un stream que se cierra antes de esto no se considera sano: se reintenta con backoff. */
const MIN_HEALTHY_MS = 5_000;
/** El servidor manda un latido cada ~20 s: si en este tiempo no llega nada, la conexión está muerta. */
const SILENCE_TIMEOUT_MS = 65_000;

/**
 * Cliente del stream de avisos en vivo. Usa `fetch` con la cabecera `Authorization`
 * (EventSource no puede enviarla) y reconecta solo; ver ADR 0006.
 */
@Injectable({ providedIn: 'root' })
export class NotificationStreamService {
  private readonly auth = inject(AuthService);
  private readonly fetchFn = inject(SSE_FETCH);
  private readonly subject = new Subject<StreamEvent>();

  readonly events$: Observable<StreamEvent> = this.subject.asObservable();
  readonly status = signal<StreamStatus>('closed');

  private running = false;
  /** Cada connect() abre una generación nueva; los bucles de generaciones anteriores terminan solos. */
  private generation = 0;
  private failures = 0;
  private abort: AbortController | null = null;
  private cancelSleep: (() => void) | null = null;

  /** Abre el stream y lo mantiene abierto hasta `disconnect()`. Es idempotente. */
  connect(): void {
    if (this.running) return;
    this.running = true;
    this.failures = 0;
    void this.run(++this.generation);
  }

  /** Cierra el stream y deja de reconectar. */
  disconnect(): void {
    this.running = false;
    this.generation++;
    this.abort?.abort();
    this.abort = null;
    this.cancelSleep?.();
    this.status.set('closed');
  }

  private alive(generation: number): boolean {
    return this.running && generation === this.generation;
  }

  private async run(generation: number): Promise<void> {
    this.status.set('connecting');
    while (this.alive(generation)) {
      const outcome = await this.openOnce();
      if (!this.alive(generation)) return;

      if (outcome === 'unauthorized') {
        // El servidor ya no acepta el token: se cierra la sesión y la app vuelve al login.
        this.disconnect();
        this.auth.expireSession();
        return;
      }
      this.status.set('reconnecting');
      await this.sleep(outcome === 'ended' ? RECONNECT_AFTER_END_MS : this.nextBackoff());
    }
  }

  private async openOnce(): Promise<Outcome> {
    const token = this.auth.token();
    if (!token) {
      this.running = false;
      this.status.set('closed');
      return 'aborted';
    }

    const controller = new AbortController();
    this.abort = controller;
    let silent = false;
    let watchdog: ReturnType<typeof setTimeout> | undefined;
    const armWatchdog = () => {
      clearTimeout(watchdog);
      watchdog = setTimeout(() => {
        silent = true;
        controller.abort();
      }, SILENCE_TIMEOUT_MS);
    };

    try {
      armWatchdog();
      const response = await this.fetchFn(STREAM_URL, {
        headers: { Authorization: `Bearer ${token}`, Accept: 'text/event-stream' },
        cache: 'no-store',
        signal: controller.signal,
      });
      if (response.status === 401 || response.status === 403) return 'unauthorized';
      if (!response.ok || !response.body) return this.failed();

      this.status.set('open');
      const openedAt = Date.now();
      await this.read(response.body, armWatchdog);

      if (!this.running) return 'aborted';
      if (Date.now() - openedAt < MIN_HEALTHY_MS) return this.failed();
      this.failures = 0;
      return 'ended';
    } catch {
      if (controller.signal.aborted && !silent) return 'aborted';
      return this.failed();
    } finally {
      clearTimeout(watchdog);
      if (this.abort === controller) this.abort = null;
    }
  }

  private async read(body: ReadableStream<Uint8Array>, onChunk: () => void): Promise<void> {
    const reader = body.getReader();
    const decoder = new TextDecoder();
    const parser = new SseParser();
    try {
      for (;;) {
        const { done, value } = await reader.read();
        if (done) return;
        onChunk();
        for (const message of parser.push(decoder.decode(value, { stream: true }))) {
          this.dispatch(message);
        }
      }
    } finally {
      reader.releaseLock();
    }
  }

  private dispatch(message: SseMessage): void {
    const type = EVENT_TYPES.find((t) => t === message.event);
    if (!type) return;
    try {
      this.subject.next({ type, payload: JSON.parse(message.data) } as StreamEvent);
    } catch {
      // Un evento con JSON mal formado no debe tumbar el stream.
    }
  }

  private failed(): Outcome {
    this.failures++;
    return 'failed';
  }

  /** 1 s, 2 s, 4 s… hasta 30 s, con ±20 % de jitter para no sincronizar a los clientes. */
  private nextBackoff(): number {
    const base = Math.min(MAX_DELAY_MS, BASE_DELAY_MS * 2 ** (this.failures - 1));
    return Math.round(base * (0.8 + Math.random() * 0.4));
  }

  private sleep(ms: number): Promise<void> {
    return new Promise((resolve) => {
      const handle = setTimeout(() => {
        this.cancelSleep = null;
        resolve();
      }, ms);
      this.cancelSleep = () => {
        clearTimeout(handle);
        this.cancelSleep = null;
        resolve();
      };
    });
  }
}
