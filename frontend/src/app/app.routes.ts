import { Routes } from '@angular/router';
import { adminGuard, authGuard, guestGuard } from './core/auth/auth.guard';

export const routes: Routes = [
  {
    path: 'login',
    canActivate: [guestGuard],
    title: 'Iniciar sesión · PPA Settlement',
    loadComponent: () => import('./features/login/login.page').then((m) => m.LoginPage),
  },
  {
    path: '',
    canActivate: [authGuard],
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'precios' },
      {
        path: 'precios',
        title: 'Precios · PPA Settlement',
        loadComponent: () => import('./features/prices/prices.page').then((m) => m.PricesPage),
      },
      {
        path: 'contratos',
        title: 'Contratos · PPA Settlement',
        loadComponent: () =>
          import('./features/contracts/contracts.page').then((m) => m.ContractsPage),
      },
      {
        path: 'liquidaciones',
        title: 'Liquidaciones · PPA Settlement',
        loadComponent: () =>
          import('./features/settlements/settlements.page').then((m) => m.SettlementsPage),
      },
      {
        path: 'alertas',
        title: 'Alertas · PPA Settlement',
        loadComponent: () => import('./features/alerts/alerts.page').then((m) => m.AlertsPage),
      },
    ],
  },
  { path: '**', redirectTo: 'precios' },
];

export { adminGuard };
