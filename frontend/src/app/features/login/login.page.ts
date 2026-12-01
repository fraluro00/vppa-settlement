import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { AuthService } from '../../core/auth/auth.service';
import { applyServerErrors } from '../../core/forms/server-errors';

/** Mismos límites que el backend: usuario de hasta 64 caracteres y contraseña de hasta 72 bytes en UTF-8. */
export const USERNAME_MAX_LENGTH = 64;
/** En caracteres: lo orienta, pero el límite real es en bytes y lo decide el servidor (un «é» ocupa 2). */
export const PASSWORD_MAX_LENGTH = 72;

function isSafeReturnUrl(url: string | null): url is string {
  return (
    typeof url === 'string' &&
    url.startsWith('/') &&
    !url.startsWith('//') &&
    !url.startsWith('/\\')
  );
}

/** «Demasiados intentos…» con los segundos de Retry-After (el servidor expone la cabecera por CORS). */
export function tooManyAttemptsMessage(err: HttpErrorResponse): string {
  const seconds = Number(err.headers?.get('Retry-After') ?? err.error?.retryAfterSeconds);
  return Number.isInteger(seconds) && seconds > 0
    ? `Demasiados intentos fallidos. Espera ${seconds} s e inténtalo de nuevo.`
    : 'Demasiados intentos fallidos. Espera un momento e inténtalo de nuevo.';
}

@Component({
  selector: 'app-login-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule],
  templateUrl: './login.page.html',
  styleUrl: './login.page.scss',
})
export class LoginPage {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly fb = inject(FormBuilder);

  protected readonly loading = signal(false);
  protected readonly showError = signal(false);
  protected readonly formError = signal<string | null>(null);
  protected readonly usernameMaxLength = USERNAME_MAX_LENGTH;
  protected readonly passwordMaxLength = PASSWORD_MAX_LENGTH;

  protected readonly form = this.fb.nonNullable.group({
    username: ['', Validators.required],
    password: ['', Validators.required],
  });

  protected onSubmit(): void {
    if (this.form.invalid || this.loading()) return;
    this.showError.set(false);
    this.formError.set(null);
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
        if (!(err instanceof HttpErrorResponse)) return;
        if (err.status === 401) {
          this.showError.set(true);
        } else if (err.status === 429) {
          // Demasiados intentos fallidos: el servidor dice cuánto esperar en Retry-After.
          this.formError.set(tooManyAttemptsMessage(err));
        } else if (err.status === 400) {
          // Entrada demasiado larga o vacía: el mensaje del servidor va junto a su campo.
          this.formError.set(applyServerErrors(this.form, err));
          this.form.markAllAsTouched();
        }
      },
    });
  }
}
