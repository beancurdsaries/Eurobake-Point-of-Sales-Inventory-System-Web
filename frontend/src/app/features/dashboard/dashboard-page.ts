import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { InventoryApi, SalesApi } from '../../core/api';
import { Alerts, OrderSummary, SalesSummary } from '../../core/models';
import { toApiError } from '../../core/problem';
import { SessionStore } from '../../core/session';
import { ToastService } from '../../core/toast';
import { BarChart, BarPoint } from '../../shared/bar-chart';
import { Loaves } from '../../shared/brand';
import { Icon } from '../../shared/icon';
import { PesoPipe } from '../../shared/peso.pipe';
import { isoDate } from '../../shared/dates';

@Component({
  selector: 'eb-dashboard-page',
  imports: [RouterLink, DatePipe, PesoPipe, Icon, Loaves, BarChart],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './dashboard-page.html',
  styleUrl: './dashboard-page.scss',
})
export class DashboardPage {
  protected readonly session = inject(SessionStore);
  private readonly inventory = inject(InventoryApi);
  private readonly sales = inject(SalesApi);
  private readonly toasts = inject(ToastService);

  protected readonly now = new Date();
  protected readonly alerts = signal<Alerts | null>(null);
  protected readonly week = signal<SalesSummary | null>(null);
  protected readonly recent = signal<OrderSummary[]>([]);

  protected readonly today = computed(() => this.week()?.daily.at(-1) ?? null);
  protected readonly chart = computed<BarPoint[]>(() =>
    (this.week()?.daily ?? []).map((d) => ({
      label: new Date(d.date + 'T00:00:00').toLocaleDateString('en-PH', { weekday: 'short' }),
      value: d.revenue,
      detail: `${d.orders} orders, ₱${d.revenue.toFixed(2)}`,
    })),
  );

  constructor() {
    this.inventory.alerts().subscribe({
      next: (a) => this.alerts.set(a),
      error: (e) => this.toasts.error(toApiError(e)),
    });
    const now = new Date();
    if (this.session.isAdmin()) {
      const from = new Date(now);
      from.setDate(now.getDate() - 6);
      this.sales.summary(isoDate(from), isoDate(now)).subscribe({
        next: (s) => this.week.set(s),
        error: (e) => this.toasts.error(toApiError(e)),
      });
    }
    this.sales
      .orders({ to: isoDate(now), size: 6 })
      .subscribe({ next: (p) => this.recent.set(p.content) });
  }
}
