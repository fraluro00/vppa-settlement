import { HttpErrorResponse } from '@angular/common/http';

export function problemDetail(err: HttpErrorResponse): string | null {
  return typeof err.error?.detail === 'string' ? err.error.detail : null;
}
