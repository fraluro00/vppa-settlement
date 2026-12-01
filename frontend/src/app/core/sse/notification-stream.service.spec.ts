import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { API_URL } from '../api/api.config';
import { AuthService } from '../auth/auth.service';
import { StreamEvent } from './notification-events';
import { NotificationStreamService, SSE_FETCH } from './notification-stream.service';

// ── Stream de prueba ──────────────────────────────────────────────────────────

class FakeStream {
  private controller!: ReadableStreamDefaultController<Uint8Array>;
  private closed = false;
  readonly body = new ReadableStream<Uint8Array>({
    start: (c) => {
      this.controller = c;
    },
  });

  push(text: string): void {
    this.controller.enqueue(new TextEncoder().encode(text));
  }

  end(): void {
    if (this.closed) return;
    this.closed = true;
    this.controller.close();
  }

  /** Lo que hace el navegador cuando se aborta la petición. */
  abort(): void {
    if (this.closed) return;
    this.closed = true;
    this.controller.error(new DOMException('The operation was aborted.', 'AbortError'));
  }
}

const ALERT = {
  alertId: 'a1',
  direction: 'ABOVE',
  thresholdEurMwh: 150,
  triggeredHours: 3,
  firstHour: '2025-01-15T10:00:00+01:00',
  peakPrice: 282.34,
};
const alertFrame = (payload: unknown = ALERT) =>
  `event: alert.triggered\ndata: ${JSON.stringify(payload)}\n\n`;

// ── Montaje ───────────────────────────────────────────────────────────────────

