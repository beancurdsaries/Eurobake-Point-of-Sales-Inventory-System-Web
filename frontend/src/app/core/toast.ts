import { Injectable, signal } from '@angular/core';
import { ApiError } from './problem';

export interface Toast {
  id: number;
  kind: 'success' | 'error' | 'info';
  message: string;
  traceId?: string;
}

/** Short-lived notifications. Errors stay longer and carry the trace id for support. */
@Injectable({ providedIn: 'root' })
export class ToastService {
  private next = 1;
  readonly toasts = signal<Toast[]>([]);

  success(message: string): void {
    this.push({ kind: 'success', message }, 4000);
  }

  info(message: string): void {
    this.push({ kind: 'info', message }, 5000);
  }

  error(error: ApiError | string): void {
    const toast =
      typeof error === 'string'
        ? { kind: 'error' as const, message: error }
        : { kind: 'error' as const, message: error.message, traceId: error.traceId };
    this.push(toast, 9000);
  }

  dismiss(id: number): void {
    this.toasts.update((all) => all.filter((t) => t.id !== id));
  }

  private push(toast: Omit<Toast, 'id'>, ttl: number): void {
    const id = this.next++;
    this.toasts.update((all) => [...all.slice(-3), { ...toast, id }]);
    setTimeout(() => this.dismiss(id), ttl);
  }
}
