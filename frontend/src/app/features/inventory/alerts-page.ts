import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { InventoryApi } from '../../core/api';
import { Alerts, Movement } from '../../core/models';
import { toApiError } from '../../core/problem';
import { SessionStore } from '../../core/session';
import { ToastService } from '../../core/toast';
import { Icon } from '../../shared/icon';
import { PesoPipe } from '../../shared/peso.pipe';

@Component({
  selector: 'eb-alerts-page',
  imports: [DatePipe, PesoPipe, Icon, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page-head">
      <div>
        <span class="eyebrow">Inventory</span>
        <h1>Stock alerts</h1>
      </div>
      <span class="spacer"></span>
      @if (session.isAdmin()) {
        <button type="button" class="btn btn-soft" (click)="sweep()" [disabled]="sweeping()">
          <eb-icon name="refresh" [size]="18" /> Write off expired stock now
        </button>
      }
    </div>

    <section class="kpis" aria-label="Summary">
      <div class="kpi">
        <span class="label">Below minimum</span
        ><span class="value">{{ alerts()?.lowStock?.length ?? '–' }}</span>
      </div>
      <div class="kpi">
        <span class="label">Expiring within {{ alerts()?.expiringWithinDays ?? 2 }} days</span
        ><span class="value">{{ alerts()?.expiringSoon?.length ?? '–' }}</span>
      </div>
      <div class="kpi">
        <span class="label">Units written off (recent)</span
        ><span class="value">{{ writtenOffUnits() }}</span>
      </div>
      <div class="kpi">
        <span class="label">Value written off (recent)</span
        ><span class="value">{{ writtenOffValue() | peso }}</span>
      </div>
    </section>

    <div class="grid">
      <section class="panel">
        <div class="panel-head"><h2>Low stock</h2></div>
        <table class="table">
          <thead>
            <tr>
              <th scope="col">Product</th>
              <th scope="col" class="num">On hand</th>
              <th scope="col" class="num">Minimum</th>
            </tr>
          </thead>
          <tbody>
            @for (p of alerts()?.lowStock; track p.id) {
              <tr>
                <td>{{ p.name }}</td>
                <td class="num">{{ p.onHand }}</td>
                <td class="num muted">{{ p.criticalLevel }}</td>
              </tr>
            } @empty {
              <tr>
                <td colspan="3" class="empty">Every product is above its minimum.</td>
              </tr>
            }
          </tbody>
        </table>
      </section>

      <section class="panel">
        <div class="panel-head">
          <h2>Expiring soon</h2>
          <span class="spacer"></span
          ><a routerLink="/pos" class="btn btn-ghost btn-sm"
            >Sell first <eb-icon name="arrow" [size]="16"
          /></a>
        </div>
        <table class="table">
          <thead>
            <tr>
              <th scope="col">Product</th>
              <th scope="col">Expires</th>
              <th scope="col" class="num">Units</th>
            </tr>
          </thead>
          <tbody>
            @for (b of alerts()?.expiringSoon; track b.id) {
              <tr>
                <td>{{ b.productName }}</td>
                <td>
                  {{ b.expiresOn | date: 'EEE d MMM' }}
                  <span
                    class="badge"
                    [class.badge-danger]="b.daysLeft === 0"
                    [class.badge-warn]="b.daysLeft > 0"
                    >{{ b.daysLeft === 0 ? 'today' : b.daysLeft + 'd' }}</span
                  >
                </td>
                <td class="num">{{ b.quantity }}</td>
              </tr>
            } @empty {
              <tr>
                <td colspan="3" class="empty">Nothing expires in the next few days.</td>
              </tr>
            }
          </tbody>
        </table>
      </section>

      <section class="panel wide">
        <div class="panel-head">
          <h2>Expired and written off</h2>
          <span class="muted"
            >Batches are written off automatically just after midnight, and whenever the service
            starts.</span
          >
        </div>
        <table class="table">
          <thead>
            <tr>
              <th scope="col">When</th>
              <th scope="col">Product</th>
              <th scope="col">Batch expired</th>
              <th scope="col" class="num">Units</th>
              <th scope="col" class="num">Value</th>
            </tr>
          </thead>
          <tbody>
            @for (m of expired(); track m.id) {
              <tr>
                <td class="muted">{{ m.createdAt | date: 'd MMM, h:mm a' }}</td>
                <td>{{ m.productName }}</td>
                <td>{{ m.expiresOn | date: 'd MMM y' }}</td>
                <td class="num">{{ -m.quantity }}</td>
                <td class="num">{{ (m.unitPrice ?? 0) * -m.quantity | peso }}</td>
              </tr>
            } @empty {
              <tr>
                <td colspan="5" class="empty">No stock has expired.</td>
              </tr>
            }
          </tbody>
        </table>
      </section>
    </div>
  `,
  styles: `
    .kpis {
      margin-bottom: var(--eb-space-5);
    }
    .grid {
      display: grid;
      gap: var(--eb-space-5);
      grid-template-columns: repeat(auto-fit, minmax(340px, 1fr));
    }
    .wide {
      grid-column: 1 / -1;
    }
  `,
})
export class AlertsPage {
  protected readonly session = inject(SessionStore);
  private readonly api = inject(InventoryApi);
  private readonly toasts = inject(ToastService);

  protected readonly alerts = signal<Alerts | null>(null);
  protected readonly expired = signal<Movement[]>([]);
  protected readonly sweeping = signal(false);
  protected readonly writtenOffUnits = computed(() =>
    this.expired().reduce((n, m) => n - m.quantity, 0),
  );
  protected readonly writtenOffValue = computed(
    () =>
      this.expired().reduce(
        (sum, m) => sum + Math.round((m.unitPrice ?? 0) * 100) * -m.quantity,
        0,
      ) / 100,
  );

  constructor() {
    this.load();
  }

  private load(): void {
    this.api.alerts().subscribe({
      next: (a) => this.alerts.set(a),
      error: (e) => this.toasts.error(toApiError(e)),
    });
    this.api
      .movements({ kind: 'EXPIRED', size: 50 })
      .subscribe((page) => this.expired.set(page.content));
  }

  protected sweep(): void {
    this.sweeping.set(true);
    this.api.sweep().subscribe({
      next: (r) => {
        this.sweeping.set(false);
        this.toasts.success(
          r.batches
            ? `Wrote off ${r.units} units from ${r.batches} expired batches.`
            : 'No expired stock to write off.',
        );
        this.load();
      },
      error: (e) => {
        this.sweeping.set(false);
        this.toasts.error(toApiError(e));
      },
    });
  }
}
