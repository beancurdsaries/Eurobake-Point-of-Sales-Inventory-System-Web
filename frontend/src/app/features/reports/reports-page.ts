import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { SalesApi } from '../../core/api';
import { SalesSummary } from '../../core/models';
import { toApiError } from '../../core/problem';
import { ToastService } from '../../core/toast';
import { BarChart, BarPoint } from '../../shared/bar-chart';
import { daysAgo, isoDate } from '../../shared/dates';
import { Icon } from '../../shared/icon';
import { PesoPipe } from '../../shared/peso.pipe';
import { toCsv } from './csv';

type Preset = 'today' | '7d' | '30d';

@Component({
  selector: 'eb-reports-page',
  imports: [FormsModule, PesoPipe, BarChart, Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page-head">
      <div>
        <span class="eyebrow">Administration</span>
        <h1>Sales reports</h1>
      </div>
      <span class="spacer"></span>
      <button
        type="button"
        class="btn btn-soft"
        (click)="exportCsv()"
        [disabled]="!summary()?.topProducts?.length"
      >
        <eb-icon name="download" [size]="18" /> Export CSV
      </button>
    </div>

    <section class="panel range">
      <form class="panel-body" (ngSubmit)="load()">
        <div class="tabs" role="group" aria-label="Date range">
          <button type="button" (click)="preset('today')">Today</button>
          <button type="button" (click)="preset('7d')">7 days</button>
          <button type="button" (click)="preset('30d')">30 days</button>
        </div>
        <label class="field"
          ><span>From</span><input type="date" name="from" [(ngModel)]="from"
        /></label>
        <label class="field"><span>To</span><input type="date" name="to" [(ngModel)]="to" /></label>
        <button type="submit" class="btn btn-primary">Show</button>
      </form>
    </section>

    @if (summary(); as s) {
      <section class="kpis" aria-label="Totals">
        <div class="kpi">
          <span class="label">Revenue</span><span class="value">{{ s.revenue | peso }}</span>
        </div>
        <div class="kpi">
          <span class="label">Orders</span><span class="value">{{ s.orders }}</span>
        </div>
        <div class="kpi">
          <span class="label">Average ticket</span
          ><span class="value">{{ s.averageTicket | peso }}</span>
        </div>
        <div class="kpi">
          <span class="label">Refunds</span
          ><span class="value">{{ s.refunds }} · {{ s.refundedAmount | peso }}</span>
        </div>
      </section>

      <div class="grid">
        <section class="panel wide">
          <div class="panel-head"><h2>Revenue per day</h2></div>
          <div class="panel-body">
            <eb-bar-chart [points]="daily()" caption="Revenue per day in the selected range" />
          </div>
        </section>

        <section class="panel">
          <div class="panel-head"><h2>Products sold</h2></div>
          <table class="table">
            <thead>
              <tr>
                <th scope="col">Product</th>
                <th scope="col" class="num">Units</th>
                <th scope="col" class="num">Revenue</th>
              </tr>
            </thead>
            <tbody>
              @for (p of s.topProducts; track p.productId) {
                <tr>
                  <td>{{ p.productName }}</td>
                  <td class="num">{{ p.quantity }}</td>
                  <td class="num">{{ p.revenue | peso }}</td>
                </tr>
              } @empty {
                <tr>
                  <td colspan="3" class="empty">No sales in this range.</td>
                </tr>
              }
            </tbody>
          </table>
        </section>

        <div class="stack">
          <section class="panel">
            <div class="panel-head"><h2>By payment method</h2></div>
            <table class="table">
              <tbody>
                @for (m of s.byMethod; track m.method) {
                  <tr>
                    <td>{{ m.method === 'CARD' ? 'Card' : 'Cash' }}</td>
                    <td class="num">{{ m.orders }} orders</td>
                    <td class="num">{{ m.amount | peso }}</td>
                  </tr>
                } @empty {
                  <tr>
                    <td class="empty">No payments.</td>
                  </tr>
                }
              </tbody>
            </table>
          </section>
          <section class="panel">
            <div class="panel-head"><h2>By cashier</h2></div>
            <table class="table">
              <tbody>
                @for (c of s.byCashier; track c.cashier) {
                  <tr>
                    <td>{{ c.cashier }}</td>
                    <td class="num">{{ c.orders }} orders</td>
                    <td class="num">{{ c.revenue | peso }}</td>
                  </tr>
                } @empty {
                  <tr>
                    <td class="empty">No sales.</td>
                  </tr>
                }
              </tbody>
            </table>
          </section>
        </div>
      </div>
    } @else {
      <p class="empty">{{ loading() ? 'Loading…' : 'Choose a range.' }}</p>
    }
  `,
  styles: `
    .range form {
      display: flex;
      flex-wrap: wrap;
      align-items: end;
      gap: var(--eb-space-4);
    }
    .range {
      margin-bottom: var(--eb-space-5);
    }
    .kpis {
      margin-bottom: var(--eb-space-5);
    }
    .grid {
      display: grid;
      gap: var(--eb-space-5);
      grid-template-columns: repeat(auto-fit, minmax(340px, 1fr));
      align-items: start;
    }
    .wide {
      grid-column: 1 / -1;
    }
    .stack {
      display: grid;
      gap: var(--eb-space-5);
    }
  `,
})
export class ReportsPage {
  private readonly api = inject(SalesApi);
  private readonly toasts = inject(ToastService);

  protected from = isoDate(daysAgo(6));
  protected to = isoDate(new Date());
  protected readonly summary = signal<SalesSummary | null>(null);
  protected readonly loading = signal(false);

  protected readonly daily = computed<BarPoint[]>(() => {
    const days = this.summary()?.daily ?? [];
    const long = days.length > 10;
    return days.map((d) => ({
      label: new Date(d.date + 'T00:00:00').toLocaleDateString(
        'en-PH',
        long ? { day: 'numeric' } : { weekday: 'short', day: 'numeric' },
      ),
      value: d.revenue,
      detail: `${d.date}: ${d.orders} orders, ₱${d.revenue.toFixed(2)}`,
    }));
  });

  constructor() {
    this.load();
  }

  protected preset(range: Preset): void {
    this.to = isoDate(new Date());
    this.from = isoDate(daysAgo(range === 'today' ? 0 : range === '7d' ? 6 : 29));
    this.load();
  }

  protected load(): void {
    if (this.from > this.to) {
      this.toasts.error('The start date must be on or before the end date.');
      return;
    }
    this.loading.set(true);
    this.api.summary(this.from, this.to).subscribe({
      next: (s) => {
        this.summary.set(s);
        this.loading.set(false);
      },
      error: (e) => {
        this.loading.set(false);
        this.toasts.error(toApiError(e));
      },
    });
  }

  protected exportCsv(): void {
    const s = this.summary();
    if (!s) {
      return;
    }
    const csv = toCsv(
      ['Product', 'Units sold', 'Revenue (PHP)'],
      s.topProducts.map((p) => [p.productName, p.quantity, p.revenue.toFixed(2)]),
    );
    const url = URL.createObjectURL(new Blob([csv], { type: 'text/csv;charset=utf-8' }));
    const link = document.createElement('a');
    link.href = url;
    link.download = `eurobake-products-sold_${s.from}_${s.to}.csv`;
    link.click();
    URL.revokeObjectURL(url);
  }
}
