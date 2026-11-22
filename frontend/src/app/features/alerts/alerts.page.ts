import { ChangeDetectionStrategy, Component } from '@angular/core';

@Component({
  selector: 'app-alerts-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<p style="padding:2rem;color:var(--color-text-secondary)">
    Pantalla de alertas — próximamente (T20)
  </p>`,
})
export class AlertsPage {}
