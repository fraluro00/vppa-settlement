import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import {
  AbstractControl,
  FormBuilder,
  FormGroup,
  ReactiveFormsModule,
  ValidationErrors,
  ValidatorFn,
  Validators,
} from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { LucideSun, LucideWind } from '@lucide/angular';
import { AuthService } from '../../core/auth/auth.service';
import { ToastService } from '../../core/toast/toast.service';
import { problemDetail } from '../../core/auth/problem-detail';
import { EurMwhPipe } from '../../core/pipes/eur-mwh.pipe';
import { MwPipe } from '../../core/pipes/mw.pipe';
import { ContractsService } from './contracts.service';
import { Contract, ContractPayload, PpaType, Technology } from './contracts.types';

// ── Validators ────────────────────────────────────────────────────────────────

/** Counts decimal places on the string representation of the value. */
export function positiveDecimalsValidator(maxDecimals = 2, maxInteger = 8): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const raw = String(control.value ?? '').trim();
    if (!raw || raw === 'null' || raw === 'undefined') return null;
    const num = Number(raw);
    if (isNaN(num) || num <= 0) return { positiveDecimals: { reason: 'nonPositive' } };
    const [intPart, decPart = ''] = raw.split('.');
    if (intPart.replace('-', '').length > maxInteger)
      return { positiveDecimals: { reason: 'tooManyIntegerDigits' } };
    if (decPart.length > maxDecimals) return { positiveDecimals: { reason: 'tooManyDecimals' } };
    return null;
  };
}

export function endDateAfterStartValidator(group: AbstractControl): ValidationErrors | null {
  const start = group.get('startDate')?.value as string | null;
  const end = group.get('endDate')?.value as string | null;
  if (!start || !end) return null;
  return end < start ? { endDateBeforeStart: true } : null;
}

// ── Helpers ───────────────────────────────────────────────────────────────────

function isoToDisplay(iso: string): string {
  const [y, m, d] = iso.split('-');
  return `${d}/${m}/${y}`;
}

export function formatVigencia(
  startDate: string,
  endDate: string | null,
): { primary: string; secondary: string | null } {
  const start = isoToDisplay(startDate);
  return endDate
    ? { primary: `${start} – ${isoToDisplay(endDate)}`, secondary: null }
    : { primary: start, secondary: 'sin vencimiento' };
}

/** Maps spring @Valid field errors to form controls; returns unmapped message or null. */
function applyServerErrors(form: FormGroup, err: HttpErrorResponse): string | null {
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

// ── Component ─────────────────────────────────────────────────────────────────

@Component({
  selector: 'app-contracts-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule, EurMwhPipe, MwPipe, LucideSun, LucideWind],
  templateUrl: './contracts.page.html',
  styleUrl: './contracts.page.scss',
})
export class ContractsPage {
  protected readonly auth = inject(AuthService);
  private readonly svc = inject(ContractsService);
  private readonly toast = inject(ToastService);
  private readonly fb = inject(FormBuilder);

  protected readonly contracts = signal<Contract[]>([]);
  protected readonly pagination = signal({ page: 0, size: 20, totalPages: 0, totalElements: 0 });
  protected readonly state = signal<'idle' | 'loading' | 'empty' | 'error'>('idle');
  protected readonly formMode = signal<'hidden' | 'create' | 'edit'>('hidden');
  protected readonly editingId = signal<string | null>(null);
  protected readonly saving = signal(false);
  protected readonly formError = signal<string | null>(null);

  protected readonly form = this.fb.nonNullable.group(
    {
      counterparty: ['', Validators.required],
      type: ['VIRTUAL' as PpaType, Validators.required],
      technology: ['SOLAR' as Technology, Validators.required],
      fixedPriceEurMwh: [
        null as unknown as number,
        [Validators.required, positiveDecimalsValidator()],
      ],
      capacityMw: [null as unknown as number, [Validators.required, positiveDecimalsValidator()]],
      startDate: ['', Validators.required],
      endDate: [null as string | null],
    },
    { validators: [endDateAfterStartValidator] },
  );

  constructor() {
    this.load(0);
  }

  protected openCreate(): void {
    this.form.reset({
      counterparty: '',
      type: 'VIRTUAL',
      technology: 'SOLAR',
      fixedPriceEurMwh: null as unknown as number,
      capacityMw: null as unknown as number,
      startDate: '',
      endDate: null,
    });
    this.formError.set(null);
    this.formMode.set('create');
    this.editingId.set(null);
  }

  protected openEdit(c: Contract): void {
    this.form.reset({
      counterparty: c.counterparty,
      type: c.type,
      technology: c.technology,
      fixedPriceEurMwh: c.fixedPriceEurMwh,
      capacityMw: c.capacityMw,
      startDate: c.startDate,
      endDate: c.endDate ?? null,
    });
    this.formError.set(null);
    this.formMode.set('edit');
    this.editingId.set(c.id);
  }

  protected cancelForm(): void {
    this.formMode.set('hidden');
  }

  protected onSave(): void {
    if (this.form.invalid || this.saving()) return;
    this.saving.set(true);
    this.formError.set(null);

    const raw = this.form.getRawValue();
    const payload: ContractPayload = {
      counterparty: raw.counterparty,
      type: raw.type,
      technology: raw.technology,
      fixedPriceEurMwh: Number(raw.fixedPriceEurMwh),
      capacityMw: Number(raw.capacityMw),
      startDate: raw.startDate,
      endDate: raw.endDate || null,
    };

    const id = this.editingId();
    const obs$ = id ? this.svc.update(id, payload) : this.svc.create(payload);

    obs$.subscribe({
      next: () => {
        this.saving.set(false);
        this.formMode.set('hidden');
        this.toast.success(id ? 'Contrato actualizado.' : 'Contrato creado.');
        this.load(id ? this.pagination().page : 0);
      },
      error: (err: unknown) => {
        this.saving.set(false);
        if (!(err instanceof HttpErrorResponse)) return;
        if (err.status === 400) {
          const msg = applyServerErrors(this.form, err);
          this.formError.set(msg);
          return;
        }
        // 401/403/5xx/red: los gestiona el interceptor. 404/409: aquí.
        if (err.status === 404 || err.status === 409) {
          this.toast.error(problemDetail(err) ?? 'No se pudo guardar el contrato.');
        }
      },
    });
  }

  protected changePageSize(event: Event): void {
    const size = Number((event.target as HTMLSelectElement).value);
    this.pagination.update((p) => ({ ...p, size }));
    this.load(0);
  }

  protected goToPage(page: number): void {
    this.load(page);
  }

  protected readonly formatVigencia = formatVigencia;

  private load(page: number): void {
    this.state.set('loading');
    this.svc.list(page, this.pagination().size).subscribe({
      next: (data) => {
        this.contracts.set(data.content);
        this.pagination.set({
          page: data.page,
          size: data.size,
          totalPages: data.totalPages,
          totalElements: data.totalElements,
        });
        this.state.set(data.content.length > 0 ? 'idle' : 'empty');
      },
      error: (err: unknown) => {
        const msg =
          err instanceof HttpErrorResponse
            ? (problemDetail(err) ?? 'Error al cargar los contratos.')
            : 'Error al cargar los contratos.';
        this.state.set('error');
        this.formError.set(msg);
      },
    });
  }
}
