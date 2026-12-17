import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { ActivityApi, ActivityEntry } from '../../core/api';
import { toApiError } from '../../core/problem';
import { ToastService } from '../../core/toast';
import { Icon } from '../../shared/icon';

@Component({
  selector: 'eb-activity-page',
  imports: [DatePipe, Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page-head">
      <div>
        <span class="eyebrow">Administration</span>
        <h1>Activity log</h1>
      </div>
      <span class="spacer"></span>
      <div class="tabs" role="group" aria-label="Service">
        @for (s of services; track s.id) {
          <button
            type="button"
            [attr.aria-pressed]="service() === s.id"
            (click)="service.set(s.id)"
          >
            {{ s.label }}
          </button>
        }
      </div>
      <button type="button" class="btn btn-ghost" (click)="load()" aria-label="Refresh">
        <eb-icon name="refresh" [size]="18" />
      </button>
    </div>
    <section class="panel">
      <div class="table-wrap">
        <table class="table">
          <thead>
            <tr>
              <th scope="col">When</th>
              <th scope="col">Who</th>
              <th scope="col">What</th>
              <th scope="col">Service</th>
            </tr>
          </thead>
          <tbody>
            @for (a of shown(); track a.service + a.id) {
              <tr>
                <td class="muted nowrap">{{ a.createdAt | date: 'd MMM y, h:mm:ss a' }}</td>
                <td>{{ a.actor }}</td>
                <td>{{ a.activity }}</td>
                <td>
                  <span class="badge badge-muted">{{ a.service }}</span>
                </td>
              </tr>
            } @empty {
              <tr>
                <td colspan="4" class="empty">
                  {{ loading() ? 'Loading…' : 'No activity recorded.' }}
                </td>
              </tr>
            }
          </tbody>
        </table>
      </div>
    </section>
  `,
  styles: `
    .nowrap {
      white-space: nowrap;
    }
  `,
})
export class ActivityPage {
  private readonly api = inject(ActivityApi);
  private readonly toasts = inject(ToastService);

  protected readonly services = [
    { id: 'all', label: 'All' },
    { id: 'auth', label: 'Accounts' },
    { id: 'inventory', label: 'Inventory' },
    { id: 'sales', label: 'Sales' },
  ] as const;
  protected readonly service = signal<'all' | ActivityEntry['service']>('all');
  protected readonly entries = signal<ActivityEntry[]>([]);
  protected readonly loading = signal(false);
  protected readonly shown = computed(() =>
    this.service() === 'all'
      ? this.entries()
      : this.entries().filter((e) => e.service === this.service()),
  );

  constructor() {
    this.load();
  }

  protected load(): void {
    this.loading.set(true);
    this.api.recent(150).subscribe({
      next: (rows) => {
        this.entries.set(rows);
        this.loading.set(false);
      },
      error: (e) => {
        this.loading.set(false);
        this.toasts.error(toApiError(e));
      },
    });
  }
}