describe('NotificationStreamService', () => {
  let streams: FakeStream[];
  let fetchMock: ReturnType<typeof vi.fn>;
  let auth: {
    token: ReturnType<typeof signal<string | null>>;
    expireSession: ReturnType<typeof vi.fn>;
  };
  let service: NotificationStreamService;
  let received: StreamEvent[];

  /** Respuesta 200 con un stream controlable; se aborta cuando se aborta la petición. */
  const okResponse = (init?: RequestInit) => {
    const stream = new FakeStream();
    streams.push(stream);
    init?.signal?.addEventListener('abort', () => stream.abort());
    return Promise.resolve(new Response(stream.body, { status: 200 }));
  };

  const tick = (ms = 0) => vi.advanceTimersByTimeAsync(ms);

  beforeEach(() => {
    vi.useFakeTimers();
    vi.spyOn(Math, 'random').mockReturnValue(0.5); // jitter neutro: ×1,0
    streams = [];
    received = [];
    fetchMock = vi.fn((_url: string, init?: RequestInit) => okResponse(init));
    auth = { token: signal<string | null>('tok'), expireSession: vi.fn() };

    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        { provide: AuthService, useValue: auth },
        { provide: SSE_FETCH, useValue: fetchMock },
      ],
    });
    service = TestBed.inject(NotificationStreamService);
    service.events$.subscribe((e) => received.push(e));
  });

  afterEach(() => {
    service.disconnect();
    vi.useRealTimers();
    vi.restoreAllMocks();
  });

  // ── Autenticación ───────────────────────────────────────────────────────────

  it('abre el stream con la cabecera Authorization y sin token en la URL', async () => {
    service.connect();
    await tick();

    expect(fetchMock).toHaveBeenCalledTimes(1);
    const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect(url).toBe(`${API_URL}/notifications/stream`);
    expect(url).not.toContain('?');
    expect(url).not.toContain('access_token');
    expect(init.headers).toEqual({ Authorization: 'Bearer tok', Accept: 'text/event-stream' });
  });

  it('sin token no abre nada', async () => {
    auth.token.set(null);
    service.connect();
    await tick();
    expect(fetchMock).not.toHaveBeenCalled();
    expect(service.status()).toBe('closed');
  });

  it('un 401 cierra la sesión, no reintenta y deja el stream cerrado', async () => {
    fetchMock.mockResolvedValue(new Response(null, { status: 401 }));
    service.connect();
    await tick();
    expect(auth.expireSession).toHaveBeenCalledTimes(1);
    expect(service.status()).toBe('closed');

    await tick(120_000);
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it('un 403 se trata igual que un 401', async () => {
    fetchMock.mockResolvedValue(new Response(null, { status: 403 }));
    service.connect();
    await tick();
    expect(auth.expireSession).toHaveBeenCalledTimes(1);
    await tick(120_000);
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  // ── Eventos ─────────────────────────────────────────────────────────────────

  it('emite los eventos tipados que llegan por el stream', async () => {
    service.connect();
    await tick();
    streams[0].push(alertFrame());
    streams[0].push(
      'event: settlement\ndata: {"settlementId":"s1","contractId":"c1","period":"2025-01","amountEur":10,"totalEnergyMwh":2,"hoursSettled":744,"expectedHours":744}\n\n',
    );
    await tick();

    expect(received.map((e) => e.type)).toEqual(['alert.triggered', 'settlement']);
    expect(received[0].payload).toMatchObject({ alertId: 'a1', peakPrice: 282.34 });
    expect(received[1].payload).toMatchObject({ contractId: 'c1' });
  });

  it('reensambla un evento partido en varios chunks', async () => {
    service.connect();
    await tick();
    const frame = alertFrame();
    streams[0].push(frame.slice(0, 20));
    streams[0].push(frame.slice(20, 55));
    streams[0].push(frame.slice(55));
    await tick();
    expect(received).toHaveLength(1);
  });

  it('ignora el latido, los eventos desconocidos y el JSON mal formado (y registra este último)', async () => {
    const warn = vi.spyOn(console, 'warn').mockImplementation(() => undefined);
    service.connect();
    await tick();
    streams[0].push(': ping\n\n');
    streams[0].push('event: otro\ndata: {}\n\n');
    streams[0].push('event: alert.triggered\ndata: {no es json\n\n');
    streams[0].push(alertFrame());
    await tick();
    expect(received).toHaveLength(1);
    expect(warn).toHaveBeenCalledTimes(1);
    expect(service.status()).toBe('open');
  });

  it('descarta y registra los eventos cuyo payload no tiene los campos esperados', async () => {
    const warn = vi.spyOn(console, 'warn').mockImplementation(() => undefined);
    service.connect();
    await tick();
    streams[0].push(alertFrame({ ...ALERT, peakPrice: undefined })); // falta un campo
    streams[0].push(alertFrame({ ...ALERT, peakPrice: '282,34' })); // tipo equivocado
    streams[0].push(alertFrame({ ...ALERT, direction: 'SIDEWAYS' })); // valor fuera de rango
    streams[0].push(alertFrame(null));
    streams[0].push('event: settlement\ndata: {"settlementId":"s1","period":"2025-01"}\n\n');
    streams[0].push(alertFrame()); // este sí es válido
    await tick();

    expect(received).toHaveLength(1);
    expect(received[0].type).toBe('alert.triggered');
    expect(warn).toHaveBeenCalledTimes(5);
    expect(warn.mock.calls[0][0]).toContain('"alert.triggered" descartado');
    expect(service.status()).toBe('open');
  });

  // ── Estado ──────────────────────────────────────────────────────────────────

  it('pasa de connecting a open al recibir la respuesta', async () => {
    service.connect();
    expect(service.status()).toBe('connecting');
    await tick();
    expect(service.status()).toBe('open');
  });

  it('connect() es idempotente', async () => {
    service.connect();
    service.connect();
    await tick();
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  // ── Reconexión ──────────────────────────────────────────────────────────────

  it('si el servidor cierra el stream tras un rato (su timeout), reconecta casi al instante', async () => {
    service.connect();
    await tick(6_000); // sano: más de 5 s abierto
    streams[0].end();
    await tick(249);
    expect(fetchMock).toHaveBeenCalledTimes(1);
    await tick(1);
    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(service.status()).toBe('open');
  });

  it('si el stream se cierra enseguida, reintenta con backoff y no en bucle', async () => {
    service.connect();
    await tick(100);
    streams[0].end(); // vivió 100 ms: no es sano
    await tick(900);
    expect(fetchMock).toHaveBeenCalledTimes(1);
    await tick(100);
    expect(fetchMock).toHaveBeenCalledTimes(2);
  });

  it('reintenta con backoff exponencial 1, 2, 4… y lo limita a 30 s', async () => {
    fetchMock.mockRejectedValue(new TypeError('network error'));
    service.connect();
    await tick();
    expect(fetchMock).toHaveBeenCalledTimes(1);

    let calls = 1;
    for (const delay of [1_000, 2_000, 4_000, 8_000, 16_000, 30_000, 30_000]) {
      await tick(delay - 1);
      expect(fetchMock).toHaveBeenCalledTimes(calls);
      await tick(1);
      expect(fetchMock).toHaveBeenCalledTimes(++calls);
    }
    expect(service.status()).toBe('reconnecting');
  });

  it('un 500 también se reintenta con backoff', async () => {
    fetchMock.mockResolvedValueOnce(new Response(null, { status: 500 }));
    service.connect();
    await tick(999);
    expect(fetchMock).toHaveBeenCalledTimes(1);
    await tick(1);
    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(auth.expireSession).not.toHaveBeenCalled();
  });

  it('tras una conexión sana el backoff vuelve a empezar en 1 s', async () => {
    fetchMock
      .mockRejectedValueOnce(new TypeError('x'))
      .mockRejectedValueOnce(new TypeError('x')) // 2 fallos: el siguiente retardo sería 4 s
      .mockImplementationOnce((_u: string, init?: RequestInit) => okResponse(init))
      .mockRejectedValueOnce(new TypeError('x'));
    service.connect();
    await tick(1_000 + 2_000); // dos reintentos hasta abrir
    await tick(6_000); // sano
    streams[0].end();
    await tick(250); // reconexión rápida → falla de nuevo
    expect(fetchMock).toHaveBeenCalledTimes(4);

    await tick(999); // el backoff vuelve a ser 1 s, no 4 s
    expect(fetchMock).toHaveBeenCalledTimes(4);
    await tick(1);
    expect(fetchMock).toHaveBeenCalledTimes(5);
  });

  it('reconecta con el token vigente en cada intento', async () => {
    service.connect();
    await tick(6_000);
    auth.token.set('tok2');
    streams[0].end();
    await tick(250);
    const [, init] = fetchMock.mock.calls[1] as [string, RequestInit];
    expect((init.headers as Record<string, string>)['Authorization']).toBe('Bearer tok2');
  });

  // ── Latido y conexión muerta ────────────────────────────────────────────────

  it('si pasa más de 65 s sin recibir nada, da la conexión por muerta y reconecta', async () => {
    service.connect();
    await tick(64_000);
    expect(fetchMock).toHaveBeenCalledTimes(1);
    await tick(1_000 + 1_000); // 65 s de silencio + 1 s de backoff
    expect(fetchMock).toHaveBeenCalledTimes(2);
  });

  it('cada latido recibido reinicia el contador de silencio', async () => {
    service.connect();
    for (let i = 0; i < 6; i++) {
      await tick(20_000);
      streams[0].push(': ping\n\n');
    }
    await tick(20_000);
    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(service.status()).toBe('open');
  });

  // ── Cierre ──────────────────────────────────────────────────────────────────

  it('disconnect() aborta la petición y no reconecta', async () => {
    service.connect();
    await tick();
    const [, init] = fetchMock.mock.calls[0] as [string, RequestInit];

    service.disconnect();
    await tick(120_000);

    expect(init.signal?.aborted).toBe(true);
    expect(service.status()).toBe('closed');
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it('disconnect() durante la espera del reintento lo cancela', async () => {
    fetchMock.mockRejectedValue(new TypeError('x'));
    service.connect();
    await tick(500);
    service.disconnect();
    await tick(60_000);
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it('connect() justo después de disconnect() no deja dos bucles abiertos', async () => {
    service.connect();
    await tick();
    service.disconnect();
    service.connect();
    await tick(10_000);

    expect(fetchMock).toHaveBeenCalledTimes(2);
    streams[1].push(alertFrame());
    await tick();
    expect(received).toHaveLength(1);
  });

  // ── reconnected$ ────────────────────────────────────────────────────────────

  describe('reconnected$', () => {
    let reconnections: number;

    beforeEach(() => {
      reconnections = 0;
      service.reconnected$.subscribe(() => reconnections++);
    });

    it('no emite en la primera apertura', async () => {
      service.connect();
      await tick(10_000);
      expect(service.status()).toBe('open');
      expect(reconnections).toBe(0);
    });

    it('emite una vez cuando el servidor cierra el stream y se vuelve a abrir', async () => {
      service.connect();
      await tick(6_000);
      streams[0].end();
      await tick(250);
      expect(fetchMock).toHaveBeenCalledTimes(2);
      expect(reconnections).toBe(1);
    });

    it('emite al recuperarse de un fallo de red, y no mientras sigue fallando', async () => {
      fetchMock
        .mockImplementationOnce((_u: string, init?: RequestInit) => okResponse(init))
        .mockRejectedValueOnce(new TypeError('network error'))
        .mockRejectedValueOnce(new TypeError('network error'));
      service.connect();
      await tick(6_000); // abierto
      streams[0].end();
      await tick(250); // 2.ª llamada: falla
      await tick(1_000); // 3.ª llamada: falla
      expect(fetchMock).toHaveBeenCalledTimes(3);
      expect(reconnections).toBe(0);

      await tick(2_000); // 4.ª llamada: abre
      expect(fetchMock).toHaveBeenCalledTimes(4);
      expect(reconnections).toBe(1);
    });

    it('emite una vez por cada caída', async () => {
      service.connect();
      await tick(6_000);
      streams[0].end();
      await tick(250);
      await tick(6_000);
      streams[1].end();
      await tick(250);
      expect(reconnections).toBe(2);
    });

    it('tras un disconnect() la siguiente sesión empieza de cero: su primera apertura no cuenta', async () => {
      service.connect();
      await tick(6_000);
      service.disconnect();
      service.connect();
      await tick(6_000);
      expect(fetchMock).toHaveBeenCalledTimes(2);
      expect(reconnections).toBe(0);
    });

    it('una conexión sin respuesta válida no emite', async () => {
      fetchMock.mockResolvedValue(new Response(null, { status: 500 }));
      service.connect();
      await tick(10_000);
      expect(reconnections).toBe(0);
    });
  });
});
