import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { ToastService } from './toast.service';

@Component({
  selector: 'app-toast',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="toast-region toast-region--polite" aria-live="polite" aria-atomic="false">
      @for (t of toast.toasts(); track t.id) {
        @if (t.type !== 'error') {
          <div
            class="toast toast--{{ t.type }}"
            role="status"
            data-testid="toast-item"
            [attr.data-toast-type]="t.type"
          >
            <span class="toast__message">{{ t.message }}</span>
            <button
              class="toast__close"
              (click)="toast.dismiss(t.id)"
              data-testid="toast-close"
              aria-label="Cerrar aviso"
            >
              ✕
            </button>
          </div>
        }
      }
    </div>

    <div class="toast-region toast-region--assertive" aria-live="assertive" aria-atomic="true">
      @for (t of toast.toasts(); track t.id) {
        @if (t.type === 'error') {
          <div
            class="toast toast--error"
            role="alert"
            data-testid="toast-item"
            data-toast-type="error"
          >
            <span class="toast__message">{{ t.message }}</span>
            <button
              class="toast__close"
              (click)="toast.dismiss(t.id)"
              data-testid="toast-close"
              aria-label="Cerrar aviso"
            >
              ✕
            </button>
          </div>
        }
      }
    </div>
  `,
  styles: `
    .toast-region {
      position: fixed;
      bottom: 1.5rem;
      right: 1.5rem;
      display: flex;
      flex-direction: column;
      gap: 0.5rem;
      z-index: 9999;
      pointer-events: none;
    }

    .toast {
      pointer-events: auto;
      display: flex;
      align-items: flex-start;
      gap: 0.75rem;
      padding: 0.75rem 1rem;
      border-radius: var(--radius-md, 4px);
      font-size: var(--text-base, 0.875rem);
      font-weight: 500;
      box-shadow: var(--shadow-dropdown, 0 4px 12px rgba(0, 0, 0, 0.12));
      min-width: 280px;
      max-width: 420px;
      animation: toast-in 200ms ease-out;
    }

    .toast__message {
      flex: 1;
    }

    .toast__close {
      background: none;
      border: none;
      cursor: pointer;
      opacity: 0.75;
      font-size: 0.875rem;
      padding: 0;
      color: inherit;
      line-height: 1;
      flex-shrink: 0;
    }

    .toast__close:hover {
      opacity: 1;
    }

    .toast--error {
      background: var(--color-danger, #c0392b);
      color: #fff;
    }

    .toast--info {
      background: var(--color-header, #2c3e50);
      color: var(--color-on-header, #fff);
    }

    .toast--success {
      background: var(--color-primary, #1b7340);
      color: #fff;
    }

    @keyframes toast-in {
      from {
        opacity: 0;
        transform: translateY(8px);
      }
      to {
        opacity: 1;
        transform: translateY(0);
      }
    }

    @media (prefers-reduced-motion: reduce) {
      .toast {
        animation: none;
      }
    }
  `,
})
export class ToastComponent {
  protected readonly toast = inject(ToastService);
}
