import { HttpErrorResponse } from '@angular/common/http';
import { FormControl, FormGroup } from '@angular/forms';
import { describe, expect, it } from 'vitest';
import { applyServerErrors } from './server-errors';

function form() {
  return new FormGroup({
    counterparty: new FormControl(''),
    capacityMw: new FormControl(0),
  });
}

const badRequest = (error: unknown) => new HttpErrorResponse({ status: 400, error });

describe('applyServerErrors', () => {
  it('asigna el mensaje al control del campo y no devuelve nada', () => {
    const f = form();
    const msg = applyServerErrors(
      f,
      badRequest({ errors: [{ field: 'capacityMw', message: 'Debe ser positivo' }] }),
    );
    expect(msg).toBeNull();
    expect(f.get('capacityMw')!.errors).toEqual({ serverError: 'Debe ser positivo' });
    expect(f.get('counterparty')!.errors).toBeNull();
  });

  it('usa un mensaje genérico si la violación no trae texto', () => {
    const f = form();
    applyServerErrors(f, badRequest({ errors: [{ field: 'counterparty' }] }));
    expect(f.get('counterparty')!.errors).toEqual({ serverError: 'Valor inválido' });
  });

  it('devuelve unidos los mensajes de campos que no existen en el formulario', () => {
    const f = form();
    const msg = applyServerErrors(
      f,
      badRequest({
        errors: [
          { field: 'startDate', message: 'Fecha inválida' },
          { message: 'Contrato solapado' },
        ],
      }),
    );
    expect(msg).toBe('Fecha inválida; Contrato solapado');
  });

  it('mezcla: mapea los campos conocidos y devuelve solo el resto', () => {
    const f = form();
    const msg = applyServerErrors(
      f,
      badRequest({
        errors: [
          { field: 'capacityMw', message: 'Debe ser positivo' },
          { message: 'Contrato solapado' },
        ],
      }),
    );
    expect(msg).toBe('Contrato solapado');
    expect(f.get('capacityMw')!.errors).toEqual({ serverError: 'Debe ser positivo' });
  });

  it('sin lista de errores devuelve el detail del ProblemDetail', () => {
    expect(applyServerErrors(form(), badRequest({ detail: 'Período inválido' }))).toBe(
      'Período inválido',
    );
  });

  it('sin lista ni detail devuelve null', () => {
    expect(applyServerErrors(form(), badRequest({}))).toBeNull();
  });
});
