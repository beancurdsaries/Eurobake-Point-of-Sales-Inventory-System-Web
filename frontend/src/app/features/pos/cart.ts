import { computed, signal } from '@angular/core';
import { Batch } from '../../core/models';
import { Centavos, toCentavos } from '../../core/money';

export interface CartLine {
  batchId: number;
  productName: string;
  unitPrice: Centavos;
  expiresOn: string;
  quantity: number;
  /** Units in the batch when it was added, to stop the cashier overselling before checkout. */
  available: number;
}

function newRequestId(): string {
  return crypto.randomUUID();
}

/**
 * The register's unsaved cart. Each change gets a new request id, so a resubmitted checkout of
 * the same cart is recognised by the server as a retry, while a changed cart is a new sale.
 */
export class Cart {
  private readonly state = signal<CartLine[]>([]);
  private readonly id = signal(newRequestId());

  readonly lines = this.state.asReadonly();
  readonly requestId = this.id.asReadonly();
  readonly total = computed<Centavos>(() =>
    this.state().reduce((sum, l) => sum + l.unitPrice * l.quantity, 0),
  );
  readonly itemCount = computed(() => this.state().reduce((sum, l) => sum + l.quantity, 0));
  readonly empty = computed(() => this.state().length === 0);

  /** Adds units of a batch, merging with a line for the same batch. Returns an error message or null. */
  add(batch: Batch, quantity: number): string | null {
    if (!Number.isInteger(quantity) || quantity < 1) {
      return 'Enter a whole quantity of at least 1.';
    }
    const existing = this.state().find((l) => l.batchId === batch.id);
    const wanted = (existing?.quantity ?? 0) + quantity;
    if (wanted > batch.quantity) {
      return `Only ${batch.quantity} ${batch.productName} left in this batch.`;
    }
    if (existing) {
      this.change(
        this.state().map((l) =>
          l.batchId === batch.id ? { ...l, quantity: wanted, available: batch.quantity } : l,
        ),
      );
    } else {
      this.change([
        ...this.state(),
        {
          batchId: batch.id,
          productName: batch.productName,
          unitPrice: toCentavos(batch.unitPrice),
          expiresOn: batch.expiresOn,
          quantity,
          available: batch.quantity,
        },
      ]);
    }
    return null;
  }

  setQuantity(batchId: number, quantity: number): string | null {
    const line = this.state().find((l) => l.batchId === batchId);
    if (!line) {
      return null;
    }
    if (!Number.isInteger(quantity) || quantity < 0) {
      return 'Enter a whole quantity.';
    }
    if (quantity === 0) {
      this.remove(batchId);
      return null;
    }
    if (quantity > line.available) {
      return `Only ${line.available} ${line.productName} left in this batch.`;
    }
    this.change(this.state().map((l) => (l.batchId === batchId ? { ...l, quantity } : l)));
    return null;
  }

  remove(batchId: number): void {
    this.change(this.state().filter((l) => l.batchId !== batchId));
  }

  clear(): void {
    this.change([]);
  }

  /** A definitive server answer (paid, declined, refused) ends this attempt; a lost response does not. */
  newAttempt(): void {
    this.id.set(newRequestId());
  }

  /** Change due for a tender, or null if the tender does not cover the total. */
  changeFor(tendered: Centavos | null): Centavos | null {
    if (tendered === null || Number.isNaN(tendered) || tendered < this.total()) {
      return null;
    }
    return tendered - this.total();
  }

  private change(lines: CartLine[]): void {
    this.state.set(lines);
    this.newAttempt();
  }
}
