import { describe, expect, it } from 'vitest';
import { SseMessage, SseParser } from './sse-parser';

/** Alimenta el parser con los trozos dados y junta todos los mensajes. */
function parse(...chunks: string[]): SseMessage[] {
  const parser = new SseParser();
  return chunks.flatMap((c) => parser.push(c));
}

describe('SseParser', () => {
  it('lee un evento con nombre y datos', () => {
    expect(parse('event: alert.triggered\ndata: {"a":1}\n\n')).toEqual([
      { event: 'alert.triggered', data: '{"a":1}', id: null },
    ]);
  });

  it('usa "message" si no hay nombre de evento', () => {
    expect(parse('data: hola\n\n')).toEqual([{ event: 'message', data: 'hola', id: null }]);
  });

  it('lee varios eventos en un mismo chunk', () => {
    const messages = parse('event: a\ndata: 1\n\nevent: b\ndata: 2\n\n');
    expect(messages.map((m) => [m.event, m.data])).toEqual([
      ['a', '1'],
      ['b', '2'],
    ]);
  });

  it('reensambla un evento partido en varios chunks, incluso a mitad de palabra', () => {
    const messages = parse('eve', 'nt: sett', 'lement\nda', 'ta: {"x":', '1}\n', '\n');
    expect(messages).toEqual([{ event: 'settlement', data: '{"x":1}', id: null }]);
  });

  it('no emite nada hasta que llega la línea en blanco', () => {
    const parser = new SseParser();
    expect(parser.push('event: a\ndata: 1\n')).toEqual([]);
    expect(parser.push('\n')).toHaveLength(1);
  });

  it('une varias líneas data con saltos de línea', () => {
    expect(parse('data: uno\ndata: dos\ndata: tres\n\n')[0].data).toBe('uno\ndos\ntres');
  });

  it('acepta CRLF y CR como fin de línea', () => {
    expect(parse('event: a\r\ndata: 1\r\n\r\n')).toHaveLength(1);
    // Un '\r' final espera al siguiente chunk (podría ser la mitad de un CRLF): el segundo evento aún no sale.
    expect(parse('event: a\rdata: 1\r\revent: b\rdata: 2\r\r')).toEqual([
      { event: 'a', data: '1', id: null },
    ]);
    expect(parse('event: a\rdata: 1\r\r', 'x')).toHaveLength(1);
  });

  it('un CRLF partido entre chunks no cuenta como dos saltos', () => {
    const messages = parse('event: a\r', '\ndata: 1\r', '\n\r', '\n');
    expect(messages).toEqual([{ event: 'a', data: '1', id: null }]);
  });

  it('ignora los comentarios, como el latido ": ping"', () => {
    expect(parse(': ping\n\n')).toEqual([]);
    expect(parse(': ping\n\nevent: a\ndata: 1\n\n: ping\n\n')).toHaveLength(1);
  });

  it('un comentario en mitad de un evento no lo rompe', () => {
    expect(parse('event: a\n: ping\ndata: 1\n\n')).toEqual([{ event: 'a', data: '1', id: null }]);
  });

  it('quita solo un espacio inicial del valor', () => {
    expect(parse('data:  dos espacios\n\n')[0].data).toBe(' dos espacios');
    expect(parse('data:sin espacio\n\n')[0].data).toBe('sin espacio');
  });

  it('un campo sin dos puntos se trata como valor vacío', () => {
    expect(parse('data\n\n')).toEqual([{ event: 'message', data: '', id: null }]);
  });

  it('recoge el id y conserva el último', () => {
    expect(parse('id: 7\nevent: a\ndata: 1\n\nevent: b\ndata: 2\n\n').map((m) => m.id)).toEqual([
      '7',
      '7',
    ]);
  });

  it('el nombre del evento no se arrastra al siguiente mensaje', () => {
    const messages = parse('event: a\ndata: 1\n\ndata: 2\n\n');
    expect(messages.map((m) => m.event)).toEqual(['a', 'message']);
  });

  it('descarta un evento sin datos', () => {
    expect(parse('event: a\n\n')).toEqual([]);
  });

  it('ignora campos desconocidos y retry', () => {
    expect(parse('retry: 3000\nfoo: bar\ndata: 1\n\n')).toEqual([
      { event: 'message', data: '1', id: null },
    ]);
  });

  it('quita el BOM inicial', () => {
    expect(parse('﻿data: 1\n\n')).toHaveLength(1);
  });

  it('conserva los caracteres no ASCII', () => {
    expect(parse('data: {"texto":"Liquidación ☀️"}\n\n')[0].data).toBe(
      '{"texto":"Liquidación ☀️"}',
    );
  });
});
