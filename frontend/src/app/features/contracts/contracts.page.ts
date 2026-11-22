import { ChangeDetectionStrategy, Component } from '@angular/core';

@Component({
  selector: 'app-contracts-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<p style="padding:2rem;color:var(--color-text-secondary)">
    Pantalla de contratos — próximamente (T18)
  </p>`,
})
export class ContractsPage {}
