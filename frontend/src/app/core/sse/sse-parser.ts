/** Mensaje de un stream `text/event-stream` ya reensamblado. */
export interface SseMessage {
  /** Nombre del evento (`message` si el servidor no envía `event:`). */
  event: string;
  data: string;
  id: string | null;
}

/**
 * Parser incremental de `text/event-stream` (WHATWG HTML §9.2): admite que un mensaje, una línea o
 * incluso un CRLF lleguen partidos entre chunks. Ignora comentarios (`: ping`) y campos desconocidos.
 */
export class SseParser {
  private buffer = '';
  private event = '';
  private data: string[] = [];
  private id: string | null = null;
  private started = false;

  /** Procesa un trozo de texto y devuelve los mensajes completos que contiene. */
  push(chunk: string): SseMessage[] {
    this.buffer += chunk;
    if (!this.started && this.buffer.length > 0) {
      this.started = true;
      if (this.buffer.startsWith('﻿')) this.buffer = this.buffer.slice(1);
    }

    const messages: SseMessage[] = [];
    let start = 0;
    for (let i = 0; i < this.buffer.length; i++) {
      const ch = this.buffer[i];
      if (ch !== '\n' && ch !== '\r') continue;
      // Un '\r' al final puede ser la mitad de un CRLF: se espera al siguiente chunk.
      if (ch === '\r' && i === this.buffer.length - 1) break;
      const line = this.buffer.slice(start, i);
      if (ch === '\r' && this.buffer[i + 1] === '\n') i++;
      start = i + 1;
      const message = this.processLine(line);
      if (message) messages.push(message);
    }
    this.buffer = this.buffer.slice(start);
    return messages;
  }

  private processLine(line: string): SseMessage | null {
    if (line === '') return this.dispatch();
    if (line.startsWith(':')) return null; // comentario / latido

    const colon = line.indexOf(':');
    const field = colon === -1 ? line : line.slice(0, colon);
    let value = colon === -1 ? '' : line.slice(colon + 1);
    if (value.startsWith(' ')) value = value.slice(1);

    if (field === 'event') this.event = value;
    else if (field === 'data') this.data.push(value);
    else if (field === 'id' && !value.includes('\0')) this.id = value;
    return null;
  }

  private dispatch(): SseMessage | null {
    const hasData = this.data.length > 0;
    const message: SseMessage | null = hasData
      ? { event: this.event || 'message', data: this.data.join('\n'), id: this.id }
      : null;
    this.event = '';
    this.data = [];
    return message;
  }
}
