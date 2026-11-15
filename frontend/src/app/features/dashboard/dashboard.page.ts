import { ChangeDetectionStrategy, Component } from '@angular/core';

@Component({
  selector: 'app-dashboard-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h1>Panel</h1>
    <p>Aquí irán la gráfica de precios, las alertas activas y las últimas liquidaciones.</p>
  `,
})
export class DashboardPage {}
