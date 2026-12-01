import { Injectable, signal } from '@angular/core';

export interface Toast {
  id: number;
  message: string;
  type: 'success' | 'error' | 'info' | 'warning';
}

@Injectable({ providedIn: 'root' })
export class ToastService {
  private _counter = 0;
  readonly toasts = signal<Toast[]>([]);

  success(message: string): void {
    this.add(message, 'success', 4000);
  }

  info(message: string): void {
    this.add(message, 'info', 4000);
  }

  warning(message: string): void {
    this.add(message, 'warning', 8000);
  }

  error(message: string): void {
    this.add(message, 'error', 8000);
  }

  dismiss(id: number): void {
    this.toasts.update((t) => t.filter((toast) => toast.id !== id));
  }

  private add(message: string, type: Toast['type'], delayMs: number): void {
    const id = ++this._counter;
    this.toasts.update((t) => [...t, { id, message, type }]);
    setTimeout(() => this.dismiss(id), delayMs);
  }
}
