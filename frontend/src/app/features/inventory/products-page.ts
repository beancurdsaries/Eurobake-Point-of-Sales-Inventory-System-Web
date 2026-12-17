import { DatePipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { InventoryApi } from '../../core/api';
import { Batch, Movement, Product } from '../../core/models';
import { toApiError } from '../../core/problem';
import { SessionStore } from '../../core/session';
import { ToastService } from '../../core/toast';
import { isoDate } from '../../shared/dates';
import { Icon } from '../../shared/icon';
import { PesoPipe } from '../../shared/peso.pipe';

@Component({
  selector: 'eb-products-page',
  imports: [ReactiveFormsModule, DatePipe, PesoPipe, Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './products-page.html',
  styleUrl: './products-page.scss',
})
export class ProductsPage {
  protected readonly session = inject(SessionStore);
  private readonly api = inject(InventoryApi);
  private readonly toasts = inject(ToastService);
  private readonly fb = inject(FormBuilder).nonNullable;

  protected readonly products = signal<Product[]>([]);
  protected readonly loading = signal(true);
  protected readonly query = signal('');
  protected readonly selected = signal<Product | null>(null);
  protected readonly batches = signal<Batch[]>([]);
  protected readonly ledger = signal<Movement[]>([]);
  protected readonly editing = signal<Product | null>(null);
  protected readonly removing = signal<Batch | null>(null);
  protected readonly saving = signal(false);

  private readonly productDialog =
    viewChild.required<ElementRef<HTMLDialogElement>>('productDialog');
  private readonly removeDialog = viewChild.required<ElementRef<HTMLDialogElement>>('removeDialog');

  protected readonly productForm = this.fb.group({
    name: ['', [Validators.required, Validators.maxLength(80)]],
    unitPrice: [0, [Validators.required, Validators.min(0.01), Validators.max(1_000_000)]],
    criticalLevel: [10, [Validators.required, Validators.min(0)]],
  });

  protected readonly receiveForm = this.fb.group({
    quantity: [12, [Validators.required, Validators.min(1)]],
    receivedOn: [isoDate(new Date()), Validators.required],
    expiresOn: ['', Validators.required],
    note: [''],
  });

  protected readonly removeForm = this.fb.group({
    quantity: [1, [Validators.required, Validators.min(1)]],
    reason: ['', [Validators.required, Validators.maxLength(200)]],
  });

  constructor() {
    this.load();
  }

  protected load(): void {
    this.loading.set(true);
    this.api.products(this.query().trim()).subscribe({
      next: (rows) => {
        this.products.set(rows);
        this.loading.set(false);
        const current = this.selected();
        if (current) {
          this.selected.set(rows.find((p) => p.id === current.id) ?? null);
        }
      },
      error: (e) => {
        this.loading.set(false);
        this.toasts.error(toApiError(e));
      },
    });
  }

  protected search(text: string): void {
    this.query.set(text);
    this.load();
  }

  protected select(product: Product): void {
    this.selected.set(product);
    const expiry = new Date();
    expiry.setDate(expiry.getDate() + 3);
    this.receiveForm.reset({
      quantity: 12,
      receivedOn: isoDate(new Date()),
      expiresOn: isoDate(expiry),
      note: '',
    });
    this.loadDetail(product.id);
  }

  private loadDetail(productId: number): void {
    this.api.batches(productId).subscribe((rows) => this.batches.set(rows));
    this.api.movements({ productId, size: 15 }).subscribe((page) => this.ledger.set(page.content));
  }

  protected openEditor(product: Product | null): void {
    this.editing.set(product);
    this.productForm.reset(
      product
        ? { name: product.name, unitPrice: product.unitPrice, criticalLevel: product.criticalLevel }
        : { name: '', unitPrice: 0, criticalLevel: 10 },
    );
    this.productDialog().nativeElement.showModal();
  }

  protected saveProduct(): void {
    if (this.productForm.invalid) {
      this.productForm.markAllAsTouched();
      return;
    }
    const input = this.productForm.getRawValue();
    const editing = this.editing();
    this.saving.set(true);
    (editing ? this.api.updateProduct(editing.id, input) : this.api.createProduct(input)).subscribe(
      {
        next: (product) => {
          this.saving.set(false);
          this.productDialog().nativeElement.close();
          this.toasts.success(`${product.name} ${editing ? 'updated' : 'added'}.`);
          this.load();
          this.select(product);
        },
        error: (e) => {
          this.saving.set(false);
          this.toasts.error(toApiError(e));
        },
      },
    );
  }

  protected archive(product: Product): void {
    if (!confirm(`Archive ${product.name}? It will no longer be sold, but its history is kept.`)) {
      return;
    }
    this.api.archiveProduct(product.id).subscribe({
      next: () => {
        this.toasts.success(`${product.name} archived.`);
        this.selected.set(null);
        this.load();
      },
      error: (e) => this.toasts.error(toApiError(e)),
    });
  }

  protected receive(): void {
    const product = this.selected();
    if (!product || this.receiveForm.invalid) {
      this.receiveForm.markAllAsTouched();
      return;
    }
    const v = this.receiveForm.getRawValue();
    this.saving.set(true);
    this.api
      .receive(product.id, v.receivedOn, v.expiresOn, v.quantity, v.note || undefined)
      .subscribe({
        next: (batch) => {
          this.saving.set(false);
          this.toasts.success(`Received ${batch.quantity} ${batch.productName}.`);
          this.load();
          this.loadDetail(product.id);
        },
        error: (e) => {
          this.saving.set(false);
          this.toasts.error(toApiError(e));
        },
      });
  }

  protected openRemoval(batch: Batch): void {
    this.removing.set(batch);
    this.removeForm.reset({ quantity: 1, reason: '' });
    this.removeDialog().nativeElement.showModal();
  }

  protected confirmRemoval(): void {
    const batch = this.removing();
    if (!batch || this.removeForm.invalid) {
      this.removeForm.markAllAsTouched();
      return;
    }
    const v = this.removeForm.getRawValue();
    this.api.remove(batch.id, v.quantity, v.reason).subscribe({
      next: () => {
        this.removeDialog().nativeElement.close();
        this.toasts.success(`Removed ${v.quantity} ${batch.productName}.`);
        this.load();
        this.loadDetail(batch.productId);
      },
      error: (e) => this.toasts.error(toApiError(e)),
    });
  }

  protected invalid(form: 'product' | 'receive' | 'remove', name: string): boolean {
    const group: FormGroup =
      form === 'product'
        ? this.productForm
        : form === 'receive'
          ? this.receiveForm
          : this.removeForm;
    const control = group.get(name);
    return !!control && control.invalid && control.touched;
  }
}
