import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { ToastService } from '../core/toast';
import { Icon } from './icon';

@Component({
  selector: 'eb-toasts',
  imports: [Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="stack" role="region" aria-label="Notifications" aria-live="polite">
      @for (toast of toasts.toasts(); track toast.id) {
        <div
          class="toast"
          [class]="toast.kind"
          [attr.role]="toast.kind === 'error' ? 'alert' : 'status'"
        >
          <p>{{ toast.message }}</p>
          @if (toast.traceId) {
            <small
              >Trace id <span class="mono">{{ toast.traceId }}</span></small
            >
          }
          <button
            type="button"
            class="close"
            (click)="toasts.dismiss(toast.id)"
            aria-label="Dismiss"
          >
            <eb-icon name="close" [size]="16" />
          </button>
        </div>
      }
    </div>
  `,
  styles: `
    .stack {
      position: fixed;
      z-index: 1000;
      right: 16px;
      bottom: 16px;
      display: grid;
      gap: 8px;
      width: min(380px, calc(100vw - 32px));
    }
    .toast {
      position: relative;
      padding: 12px 40px 12px 16px;
      border-radius: var(--eb-radius-md);
      background: var(--eb-green-800);
      color: #fff;
      box-shadow: var(--eb-shadow-pop);
      animation: rise 0.2s ease-out;
    }
    .toast.error {
      background: var(--eb-red-700);
    }
    .toast.info {
      background: var(--eb-green-600);
    }
    small {
      display: block;
      margin-top: 4px;
      opacity: 0.85;
    }
    .close {
      position: absolute;
      top: 8px;
      right: 8px;
      border: 0;
      background: none;
      color: inherit;
      cursor: pointer;
      padding: 4px;
    }
    @keyframes rise {
      from {
        opacity: 0;
        transform: translateY(8px);
      }
    }
  `,
})
export class Toasts {
  protected readonly toasts = inject(ToastService);
}
