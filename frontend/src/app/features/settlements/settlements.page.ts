import { ChangeDetectionStrategy, Component } from '@angular/core';

@Component({
  selector: 'app-settlements-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<p style="padding:2rem;color:var(--color-text-secondary)">
    Pantalla de liquidaciones — próximamente (T19)
  </p>`,
})
export class SettlementsPage {}
