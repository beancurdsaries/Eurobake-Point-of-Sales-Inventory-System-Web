import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { SalesApi } from '../../core/api';
import { OrderStatus, OrderSummary, Page } from '../../core/models';
import { toApiError } from '../../core/problem';
import { ToastService } from '../../core/toast';
import { daysAgo, isoDate } from '../../shared/dates';
import { PesoPipe } from '../../shared/peso.pipe';

@Component({
  selector: 'eb-orders-page',
  imports: [FormsModule, DatePipe, PesoPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page-head">
      <div>
        <span class="eyebrow">Sales</span>
        <h1>Orders</h1>
      </div>
    </div>

    <section class="panel">
      <form class="panel-body form-grid filters" (ngSubmit)="search(0)">
        <label class="field"
          ><span>From</span><input type="date" name="from" [(ngModel)]="filter.from"
        /></label>
        <label class="field"
          ><span>To</span><input type="date" name="to" [(ngModel)]="filter.to"
        /></label>
        <label class="field">
          <span>Status</span>
          <select name="status" [(ngModel)]="filter.status">
            <option value="">Any</option>
            <option value="PAID">Paid</option>
            <option value="REFUNDED">Refunded</option>
            <option value="FAILED">Failed</option>
            <option value="PENDING">Pending</option>
          </select>
        </label>
        <label class="field"
          ><span>Cashier</span><input name="cashier" [(ngModel)]="filter.cashier" placeholder="Any"
        /></label>
        <button type="submit" class="btn btn-primary">Search</button>
      </form>

      <div class="table-wrap">
        <table class="table">
          <thead>
            <tr>
              <th scope="col">Order</th>
              <th scope="col">Date</th>
              <th scope="col">Cashier</th>
              <th scope="col">Payment</th>
              <th scope="col">Status</th>
              <th scope="col" class="num">Items</th>
              <th scope="col" class="num">Total</th>
            </tr>
          </thead>
          <tbody>
            @for (o of page()?.content; track o.id) {
              <tr class="clickable" tabindex="0" (click)="open(o)" (keydown.enter)="open(o)">
                <td class="mono">#{{ o.id }}</td>
                <td>{{ o.createdAt | date: 'd MMM y, h:mm a' }}</td>
                <td>{{ o.cashier }}</td>
                <td>{{ o.method === 'CARD' ? 'Card' : o.method === 'CASH' ? 'Cash' : '–' }}</td>
                <td>
                  <span class="badge" [class]="statusClass(o.status)">{{
                    o.status.toLowerCase()
                  }}</span>
                </td>
                <td class="num">{{ o.itemCount }}</td>
                <td class="num">{{ o.total | peso }}</td>
              </tr>
            } @empty {
              <tr>
                <td colspan="7" class="empty">
                  {{ loading() ? 'Loading…' : 'No orders match these filters.' }}
                </td>
              </tr>
            }
          </tbody>
        </table>
      </div>

      @if (page(); as p) {
        <div class="pager">
          <span
            >{{ p.totalElements }} orders · page {{ p.page + 1 }} of {{ p.totalPages || 1 }}</span
          >
          <button
            type="button"
            class="btn btn-soft btn-sm"
            (click)="search(p.page - 1)"
            [disabled]="p.page === 0"
          >
            Previous
          </button>
          <button
            type="button"
            class="btn btn-soft btn-sm"
            (click)="search(p.page + 1)"
            [disabled]="p.page + 1 >= p.totalPages"
          >
            Next
          </button>
        </div>
      }
    </section>
  `,
  styles: `
    .filters {
      align-items: end;
      border-bottom: 1px solid var(--eb-cream-100);
    }
  `,
})
export class OrdersPage {
  private readonly api = inject(SalesApi);
  private readonly router = inject(Router);
  private readonly toasts = inject(ToastService);

  protected filter = {
    from: isoDate(daysAgo(6)),
    to: isoDate(new Date()),
    status: '' as OrderStatus | '',
    cashier: '',
  };
  protected readonly page = signal<Page<OrderSummary> | null>(null);
  protected readonly loading = signal(false);

  constructor() {
    this.search(0);
  }

  protected search(page: number): void {
    this.loading.set(true);
    this.api.orders({ ...this.filter, page, size: 20 }).subscribe({
      next: (p) => {
        this.page.set(p);
        this.loading.set(false);
      },
      error: (e) => {
        this.loading.set(false);
        this.toasts.error(toApiError(e));
      },
    });
  }

  protected open(order: OrderSummary): void {
    this.router.navigate(['/orders', order.id]);
  }

  protected statusClass(status: OrderStatus): string {
    return (
      'badge ' +
      { PAID: '', REFUNDED: 'badge-warn', FAILED: 'badge-danger', PENDING: 'badge-muted' }[status]
    );
  }
}
