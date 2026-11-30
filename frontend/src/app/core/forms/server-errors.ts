import { HttpErrorResponse } from '@angular/common/http';
import { FormGroup } from '@angular/forms';
import { problemDetail } from '../auth/problem-detail';

/** Maps spring @Valid field errors to form controls; returns unmapped message or null. */
export function applyServerErrors(form: FormGroup, err: HttpErrorResponse): string | null {
  const violations = err.error?.errors as { field?: string; message?: string }[] | null;
  if (Array.isArray(violations)) {
    const unmatched: string[] = [];
    for (const v of violations) {
      if (v.field && form.contains(v.field)) {
        form.get(v.field)!.setErrors({ serverError: v.message ?? 'Valor inválido' });
      } else if (v.message) {
        unmatched.push(v.message);
      }
    }
    return unmatched.join('; ') || null;
  }
  return problemDetail(err);
}
