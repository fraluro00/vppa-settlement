import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { AuthService } from '../../core/auth/auth.service';

function isSafeReturnUrl(url: string | null): url is string {
  return (
    typeof url === 'string' &&
    url.startsWith('/') &&
    !url.startsWith('//') &&
    !url.startsWith('/\\')
  );
}

@Component({
  selector: 'app-login-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule],
  template: `
    <div class="login-wrapper">
      <div class="login-card">
        <div class="login-brand">PPA Settlement</div>
        <p class="login-subtitle">Liquidación de contratos PPA y precios de mercado</p>

        <form [formGroup]="form" (ngSubmit)="onSubmit()" data-testid="login-form" novalidate>
          <div class="field">
            <label class="field__label" for="username">Usuario</label>
            <input
              id="username"
              class="input"
              [class.input--error]="showError()"
              formControlName="username"
              type="text"
              autocomplete="username"
              data-testid="input-username"
            />
          </div>

          <div class="field">
            <label class="field__label" for="password">Contraseña</label>
            <input
              id="password"
              class="input"
              [class.input--error]="showError()"
              formControlName="password"
              type="password"
              autocomplete="current-password"
              data-testid="input-password"
            />
          </div>

          @if (showError()) {
            <p class="login-error" role="alert" data-testid="login-error">
              Usuario o contraseña incorrectos
            </p>
          }

          <button
            class="btn btn--primary login-submit"
            type="submit"
            [disabled]="form.invalid || loading()"
            data-testid="btn-login"
          >
            {{ loading() ? 'Entrando…' : 'Iniciar sesión' }}
          </button>
        </form>
      </div>
    </div>
  `,
  styles: `
    .login-wrapper {
      min-height: 100vh;
      display: flex;
      align-items: center;
      justify-content: center;
      background: var(--color-bg);
    }

    .login-card {
      background: var(--color-surface);
      border: 1px solid var(--color-rule);
      border-radius: var(--radius-md);
      padding: var(--space-8);
      width: 100%;
      max-width: 360px;
    }

    .login-brand {
      font-size: var(--text-lg);
      font-weight: 600;
      color: var(--color-header);
      margin-bottom: var(--space-1);
    }

    .login-subtitle {
      font-size: var(--text-sm);
      color: var(--color-text-secondary);
      margin-bottom: var(--space-6);
    }

    .field {
      display: flex;
      flex-direction: column;
      gap: var(--space-1);
      margin-bottom: var(--space-4);
    }

    .field__label {
      font-size: var(--text-xs);
      font-weight: 600;
      letter-spacing: 0.05em;
      text-transform: uppercase;
      color: var(--color-text-secondary);
    }

    .login-error {
      font-size: var(--text-sm);
      color: var(--color-danger);
      margin-bottom: var(--space-3);
    }

    .login-submit {
      width: 100%;
      justify-content: center;
      margin-top: var(--space-2);
    }
  `,
})
export class LoginPage {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly fb = inject(FormBuilder);

  protected readonly loading = signal(false);
  protected readonly showError = signal(false);

  protected readonly form = this.fb.nonNullable.group({
    username: ['', Validators.required],
    password: ['', Validators.required],
  });

  protected onSubmit(): void {
    if (this.form.invalid || this.loading()) return;
    this.showError.set(false);
    this.loading.set(true);

    const { username, password } = this.form.getRawValue();
    this.auth.login(username, password).subscribe({
      next: () => {
        const returnUrl = this.route.snapshot.queryParamMap.get('returnUrl');
        this.router
          .navigateByUrl(isSafeReturnUrl(returnUrl) ? returnUrl : '/precios')
          .finally(() => this.loading.set(false));
      },
      error: (err: unknown) => {
        this.loading.set(false);
        if (err instanceof HttpErrorResponse && err.status === 401) {
          this.showError.set(true);
        }
      },
    });
  }
}
