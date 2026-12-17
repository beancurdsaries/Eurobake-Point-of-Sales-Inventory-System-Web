import { DatePipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  computed,
  inject,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter, interval } from 'rxjs';
import { InventoryApi } from '../core/api';
import { SessionStore } from '../core/session';
import { Brand } from '../shared/brand';
import { Icon } from '../shared/icon';

interface NavItem {
  path: string;
  label: string;
  icon: string;
  adminOnly?: boolean;
  exact?: boolean;
}

@Component({
  selector: 'eb-shell',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, Brand, Icon, DatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './shell.html',
  styleUrl: './shell.scss',
})
export class Shell {
  protected readonly session = inject(SessionStore);
  private readonly router = inject(Router);
  private readonly inventory = inject(InventoryApi);

  protected readonly now = signal(new Date());
  protected readonly menuOpen = signal(false);
  protected readonly alertCount = signal(0);

  private readonly items: NavItem[] = [
    { path: '/', label: 'Overview', icon: 'dashboard', exact: true },
    { path: '/pos', label: 'Register', icon: 'pos' },
    { path: '/inventory', label: 'Products & stock', icon: 'stock', exact: true },
    { path: '/inventory/alerts', label: 'Stock alerts', icon: 'alert' },
    { path: '/orders', label: 'Orders', icon: 'receipt' },
    { path: '/reports', label: 'Reports', icon: 'reports', adminOnly: true },
    { path: '/accounts', label: 'Accounts', icon: 'accounts', adminOnly: true },
    { path: '/activity', label: 'Activity log', icon: 'activity', adminOnly: true },
  ];

  protected readonly nav = computed(() =>
    this.items.filter((i) => !i.adminOnly || this.session.isAdmin()),
  );

  constructor() {
    const destroyRef = inject(DestroyRef);
    interval(30_000)
      .pipe(takeUntilDestroyed(destroyRef))
      .subscribe(() => this.now.set(new Date()));
    this.router.events
      .pipe(
        filter((e) => e instanceof NavigationEnd),
        takeUntilDestroyed(destroyRef),
      )
      .subscribe(() => {
        this.menuOpen.set(false);
        this.refreshAlerts();
      });
    this.refreshAlerts();
  }

  protected logout(): void {
    this.session.end();
    this.router.navigate(['/login']);
  }

  private refreshAlerts(): void {
    this.inventory.alerts().subscribe({
      next: (a) => this.alertCount.set(a.lowStock.length + a.expiringSoon.length),
      error: () => this.alertCount.set(0),
    });
  }
}
