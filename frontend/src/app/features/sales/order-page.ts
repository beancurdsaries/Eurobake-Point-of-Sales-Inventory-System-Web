import { DatePipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  effect,
  inject,
  input,
  signal,
  viewChild,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { SalesApi } from '../../core/api';
import { Order } from '../../core/models';
import { ApiError, toApiError } from '../../core/problem';
import { SessionStore } from '../../core/session';
import { ToastService } from '../../core/toast';
import { Icon } from '../../shared/icon';
import { PesoPipe } from '../../shared/peso.pipe';
import { Receipt, printReceipt } from '../../shared/receipt';

@Component({
  selector: 'eb-order-page',
  imports: [FormsModule, DatePipe, PesoPipe, Icon, Receipt, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page-head no-print">
      <div>
        <a routerLink="/orders" class="btn btn-ghost btn-sm back"
          ><eb-icon name="back" [size]="16" /> Orders</a
        >
        <h1>Order #{{ id() }}</h1>
      </div>
      <span class="spacer"></span>
      @if (order(); as o) {
        <button
          type="button"
          class="btn btn-soft"
          (click)="print()"
          [disabled]="o.status !== 'PAID' && o.status !== 'REFUNDED'"
        >
          <eb-icon name="print" [size]="18" /> Print
        </button>
        @if (session.isAdmin() && o.status === 'PAID') {
          <button type="button" class="btn btn-danger" (click)="refundDialog.showModal()">
            Refund…
          </button>
        }
      }
    </div>

    @if (error(); as e) {
      <div class="alert" role="alert">{{ e.message }}</div>
    }

    @if (order(); as o) {
      <div class="layout">
        <section class="panel no-print">
          <div class="panel-head"><h2>Details</h2></div>
          <dl class="panel-body facts">
            <dt>Status</dt>
            <dd>
              <span
                class="badge"
                [class.badge-warn]="o.status === 'REFUNDED'"
                [class.badge-danger]="o.status === 'FAILED'"
                >{{ o.status.toLowerCase() }}</span
              >
            </dd>
            <dt>Date</dt>
            <dd>{{ o.createdAt | date: 'EEEE d MMMM y, h:mm a' }}</dd>
            <dt>Cashier</dt>
            <dd>{{ o.cashier }}</dd>
            <dt>Total</dt>
            <dd>{{ o.total | peso }}</dd>
            @if (o.payment; as p) {
              <dt>Payment</dt>
              <dd>
                {{ p.method === 'CARD' ? p.cardBrand + ' •••• ' + p.cardLast4 : 'Cash' }} ·
                {{ p.status.toLowerCase() }}
              </dd>
              @if (p.authCode) {
                <dt>Authorisation</dt>
                <dd class="mono">{{ p.authCode }}</dd>
              }
              <dt>Reference</dt>
              <dd class="mono">{{ p.reference }}</dd>
            }
            <dt>Request id</dt>
            <dd class="mono small">{{ o.requestId }}</dd>
            @if (o.failureReason) {
              <dt>Failure</dt>
              <dd>{{ o.failureReason }}</dd>
            }
            @if (o.refundedAt) {
              <dt>Refunded</dt>
              <dd>{{ o.refundedAt | date: 'd MMM y, h:mm a' }} by {{ o.refundedBy }}</dd>
              <dt>Reason</dt>
              <dd>{{ o.refundReason }}</dd>
            }
          </dl>
        </section>
        <section class="panel receipt-panel">
          <div class="panel-body"><eb-receipt [order]="o" /></div>
        </section>
      </div>
    } @else if (!error()) {
      <p class="empty">Loading…</p>
    }

    <dialog #refundDialog class="modal" aria-labelledby="refund-title">
      <form (ngSubmit)="refund()">
        <header>
          <h2 id="refund-title">Refund order #{{ id() }}</h2>
        </header>
        <div class="body">
          <p>
            The full amount of <strong>{{ order()?.total | peso }}</strong> goes back to the
            customer {{ order()?.payment?.method === 'CARD' ? 'on their card' : 'in cash' }}, and
            the items return to stock.
          </p>
          <label class="field">
            <span>Reason</span>
            <input
              name="reason"
              [(ngModel)]="reason"
              required
              maxlength="200"
              placeholder="Wrong item, customer complaint…"
            />
          </label>
        </div>
        <footer>
          <button type="button" class="btn btn-ghost" (click)="refundDialog.close()">Cancel</button>
          <button type="submit" class="btn btn-danger" [disabled]="!reason.trim() || busy()">
            Refund {{ order()?.total | peso }}
          </button>
        </footer>
      </form>
    </dialog>
  `,
  styles: `
    .back {
      margin: 0 0 var(--eb-space-2) calc(-1 * var(--eb-space-3));
    }
    .layout {
      display: grid;
      gap: var(--eb-space-5);
      grid-template-columns: repeat(auto-fit, minmax(320px, 1fr));
      align-items: start;
    }
    .facts {
      display: grid;
      grid-template-columns: max-content 1fr;
      gap: var(--eb-space-3) var(--eb-space-5);
      margin: 0;
    }
    dt {
      color: var(--eb-muted);
      font-weight: 600;
    }
    dd {
      margin: 0;
      overflow-wrap: anywhere;
    }
    .small {
      font-size: 0.8rem;
    }
    .receipt-panel {
      justify-self: center;
      width: 100%;
      max-width: 420px;
    }
  `,
})
export class OrderPage {
  /** Bound from the :id route parameter. */
  readonly id = input.required<string>();

  protected readonly session = inject(SessionStore);
  private readonly api = inject(SalesApi);
  private readonly toasts = inject(ToastService);

  protected readonly order = signal<Order | null>(null);
  protected readonly error = signal<ApiError | null>(null);
  protected readonly busy = signal(false);
  protected reason = '';

  private readonly refundDialog = viewChild.required<ElementRef<HTMLDialogElement>>('refundDialog');

  constructor() {
    effect(() => {
      const id = Number(this.id());
      this.order.set(null);
      this.error.set(null);
      this.api
        .order(id)
        .subscribe({ next: (o) => this.order.set(o), error: (e) => this.error.set(toApiError(e)) });
    });
  }

  protected refund(): void {
    const order = this.order();
    if (!order || !this.reason.trim()) {
      return;
    }
    this.busy.set(true);
    this.api.refund(order.id, this.reason.trim()).subscribe({
      next: (o) => {
        this.busy.set(false);
        this.order.set(o);
        this.reason = '';
        this.refundDialog().nativeElement.close();
        this.toasts.success(`Order #${o.id} refunded.`);
      },
      error: (e) => {
        this.busy.set(false);
        this.toasts.error(toApiError(e));
      },
    });
  }

  protected print(): void {
    printReceipt();
  }
}
