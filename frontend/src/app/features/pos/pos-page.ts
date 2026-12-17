import { DatePipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  computed,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Subject, debounceTime, distinctUntilChanged, startWith, switchMap } from 'rxjs';
import { InventoryApi, SalesApi } from '../../core/api';
import { TEST_CARDS, cardBrand, formatCardNumber, passesLuhn } from '../../core/card';
import { Batch, Order, PaymentMethod } from '../../core/models';
import { formatPeso, parseCash, toPesos } from '../../core/money';
import { ApiError, toApiError } from '../../core/problem';
import { ToastService } from '../../core/toast';
import { Icon } from '../../shared/icon';
import { PesoPipe } from '../../shared/peso.pipe';
import { Receipt, printReceipt } from '../../shared/receipt';
import { Cart } from './cart';

@Component({
  selector: 'eb-pos-page',
  imports: [FormsModule, DatePipe, PesoPipe, Icon, Receipt, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './pos-page.html',
  styleUrl: './pos-page.scss',
  host: { '(window:keydown)': 'shortcut($event)' },
})
export class PosPage {
  private readonly inventory = inject(InventoryApi);
  private readonly sales = inject(SalesApi);
  private readonly toasts = inject(ToastService);

  protected readonly cart = new Cart();
  protected readonly testCards = TEST_CARDS;

  // Stock list
  protected readonly query = signal('');
  private readonly search$ = new Subject<string>();
  protected readonly batches = signal<Batch[]>([]);
  protected readonly loading = signal(true);
  protected readonly selected = signal<Batch | null>(null);
  protected quantity = 1;

  // Payment
  protected readonly method = signal<PaymentMethod>('CASH');
  protected readonly cashText = signal('');
  protected readonly card = signal({ number: '', expiry: '', cvc: '', holderName: '' });
  protected readonly busy = signal(false);
  protected readonly error = signal<ApiError | null>(null);
  protected readonly lastOrder = signal<Order | null>(null);

  protected readonly tendered = computed(() => parseCash(this.cashText()));
  protected readonly change = computed(() => this.cart.changeFor(this.tendered()));
  protected readonly cardBrand = computed(() => cardBrand(this.card().number));
  protected readonly cardValid = computed(() => {
    const c = this.card();
    return (
      passesLuhn(c.number) && /^(0[1-9]|1[0-2])\/\d{2}$/.test(c.expiry) && /^\d{3,4}$/.test(c.cvc)
    );
  });
  protected readonly canCheckout = computed(
    () =>
      !this.cart.empty() &&
      !this.busy() &&
      (this.method() === 'CASH' ? this.change() !== null : this.cardValid()),
  );

  private readonly searchBox = viewChild<ElementRef<HTMLInputElement>>('searchBox');
  private readonly cashBox = viewChild<ElementRef<HTMLInputElement>>('cashBox');
  private readonly receiptDialog = viewChild<ElementRef<HTMLDialogElement>>('receiptDialog');

  constructor() {
    // Search-as-you-type with debouncing; switchMap drops responses to outdated queries.
    this.search$
      .pipe(
        startWith(''),
        debounceTime(200),
        distinctUntilChanged(),
        switchMap((q) => {
          this.loading.set(true);
          return this.inventory.sellable(q);
        }),
        takeUntilDestroyed(inject(DestroyRef)),
      )
      .subscribe({
        next: (rows) => {
          this.batches.set(rows);
          this.loading.set(false);
        },
        error: (e) => {
          this.loading.set(false);
          this.toasts.error(toApiError(e));
        },
      });
  }

  protected search(text: string): void {
    this.query.set(text);
    this.search$.next(text.trim());
  }

  protected refresh(): void {
    this.inventory.sellable(this.query().trim()).subscribe((rows) => this.batches.set(rows));
  }

  protected choose(batch: Batch): void {
    this.selected.set(batch);
    this.quantity = 1;
  }

  protected add(batch = this.selected()): void {
    if (!batch) {
      this.toasts.info('Select a product from the stock list.');
      return;
    }
    const problem = this.cart.add(batch, Number(this.quantity));
    if (problem) {
      this.toasts.error(problem);
      return;
    }
    this.error.set(null);
    this.quantity = 1;
  }

  protected setQuantity(batchId: number, value: string): void {
    const problem = this.cart.setQuantity(batchId, Number(value));
    if (problem) {
      this.toasts.error(problem);
    }
  }

  protected exactCash(): void {
    this.cashText.set(toPesos(this.cart.total()).toFixed(2));
  }

  protected quickCash(amount: number): void {
    this.cashText.set(String(amount));
  }

  protected updateCard(field: 'number' | 'expiry' | 'cvc' | 'holderName', value: string): void {
    let next = value;
    if (field === 'number') next = formatCardNumber(value);
    if (field === 'expiry')
      next = value
        .replace(/\D/g, '')
        .slice(0, 4)
        .replace(/^(\d{2})(\d)/, '$1/$2');
    if (field === 'cvc') next = value.replace(/\D/g, '').slice(0, 4);
    this.card.update((c) => ({ ...c, [field]: next }));
  }

  protected useTestCard(number: string): void {
    const year = (new Date().getFullYear() + 2) % 100;
    this.card.set({ number, expiry: `12/${year}`, cvc: '123', holderName: 'Juan Dela Cruz' });
  }

  protected clear(): void {
    if (this.cart.empty() || confirm('Remove every item from this order?')) {
      this.cart.clear();
      this.error.set(null);
    }
  }

  protected checkout(): void {
    if (!this.canCheckout()) {
      return;
    }
    const method = this.method();
    const card = this.card();
    const [month, year] = card.expiry.split('/').map(Number);
    this.busy.set(true);
    this.error.set(null);
    this.sales
      .checkout({
        requestId: this.cart.requestId(),
        lines: this.cart.lines().map((l) => ({ batchId: l.batchId, quantity: l.quantity })),
        expectedTotal: toPesos(this.cart.total()),
        payment:
          method === 'CASH'
            ? { method, cashTendered: toPesos(this.tendered()!) }
            : {
                method,
                card: {
                  number: card.number,
                  expMonth: month,
                  expYear: 2000 + year,
                  cvc: card.cvc,
                  holderName: card.holderName,
                },
              },
      })
      .subscribe({
        next: (order) => {
          this.busy.set(false);
          this.lastOrder.set(order);
          this.cart.clear();
          this.cashText.set('');
          this.card.set({ number: '', expiry: '', cvc: '', holderName: '' });
          this.refresh();
          this.toasts.success(`Order #${order.id} paid: ${formatPeso(order.total)}`);
          this.receiptDialog()?.nativeElement.showModal();
        },
        error: (e) => {
          this.busy.set(false);
          const problem = toApiError(e);
          this.error.set(problem);
          // Keep the same request id only when the outcome is unknown, so the retry is recognised.
          if (!problem.network) {
            this.cart.newAttempt();
          }
          if (problem.code === 'INSUFFICIENT_STOCK' || problem.code === 'PRICE_CHANGED') {
            this.refresh();
          }
        },
      });
  }

  protected print(): void {
    printReceipt();
  }

  protected closeReceipt(): void {
    this.receiptDialog()?.nativeElement.close();
    this.searchBox()?.nativeElement.focus();
  }

  /** F2 search, F4 cash received, F9 checkout: the desktop register's shortcuts, plus one. */
  protected shortcut(event: KeyboardEvent): void {
    if (event.key === 'F2') {
      event.preventDefault();
      this.searchBox()?.nativeElement.focus();
    } else if (event.key === 'F4') {
      event.preventDefault();
      this.method.set('CASH');
      // Focus at once when the cash field is showing, so keys typed right after F4 land in it;
      // after switching from card it appears on the next render.
      const box = this.cashBox();
      if (box) {
        box.nativeElement.focus();
        box.nativeElement.select();
      } else {
        setTimeout(() => this.cashBox()?.nativeElement.focus());
      }
    } else if (event.key === 'F9') {
      event.preventDefault();
      this.checkout();
    }
  }
}
