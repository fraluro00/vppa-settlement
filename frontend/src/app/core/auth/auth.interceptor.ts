import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { API_URL } from '../api/api.config';
import { ToastService } from '../toast/toast.service';
import { AuthService } from './auth.service';
import { problemDetail } from './problem-detail';

const LOGIN_PATH = '/auth/login';

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const toast = inject(ToastService);

  const isApi = req.url.startsWith(API_URL);
  const isLogin = isApi && req.url.includes(LOGIN_PATH);

  const outReq =
    isApi && auth.token()
      ? req.clone({ setHeaders: { Authorization: `Bearer ${auth.token()}` } })
      : req;

  return next(outReq).pipe(
    catchError((err: unknown) => {
      if (err instanceof HttpErrorResponse && isApi) {
        if (err.status === 401 && !isLogin) {
          auth.logout();
          router.navigate(['/login']);
        } else if (err.status === 403) {
          toast.error(problemDetail(err) ?? 'Sin permisos para realizar esta acción');
        } else if (err.status >= 500) {
          toast.error(problemDetail(err) ?? 'Error del servidor. Inténtalo de nuevo.');
        } else if (err.status === 0) {
          toast.error('Sin conexión con el servidor');
        }
        // 400, 404, 409 se propagan sin toast — cada pantalla los gestiona
      }
      return throwError(() => err);
    }),
  );
};
