import { Routes } from '@angular/router';
import { roleGuard, signedInGuard } from './core/http';

// Every page is its own lazily loaded chunk, so the register downloads only what it opens.
export const routes: Routes = [
  {
    path: 'login',
    title: 'Sign in · Eurobake',
    loadComponent: () => import('./features/login/login-page').then((m) => m.LoginPage),
  },
  {
    path: '',
    canActivate: [signedInGuard],
    loadComponent: () => import('./layout/shell').then((m) => m.Shell),
    children: [
      {
        path: '',
        title: 'Overview · Eurobake',
        loadComponent: () =>
          import('./features/dashboard/dashboard-page').then((m) => m.DashboardPage),
      },
      {
        path: 'pos',
        title: 'Register · Eurobake',
        loadComponent: () => import('./features/pos/pos-page').then((m) => m.PosPage),
      },
      {
        path: 'inventory',
        title: 'Products & stock · Eurobake',
        loadComponent: () =>
          import('./features/inventory/products-page').then((m) => m.ProductsPage),
      },
      {
        path: 'inventory/alerts',
        title: 'Stock alerts · Eurobake',
        loadComponent: () => import('./features/inventory/alerts-page').then((m) => m.AlertsPage),
      },
      {
        path: 'orders',
        title: 'Orders · Eurobake',
        loadComponent: () => import('./features/sales/orders-page').then((m) => m.OrdersPage),
      },
      {
        path: 'orders/:id',
        title: 'Order · Eurobake',
        loadComponent: () => import('./features/sales/order-page').then((m) => m.OrderPage),
      },
      {
        path: 'reports',
        title: 'Reports · Eurobake',
        canActivate: [roleGuard],
        data: { roles: ['ADMIN'] },
        loadComponent: () => import('./features/reports/reports-page').then((m) => m.ReportsPage),
      },
      {
        path: 'accounts',
        title: 'Accounts · Eurobake',
        canActivate: [roleGuard],
        data: { roles: ['ADMIN'] },
        loadComponent: () =>
          import('./features/accounts/accounts-page').then((m) => m.AccountsPage),
      },
      {
        path: 'activity',
        title: 'Activity log · Eurobake',
        canActivate: [roleGuard],
        data: { roles: ['ADMIN'] },
        loadComponent: () =>
          import('./features/activity/activity-page').then((m) => m.ActivityPage),
      },
      {
        path: 'settings',
        title: 'Account settings · Eurobake',
        loadComponent: () =>
          import('./features/settings/settings-page').then((m) => m.SettingsPage),
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
