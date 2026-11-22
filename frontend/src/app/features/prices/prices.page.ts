import { ChangeDetectionStrategy, Component } from '@angular/core';

@Component({
  selector: 'app-prices-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<p style="padding:2rem;color:var(--color-text-secondary)">
    Pantalla de precios — próximamente (T17)
  </p>`,
})
export class PricesPage {}
